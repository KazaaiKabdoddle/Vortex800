package com.vortex800.dash.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vortex800.dash.repository.CsvReplayState

@Composable
internal fun CsvReplayBar(
    state: CsvReplayState,
    onPlayPause: (Boolean) -> Unit,
    onStep: (Int) -> Unit,
    onSpeed: (Int) -> Unit,
    onSeek: (Int) -> Unit,
    onExit: () -> Unit,
) {
    if (!state.isReplayActive) return
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                    Text("REPLAY", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
                }
                Text(state.replayFileName, Modifier.weight(1f), maxLines = 1, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall)
                IconButton(onClick = onExit) { Text("✕", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Black) }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { onPlayPause(!state.isPlaying) }) { Text(if (state.isPlaying) "Ⅱ" else "▶") }
                Button(onClick = { onStep(-1) }) { Text("◀|") }
                Button(onClick = { onStep(1) }) { Text("|▶") }
                listOf(1, 2, 5, 10).forEach { speed ->
                    FilterChip(selected = state.playbackSpeed == speed, onClick = { onSpeed(speed) }, label = { Text("${speed}x") })
                }
            }
            Slider(
                value = state.currentIndex.toFloat(),
                onValueChange = { onSeek(it.toInt()) },
                valueRange = 0f..(state.totalFrames - 1).coerceAtLeast(1).toFloat(),
                enabled = state.totalFrames > 1,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${formatReplayTime(state.elapsedSec)} / ${formatReplayTime(state.totalDurationSec)}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text("${state.currentIndex + 1}/${state.totalFrames} frames", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

internal fun formatReplayTime(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    return "%02d:%02d".format(total / 60, total % 60)
}
