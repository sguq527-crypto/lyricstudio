package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.AudioFrameEnvelope
import com.example.model.StudioProject
import com.example.render.StageAssetCache
import com.example.render.StageFrameRenderer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import java.util.Locale

@Composable
fun StagePreviewPane(
    project: StudioProject,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    envelopes: List<AudioFrameEnvelope>,
    currentEnvelope: AudioFrameEnvelope,
    assetCache: StageAssetCache,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Aspect-ratio locked live stage viewport
        Box(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(project.aspectRatio.ratio)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.dp, StudioOutline, RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .clickable(onClick = onTogglePlayPause)
                    .testTag("stage_preview_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawIntoCanvas { canvas ->
                        StageFrameRenderer.drawFrame(
                            canvas = canvas.nativeCanvas,
                            width = size.width.toInt(),
                            height = size.height.toInt(),
                            project = project,
                            timeMs = currentPositionMs,
                            envelope = currentEnvelope,
                            assetCache = assetCache
                        )
                    }
                }

                // Top-left live indicator + BPM chip
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = Color(0xAA0A0B14),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${project.bpm} BPM • ${project.aspectRatio.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Top-right fullscreen toggle
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("fullscreen_preview_button")
                ) {
                    Surface(
                        color = Color(0xAA0A0B14),
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen preview",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Center subtle play indicator when paused
                if (!isPlaying) {
                    Surface(
                        color = Color(0xBB0A0B14),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(56.dp)
                            .border(1.5.dp, ElectricCyan.copy(alpha = 0.7f), CircleShape)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Play preview",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Transport & Scrubbable Waveform Bar
        TransportWaveformBar(
            isPlaying = isPlaying,
            currentPositionMs = currentPositionMs,
            durationMs = durationMs,
            envelopes = envelopes,
            primaryColor = Color(project.primaryColorInt),
            accentColor = Color(project.accentColorInt),
            onTogglePlayPause = onTogglePlayPause,
            onSeekTo = onSeekTo,
            onSkipBy = onSkipBy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        )
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = onToggleFullscreen,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            BackHandler { onToggleFullscreen() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(project.aspectRatio.ratio)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { canvas ->
                            StageFrameRenderer.drawFrame(
                                canvas = canvas.nativeCanvas,
                                width = size.width.toInt(),
                                height = size.height.toInt(),
                                project = project,
                                timeMs = currentPositionMs,
                                envelope = currentEnvelope,
                                assetCache = assetCache
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onToggleFullscreen,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = "Exit fullscreen",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun TransportWaveformBar(
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    envelopes: List<AudioFrameEnvelope>,
    primaryColor: Color,
    accentColor: Color,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, StudioOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onSkipBy(-5000L) },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Replay5,
                    contentDescription = "Rewind 5 seconds",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Surface(
                onClick = onTogglePlayPause,
                color = primaryColor,
                shape = CircleShape,
                modifier = Modifier
                    .size(42.dp)
                    .testTag("transport_play_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color(0xFF041016),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            IconButton(
                onClick = { onSkipBy(5000L) },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Forward5,
                    contentDescription = "Forward 5 seconds",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Interactive scrubbable waveform canvas
            Column(modifier = Modifier.weight(1f)) {
                val safeDur = durationMs.coerceAtLeast(1L)
                val progress = (currentPositionMs.toFloat() / safeDur).coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .pointerInput(safeDur) {
                            detectTapGestures { offset ->
                                val ratio = (offset.x / size.width).coerceIn(0f, 1f)
                                onSeekTo((ratio * safeDur).toLong())
                            }
                        }
                        .testTag("waveform_seekbar")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val barCount = 56
                        val gap = size.width / barCount
                        val barW = (gap * 0.58f).coerceAtLeast(2f)
                        val midY = size.height / 2f

                        for (i in 0 until barCount) {
                            val norm = i.toFloat() / barCount
                            val envAmp = if (envelopes.isNotEmpty()) {
                                val envIdx = (norm * (envelopes.size - 1)).toInt().coerceIn(0, envelopes.lastIndex)
                                envelopes[envIdx].rms
                            } else {
                                0.3f
                            }
                            val h = (size.height * (0.18f + envAmp * 0.78f)).coerceAtMost(size.height)
                            val x = i * gap + (gap - barW) / 2f
                            val isPassed = norm <= progress
                            drawRoundRect(
                                color = if (isPassed) primaryColor else Color(0xFF2D324D),
                                topLeft = Offset(x, midY - h / 2f),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                            )
                        }

                        // Playhead needle
                        val headX = progress * size.width
                        drawLine(
                            color = accentColor,
                            start = Offset(headX, 0f),
                            end = Offset(headX, size.height),
                            strokeWidth = 3f
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTimeMs(currentPositionMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = primaryColor
                    )
                    Text(
                        text = formatTimeMs(durationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = (ms % 1000L) / 100L
    return String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
}
