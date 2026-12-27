package com.metrolist.music.recognition

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.compose.material3.Text
import com.metrolist.music.MainActivity
import com.metrolist.music.ui.screens.recognition.AutoStartRecognitionEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class RecognitionAutoStartTest {
    private var starts = 0
    private lateinit var navController: NavHostController

    class HostActivity : ComponentActivity()

    @Test
    fun `restaurar la pantalla no repite el autoarranque`() {
        val controller = Robolectric.buildActivity(HostActivity::class.java).setup()
        controller.get().show()
        open("recognition?autoStart=true&requestId=1")
        assertEquals(1, starts)

        controller.recreate()
        controller.get().show()

        assertEquals("recognition?autoStart={autoStart}&requestId={requestId}", navController.currentDestination?.route)
        assertEquals(1, starts)
    }

    @Test
    fun `volver atras no repite el autoarranque`() {
        Robolectric.buildActivity(HostActivity::class.java).setup().get().show()
        open("recognition?autoStart=true&requestId=1")
        open("otra")
        navController.popBackStack()
        idle()

        assertEquals(1, starts)
    }

    @Test
    fun `un toque nuevo arranca aunque la pantalla siga abierta`() {
        Robolectric.buildActivity(HostActivity::class.java).setup().get().show()
        open("recognition?autoStart=true&requestId=1")
        open("recognition?autoStart=true&requestId=2")

        assertEquals(2, starts)
    }

    @Test
    fun `sin autoarranque no se enciende`() {
        Robolectric.buildActivity(HostActivity::class.java).setup().get().show()
        open("recognition")

        assertEquals(0, starts)
    }

    @Test
    fun `un intent repetido desde Recientes no autoarranca`() {
        val intent = Intent().putExtra(MainActivity.EXTRA_AUTO_START_RECOGNITION, true)

        assertTrue(intent.requestsRecognitionStart(activityRestored = false))
        assertFalse(intent.requestsRecognitionStart(activityRestored = true))
        intent.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        assertFalse(intent.requestsRecognitionStart(activityRestored = false))
    }

    private fun open(route: String) {
        navController.navigate(route) { launchSingleTop = true }
        idle()
    }

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

    private fun ComponentActivity.show() {
        setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = "inicio") {
                composable("inicio") { Text("inicio") }
                composable("otra") { Text("otra") }
                composable(RECOGNITION_ROUTE, arguments = recognitionArguments()) {
                    AutoStartRecognitionEffect(
                        autoStart = it.arguments?.getBoolean("autoStart") ?: false,
                        requestId = it.arguments?.getLong("requestId") ?: 0L,
                        onStart = { starts++ },
                    )
                    Text("reconocer")
                }
            }
        }
        idle()
    }
}
