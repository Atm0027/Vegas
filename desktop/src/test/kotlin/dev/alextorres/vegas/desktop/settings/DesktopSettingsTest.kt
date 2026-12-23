package dev.alextorres.vegas.desktop.settings

import dev.alextorres.vegas.desktop.playback.EqualizerPreset
import dev.alextorres.vegas.desktop.playback.EqualizerSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.nio.file.Files

class DesktopSettingsTest {
    private val file = Files.createTempFile("settings", ".json")

    @After
    fun tearDown() {
        Files.deleteIfExists(file)
    }

    @Test
    fun settingsRoundTrip() {
        DesktopSettings(file).update { it.copy(audioQuality = AudioQualitySetting.LOW, pureBlack = true, volume = 0.4f, hideExplicit = true) }
        val reloaded = DesktopSettings(file).flow.value
        assertEquals(AudioQualitySetting.LOW, reloaded.audioQuality)
        assertEquals(true, reloaded.pureBlack)
        assertEquals(0.4f, reloaded.volume, 0.0001f)
        assertEquals(true, reloaded.hideExplicit)
    }

    @Test
    fun equalizerAndTrayRoundTrip() {
        val equalizer = EqualizerSettings(true, EqualizerPreset.BASS.gains)
        DesktopSettings(file).update { it.copy(equalizer = equalizer, closeToTray = true, iconColor = IconColor.BLUE) }
        val reloaded = DesktopSettings(file).flow.value
        assertEquals(equalizer, reloaded.equalizer)
        assertEquals(true, reloaded.closeToTray)
        assertEquals(IconColor.BLUE, reloaded.iconColor)
    }

    @Test
    fun corruptSettingsFileFallsBackToDefaults() {
        Files.writeString(file, "\u0000garbage{")
        assertEquals(DesktopSettings.Values(), DesktopSettings(file).flow.value)
    }

    @Test
    fun missingFileGivesDefaults() {
        Files.delete(file)
        val values = DesktopSettings(file).flow.value
        assertEquals(AudioQualitySetting.HIGH, values.audioQuality)
        assertEquals(true, values.dynamicColor)
        assertEquals(1f, values.volume, 0.0001f)
    }

    @Test
    fun everyIconColorHasItsTwoImages() {
        IconColor.entries.flatMap { listOf(it.image, it.smallImage) }.forEach {
            assertNotNull(it, javaClass.classLoader.getResource(it))
        }
    }
}
