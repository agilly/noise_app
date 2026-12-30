package com.ninesisters.noise

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

object MixArtworkRenderer {
    private val BROWN = Color.parseColor("#D08C54")
    private val GREEN = Color.parseColor("#56A878")
    private val DELTA = Color.parseColor("#9B7BFF")
    private val THETA = Color.parseColor("#5B9BF0")
    private val BG_DARK = Color.parseColor("#0A0C10")

    fun render(
        noiseLevel: Float,
        mix: Float,
        binaural34: Float,
        binaural54: Float,
        sizePx: Int = 512,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = sizePx / 2f
        val cy = sizePx / 2f

        val brownW = (noiseLevel * (1f - mix)).coerceAtLeast(0f)
        val greenW = (noiseLevel * mix).coerceAtLeast(0f)
        val deltaW = binaural34.coerceAtLeast(0f)
        val thetaW = binaural54.coerceAtLeast(0f)

        val segments = listOf(
            brownW to BROWN,
            greenW to GREEN,
            deltaW to DELTA,
            thetaW to THETA,
        ).filter { it.first > 0.005f }

        // 1. Dark base
        canvas.drawColor(BG_DARK)

        if (segments.isNotEmpty()) {
            val total = segments.sumOf { it.first.toDouble() }.toFloat()

            // 2. Proportional full-bleed tinted gradient backdrop so SystemUI mini-player
            //    extracts the exact active mix colors for its Spotify-style card background.
            if (segments.size == 1) {
                val c = tintDark(segments[0].second, 0.42f)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx,
                        cy,
                        sizePx * 0.85f,
                        tintDark(segments[0].second, 0.58f),
                        c,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bgPaint)
            } else {
                val bgColors = IntArray(segments.size)
                val bgStops = FloatArray(segments.size)
                var acc = 0f
                for (i in segments.indices) {
                    val frac = segments[i].first / total
                    bgColors[i] = tintDark(segments[i].second, 0.52f)
                    bgStops[i] = (acc + frac * 0.5f).coerceIn(0f, 1f)
                    acc += frac
                }
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f,
                        0f,
                        sizePx.toFloat(),
                        sizePx.toFloat(),
                        bgColors,
                        bgStops,
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), bgPaint)

                val vignette = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx,
                        cy,
                        sizePx * 0.72f,
                        Color.argb(55, 10, 12, 16),
                        Color.argb(175, 10, 12, 16),
                        Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), vignette)
            }

            // 3. Proportional Aurora Eclipse halo around the dark orb
            val ringRadius = sizePx * 0.305f
            val sweepShader = buildSweepShader(cx, cy, segments, total, 255)
            val bloomShader = buildSweepShader(cx, cy, segments, total, 215)

            val bloomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = bloomShader
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.12f
                maskFilter = BlurMaskFilter(sizePx * 0.085f, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.drawCircle(cx, cy, ringRadius, bloomPaint)

            val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = sweepShader
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.022f
            }
            canvas.drawCircle(cx, cy, ringRadius, rimPaint)
        }

        // 4. Matte dark eclipse orb
        val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(242, 10, 12, 16)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, sizePx * 0.285f, orbPaint)

        // 5. Calm glowing white sine wave centered across the eclipse orb (matching app logo)
        val wavePath = Path()
        val waveHalfWidth = sizePx * 0.19f
        val waveAmp = sizePx * 0.055f
        val steps = 80
        for (i in 0..steps) {
            val t = i.toFloat() / steps // 0..1
            val x = (cx - waveHalfWidth) + t * (2f * waveHalfWidth)
            // Smooth Hann window taper so wave starts & ends gently at zero
            val window = sin(PI * t).toFloat()
            val y = cy - sin(2.0 * PI * 1.5 * t - PI / 2.0).toFloat() * waveAmp * window
            if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
        }

        val waveGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.032f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            maskFilter = BlurMaskFilter(sizePx * 0.024f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawPath(wavePath, waveGlowPaint)

        val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.018f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(wavePath, wavePaint)

        return bmp
    }

    private fun buildSweepShader(
        cx: Float,
        cy: Float,
        segments: List<Pair<Float, Int>>,
        total: Float,
        alpha: Int,
    ): Shader {
        if (segments.size == 1) {
            val c = withAlpha(segments[0].second, alpha)
            return SweepGradient(cx, cy, intArrayOf(c, c), floatArrayOf(0f, 1f))
        }

        val colors = ArrayList<Int>(segments.size * 2 + 2)
        val stops = ArrayList<Float>(segments.size * 2 + 2)

        val seam = withAlpha(lerpColor(segments.last().second, segments.first().second, 0.5f), alpha)
        colors.add(seam)
        stops.add(0f)

        var cursor = 0f
        for ((w, col) in segments) {
            val frac = w / total
            val start = cursor
            val end = cursor + frac
            val feather = min(0.032f, frac * 0.28f)
            val c = withAlpha(col, alpha)
            colors.add(c)
            stops.add((start + feather).coerceIn(0f, 1f))
            colors.add(c)
            stops.add((end - feather).coerceIn(0f, 1f))
            cursor = end
        }

        colors.add(seam)
        stops.add(1f)

        val shader = SweepGradient(cx, cy, colors.toIntArray(), stops.toFloatArray())
        val matrix = Matrix()
        matrix.postRotate(-90f, cx, cy)
        shader.setLocalMatrix(matrix)
        return shader
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun tintDark(color: Int, amount: Float): Int = lerpColor(BG_DARK, color, amount)

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt().coerceIn(0, 255)
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt().coerceIn(0, 255)
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, bl)
    }
}
