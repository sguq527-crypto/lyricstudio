package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.util.Log
import com.example.model.AudioFrameEnvelope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAG = "AudioEngine"

data class DemoTrackSpec(
    val id: String,
    val title: String,
    val bpm: Int,
    val durationMs: Long,
    val rootFreqHz: Double,
    val styleTag: String
)

val BUILTIN_DEMO_TRACKS = listOf(
    DemoTrackSpec(
        id = "demo_neon_heartbeat",
        title = "Neon Heartbeat (124 BPM)",
        bpm = 124,
        durationMs = 24_000L,
        rootFreqHz = 110.0,
        styleTag = "Synthpop"
    ),
    DemoTrackSpec(
        id = "demo_midnight_echoes",
        title = "Midnight Echoes (96 BPM)",
        bpm = 96,
        durationMs = 24_000L,
        rootFreqHz = 98.0,
        styleTag = "R&B Chill"
    ),
    DemoTrackSpec(
        id = "demo_cyber_pulse",
        title = "Cyber Pulse (132 BPM)",
        bpm = 132,
        durationMs = 24_000L,
        rootFreqHz = 130.81,
        styleTag = "Electro"
    )
)

class AudioEngine(private val context: Context) {

    companion object {
        const val ENVELOPE_STEP_MS = 20L // 50 Hz envelope resolution
        private const val SAMPLE_RATE = 44100
    }

    private var mediaPlayer: MediaPlayer? = null
    private var positionJob: Job? = null
    private var recordingJob: Job? = null
    private var audioRecord: AudioRecord? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(24_000L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _envelopes = MutableStateFlow<List<AudioFrameEnvelope>>(emptyList())
    val envelopes: StateFlow<List<AudioFrameEnvelope>> = _envelopes.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private var activeLocalAudioFile: File? = null
    private var activeContentUri: Uri? = null

    suspend fun ensureDemoTrackFile(spec: DemoTrackSpec): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "demos").apply { mkdirs() }
        val file = File(dir, "${spec.id}.wav")
        if (!file.exists() || file.length() < 44_100) {
            synthesizeDemoWav(file, spec)
        }
        file
    }

    suspend fun loadDemoTrack(spec: DemoTrackSpec): Long {
        val file = ensureDemoTrackFile(spec)
        return loadAudioFile(file)
    }

    suspend fun loadAudioFile(file: File): Long = withContext(Dispatchers.IO) {
        releasePlayer()
        activeLocalAudioFile = file
        activeContentUri = null

        val pcmAnalysis = analyzeWavOrCodec(file = file, uri = null)
        _envelopes.value = pcmAnalysis.first
        val measuredDuration = pcmAnalysis.second.coerceAtLeast(1_000L)
        _durationMs.value = measuredDuration
        _currentPositionMs.value = 0L

        withContext(Dispatchers.Main) {
            prepareMediaPlayerFromFile(file)
        }
        measuredDuration
    }

    suspend fun loadAudioUri(uri: Uri): Pair<String, Long> = withContext(Dispatchers.IO) {
        releasePlayer()
        // Copy picked audio to app cache so MediaExtractor, MediaPlayer, AI, and MP4 Exporter have reliable random-access file access
        val cacheFile = File(context.cacheDir, "imported_audio_${System.currentTimeMillis()}.audio")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(cacheFile).use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Unable to read selected audio file.")

        activeLocalAudioFile = cacheFile
        activeContentUri = uri

        val title = resolveDisplayName(uri) ?: "Imported Audio"
        val pcmAnalysis = analyzeWavOrCodec(file = cacheFile, uri = null)
        _envelopes.value = pcmAnalysis.first
        val measuredDuration = pcmAnalysis.second.coerceAtLeast(1_000L)
        _durationMs.value = measuredDuration
        _currentPositionMs.value = 0L

        withContext(Dispatchers.Main) {
            prepareMediaPlayerFromFile(cacheFile)
        }
        title to measuredDuration
    }

    fun getActiveAudioFile(): File? = activeLocalAudioFile

    suspend fun readActiveAudioBytesForAi(maxBytes: Int = 12 * 1024 * 1024): Pair<ByteArray, String>? =
        withContext(Dispatchers.IO) {
            val file = activeLocalAudioFile ?: return@withContext null
            if (!file.exists()) return@withContext null
            val bytes = if (file.length() <= maxBytes) {
                file.readBytes()
            } else {
                file.inputStream().use { it.readNBytes(maxBytes) }
            }
            val mime = when {
                file.name.endsWith(".wav", ignoreCase = true) -> "audio/wav"
                file.name.endsWith(".mp3", ignoreCase = true) -> "audio/mp3"
                file.name.endsWith(".m4a", ignoreCase = true) -> "audio/mp4"
                file.name.endsWith(".ogg", ignoreCase = true) -> "audio/ogg"
                else -> "audio/wav"
            }
            bytes to mime
        }

    fun play(scope: CoroutineScope) {
        val player = mediaPlayer ?: return
        if (!player.isPlaying) {
            player.start()
            _isPlaying.value = true
            startPositionPolling(scope)
        }
    }

    fun pause() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.pause()
            }
        }
        _isPlaying.value = false
        positionJob?.cancel()
    }

    fun togglePlayPause(scope: CoroutineScope) {
        if (_isPlaying.value) pause() else play(scope)
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _durationMs.value)
        _currentPositionMs.value = clamped
        runCatching {
            mediaPlayer?.seekTo(clamped.toInt())
        }
    }

    fun envelopeAt(timeMs: Long): AudioFrameEnvelope {
        val list = _envelopes.value
        if (list.isEmpty()) return AudioFrameEnvelope(0f, 0f, 0f, 0f)
        val index = (timeMs / ENVELOPE_STEP_MS).toInt().coerceIn(0, list.lastIndex)
        return list[index]
    }

    @SuppressLint("MissingPermission")
    fun startMicRecording(scope: CoroutineScope, onSaved: (File, Long) -> Unit, onError: (String) -> Unit) {
        if (_isRecording.value) return
        pause()

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Microphone unavailable.")
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError("Could not initialize microphone recorder.")
            return
        }

        audioRecord = recorder
        _isRecording.value = true
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val outFile = File(dir, "vocal_${System.currentTimeMillis()}.wav")

        recordingJob = scope.launch(Dispatchers.IO) {
            val pcmBuffer = ByteArray(minBuf)
            val pcmStream = ByteArrayOutputStream()
            val startTime = System.currentTimeMillis()
            try {
                recorder.startRecording()
                while (isActive && _isRecording.value) {
                    val read = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                    if (read > 0) {
                        pcmStream.write(pcmBuffer, 0, read)
                        var sumSq = 0.0
                        val samples = read / 2
                        for (i in 0 until samples) {
                            val lo = pcmBuffer[i * 2].toInt() and 0xFF
                            val hi = pcmBuffer[i * 2 + 1].toInt()
                            val sample = (hi shl 8) or lo
                            val norm = sample / 32768.0
                            sumSq += norm * norm
                        }
                        val rms = if (samples > 0) sqrt(sumSq / samples).toFloat() else 0f
                        _micLevel.value = (rms * 3.2f).coerceIn(0f, 1f)
                    }
                }
                recorder.stop()
            } catch (e: Exception) {
                Log.e(TAG, "Recording failed", e)
            } finally {
                recorder.release()
                audioRecord = null
                _micLevel.value = 0f
            }

            val rawPcm = pcmStream.toByteArray()
            if (rawPcm.size > 4096) {
                writeWavFile(outFile, rawPcm, SAMPLE_RATE, 1)
                val dur = ((rawPcm.size / 2.0) / SAMPLE_RATE * 1000.0).toLong().coerceAtLeast(1000L)
                withContext(Dispatchers.Main) {
                    onSaved(outFile, dur)
                }
            } else {
                withContext(Dispatchers.Main) {
                    onError("Recording was too short.")
                }
            }
        }
    }

    fun stopMicRecording() {
        _isRecording.value = false
    }

    fun release() {
        stopMicRecording()
        recordingJob?.cancel()
        releasePlayer()
    }

    private fun releasePlayer() {
        positionJob?.cancel()
        _isPlaying.value = false
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    private fun prepareMediaPlayerFromFile(file: File) {
        val player = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            isLooping = true
            prepare()
            setOnCompletionListener {
                _currentPositionMs.value = 0L
            }
        }
        if (player.duration > 0) {
            _durationMs.value = player.duration.toLong()
        }
        mediaPlayer = player
    }

    private fun startPositionPolling(scope: CoroutineScope) {
        positionJob?.cancel()
        positionJob = scope.launch(Dispatchers.Main) {
            while (isActive && _isPlaying.value) {
                val player = mediaPlayer
                if (player != null && player.isPlaying) {
                    _currentPositionMs.value = player.currentPosition.toLong()
                        .coerceIn(0L, _durationMs.value)
                }
                delay(16L)
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    private fun analyzeWavOrCodec(file: File, uri: Uri?): Pair<List<AudioFrameEnvelope>, Long> {
        if (isWavFile(file)) {
            val wavResult = analyzeWavDirect(file)
            if (wavResult.first.isNotEmpty()) return wavResult
        }
        return analyzeViaMediaCodec(file)
    }

    private fun isWavFile(file: File): Boolean {
        if (!file.exists() || file.length() < 44) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(4)
                raf.readFully(header)
                String(header) == "RIFF"
            }
        }.getOrDefault(false)
    }

    private fun analyzeWavDirect(file: File): Pair<List<AudioFrameEnvelope>, Long> {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 44) return emptyList<AudioFrameEnvelope>() to 10_000L
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val channels = bb.getShort(22).toInt().coerceAtLeast(1)
            val sampleRate = bb.getInt(24).coerceAtLeast(8000)
            val bitsPerSample = bb.getShort(34).toInt().coerceAtLeast(8)
            var dataOffset = 12
            var dataSize = bytes.size - 44
            while (dataOffset + 8 < bytes.size) {
                val chunkId = String(bytes, dataOffset, 4)
                val chunkSize = bb.getInt(dataOffset + 4)
                if (chunkId == "data") {
                    dataOffset += 8
                    dataSize = chunkSize.coerceAtMost(bytes.size - dataOffset)
                    break
                }
                dataOffset += 8 + chunkSize.coerceAtLeast(0)
            }
            val bytesPerFrame = (bitsPerSample / 8) * channels
            val totalFrames = dataSize / bytesPerFrame.coerceAtLeast(1)
            val durationMs = ((totalFrames.toDouble() / sampleRate) * 1000.0).toLong().coerceAtLeast(1000L)
            val samplesPerBucket = ((sampleRate * ENVELOPE_STEP_MS) / 1000L).toInt().coerceAtLeast(1)
            val numBuckets = (totalFrames / samplesPerBucket).coerceAtLeast(1)
            val envelopes = ArrayList<AudioFrameEnvelope>(numBuckets)

            var lowState = 0f
            var prevSample = 0f
            for (b in 0 until numBuckets) {
                val startFrame = b * samplesPerBucket
                val endFrame = min(startFrame + samplesPerBucket, totalFrames)
                var sumSq = 0f
                var bassSq = 0f
                var midSq = 0f
                var highSq = 0f
                var count = 0
                for (f in startFrame until endFrame) {
                    val pos = dataOffset + f * bytesPerFrame
                    if (pos + 1 >= bytes.size) break
                    val raw = ((bytes[pos + 1].toInt() shl 8) or (bytes[pos].toInt() and 0xFF)).toShort()
                    val s = raw / 32768f
                    lowState += 0.08f * (s - lowState)
                    val high = s - prevSample
                    val mid = s - lowState - high * 0.4f
                    prevSample = s

                    sumSq += s * s
                    bassSq += lowState * lowState
                    midSq += mid * mid
                    highSq += high * high
                    count++
                }
                val denom = count.coerceAtLeast(1).toFloat()
                envelopes += AudioFrameEnvelope(
                    rms = (sqrt(sumSq / denom) * 2.2f).coerceIn(0f, 1f),
                    bass = (sqrt(bassSq / denom) * 2.6f).coerceIn(0f, 1f),
                    mid = (sqrt(midSq / denom) * 2.8f).coerceIn(0f, 1f),
                    high = (sqrt(highSq / denom) * 2.5f).coerceIn(0f, 1f)
                )
            }
            envelopes to durationMs
        }.getOrElse {
            Log.e(TAG, "Direct WAV analysis failed", it)
            emptyList<AudioFrameEnvelope>() to 15_000L
        }
    }

    private fun analyzeViaMediaCodec(file: File): Pair<List<AudioFrameEnvelope>, Long> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex == -1 || trackFormat == null) {
                return emptyList<AudioFrameEnvelope>() to 15_000L
            }
            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            val sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else SAMPLE_RATE
            val channels = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 1
            val durationUs = if (trackFormat.containsKey(MediaFormat.KEY_DURATION)) {
                trackFormat.getLong(MediaFormat.KEY_DURATION)
            } else 20_000_000L
            val durationMs = (durationUs / 1000L).coerceAtLeast(1_000L)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(trackFormat, null, null, 0)
                start()
            }

            val info = MediaCodec.BufferInfo()
            val samplesPerBucket = ((sampleRate * ENVELOPE_STEP_MS) / 1000L).toInt().coerceAtLeast(1)
            val envelopes = mutableListOf<AudioFrameEnvelope>()
            var accSumSq = 0f
            var accBassSq = 0f
            var accMidSq = 0f
            var accHighSq = 0f
            var accCount = 0
            var lowState = 0f
            var prevSample = 0f
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(buf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shortBuf.hasRemaining()) {
                            val s = shortBuf.get() / 32768f
                            // Skip extra channels after mono sample
                            for (c in 1 until channels) {
                                if (shortBuf.hasRemaining()) shortBuf.get()
                            }
                            lowState += 0.08f * (s - lowState)
                            val high = s - prevSample
                            val mid = s - lowState - high * 0.4f
                            prevSample = s
                            accSumSq += s * s
                            accBassSq += lowState * lowState
                            accMidSq += mid * mid
                            accHighSq += high * high
                            accCount++
                            if (accCount >= samplesPerBucket) {
                                val denom = accCount.toFloat()
                                envelopes += AudioFrameEnvelope(
                                    rms = (sqrt(accSumSq / denom) * 2.2f).coerceIn(0f, 1f),
                                    bass = (sqrt(accBassSq / denom) * 2.6f).coerceIn(0f, 1f),
                                    mid = (sqrt(accMidSq / denom) * 2.8f).coerceIn(0f, 1f),
                                    high = (sqrt(accHighSq / denom) * 2.5f).coerceIn(0f, 1f)
                                )
                                accSumSq = 0f
                                accBassSq = 0f
                                accMidSq = 0f
                                accHighSq = 0f
                                accCount = 0
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }
            envelopes to durationMs
        } catch (e: Exception) {
            Log.e(TAG, "MediaCodec audio analysis failed", e)
            emptyList<AudioFrameEnvelope>() to 20_000L
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun synthesizeDemoWav(file: File, spec: DemoTrackSpec) {
        val totalSamples = ((spec.durationMs / 1000.0) * SAMPLE_RATE).toInt()
        val pcm = ByteArray(totalSamples * 2)
        val beatSec = 60.0 / spec.bpm
        val chordRatios = arrayOf(
            doubleArrayOf(1.0, 1.25, 1.5),
            doubleArrayOf(0.89, 1.12, 1.33),
            doubleArrayOf(0.75, 1.0, 1.2),
            doubleArrayOf(0.84, 1.05, 1.26)
        )
        val vocalScale = doubleArrayOf(1.0, 1.125, 1.2, 1.5, 1.68, 2.0, 1.5, 1.25)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatPos = (t / beatSec)
            val beatFrac = beatPos - beatPos.toInt()
            val barIdx = (beatPos.toInt() / 4) % chordRatios.size
            val stepIdx = (beatPos * 2).toInt() % vocalScale.size

            // Punchy kick on every beat
            val kickEnv = exp(-beatFrac * 12.0)
            val kickFreq = 48.0 + 110.0 * exp(-beatFrac * 24.0)
            val kick = sin(2.0 * PI * kickFreq * beatFrac * beatSec) * kickEnv * 0.45

            // Crisp hi-hat on off-beats
            val hatFrac = ((beatPos * 2.0) - (beatPos * 2.0).toInt())
            val hatEnv = if (beatPos.toInt() % 1 == 0) exp(-hatFrac * 28.0) else 0.0
            val hat = sin(2.0 * PI * 4200.0 * t + sin(t * 970.0) * 3.0) * hatEnv * 0.12

            // Warm synth pad chords
            val chord = chordRatios[barIdx]
            var pad = 0.0
            for (r in chord) {
                pad += sin(2.0 * PI * spec.rootFreqHz * 2.0 * r * t) * 0.09
            }

            // Expressive vocal-formant lead melody (syllable phrasing for realistic lip-sync!)
            val phraseGate = if ((beatPos.toInt() % 8) == 7 && beatFrac > 0.45) 0.1 else 1.0
            val syllableEnv = sin(PI * hatFrac).coerceAtLeast(0.0) * phraseGate
            val leadFreq = spec.rootFreqHz * 4.0 * vocalScale[stepIdx]
            val vibrato = sin(2.0 * PI * 5.2 * t) * 2.5
            val lead = (
                sin(2.0 * PI * (leadFreq + vibrato) * t) * 0.6 +
                    sin(2.0 * PI * (leadFreq * 2.0) * t) * 0.25
                ) * syllableEnv * 0.26

            val mixed = (kick + hat + pad + lead).coerceIn(-0.95, 0.95)
            val s = (mixed * 32767.0).toInt().toShort()
            pcm[i * 2] = (s.toInt() and 0xFF).toByte()
            pcm[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }

        writeWavFile(file, pcm, SAMPLE_RATE, 1)
    }

    private fun writeWavFile(file: File, pcmData: ByteArray, sampleRate: Int, channels: Int) {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(totalDataLen)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * 2).toShort())
            putShort(16)
            put("data".toByteArray())
            putInt(pcmData.size)
        }.array()

        FileOutputStream(file).use { out ->
            out.write(header)
            out.write(pcmData)
        }
    }
}
