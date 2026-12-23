/**
 * Vegas desktop: the equalizer, with ready-made settings and one slider per band. Changes are heard right away.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.dialogs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.playback.EqualizerPreset
import dev.alextorres.vegas.desktop.playback.EqualizerSettings
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.screens.ChoiceChip
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerDialog(settings: EqualizerSettings, onChange: ((EqualizerSettings) -> EqualizerSettings) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(Strings.EQUALIZER, Modifier.weight(1f))
                Switch(settings.enabled, { on -> onChange { it.copy(enabled = on) } }, Modifier.semantics { contentDescription = Strings.EQUALIZER })
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val preset = EqualizerPreset.of(settings)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Choosing something turns the equalizer on: nobody moves a slider to hear no change.
                    EqualizerPreset.entries.forEach { p ->
                        ChoiceChip(p.label, selected = settings.enabled && p == preset) { onChange { EqualizerSettings(true, p.gains) } }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    EqualizerSettings.BANDS.forEachIndexed { band, frequency ->
                        Band(frequency, settings.gain(band), settings.enabled) { gain -> onChange { it.copy(enabled = true).withGain(band, gain) } }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(Strings.DONE) } },
    )
}

@Composable
private fun Band(frequency: Int, gain: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val name = Strings.frequency(frequency)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.width(46.dp)) {
        Text(Strings.decibels(gain), style = MaterialTheme.typography.labelMedium, color = if (enabled) colors.onSurface else colors.onSurfaceVariant, maxLines = 1)
        GainSlider(gain, enabled, name, onChange)
        Text(name, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1)
    }
}

/** Upright slider in whole decibels: drag, click, or arrow keys once it has the focus. */
@Composable
private fun GainSlider(gain: Float, enabled: Boolean, label: String, onChange: (Float) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val color = if (enabled) colors.primary else colors.onSurfaceVariant
    val rest = colors.onSurface.copy(alpha = 0.24f)
    val max = EqualizerSettings.MAX_GAIN
    val current by rememberUpdatedState(gain)
    val change by rememberUpdatedState(onChange)
    var focused by remember { mutableStateOf(false) }

    fun set(value: Float) {
        val rounded = value.coerceIn(-max, max).roundToInt().toFloat()
        if (rounded != current) change(rounded)
    }
    Canvas(
        Modifier
            .width(40.dp)
            .height(170.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(gain, -max..max)
                setProgress { set(it); true }
            }.onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                val step = when (e.key) {
                    Key.DirectionUp -> 1
                    Key.DirectionDown -> -1
                    else -> return@onKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) set(current + step)
                true
            }.focusable()
            .pointerInput(Unit) {
                val margin = THUMB.toPx()

                fun gainAt(y: Float) = max - (y - margin) / (size.height - 2 * margin) * 2 * max
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    set(gainAt(down.position.y))
                    drag(down.id) {
                        it.consume()
                        set(gainAt(it.position.y))
                    }
                }
            },
    ) {
        val margin = THUMB.toPx()
        val line = 4.dp.toPx()
        val left = (size.width - line) / 2
        val middle = size.height / 2
        val y = margin + (max - gain) / (2 * max) * (size.height - 2 * margin)
        val radius = CornerRadius(line / 2)
        drawRoundRect(rest, Offset(left, margin), Size(line, size.height - 2 * margin), radius)
        drawRoundRect(color, Offset(left, minOf(y, middle)), Size(line, kotlin.math.abs(y - middle)), radius)
        if (focused) drawCircle(color.copy(alpha = 0.3f), margin * 1.6f, Offset(size.width / 2, y))
        drawCircle(color, margin, Offset(size.width / 2, y))
    }
}

/** Radius of the handle. */
private val THUMB = 8.dp
