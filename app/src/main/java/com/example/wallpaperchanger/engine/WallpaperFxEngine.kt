package com.example.wallpaperchanger.engine

import android.animation.TimeInterpolator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

enum class FxPrimitive {
    OPACITY,
    RECT,
    ELLIPSE,
    GRID
}

data class FxPreset(
    val id: Int,
    val name: String,
    val primitive: FxPrimitive,
    val gx: Int = 1,
    val gy: Int = 1,
    val pattern: String = "row",
    val isEllipse: Boolean = false,
    val isFade: Boolean = false
)

data class FxEase(
    val id: Int,
    val name: String,
    val interpolator: TimeInterpolator
)

data class FxCell(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val anchor: String?, // "left", "right", "top", "bottom", or null (center)
    val isEllipse: Boolean,
    val isFade: Boolean,
    val isFullOpacity: Boolean,
    val sp: Float,
    val ep: Float
)

data class ResolvedFxSpec(
    val preset: FxPreset,
    val ease: FxEase,
    val durationMs: Int
)

/**
 * Port of PecoFence 40x5 (200-combination) grid/mask/opacity transition engine
 * for hardware-accelerated Android Canvas.
 */
object WallpaperFxEngine {

    val EASES: List<FxEase> = listOf(
        FxEase(0, "平滑缓入缓出 (Ease-In-Out)", PathInterpolator(0.42f, 0f, 0.58f, 1f)),
        FxEase(1, "加速切入 (Ease-In)", PathInterpolator(0.5f, 0f, 1f, 0.5f)),
        FxEase(2, "减速落位 (Ease-Out)", PathInterpolator(0f, 0.5f, 0.5f, 1f)),
        FxEase(3, "匀速推进 (Linear)", LinearInterpolator()),
        FxEase(4, "弹性回弹 (Bounce)", OvershootInterpolator(1.35f))
    )

    val PRESETS: List<FxPreset> = listOf(
        FxPreset(0, "居中方框", FxPrimitive.RECT, pattern = "center"),
        FxPreset(1, "左右滑入", FxPrimitive.RECT, pattern = "left"),
        FxPreset(2, "上下滑入", FxPrimitive.RECT, pattern = "top"),
        FxPreset(3, "方格网格 4×4", FxPrimitive.GRID, gx = 4, gy = 4, pattern = "row"),
        FxPreset(4, "竖向百叶 (横条)", FxPrimitive.GRID, gx = 1, gy = 8, pattern = "row"),
        FxPreset(5, "横向百叶 (竖条)", FxPrimitive.GRID, gx = 8, gy = 1, pattern = "row"),
        FxPreset(6, "居中正圆", FxPrimitive.ELLIPSE),
        FxPreset(7, "椭圆网格 4×4", FxPrimitive.GRID, gx = 4, gy = 4, pattern = "row", isEllipse = true),
        FxPreset(8, "横门合拢", FxPrimitive.GRID, gx = 1, gy = 2, pattern = "gateX"),
        FxPreset(9, "竖门合拢", FxPrimitive.GRID, gx = 2, gy = 1, pattern = "gateY"),
        FxPreset(10, "横向对开门", FxPrimitive.GRID, gx = 1, gy = 2, pattern = "doorX"),
        FxPreset(11, "纵向对开门", FxPrimitive.GRID, gx = 2, gy = 1, pattern = "doorY"),
        FxPreset(12, "方格随机 4×4", FxPrimitive.GRID, gx = 4, gy = 4, pattern = "random"),
        FxPreset(13, "椭圆随机网格", FxPrimitive.GRID, gx = 4, gy = 4, pattern = "random", isEllipse = true),
        FxPreset(14, "横条 6 行", FxPrimitive.GRID, gx = 1, gy = 6, pattern = "row"),
        FxPreset(15, "竖条 6 列", FxPrimitive.GRID, gx = 6, gy = 1, pattern = "row"),
        FxPreset(16, "淡入淡出", FxPrimitive.OPACITY),
        FxPreset(17, "椭圆随机 3×3", FxPrimitive.GRID, gx = 3, gy = 3, pattern = "random", isEllipse = true),
        FxPreset(18, "淡入方格随机", FxPrimitive.GRID, gx = 4, gy = 4, pattern = "random", isFade = true),
        FxPreset(19, "淡入竖条随机", FxPrimitive.GRID, gx = 6, gy = 1, pattern = "random", isFade = true),
        FxPreset(20, "淡入竖条", FxPrimitive.GRID, gx = 6, gy = 1, pattern = "row", isFade = true),
        FxPreset(21, "淡入横条随机", FxPrimitive.GRID, gx = 1, gy = 6, pattern = "random", isFade = true),
        FxPreset(22, "淡入横条", FxPrimitive.GRID, gx = 1, gy = 6, pattern = "row", isFade = true),
        FxPreset(23, "淡入对角网格", FxPrimitive.GRID, gx = 4, gy = 4, pattern = "diagonal", isFade = true),
        FxPreset(24, "横条堆叠", FxPrimitive.GRID, gx = 1, gy = 6, pattern = "stack"),
        FxPreset(25, "竖条堆叠", FxPrimitive.GRID, gx = 6, gy = 1, pattern = "stack"),
        FxPreset(26, "横块堆叠 4×2", FxPrimitive.GRID, gx = 4, gy = 2, pattern = "stack"),
        FxPreset(27, "竖块堆叠 2×4", FxPrimitive.GRID, gx = 2, gy = 4, pattern = "stack"),
        FxPreset(28, "网格-方 5×5", FxPrimitive.GRID, gx = 5, gy = 5, pattern = "row"),
        FxPreset(29, "网格-菱形", FxPrimitive.GRID, gx = 6, gy = 6, pattern = "diamond"),
        FxPreset(30, "网格-对角", FxPrimitive.GRID, gx = 6, gy = 6, pattern = "diagonal"),
        FxPreset(31, "网格-对角交叉", FxPrimitive.GRID, gx = 6, gy = 6, pattern = "cross"),
        FxPreset(32, "网格-小螺旋", FxPrimitive.GRID, gx = 8, gy = 8, pattern = "spiral"),
        FxPreset(33, "网格-大螺旋", FxPrimitive.GRID, gx = 9, gy = 9, pattern = "spiral"),
        FxPreset(34, "网格-条纹", FxPrimitive.GRID, gx = 8, gy = 1, pattern = "lines"),
        FxPreset(35, "网格-棋盘", FxPrimitive.GRID, gx = 6, gy = 6, pattern = "checkers"),
        FxPreset(36, "网格-交错线", FxPrimitive.GRID, gx = 1, gy = 8, pattern = "lineAlt"),
        FxPreset(37, "网格-方框 8×8", FxPrimitive.GRID, gx = 8, gy = 8, pattern = "row"),
        FxPreset(38, "网格-之字", FxPrimitive.GRID, gx = 6, gy = 6, pattern = "zigzag"),
        FxPreset(39, "网格-加号", FxPrimitive.GRID, gx = 7, gy = 7, pattern = "plus")
    )

    fun resolveRandomSpec(
        selectedFxIdsCsv: String,
        selectedEaseIdsCsv: String,
        durationMs: Int
    ): ResolvedFxSpec {
        val fxIds = selectedFxIdsCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { id -> PRESETS.any { it.id == id } }
        val easeIds = selectedEaseIdsCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { id -> EASES.any { it.id == id } }

        val preset = if (fxIds.isNotEmpty()) {
            val chosenId = fxIds[Random.nextInt(fxIds.size)]
            PRESETS.first { it.id == chosenId }
        } else {
            PRESETS[Random.nextInt(PRESETS.size)]
        }

        val ease = if (easeIds.isNotEmpty()) {
            val chosenId = easeIds[Random.nextInt(easeIds.size)]
            EASES.first { it.id == chosenId }
        } else {
            EASES[Random.nextInt(EASES.size)]
        }

        return ResolvedFxSpec(
            preset = preset,
            ease = ease,
            durationMs = durationMs.coerceIn(100, 10_000)
        )
    }

    fun buildFxCells(preset: FxPreset, width: Int, height: Int): List<FxCell> {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()

        when (preset.primitive) {
            FxPrimitive.OPACITY -> {
                return listOf(
                    FxCell(0f, 0f, w, h, null, isEllipse = false, isFade = true, isFullOpacity = true, sp = 0f, ep = 1f)
                )
            }

            FxPrimitive.RECT -> {
                val anchor = if (preset.pattern == "center") null else preset.pattern
                return listOf(
                    FxCell(0f, 0f, w, h, anchor, isEllipse = false, isFade = false, isFullOpacity = false, sp = 0f, ep = 1f)
                )
            }

            FxPrimitive.ELLIPSE -> {
                return listOf(
                    FxCell(0f, 0f, w, h, null, isEllipse = true, isFade = false, isFullOpacity = false, sp = 0f, ep = 1f)
                )
            }

            FxPrimitive.GRID -> {
                // Adapt grid density to portrait/landscape aspect ratio so squares stay square and circles stay round
                val shortSide = min(w, h)
                val minCellPx = (shortSide / 14f).coerceAtLeast(48f)
                val wantLines = max(preset.gx.coerceAtLeast(1), preset.gy.coerceAtLeast(1))
                val cellSize = max(minCellPx, shortSide / wantLines.toFloat())
                val gx = if (preset.gx <= 1) 1 else max(1, (w / cellSize).roundToInt())
                val gy = if (preset.gy <= 1) 1 else max(1, (h / cellSize).roundToInt())
                val isGate = preset.pattern == "gateX" || preset.pattern == "gateY"
                val isDoor = preset.pattern == "doorX" || preset.pattern == "doorY"
                val fixedDir = isGate || isDoor
                val mirrorX = !fixedDir && Random.nextBoolean()
                val mirrorY = !fixedDir && Random.nextBoolean()
                val rot = if (!fixedDir && gx == gy) Random.nextInt(4) else 0

                data class RawCell(
                    val x0: Float,
                    val y0: Float,
                    val x1: Float,
                    val y1: Float,
                    val anchor: String?,
                    val order: Float
                )

                val raw = ArrayList<RawCell>(gx * gy)
                for (r in 0 until gy) {
                    for (c in 0 until gx) {
                        var tc = if (mirrorX) gx - 1 - c else c
                        var tr = if (mirrorY) gy - 1 - r else r
                        var tgx = gx
                        var tgy = gy
                        if (rot == 1 || rot == 3) {
                            val tc0 = tc
                            val tgx0 = tgx
                            tc = tr
                            tr = tc0
                            tgx = tgy
                            tgy = tgx0
                        }
                        val x0 = tc.toFloat() / tgx * w
                        val x1 = (tc + 1).toFloat() / tgx * w
                        val y0 = tr.toFloat() / tgy * h
                        val y1 = (tr + 1).toFloat() / tgy * h

                        val anchor = when {
                            fixedDir -> {
                                val vertical = preset.pattern == "gateX" || preset.pattern == "doorX"
                                val idx = if (vertical) tr else tc
                                val n = if (vertical) tgy else tgx
                                val firstHalf = idx <= (n - 1) / 2f
                                if (vertical) {
                                    if (if (isGate) firstHalf else !firstHalf) "top" else "bottom"
                                } else {
                                    if (if (isGate) firstHalf else !firstHalf) "left" else "right"
                                }
                            }
                            preset.pattern == "lines" -> "left"
                            else -> null
                        }

                        raw.add(
                            RawCell(
                                x0 = x0,
                                y0 = y0,
                                x1 = x1,
                                y1 = y1,
                                anchor = anchor,
                                order = fxOrder(preset.pattern, r, c, gx, gy)
                            )
                        )
                    }
                }

                val minOrder = raw.minOf { it.order }
                val maxOrder = raw.maxOf { it.order }
                val range = max(1f, maxOrder - minOrder)
                val spread = 0.45f
                val cellSpan = 0.55f

                return raw.map { item ->
                    val sp = min(spread, ((item.order - minOrder) / range) * spread)
                    val ep = min(1f, sp + cellSpan)
                    FxCell(
                        x0 = item.x0,
                        y0 = item.y0,
                        x1 = item.x1,
                        y1 = item.y1,
                        anchor = item.anchor,
                        isEllipse = preset.isEllipse,
                        isFade = preset.isFade,
                        isFullOpacity = false,
                        sp = sp,
                        ep = ep
                    )
                }
            }
        }
    }

    fun drawFxFrame(
        canvas: Canvas,
        prev: Bitmap,
        cur: Bitmap,
        prevMatrix: Matrix,
        curMatrix: Matrix,
        globalProgress: Float,
        cells: List<FxCell>,
        interpolator: TimeInterpolator,
        basePaint: Paint,
        overlayPaint: Paint,
        clipPath: Path,
        tempRect: RectF
    ) {
        basePaint.alpha = 255
        canvas.drawBitmap(prev, prevMatrix, basePaint)

        for (cell in cells) {
            val span = (cell.ep - cell.sp).coerceAtLeast(0.001f)
            val linearT = ((globalProgress - cell.sp) / span).coerceIn(0f, 1f)
            if (linearT <= 0f) continue
            val t = interpolator.getInterpolation(linearT)

            if (cell.isFullOpacity) {
                overlayPaint.alpha = (t.coerceIn(0f, 1f) * 255f).toInt()
                canvas.drawBitmap(cur, curMatrix, overlayPaint)
                continue
            }

            if (cell.isFade) {
                val pad = 1f
                tempRect.set(cell.x0 - pad, cell.y0 - pad, cell.x1 + pad, cell.y1 + pad)
                canvas.save()
                canvas.clipRect(tempRect)
                overlayPaint.alpha = (t.coerceIn(0f, 1f) * 255f).toInt()
                canvas.drawBitmap(cur, curMatrix, overlayPaint)
                canvas.restore()
                continue
            }

            if (cell.isEllipse) {
                val cx = (cell.x0 + cell.x1) * 0.5f
                val cy = (cell.y0 + cell.y1) * 0.5f
                val cellW = cell.x1 - cell.x0
                val cellH = cell.y1 - cell.y0
                val maxR = if (cell.x0 == 0f && cell.y0 == 0f && cellW > min(cellW, cellH) * 1.2f) {
                    hypot(cellW, cellH) * 0.5f + 2f
                } else {
                    min(cellW, cellH) * 0.7072f + 2f
                }
                val radius = (maxR * t).coerceAtLeast(0f)
                if (radius <= 0.5f) continue

                clipPath.reset()
                clipPath.addCircle(cx, cy, radius, Path.Direction.CW)
                canvas.save()
                canvas.clipPath(clipPath)
                overlayPaint.alpha = 255
                canvas.drawBitmap(cur, curMatrix, overlayPaint)
                canvas.restore()
                continue
            }

            // Rect / Grid cell clip expanding from anchor
            val pad = 1f
            val endX0 = cell.x0 - pad
            val endY0 = cell.y0 - pad
            val endX1 = cell.x1 + pad
            val endY1 = cell.y1 + pad

            val clampedT = t.coerceIn(0f, 1.05f)
            when (cell.anchor) {
                "left" -> tempRect.set(endX0, endY0, endX0 + (endX1 - endX0) * clampedT, endY1)
                "right" -> tempRect.set(endX1 - (endX1 - endX0) * clampedT, endY0, endX1, endY1)
                "top" -> tempRect.set(endX0, endY0, endX1, endY0 + (endY1 - endY0) * clampedT)
                "bottom" -> tempRect.set(endX0, endY1 - (endY1 - endY0) * clampedT, endX1, endY1)
                else -> {
                    val cx = (endX0 + endX1) * 0.5f
                    val cy = (endY0 + endY1) * 0.5f
                    val hw = (endX1 - endX0) * 0.5f * clampedT
                    val hh = (endY1 - endY0) * 0.5f * clampedT
                    tempRect.set(cx - hw, cy - hh, cx + hw, cy + hh)
                }
            }

            if (tempRect.width() > 0.5f && tempRect.height() > 0.5f) {
                canvas.save()
                canvas.clipRect(tempRect)
                overlayPaint.alpha = 255
                canvas.drawBitmap(cur, curMatrix, overlayPaint)
                canvas.restore()
            }
        }
    }

    private fun fxOrder(pattern: String, r: Int, c: Int, gx: Int, gy: Int): Float {
        val cx = (gx - 1) / 2f
        val cy = (gy - 1) / 2f
        return when (pattern) {
            "col" -> (c * gy + r).toFloat()
            "diagonal" -> ((r + c) * 16 + abs(r - c)).toFloat()
            "diamond" -> abs(r - cy) + abs(c - cx)
            "cross" -> (min(abs(r - c), abs(r - (gy - 1 - c))) * 16 + r).toFloat()
            "spiral" -> {
                val ring = min(min(r, c), min(gy - 1 - r, gx - 1 - c))
                val top = r == ring
                val bottom = r == gy - 1 - ring
                val angle = when {
                    top -> c - ring
                    bottom -> (gx - 1 - c) + (gy - 1 - ring) - ring
                    c == ring -> (gx - 1 - ring) - r + (gx - 1 - ring)
                    else -> r - ring
                }
                (ring * 256 + angle).toFloat()
            }
            "checkers" -> (((r + c) % 2) * 256 + r * gx + c).toFloat()
            "zigzag" -> (r * gx + if (r % 2 == 1) gx - 1 - c else c).toFloat()
            "plus" -> min(abs(r - cy), abs(c - cx)) * 16f + abs(r - cy) + abs(c - cx)
            "lines" -> c.toFloat()
            "lineAlt" -> (r * gx + if (r % 2 == 1) gx - 1 - c else c).toFloat()
            "gateX", "gateY", "doorX", "doorY" -> 0f
            "random" -> Random.nextFloat() * 4096f
            else -> (r * gx + c).toFloat()
        }
    }
}
