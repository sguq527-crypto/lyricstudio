package com.example.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class StudioTab(val label: String) {
    AUDIO("Audio"),
    LYRICS("Lyrics"),
    MOTION("Motion"),
    STAGE("Stage"),
    EFFECTS("Effects")
}

enum class VideoAspectRatio(
    val label: String,
    val widthPx: Int,
    val heightPx: Int
) {
    PORTRAIT_9_16("9:16", 720, 1280),
    SQUARE_1_1("1:1", 960, 960),
    LANDSCAPE_16_9("16:9", 1280, 720);

    val ratio: Float get() = widthPx.toFloat() / heightPx.toFloat()
}

enum class AvatarStyle(val label: String, val subtitle: String) {
    CYBER_VOCALIST("Cyber Vocalist", "Neon visor & fluid lip-sync"),
    NEON_IDOL("Pop Idol", "Studio mic & expressive eyes"),
    HOLO_DJ("Holo-Bot DJ", "LED equalizer mouth helmet"),
    LYRIC_ONLY("Lyric Stage", "Pure kinetic typography")
}

enum class BackgroundMode(val label: String) {
    PRESET_NEON_CYBER("Neon Cyber"),
    PRESET_SUNSET_SYNTH("Synth Sunset"),
    PRESET_VELVET_STUDIO("Velvet Studio"),
    SHADER_AURORA("Aurora Wave"),
    SHADER_CYBER_GRID("Cyber Grid"),
    SHADER_PLASMA("Liquid Plasma"),
    CUSTOM_IMAGE("Custom Photo")
}

enum class VisualizerStyle(val label: String) {
    CIRCULAR_HALO("Halo Ring"),
    MIRROR_BARS("Mirror Bars"),
    HORIZON_WAVE("Horizon Wave"),
    NONE("Hidden")
}

enum class LyricAnimationStyle(val label: String) {
    KARAOKE_GLOW("Karaoke Sweep"),
    NEON_BOUNCE("Beat Bounce"),
    CINEMATIC_FADE("Cinematic"),
    KINETIC_POP("Kinetic Pop")
}

enum class LyricPosition(val label: String) {
    BOTTOM("Bottom"),
    CENTER("Center"),
    TOP("Top")
}

enum class AudioSourceType {
    DEMO_BEAT,
    IMPORTED_FILE,
    MIC_RECORDING
}

@JsonClass(generateAdapter = true)
data class LyricLine(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val emotion: String = "energetic"
)

data class AudioFrameEnvelope(
    val rms: Float,
    val bass: Float,
    val mid: Float,
    val high: Float
)

data class StudioProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Neon Heartbeat",
    val audioSourceType: AudioSourceType = AudioSourceType.DEMO_BEAT,
    val audioUriOrPath: String = "demo_neon_heartbeat",
    val audioTitle: String = "Neon Heartbeat (124 BPM)",
    val durationMs: Long = 24_000L,
    val bpm: Int = 124,
    val aspectRatio: VideoAspectRatio = VideoAspectRatio.PORTRAIT_9_16,
    val avatarStyle: AvatarStyle = AvatarStyle.CYBER_VOCALIST,
    val lipSyncSensitivity: Float = 1.0f,
    val headBounceIntensity: Float = 0.75f,
    val backgroundMode: BackgroundMode = BackgroundMode.PRESET_NEON_CYBER,
    val customBackgroundUri: String? = null,
    val backgroundDim: Float = 0.35f,
    val primaryColorInt: Int = 0xFF00E5FF.toInt(),
    val accentColorInt: Int = 0xFFFF4D8D.toInt(),
    val visualizerStyle: VisualizerStyle = VisualizerStyle.CIRCULAR_HALO,
    val particleIntensity: Float = 0.7f,
    val beatPulseIntensity: Float = 0.8f,
    val spotlightIntensity: Float = 0.65f,
    val glitchIntensity: Float = 0.2f,
    val lyricStyle: LyricAnimationStyle = LyricAnimationStyle.KARAOKE_GLOW,
    val lyricPosition: LyricPosition = LyricPosition.BOTTOM,
    val lyricFontScale: Float = 1.0f,
    val lyrics: List<LyricLine> = defaultNeonHeartbeatLyrics(),
    val updatedAt: Long = System.currentTimeMillis()
)

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Loading(val label: String) : AiTaskState
    data class Success(val message: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progress: Float, val statusLabel: String) : ExportState
    data class Completed(val filePath: String, val contentUriString: String, val durationMs: Long) : ExportState
    data class Error(val message: String) : ExportState
}

fun defaultNeonHeartbeatLyrics(): List<LyricLine> = listOf(
    LyricLine(startMs = 500L, endMs = 4200L, text = "City lights flicker in the midnight rain", emotion = "dreamy"),
    LyricLine(startMs = 4300L, endMs = 8200L, text = "Bassline calling out my neon name", emotion = "energetic"),
    LyricLine(startMs = 8300L, endMs = 12200L, text = "Feel the rhythm racing through the wire", emotion = "intense"),
    LyricLine(startMs = 12300L, endMs = 16200L, text = "Every heartbeat setting sparks on fire", emotion = "euphoric"),
    LyricLine(startMs = 16300L, endMs = 20200L, text = "Sing it louder till the skyline glows", emotion = "anthematic"),
    LyricLine(startMs = 20300L, endMs = 23800L, text = "We are dancing where the music flows", emotion = "uplifting")
)
