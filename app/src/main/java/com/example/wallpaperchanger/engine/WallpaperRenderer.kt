package com.example.wallpaperchanger.engine

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.SurfaceHolder
import android.view.animation.LinearInterpolator
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import com.example.wallpaperchanger.data.preferences.LandscapeWallpaperMode
import com.example.wallpaperchanger.data.preferences.WallpaperScaleMode
import com.example.wallpaperchanger.widget.ClockPlateMaterial
import com.example.wallpaperchanger.widget.ClockWidgetRenderer

/**
 * Event-driven zero-power GPU Canvas renderer for [InstantWallpaperService].
 *
 * - Static state: 0fps, 0 render threads running.
 * - Transition state: drives the 40x5 [WallpaperFxEngine] at the display's native refresh rate
 *   using `lockHardwareCanvas()`, then recycles the old Bitmap and enters sleep.
 */
class WallpaperRenderer(
    private val holderProvider: () -> SurfaceHolder?,
    private val isVisibleProvider: () -> Boolean,
    private val displayRefreshRateProvider: () -> Float = { 120f }
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val clipPath = Path()
    private val tempRect = RectF()

    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0

    private var currentBitmap: Bitmap? = null
    private var previousBitmap: Bitmap? = null
    private var activeFxSpec: ResolvedFxSpec? = null
    private var activeFxCells: List<FxCell> = emptyList()
    private var scaleMode: WallpaperScaleMode = WallpaperScaleMode.FILL
    private var landscapeWallpaperMode: LandscapeWallpaperMode = LandscapeWallpaperMode.FILL_CENTER
    private var fitBlurBackgroundEnabled: Boolean = true
    private var fitBlurStrength: Int = 45
    private var wallpaperMaterial: ClockPlateMaterial = ClockPlateMaterial.NONE
    private var wallpaperMaterialAlpha: Int = 35
    private var dimPercent: Int = 0
    private var cachedMaterialKey: String = ""
    private var cachedMaterialBitmap: Bitmap? = null
    private var cachedBlurSrcRef: Bitmap? = null
    private var cachedBlurKey: String = ""
    private var cachedBlurBitmap: Bitmap? = null
    private val dockCompositeCache = ArrayList<Pair<String, Bitmap>>(2)
    private val dockCompositeMatrix = android.graphics.Matrix()
    private var parallaxEnabled: Boolean = false
    private var parallaxNormX: Float = 0f
    private var parallaxNormY: Float = 0f
    private var parallaxTiltDeg: Float = 0f
    private var launcherPageNormX: Float = 0f
    private var launcherPageTargetNormX: Float = 0f
    private var transitionProgress: Float = 1f
    @Volatile
    private var activeAnimator: ValueAnimator? = null
    private var lastAppliedFrameRateHz: Float = -1f
    private var lastAppliedSurfaceRef: Surface? = null
    private val transitionWatchdogRunnable = Runnable {
        if (activeAnimator != null) {
            cancelAnimatorInternal()
            finalizeTransition()
        }
    }

    val particleOverlay = WallpaperParticleOverlay()

    fun isTransitionRunning(): Boolean = synchronized(lock) {
        activeAnimator?.let { it.isRunning || it.isStarted } == true
    }

    fun syncParticleSurfaceFrameRate(active: Boolean) {
        if (active && isVisibleProvider()) {
            applySurfaceFrameRate(displayRefreshRateProvider())
        } else if (!isTransitionRunning()) {
            applySurfaceFrameRate(0f)
        }
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }

    fun snapOngoingTransitionIfAny() {
        runOnMain {
            if (activeAnimator != null) {
                cancelAnimatorInternal()
                finalizeTransition()
            }
        }
    }

    fun updateRenderOptions(
        newScaleMode: WallpaperScaleMode,
        newDimPercent: Int,
        newParallaxEnabled: Boolean = parallaxEnabled,
        newLandscapeMode: LandscapeWallpaperMode = landscapeWallpaperMode,
        newFitBlurBackground: Boolean = fitBlurBackgroundEnabled,
        newFitBlurStrength: Int = fitBlurStrength,
        newWallpaperMaterial: ClockPlateMaterial = wallpaperMaterial,
        newWallpaperMaterialAlpha: Int = wallpaperMaterialAlpha
    ) {
        val changed: Boolean
        synchronized(lock) {
            val clampedDim = newDimPercent.coerceIn(0, 80)
            val clampedStrength = newFitBlurStrength.coerceIn(0, 100)
            val clampedMatAlpha = newWallpaperMaterialAlpha.coerceIn(0, 100)
            changed = scaleMode != newScaleMode ||
                dimPercent != clampedDim ||
                parallaxEnabled != newParallaxEnabled ||
                landscapeWallpaperMode != newLandscapeMode ||
                fitBlurBackgroundEnabled != newFitBlurBackground ||
                fitBlurStrength != clampedStrength ||
                wallpaperMaterial != newWallpaperMaterial ||
                wallpaperMaterialAlpha != clampedMatAlpha
            scaleMode = newScaleMode
            landscapeWallpaperMode = newLandscapeMode
            fitBlurBackgroundEnabled = newFitBlurBackground
            fitBlurStrength = clampedStrength
            wallpaperMaterial = newWallpaperMaterial
            wallpaperMaterialAlpha = clampedMatAlpha
            dimPercent = clampedDim
            parallaxEnabled = newParallaxEnabled
            if (!newParallaxEnabled) {
                parallaxNormX = 0f
                parallaxNormY = 0f
                parallaxTiltDeg = 0f
            }
        }
        if (changed) {
            drawStaticFrame()
        }
    }

    fun updateLauncherPageOffset(normX: Float, snap: Boolean = false) {
        val clamped = normX.coerceIn(-1f, 1f)
        synchronized(lock) {
            if (snap) {
                launcherPageNormX = clamped
                launcherPageTargetNormX = clamped
            } else if (kotlin.math.abs(clamped - launcherPageTargetNormX) > 0.0004f) {
                launcherPageTargetNormX = clamped
            }
        }
    }

    fun isLauncherPagePanAnimating(): Boolean = synchronized(lock) {
        kotlin.math.abs(launcherPageTargetNormX - launcherPageNormX) > 0.0004f
    }

    fun stepLauncherPagePan(dtSec: Float): Boolean = synchronized(lock) {
        val diff = launcherPageTargetNormX - launcherPageNormX
        if (kotlin.math.abs(diff) <= 0.0004f) {
            launcherPageNormX = launcherPageTargetNormX
            return false
        }
        val alpha = 1f - kotlin.math.exp(-15f * dtSec.coerceIn(0.001f, 0.05f))
        launcherPageNormX += diff * alpha
        return true
    }

    fun updateParallaxTiltOnly(normX: Float, normY: Float, tiltDeg: Float) {
        synchronized(lock) {
            if (parallaxEnabled) {
                parallaxNormX = normX.coerceIn(-1.2f, 1.2f)
                parallaxNormY = normY.coerceIn(-1.2f, 1.2f)
                parallaxTiltDeg = tiltDeg.coerceIn(-2.2f, 2.2f)
            }
        }
    }

    fun updateParallaxTilt(normX: Float, normY: Float, tiltDeg: Float) {
        val shouldDraw: Boolean
        synchronized(lock) {
            if (parallaxEnabled) {
                parallaxNormX = normX.coerceIn(-1.2f, 1.2f)
                parallaxNormY = normY.coerceIn(-1.2f, 1.2f)
                parallaxTiltDeg = tiltDeg.coerceIn(-2.2f, 2.2f)
            }
            shouldDraw = parallaxEnabled &&
                previousBitmap == null &&
                surfaceWidth > 0 &&
                surfaceHeight > 0
        }
        if (shouldDraw) {
            drawStaticFrame()
        }
    }

    fun onSurfaceSizeChanged(width: Int, height: Int) {
        synchronized(lock) {
            surfaceWidth = width
            surfaceHeight = height
        }
        drawStaticFrame()
    }

    fun getSurfaceSize(): Pair<Int, Int> {
        synchronized(lock) {
            return surfaceWidth to surfaceHeight
        }
    }

    fun setBitmapImmediate(newBitmap: Bitmap?) {
        runOnMain {
            cancelAnimatorInternal()
            synchronized(lock) {
                val old = currentBitmap
                val prev = previousBitmap
                currentBitmap = newBitmap
                previousBitmap = null
                activeFxCells = emptyList()
                transitionProgress = 1f
                if (old != null && old != newBitmap && !old.isRecycled) {
                    old.recycle()
                }
                if (prev != null && prev != newBitmap && !prev.isRecycled) {
                    prev.recycle()
                }
            }
            syncParticleSurfaceFrameRate(particleOverlay.isActive())
            drawStaticFrame()
        }
    }

    fun transitionTo(newBitmap: Bitmap, spec: ResolvedFxSpec) {
        runOnMain {
            cancelAnimatorInternal()

            val hasPrevious: Boolean
            val w: Int
            val h: Int
            synchronized(lock) {
                previousBitmap?.let { stale ->
                    if (stale != newBitmap && !stale.isRecycled) {
                        stale.recycle()
                    }
                }
                previousBitmap = currentBitmap
                currentBitmap = newBitmap
                activeFxSpec = spec
                w = surfaceWidth
                h = surfaceHeight
                hasPrevious = previousBitmap != null && previousBitmap != newBitmap && w > 0 && h > 0
                activeFxCells = if (hasPrevious) {
                    WallpaperFxEngine.buildFxCells(spec.preset, w, h)
                } else {
                    emptyList()
                }
                transitionProgress = if (hasPrevious) 0f else 1f
            }

            if (!hasPrevious || !isVisibleProvider()) {
                synchronized(lock) {
                    previousBitmap?.let { prev ->
                        if (prev != newBitmap && !prev.isRecycled) {
                            prev.recycle()
                        }
                    }
                    previousBitmap = null
                    activeFxCells = emptyList()
                    transitionProgress = 1f
                }
                syncParticleSurfaceFrameRate(particleOverlay.isActive())
                drawStaticFrame()
                return@runOnMain
            }

            applySurfaceFrameRate(displayRefreshRateProvider())

            val animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = spec.durationMs.toLong()
                interpolator = LinearInterpolator() // Per-cell easing is applied inside WallpaperFxEngine
                addUpdateListener { anim ->
                    val fraction = anim.animatedValue as Float
                    synchronized(lock) {
                        transitionProgress = fraction
                    }
                    drawCurrentFrame()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        finalizeTransition()
                    }

                    override fun onAnimationCancel(animation: Animator) {
                        finalizeTransition()
                    }
                })
            }
            activeAnimator = animator
            mainHandler.removeCallbacks(transitionWatchdogRunnable)
            mainHandler.postDelayed(transitionWatchdogRunnable, spec.durationMs.toLong() + 450L)
            animator.start()
        }
    }

    fun drawStaticFrame() {
        drawCurrentFrame()
    }

    fun release() {
        runOnMain {
            cancelAnimatorInternal()
            applySurfaceFrameRate(0f)
            synchronized(lock) {
                currentBitmap?.let { if (!it.isRecycled) it.recycle() }
                previousBitmap?.let { if (!it.isRecycled) it.recycle() }
                currentBitmap = null
                previousBitmap = null
                cachedBlurSrcRef = null
                cachedBlurKey = ""
                cachedBlurBitmap?.let { if (!it.isRecycled) it.recycle() }
                cachedBlurBitmap = null
                dockCompositeCache.forEach { (_, bmp) ->
                    if (!bmp.isRecycled) bmp.recycle()
                }
                dockCompositeCache.clear()
                cachedMaterialKey = ""
                cachedMaterialBitmap?.let { if (!it.isRecycled) it.recycle() }
                cachedMaterialBitmap = null
                activeFxCells = emptyList()
                transitionProgress = 1f
            }
        }
    }

    private fun applySurfaceFrameRate(hz: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val surface = holderProvider()?.surface ?: return
        if (!surface.isValid) return
        val targetHz = hz.coerceAtLeast(0f)
        if (surface === lastAppliedSurfaceRef && kotlin.math.abs(targetHz - lastAppliedFrameRateHz) <= 0.5f) {
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val strategy = if (targetHz > 0f) {
                    Surface.CHANGE_FRAME_RATE_ALWAYS
                } else {
                    Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                }
                surface.setFrameRate(targetHz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT, strategy)
            } else {
                surface.setFrameRate(targetHz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            }
            lastAppliedSurfaceRef = surface
            lastAppliedFrameRateHz = targetHz
        } catch (_: Throwable) {
        }
    }

    private fun finalizeTransition() {
        mainHandler.removeCallbacks(transitionWatchdogRunnable)
        activeAnimator = null
        synchronized(lock) {
            transitionProgress = 1f
            activeFxCells = emptyList()
            previousBitmap?.let { prev ->
                if (prev != currentBitmap && !prev.isRecycled) {
                    prev.recycle()
                }
            }
            previousBitmap = null
        }
        if (particleOverlay.isActive() && isVisibleProvider()) {
            applySurfaceFrameRate(displayRefreshRateProvider())
        } else {
            applySurfaceFrameRate(0f)
        }
        drawStaticFrame()
    }

    private fun cancelAnimatorInternal() {
        mainHandler.removeCallbacks(transitionWatchdogRunnable)
        activeAnimator?.let { anim ->
            anim.removeAllListeners()
            anim.removeAllUpdateListeners()
            anim.cancel()
        }
        activeAnimator = null
    }

    private fun lockBestCanvas(holder: SurfaceHolder): Canvas? {
        return try {
            holder.lockHardwareCanvas()
        } catch (_: Throwable) {
            try {
                holder.lockCanvas()
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun drawCurrentFrame() {
        val holder = holderProvider() ?: return
        val surface = holder.surface
        if (surface == null || !surface.isValid) return

        val width: Int
        val height: Int
        val cur: Bitmap?
        val prev: Bitmap?
        val progress: Float
        val spec: ResolvedFxSpec?
        val cells: List<FxCell>
        val currentScaleMode: WallpaperScaleMode
        val currentLandscapeMode: LandscapeWallpaperMode
        val currentFitBlur: Boolean
        val currentFitBlurStrength: Int
        val currentMaterial: ClockPlateMaterial
        val currentMaterialAlpha: Int
        val currentDimPercent: Int
        val pEnabled: Boolean
        val pNormX: Float
        val pNormY: Float
        val pTiltDeg: Float
        val pageNormX: Float

        synchronized(lock) {
            width = surfaceWidth
            height = surfaceHeight
            cur = currentBitmap
            prev = previousBitmap
            progress = transitionProgress
            spec = activeFxSpec
            cells = activeFxCells
            currentScaleMode = scaleMode
            currentLandscapeMode = landscapeWallpaperMode
            currentFitBlur = fitBlurBackgroundEnabled
            currentFitBlurStrength = fitBlurStrength
            currentMaterial = wallpaperMaterial
            currentMaterialAlpha = wallpaperMaterialAlpha
            currentDimPercent = dimPercent
            pEnabled = parallaxEnabled
            pNormX = parallaxNormX
            pNormY = parallaxNormY
            pTiltDeg = parallaxTiltDeg
            pageNormX = launcherPageNormX
        }

        if (width <= 0 || height <= 0) return

        var canvas: Canvas? = null
        try {
            canvas = lockBestCanvas(holder) ?: return
            canvas.drawColor(Color.BLACK)

            if (cur == null || cur.isRecycled) {
                drawPlaceholder(canvas, width, height)
                return
            }

            var drawnCurMatrix: android.graphics.Matrix? = null
            var drawnPrevMatrix: android.graphics.Matrix? = null
            var drawnTransitionProgress = 1f
            var activeBgForOverlay: Bitmap = cur
            var activePrevBgForOverlay: Bitmap? = prev
            if (prev != null && !prev.isRecycled && progress < 1f && spec != null && cells.isNotEmpty()) {
                val effPrev = resolveEffectiveRenderBitmap(prev, width, height, currentLandscapeMode, currentFitBlur, currentFitBlurStrength)
                val effCur = resolveEffectiveRenderBitmap(cur, width, height, currentLandscapeMode, currentFitBlur, currentFitBlurStrength)
                val effModePrev = if (effPrev !== prev) LandscapeWallpaperMode.FILL_CENTER else currentLandscapeMode
                val effModeCur = if (effCur !== cur) LandscapeWallpaperMode.FILL_CENTER else currentLandscapeMode
                val prevMatrix = buildWallpaperMatrix(
                    effPrev, width, height, currentScaleMode, effModePrev,
                    pEnabled, pNormX, pNormY, pTiltDeg, pageNormX
                )
                val curMatrix = buildWallpaperMatrix(
                    effCur, width, height, currentScaleMode, effModeCur,
                    pEnabled, pNormX, pNormY, pTiltDeg, pageNormX
                )
                val clampedProgress = progress.coerceIn(0f, 1f)
                try {
                    WallpaperFxEngine.drawFxFrame(
                        canvas = canvas,
                        prev = effPrev,
                        cur = effCur,
                        prevMatrix = prevMatrix,
                        curMatrix = curMatrix,
                        globalProgress = clampedProgress,
                        cells = cells,
                        interpolator = spec.ease.interpolator,
                        basePaint = basePaint,
                        overlayPaint = overlayPaint,
                        clipPath = clipPath,
                        tempRect = tempRect,
                        preset = spec.preset
                    )
                } catch (_: Throwable) {
                    overlayPaint.shader = null
                    basePaint.shader = null
                    basePaint.alpha = 255
                    canvas.drawBitmap(effPrev, prevMatrix, basePaint)
                    overlayPaint.alpha = (clampedProgress * 255f).toInt().coerceIn(0, 255)
                    canvas.drawBitmap(effCur, curMatrix, overlayPaint)
                }
                activeBgForOverlay = effCur
                activePrevBgForOverlay = effPrev
                drawnCurMatrix = curMatrix
                drawnPrevMatrix = prevMatrix
                drawnTransitionProgress = clampedProgress
            } else {
                val effCur = resolveEffectiveRenderBitmap(cur, width, height, currentLandscapeMode, currentFitBlur, currentFitBlurStrength)
                val effMode = if (effCur !== cur) LandscapeWallpaperMode.FILL_CENTER else currentLandscapeMode
                val curMatrix = buildWallpaperMatrix(
                    effCur, width, height, currentScaleMode, effMode,
                    pEnabled, pNormX, pNormY, pTiltDeg, pageNormX
                )
                basePaint.alpha = 255
                canvas.drawBitmap(effCur, curMatrix, basePaint)
                activeBgForOverlay = effCur
                drawnCurMatrix = curMatrix
            }

            if (currentMaterial != ClockPlateMaterial.NONE && currentMaterialAlpha > 0) {
                try {
                    val matBmp = ensureWallpaperMaterialBitmap(width, height, currentMaterial, currentMaterialAlpha)
                    if (matBmp != null && !matBmp.isRecycled) {
                        basePaint.alpha = 255
                        canvas.drawBitmap(
                            matBmp,
                            android.graphics.Rect(0, 0, matBmp.width, matBmp.height),
                            android.graphics.Rect(0, 0, width, height),
                            basePaint
                        )
                    }
                } catch (_: Throwable) {
                }
            }

            if (currentDimPercent > 0) {
                val alpha = (currentDimPercent * 255f / 100f).toInt().coerceIn(0, 220)
                canvas.drawColor(Color.argb(alpha, 0, 0, 0))
            }

            try {
                particleOverlay.draw(
                    canvas = canvas,
                    width = width,
                    height = height,
                    bgBitmap = activeBgForOverlay,
                    bgMatrix = drawnCurMatrix,
                    prevBgBitmap = activePrevBgForOverlay,
                    prevBgMatrix = drawnPrevMatrix,
                    transitionProgress = drawnTransitionProgress
                )
            } catch (_: Throwable) {
            }
        } catch (_: Throwable) {
        } finally {
            if (canvas != null) {
                try {
                    holder.unlockCanvasAndPost(canvas)
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun drawBlurredFillBackdrop(
        canvas: Canvas,
        src: Bitmap,
        viewWidth: Int,
        viewHeight: Int,
        blurStrength: Int = fitBlurStrength
    ) {
        val strength = blurStrength.coerceIn(0, 100)
        if (strength == 0) {
            val fillMatrix = BitmapDecoder.computeMatrix(
                src.width,
                src.height,
                viewWidth,
                viewHeight,
                WallpaperScaleMode.FILL,
                1.02f
            )
            basePaint.alpha = 255
            canvas.drawBitmap(src, fillMatrix, basePaint)
            canvas.drawColor(Color.argb(85, 0, 0, 0))
            return
        }
        val key = "${System.identityHashCode(src)}|$strength"
        if (cachedBlurSrcRef !== src || cachedBlurKey != key || cachedBlurBitmap == null || cachedBlurBitmap?.isRecycled == true) {
            val oldBlur = cachedBlurBitmap
            cachedBlurSrcRef = src
            cachedBlurKey = key
            val targetMaxW = if (strength < 30) 720 else 480
            val scale = (targetMaxW.toFloat() / src.width.coerceAtLeast(1)).coerceAtMost(1f)
            val bw = (src.width * scale).toInt().coerceIn(160, targetMaxW)
            val bh = (src.height * scale).toInt().coerceIn(120, targetMaxW)
            val scaled = Bitmap.createScaledBitmap(src, bw, bh, true)
            val mutable = if (scaled.isMutable && scaled.config == Bitmap.Config.ARGB_8888) {
                scaled
            } else {
                scaled.copy(Bitmap.Config.ARGB_8888, true).also {
                    if (scaled !== src && !scaled.isRecycled) scaled.recycle()
                }
            }
            val radius = ((strength / 100f) * 32f).toInt().coerceIn(1, 32)
            applyFastStackBlur(mutable, radius)
            cachedBlurBitmap = mutable
            if (oldBlur != null && oldBlur != mutable && !oldBlur.isRecycled) {
                oldBlur.recycle()
            }
        }
        val blurBmp = cachedBlurBitmap ?: return
        val fillMatrix = BitmapDecoder.computeMatrix(
            blurBmp.width,
            blurBmp.height,
            viewWidth,
            viewHeight,
            WallpaperScaleMode.FILL,
            1.02f
        )
        basePaint.alpha = 255
        canvas.drawBitmap(blurBmp, fillMatrix, basePaint)
        canvas.drawColor(Color.argb(85, 0, 0, 0))
    }

    private fun applyFastStackBlur(bitmap: Bitmap, radius: Int) {
        if (radius < 1) return
        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)
        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1
        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(maxOf(w, h))
        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (i in dv.indices) dv[i] = i / divsum

        var yw = 0
        var yi = 0
        val stack = Array(div) { IntArray(3) }
        val r1 = radius + 1

        for (y in 0 until h) {
            var rsum = 0; var gsum = 0; var bsum = 0
            var rinsum = 0; var ginsum = 0; var binsum = 0
            var routsum = 0; var goutsum = 0; var boutsum = 0
            for (i in -radius..radius) {
                val p = pix[yi + i.coerceIn(0, wm)]
                val sir = stack[i + radius]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                val rbs = r1 - kotlin.math.abs(i)
                rsum += sir[0] * rbs; gsum += sir[1] * rbs; bsum += sir[2] * rbs
                if (i > 0) {
                    rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                } else {
                    routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                }
            }
            var stackpointer = radius
            for (x in 0 until w) {
                r[yi] = dv[rsum]; g[yi] = dv[gsum]; b[yi] = dv[bsum]
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum
                val stackstart = (stackpointer - radius + div) % div
                val sir = stack[stackstart]
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2]
                if (y == 0) vmin[x] = (x + radius + 1).coerceAtMost(wm)
                val p = pix[yw + vmin[x]]
                sir[0] = (p and 0xff0000) shr 16
                sir[1] = (p and 0x00ff00) shr 8
                sir[2] = p and 0x0000ff
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                rsum += rinsum; gsum += ginsum; bsum += binsum
                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer]
                routsum += sirNext[0]; goutsum += sirNext[1]; boutsum += sirNext[2]
                rinsum -= sirNext[0]; ginsum -= sirNext[1]; binsum -= sirNext[2]
                yi++
            }
            yw += w
        }

        for (x in 0 until w) {
            var rsum = 0; var gsum = 0; var bsum = 0
            var rinsum = 0; var ginsum = 0; var binsum = 0
            var routsum = 0; var goutsum = 0; var boutsum = 0
            var yp = -radius * w
            for (i in -radius..radius) {
                yi = maxOf(0, yp) + x
                val sir = stack[i + radius]
                sir[0] = r[yi]; sir[1] = g[yi]; sir[2] = b[yi]
                val rbs = r1 - kotlin.math.abs(i)
                rsum += r[yi] * rbs; gsum += g[yi] * rbs; bsum += b[yi] * rbs
                if (i > 0) {
                    rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                } else {
                    routsum += sir[0]; goutsum += sir[1]; boutsum += sir[2]
                }
                if (i < hm) yp += w
            }
            yi = x
            var stackpointer = radius
            for (y in 0 until h) {
                pix[yi] = (0xff000000.toInt()) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                rsum -= routsum; gsum -= goutsum; bsum -= boutsum
                val stackstart = (stackpointer - radius + div) % div
                val sir = stack[stackstart]
                routsum -= sir[0]; goutsum -= sir[1]; boutsum -= sir[2]
                if (x == 0) vmin[y] = (y + r1).coerceAtMost(hm) * w
                val p = x + vmin[y]
                sir[0] = r[p]; sir[1] = g[p]; sir[2] = b[p]
                rinsum += sir[0]; ginsum += sir[1]; binsum += sir[2]
                rsum += rinsum; gsum += ginsum; bsum += binsum
                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer]
                routsum += sirNext[0]; goutsum += sirNext[1]; boutsum += sirNext[2]
                rinsum -= sirNext[0]; ginsum -= sirNext[1]; binsum -= sirNext[2]
                yi += w
            }
        }
        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
    }

    private fun resolveEffectiveRenderBitmap(
        src: Bitmap,
        viewWidth: Int,
        viewHeight: Int,
        landscapeMode: LandscapeWallpaperMode,
        fitBlur: Boolean,
        blurStrength: Int
    ): Bitmap {
        if (fitBlur && landscapeMode == LandscapeWallpaperMode.FIT_CONTAIN &&
            src.width > src.height && viewWidth < viewHeight
        ) {
            return ensureFitBlurCompositeBitmap(src, viewWidth, viewHeight, blurStrength) ?: src
        }
        return src
    }

    private fun ensureFitBlurCompositeBitmap(
        src: Bitmap,
        viewWidth: Int,
        viewHeight: Int,
        blurStrength: Int
    ): Bitmap? {
        val compW = viewWidth.coerceIn(360, 1440)
        val compH = viewHeight.coerceIn(640, 3200)
        val key = "${System.identityHashCode(src)}|${compW}x${compH}|$blurStrength"
        val hitIdx = dockCompositeCache.indexOfFirst { it.first == key && !it.second.isRecycled }
        if (hitIdx >= 0) {
            val hit = dockCompositeCache.removeAt(hitIdx)
            dockCompositeCache.add(hit)
            return hit.second
        }
        val comp = Bitmap.createBitmap(compW, compH, Bitmap.Config.ARGB_8888)
        val c = Canvas(comp)
        c.drawColor(Color.BLACK)
        drawBlurredFillBackdrop(c, src, compW, compH, blurStrength)
        val fitM = BitmapDecoder.computeMatrix(
            src.width,
            src.height,
            compW,
            compH,
            WallpaperScaleMode.FIT,
            1f
        )
        basePaint.alpha = 255
        c.drawBitmap(src, fitM, basePaint)
        dockCompositeCache.add(key to comp)
        while (dockCompositeCache.size > 2) {
            val evicted = dockCompositeCache.removeAt(0).second
            if (evicted != comp && !evicted.isRecycled) {
                evicted.recycle()
            }
        }
        return comp
    }

    private fun ensureWallpaperMaterialBitmap(
        viewWidth: Int,
        viewHeight: Int,
        material: ClockPlateMaterial,
        alphaPercent: Int
    ): Bitmap? {
        val mw = (viewWidth / 2).coerceIn(270, 640)
        val mh = (viewHeight / 2).coerceIn(480, 1440)
        val key = "${material.name}|$alphaPercent|${mw}x${mh}"
        val existing = cachedMaterialBitmap
        if (existing != null && !existing.isRecycled && key == cachedMaterialKey) {
            return existing
        }
        cachedMaterialKey = key
        val bmp = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val k = (alphaPercent.coerceIn(0, 100) / 100f) * 0.58f
        val density = (mw / 540f).coerceIn(0.6f, 2.0f)
        ClockWidgetRenderer.drawPlateMaterial(
            canvas = c,
            rect = RectF(0f, 0f, mw.toFloat(), mh.toFloat()),
            w = mw.toFloat(),
            h = mh.toFloat(),
            cornerPx = 0f,
            density = density,
            material = material,
            k = k,
            drawBorder = false
        )
        if (existing != null && existing != bmp && !existing.isRecycled) {
            existing.recycle()
        }
        cachedMaterialBitmap = bmp
        return bmp
    }

    private fun buildWallpaperMatrix(
        bmp: Bitmap,
        viewWidth: Int,
        viewHeight: Int,
        baseScaleMode: WallpaperScaleMode,
        landscapeMode: LandscapeWallpaperMode,
        pEnabled: Boolean,
        pNormX: Float,
        pNormY: Float,
        pTiltDeg: Float,
        pageNormX: Float
    ): android.graphics.Matrix {
        val isLandscapeBmpOnPortrait = bmp.width > bmp.height && viewWidth < viewHeight
        val isScrollPan = isLandscapeBmpOnPortrait && landscapeMode == LandscapeWallpaperMode.SCROLL_WITH_LAUNCHER
        val effectiveScaleMode = when {
            isLandscapeBmpOnPortrait && landscapeMode == LandscapeWallpaperMode.FIT_CONTAIN -> WallpaperScaleMode.FIT
            isScrollPan -> WallpaperScaleMode.FILL
            else -> baseScaleMode
        }
        val baseExtraScale = when {
            pEnabled -> PARALLAX_OVERSCAN_SCALE
            !isScrollPan && kotlin.math.abs(pageNormX) > 0.002f -> 1.07f
            else -> 1f
        }
        val matrix = BitmapDecoder.computeMatrix(
            bmp.width,
            bmp.height,
            viewWidth,
            viewHeight,
            effectiveScaleMode,
            baseExtraScale
        )
        val pageShiftX = if (isScrollPan) {
            val fillScale = maxOf(viewWidth.toFloat() / bmp.width, viewHeight.toFloat() / bmp.height) * baseExtraScale
            val maxPan = ((bmp.width * fillScale - viewWidth) * 0.5f).coerceAtLeast(0f)
            -pageNormX * maxPan
        } else {
            -pageNormX * viewWidth * 0.032f
        }
        if (pEnabled) {
            val maxShiftX = viewWidth * 0.032f
            val maxShiftY = viewHeight * 0.024f
            matrix.postRotate(pTiltDeg, viewWidth * 0.5f, viewHeight * 0.5f)
            matrix.postTranslate(pNormX * maxShiftX + pageShiftX, pNormY * maxShiftY)
        } else if (kotlin.math.abs(pageShiftX) > 0.1f) {
            matrix.postTranslate(pageShiftX, 0f)
        }
        return matrix
    }

    private fun drawPlaceholder(canvas: Canvas, width: Int, height: Int) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 220, 220, 230)
            textSize = (width * 0.042f).coerceIn(28f, 56f)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "瞬幕 · 请在应用中选择壁纸文件夹",
            width / 2f,
            height / 2f,
            textPaint
        )
    }

    companion object {
        private const val PARALLAX_OVERSCAN_SCALE = 1.08f
    }
}
