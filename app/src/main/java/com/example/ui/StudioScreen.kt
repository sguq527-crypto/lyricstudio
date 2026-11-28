package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AiTaskState
import com.example.model.StudioTab
import com.example.model.VideoAspectRatio
import com.example.ui.components.AudioTabPanel
import com.example.ui.components.EffectsTabPanel
import com.example.ui.components.ExportProgressDialog
import com.example.ui.components.LyricsTabPanel
import com.example.ui.components.MotionTabPanel
import com.example.ui.components.ProjectsLibraryDialog
import com.example.ui.components.RenameProjectDialog
import com.example.ui.components.StagePreviewPane
import com.example.ui.components.StageTabPanel
import com.example.ui.theme.CoralPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.StudioCanvas
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated

@Composable
fun StudioScreen(
    viewModel: StudioViewModel = viewModel()
) {
    val project by viewModel.project.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val currentPositionMs by viewModel.currentPositionMs.collectAsStateWithLifecycle()
    val durationMs by viewModel.durationMs.collectAsStateWithLifecycle()
    val envelopes by viewModel.envelopes.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val micLevel by viewModel.micLevel.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val tapSyncIndex by viewModel.tapSyncActiveIndex.collectAsStateWithLifecycle()

    var showProjectsDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var isFullscreenPreview by remember { mutableStateOf(false) }

    val currentEnvelope = remember(currentPositionMs, envelopes) {
        viewModel.envelopeAt(currentPositionMs)
    }

    Scaffold(
        containerColor = StudioCanvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            StudioTopBar(
                projectTitle = project.title,
                aspectRatio = project.aspectRatio,
                onOpenProjects = { showProjectsDialog = true },
                onRenameClick = { showRenameDialog = true },
                onCycleAspectRatio = {
                    val entries = VideoAspectRatio.entries
                    val next = entries[(entries.indexOf(project.aspectRatio) + 1) % entries.size]
                    viewModel.setAspectRatio(next)
                },
                onExportClick = { viewModel.exportSongVideo() }
            )
        },
        bottomBar = {
            StudioCreatorNavBar(
                selectedTab = selectedTab,
                onSelectTab = viewModel::selectTab
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AiStatusBanner(
                aiState = aiState,
                onDismiss = viewModel::dismissAiStatus
            )

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val isWideLayout = maxWidth >= 700.dp

                if (isWideLayout) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StagePreviewPane(
                            project = project,
                            isPlaying = isPlaying,
                            currentPositionMs = currentPositionMs,
                            durationMs = durationMs,
                            envelopes = envelopes,
                            currentEnvelope = currentEnvelope,
                            assetCache = viewModel.assetCache,
                            isFullscreen = isFullscreenPreview,
                            onToggleFullscreen = { isFullscreenPreview = !isFullscreenPreview },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSeekTo = viewModel::seekTo,
                            onSkipBy = viewModel::skipBy,
                            modifier = Modifier
                                .weight(0.52f)
                                .fillMaxHeight()
                        )

                        Surface(
                            color = StudioSurface,
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                            border = BorderStroke(1.dp, StudioOutline),
                            modifier = Modifier
                                .weight(0.48f)
                                .fillMaxHeight()
                        ) {
                            CreatorTabContent(
                                selectedTab = selectedTab,
                                project = project,
                                currentPositionMs = currentPositionMs,
                                isRecording = isRecording,
                                micLevel = micLevel,
                                tapSyncIndex = tapSyncIndex,
                                viewModel = viewModel,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        StagePreviewPane(
                            project = project,
                            isPlaying = isPlaying,
                            currentPositionMs = currentPositionMs,
                            durationMs = durationMs,
                            envelopes = envelopes,
                            currentEnvelope = currentEnvelope,
                            assetCache = viewModel.assetCache,
                            isFullscreen = isFullscreenPreview,
                            onToggleFullscreen = { isFullscreenPreview = !isFullscreenPreview },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSeekTo = viewModel::seekTo,
                            onSkipBy = viewModel::skipBy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.46f)
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Surface(
                            color = StudioSurface,
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                            border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.54f)
                        ) {
                            CreatorTabContent(
                                selectedTab = selectedTab,
                                project = project,
                                currentPositionMs = currentPositionMs,
                                isRecording = isRecording,
                                micLevel = micLevel,
                                tapSyncIndex = tapSyncIndex,
                                viewModel = viewModel,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProjectsDialog) {
        ProjectsLibraryDialog(
            projects = savedProjects,
            activeProjectId = project.id,
            onDismiss = { showProjectsDialog = false },
            onCreateNew = viewModel::createNewProject,
            onSelectProject = viewModel::openProject,
            onDeleteProject = viewModel::deleteProject
        )
    }

    if (showRenameDialog) {
        RenameProjectDialog(
            currentTitle = project.title,
            onDismiss = { showRenameDialog = false },
            onConfirm = viewModel::renameProject
        )
    }

    ExportProgressDialog(
        exportState = exportState,
        onDismiss = viewModel::dismissExportDialog
    )
}

@Composable
private fun StudioTopBar(
    projectTitle: String,
    aspectRatio: VideoAspectRatio,
    onOpenProjects: () -> Unit,
    onRenameClick: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onExportClick: () -> Unit
) {
    Surface(
        color = StudioCanvas,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenProjects,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("projects_button")
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Open studio projects",
                    tint = ElectricCyan
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onRenameClick)
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Text(
                    text = projectTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Rename project",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
            }

            Surface(
                onClick = onCycleAspectRatio,
                color = StudioSurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("aspect_ratio_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = aspectRatio.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = onExportClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("export_mp4_button")
            ) {
                Icon(Icons.Default.MovieCreation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("Export", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AiStatusBanner(
    aiState: AiTaskState,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = aiState !is AiTaskState.Idle) {
        val (bgColor, borderColor, textColor) = when (aiState) {
            is AiTaskState.Loading -> Triple(
                ElectricCyan.copy(alpha = 0.14f),
                ElectricCyan,
                ElectricCyan
            )
            is AiTaskState.Success -> Triple(
                EmeraldLive.copy(alpha = 0.14f),
                EmeraldLive,
                EmeraldLive
            )
            is AiTaskState.Error -> Triple(
                CoralPulse.copy(alpha = 0.16f),
                CoralPulse,
                CoralPulse
            )
            is AiTaskState.Idle -> Triple(Color.Transparent, Color.Transparent, Color.Transparent)
        }

        Surface(
            color = bgColor,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (aiState is AiTaskState.Loading) {
                    CircularProgressIndicator(
                        color = ElectricCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = when (aiState) {
                        is AiTaskState.Loading -> aiState.label
                        is AiTaskState.Success -> aiState.message
                        is AiTaskState.Error -> aiState.message
                        is AiTaskState.Idle -> ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (aiState !is AiTaskState.Loading) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss status",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorTabContent(
    selectedTab: StudioTab,
    project: com.example.model.StudioProject,
    currentPositionMs: Long,
    isRecording: Boolean,
    micLevel: Float,
    tapSyncIndex: Int?,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    when (selectedTab) {
        StudioTab.AUDIO -> AudioTabPanel(
            project = project,
            isRecording = isRecording,
            micLevel = micLevel,
            onImportAudioUri = viewModel::importAudioUri,
            onToggleMicRecording = viewModel::toggleMicRecording,
            onSelectDemoTrack = viewModel::selectDemoTrack,
            onBpmChange = viewModel::setBpm,
            onAnalyzeAudioWithAi = viewModel::analyzeAudioWithAi,
            modifier = modifier
        )

        StudioTab.LYRICS -> LyricsTabPanel(
            project = project,
            currentPositionMs = currentPositionMs,
            tapSyncActiveIndex = tapSyncIndex,
            onGenerateAiLyrics = viewModel::generateAiLyrics,
            onAddLyricLine = viewModel::addLyricLine,
            onUpdateLyricLine = viewModel::updateLyricLine,
            onDeleteLyricLine = viewModel::deleteLyricLine,
            onSeekTo = viewModel::seekTo,
            onStartTapSync = viewModel::startTapSyncMode,
            onTapSyncNext = viewModel::tapSyncNextLine,
            onStopTapSync = viewModel::stopTapSyncMode,
            onLyricStyleChange = viewModel::setLyricStyle,
            onLyricPositionChange = viewModel::setLyricPosition,
            onLyricFontScaleChange = viewModel::setLyricFontScale,
            modifier = modifier
        )

        StudioTab.MOTION -> MotionTabPanel(
            project = project,
            onAvatarStyleChange = viewModel::setAvatarStyle,
            onLipSyncSensitivityChange = viewModel::setLipSyncSensitivity,
            onHeadBounceChange = viewModel::setHeadBounceIntensity,
            onColorPairChange = viewModel::setThemeColors,
            modifier = modifier
        )

        StudioTab.STAGE -> StageTabPanel(
            project = project,
            onBackgroundModeChange = viewModel::setBackgroundMode,
            onCustomBackgroundSelected = viewModel::setCustomBackgroundImage,
            onBackgroundDimChange = viewModel::setBackgroundDim,
            onRunAiVisualDirector = viewModel::runAiVisualDirector,
            modifier = modifier
        )

        StudioTab.EFFECTS -> EffectsTabPanel(
            project = project,
            onVisualizerStyleChange = viewModel::setVisualizerStyle,
            onBeatPulseChange = viewModel::setBeatPulseIntensity,
            onParticleIntensityChange = viewModel::setParticleIntensity,
            onSpotlightIntensityChange = viewModel::setSpotlightIntensity,
            onGlitchIntensityChange = viewModel::setGlitchIntensity,
            modifier = modifier
        )
    }
}

@Composable
private fun StudioCreatorNavBar(
    selectedTab: StudioTab,
    onSelectTab: (StudioTab) -> Unit
) {
    NavigationBar(
        containerColor = StudioSurface,
        tonalElevation = 0.dp,
        modifier = Modifier
            .background(StudioSurface)
            .navigationBarsPadding()
    ) {
        StudioTab.entries.forEach { tab ->
            val icon = when (tab) {
                StudioTab.AUDIO -> Icons.Default.MusicNote
                StudioTab.LYRICS -> Icons.Default.Lyrics
                StudioTab.MOTION -> Icons.Default.RecordVoiceOver
                StudioTab.STAGE -> Icons.Default.Wallpaper
                StudioTab.EFFECTS -> Icons.Default.AutoFixHigh
            }
            NavigationBarItem(
                selected = selectedTab == tab,
                onClick = { onSelectTab(tab) },
                icon = { Icon(icon, contentDescription = tab.label) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = ElectricCyan,
                    selectedTextColor = ElectricCyan,
                    indicatorColor = ElectricCyan.copy(alpha = 0.16f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag("nav_tab_${tab.name}")
            )
        }
    }
}
