/**
 * Vegas desktop: the settings that make sense on a PC (the ones phase 3 will sync with the phone).
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.playback.EqualizerPreset
import dev.alextorres.vegas.desktop.settings.AudioQualitySetting
import dev.alextorres.vegas.desktop.settings.IconColor
import dev.alextorres.vegas.desktop.ui.Strings

@Composable
fun SettingsScreen() {
    val deps = LocalVegas.current
    val settings = deps.settings
    val prefs by settings.flow.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PagePadding).widthIn(max = 720.dp)) {
        Text(Strings.SETTINGS, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(Strings.AUDIO_QUALITY, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(AudioQualitySetting.HIGH to Strings.QUALITY_HIGH, AudioQualitySetting.AUTO to Strings.QUALITY_AUTO, AudioQualitySetting.LOW to Strings.QUALITY_LOW)
                .forEach { (q, label) ->
                    ChoiceChip(label, selected = prefs.audioQuality == q) { settings.update { it.copy(audioQuality = q) } }
                }
        }
        Setting(
            Strings.EQUALIZER,
            when {
                !prefs.equalizer.enabled -> Strings.EQUALIZER_OFF
                else -> EqualizerPreset.of(prefs.equalizer)?.label ?: Strings.EQUALIZER_CUSTOM
            },
            deps.openEqualizer,
        )
        Toggle(Strings.CLOSE_TO_TRAY, prefs.closeToTray, Strings.CLOSE_TO_TRAY_NOTE) { v -> settings.update { it.copy(closeToTray = v) } }
        Toggle(Strings.DYNAMIC_COLOR, prefs.dynamicColor) { v -> settings.update { it.copy(dynamicColor = v) } }
        Toggle(Strings.PURE_BLACK, prefs.pureBlack) { v -> settings.update { it.copy(pureBlack = v) } }
        IconColorSetting(prefs.iconColor) { c -> settings.update { it.copy(iconColor = c) } }
        Toggle(Strings.HIDE_EXPLICIT, prefs.hideExplicit) { v -> settings.update { it.copy(hideExplicit = v) } }
        Toggle(Strings.HIDE_VIDEO_SONGS, prefs.hideVideoSongs) { v -> settings.update { it.copy(hideVideoSongs = v) } }
        DownloadSettings()
        deps.sync?.let { SyncSettings(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconColorSetting(selected: IconColor, onSelect: (IconColor) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(Strings.ICON_COLOR, style = MaterialTheme.typography.bodyLarge)
        Note(Strings.ICON_COLOR_NOTE)
        // Back by the padding around each choice, so that the first icon lines up with the text.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp).offset(x = (-12).dp)) {
            IconColor.entries.forEach { color ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .selectable(selected = color == selected, role = Role.RadioButton) { onSelect(color) }
                        .padding(8.dp),
                ) {
                    val ring = if (color == selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    Image(
                        painterResource(color.image),
                        contentDescription = null,
                        modifier = Modifier.border(2.dp, ring, RoundedCornerShape(18.dp)).padding(4.dp).size(64.dp),
                    )
                    Text(color.label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private val IconColor.label: String
    get() = when (this) {
        IconColor.CORAL -> Strings.ICON_CORAL
        IconColor.RED -> Strings.ICON_RED
        IconColor.VIOLET -> Strings.ICON_VIOLET
        IconColor.BLUE -> Strings.ICON_BLUE
        IconColor.TURQUOISE -> Strings.ICON_TURQUOISE
        IconColor.GREEN -> Strings.ICON_GREEN
        IconColor.WHITE -> Strings.ICON_WHITE
    }

@Composable
private fun Setting(label: String, value: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Note(value)
    }
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Toggle(label: String, checked: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            note?.let { Note(it) }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
