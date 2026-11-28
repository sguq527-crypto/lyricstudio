package com.example.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.AudioFrameEnvelope
import com.example.model.AvatarStyle
import com.example.model.BackgroundMode
import com.example.model.LyricAnimationStyle
import com.example.model.LyricLine
import com.example.model.LyricPosition
import com.example.model.StudioProject
import com.example.model.VisualizerStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

class StageAssetCache(private val context: Context) {
    private val presetBitmaps = mutableMapOf<BackgroundMode, Bitmap>()
    private var customUriString: String? = null
    private var customBitmap: Bitmap? = null

    val displayTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
    }

    val monoTypeface: Typeface by lazy {
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
    }

    fun getBackgroundBitmap(mode: BackgroundMode, customUri: String?): Bitmap? {
        return when (mode) {
            BackgroundMode.PRESET_NEON_CYBER -> loadPreset(mode, R.drawable.img_stage_neon_cyber)
            BackgroundMode.PRESET_SUNSET_SYNTH -> loadPreset(mode, R.drawable.img_stage_sunset_synth)
            BackgroundMode.PRESET_VELVET_STUDIO -> loadPreset(mode, R.drawable.img_stage_velvet_studio)
            BackgroundMode.CUSTOM_IMAGE -> loadCustomBitmap(customUri)
            else -> null
        }
    }

    private fun loadPreset(mode: BackgroundMode, resId: Int): Bitmap? {
        presetBitmaps[mode]?.let { if (!it.isRecycled) return it }
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeResource(context.resources, resId, opts)?.also {
                presetBitmaps[mode] = it
            }
        }.getOrNull()
    }

    private fun loadCustomBitmap(uriStr: String?): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        if (uriStr == customUriString && customBitmap?.isRecycled == false) {
            return customBitmap
        }
        return runCatching {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = 2
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeStream(stream, null, opts)
            }?.also {
                customUriString = uriStr
                customBitmap = it
            }
        }.getOrNull()
    }
}

object StageFrameRenderer {

    private data class ParticleSeed(
        val xNorm: Float,
        val yOffset: Float,
        val speed: Float,
        val radiusFactor: Float,
        val phase: Float
    )

    private val particleSeeds = List(36) { idx ->
        val f = idx + 1
        ParticleSeed(
            xNorm = ((f * 73) % 100) / 100f,
            yOffset = ((f * 41) % 100) / 100f,
            speed = 0.08f + ((f * 19) % 10) * 0.015f,
            radiusFactor = 0.45f + ((f * 29) % 10) * 0.09f,
            phase = f * 0.63f
        )
    }

    fun drawFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        project: StudioProject,
        timeMs: Long,
        envelope: AudioFrameEnvelope,
        assetCache: StageAssetCache
    ) {
        if (width <= 0 || height <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()
        val tSec = timeMs / 1000f
        val beatHz = project.bpm.coerceIn(50, 200) / 60f
        val beatPhase = (tSec * beatHz) % 1f
        val beatPulse = (1f - beatPhase).pow(2.4f) * (0.35f + 0.65f * envelope.bass) * project.beatPulseIntensity

        val primaryColor = project.primaryColorInt
        val accentColor = project.accentColorInt

        // 1. Background Layer
        drawBackgroundLayer(
            canvas = canvas,
            w = w,
            h = h,
            tSec = tSec,
            beatPulse = beatPulse,
            envelope = envelope,
            project = project,
            assetCache = assetCache
        )

        // 2. Backdrop Dim & Stage Spotlight
        if (project.backgroundDim > 0.01f) {
            val dimPaint = Paint().apply {
                color = Color.argb((project.backgroundDim * 220).toInt().coerceIn(0, 230), 6, 7, 15)
            }
            canvas.drawRect(0f, 0f, w, h, dimPaint)
        }

        if (project.spotlightIntensity > 0.02f) {
            drawSpotlightLayer(canvas, w, h, tSec, envelope, primaryColor, accentColor, project.spotlightIntensity)
        }

        // 3. Visualizer Layer (behind avatar/lyrics)
        if (project.visualizerStyle != VisualizerStyle.NONE) {
            drawVisualizerLayer(
                canvas = canvas,
                w = w,
                h = h,
                tSec = tSec,
                envelope = envelope,
                project = project,
                primaryColor = primaryColor,
                accentColor = accentColor
            )
        }

        // 4. Floating Neon Particles
        if (project.particleIntensity > 0.02f) {
            drawParticles(canvas, w, h, tSec, envelope, primaryColor, accentColor, project.particleIntensity)
        }

        // 5. Lip-Sync Motion Character Layer
        if (project.avatarStyle != AvatarStyle.LYRIC_ONLY) {
            val activeLine = project.lyrics.firstOrNull { timeMs in it.startMs..it.endMs }
            val vowelShape = estimateVowelShape(activeLine, timeMs)
            drawAvatarLayer(
                canvas = canvas,
                w = w,
                h = h,
                tSec = tSec,
                beatPhase = beatPhase,
                beatPulse = beatPulse,
                envelope = envelope,
                vowelShape = vowelShape,
                project = project
            )
        }

        // 6. Glitch / Scanline / Vignette Effects
        drawBeatVignetteAndGlitch(canvas, w, h, tSec, beatPulse, envelope, primaryColor, accentColor, project.glitchIntensity)

        // 7. Kinetic Lyrics Layer
        drawLyricsLayer(
            canvas = canvas,
            w = w,
            h = h,
            timeMs = timeMs,
            beatPulse = beatPulse,
            envelope = envelope,
            project = project,
            typeface = assetCache.displayTypeface
        )
    }

    private fun drawBackgroundLayer(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        beatPulse: Float,
        envelope: AudioFrameEnvelope,
        project: StudioProject,
        assetCache: StageAssetCache
    ) {
        val bgBitmap = assetCache.getBackgroundBitmap(project.backgroundMode, project.customBackgroundUri)
        if (bgBitmap != null) {
            val zoom = 1.04f + beatPulse * 0.045f + sin(tSec * 0.7f) * 0.015f
            val panX = sin(tSec * 0.45f) * w * 0.02f
            val srcRatio = bgBitmap.width.toFloat() / bgBitmap.height.toFloat()
            val dstRatio = w / h

            val drawW: Float
            val drawH: Float
            if (srcRatio > dstRatio) {
                drawH = h * zoom
                drawW = drawH * srcRatio
            } else {
                drawW = w * zoom
                drawH = drawW / srcRatio
            }
            val left = (w - drawW) / 2f + panX
            val top = (h - drawH) / 2f
            val dstRect = RectF(left, top, left + drawW, top + drawH)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bgBitmap, null, dstRect, paint)
            return
        }

        // Procedural animated shader-like backgrounds
        val basePaint = Paint()
        basePaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(0xFF070812.toInt(), 0xFF121029.toInt(), 0xFF090B16.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, basePaint)

        when (project.backgroundMode) {
            BackgroundMode.SHADER_AURORA -> drawAuroraShader(canvas, w, h, tSec, envelope, project.primaryColorInt, project.accentColorInt)
            BackgroundMode.SHADER_CYBER_GRID -> drawCyberGridShader(canvas, w, h, tSec, beatPulse, project.primaryColorInt, project.accentColorInt)
            else -> drawPlasmaShader(canvas, w, h, tSec, envelope, project.primaryColorInt, project.accentColorInt)
        }
    }

    private fun drawAuroraShader(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        envelope: AudioFrameEnvelope,
        primaryColor: Int,
        accentColor: Int
    ) {
        val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (layer in 0..2) {
            val path = Path()
            val baseY = h * (0.28f + layer * 0.16f)
            val amp = h * (0.06f + envelope.rms * 0.05f)
            path.moveTo(0f, h)
            path.lineTo(0f, baseY)
            val steps = 18
            for (i in 0..steps) {
                val x = w * (i.toFloat() / steps)
                val y = baseY + sin(i * 0.45f + tSec * (0.9f + layer * 0.3f) + layer * 1.4f) * amp
                path.lineTo(x, y)
            }
            path.lineTo(w, h)
            path.close()

            val col = if (layer % 2 == 0) primaryColor else accentColor
            ribbonPaint.shader = LinearGradient(
                0f, baseY - amp, 0f, h,
                withAlpha(col, 90 - layer * 18),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(path, ribbonPaint)
        }
    }

    private fun drawCyberGridShader(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        beatPulse: Float,
        primaryColor: Int,
        accentColor: Int
    ) {
        val horizonY = h * 0.52f
        val sunRadius = min(w, h) * (0.18f + beatPulse * 0.025f)
        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w / 2f, horizonY - sunRadius, w / 2f, horizonY + sunRadius * 0.3f,
                accentColor, primaryColor, Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(w / 2f, horizonY - sunRadius * 0.25f, sunRadius, sunPaint)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(primaryColor, 130)
            strokeWidth = max(1.5f, w * 0.0028f)
        }
        // Perspective vertical lines
        val vanishX = w / 2f
        for (i in -8..8) {
            val bottomX = vanishX + i * (w * 0.14f)
            canvas.drawLine(vanishX + i * (w * 0.015f), horizonY, bottomX, h, gridPaint)
        }
        // Scrolling horizontal depth lines
        val scroll = (tSec * 1.4f) % 1f
        for (row in 0..10) {
            val p = ((row + scroll) / 11f).pow(2.1f)
            val y = horizonY + p * (h - horizonY)
            gridPaint.alpha = (40 + p * 170).toInt().coerceIn(0, 220)
            canvas.drawLine(0f, y, w, y, gridPaint)
        }
    }

    private fun drawPlasmaShader(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        envelope: AudioFrameEnvelope,
        primaryColor: Int,
        accentColor: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0..3) {
            val cx = w * (0.5f + 0.32f * cos(tSec * (0.55f + i * 0.15f) + i * 1.7f))
            val cy = h * (0.45f + 0.28f * sin(tSec * (0.42f + i * 0.12f) + i * 2.1f))
            val r = min(w, h) * (0.38f + envelope.rms * 0.14f)
            val col = if (i % 2 == 0) primaryColor else accentColor
            paint.shader = RadialGradient(
                cx, cy, r,
                withAlpha(col, 115), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, paint)
        }
    }

    private fun drawSpotlightLayer(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        envelope: AudioFrameEnvelope,
        primaryColor: Int,
        accentColor: Int,
        intensity: Float
    ) {
        val sway = sin(tSec * 0.8f) * w * 0.12f
        val beamPath = Path().apply {
            moveTo(w * 0.5f + sway * 0.2f, -20f)
            lineTo(w * 0.08f + sway, h * 0.9f)
            lineTo(w * 0.92f + sway, h * 0.9f)
            close()
        }
        val alpha = ((45 + envelope.rms * 70) * intensity).toInt().coerceIn(0, 140)
        val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                w / 2f, 0f, w / 2f, h * 0.9f,
                withAlpha(primaryColor, alpha),
                withAlpha(accentColor, 0),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(beamPath, beamPaint)
    }

    private fun drawVisualizerLayer(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        envelope: AudioFrameEnvelope,
        project: StudioProject,
        primaryColor: Int,
        accentColor: Int
    ) {
        val centerX = w * 0.5f
        val centerY = when (project.avatarStyle) {
            AvatarStyle.LYRIC_ONLY -> h * 0.45f
            else -> h * 0.41f
        }

        when (project.visualizerStyle) {
            VisualizerStyle.CIRCULAR_HALO -> {
                val baseRadius = min(w, h) * if (project.avatarStyle == AvatarStyle.LYRIC_ONLY) 0.22f else 0.27f
                val bars = 48
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = max(3f, min(w, h) * 0.007f)
                }
                for (i in 0 until bars) {
                    val angle = (i.toFloat() / bars) * (2f * PI.toFloat()) - PI.toFloat() / 2f
                    val bandEnergy = when (i % 3) {
                        0 -> envelope.bass
                        1 -> envelope.mid
                        else -> envelope.high
                    }
                    val harmonic = 0.5f + 0.5f * sin(i * 0.8f + tSec * 7f)
                    val len = min(w, h) * (0.015f + bandEnergy * 0.095f * harmonic)
                    val r1 = baseRadius
                    val r2 = baseRadius + len
                    val cosA = cos(angle)
                    val sinA = sin(angle)
                    barPaint.color = if (i % 2 == 0) withAlpha(primaryColor, 210) else withAlpha(accentColor, 210)
                    canvas.drawLine(
                        centerX + cosA * r1,
                        centerY + sinA * r1,
                        centerX + cosA * r2,
                        centerY + sinA * r2,
                        barPaint
                    )
                }
            }

            VisualizerStyle.MIRROR_BARS -> {
                val barCount = 28
                val barW = w / (barCount * 1.6f)
                val gap = w / barCount
                val anchorY = h * 0.72f
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until barCount) {
                    val distFromCenter = abs(i - barCount / 2f) / (barCount / 2f)
                    val energy = (envelope.bass * (1f - distFromCenter) + envelope.mid * 0.6f + envelope.high * distFromCenter)
                        .coerceIn(0f, 1.3f)
                    val osc = 0.55f + 0.45f * sin(i * 0.9f + tSec * 9f)
                    val barH = h * (0.02f + energy * 0.16f * osc)
                    val x = gap * i + (gap - barW) / 2f
                    paint.color = if (i % 2 == 0) withAlpha(primaryColor, 185) else withAlpha(accentColor, 185)
                    canvas.drawRoundRect(
                        RectF(x, anchorY - barH, x + barW, anchorY + barH * 0.35f),
                        barW / 2f, barW / 2f, paint
                    )
                }
            }

            VisualizerStyle.HORIZON_WAVE -> {
                val path = Path()
                val baseY = h * 0.66f
                val steps = 40
                path.moveTo(0f, baseY)
                for (i in 0..steps) {
                    val x = w * (i.toFloat() / steps)
                    val env = sin(PI.toFloat() * (i.toFloat() / steps))
                    val y = baseY + sin(i * 0.45f - tSec * 8f) * h * (0.015f + envelope.rms * 0.11f) * env
                    path.lineTo(x, y)
                }
                val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(4f, min(w, h) * 0.008f)
                    shader = LinearGradient(0f, baseY, w, baseY, primaryColor, accentColor, Shader.TileMode.CLAMP)
                }
                canvas.drawPath(path, wavePaint)
            }

            VisualizerStyle.NONE -> Unit
        }
    }

    private fun drawParticles(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        envelope: AudioFrameEnvelope,
        primaryColor: Int,
        accentColor: Int,
        intensity: Float
    ) {
        val count = (particleSeeds.size * intensity).toInt().coerceIn(0, particleSeeds.size)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val speedBoost = 1f + envelope.rms * 1.4f
        for (i in 0 until count) {
            val s = particleSeeds[i]
            val yProgress = (s.yOffset + tSec * s.speed * speedBoost) % 1f
            val y = h * (1f - yProgress)
            val x = w * s.xNorm + sin(tSec * 1.8f + s.phase) * w * 0.03f
            val r = min(w, h) * 0.005f * s.radiusFactor * (0.8f + envelope.high * 0.8f)
            val alpha = ((sin(yProgress * PI.toFloat()) * 190f) * intensity).toInt().coerceIn(0, 220)
            paint.color = if (i % 2 == 0) withAlpha(primaryColor, alpha) else withAlpha(accentColor, alpha)
            canvas.drawCircle(x, y, r, paint)
        }
    }

    private data class VowelViseme(
        val openness: Float,
        val widthScale: Float,
        val roundness: Float
    )

    private fun estimateVowelShape(line: LyricLine?, timeMs: Long): VowelViseme {
        if (line == null || line.text.isBlank()) {
            return VowelViseme(openness = 0.65f, widthScale = 1.0f, roundness = 0.35f)
        }
        val dur = (line.endMs - line.startMs).coerceAtLeast(1L)
        val progress = ((timeMs - line.startMs).toFloat() / dur).coerceIn(0f, 0.999f)
        val chars = line.text.lowercase()
        val idx = (progress * chars.length).toInt().coerceIn(0, chars.lastIndex)
        val ch = chars[idx]
        return when (ch) {
            'a' -> VowelViseme(1.0f, 1.05f, 0.2f)
            'o', 'u' -> VowelViseme(0.75f, 0.65f, 0.95f)
            'e', 'i' -> VowelViseme(0.55f, 1.25f, 0.1f)
            'm', 'b', 'p' -> VowelViseme(0.12f, 0.9f, 0.2f)
            ' ' -> VowelViseme(0.25f, 0.95f, 0.25f)
            else -> VowelViseme(0.62f, 1.0f, 0.3f)
        }
    }

    private fun drawAvatarLayer(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        beatPhase: Float,
        beatPulse: Float,
        envelope: AudioFrameEnvelope,
        vowelShape: VowelViseme,
        project: StudioProject
    ) {
        val unit = min(w, h)
        val centerX = w * 0.5f
        val baseCenterY = when (project.lyricPosition) {
            LyricPosition.CENTER -> h * 0.35f
            LyricPosition.TOP -> h * 0.48f
            LyricPosition.BOTTOM -> h * 0.41f
        }

        val bounceY = sin(beatPhase * 2f * PI.toFloat()) * unit * 0.016f * project.headBounceIntensity * (0.4f + envelope.bass)
        val swayX = sin(tSec * 2.1f) * unit * 0.012f * project.headBounceIntensity
        val headTiltDeg = sin(tSec * 1.9f) * 5.5f * project.headBounceIntensity + envelope.bass * 2.5f * sin(tSec * 4f)

        val vocalEnergy = ((envelope.mid * 0.7f + envelope.rms * 0.35f) * project.lipSyncSensitivity).coerceIn(0f, 1f)
        val mouthOpen = (vocalEnergy * vowelShape.openness).coerceIn(0.04f, 1.0f)
        val mouthWidthScale = vowelShape.widthScale

        val primaryColor = project.primaryColorInt
        val accentColor = project.accentColorInt

        canvas.save()
        canvas.translate(centerX + swayX, baseCenterY + bounceY)
        canvas.rotate(headTiltDeg)

        val headR = unit * 0.135f

        // Aura glow behind character
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f, 0f, headR * 2.1f,
                withAlpha(primaryColor, (75 + envelope.rms * 95).toInt().coerceIn(0, 180)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(0f, 0f, headR * 2.1f, auraPaint)

        // Shoulders / Torso silhouette
        val torsoPath = Path().apply {
            moveTo(-headR * 1.45f, headR * 2.1f)
            quadTo(-headR * 1.35f, headR * 1.05f, -headR * 0.42f, headR * 0.96f)
            lineTo(headR * 0.42f, headR * 0.96f)
            quadTo(headR * 1.35f, headR * 1.05f, headR * 1.45f, headR * 2.1f)
            close()
        }
        val torsoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, headR * 0.95f, 0f, headR * 2.1f,
                0xFF1D2036.toInt(), 0xFF0A0B14.toInt(), Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(torsoPath, torsoPaint)

        // Glowing collar trim
        val collarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = headR * 0.06f
            color = primaryColor
        }
        canvas.drawArc(
            RectF(-headR * 0.55f, headR * 0.85f, headR * 0.55f, headR * 1.35f),
            10f, 160f, false, collarPaint
        )

        // Neck
        val neckPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF23263E.toInt() }
        canvas.drawRoundRect(
            RectF(-headR * 0.24f, headR * 0.72f, headR * 0.24f, headR * 1.12f),
            headR * 0.1f, headR * 0.1f, neckPaint
        )

        when (project.avatarStyle) {
            AvatarStyle.CYBER_VOCALIST -> drawCyberVocalistHead(
                canvas, headR, tSec, mouthOpen, mouthWidthScale, vowelShape.roundness,
                envelope, primaryColor, accentColor
            )
            AvatarStyle.NEON_IDOL -> drawPopIdolHead(
                canvas, headR, tSec, mouthOpen, mouthWidthScale, vowelShape.roundness,
                envelope, primaryColor, accentColor
            )
            AvatarStyle.HOLO_DJ -> drawHoloDjHead(
                canvas, headR, tSec, mouthOpen, envelope, primaryColor, accentColor
            )
            AvatarStyle.LYRIC_ONLY -> Unit
        }

        canvas.restore()
    }

    private fun drawCyberVocalistHead(
        canvas: Canvas,
        headR: Float,
        tSec: Float,
        mouthOpen: Float,
        mouthWidthScale: Float,
        roundness: Float,
        envelope: AudioFrameEnvelope,
        primaryColor: Int,
        accentColor: Int
    ) {
        // Stylized hair back aura
        val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, -headR * 1.25f, 0f, headR * 1.1f,
                withAlpha(accentColor, 220), withAlpha(primaryColor, 170), Shader.TileMode.CLAMP
            )
        }
        canvas.drawOval(RectF(-headR * 1.08f, -headR * 1.2f, headR * 1.08f, headR * 0.95f), hairPaint)

        // Face oval
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, -headR, 0f, headR,
                0xFF2B2F4C.toInt(), 0xFF1A1D32.toInt(), Shader.TileMode.CLAMP
            )
        }
        canvas.drawOval(RectF(-headR * 0.86f, -headR * 0.95f, headR * 0.86f, headR * 0.95f), facePaint)

        // Rim light outline
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = headR * 0.045f
            color = withAlpha(primaryColor, 200)
        }
        canvas.drawOval(RectF(-headR * 0.86f, -headR * 0.95f, headR * 0.86f, headR * 0.95f), rimPaint)

        // Neon Visor / Expressive Eyes
        val blink = if ((tSec % 4.2f) > 4.05f) 0.15f else 1.0f
        val eyeY = -headR * 0.14f
        val eyeOffsetX = headR * 0.34f
        val eyeW = headR * 0.18f
        val eyeH = headR * 0.11f * blink

        val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(primaryColor, 48)
        }
        canvas.drawRoundRect(
            RectF(-headR * 0.72f, eyeY - headR * 0.17f, headR * 0.72f, eyeY + headR * 0.17f),
            headR * 0.14f, headR * 0.14f, visorPaint
        )
        val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
        }
        canvas.drawOval(RectF(-eyeOffsetX - eyeW, eyeY - eyeH, -eyeOffsetX + eyeW, eyeY + eyeH), eyePaint)
        canvas.drawOval(RectF(eyeOffsetX - eyeW, eyeY - eyeH, eyeOffsetX + eyeW, eyeY + eyeH), eyePaint)

        // Eyebrows lift slightly with vocal high energy
        val browLift = envelope.high * headR * 0.07f
        val browPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeWidth = headR * 0.05f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(-eyeOffsetX - eyeW, eyeY - headR * 0.22f - browLift, -eyeOffsetX + eyeW, eyeY - headR * 0.25f - browLift, browPaint)
        canvas.drawLine(eyeOffsetX - eyeW, eyeY - headR * 0.25f - browLift, eyeOffsetX + eyeW, eyeY - headR * 0.22f - browLift, browPaint)

        // Articulated Lip-Sync Mouth
        drawLipSyncMouth(
            canvas = canvas,
            y = headR * 0.42f,
            headR = headR,
            mouthOpen = mouthOpen,
            mouthWidthScale = mouthWidthScale,
            roundness = roundness,
            lipColor = accentColor
        )
    }

    private fun drawPopIdolHead(
        canvas: Canvas,
        headR: Float,
        tSec: Float,
        mouthOpen: Float,
        mouthWidthScale: Float,
        roundness: Float,
        envelope: AudioFrameEnvelope,
        primaryColor: Int,
        accentColor: Int
    ) {
        // Headphone band
        val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = headR * 0.14f
            color = accentColor
        }
        canvas.drawArc(RectF(-headR * 1.05f, -headR * 1.15f, headR * 1.05f, headR * 0.8f), 185f, 170f, false, bandPaint)

        // Face
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, -headR, 0f, headR, 0xFF34385A.toInt(), 0xFF1F223A.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawOval(RectF(-headR * 0.85f, -headR * 0.92f, headR * 0.85f, headR * 0.92f), facePaint)

        // Glowing Headphone Earcups
        val cupPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF141626.toInt() }
        val cupGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = headR * 0.06f
            color = primaryColor
        }
        val cupW = headR * 0.24f
        val cupH = headR * 0.36f
        val leftCup = RectF(-headR * 1.05f, -cupH, -headR * 0.72f, cupH)
        val rightCup = RectF(headR * 0.72f, -cupH, headR * 1.05f, cupH)
        canvas.drawRoundRect(leftCup, cupW, cupW, cupPaint)
        canvas.drawRoundRect(rightCup, cupW, cupW, cupPaint)
        canvas.drawRoundRect(leftCup, cupW, cupW, cupGlow)
        canvas.drawRoundRect(rightCup, cupW, cupW, cupGlow)

        // Expressive Eyes
        val blink = if ((tSec % 3.7f) > 3.56f) 0.12f else 1.0f
        val eyeY = -headR * 0.14f
        val eyeX = headR * 0.33f
        val eyeR = headR * 0.12f
        val eyeWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val iris = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor }
        canvas.drawOval(RectF(-eyeX - eyeR, eyeY - eyeR * blink, -eyeX + eyeR, eyeY + eyeR * blink), eyeWhite)
        canvas.drawOval(RectF(eyeX - eyeR, eyeY - eyeR * blink, eyeX + eyeR, eyeY + eyeR * blink), eyeWhite)
        canvas.drawCircle(-eyeX, eyeY, eyeR * 0.55f * blink, iris)
        canvas.drawCircle(eyeX, eyeY, eyeR * 0.55f * blink, iris)

        // Lip-Sync Mouth
        drawLipSyncMouth(
            canvas = canvas,
            y = headR * 0.38f,
            headR = headR,
            mouthOpen = mouthOpen,
            mouthWidthScale = mouthWidthScale,
            roundness = roundness,
            lipColor = accentColor
        )

        // Studio handheld microphone rising near chin with vocal energy
        val micLift = envelope.mid * headR * 0.09f
        val micX = headR * 0.45f
        val micY = headR * 0.78f - micLift
        val micStickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF282C44.toInt()
            strokeWidth = headR * 0.14f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(micX, micY, micX + headR * 0.48f, micY + headR * 0.85f, micStickPaint)
        val micHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFCFD8EE.toInt() }
        canvas.drawCircle(micX, micY, headR * 0.17f, micHeadPaint)
        val micRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = headR * 0.04f
            color = primaryColor
        }
        canvas.drawCircle(micX, micY, headR * 0.17f, micRingPaint)
    }

    private fun drawHoloDjHead(
        canvas: Canvas,
        headR: Float,
        tSec: Float,
        mouthOpen: Float,
        envelope: AudioFrameEnvelope,
        primaryColor: Int,
        accentColor: Int
    ) {
        // Futuristic Helmet Shell
        val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(-headR, -headR, headR, headR, 0xFF2C3152.toInt(), 0xFF141628.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(
            RectF(-headR * 0.96f, -headR * 0.98f, headR * 0.96f, headR * 0.95f),
            headR * 0.62f, headR * 0.62f, shellPaint
        )
        val shellRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = headR * 0.05f
            color = primaryColor
        }
        canvas.drawRoundRect(
            RectF(-headR * 0.96f, -headR * 0.98f, headR * 0.96f, headR * 0.95f),
            headR * 0.62f, headR * 0.62f, shellRim
        )

        // Dark Glass Visor
        val visorRect = RectF(-headR * 0.78f, -headR * 0.56f, headR * 0.78f, headR * 0.68f)
        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF070812.toInt() }
        canvas.drawRoundRect(visorRect, headR * 0.42f, headR * 0.42f, glassPaint)

        // LED Eyes (digital chevrons / pulses)
        val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
            strokeWidth = headR * 0.08f
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val eyeY = -headR * 0.16f
        val eyeX = headR * 0.34f
        val arch = headR * (0.08f + envelope.high * 0.06f)
        canvas.drawArc(RectF(-eyeX - headR * 0.14f, eyeY - arch, -eyeX + headR * 0.14f, eyeY + arch), 190f, 160f, false, eyePaint)
        canvas.drawArc(RectF(eyeX - headR * 0.14f, eyeY - arch, eyeX + headR * 0.14f, eyeY + arch), 190f, 160f, false, eyePaint)

        // LED Equalizer Lip-Sync Mouth inside Visor
        val cols = 9
        val mouthW = headR * 1.05f
        val barW = mouthW / (cols * 1.5f)
        val step = mouthW / cols
        val mouthY = headR * 0.32f
        val eqPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until cols) {
            val centerFactor = 1f - abs(i - (cols - 1) / 2f) / (cols / 2f)
            val hBar = headR * (0.04f + mouthOpen * 0.24f * (0.45f + 0.55f * centerFactor) * (0.7f + 0.3f * sin(tSec * 14f + i)))
            val x = -mouthW / 2f + i * step + (step - barW) / 2f
            eqPaint.color = if (i % 2 == 0) accentColor else primaryColor
            canvas.drawRoundRect(RectF(x, mouthY - hBar, x + barW, mouthY + hBar), barW / 2f, barW / 2f, eqPaint)
        }
    }

    private fun drawLipSyncMouth(
        canvas: Canvas,
        y: Float,
        headR: Float,
        mouthOpen: Float,
        mouthWidthScale: Float,
        roundness: Float,
        lipColor: Int
    ) {
        val baseHalfW = headR * 0.25f * mouthWidthScale * (1f - roundness * 0.2f)
        val openHalfH = headR * (0.025f + mouthOpen * 0.19f)

        // Dark mouth interior
        val innerRect = RectF(-baseHalfW, y - openHalfH, baseHalfW, y + openHalfH)
        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0A0612.toInt() }
        canvas.drawOval(innerRect, innerPaint)

        // Subtle teeth row when singing open vowels
        if (mouthOpen > 0.22f) {
            canvas.save()
            val clipPath = Path().apply { addOval(innerRect, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            val teethPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEFF4FF.toInt() }
            canvas.drawRect(-baseHalfW * 0.85f, y - openHalfH, baseHalfW * 0.85f, y - openHalfH * 0.38f, teethPaint)
            val tonguePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD94A78.toInt() }
            canvas.drawOval(RectF(-baseHalfW * 0.55f, y + openHalfH * 0.15f, baseHalfW * 0.55f, y + openHalfH * 1.1f), tonguePaint)
            canvas.restore()
        }

        // Glowing Lip Contour
        val lipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = headR * 0.055f
            color = lipColor
        }
        canvas.drawOval(innerRect, lipPaint)
    }

    private fun drawBeatVignetteAndGlitch(
        canvas: Canvas,
        w: Float,
        h: Float,
        tSec: Float,
        beatPulse: Float,
        envelope: AudioFrameEnvelope,
        primaryColor: Int,
        accentColor: Int,
        glitchIntensity: Float
    ) {
        // Subtle radial vignette
        val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w / 2f, h / 2f, max(w, h) * 0.72f,
                Color.TRANSPARENT,
                Color.argb((95 + beatPulse * 45).toInt().coerceIn(0, 160), 4, 5, 12),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, vigPaint)

        // Beat Glitch Slices + Scanlines
        if (glitchIntensity > 0.03f && (envelope.bass > 0.45f || beatPulse > 0.4f)) {
            val scanPaint = Paint().apply {
                color = Color.argb((glitchIntensity * 45).toInt().coerceIn(0, 65), 255, 255, 255)
                strokeWidth = 2f
            }
            val step = max(8, (h / 45).toInt())
            for (y in 0 until h.toInt() step step) {
                canvas.drawLine(0f, y.toFloat(), w, y.toFloat(), scanPaint)
            }

            val slicePaint = Paint()
            for (s in 0..2) {
                val sliceY = ((sin(tSec * 29f + s * 4.1f) * 0.5f + 0.5f) * h)
                val sliceH = h * (0.012f + glitchIntensity * 0.025f)
                slicePaint.color = withAlpha(if (s % 2 == 0) primaryColor else accentColor, (glitchIntensity * 90).toInt().coerceIn(0, 120))
                canvas.drawRect(0f, sliceY, w, sliceY + sliceH, slicePaint)
            }
        }
    }

    private fun drawLyricsLayer(
        canvas: Canvas,
        w: Float,
        h: Float,
        timeMs: Long,
        beatPulse: Float,
        envelope: AudioFrameEnvelope,
        project: StudioProject,
        typeface: Typeface
    ) {
        val activeIdx = project.lyrics.indexOfFirst { timeMs in it.startMs..it.endMs }
        val activeLine = if (activeIdx >= 0) project.lyrics[activeIdx] else null
        val nextLine = when {
            activeIdx >= 0 && activeIdx + 1 < project.lyrics.size -> project.lyrics[activeIdx + 1]
            activeIdx < 0 -> project.lyrics.firstOrNull { it.startMs > timeMs && it.startMs - timeMs < 2500L }
            else -> null
        }

        if (activeLine == null && nextLine == null) return

        val unit = min(w, h)
        val anchorY = when (project.lyricPosition) {
            LyricPosition.TOP -> h * 0.16f
            LyricPosition.CENTER -> h * 0.66f
            LyricPosition.BOTTOM -> h * 0.80f
        }

        val fontSize = unit * 0.056f * project.lyricFontScale
        val mainPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = fontSize
            textAlign = Paint.Align.CENTER
            color = Color.WHITE
            setShadowLayer(12f, 0f, 3f, Color.argb(200, 0, 0, 0))
        }

        if (activeLine != null) {
            val dur = (activeLine.endMs - activeLine.startMs).coerceAtLeast(1L)
            val progress = ((timeMs - activeLine.startMs).toFloat() / dur).coerceIn(0f, 1f)
            val lines = wrapText(activeLine.text, mainPaint, w * 0.84f)
            val lineHeight = fontSize * 1.24f
            val blockStartY = anchorY - ((lines.size - 1) * lineHeight) / 2f

            canvas.save()
            val scale = when (project.lyricStyle) {
                LyricAnimationStyle.NEON_BOUNCE -> 1f + beatPulse * 0.11f + envelope.mid * 0.04f
                LyricAnimationStyle.KINETIC_POP -> 0.94f + min(1f, progress * 5f) * 0.10f
                else -> 1f + beatPulse * 0.03f
            }
            canvas.scale(scale, scale, w / 2f, anchorY)

            if (project.lyricStyle == LyricAnimationStyle.KINETIC_POP) {
                val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = withAlpha(project.primaryColorInt, 55)
                }
                val pillPad = fontSize * 0.65f
                val pillRect = RectF(
                    w * 0.09f,
                    blockStartY - fontSize,
                    w * 0.91f,
                    blockStartY + (lines.size - 1) * lineHeight + pillPad * 0.6f
                )
                canvas.drawRoundRect(pillRect, pillPad, pillPad, pillPaint)
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                    color = withAlpha(project.primaryColorInt, 180)
                }
                canvas.drawRoundRect(pillRect, pillPad, pillPad, borderPaint)
            }

            val totalChars = lines.sumOf { it.length }.coerceAtLeast(1)
            val litChars = (progress * totalChars).toInt()
            var consumedChars = 0

            lines.forEachIndexed { lineIdx, lineText ->
                val yPos = blockStartY + lineIdx * lineHeight
                when (project.lyricStyle) {
                    LyricAnimationStyle.KARAOKE_GLOW -> {
                        val lineWidth = mainPaint.measureText(lineText)
                        val startX = (w - lineWidth) / 2f
                        val charsLitInLine = (litChars - consumedChars).coerceIn(0, lineText.length)
                        val litWidth = mainPaint.measureText(lineText.substring(0, charsLitInLine))

                        // Unlit base
                        mainPaint.color = Color.argb(175, 235, 240, 255)
                        canvas.drawText(lineText, w / 2f, yPos, mainPaint)

                        // Lit karaoke sweep clip
                        if (litWidth > 1f) {
                            canvas.save()
                            canvas.clipRect(startX - 10f, yPos - fontSize * 1.2f, startX + litWidth, yPos + fontSize * 0.4f)
                            mainPaint.color = project.primaryColorInt
                            canvas.drawText(lineText, w / 2f, yPos, mainPaint)
                            canvas.restore()
                        }
                    }

                    LyricAnimationStyle.CINEMATIC_FADE -> {
                        val fadeIn = (progress * 5f).coerceIn(0f, 1f)
                        val fadeOut = ((1f - progress) * 5f).coerceIn(0f, 1f)
                        val alpha = (min(fadeIn, fadeOut) * 255).toInt().coerceIn(0, 255)
                        mainPaint.color = Color.argb(alpha, 248, 250, 255)
                        canvas.drawText(lineText, w / 2f, yPos, mainPaint)
                    }

                    else -> {
                        mainPaint.color = Color.WHITE
                        canvas.drawText(lineText, w / 2f, yPos, mainPaint)
                    }
                }
                consumedChars += lineText.length
            }
            canvas.restore()
        }

        // Next line preview
        if (nextLine != null) {
            val nextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                textSize = fontSize * 0.62f
                textAlign = Paint.Align.CENTER
                color = Color.argb(145, 200, 210, 235)
            }
            val previewY = anchorY + fontSize * 1.85f
            if (previewY < h - fontSize * 0.6f) {
                canvas.drawText(nextLine.text, w / 2f, previewY, nextPaint)
            }
        }
    }

    private fun wrapText(text: String, paint: TextPaint, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
                current = StringBuilder(candidate)
            } else {
                lines += current.toString()
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines.ifEmpty { listOf(text) }
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
