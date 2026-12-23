package com.noagenda.archive.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noagenda.archive.data.prefs.AppThemeMode
import com.noagenda.archive.data.prefs.AutoAdvanceMode
import com.noagenda.archive.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Player Settings",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            )

            Text("RESUME & LAUNCH", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            SettingSwitchRow(
                title = "Remember Playback Position",
                subtitle = "Save exact timestamp for every episode as you listen",
                checked = prefs.rememberPosition,
                onCheckedChange = { viewModel.setRememberPosition(it) }
            )
            SettingSwitchRow(
                title = "Return to Last Episode on Launch",
                subtitle = "Automatically restore your last episode & position when launching the app",
                checked = prefs.restoreLastEpisodeOnLaunch,
                onCheckedChange = { viewModel.setRestoreOnLaunch(it) }
            )
            SettingSwitchRow(
                title = "Auto-Play on Launch",
                subtitle = "Start playing immediately on launch instead of pausing ready to resume",
                checked = prefs.autoPlayOnLaunch,
                onCheckedChange = { viewModel.setAutoPlayOnLaunch(it) }
            )

            Text("Smart Rewind after Pause", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 2, 5, 10).forEach { sec ->
                    FilterChip(
                        selected = prefs.smartRewindSeconds == sec,
                        onClick = { viewModel.setSmartRewindSeconds(sec) },
                        label = { Text(if (sec == 0) "Off" else "${sec}s") }
                    )
                }
            }

            HorizontalDivider()

            Text("AUDIO & SKIP CONTROLS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            SettingSwitchRow(
                title = "Skip Silence",
                subtitle = "Automatically trim dead air during long episodes",
                checked = prefs.skipSilence,
                onCheckedChange = { viewModel.playerController.setSkipSilence(it) }
            )
            SettingSwitchRow(
                title = "Voice Boost (+6.5 dB)",
                subtitle = "Boost vocal loudness for noisy environments",
                checked = prefs.volumeBoost,
                onCheckedChange = { viewModel.playerController.setVolumeBoost(it) }
            )

            Text("Skip Backward", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30, 60).forEach { sec ->
                    FilterChip(
                        selected = prefs.skipBackSeconds == sec,
                        onClick = { viewModel.setSkipBackSeconds(sec) },
                        label = { Text("${sec}s") }
                    )
                }
            }

            Text("Skip Forward", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 45, 60).forEach { sec ->
                    FilterChip(
                        selected = prefs.skipForwardSeconds == sec,
                        onClick = { viewModel.setSkipForwardSeconds(sec) },
                        label = { Text("${sec}s") }
                    )
                }
            }

            HorizontalDivider()

            Text("CONTINUOUS PLAYBACK", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            AutoAdvanceMode.entries.forEach { mode ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mode.label, style = MaterialTheme.typography.titleSmall)
                        Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilterChip(
                        selected = prefs.autoAdvanceMode == mode,
                        onClick = { viewModel.setAutoAdvanceMode(mode) },
                        label = { Text(if (prefs.autoAdvanceMode == mode) "Selected" else "Use") }
                    )
                }
            }

            HorizontalDivider()

            Text("APPEARANCE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = prefs.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }

            HorizontalDivider()

            Button(
                onClick = {
                    viewModel.refreshArchiveAndRss()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Resync Archive & Podcasting 2.0 Feed")
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
