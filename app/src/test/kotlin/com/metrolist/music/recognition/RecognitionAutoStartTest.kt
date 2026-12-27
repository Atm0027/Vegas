package com.metrolist.music.recognition

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.core.os.bundleOf
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.metrolist.music.MainActivity
import com.metrolist.music.ui.screens.recognition.AutoStartRecognitionEffect
import java.io.File
import java.time.Duration
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class RecognitionAutoStartTest {
    private var starts = 0
    private lateinit var navController: NavHostController
    private var controller: ActivityController<HostActivity>? = null

    class HostActivity : ComponentActivity()

    @Before
    fun clearRequest() {
        RecognitionStartRequest.consume()
    }

    // Una actividad viva deja fotogramas de Compose a medias que bloquean el test siguiente.
    @After
    fun closeActivity() {
        controller?.pause()?.stop()?.destroy()
        idle()
    }

    @Test
    fun `un intent externo con el extra antiguo abre la pantalla sin escuchar`() {
        launch()
        val external =
            Intent(MainActivity.ACTION_RECOGNITION)
                .putExtra("auto_start_recognition", true)
                .putExtra("recognition_request_id", 7L)

        openRecognitionFromIntent(external, navController)
        idle()

        assertOnRecognition()
        assertEquals(0, starts)
    }

    @Test
    fun `un enlace interno de Navigation enviado desde fuera no escucha`() {
        launch(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("android-app://androidx.navigation/recognition?autoStart=true"),
            ),
        )

        assertEquals(0, starts)
    }

    @Test
    fun `los extras internos de Navigation enviados desde fuera solo abren la pantalla`() {
        val recognitionId = "android-app://androidx.navigation/$RECOGNITION_ROUTE".hashCode()
        launch(
            Intent()
                .putExtra("android-support-nav:controller:deepLinkIds", intArrayOf(0, recognitionId))
                .putExtra(
                    "android-support-nav:controller:deepLinkExtras",
                    bundleOf("autoStart" to true, "requestId" to 7L),
                ),
        )

        assertOnRecognition()
        assertEquals(0, starts)
    }

    @Test
    fun `la peticion interna arranca una sola vez`() {
        launch()
        RecognitionStartRequest.request()
        open(RECOGNITION_ROUTE)
        assertEquals(1, starts)

        open("otra")
        navController.popBackStack()
        idle()

        assertOnRecognition()
        assertEquals(1, starts)
    }

    @Test
    fun `una peticion nueva arranca aunque la pantalla siga abierta`() {
        launch()
        open(RECOGNITION_ROUTE)
        assertEquals(0, starts)

        RecognitionStartRequest.request()
        openRecognitionFromIntent(Intent(MainActivity.ACTION_RECOGNITION), navController)
        idle()
        assertEquals(1, starts)

        RecognitionStartRequest.request()
        idle()
        assertEquals(2, starts)
    }

    @Test
    fun `una peticion caducada no arranca y se retira`() {
        launch()
        RecognitionStartRequest.request(SystemClock.elapsedRealtime() - RecognitionStartRequest.VALIDITY_MS - 1)
        open(RECOGNITION_ROUTE)

        assertEquals(0, starts)
        assertNull(RecognitionStartRequest.requestedAt.value)
    }

    @Test
    fun `la peticion vale hasta el limite y solo una vez`() {
        RecognitionStartRequest.request(now = 1_000L)
        assertTrue(RecognitionStartRequest.consume(now = 1_000L + RecognitionStartRequest.VALIDITY_MS))
        assertFalse(RecognitionStartRequest.consume(now = 1_000L))
    }

    @Test
    fun `restaurar la pantalla no arranca`() {
        val controller = launch()
        RecognitionStartRequest.request()
        open(RECOGNITION_ROUTE)
        assertEquals(1, starts)

        controller.recreate()
        controller.get().show()

        assertOnRecognition()
        assertEquals(1, starts)
    }

    @Test
    fun `sin permiso el mosaico deja la peticion y abre la app sin extras`() {
        Robolectric.buildActivity(RecognitionLaunchActivity::class.java).create()

        val next = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertEquals(MainActivity.ACTION_RECOGNITION, next.action)
        assertNull(next.extras)
        assertNotNull(RecognitionStartRequest.requestedAt.value)
    }

    @Test
    fun `lo que graba no esta expuesto a otras apps`() {
        val document =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val exported =
            listOf("activity", "service", "receiver")
                .flatMap { tag ->
                    val nodes = document.getElementsByTagName(tag)
                    (0 until nodes.length).map { nodes.item(it) as Element }
                }.associate { it.getAttribute("android:name") to it.getAttribute("android:exported") }

        assertEquals("false", exported[".widget.MusicRecognizerWidgetReceiver"])
        assertEquals("false", exported[".recognition.RecognitionForegroundService"])
        assertEquals("false", exported[".recognition.RecognitionLaunchActivity"])
    }

    private fun launch(intent: Intent = Intent()): ActivityController<HostActivity> =
        Robolectric.buildActivity(HostActivity::class.java, intent).setup().also {
            controller = it
            it.get().show()
        }

    private fun open(route: String) {
        navController.navigate(route) { launchSingleTop = true }
        idle()
    }

    private fun assertOnRecognition() = assertEquals(RECOGNITION_ROUTE, navController.currentDestination?.route)

    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

    private fun ComponentActivity.show() {
        setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = "inicio") {
                composable("inicio") { Text("inicio") }
                composable("otra") { Text("otra") }
                composable(RECOGNITION_ROUTE) {
                    AutoStartRecognitionEffect(onStart = { starts++ })
                    Text("reconocer")
                }
            }
        }
        idle()
    }
}
