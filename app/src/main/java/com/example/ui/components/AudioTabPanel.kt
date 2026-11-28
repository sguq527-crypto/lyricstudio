package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.audio.BUILTIN_DEMO_TRACKS
import com.example.audio.DemoTrackSpec
import com.example.model.AudioSourceType
import com.example.model.StudioProject
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighlight

@Composable
fun AudioTabPanel(
    project: StudioProject,
    isRecording: Boolean,
    micLevel: Float,
    onImportAudioUri: (Uri) -> Unit,
    onToggleMicRecording: () -> Unit,
    onSelectDemoTrack: (DemoTrackSpec) -> Unit,
    onBpmChange: (Int) -> Unit,
    onAnalyzeAudioWithAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var micPermissionDenied by remember { mutableStateOf(false) }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> uri?.let(onImportAudioUri) }
    )

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                micPermissionDenied = false
                onToggleMicRecording()
            } else {
                micPermissionDenied = true
            }
        }
    )

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Active track summary card
        Card(
            colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
            border = BorderStroke(1.dp, StudioOutline),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ElectricCyan.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.audioTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${formatTimeMs(project.durationMs)} • ${project.bpm} BPM • Lip-sync active",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Import & Record Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    audioPickerLauncher.launch(arrayOf("audio/*"))
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("import_audio_button")
            ) {
                Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Import Song")
            }

            FilledTonalButton(
                onClick = {
                    if (isRecording) {
                        onToggleMicRecording()
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            onToggleMicRecording()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isRecording) CoralPulse else StudioSurfaceHighlight,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("record_vocal_button")
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isRecording) "Stop Rec" else "Record Mic")
            }
        }

        if (isRecording) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CoralPulse.copy(alpha = 0.14f)),
                border = BorderStroke(1.dp, CoralPulse)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Recording vocal track... Sing or speak into mic",
                        style = MaterialTheme.typography.labelLarge,
                        color = CoralPulse
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { micLevel },
                        color = CoralPulse,
                        trackColor = StudioSurfaceHighlight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                    )
                }
            }
        }

        if (micPermissionDenied) {
            Text(
                text = "Microphone permission is needed to record vocals. You can still import any song file or use studio beats.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }

        // Gemini AI Audio-to-Lyrics / Beat Analysis CTA
        OutlinedButton(
            onClick = onAnalyzeAudioWithAi,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("ai_transcribe_audio_button")
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("AI Listen & Sync Lyrics + BPM", color = ElectricCyan)
        }

        // Tempo / BPM fine-tune
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Beat Tempo (Head Bob & Pulse)", style = MaterialTheme.typography.labelLarge)
                Text("${project.bpm} BPM", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            }
            Slider(
                value = project.bpm.toFloat(),
                onValueChange = { onBpmChange(it.toInt()) },
                valueRange = 60f..180f,
                colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
            )
        }

        // Built-in Studio Backing Beats
        Text(
            text = "Built-in Studio Backing Tracks",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        BUILTIN_DEMO_TRACKS.forEach { spec ->
            val selected = project.audioSourceType == AudioSourceType.DEMO_BEAT && project.audioUriOrPath == spec.id
            Card(
                onClick = { onSelectDemoTrack(spec) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) ElectricCyan.copy(alpha = 0.14f) else StudioSurfaceElevated
                ),
                border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioOutline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("demo_track_${spec.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(spec.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${spec.styleTag} • ${spec.durationMs / 1000}s synthesized beat",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Text("ACTIVE", style = MaterialTheme.typography.labelMedium, color = EmeraldLive)
                    }
                }
            }
        }
    }
}
