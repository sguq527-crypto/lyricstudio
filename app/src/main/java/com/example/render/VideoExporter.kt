package com.example.render

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.example.model.AudioFrameEnvelope
import com.example.model.StudioProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "VideoExporter"

data class ExportResult(
    val filePath: String,
    val shareUri: Uri,
    val durationMs: Long
)

class VideoExporter(private val context: Context) {

    suspend fun exportMp4(
        project: StudioProject,
        audioFile: File?,
        envelopes: List<AudioFrameEnvelope>,
        assetCache: StageAssetCache,
        onProgress: (Float, String) -> Unit
    ): ExportResult = withContext(Dispatchers.Default) {
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val tempVideoFile = File(exportDir, "temp_video_${System.currentTimeMillis()}.mp4")
        val tempAudioFile = File(exportDir, "temp_audio_${System.currentTimeMillis()}.m4a")
        val finalFileName = "LyricPulse_${sanitizeName(project.title)}_${System.currentTimeMillis()}.mp4"
        val finalInternalFile = File(exportDir, finalFileName)

        try {
            // 1. Encode H.264 Video Track
            onProgress(0.04f, "Initializing video encoder...")
            encodeVideoTrack(
                project = project,
                envelopes = envelopes,
                assetCache = assetCache,
                outFile = tempVideoFile,
                onVideoProgress = { p ->
                    onProgress(0.05f + p * 0.72f, "Rendering lip-sync & stage frames (${(p * 100).toInt()}%)...")
                }
            )

            // 2. Prepare AAC Audio Track (if source audio exists)
            var hasAudio = false
            if (audioFile != null && audioFile.exists()) {
                onProgress(0.79f, "Encoding song audio track...")
                hasAudio = prepareAacAudio(audioFile, tempAudioFile, project.durationMs)
            }

            // 3. Mux Video + Audio into Final MP4
            onProgress(0.90f, "Muxing final MP4 video...")
            if (hasAudio && tempAudioFile.exists() && tempAudioFile.length() > 0) {
                muxVideoAndAudio(tempVideoFile, tempAudioFile, finalInternalFile)
            } else {
                tempVideoFile.copyTo(finalInternalFile, overwrite = true)
            }

            // 4. Publish to MediaStore Movies/LyricPulse on Android 10+ (zero permissions required!)
            onProgress(0.96f, "Saving to device Movies...")
            val shareUri = publishToGalleryAndGetShareUri(finalInternalFile, finalFileName)
            onProgress(1.0f, "Export complete!")

            ExportResult(
                filePath = finalInternalFile.absolutePath,
                shareUri = shareUri,
                durationMs = project.durationMs
            )
        } finally {
            runCatching { tempVideoFile.delete() }
            runCatching { tempAudioFile.delete() }
        }
    }

    private fun encodeVideoTrack(
        project: StudioProject,
        envelopes: List<AudioFrameEnvelope>,
        assetCache: StageAssetCache,
        outFile: File,
        onVideoProgress: (Float) -> Unit
    ) {
        val fps = 30
        val width = project.aspectRatio.widthPx
        val height = project.aspectRatio.heightPx
        val durationMs = project.durationMs.coerceIn(2_000L, 120_000L)
        val totalFrames = ((durationMs / 1000.0) * fps).toInt().coerceAtLeast(30)

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 3_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer!!.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val encodedData = encoder.getOutputBuffer(outIdx)
                        if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer?.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    }
                }
            }

            for (frameIdx in 0 until totalFrames) {
                val timeMs = (frameIdx * 1000L) / fps
                val envIdx = (timeMs / 20L).toInt()
                val env = if (envelopes.isNotEmpty()) {
                    envelopes[envIdx.coerceIn(0, envelopes.lastIndex)]
                } else {
                    AudioFrameEnvelope(0.2f, 0.2f, 0.2f, 0.2f)
                }

                val canvas = runCatching { inputSurface.lockHardwareCanvas() }
                    .getOrElse { inputSurface.lockCanvas(null) }
                try {
                    StageFrameRenderer.drawFrame(
                        canvas = canvas,
                        width = width,
                        height = height,
                        project = project,
                        timeMs = timeMs,
                        envelope = env,
                        assetCache = assetCache
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)
                if (frameIdx % 5 == 0 || frameIdx == totalFrames - 1) {
                    onVideoProgress((frameIdx + 1).toFloat() / totalFrames)
                }
            }

            drainEncoder(endOfStream = true)
            inputSurface.release()
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun prepareAacAudio(sourceFile: File, outM4a: File, maxDurationMs: Long): Boolean {
        // Check if source is already AAC/M4A; if WAV/MP3, encode PCM -> AAC
        val extractor = MediaExtractor()
        var isAlreadyAac = false
        try {
            extractor.setDataSource(sourceFile.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                    isAlreadyAac = true
                    extractor.selectTrack(i)
                    val muxer = MediaMuxer(outM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    val outTrack = muxer.addTrack(fmt)
                    muxer.start()
                    val buf = ByteBuffer.allocate(256 * 1024)
                    val info = MediaCodec.BufferInfo()
                    val maxUs = maxDurationMs * 1000L
                    while (true) {
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) break
                        val pts = extractor.sampleTime
                        if (pts > maxUs) break
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = pts
                        info.flags = extractor.sampleFlags
                        muxer.writeSampleData(outTrack, buf, info)
                        extractor.advance()
                    }
                    muxer.stop()
                    muxer.release()
                    return true
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Direct AAC check skipped: ${e.message}")
        } finally {
            runCatching { extractor.release() }
        }

        if (isAlreadyAac) return true
        return encodeSourceAudioToAac(sourceFile, outM4a, maxDurationMs)
    }

    private fun encodeSourceAudioToAac(sourceFile: File, outM4a: File, maxDurationMs: Long): Boolean {
        return runCatching {
            val pcmData = readOrDecodePcmMonoOrStereo(sourceFile) ?: return false
            val sampleRate = pcmData.sampleRate
            val channels = pcmData.channels
            val pcmBytes = pcmData.bytes

            val aacFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC,
                sampleRate,
                channels
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            var muxer: MediaMuxer? = null
            var muxerStarted = false
            var audioTrackIdx = -1

            try {
                encoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                encoder.start()
                muxer = MediaMuxer(outM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

                val bytesPerSec = sampleRate * channels * 2
                val maxBytes = ((maxDurationMs / 1000.0) * bytesPerSec).toInt().coerceAtMost(pcmBytes.size)
                var offset = 0
                var inputDone = false
                var outputDone = false
                val info = MediaCodec.BufferInfo()

                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(5_000L)
                        if (inIdx >= 0) {
                            val buf = encoder.getInputBuffer(inIdx)!!
                            buf.clear()
                            if (offset >= maxBytes) {
                                encoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val chunk = minOf(buf.remaining(), maxBytes - offset)
                                buf.put(pcmBytes, offset, chunk)
                                val ptsUs = (offset.toLong() * 1_000_000L) / bytesPerSec
                                encoder.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                                offset += chunk
                            }
                        }
                    }

                    val outIdx = encoder.dequeueOutputBuffer(info, 5_000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            audioTrackIdx = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(audioTrackIdx, outBuf, info)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
                true
            } finally {
                runCatching { encoder.stop() }
                runCatching { encoder.release() }
                if (muxerStarted) runCatching { muxer?.stop() }
                runCatching { muxer?.release() }
            }
        }.getOrElse {
            Log.e(TAG, "AAC encoding failed", it)
            false
        }
    }

    private data class DecodedPcm(val bytes: ByteArray, val sampleRate: Int, val channels: Int)

    private fun readOrDecodePcmMonoOrStereo(file: File): DecodedPcm? {
        // Fast path for WAV files
        if (file.length() > 44) {
            val header = ByteArray(4)
            RandomAccessFile(file, "r").use { it.readFully(header) }
            if (String(header) == "RIFF") {
                val all = file.readBytes()
                val bb = ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN)
                val channels = bb.getShort(22).toInt().coerceIn(1, 2)
                val sampleRate = bb.getInt(24).coerceAtLeast(8000)
                var pos = 12
                while (pos + 8 < all.size) {
                    val id = String(all, pos, 4)
                    val sz = bb.getInt(pos + 4)
                    if (id == "data") {
                        val start = pos + 8
                        val end = (start + sz).coerceAtMost(all.size)
                        return DecodedPcm(all.copyOfRange(start, end), sampleRate, channels)
                    }
                    pos += 8 + sz.coerceAtLeast(0)
                }
            }
        }

        // General MediaCodec decode path for MP3/OGG/etc.
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(file.absolutePath)
            var trackIdx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    trackIdx = i
                    fmt = f
                    break
                }
            }
            if (trackIdx < 0 || fmt == null) return null
            extractor.selectTrack(trackIdx)
            val mime = fmt.getString(MediaFormat.KEY_MIME)!!
            var sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(fmt, null, null, 0)
                start()
            }
            val outStream = java.io.ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inDone = false
            var outDone = false
            while (!outDone) {
                if (!inDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val b = codec.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(b, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = codec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        val chunk = ByteArray(info.size)
                        outBuf.position(info.offset)
                        outBuf.get(chunk)
                        outStream.write(chunk)
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true
                }
            }
            DecodedPcm(outStream.toByteArray(), sampleRate, channels.coerceIn(1, 2))
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun muxVideoAndAudio(videoFile: File, audioFile: File, finalFile: File) {
        val vExtractor = MediaExtractor()
        val aExtractor = MediaExtractor()
        val muxer = MediaMuxer(finalFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            vExtractor.setDataSource(videoFile.absolutePath)
            aExtractor.setDataSource(audioFile.absolutePath)

            vExtractor.selectTrack(0)
            val vFmt = vExtractor.getTrackFormat(0)
            val vTrack = muxer.addTrack(vFmt)

            aExtractor.selectTrack(0)
            val aFmt = aExtractor.getTrackFormat(0)
            val aTrack = muxer.addTrack(aFmt)

            muxer.start()

            val buf = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                val sz = vExtractor.readSampleData(buf, 0)
                if (sz < 0) break
                info.offset = 0
                info.size = sz
                info.presentationTimeUs = vExtractor.sampleTime
                info.flags = vExtractor.sampleFlags
                muxer.writeSampleData(vTrack, buf, info)
                vExtractor.advance()
            }

            while (true) {
                val sz = aExtractor.readSampleData(buf, 0)
                if (sz < 0) break
                info.offset = 0
                info.size = sz
                info.presentationTimeUs = aExtractor.sampleTime
                info.flags = aExtractor.sampleFlags
                muxer.writeSampleData(aTrack, buf, info)
                aExtractor.advance()
            }
        } finally {
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
            runCatching { vExtractor.release() }
            runCatching { aExtractor.release() }
        }
    }

    private fun publishToGalleryAndGetShareUri(internalFile: File, displayName: String): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/LyricPulse")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(internalFile).use { input ->
                            input.copyTo(out)
                        }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
            }.onFailure {
                Log.w(TAG, "MediaStore publish failed, internal file still ready", it)
            }
        }
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            internalFile
        )
    }

    private fun sanitizeName(name: String): String {
        return name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24).ifBlank { "SongVideo" }
    }
}
