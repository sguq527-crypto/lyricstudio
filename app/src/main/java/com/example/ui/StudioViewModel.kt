package com.example.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioEngine
import com.example.audio.BUILTIN_DEMO_TRACKS
import com.example.audio.DemoTrackSpec
import com.example.data.ai.AiStudioService
import com.example.data.local.AppDatabase
import com.example.data.local.StudioProjectRepository
import com.example.model.AiTaskState
import com.example.model.AudioFrameEnvelope
import com.example.model.AudioSourceType
import com.example.model.AvatarStyle
import com.example.model.BackgroundMode
import com.example.model.ExportState
import com.example.model.LyricAnimationStyle
import com.example.model.LyricLine
import com.example.model.LyricPosition
import com.example.model.StudioProject
import com.example.model.StudioTab
import com.example.model.VideoAspectRatio
import com.example.model.VisualizerStyle
import com.example.render.StageAssetCache
import com.example.render.VideoExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "StudioViewModel"

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = StudioProjectRepository(
        AppDatabase.getInstance(application).studioProjectDao()
    )
    private val audioEngine = AudioEngine(application)
    private val aiService = AiStudioService()
    private val videoExporter = VideoExporter(application)
    val assetCache = StageAssetCache(application)

    val savedProjects: StateFlow<List<StudioProject>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _project = MutableStateFlow(StudioProject())
    val project: StateFlow<StudioProject> = _project.asStateFlow()

    private val _selectedTab = MutableStateFlow(StudioTab.AUDIO)
    val selectedTab: StateFlow<StudioTab> = _selectedTab.asStateFlow()

    private val _aiState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiState: StateFlow<AiTaskState> = _aiState.asStateFlow()

    private val _exportState = MutableStateFlow<ExportState>(ExportState.Idle)
    val exportState: StateFlow<ExportState> = _exportState.asStateFlow()

    private val _tapSyncActiveIndex = MutableStateFlow<Int?>(null)
    val tapSyncActiveIndex: StateFlow<Int?> = _tapSyncActiveIndex.asStateFlow()

    val isPlaying: StateFlow<Boolean> = audioEngine.isPlaying
    val currentPositionMs: StateFlow<Long> = audioEngine.currentPositionMs
    val durationMs: StateFlow<Long> = audioEngine.durationMs
    val envelopes: StateFlow<List<AudioFrameEnvelope>> = audioEngine.envelopes
    val isRecording: StateFlow<Boolean> = audioEngine.isRecording
    val micLevel: StateFlow<Float> = audioEngine.micLevel

    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            val initial = repository.getOrCreateInitialProject()
            _project.value = initial
            loadProjectAudio(initial)
        }
    }

    fun selectTab(tab: StudioTab) {
        _selectedTab.value = tab
    }

    fun togglePlayPause() {
        audioEngine.togglePlayPause(viewModelScope)
    }

    fun seekTo(ms: Long) {
        audioEngine.seekTo(ms)
    }

    fun skipBy(deltaMs: Long) {
        audioEngine.seekTo(currentPositionMs.value + deltaMs)
    }

    fun envelopeAt(timeMs: Long): AudioFrameEnvelope {
        return audioEngine.envelopeAt(timeMs)
    }

    private fun updateProject(transform: (StudioProject) -> StudioProject) {
        val updated = transform(_project.value).copy(updatedAt = System.currentTimeMillis())
        _project.value = updated
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(350L)
            repository.saveProject(updated)
        }
    }

    fun renameProject(newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotEmpty()) {
            updateProject { it.copy(title = clean) }
        }
    }

    fun setAspectRatio(ratio: VideoAspectRatio) {
        updateProject { it.copy(aspectRatio = ratio) }
    }

    fun setAvatarStyle(style: AvatarStyle) {
        updateProject { it.copy(avatarStyle = style) }
    }

    fun setLipSyncSensitivity(value: Float) {
        updateProject { it.copy(lipSyncSensitivity = value.coerceIn(0.3f, 1.8f)) }
    }

    fun setHeadBounceIntensity(value: Float) {
        updateProject { it.copy(headBounceIntensity = value.coerceIn(0f, 1.4f)) }
    }

    fun setBpm(bpm: Int) {
        updateProject { it.copy(bpm = bpm.coerceIn(60, 190)) }
    }

    fun setBackgroundMode(mode: BackgroundMode) {
        updateProject { it.copy(backgroundMode = mode) }
    }

    fun setCustomBackgroundImage(uri: Uri) {
        updateProject {
            it.copy(
                backgroundMode = BackgroundMode.CUSTOM_IMAGE,
                customBackgroundUri = uri.toString()
            )
        }
    }

    fun setBackgroundDim(dim: Float) {
        updateProject { it.copy(backgroundDim = dim.coerceIn(0f, 0.85f)) }
    }

    fun setThemeColors(primaryInt: Int, accentInt: Int) {
        updateProject { it.copy(primaryColorInt = primaryInt, accentColorInt = accentInt) }
    }

    fun setVisualizerStyle(style: VisualizerStyle) {
        updateProject { it.copy(visualizerStyle = style) }
    }

    fun setParticleIntensity(value: Float) {
        updateProject { it.copy(particleIntensity = value.coerceIn(0f, 1f)) }
    }

    fun setBeatPulseIntensity(value: Float) {
        updateProject { it.copy(beatPulseIntensity = value.coerceIn(0f, 1.4f)) }
    }

    fun setSpotlightIntensity(value: Float) {
        updateProject { it.copy(spotlightIntensity = value.coerceIn(0f, 1f)) }
    }

    fun setGlitchIntensity(value: Float) {
        updateProject { it.copy(glitchIntensity = value.coerceIn(0f, 0.8f)) }
    }

    fun setLyricStyle(style: LyricAnimationStyle) {
        updateProject { it.copy(lyricStyle = style) }
    }

    fun setLyricPosition(position: LyricPosition) {
        updateProject { it.copy(lyricPosition = position) }
    }

    fun setLyricFontScale(scale: Float) {
        updateProject { it.copy(lyricFontScale = scale.coerceIn(0.65f, 1.45f)) }
    }

    fun selectDemoTrack(spec: DemoTrackSpec) {
        viewModelScope.launch {
            audioEngine.pause()
            try {
                val dur = audioEngine.loadDemoTrack(spec)
                updateProject {
                    it.copy(
                        audioSourceType = AudioSourceType.DEMO_BEAT,
                        audioUriOrPath = spec.id,
                        audioTitle = spec.title,
                        durationMs = dur,
                        bpm = spec.bpm
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load demo track", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Failed to load demo beat.")
            }
        }
    }

    fun importAudioUri(uri: Uri) {
        viewModelScope.launch {
            audioEngine.pause()
            _aiState.value = AiTaskState.Loading("Decoding audio waveform & lip-sync bands...")
            try {
                val (displayTitle, dur) = audioEngine.loadAudioUri(uri)
                // Copy audio to persistent filesDir so saved projects retain it
                val cachedFile = audioEngine.getActiveAudioFile()
                val persistentFile = File(getApplication<Application>().filesDir, "audio_${_project.value.id}.dat")
                if (cachedFile != null && cachedFile.exists()) {
                    cachedFile.copyTo(persistentFile, overwrite = true)
                }
                updateProject {
                    it.copy(
                        audioSourceType = AudioSourceType.IMPORTED_FILE,
                        audioUriOrPath = persistentFile.absolutePath,
                        audioTitle = displayTitle,
                        durationMs = dur
                    )
                }
                _aiState.value = AiTaskState.Success("Loaded \"$displayTitle\" for lip-sync!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio import failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "Could not decode selected audio.")
            }
        }
    }

    fun toggleMicRecording() {
        if (audioEngine.isRecording.value) {
            audioEngine.stopMicRecording()
            return
        }
        audioEngine.startMicRecording(
            scope = viewModelScope,
            onSaved = { file, _ ->
                viewModelScope.launch {
                    val dur = audioEngine.loadAudioFile(file)
                    updateProject {
                        it.copy(
                            audioSourceType = AudioSourceType.MIC_RECORDING,
                            audioUriOrPath = file.absolutePath,
                            audioTitle = "Mic Vocal (${dur / 1000}s)",
                            durationMs = dur
                        )
                    }
                    _aiState.value = AiTaskState.Success("Vocal recording ready! Try AI Transcribe Lyrics.")
                }
            },
            onError = { msg ->
                _aiState.value = AiTaskState.Error(msg)
            }
        )
    }

    // Lyrics editing & live Tap-to-Sync
    fun addLyricLine(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val current = _project.value
        val lastEnd = current.lyrics.maxOfOrNull { it.endMs } ?: 400L
        val start = lastEnd.coerceAtMost((current.durationMs - 1000L).coerceAtLeast(0L))
        val end = (start + 3200L).coerceAtMost(current.durationMs)
        val newLine = LyricLine(startMs = start, endMs = end, text = clean)
        updateProject { it.copy(lyrics = (it.lyrics + newLine).sortedBy { l -> l.startMs }) }
    }

    fun updateLyricLine(id: String, newText: String, startMs: Long, endMs: Long) {
        val maxDur = _project.value.durationMs
        val clampedStart = startMs.coerceIn(0L, maxDur - 200L)
        val clampedEnd = endMs.coerceIn(clampedStart + 200L, maxDur)
        updateProject { proj ->
            proj.copy(
                lyrics = proj.lyrics.map {
                    if (it.id == id) it.copy(text = newText, startMs = clampedStart, endMs = clampedEnd)
                    else it
                }.sortedBy { it.startMs }
            )
        }
    }

    fun deleteLyricLine(id: String) {
        updateProject { proj ->
            proj.copy(lyrics = proj.lyrics.filterNot { it.id == id })
        }
    }

    fun startTapSyncMode() {
        if (_project.value.lyrics.isEmpty()) return
        audioEngine.seekTo(0L)
        _tapSyncActiveIndex.value = 0
        audioEngine.play(viewModelScope)
    }

    fun tapSyncNextLine() {
        val idx = _tapSyncActiveIndex.value ?: return
        val lines = _project.value.lyrics
        if (idx !in lines.indices) {
            _tapSyncActiveIndex.value = null
            return
        }
        val nowMs = currentPositionMs.value
        val updated = lines.toMutableList()
        // Stamp current line start, and close previous line right before it
        if (idx > 0) {
            val prev = updated[idx - 1]
            updated[idx - 1] = prev.copy(endMs = (nowMs - 80L).coerceAtLeast(prev.startMs + 300L))
        }
        val curr = updated[idx]
        val defaultEnd = (nowMs + 3500L).coerceAtMost(_project.value.durationMs)
        updated[idx] = curr.copy(startMs = nowMs, endMs = defaultEnd)
        updateProject { it.copy(lyrics = updated) }

        if (idx + 1 < lines.size) {
            _tapSyncActiveIndex.value = idx + 1
        } else {
            _tapSyncActiveIndex.value = null
        }
    }

    fun stopTapSyncMode() {
        _tapSyncActiveIndex.value = null
    }

    // Firebase AI Logic Actions
    fun generateAiLyrics(topic: String, genre: String, mood: String) {
        if (_aiState.value is AiTaskState.Loading) return
        viewModelScope.launch {
            _aiState.value = AiTaskState.Loading("Gemini AI is writing synced lyrics...")
            try {
                val proj = _project.value
                val (suggestedTitle, generatedLines) = aiService.generateTimedLyrics(
                    topic = topic.ifBlank { proj.title },
                    genre = genre,
                    mood = mood,
                    bpm = proj.bpm,
                    durationMs = proj.durationMs
                )
                updateProject {
                    it.copy(
                        title = if (topic.isNotBlank()) suggestedTitle else it.title,
                        lyrics = generatedLines
                    )
                }
                _aiState.value = AiTaskState.Success("Generated ${generatedLines.size} timed lyric lines!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI lyric generation failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "AI lyric generation failed.")
            }
        }
    }

    fun analyzeAudioWithAi() {
        if (_aiState.value is AiTaskState.Loading) return
        viewModelScope.launch {
            _aiState.value = AiTaskState.Loading("Gemini AI is listening to your audio...")
            try {
                val audioPayload = audioEngine.readActiveAudioBytesForAi()
                    ?: throw IllegalStateException("No active audio file loaded.")
                val result = aiService.transcribeAudioToLyrics(
                    audioBytes = audioPayload.first,
                    mimeType = audioPayload.second,
                    durationMs = _project.value.durationMs
                )
                updateProject {
                    it.copy(
                        bpm = result.detectedBpm,
                        lyrics = if (result.lyrics.isNotEmpty()) result.lyrics else it.lyrics
                    )
                }
                _aiState.value = AiTaskState.Success(
                    "Detected ${result.detectedBpm} BPM (${result.detectedMood}) & synced ${result.lyrics.size} lines!"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI audio analysis failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "AI audio analysis failed.")
            }
        }
    }

    fun runAiVisualDirector(creativePrompt: String) {
        if (_aiState.value is AiTaskState.Loading) return
        viewModelScope.launch {
            _aiState.value = AiTaskState.Loading("AI Director is styling stage & choreography...")
            try {
                val proj = _project.value
                val excerpt = proj.lyrics.take(4).joinToString(" / ") { it.text }
                val direction = aiService.directVisualStage(
                    songTitle = proj.title,
                    lyricsSample = excerpt.ifBlank { proj.audioTitle },
                    creativePrompt = creativePrompt
                )
                updateProject {
                    it.copy(
                        backgroundMode = direction.backgroundMode,
                        avatarStyle = direction.avatarStyle,
                        visualizerStyle = direction.visualizerStyle,
                        lyricStyle = direction.lyricStyle,
                        primaryColorInt = direction.primaryColorInt,
                        accentColorInt = direction.accentColorInt,
                        particleIntensity = direction.particleIntensity,
                        beatPulseIntensity = direction.beatPulseIntensity,
                        spotlightIntensity = direction.spotlightIntensity,
                        glitchIntensity = direction.glitchIntensity
                    )
                }
                _aiState.value = AiTaskState.Success(direction.directorNotes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI stage direction failed", e)
                _aiState.value = AiTaskState.Error(e.localizedMessage ?: "AI visual direction failed.")
            }
        }
    }

    fun dismissAiStatus() {
        _aiState.value = AiTaskState.Idle
    }

    // Export MP4 Video
    fun exportSongVideo() {
        if (_exportState.value is ExportState.Exporting) return
        audioEngine.pause()
        viewModelScope.launch {
            _exportState.value = ExportState.Exporting(0.02f, "Preparing studio export...")
            try {
                val result = videoExporter.exportMp4(
                    project = _project.value,
                    audioFile = audioEngine.getActiveAudioFile(),
                    envelopes = audioEngine.envelopes.value,
                    assetCache = assetCache,
                    onProgress = { progress, label ->
                        _exportState.value = ExportState.Exporting(progress, label)
                    }
                )
                _exportState.value = ExportState.Completed(
                    filePath = result.filePath,
                    contentUriString = result.shareUri.toString(),
                    durationMs = result.durationMs
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MP4 export failed", e)
                _exportState.value = ExportState.Error(e.localizedMessage ?: "Video export failed.")
            }
        }
    }

    fun dismissExportDialog() {
        _exportState.value = ExportState.Idle
    }

    // Project Library management
    fun createNewProject() {
        val count = savedProjects.value.size + 1
        val fresh = StudioProject(
            id = UUID.randomUUID().toString(),
            title = "Studio Track #$count"
        )
        viewModelScope.launch {
            audioEngine.pause()
            repository.saveProject(fresh)
            _project.value = fresh
            loadProjectAudio(fresh)
        }
    }

    fun openProject(target: StudioProject) {
        viewModelScope.launch {
            audioEngine.pause()
            _project.value = target
            loadProjectAudio(target)
        }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            repository.deleteProject(id)
            if (_project.value.id == id) {
                val next = repository.getOrCreateInitialProject()
                _project.value = next
                loadProjectAudio(next)
            }
        }
    }

    private suspend fun loadProjectAudio(proj: StudioProject) {
        when (proj.audioSourceType) {
            AudioSourceType.DEMO_BEAT -> {
                val spec = BUILTIN_DEMO_TRACKS.firstOrNull { it.id == proj.audioUriOrPath }
                    ?: BUILTIN_DEMO_TRACKS.first()
                audioEngine.loadDemoTrack(spec)
            }
            AudioSourceType.IMPORTED_FILE, AudioSourceType.MIC_RECORDING -> {
                val file = File(proj.audioUriOrPath)
                if (file.exists()) {
                    audioEngine.loadAudioFile(file)
                } else {
                    audioEngine.loadDemoTrack(BUILTIN_DEMO_TRACKS.first())
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }
}
