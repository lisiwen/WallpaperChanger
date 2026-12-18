package com.example.wallpaperchanger.widget

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max

enum class ClockPlateMaterial(val label: String) {
    NONE("无材质遮罩"),
    GLASS("磨砂毛玻璃"),
    LIQUID("液态玻璃"),
    BLEND("壁纸融合"),
    OBSIDIAN("曜石陶瓷"),
    AURORA("极光玻璃"),
    PORCELAIN("陶瓷釉面"),
    METAL("拉丝金属"),
    FABRIC("织物纹理"),
    NEON("霓虹玻璃")
}

object ClockWidgetRenderer {

    fun drawPlateMaterial(
        canvas: Canvas,
        rect: RectF,
        w: Float,
        h: Float,
        cornerPx: Float,
        density: Float,
        material: ClockPlateMaterial,
        k: Float,
        drawBorder: Boolean = true
    ) {
        fun a(baseAlpha: Int): Int = (baseAlpha * k).toInt().coerceIn(0, 255)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (material) {
            ClockPlateMaterial.NONE -> Unit

            ClockPlateMaterial.GLASS -> {
                paint.shader = LinearGradient(
                    0f, 0f, w, h,
                    intArrayOf((a(92) shl 24) or 0x475569, (a(68) shl 24) or 0x1E293B, (a(108) shl 24) or 0x0F172A),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(rect, paint)
                val diagSheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w * 0.75f, h * 0.55f,
                        intArrayOf((a(56) shl 24) or 0xFFFFFF, (a(14) shl 24) or 0xFFFFFF, 0),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(rect, diagSheen)
                if (drawBorder) {
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.2f * density
                        shader = LinearGradient(
                            0f, 0f, 0f, h,
                            intArrayOf((a(135) shl 24) or 0xFFFFFF, (a(36) shl 24) or 0xFFFFFF),
                            null, Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRoundRect(RectF(0.6f * density, 0.6f * density, w - 0.6f * density, h - 0.6f * density), cornerPx, cornerPx, border)
                }
            }

            ClockPlateMaterial.LIQUID -> {
                paint.shader = LinearGradient(
                    0f, 0f, 0f, h,
                    intArrayOf((a(38) shl 24) or 0xFFFFFF, (a(18) shl 24) or 0xCBD5E1, (a(55) shl 24) or 0x0F172A),
                    floatArrayOf(0f, 0.36f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(rect, paint)
                val radial = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        w * 0.14f, 0f, w * 0.85f,
                        (a(58) shl 24) or 0xFFFFFF, 0, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(rect, radial)
                if (drawBorder) {
                    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.6f * density
                        shader = LinearGradient(
                            0f, 0f, w, h,
                            intArrayOf((a(225) shl 24) or 0xFFFFFF, (a(24) shl 24) or 0xFFFFFF, (a(18) shl 24) or 0xFFFFFF, (a(135) shl 24) or 0xFFFFFF),
                            floatArrayOf(0f, 0.34f, 0.66f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    val ins = 0.8f * density
                    canvas.drawRoundRect(RectF(ins, ins, w - ins, h - ins), cornerPx, cornerPx, rimPaint)
                }
            }

            ClockPlateMaterial.BLEND -> {
                paint.shader = android.graphics.RadialGradient(
                    w * 0.5f, h * 0.5f, max(w, h) * 0.62f,
                    intArrayOf(0, (a(68) shl 24) or 0x1E293B, (a(195) shl 24) or 0x090D16),
                    floatArrayOf(0.18f, 0.62f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(rect, paint)
            }

            ClockPlateMaterial.OBSIDIAN -> {
                paint.shader = LinearGradient(
                    0f, 0f, w * 0.6f, h,
                    (a(210) shl 24) or 0x1E222B, (a(238) shl 24) or 0x0A0C10, Shader.TileMode.CLAMP
                )
                canvas.drawRect(rect, paint)
                val topGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        w * 0.5f, 0f, w * 0.65f,
                        (a(36) shl 24) or 0xFFFFFF, 0, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(rect, topGlow)
                if (drawBorder) {
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.2f * density
                        color = (a(75) shl 24) or 0x94A3B8
                    }
                    canvas.drawRoundRect(RectF(0.6f * density, 0.6f * density, w - 0.6f * density, h - 0.6f * density), cornerPx, cornerPx, border)
                }
            }

            ClockPlateMaterial.AURORA -> {
                canvas.drawColor((a(105) shl 24) or 0x090F1E)
                val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        w * 0.14f, h * 0.20f, w * 0.62f,
                        (a(105) shl 24) or 0x22D3EE, 0, Shader.TileMode.CLAMP
                    )
                }
                val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        w * 0.52f, h * 0.12f, w * 0.55f,
                        (a(72) shl 24) or 0x34D399, 0, Shader.TileMode.CLAMP
                    )
                }
                val p3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        w * 0.86f, h * 0.82f, w * 0.68f,
                        (a(100) shl 24) or 0xA855F7, 0, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(rect, p1)
                canvas.drawRect(rect, p2)
                canvas.drawRect(rect, p3)
                if (drawBorder) {
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.3f * density
                        color = (a(95) shl 24) or 0x67E8F9
                    }
                    canvas.drawRoundRect(RectF(0.7f * density, 0.7f * density, w - 0.7f * density, h - 0.7f * density), cornerPx, cornerPx, border)
                }
            }

            ClockPlateMaterial.PORCELAIN -> {
                paint.shader = LinearGradient(
                    0f, 0f, w, h,
                    intArrayOf((a(195) shl 24) or 0x475569, (a(170) shl 24) or 0x334155, (a(210) shl 24) or 0x1E293B),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(rect, paint)
                val glaze = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        w * 0.18f, -h * 0.15f, w * 0.85f,
                        (a(64) shl 24) or 0xFFFFFF, 0, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(rect, glaze)
                if (drawBorder) {
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.2f * density
                        color = (a(85) shl 24) or 0xFFFFFF
                    }
                    canvas.drawRoundRect(RectF(0.6f * density, 0.6f * density, w - 0.6f * density, h - 0.6f * density), cornerPx, cornerPx, border)
                }
            }

            ClockPlateMaterial.METAL -> {
                paint.shader = LinearGradient(
                    0f, 0f, w, h,
                    intArrayOf((a(185) shl 24) or 0x334155, (a(205) shl 24) or 0x475569, (a(225) shl 24) or 0x1E293B),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(rect, paint)
                val linePaint = Paint().apply {
                    color = (a(18) shl 24) or 0xFFFFFF
                    strokeWidth = 1f
                }
                var y = 0f
                val step = (2.5f * density).coerceAtLeast(2f)
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, linePaint)
                    y += step
                }
                val band = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        w * 0.2f, 0f, w * 0.7f, h,
                        intArrayOf(0, (a(38) shl 24) or 0xFFFFFF, 0),
                        null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(rect, band)
            }

            ClockPlateMaterial.FABRIC -> {
                canvas.drawColor((a(175) shl 24) or 0x1E2430)
                val weave = Paint().apply {
                    color = (a(16) shl 24) or 0xFFFFFF
                    strokeWidth = 1f
                }
                val step = (4f * density).coerceAtLeast(3f)
                var pos = 0f
                while (pos < max(w, h)) {
                    if (pos < h) canvas.drawLine(0f, pos, w, pos, weave)
                    if (pos < w) canvas.drawLine(pos, 0f, pos, h, weave)
                    pos += step
                }
                if (drawBorder) {
                    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1f * density
                        color = (a(50) shl 24) or 0xFFFFFF
                    }
                    canvas.drawRoundRect(RectF(0.5f * density, 0.5f * density, w - 0.5f * density, h - 0.5f * density), cornerPx, cornerPx, border)
                }
            }

            ClockPlateMaterial.NEON -> {
                paint.shader = LinearGradient(
                    0f, 0f, w, h,
                    (a(165) shl 24) or 0x082F49, (a(215) shl 24) or 0x0F172A, Shader.TileMode.CLAMP
                )
                canvas.drawRect(rect, paint)
                if (!drawBorder) {
                    val aura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = android.graphics.RadialGradient(
                            w * 0.5f, h * 0.5f, max(w, h) * 0.68f,
                            intArrayOf(0, (a(65) shl 24) or 0x22D3EE, (a(95) shl 24) or 0xA855F7),
                            floatArrayOf(0.42f, 0.78f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(rect, aura)
                }
                if (drawBorder) {
                    val glowRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 2.4f * density
                        color = (a(190) shl 24) or 0x22D3EE
                        maskFilter = BlurMaskFilter(5f * density, BlurMaskFilter.Blur.NORMAL)
                    }
                    val ins = 1.5f * density
                    canvas.drawRoundRect(RectF(ins, ins, w - ins, h - ins), cornerPx, cornerPx, glowRim)
                    val crispRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 1.2f * density
                        color = (a(220) shl 24) or 0x67E8F9
                    }
                    canvas.drawRoundRect(RectF(ins, ins, w - ins, h - ins), cornerPx, cornerPx, crispRim)
                }
            }
        }
    }
}
