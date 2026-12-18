package com.example.wallpaperchanger.engine

import android.animation.TimeInterpolator
import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

enum class FxPrimitive {
    OPACITY,
    RECT,
    ELLIPSE,
    GRID,
    DEPTH_ZOOM,
    CAMERA_3D,
    RADIAL_WIPE,
    BLUR_DISSOLVE,
    STAGGERED_SLIDE,
    SHADER_FX,
    LOUVER_3D,
    SHATTER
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
    val ep: Float,
    val slideDir: Int = 0,
    val variant: Int = 0,
    val scaleFactor: Float = 1f
)

data class ResolvedFxSpec(
    val preset: FxPreset,
    val ease: FxEase,
    val durationMs: Int,
    val elementScalePercent: Int = 60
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
        FxPreset(39, "网格-加号", FxPrimitive.GRID, gx = 7, gy = 7, pattern = "plus"),
        FxPreset(40, "推拉景深 · 放大切入", FxPrimitive.DEPTH_ZOOM, pattern = "zoomIn"),
        FxPreset(41, "推拉景深 · 缩小聚焦", FxPrimitive.DEPTH_ZOOM, pattern = "zoomOut"),
        FxPreset(42, "视差推入（随机四向）", FxPrimitive.DEPTH_ZOOM, pattern = "parallaxPush"),
        FxPreset(43, "3D 翻卡（随机横/竖）", FxPrimitive.CAMERA_3D, pattern = "flip"),
        FxPreset(44, "3D 立方体旋转（随机横/竖）", FxPrimitive.CAMERA_3D, pattern = "cube"),
        FxPreset(45, "3D 百叶翻片（随机横/竖）", FxPrimitive.LOUVER_3D, gx = 6, gy = 6, pattern = "louver"),
        FxPreset(46, "雷达扇形扫描", FxPrimitive.RADIAL_WIPE, pattern = "sweep"),
        FxPreset(47, "相机快门光圈", FxPrimitive.RADIAL_WIPE, pattern = "iris"),
        FxPreset(48, "星芒光圈展开", FxPrimitive.RADIAL_WIPE, pattern = "star"),
        FxPreset(49, "斜向切角拭除", FxPrimitive.RADIAL_WIPE, pattern = "diagonalWipe"),
        FxPreset(50, "光学散焦溶解", FxPrimitive.BLUR_DISSOLVE, pattern = "blur"),
        FxPreset(51, "错位百叶滑入（随机横/竖）", FxPrimitive.STAGGERED_SLIDE, gx = 6, gy = 6, pattern = "slide"),
        FxPreset(52, "水波纹扩散", FxPrimitive.SHADER_FX, pattern = "ripple"),
        FxPreset(53, "旋涡扭曲切换", FxPrimitive.SHADER_FX, pattern = "swirl"),
        FxPreset(54, "赛博故障切图", FxPrimitive.SHADER_FX, pattern = "glitch"),
        FxPreset(55, "碎裂飞散（随机网格）", FxPrimitive.SHATTER, gx = 4, gy = 6, pattern = "shatter"),
        FxPreset(56, "万花筒对称展开", FxPrimitive.RADIAL_WIPE, pattern = "kaleidoscope"),
        FxPreset(57, "对开帷幕拉开（随机横/竖）", FxPrimitive.RADIAL_WIPE, pattern = "curtain"),
        FxPreset(58, "菱形棋盘展开", FxPrimitive.RADIAL_WIPE, pattern = "diamond"),
        FxPreset(59, "胶片光影推进", FxPrimitive.SHADER_FX, pattern = "filmBurn"),
        FxPreset(60, "3D 翻书折页（随机横/竖）", FxPrimitive.CAMERA_3D, pattern = "pageTurn"),
        FxPreset(61, "波浪条纹交错（随机横/竖）", FxPrimitive.STAGGERED_SLIDE, gx = 10, gy = 10, pattern = "wave")
    )

    fun resolveRandomSpec(
        selectedFxIdsCsv: String,
        selectedEaseIdsCsv: String,
        durationMs: Int,
        elementScalePercent: Int = 60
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
            durationMs = durationMs.coerceIn(100, 10_000),
            elementScalePercent = elementScalePercent.coerceIn(25, 150)
        )
    }

    data class SequentialFxResult(
        val spec: ResolvedFxSpec,
        val nextFxIndex: Int,
        val nextEaseIndex: Int
    )

    fun resolveSequentialSpec(
        selectedFxIdsCsv: String,
        selectedEaseIdsCsv: String,
        durationMs: Int,
        elementScalePercent: Int = 60,
        fxIndex: Int = 0,
        easeIndex: Int = 0
    ): SequentialFxResult {
        val fxIdSet = selectedFxIdsCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()
        val easeIdSet = selectedEaseIdsCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toSet()

        val fxPool = if (fxIdSet.isNotEmpty()) {
            PRESETS.filter { it.id in fxIdSet }.ifEmpty { PRESETS }
        } else {
            PRESETS
        }
        val easePool = if (easeIdSet.isNotEmpty()) {
            EASES.filter { it.id in easeIdSet }.ifEmpty { EASES }
        } else {
            EASES
        }

        val curFxIdx = fxIndex.mod(fxPool.size)
        val curEaseIdx = easeIndex.mod(easePool.size)
        val preset = fxPool[curFxIdx]
        val ease = easePool[curEaseIdx]

        val nextFxIdx = (curFxIdx + 1).mod(fxPool.size)
        val nextEaseIdx = if (nextFxIdx == 0) (curEaseIdx + 1).mod(easePool.size) else curEaseIdx

        return SequentialFxResult(
            spec = ResolvedFxSpec(
                preset = preset,
                ease = ease,
                durationMs = durationMs.coerceIn(100, 10_000),
                elementScalePercent = elementScalePercent.coerceIn(25, 150)
            ),
            nextFxIndex = nextFxIdx,
            nextEaseIndex = nextEaseIdx
        )
    }

    fun buildFxCells(
        preset: FxPreset,
        width: Int,
        height: Int,
        elementScalePercent: Int = 60
    ): List<FxCell> {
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

            FxPrimitive.DEPTH_ZOOM,
            FxPrimitive.CAMERA_3D,
            FxPrimitive.RADIAL_WIPE,
            FxPrimitive.BLUR_DISSOLVE,
            FxPrimitive.SHADER_FX -> {
                val scaleK = (elementScalePercent.coerceIn(25, 150) / 60f).coerceIn(0.4f, 2.5f)
                val v = Random.nextInt(4)
                return listOf(
                    FxCell(
                        x0 = 0f, y0 = 0f, x1 = w, y1 = h, anchor = null,
                        isEllipse = false, isFade = false, isFullOpacity = false,
                        sp = 0f, ep = 1f, variant = v, scaleFactor = scaleK
                    )
                )
            }

            FxPrimitive.STAGGERED_SLIDE,
            FxPrimitive.LOUVER_3D -> {
                val scaleK = (elementScalePercent.coerceIn(25, 150) / 60f).coerceIn(0.4f, 2.5f)
                val isHorizontal = Random.nextBoolean()
                val baseCount = if (isHorizontal) preset.gy.coerceAtLeast(4) else preset.gx.coerceAtLeast(4)
                val count = (baseCount / scaleK).roundToInt().coerceIn(3, 14)
                val spread = 0.36f
                val span = 0.64f
                val v = if (isHorizontal) 0 else 1
                return (0 until count).map { i ->
                    val sp = (i.toFloat() / (count - 1).coerceAtLeast(1)) * spread
                    val ep = min(1f, sp + span)
                    if (isHorizontal) {
                        FxCell(
                            x0 = 0f, y0 = i.toFloat() / count * h,
                            x1 = w, y1 = (i + 1).toFloat() / count * h,
                            anchor = null, isEllipse = false, isFade = false, isFullOpacity = false,
                            sp = sp, ep = ep, slideDir = if (i % 2 == 0) 1 else -1,
                            variant = v, scaleFactor = scaleK
                        )
                    } else {
                        FxCell(
                            x0 = i.toFloat() / count * w, y0 = 0f,
                            x1 = (i + 1).toFloat() / count * w, y1 = h,
                            anchor = null, isEllipse = false, isFade = false, isFullOpacity = false,
                            sp = sp, ep = ep, slideDir = if (i % 2 == 0) 1 else -1,
                            variant = v, scaleFactor = scaleK
                        )
                    }
                }
            }

            FxPrimitive.SHATTER -> {
                val scaleK = (elementScalePercent.coerceIn(25, 150) / 60f).coerceIn(0.4f, 2.5f)
                val cols = (preset.gx / scaleK).roundToInt().coerceIn(2, 8)
                val rows = (preset.gy / scaleK).roundToInt().coerceIn(3, 12)
                val out = ArrayList<FxCell>(cols * rows)
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val sp = Random.nextFloat() * 0.38f
                        val ep = min(1f, sp + 0.62f)
                        out.add(
                            FxCell(
                                x0 = c.toFloat() / cols * w,
                                y0 = r.toFloat() / rows * h,
                                x1 = (c + 1).toFloat() / cols * w,
                                y1 = (r + 1).toFloat() / rows * h,
                                anchor = null, isEllipse = false, isFade = false, isFullOpacity = false,
                                sp = sp, ep = ep,
                                slideDir = if (Random.nextBoolean()) 1 else -1,
                                variant = Random.nextInt(360),
                                scaleFactor = scaleK
                            )
                        )
                    }
                }
                return out
            }

            FxPrimitive.GRID -> {
                // Adapt grid density to portrait/landscape aspect ratio and user-configured element scale
                val scaleFactor = elementScalePercent.coerceIn(25, 150) / 100f
                val shortSide = min(w, h)
                val minCellPx = (shortSide / 24f).coerceAtLeast(28f)
                val wantLines = max(preset.gx.coerceAtLeast(1), preset.gy.coerceAtLeast(1))
                val cellSize = max(minCellPx, (shortSide / wantLines.toFloat()) * scaleFactor)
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

    private val fxCamera = Camera()
    private val fxCameraMatrix = Matrix()
    private val fxWorkMatrix = Matrix()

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
        tempRect: RectF,
        preset: FxPreset? = null
    ) {
        if (preset != null) {
            when (preset.primitive) {
                FxPrimitive.DEPTH_ZOOM -> {
                    drawDepthZoom(canvas, prev, cur, prevMatrix, curMatrix, globalProgress, cells, interpolator, basePaint, overlayPaint, preset.pattern)
                    return
                }
                FxPrimitive.CAMERA_3D -> {
                    drawCamera3D(canvas, prev, cur, prevMatrix, curMatrix, globalProgress, cells, interpolator, basePaint, overlayPaint, preset.pattern)
                    return
                }
                FxPrimitive.RADIAL_WIPE -> {
                    drawRadialWipe(canvas, prev, cur, prevMatrix, curMatrix, globalProgress, cells, interpolator, basePaint, overlayPaint, clipPath, tempRect, preset.pattern)
                    return
                }
                FxPrimitive.BLUR_DISSOLVE -> {
                    drawBlurDissolve(canvas, prev, cur, prevMatrix, curMatrix, globalProgress, cells, interpolator, basePaint, overlayPaint)
                    return
                }
                FxPrimitive.STAGGERED_SLIDE -> {
                    drawStaggeredSlide(canvas, prev, cur, prevMatrix, curMatrix, globalProgress, cells, interpolator, basePaint, overlayPaint, tempRect)
                    return
                }
                FxPrimitive.LOUVER_3D -> {
                    drawLouver3D(canvas, prev, cur, prevMatrix, curMatrix, globalProgress, cells, interpolator, basePaint, overlayPaint, tempRect)
                    return
                }
                FxPrimitive.SHATTER -> {
                    drawShatter(canvas, prev, cur, prevMatrix, curMatrix, globalProgress, cells, interpolator, basePaint, overlayPaint, tempRect)
                    return
                }
                FxPrimitive.SHADER_FX -> {
                    drawShaderFx(canvas, prev, cur, prevMatrix, curMatrix, globalProgress, cells, interpolator, basePaint, overlayPaint, clipPath, tempRect, preset.pattern)
                    return
                }
                else -> Unit
            }
        }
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

    private fun drawDepthZoom(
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
        pattern: String
    ) {
        val w = cells.firstOrNull()?.x1 ?: canvas.width.toFloat()
        val h = cells.firstOrNull()?.y1 ?: canvas.height.toFloat()
        val cell = cells.firstOrNull()
        val k = (cell?.scaleFactor ?: 1f).coerceIn(0.4f, 2.5f)
        val dir = (cell?.variant ?: 0) % 4
        val t = interpolator.getInterpolation(globalProgress.coerceIn(0f, 1f))
        val cx = w * 0.5f
        val cy = h * 0.5f

        when (pattern) {
            "zoomOut" -> {
                val amp = 0.12f * k
                val prevScale = 1f + amp * t
                fxWorkMatrix.set(prevMatrix)
                fxWorkMatrix.postScale(prevScale, prevScale, cx, cy)
                basePaint.alpha = ((1f - t.coerceIn(0f, 1f)) * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(prev, fxWorkMatrix, basePaint)

                val curScale = (1f - amp).coerceAtLeast(0.55f) + amp * t
                fxWorkMatrix.set(curMatrix)
                fxWorkMatrix.postScale(curScale, curScale, cx, cy)
                overlayPaint.alpha = (t.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
            }
            "parallaxPush" -> {
                val (dx, dy) = when (dir) {
                    1 -> -w to 0f   // push from left
                    2 -> 0f to h    // push from bottom
                    3 -> 0f to -h   // push from top
                    else -> w to 0f // push from right
                }
                val parallaxRatio = (0.35f / k).coerceIn(0.15f, 0.75f)
                fxWorkMatrix.set(prevMatrix)
                fxWorkMatrix.postTranslate(-dx * parallaxRatio * t, -dy * parallaxRatio * t)
                basePaint.alpha = ((1f - t.coerceIn(0f, 1f) * 0.55f) * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(prev, fxWorkMatrix, basePaint)

                fxWorkMatrix.set(curMatrix)
                fxWorkMatrix.postTranslate(dx * (1f - t), dy * (1f - t))
                overlayPaint.alpha = 255
                canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
            }
            else -> { // zoomIn
                val amp = 0.12f * k
                val prevScale = (1f - 0.10f * k * t).coerceAtLeast(0.6f)
                fxWorkMatrix.set(prevMatrix)
                fxWorkMatrix.postScale(prevScale, prevScale, cx, cy)
                basePaint.alpha = ((1f - t.coerceIn(0f, 1f) * 0.65f) * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(prev, fxWorkMatrix, basePaint)

                val curScale = 1f + amp * (1f - t)
                fxWorkMatrix.set(curMatrix)
                fxWorkMatrix.postScale(curScale, curScale, cx, cy)
                overlayPaint.alpha = (t.coerceIn(0f, 1f) * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
            }
        }
    }

    private fun drawCamera3D(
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
        pattern: String
    ) {
        val w = cells.firstOrNull()?.x1 ?: canvas.width.toFloat()
        val h = cells.firstOrNull()?.y1 ?: canvas.height.toFloat()
        val cell = cells.firstOrNull()
        val k = (cell?.scaleFactor ?: 1f).coerceIn(0.4f, 2.5f)
        val isVertical = ((cell?.variant ?: 0) % 2) == 1
        val camZ = (-24f / k).coerceIn(-60f, -10f)
        val t = interpolator.getInterpolation(globalProgress.coerceIn(0f, 1f))
        val cx = w * 0.5f
        val cy = h * 0.5f

        when (pattern) {
            "cube" -> {
                val clamped = t.coerceIn(0f, 1f)
                if (!isVertical) {
                    if (clamped < 1f) {
                        fxCamera.save()
                        fxCamera.setLocation(0f, 0f, camZ)
                        fxCamera.rotateY(-90f * clamped)
                        fxCamera.getMatrix(fxCameraMatrix)
                        fxCamera.restore()
                        fxCameraMatrix.preTranslate(-w, -cy)
                        fxCameraMatrix.postTranslate(w * (1f - clamped), cy)
                        fxWorkMatrix.set(prevMatrix)
                        fxWorkMatrix.postConcat(fxCameraMatrix)
                        basePaint.alpha = 255
                        canvas.drawBitmap(prev, fxWorkMatrix, basePaint)
                    }
                    if (clamped > 0f) {
                        fxCamera.save()
                        fxCamera.setLocation(0f, 0f, camZ)
                        fxCamera.rotateY(90f * (1f - clamped))
                        fxCamera.getMatrix(fxCameraMatrix)
                        fxCamera.restore()
                        fxCameraMatrix.preTranslate(0f, -cy)
                        fxCameraMatrix.postTranslate(w * (1f - clamped), cy)
                        fxWorkMatrix.set(curMatrix)
                        fxWorkMatrix.postConcat(fxCameraMatrix)
                        overlayPaint.alpha = 255
                        canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
                    }
                } else {
                    if (clamped < 1f) {
                        fxCamera.save()
                        fxCamera.setLocation(0f, 0f, camZ)
                        fxCamera.rotateX(90f * clamped)
                        fxCamera.getMatrix(fxCameraMatrix)
                        fxCamera.restore()
                        fxCameraMatrix.preTranslate(-cx, -h)
                        fxCameraMatrix.postTranslate(cx, h * (1f - clamped))
                        fxWorkMatrix.set(prevMatrix)
                        fxWorkMatrix.postConcat(fxCameraMatrix)
                        basePaint.alpha = 255
                        canvas.drawBitmap(prev, fxWorkMatrix, basePaint)
                    }
                    if (clamped > 0f) {
                        fxCamera.save()
                        fxCamera.setLocation(0f, 0f, camZ)
                        fxCamera.rotateX(-90f * (1f - clamped))
                        fxCamera.getMatrix(fxCameraMatrix)
                        fxCamera.restore()
                        fxCameraMatrix.preTranslate(-cx, 0f)
                        fxCameraMatrix.postTranslate(cx, h * (1f - clamped))
                        fxWorkMatrix.set(curMatrix)
                        fxWorkMatrix.postConcat(fxCameraMatrix)
                        overlayPaint.alpha = 255
                        canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
                    }
                }
            }
            "pageTurn" -> {
                val clamped = t.coerceIn(0f, 1f)
                basePaint.alpha = 255
                canvas.drawBitmap(cur, curMatrix, basePaint)
                if (clamped < 1f) {
                    fxCamera.save()
                    fxCamera.setLocation(0f, 0f, camZ)
                    if (!isVertical) {
                        fxCamera.rotateY(-110f * clamped)
                    } else {
                        fxCamera.rotateX(110f * clamped)
                    }
                    fxCamera.getMatrix(fxCameraMatrix)
                    fxCamera.restore()
                    if (!isVertical) {
                        fxCameraMatrix.preTranslate(0f, -cy)
                        fxCameraMatrix.postTranslate(0f, cy)
                    } else {
                        fxCameraMatrix.preTranslate(-cx, 0f)
                        fxCameraMatrix.postTranslate(cx, 0f)
                    }
                    fxWorkMatrix.set(prevMatrix)
                    fxWorkMatrix.postConcat(fxCameraMatrix)
                    overlayPaint.alpha = ((1f - clamped * 0.7f) * 255f).toInt().coerceIn(0, 255)
                    canvas.drawBitmap(prev, fxWorkMatrix, overlayPaint)
                }
            }
            else -> { // flip (random X or Y)
                val showPrev = t < 0.5f
                val deg = if (showPrev) {
                    if (isVertical) -180f * t else 180f * t
                } else {
                    if (isVertical) 180f * (1f - t) else -180f * (1f - t)
                }
                fxCamera.save()
                fxCamera.setLocation(0f, 0f, camZ)
                if (isVertical) fxCamera.rotateX(deg) else fxCamera.rotateY(deg)
                fxCamera.getMatrix(fxCameraMatrix)
                fxCamera.restore()
                fxCameraMatrix.preTranslate(-cx, -cy)
                fxCameraMatrix.postTranslate(cx, cy)
                if (showPrev) {
                    fxWorkMatrix.set(prevMatrix)
                    fxWorkMatrix.postConcat(fxCameraMatrix)
                    basePaint.alpha = 255
                    canvas.drawBitmap(prev, fxWorkMatrix, basePaint)
                } else {
                    fxWorkMatrix.set(curMatrix)
                    fxWorkMatrix.postConcat(fxCameraMatrix)
                    overlayPaint.alpha = 255
                    canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
                }
            }
        }
    }

    private fun drawRadialWipe(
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
        tempRect: RectF,
        pattern: String
    ) {
        val w = cells.firstOrNull()?.x1 ?: canvas.width.toFloat()
        val h = cells.firstOrNull()?.y1 ?: canvas.height.toFloat()
        val cell = cells.firstOrNull()
        val k = (cell?.scaleFactor ?: 1f).coerceIn(0.4f, 2.5f)
        val dir = (cell?.variant ?: 0) % 4
        val t = interpolator.getInterpolation(globalProgress.coerceIn(0f, 1f))
        basePaint.alpha = 255
        canvas.drawBitmap(prev, prevMatrix, basePaint)

        val cx = w * 0.5f
        val cy = h * 0.5f
        val maxR = hypot(cx, cy) + 8f
        clipPath.reset()
        when (pattern) {
            "iris" -> {
                val sides = (8 * k).roundToInt().coerceIn(5, 16)
                val r = (maxR * t).coerceAtLeast(0f)
                if (r <= 0.5f) return
                val rotOffset = (1f - t) * 0.7f
                for (i in 0 until sides) {
                    val ang = rotOffset + (i * 2.0 * Math.PI / sides)
                    val px = cx + r * cos(ang).toFloat()
                    val py = cy + r * sin(ang).toFloat()
                    if (i == 0) clipPath.moveTo(px, py) else clipPath.lineTo(px, py)
                }
                clipPath.close()
            }
            "star" -> {
                val points = (5 * k).roundToInt().coerceIn(4, 10)
                val outerR = (maxR * 1.45f * t).coerceAtLeast(0f)
                val innerR = outerR * 0.45f
                if (outerR <= 0.5f) return
                val rotOffset = -Math.PI / 2.0 + (1f - t) * 0.6
                for (i in 0 until points * 2) {
                    val r = if (i % 2 == 0) outerR else innerR
                    val ang = rotOffset + i * Math.PI / points
                    val px = cx + r * cos(ang).toFloat()
                    val py = cy + r * sin(ang).toFloat()
                    if (i == 0) clipPath.moveTo(px, py) else clipPath.lineTo(px, py)
                }
                clipPath.close()
            }
            "diagonalWipe" -> {
                val span = w + h
                val d = span * t
                when (dir) {
                    1 -> { // top-right
                        clipPath.moveTo(w, 0f)
                        clipPath.lineTo(w - d, 0f)
                        clipPath.lineTo(w, d)
                    }
                    2 -> { // bottom-left
                        clipPath.moveTo(0f, h)
                        clipPath.lineTo(d, h)
                        clipPath.lineTo(0f, h - d)
                    }
                    3 -> { // bottom-right
                        clipPath.moveTo(w, h)
                        clipPath.lineTo(w - d, h)
                        clipPath.lineTo(w, h - d)
                    }
                    else -> { // top-left
                        clipPath.moveTo(0f, 0f)
                        clipPath.lineTo(d, 0f)
                        clipPath.lineTo(0f, d)
                    }
                }
                clipPath.close()
            }
            "kaleidoscope" -> {
                val petals = 8
                val maxR = hypot(cx, cy) + 8f
                val halfSweep = (180f / petals) * t
                tempRect.set(cx - maxR, cy - maxR, cx + maxR, cy + maxR)
                for (i in 0 until petals) {
                    val baseAngle = i * (360f / petals)
                    clipPath.moveTo(cx, cy)
                    clipPath.arcTo(tempRect, baseAngle - halfSweep, halfSweep * 2f)
                    clipPath.close()
                }
            }
            "curtain" -> {
                if (dir % 2 == 0) {
                    val halfW = cx * t
                    clipPath.addRect(cx - halfW, 0f, cx + halfW, h, Path.Direction.CW)
                } else {
                    val halfH = cy * t
                    clipPath.addRect(0f, cy - halfH, w, cy + halfH, Path.Direction.CW)
                }
            }
            "diamond" -> {
                val dx = (w * 0.65f + h * 0.35f) * t
                val dy = (h * 0.65f + w * 0.35f) * t
                clipPath.moveTo(cx, cy - dy)
                clipPath.lineTo(cx + dx, cy)
                clipPath.lineTo(cx, cy + dy)
                clipPath.lineTo(cx - dx, cy)
                clipPath.close()
            }
            else -> { // sweep
                val sweep = (360f * t).coerceIn(0f, 360f)
                if (sweep <= 0.5f) return
                if (sweep >= 359.5f) {
                    overlayPaint.alpha = 255
                    canvas.drawBitmap(cur, curMatrix, overlayPaint)
                    return
                }
                val startAng = -90f + dir * 90f
                tempRect.set(cx - maxR, cy - maxR, cx + maxR, cy + maxR)
                clipPath.moveTo(cx, cy)
                clipPath.arcTo(tempRect, startAng, sweep, false)
                clipPath.close()
            }
        }
        canvas.save()
        canvas.clipPath(clipPath)
        overlayPaint.alpha = 255
        canvas.drawBitmap(cur, curMatrix, overlayPaint)
        canvas.restore()
    }

    private fun drawBlurDissolve(
        canvas: Canvas,
        prev: Bitmap,
        cur: Bitmap,
        prevMatrix: Matrix,
        curMatrix: Matrix,
        globalProgress: Float,
        cells: List<FxCell>,
        interpolator: TimeInterpolator,
        basePaint: Paint,
        overlayPaint: Paint
    ) {
        val w = (cells.firstOrNull()?.x1 ?: canvas.width.toFloat()).toInt().coerceAtLeast(1)
        val h = (cells.firstOrNull()?.y1 ?: canvas.height.toFloat()).toInt().coerceAtLeast(1)
        val k = (cells.firstOrNull()?.scaleFactor ?: 1f).coerceIn(0.4f, 2.5f)
        val t = interpolator.getInterpolation(globalProgress.coerceIn(0f, 1f)).coerceIn(0f, 1f)
        val blurPeak = sin(t * Math.PI).toFloat().coerceIn(0f, 1f)
        val blurRadius = (blurPeak * 34f * k).coerceIn(0f, 80f)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canvas.isHardwareAccelerated && blurRadius > 0.8f) {
            try {
                val node = RenderNode("fx_blur_dissolve").apply {
                    setPosition(0, 0, w, h)
                    setRenderEffect(RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP))
                }
                val rec = node.beginRecording()
                basePaint.alpha = 255
                rec.drawBitmap(prev, prevMatrix, basePaint)
                overlayPaint.alpha = (t * 255f).toInt().coerceIn(0, 255)
                rec.drawBitmap(cur, curMatrix, overlayPaint)
                node.endRecording()
                canvas.drawRenderNode(node)
                return
            } catch (_: Throwable) {
            }
        }
        val breathe = 1f + blurPeak * 0.04f
        fxWorkMatrix.set(prevMatrix)
        fxWorkMatrix.postScale(breathe, breathe, w * 0.5f, h * 0.5f)
        basePaint.alpha = 255
        canvas.drawBitmap(prev, fxWorkMatrix, basePaint)

        fxWorkMatrix.set(curMatrix)
        fxWorkMatrix.postScale(breathe, breathe, w * 0.5f, h * 0.5f)
        overlayPaint.alpha = (t * 255f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
    }

    private fun drawStaggeredSlide(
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
        tempRect: RectF
    ) {
        basePaint.alpha = 255
        canvas.drawBitmap(prev, prevMatrix, basePaint)
        val fullW = cells.maxOfOrNull { it.x1 } ?: canvas.width.toFloat()
        val fullH = cells.maxOfOrNull { it.y1 } ?: canvas.height.toFloat()
        val isHorizontal = (cells.firstOrNull()?.variant ?: 0) == 0

        for (cell in cells) {
            val span = (cell.ep - cell.sp).coerceAtLeast(0.001f)
            val linearT = ((globalProgress - cell.sp) / span).coerceIn(0f, 1f)
            if (linearT <= 0f) continue
            val t = interpolator.getInterpolation(linearT)
            val dir = if (cell.slideDir == 0) 1 else cell.slideDir
            tempRect.set(cell.x0 - 1f, cell.y0 - 1f, cell.x1 + 1f, cell.y1 + 1f)
            canvas.save()
            canvas.clipRect(tempRect)
            fxWorkMatrix.set(curMatrix)
            if (isHorizontal) {
                fxWorkMatrix.postTranslate(dir * fullW * (1f - t), 0f)
            } else {
                fxWorkMatrix.postTranslate(0f, dir * fullH * (1f - t))
            }
            overlayPaint.alpha = 255
            canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
            canvas.restore()
        }
    }

    private fun drawLouver3D(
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
        tempRect: RectF
    ) {
        val isHorizontal = (cells.firstOrNull()?.variant ?: 0) == 0
        val k = (cells.firstOrNull()?.scaleFactor ?: 1f).coerceIn(0.4f, 2.5f)
        val camZ = (-24f / k).coerceIn(-60f, -10f)
        for (cell in cells) {
            val span = (cell.ep - cell.sp).coerceAtLeast(0.001f)
            val linearT = ((globalProgress - cell.sp) / span).coerceIn(0f, 1f)
            val t = interpolator.getInterpolation(linearT).coerceIn(0f, 1f)
            val cx = (cell.x0 + cell.x1) * 0.5f
            val cy = (cell.y0 + cell.y1) * 0.5f
            tempRect.set(cell.x0 - 1f, cell.y0 - 1f, cell.x1 + 1f, cell.y1 + 1f)
            canvas.save()
            canvas.clipRect(tempRect)
            val showPrev = t < 0.5f
            val deg = if (showPrev) 180f * t else -180f * (1f - t)
            fxCamera.save()
            fxCamera.setLocation(0f, 0f, camZ)
            if (isHorizontal) fxCamera.rotateX(deg) else fxCamera.rotateY(deg)
            fxCamera.getMatrix(fxCameraMatrix)
            fxCamera.restore()
            fxCameraMatrix.preTranslate(-cx, -cy)
            fxCameraMatrix.postTranslate(cx, cy)
            if (showPrev) {
                fxWorkMatrix.set(prevMatrix)
                fxWorkMatrix.postConcat(fxCameraMatrix)
                basePaint.alpha = 255
                canvas.drawBitmap(prev, fxWorkMatrix, basePaint)
            } else {
                fxWorkMatrix.set(curMatrix)
                fxWorkMatrix.postConcat(fxCameraMatrix)
                overlayPaint.alpha = 255
                canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
            }
            canvas.restore()
        }
    }

    private fun drawShatter(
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
        tempRect: RectF
    ) {
        basePaint.alpha = 255
        canvas.drawBitmap(cur, curMatrix, basePaint)
        val fullW = cells.maxOfOrNull { it.x1 } ?: canvas.width.toFloat()
        val fullH = cells.maxOfOrNull { it.y1 } ?: canvas.height.toFloat()
        val centerX = fullW * 0.5f
        val centerY = fullH * 0.5f

        for (cell in cells) {
            val span = (cell.ep - cell.sp).coerceAtLeast(0.001f)
            val linearT = ((globalProgress - cell.sp) / span).coerceIn(0f, 1f)
            val t = interpolator.getInterpolation(linearT).coerceIn(0f, 1f)
            if (t >= 0.99f) continue
            val cx = (cell.x0 + cell.x1) * 0.5f
            val cy = (cell.y0 + cell.y1) * 0.5f
            val dirX = (cx - centerX) * 0.85f * t
            val dirY = (cy - centerY) * 0.85f * t + 160f * t * t
            val rotDeg = (cell.slideDir * 38f * t)
            val sc = (1f - 0.35f * t).coerceAtLeast(0.2f)

            tempRect.set(cell.x0 - 1f, cell.y0 - 1f, cell.x1 + 1f, cell.y1 + 1f)
            canvas.save()
            canvas.translate(dirX, dirY)
            canvas.rotate(rotDeg, cx, cy)
            canvas.scale(sc, sc, cx, cy)
            canvas.clipRect(tempRect)
            overlayPaint.alpha = ((1f - t) * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(prev, prevMatrix, overlayPaint)
            canvas.restore()
        }
    }

    private val swirlShaderSrc = """
        uniform float2 uRes;
        uniform float uProg;
        uniform float uStrength;
        uniform shader uPrev;
        uniform shader uCur;
        half4 main(float2 fragCoord) {
            float2 center = uRes * 0.5;
            float maxR = length(center) + 8.0;
            float2 rel = fragCoord - center;
            float d = length(rel);
            float normD = clamp(1.0 - d / maxR, 0.0, 1.0);
            float peak = sin(uProg * 3.14159265);
            float angle = peak * uStrength * normD * normD;
            float s = sin(angle);
            float c = cos(angle);
            float2 rot = float2(rel.x * c - rel.y * s, rel.x * s + rel.y * c);
            float2 uv = clamp(center + rot, float2(0.0), uRes);
            return mix(uPrev.eval(uv), uCur.eval(uv), smoothstep(0.15, 0.85, uProg));
        }
    """.trimIndent()

    private val rippleShaderSrc = """
        uniform float2 uRes;
        uniform float uProg;
        uniform shader uPrev;
        uniform shader uCur;
        half4 main(float2 fragCoord) {
            float2 center = uRes * 0.5;
            float maxR = length(center) + 8.0;
            float d = length(fragCoord - center);
            float waveR = uProg * maxR;
            float band = max(48.0, maxR * 0.14);
            float dist = d - waveR;
            float ring = exp(-(dist * dist) / (band * band));
            float2 dir = d > 0.001 ? (fragCoord - center) / d : float2(0.0, 0.0);
            float disp = sin(dist * 0.12) * ring * 26.0 * (1.0 - uProg);
            float2 uv = clamp(fragCoord + dir * disp, float2(0.0), uRes);
            float mixMask = smoothstep(waveR + band * 0.45, waveR - band * 0.45, d);
            return mix(uPrev.eval(uv), uCur.eval(uv), mixMask);
        }
    """.trimIndent()

    private fun drawShaderFx(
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
        tempRect: RectF,
        pattern: String
    ) {
        val w = (cells.firstOrNull()?.x1 ?: canvas.width.toFloat()).coerceAtLeast(1f)
        val h = (cells.firstOrNull()?.y1 ?: canvas.height.toFloat()).coerceAtLeast(1f)
        val k = (cells.firstOrNull()?.scaleFactor ?: 1f).coerceIn(0.4f, 2.5f)
        val t = interpolator.getInterpolation(globalProgress.coerceIn(0f, 1f)).coerceIn(0f, 1f)

        if (pattern == "glitch") {
            val active = t < 0.5f
            val baseBmp = if (active) prev else cur
            val baseMat = if (active) prevMatrix else curMatrix
            basePaint.alpha = 255
            canvas.drawBitmap(baseBmp, baseMat, basePaint)

            val intensity = sin(t * Math.PI).toFloat().coerceIn(0f, 1f)
            if (intensity > 0.05f) {
                val slices = (10 / k).roundToInt().coerceIn(4, 24)
                val sliceH = h / slices
                for (i in 0 until slices) {
                    val jitter = ((sin((i * 19.3 + t * 47.0)) * 0.5 + cos((i * 7.1 + t * 31.0)) * 0.5) * w * 0.09f * k * intensity).toFloat()
                    tempRect.set(0f, i * sliceH, w, (i + 1) * sliceH)
                    canvas.save()
                    canvas.clipRect(tempRect)
                    val sliceBmp = if ((i + (t * 10).toInt()) % 3 == 0) cur else baseBmp
                    val sliceMat = if (sliceBmp === cur) curMatrix else prevMatrix
                    fxWorkMatrix.set(sliceMat)
                    fxWorkMatrix.postTranslate(jitter, 0f)
                    overlayPaint.alpha = 255
                    canvas.drawBitmap(sliceBmp, fxWorkMatrix, overlayPaint)
                    canvas.restore()
                }
            }
            return
        }

        if (pattern == "filmBurn") {
            basePaint.alpha = 255
            canvas.drawBitmap(prev, prevMatrix, basePaint)
            overlayPaint.alpha = (t * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(cur, curMatrix, overlayPaint)
            val burnAlpha = (sin(t * Math.PI).toFloat() * 140f).toInt().coerceIn(0, 160)
            if (burnAlpha > 2) {
                val sweepX = w * t
                val glowW = w * 0.45f
                tempRect.set(sweepX - glowW, 0f, sweepX + glowW, h)
                overlayPaint.shader = android.graphics.LinearGradient(
                    tempRect.left, 0f, tempRect.right, 0f,
                    intArrayOf(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.argb(burnAlpha, 255, 196, 118),
                        android.graphics.Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                overlayPaint.alpha = 255
                canvas.drawRect(tempRect, overlayPaint)
                overlayPaint.shader = null
            }
            return
        }

        if (pattern == "swirl") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
                try {
                    val prevShader = android.graphics.BitmapShader(prev, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                        setLocalMatrix(prevMatrix)
                    }
                    val curShader = android.graphics.BitmapShader(cur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                        setLocalMatrix(curMatrix)
                    }
                    val shader = RuntimeShader(swirlShaderSrc).apply {
                        setFloatUniform("uRes", w, h)
                        setFloatUniform("uProg", t)
                        setFloatUniform("uStrength", 4.5f * k)
                        setInputShader("uPrev", prevShader)
                        setInputShader("uCur", curShader)
                    }
                    overlayPaint.alpha = 255
                    overlayPaint.shader = shader
                    canvas.drawRect(0f, 0f, w, h, overlayPaint)
                    overlayPaint.shader = null
                    return
                } catch (_: Throwable) {
                    overlayPaint.shader = null
                }
            }
            val cx = w * 0.5f
            val cy = h * 0.5f
            val peak = sin(t * Math.PI).toFloat()
            fxWorkMatrix.set(prevMatrix)
            fxWorkMatrix.postRotate(35f * k * t, cx, cy)
            basePaint.alpha = ((1f - t) * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(prev, fxWorkMatrix, basePaint)

            fxWorkMatrix.set(curMatrix)
            fxWorkMatrix.postRotate(-35f * k * (1f - t), cx, cy)
            fxWorkMatrix.postScale(1f + peak * 0.08f, 1f + peak * 0.08f, cx, cy)
            overlayPaint.alpha = (t * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(cur, fxWorkMatrix, overlayPaint)
            return
        }

        if (pattern == "filmBurn") {
            basePaint.alpha = 255
            canvas.drawBitmap(prev, prevMatrix, basePaint)
            overlayPaint.alpha = (t * 255f).toInt().coerceIn(0, 255)
            canvas.drawBitmap(cur, curMatrix, overlayPaint)
            val burnAlpha = (sin(t * Math.PI).toFloat() * 140f).toInt().coerceIn(0, 160)
            if (burnAlpha > 2) {
                val sweepX = w * t
                val glowW = w * 0.45f
                tempRect.set(sweepX - glowW, 0f, sweepX + glowW, h)
                overlayPaint.shader = android.graphics.LinearGradient(
                    tempRect.left, 0f, tempRect.right, 0f,
                    intArrayOf(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.argb(burnAlpha, 255, 196, 118),
                        android.graphics.Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
                overlayPaint.alpha = 255
                canvas.drawRect(tempRect, overlayPaint)
                overlayPaint.shader = null
            }
            return
        }

        // Ripple wave: AGSL RuntimeShader on Android 13+, radial wave fallback below API 33
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && canvas.isHardwareAccelerated) {
            try {
                val prevShader = android.graphics.BitmapShader(prev, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(prevMatrix)
                }
                val curShader = android.graphics.BitmapShader(cur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(curMatrix)
                }
                val shader = RuntimeShader(rippleShaderSrc).apply {
                    setFloatUniform("uRes", w, h)
                    setFloatUniform("uProg", t)
                    setInputShader("uPrev", prevShader)
                    setInputShader("uCur", curShader)
                }
                overlayPaint.alpha = 255
                overlayPaint.shader = shader
                canvas.drawRect(0f, 0f, w, h, overlayPaint)
                overlayPaint.shader = null
                return
            } catch (_: Throwable) {
                overlayPaint.shader = null
            }
        }

        basePaint.alpha = 255
        canvas.drawBitmap(prev, prevMatrix, basePaint)
        val cx = w * 0.5f
        val cy = h * 0.5f
        val r = (hypot(cx, cy) + 8f) * t
        if (r > 0.5f) {
            clipPath.reset()
            clipPath.addCircle(cx, cy, r, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            overlayPaint.alpha = 255
            canvas.drawBitmap(cur, curMatrix, overlayPaint)
            canvas.restore()
        }
    }
}
