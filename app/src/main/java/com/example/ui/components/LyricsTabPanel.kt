package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.LyricAnimationStyle
import com.example.model.LyricLine
import com.example.model.LyricPosition
import com.example.model.StudioProject
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighlight

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsTabPanel(
    project: StudioProject,
    currentPositionMs: Long,
    tapSyncActiveIndex: Int?,
    onGenerateAiLyrics: (topic: String, genre: String, mood: String) -> Unit,
    onAddLyricLine: (String) -> Unit,
    onUpdateLyricLine: (id: String, text: String, startMs: Long, endMs: Long) -> Unit,
    onDeleteLyricLine: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
    onStartTapSync: () -> Unit,
    onTapSyncNext: () -> Unit,
    onStopTapSync: () -> Unit,
    onLyricStyleChange: (LyricAnimationStyle) -> Unit,
    onLyricPositionChange: (LyricPosition) -> Unit,
    onLyricFontScaleChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var topicInput by remember { mutableStateOf("") }
    var selectedGenre by remember { mutableStateOf("Synthpop") }
    var selectedMood by remember { mutableStateOf("Euphoric") }
    var newLineText by remember { mutableStateOf("") }
    var editingLine by remember { mutableStateOf<LyricLine?>(null) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // AI Songwriter Card
        Card(
            colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI Songwriter & Lyric Timer", style = MaterialTheme.typography.titleSmall)
                }

                OutlinedTextField(
                    value = topicInput,
                    onValueChange = { topicInput = it },
                    placeholder = { Text("Theme (e.g., midnight neon drive, chasing dreams)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_lyrics_topic_input")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Synthpop", "Hip-Hop", "R&B", "EDM", "Indie").forEach { genre ->
                        FilterChip(
                            selected = selectedGenre == genre,
                            onClick = { selectedGenre = genre },
                            label = { Text(genre) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Euphoric", "Dreamy", "Fierce", "Heartbreak").forEach { mood ->
                        FilterChip(
                            selected = selectedMood == mood,
                            onClick = { selectedMood = mood },
                            label = { Text(mood) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CoralPulse.copy(alpha = 0.2f),
                                selectedLabelColor = CoralPulse
                            )
                        )
                    }
                }

                Button(
                    onClick = { onGenerateAiLyrics(topicInput, selectedGenre, selectedMood) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_ai_lyrics_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate Synced Lyrics")
                }
            }
        }

        // Kinetic Lyric Style & Position Controls
        Text("Kinetic Lyric Animation", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LyricAnimationStyle.entries.forEach { style ->
                FilterChip(
                    selected = project.lyricStyle == style,
                    onClick = { onLyricStyleChange(style) },
                    label = { Text(style.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricCyan
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LyricPosition.entries.forEach { pos ->
                FilterChip(
                    selected = project.lyricPosition == pos,
                    onClick = { onLyricPositionChange(pos) },
                    label = { Text(pos.label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Lyric Size", style = MaterialTheme.typography.labelLarge)
                Text("${(project.lyricFontScale * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            }
            Slider(
                value = project.lyricFontScale,
                onValueChange = onLyricFontScaleChange,
                valueRange = 0.7f..1.4f,
                colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
            )
        }

        // Live Tap-to-Sync & Manual Add
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tapSyncActiveIndex == null) {
                OutlinedButton(
                    onClick = onStartTapSync,
                    enabled = project.lyrics.isNotEmpty(),
                    border = BorderStroke(1.dp, CoralPulse),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("start_tap_sync_button")
                ) {
                    Icon(Icons.Default.TouchApp, contentDescription = null, tint = CoralPulse, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tap-to-Sync Live", color = CoralPulse)
                }
            } else {
                Button(
                    onClick = onTapSyncNext,
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPulse),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("tap_sync_stamp_button")
                ) {
                    Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Stamp Line ${tapSyncActiveIndex + 1}/${project.lyrics.size}")
                }
                TextButton(onClick = onStopTapSync) {
                    Text("Done")
                }
            }
        }

        // Add single lyric line
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newLineText,
                onValueChange = { newLineText = it },
                placeholder = { Text("Add a lyric line...") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("add_lyric_input")
            )
            Button(
                onClick = {
                    onAddLyricLine(newLineText)
                    newLineText = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceHighlight),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("add_lyric_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add lyric line", tint = ElectricCyan)
            }
        }

        // Timeline Lyric Lines List
        Text(
            text = "Lyric Cue Sheet (${project.lyrics.size} lines)",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        project.lyrics.forEachIndexed { idx, line ->
            val isActive = currentPositionMs in line.startMs..line.endMs
            val isTapTarget = tapSyncActiveIndex == idx
            Card(
                onClick = { onSeekTo(line.startMs) },
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isTapTarget -> CoralPulse.copy(alpha = 0.22f)
                        isActive -> ElectricCyan.copy(alpha = 0.16f)
                        else -> StudioSurfaceElevated
                    }
                ),
                border = BorderStroke(
                    1.dp,
                    when {
                        isTapTarget -> CoralPulse
                        isActive -> ElectricCyan
                        else -> StudioOutline
                    }
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${formatTimeMs(line.startMs)} → ${formatTimeMs(line.endMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isActive) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    IconButton(onClick = { editingLine = line }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit lyric line", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDeleteLyricLine(line.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete lyric line", tint = CoralPulse, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    editingLine?.let { target ->
        EditLyricLineDialog(
            line = target,
            maxDurationMs = project.durationMs,
            onDismiss = { editingLine = null },
            onSave = { newText, newStart, newEnd ->
                onUpdateLyricLine(target.id, newText, newStart, newEnd)
                editingLine = null
            }
        )
    }
}

@Composable
private fun EditLyricLineDialog(
    line: LyricLine,
    maxDurationMs: Long,
    onDismiss: () -> Unit,
    onSave: (String, Long, Long) -> Unit
) {
    var text by remember(line) { mutableStateOf(line.text) }
    var startSec by remember(line) { mutableStateOf(line.startMs / 1000f) }
    var endSec by remember(line) { mutableStateOf(line.endMs / 1000f) }
    val maxSec = (maxDurationMs / 1000f).coerceAtLeast(2f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Lyric Cue") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Lyric text") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Start: ${String.format("%.1fs", startSec)}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = startSec,
                    onValueChange = {
                        startSec = it.coerceAtMost(endSec - 0.3f)
                    },
                    valueRange = 0f..(maxSec - 0.5f).coerceAtLeast(0.5f)
                )
                Text("End: ${String.format("%.1fs", endSec)}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = endSec,
                    onValueChange = {
                        endSec = it.coerceAtLeast(startSec + 0.3f)
                    },
                    valueRange = 0.5f..maxSec
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(text, (startSec * 1000).toLong(), (endSec * 1000).toLong()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
