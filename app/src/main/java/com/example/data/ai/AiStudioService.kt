package com.example.data.ai

import android.util.Log
import com.example.model.AvatarStyle
import com.example.model.BackgroundMode
import com.example.model.LyricAnimationStyle
import com.example.model.LyricLine
import com.example.model.VisualizerStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiStudioService"
private const val MODEL_NAME = "gemini-3.8-flash"
private const val AI_TIMEOUT_MS = 60_000L

data class AudioAnalysisResult(
    val suggestedTitle: String,
    val detectedBpm: Int,
    val detectedMood: String,
    val lyrics: List<LyricLine>
)

data class StageDirectionPreset(
    val backgroundMode: BackgroundMode,
    val avatarStyle: AvatarStyle,
    val visualizerStyle: VisualizerStyle,
    val lyricStyle: LyricAnimationStyle,
    val primaryColorInt: Int,
    val accentColorInt: Int,
    val particleIntensity: Float,
    val beatPulseIntensity: Float,
    val spotlightIntensity: Float,
    val glitchIntensity: Float,
    val directorNotes: String
)

class AiStudioService {

    private val lyricsSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Catchy song title"),
            "bpm" to Schema.integer(description = "Estimated tempo in BPM"),
            "lines" to Schema.array(
                description = "Timed lyric lines fitting inside the song duration",
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Start timestamp in milliseconds"),
                        "endMs" to Schema.integer(description = "End timestamp in milliseconds"),
                        "text" to Schema.string(description = "Singable lyric line (4 to 9 words)"),
                        "emotion" to Schema.string(description = "Mood such as dreamy, energetic, intense, euphoric")
                    )
                )
            )
        )
    )

    private val stageDirectionSchema = Schema.obj(
        properties = mapOf(
            "backgroundMode" to Schema.enumeration(
                values = listOf(
                    "PRESET_NEON_CYBER",
                    "PRESET_SUNSET_SYNTH",
                    "PRESET_VELVET_STUDIO",
                    "SHADER_AURORA",
                    "SHADER_CYBER_GRID",
                    "SHADER_PLASMA"
                ),
                description = "Best matching visual stage background"
            ),
            "avatarStyle" to Schema.enumeration(
                values = listOf("CYBER_VOCALIST", "NEON_IDOL", "HOLO_DJ", "LYRIC_ONLY"),
                description = "Lip-sync motion performer style"
            ),
            "visualizerStyle" to Schema.enumeration(
                values = listOf("CIRCULAR_HALO", "MIRROR_BARS", "HORIZON_WAVE"),
                description = "Audio-reactive spectrum visualizer"
            ),
            "lyricStyle" to Schema.enumeration(
                values = listOf("KARAOKE_GLOW", "NEON_BOUNCE", "CINEMATIC_FADE", "KINETIC_POP"),
                description = "Lyric typography animation"
            ),
            "primaryColorHex" to Schema.string(description = "Vibrant 6-digit hex color like #00E5FF"),
            "accentColorHex" to Schema.string(description = "Contrasting 6-digit hex color like #FF4D8D"),
            "particleIntensity" to Schema.double(description = "0.0 to 1.0"),
            "beatPulseIntensity" to Schema.double(description = "0.0 to 1.0"),
            "spotlightIntensity" to Schema.double(description = "0.0 to 1.0"),
            "glitchIntensity" to Schema.double(description = "0.0 to 0.7"),
            "directorNotes" to Schema.string(description = "Short 1-sentence creative direction summary")
        )
    )

    private val lyricsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = lyricsSchema
            }
        )
    }

    private val stageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = stageDirectionSchema
            }
        )
    }

    suspend fun generateTimedLyrics(
        topic: String,
        genre: String,
        mood: String,
        bpm: Int,
        durationMs: Long
    ): Pair<String, List<LyricLine>> {
        val safeDuration = durationMs.coerceAtLeast(10_000L)
        val prompt = """
            You are an award-winning songwriter and music video lyricist.
            Write rhythmic, singable lyrics for a $genre track with a $mood mood at $bpm BPM.
            Theme/Prompt: $topic
            Total track duration: ${safeDuration}ms.
            Create between 6 and 12 timed lyric lines whose startMs and endMs cleanly span from 400ms to ${safeDuration - 300}ms without overlapping.
            Keep each line concise (4-8 words) so it looks crisp on a vertical music video screen.
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                lyricsModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("AI returned empty lyrics.")
            val json = JSONObject(raw)
            val title = json.optString("title", topic.ifBlank { "Untitled Track" })
            val parsedLines = parseLyricsArray(json, safeDuration)
            if (parsedLines.isEmpty()) {
                throw IllegalStateException("AI returned no lyric lines.")
            }
            title to parsedLines
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Lyric generation timed out", e)
            throw IllegalStateException("Lyric generation timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Lyric generation failed", e)
            throw e
        }
    }

    suspend fun transcribeAudioToLyrics(
        audioBytes: ByteArray,
        mimeType: String,
        durationMs: Long
    ): AudioAnalysisResult {
        val safeDuration = durationMs.coerceAtLeast(8_000L)
        val prompt = """
            Listen carefully to this audio track (total duration ${safeDuration}ms).
            1. Estimate the tempo in BPM and overall musical mood.
            2. If vocals are present, transcribe the sung/spoken lyrics with accurate startMs and endMs timestamps.
            3. If the audio is purely instrumental or melodic without clear words, compose original rhythmic lyrics that match the beat phrasing, tempo, and mood across 400ms to ${safeDuration - 300}ms.
            Return structured JSON with non-overlapping timestamps inside 0..$safeDuration.
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                lyricsModel.generateContent(
                    content {
                        inlineData(audioBytes, mimeType)
                        text(prompt)
                    }
                )
            }
            val raw = response.text ?: throw IllegalStateException("AI returned empty audio analysis.")
            val json = JSONObject(raw)
            val title = json.optString("title", "AI Transcribed Track")
            val bpm = json.optInt("bpm", 120).coerceIn(60, 190)
            val lines = parseLyricsArray(json, safeDuration)
            val mood = lines.firstOrNull()?.emotion ?: "energetic"
            AudioAnalysisResult(
                suggestedTitle = title,
                detectedBpm = bpm,
                detectedMood = mood,
                lyrics = lines
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio transcription timed out", e)
            throw IllegalStateException("Audio analysis timed out. Try a shorter clip.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Audio transcription failed", e)
            throw e
        }
    }

    suspend fun directVisualStage(
        songTitle: String,
        lyricsSample: String,
        creativePrompt: String
    ): StageDirectionPreset {
        val prompt = """
            You are a visionary music video creative director.
            Design a cohesive visual stage, lip-sync performer style, audio visualizer, and color palette for this track:
            Song title: $songTitle
            Lyrics excerpt: $lyricsSample
            Creator style request: ${creativePrompt.ifBlank { "Match the song emotion with high-impact motion visuals" }}
            Choose vibrant, high-contrast colors that look striking on a dark music stage.
        """.trimIndent()

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                stageModel.generateContent(prompt)
            }
            val raw = response.text ?: throw IllegalStateException("AI returned empty stage direction.")
            val json = JSONObject(raw)
            StageDirectionPreset(
                backgroundMode = enumOrDefault(
                    json.optString("backgroundMode"),
                    BackgroundMode.PRESET_NEON_CYBER
                ),
                avatarStyle = enumOrDefault(
                    json.optString("avatarStyle"),
                    AvatarStyle.CYBER_VOCALIST
                ),
                visualizerStyle = enumOrDefault(
                    json.optString("visualizerStyle"),
                    VisualizerStyle.CIRCULAR_HALO
                ),
                lyricStyle = enumOrDefault(
                    json.optString("lyricStyle"),
                    LyricAnimationStyle.KARAOKE_GLOW
                ),
                primaryColorInt = parseHexColor(json.optString("primaryColorHex"), 0xFF00E5FF.toInt()),
                accentColorInt = parseHexColor(json.optString("accentColorHex"), 0xFFFF4D8D.toInt()),
                particleIntensity = json.optDouble("particleIntensity", 0.75).toFloat().coerceIn(0f, 1f),
                beatPulseIntensity = json.optDouble("beatPulseIntensity", 0.8).toFloat().coerceIn(0f, 1f),
                spotlightIntensity = json.optDouble("spotlightIntensity", 0.65).toFloat().coerceIn(0f, 1f),
                glitchIntensity = json.optDouble("glitchIntensity", 0.25).toFloat().coerceIn(0f, 0.7f),
                directorNotes = json.optString("directorNotes", "Stage styled for peak vocal energy.")
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Stage direction timed out", e)
            throw IllegalStateException("AI Visual Director timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Stage direction failed", e)
            throw e
        }
    }

    private fun parseLyricsArray(json: JSONObject, durationMs: Long): List<LyricLine> {
        val arr = json.optJSONArray("lines") ?: return emptyList()
        val result = mutableListOf<LyricLine>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val text = obj.optString("text").trim()
            if (text.isEmpty()) continue
            val start = obj.optLong("startMs", i * 3500L).coerceIn(0L, durationMs - 500L)
            val end = obj.optLong("endMs", start + 3000L).coerceIn(start + 400L, durationMs)
            val emotion = obj.optString("emotion", "energetic").ifBlank { "energetic" }
            result += LyricLine(
                startMs = start,
                endMs = end,
                text = text,
                emotion = emotion
            )
        }
        return result.sortedBy { it.startMs }
    }

    private fun parseHexColor(hex: String, fallback: Int): Int {
        return try {
            val cleaned = hex.trim().removePrefix("#")
            if (cleaned.length == 6) {
                (0xFF000000L or cleaned.toLong(16)).toInt()
            } else if (cleaned.length == 8) {
                cleaned.toLong(16).toInt()
            } else {
                fallback
            }
        } catch (_: Exception) {
            fallback
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, default: T): T {
        return runCatching { enumValueOf<T>(name) }.getOrDefault(default)
    }
}
