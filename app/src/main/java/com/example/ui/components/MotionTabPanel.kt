package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AvatarStyle
import com.example.model.StudioProject
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated

private data class ColorPairPreset(
    val name: String,
    val primary: Int,
    val accent: Int
)

private val COLOR_PAIR_PRESETS = listOf(
    ColorPairPreset("Cyber Neon", 0xFF00E5FF.toInt(), 0xFFFF4D8D.toInt()),
    ColorPairPreset("Solar Flare", 0xFFFFB300.toInt(), 0xFFFF3D57.toInt()),
    ColorPairPreset("Acid Mint", 0xFF00E676.toInt(), 0xFF7C4DFF.toInt()),
    ColorPairPreset("Violet Ice", 0xFFB388FF.toInt(), 0xFF18FFFF.toInt()),
    ColorPairPreset("Crimson Gold", 0xFFFF5252.toInt(), 0xFFFFD740.toInt())
)

@Composable
fun MotionTabPanel(
    project: StudioProject,
    onAvatarStyleChange: (AvatarStyle) -> Unit,
    onLipSyncSensitivityChange: (Float) -> Unit,
    onHeadBounceChange: (Float) -> Unit,
    onColorPairChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Lip-Sync Performer & Motion",
            style = MaterialTheme.typography.titleSmall
        )

        AvatarStyle.entries.forEach { style ->
            val selected = project.avatarStyle == style
            val icon = when (style) {
                AvatarStyle.CYBER_VOCALIST -> Icons.Default.RecordVoiceOver
                AvatarStyle.NEON_IDOL -> Icons.Default.Face
                AvatarStyle.HOLO_DJ -> Icons.Default.Headset
                AvatarStyle.LYRIC_ONLY -> Icons.Default.Subtitles
            }
            Card(
                onClick = { onAvatarStyleChange(style) },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) ElectricCyan.copy(alpha = 0.14f) else StudioSurfaceElevated
                ),
                border = BorderStroke(1.dp, if (selected) ElectricCyan else StudioOutline),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("avatar_style_${style.name}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(style.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            style.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Lip-Sync Mouth Reactivity", style = MaterialTheme.typography.labelLarge)
                Text("${(project.lipSyncSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            }
            Slider(
                value = project.lipSyncSensitivity,
                onValueChange = onLipSyncSensitivityChange,
                valueRange = 0.4f..1.7f,
                colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
            )
        }

        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Head & Body Beat Motion", style = MaterialTheme.typography.labelLarge)
                Text("${(project.headBounceIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = CoralPulse)
            }
            Slider(
                value = project.headBounceIntensity,
                onValueChange = onHeadBounceChange,
                valueRange = 0f..1.35f,
                colors = SliderDefaults.colors(thumbColor = CoralPulse, activeTrackColor = CoralPulse)
            )
        }

        Text("Neon Stage & Lip Color Palette", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            COLOR_PAIR_PRESETS.forEach { preset ->
                val isSelected = project.primaryColorInt == preset.primary && project.accentColorInt == preset.accent
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onColorPairChange(preset.primary, preset.accent) }
                        .padding(vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(preset.primary), Color(preset.accent))
                                )
                            )
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) Color.White else StudioOutline,
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = preset.name.split(" ").first(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
