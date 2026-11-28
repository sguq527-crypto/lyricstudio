package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.StudioProject
import com.example.model.VisualizerStyle
import com.example.ui.theme.AmberBeat
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLive

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EffectsTabPanel(
    project: StudioProject,
    onVisualizerStyleChange: (VisualizerStyle) -> Unit,
    onBeatPulseChange: (Float) -> Unit,
    onParticleIntensityChange: (Float) -> Unit,
    onSpotlightIntensityChange: (Float) -> Unit,
    onGlitchIntensityChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Audio Spectrum Visualizer", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VisualizerStyle.entries.forEach { style ->
                FilterChip(
                    selected = project.visualizerStyle == style,
                    onClick = { onVisualizerStyleChange(style) },
                    label = { Text(style.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricCyan
                    ),
                    modifier = Modifier.testTag("visualizer_${style.name}")
                )
            }
        }

        EffectSliderRow(
            label = "Bass Beat Pulse & Zoom",
            value = project.beatPulseIntensity,
            range = 0f..1.35f,
            accent = ElectricCyan,
            onValueChange = onBeatPulseChange
        )

        EffectSliderRow(
            label = "Neon Spark Particles",
            value = project.particleIntensity,
            range = 0f..1f,
            accent = CoralPulse,
            onValueChange = onParticleIntensityChange
        )

        EffectSliderRow(
            label = "Stage Spotlight Beam",
            value = project.spotlightIntensity,
            range = 0f..1f,
            accent = AmberBeat,
            onValueChange = onSpotlightIntensityChange
        )

        EffectSliderRow(
            label = "Beat Glitch & Scanlines",
            value = project.glitchIntensity,
            range = 0f..0.75f,
            accent = EmeraldLive,
            onValueChange = onGlitchIntensityChange
        )
    }
}

@Composable
private fun EffectSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
    }
}
