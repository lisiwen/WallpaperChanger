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
import com.example.wallpaperchanger.data.preferences.WallpaperScaleMode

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
    private var dimPercent: Int = 0
    private var parallaxEnabled: Boolean = false
    private var parallaxNormX: Float = 0f
    private var parallaxNormY: Float = 0f
    private var parallaxTiltDeg: Float = 0f
    private var transitionProgress: Float = 1f
    private var activeAnimator: ValueAnimator? = null

    val particleOverlay = WallpaperParticleOverlay()

    fun isTransitionRunning(): Boolean = synchronized(lock) { activeAnimator != null }

    fun syncParticleSurfaceFrameRate(active: Boolean) {
        if (active && isVisibleProvider()) {
            applySurfaceFrameRate(displayRefreshRateProvider())
        } else if (!isTransitionRunning()) {
            applySurfaceFrameRate(0f)
        }
    }

    fun snapOngoingTransitionIfAny() {
        mainHandler.post {
            if (activeAnimator != null) {
                cancelAnimatorInternal()
                finalizeTransition()
            }
        }
    }

    fun updateRenderOptions(
        newScaleMode: WallpaperScaleMode,
        newDimPercent: Int,
        newParallaxEnabled: Boolean = parallaxEnabled
    ) {
        val changed: Boolean
        synchronized(lock) {
            val clampedDim = newDimPercent.coerceIn(0, 80)
            changed = scaleMode != newScaleMode ||
                dimPercent != clampedDim ||
                parallaxEnabled != newParallaxEnabled
            scaleMode = newScaleMode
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

    fun updateParallaxTilt(normX: Float, normY: Float, tiltDeg: Float) {
        val shouldDraw: Boolean
        synchronized(lock) {
            if (parallaxEnabled) {
                parallaxNormX = normX.coerceIn(-1f, 1f)
                parallaxNormY = normY.coerceIn(-1f, 1f)
                parallaxTiltDeg = tiltDeg.coerceIn(-2.5f, 2.5f)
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
        mainHandler.post {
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
        mainHandler.post {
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
                return@post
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
            animator.start()
        }
    }

    fun drawStaticFrame() {
        drawCurrentFrame()
    }

    fun release() {
        mainHandler.post {
            cancelAnimatorInternal()
            applySurfaceFrameRate(0f)
            synchronized(lock) {
                currentBitmap?.let { if (!it.isRecycled) it.recycle() }
                previousBitmap?.let { if (!it.isRecycled) it.recycle() }
                currentBitmap = null
                previousBitmap = null
                activeFxCells = emptyList()
                transitionProgress = 1f
            }
        }
    }

    private fun applySurfaceFrameRate(hz: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val surface = holderProvider()?.surface ?: return
        if (!surface.isValid) return
        try {
            surface.setFrameRate(hz.coerceAtLeast(0f), Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
        } catch (_: Throwable) {
        }
    }

    private fun finalizeTransition() {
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
        val currentDimPercent: Int
        val pEnabled: Boolean
        val pNormX: Float
        val pNormY: Float
        val pTiltDeg: Float

        synchronized(lock) {
            width = surfaceWidth
            height = surfaceHeight
            cur = currentBitmap
            prev = previousBitmap
            progress = transitionProgress
            spec = activeFxSpec
            cells = activeFxCells
            currentScaleMode = scaleMode
            currentDimPercent = dimPercent
            pEnabled = parallaxEnabled
            pNormX = parallaxNormX
            pNormY = parallaxNormY
            pTiltDeg = parallaxTiltDeg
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
            if (prev != null && !prev.isRecycled && progress < 1f && spec != null && cells.isNotEmpty()) {
                val baseExtraScale = if (pEnabled) PARALLAX_OVERSCAN_SCALE else 1f
                val prevMatrix = BitmapDecoder.computeMatrix(
                    prev.width,
                    prev.height,
                    width,
                    height,
                    currentScaleMode,
                    baseExtraScale
                )
                val curMatrix = BitmapDecoder.computeMatrix(
                    cur.width,
                    cur.height,
                    width,
                    height,
                    currentScaleMode,
                    baseExtraScale
                )
                if (pEnabled) {
                    val maxShiftX = width * 0.032f
                    val maxShiftY = height * 0.024f
                    val tx = pNormX * maxShiftX
                    val ty = pNormY * maxShiftY
                    prevMatrix.postRotate(pTiltDeg, width * 0.5f, height * 0.5f)
                    prevMatrix.postTranslate(tx, ty)
                    curMatrix.postRotate(pTiltDeg, width * 0.5f, height * 0.5f)
                    curMatrix.postTranslate(tx, ty)
                }
                WallpaperFxEngine.drawFxFrame(
                    canvas = canvas,
                    prev = prev,
                    cur = cur,
                    prevMatrix = prevMatrix,
                    curMatrix = curMatrix,
                    globalProgress = progress.coerceIn(0f, 1f),
                    cells = cells,
                    interpolator = spec.ease.interpolator,
                    basePaint = basePaint,
                    overlayPaint = overlayPaint,
                    clipPath = clipPath,
                    tempRect = tempRect,
                    preset = spec.preset
                )
                drawnCurMatrix = curMatrix
                drawnPrevMatrix = prevMatrix
                drawnTransitionProgress = progress.coerceIn(0f, 1f)
            } else {
                val baseExtraScale = if (pEnabled) PARALLAX_OVERSCAN_SCALE else 1f
                val curMatrix = BitmapDecoder.computeMatrix(
                    cur.width,
                    cur.height,
                    width,
                    height,
                    currentScaleMode,
                    baseExtraScale
                )
                if (pEnabled) {
                    val maxShiftX = width * 0.032f
                    val maxShiftY = height * 0.024f
                    curMatrix.postRotate(pTiltDeg, width * 0.5f, height * 0.5f)
                    curMatrix.postTranslate(pNormX * maxShiftX, pNormY * maxShiftY)
                }
                basePaint.alpha = 255
                canvas.drawBitmap(cur, curMatrix, basePaint)
                drawnCurMatrix = curMatrix
            }

            if (currentDimPercent > 0) {
                val alpha = (currentDimPercent * 255f / 100f).toInt().coerceIn(0, 220)
                canvas.drawColor(Color.argb(alpha, 0, 0, 0))
            }

            particleOverlay.draw(
                canvas = canvas,
                width = width,
                height = height,
                bgBitmap = cur,
                bgMatrix = drawnCurMatrix,
                prevBgBitmap = prev,
                prevBgMatrix = drawnPrevMatrix,
                transitionProgress = drawnTransitionProgress
            )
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
