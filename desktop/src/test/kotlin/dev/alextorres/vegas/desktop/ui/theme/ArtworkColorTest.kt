package dev.alextorres.vegas.desktop.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test
import kotlin.math.abs

class ArtworkColorTest {
    private fun solid(argb: Int) = IntArray(64 * 64) { argb }

    @Test
    fun blueArtworkGivesABlueSeed() {
        val seed = seedFromPixels(solid(0xFF1E5AD2.toInt()))
        assertTrue("$seed", seed.blue > seed.red && seed.blue > seed.green)
    }

    @Test
    fun greenArtworkGivesAGreenSeed() {
        val seed = seedFromPixels(solid(0xFF2EA043.toInt()))
        assertTrue("$seed", seed.green > seed.red && seed.green > seed.blue)
    }

    @Test
    fun greyArtworkFallsBackToVegasRed() {
        assertTrue(seedFromPixels(solid(0xFF808080.toInt())) == DefaultThemeColor)
    }

    @Test
    fun backdropIsDarkAndKeepsTheArtworksHue() {
        val backdrop = backdropFromPixels(solid(0xFF1E5AD2.toInt()))
        assertTrue("$backdrop", backdrop.top.blue > backdrop.top.red && backdrop.top.blue > backdrop.top.green)
        // White text has to stay readable on every glow.
        listOf(backdrop.base, backdrop.top, backdrop.middle, backdrop.bottom).forEach { assertTrue("$it", it.luminance() < 0.12f) }
    }

    @Test
    fun whiteArtworkStillGivesADarkGreyBackdrop() {
        val top = backdropFromPixels(solid(0xFFFFFFFF.toInt())).top
        assertTrue("$top", top.luminance() < 0.12f && abs(top.red - top.blue) < 0.06f)
    }

    @Test
    fun differentColoursOfTheArtworkBecomeDifferentGlows() {
        val pixels = IntArray(64 * 64) { if (it % 3 == 0) 0xFFE04A3A.toInt() else 0xFF1E8A5A.toInt() }
        val backdrop = backdropFromPixels(pixels)
        assertTrue("$backdrop", backdrop.top != backdrop.middle)
    }
}

class ArtworkColorLiveTest {
    @Test
    @Ignore("live network; run manually")
    fun realArtworkGivesItsOwnSeed() = kotlinx.coroutines.runBlocking {
        val loader = coil3.ImageLoader.Builder(coil3.PlatformContext.INSTANCE)
            .components { add(coil3.network.okhttp.OkHttpNetworkFetcherFactory()) }.build()
        val seed = artworkColors("https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg", loader)?.seed
        println("LIVESEED $seed")
        assertTrue(seed != null && seed != DefaultThemeColor)
    }
}
