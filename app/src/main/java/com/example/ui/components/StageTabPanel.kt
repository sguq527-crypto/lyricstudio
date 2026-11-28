package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BackgroundMode
import com.example.model.StudioProject
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceElevated

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StageTabPanel(
    project: StudioProject,
    onBackgroundModeChange: (BackgroundMode) -> Unit,
    onCustomBackgroundSelected: (Uri) -> Unit,
    onBackgroundDimChange: (Float) -> Unit,
    onRunAiVisualDirector: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var directorPrompt by remember { mutableStateOf("") }

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onCustomBackgroundSelected) }
    )

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // AI Visual Director Card
        Card(
            colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
            border = BorderStroke(1.dp, CoralPulse.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = CoralPulse, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI Visual Stage Director", style = MaterialTheme.typography.titleSmall)
                }
                OutlinedTextField(
                    value = directorPrompt,
                    onValueChange = { directorPrompt = it },
                    placeholder = { Text("Vibe (e.g., Tokyo cyber club, dreamy golden sunset)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onRunAiVisualDirector(directorPrompt) },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPulse),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ai_visual_director_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Auto-Style Stage & Motion")
                }
            }
        }

        // Curated Studio Art Backdrops
        Text("Stage Artwork Backdrops", style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val presets = listOf(
                Triple(BackgroundMode.PRESET_NEON_CYBER, R.drawable.img_stage_neon_cyber, "Cyber"),
                Triple(BackgroundMode.PRESET_SUNSET_SYNTH, R.drawable.img_stage_sunset_synth, "Synth"),
                Triple(BackgroundMode.PRESET_VELVET_STUDIO, R.drawable.img_stage_velvet_studio, "Studio")
            )
            presets.forEach { (mode, resId, label) ->
                val selected = project.backgroundMode == mode
                Card(
                    onClick = { onBackgroundModeChange(mode) },
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) ElectricCyan else StudioOutline),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(104.dp)
                        .testTag("bg_preset_${mode.name}")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = resId),
                            contentDescription = label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC060710))
                                    )
                                )
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) ElectricCyan else Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        // Procedural Motion Shaders
        Text("Live Animated Motion Backdrops", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                BackgroundMode.SHADER_AURORA,
                BackgroundMode.SHADER_CYBER_GRID,
                BackgroundMode.SHADER_PLASMA
            ).forEach { mode ->
                val selected = project.backgroundMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onBackgroundModeChange(mode) },
                    label = { Text(mode.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                        selectedLabelColor = ElectricCyan
                    ),
                    modifier = Modifier.testTag("bg_shader_${mode.name}")
                )
            }
        }

        // Custom Background Photo Picker
        OutlinedButton(
            onClick = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            border = BorderStroke(
                1.dp,
                if (project.backgroundMode == BackgroundMode.CUSTOM_IMAGE) ElectricCyan else StudioOutline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("pick_custom_background_button")
        ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                if (project.backgroundMode == BackgroundMode.CUSTOM_IMAGE) "Change Custom Photo Background"
                else "Upload Custom Background Photo"
            )
        }

        // Backdrop Dimmer
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Backdrop Contrast Dim", style = MaterialTheme.typography.labelLarge)
                Text("${(project.backgroundDim * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            }
            Slider(
                value = project.backgroundDim,
                onValueChange = onBackgroundDimChange,
                valueRange = 0f..0.8f,
                colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
            )
        }
    }
}
