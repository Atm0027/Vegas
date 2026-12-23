/**
 * Vegas desktop: «Temporizador de apagado».
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import dev.alextorres.vegas.desktop.playback.SleepState
import dev.alextorres.vegas.desktop.playback.SleepTimer
import dev.alextorres.vegas.desktop.ui.Strings
import dev.alextorres.vegas.desktop.ui.screens.ChoiceChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerDialog(timer: SleepTimer, onDismiss: () -> Unit) {
    val state by timer.state.collectAsState()

    fun choose(action: () -> Unit) {
        action()
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.SLEEP_TIMER) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(Strings.sleepStatus(state) ?: Strings.SLEEP_EXPLAIN, style = MaterialTheme.typography.bodyLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SleepTimer.OPTIONS.forEach { minutes ->
                        ChoiceChip(Strings.minutes(minutes), selected = false) { choose { timer.start(minutes) } }
                    }
                    ChoiceChip(Strings.SLEEP_END_OF_SONG, selected = state == SleepState.EndOfSong) { choose(timer::stopAtEndOfSong) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(Strings.CLOSE) } },
        dismissButton = {
            if (state != SleepState.Off) TextButton(onClick = { choose(timer::cancel) }) { Text(Strings.SLEEP_CANCEL) }
        },
    )
}
