package com.example.wallpaperchanger.engine

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * High-FPS, zero-per-frame-allocation Canvas particle engine:
 * - Pre-bakes both particle sprites AND the irregular solid-bottom pile bitmap
 *   (zero Path tessellation, zero LinearGradient allocation during frames).
 * - Solid bottom pile anchored flush to screen bottom (never hollow), with smooth top transition.
 * - Supports positive (convex) and negative (concave) corner contours + localized landing flash feedback.
 */
class WallpaperParticleOverlay {

    private class FallingParticle {
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var z = 0.6f
        var baseRadius = 8f
        var angle = 0f
        var spin = 0f
        var phase = 0f
        var flipPhase = 0f
        var alpha = 1f
        var variant = 0
        var landDepthFrac = 0.4f
        var lifeAge = 0f
        var lifeMax = 4.0f
        var spawnY = 0.90f
        var isDying = false
        var sideCollideCooldown = 0f
    }

    private class SettledParticle {
        var active = false
        var x = 0f
        var yFrac = 0.15f
        var radius = 5f
        var angle = 0f
        var alpha = 1f
        var age = 0f
        var maxLife = 5f
        var variant = 0
    }

    private class LandingPulse {
        var active = false
        var xPx = 0f
        var yPx = 0f
        var age = 0f
        var maxAge = 0.38f
        var radius = 14f
        var pulseKind = 0 // 0=soft puff, 1=glass/halo ring, 2=spark/star burst, 3=water/petal splash
        var color = Color.WHITE
        var isPileHit = false
        var isDockInner = false
    }

    private val pulseRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    private class TouchSpark {
        var active = false
        var xNorm = 0f
        var yNorm = 0f
        var vx = 0f
        var vy = 0f
        var age = 0f
        var maxLife = 0.75f
        var radius = 5f
        var angle = 0f
        var spin = 0f
        var variant = 0
    }

    private class TouchRipple {
        var active = false
        var xNorm = 0f
        var yNorm = 0f
        var age = 0f
        var maxAge = 0.48f
        var maxRadiusPx = 180f
    }

    private val configRef = AtomicReference(ParallaxEffectConfig())
    private val glassConfigRef = AtomicReference(LiquidGlassBoxConfig())
    private val maxFalling = 300
    private val maxSettled = 240
    private val maxPulses = 24
    private val maxTouchSparks = 96
    private val maxTouchRipples = 6
    private val falling = Array(maxFalling) { FallingParticle() }
    private val settled = Array(maxSettled) { SettledParticle() }
    private val pulses = Array(maxPulses) { LandingPulse() }
    private val touchSparks = Array(maxTouchSparks) { TouchSpark() }
    private val touchRipples = Array(maxTouchRipples) { TouchRipple() }
    private var settledCursor = 0
    private var pulseCursor = 0
    private var touchSparkCursor = 0
    private var touchRippleCursor = 0

    @Volatile private var touchActive = false
    @Volatile private var touchXNorm = 0.5f
    @Volatile private var touchYNorm = 0.5f
    @Volatile private var touchVxNorm = 0f
    @Volatile private var touchVyNorm = 0f
    @Volatile private var touchDownBurstPending = false
    @Volatile private var lastSurfaceW = 1080
    @Volatile private var lastSurfaceH = 2400
    @Volatile private var sceneGuidePreview = false
    private var lastPhysicsPreset: ParticlePreset? = null
    private var lastContainerMode: ParticleContainerMode? = null
    private val dockClipPath = Path()
    private var touchMoveAccumPx = 0f
    private val touchRipplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val guideFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val guideLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val guideTextBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(175, 16, 20, 28)
    }
    private val guideTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.LEFT
    }

    @Volatile private var gustImpulseX = 0f
    @Volatile private var gustImpulseY = 0f
    @Volatile private var hasPendingGust = false
    @Volatile private var tiltWindX = 0f
    @Volatile private var glassLightAngle = -0.78f // ~top-left default, updated by Rotation Vector
    @Volatile private var glassWaitingForUnlock = false
    @Volatile private var glassUnlockStartMs = 0L
    private val glassUnlockDurationMs = 480L
    private val shelfPileUnlockDurationMs = 760L
    @Volatile private var glassSwipeBloom = 0f
    @Volatile private var glassSwipePosX = 0.5f

    private var initialized = false
    private var lastFrameNs = 0L
    private var animTimeSec = 0f

    private val spriteSize = 128
    private val spriteHalf = spriteSize / 2f
    private var cachedPreset: ParticlePreset? = null
    private var spriteA: Bitmap? = null
    private var spriteB: Bitmap? = null
    private var butterflySprites: Array<Bitmap?> = emptyArray()

    // Cached offscreen pile bitmap (rebuilt ONLY when parameters/size change)
    private var cachedPileKey: String = ""
    private var cachedPileBitmap: Bitmap? = null
    private var cachedPileTopY: Float = 0f

    // Cached offscreen shelf-top snowbank bitmap
    private var cachedShelfKey: String = ""
    private var cachedShelfBitmap: Bitmap? = null

    // Cached offscreen iOS 26 Liquid Glass box bitmap
    private var cachedGlassKey: String = ""
    private var cachedGlassBitmap: Bitmap? = null
    private var cachedGlassPadPx: Int = 0

    private val drawMatrix = Matrix()
    private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pileBitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dynamicPilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dynamicGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(7f, BlurMaskFilter.Blur.NORMAL)
    }
    private val dynamicOvalRect = android.graphics.RectF()
    private val dynamicWavePath = Path()
    private val glassShaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var liquidGlassShader: Any? = null // RuntimeShader on API 33+
    private var lastPrevBitmapRef: Bitmap? = null
    private var cachedPrevBgShader: BitmapShader? = null
    private var lastBgBitmapRef: Bitmap? = null
    private var cachedBgShader: BitmapShader? = null
    private val shelfRect = android.graphics.RectF()

    fun updateConfig(config: ParallaxEffectConfig) {
        configRef.set(config)
    }

    fun updateLiquidGlassConfig(config: LiquidGlassBoxConfig) {
        glassConfigRef.set(config)
    }

    fun updateGlassLightAngle(angleRad: Float) {
        glassLightAngle = angleRad
    }

    fun updateGravityTilt(normX: Float) {
        tiltWindX = normX.coerceIn(-1f, 1f)
    }

    fun onLauncherPageSwipe(normX: Float, deltaNormX: Float) {
        val g = glassConfigRef.get()
        if (!g.enabled || !g.showBox) return
        val speed = kotlin.math.abs(deltaNormX)
        if (speed > 0.004f) {
            glassSwipeBloom = (glassSwipeBloom + speed * 4.5f).coerceIn(0f, 1f)
            glassSwipePosX = (0.5f + normX * 0.42f).coerceIn(0f, 1f)
        }
    }

    fun markGlassLocked() {
        val g = glassConfigRef.get()
        if (g.enabled && g.showBox && g.unlockFadeInEnabled) {
            glassWaitingForUnlock = true
            glassUnlockStartMs = 0L
        }
    }

    fun ensureGlassUnlockedIfWaiting() {
        if (glassWaitingForUnlock) {
            triggerGlassUnlockFadeIn()
        }
    }

    fun triggerGlassUnlockFadeIn() {
        glassWaitingForUnlock = false
        for (i in 0 until maxSettled) {
            if (settled[i].yFrac >= 0f) settled[i].active = false
        }
        val g = glassConfigRef.get()
        if (g.enabled && g.showBox && g.unlockFadeInEnabled) {
            glassUnlockStartMs = SystemClock.elapsedRealtime()
        } else {
            glassUnlockStartMs = 0L
        }
    }

    fun isGlassFadeInRunning(): Boolean {
        val fadeRunning = if (glassWaitingForUnlock || glassUnlockStartMs <= 0L) {
            false
        } else {
            val elapsed = SystemClock.elapsedRealtime() - glassUnlockStartMs
            if (elapsed >= shelfPileUnlockDurationMs) {
                glassUnlockStartMs = 0L
                false
            } else {
                true
            }
        }
        return fadeRunning || glassSwipeBloom > 0.01f
    }

    private fun currentGlassAlpha(): Float {
        if (glassWaitingForUnlock) return 0f
        if (glassUnlockStartMs <= 0L) return 1f
        val elapsed = SystemClock.elapsedRealtime() - glassUnlockStartMs
        if (elapsed >= glassUnlockDurationMs) {
            return 1f
        }
        val t = (elapsed.toFloat() / glassUnlockDurationMs.toFloat()).coerceIn(0f, 1f)
        val inv = 1f - t
        return 1f - inv * inv * inv
    }

    private fun currentShelfPileAlpha(): Float {
        if (glassWaitingForUnlock) return 0f
        if (glassUnlockStartMs <= 0L) return 1f
        val elapsed = SystemClock.elapsedRealtime() - glassUnlockStartMs
        if (elapsed >= shelfPileUnlockDurationMs) {
            glassUnlockStartMs = 0L
            return 1f
        }
        // Slight 140ms delay behind Dock glass, then smooth ease-out reveal
        val delayed = ((elapsed - 140f) / (shelfPileUnlockDurationMs - 140f)).coerceIn(0f, 1f)
        val inv = 1f - delayed
        return 1f - inv * inv * inv
    }

    fun triggerShake(ix: Float = 1.0f, iy: Float = 0.05f) {
        gustImpulseX = ix
        gustImpulseY = iy
        hasPendingGust = true
    }

    fun setSceneGuidePreview(active: Boolean) {
        sceneGuidePreview = active
    }

    fun isActive(): Boolean {
        val cfg = configRef.get()
        return (cfg.particlePreset != ParticlePreset.OFF && cfg.particleCount > 0) ||
            hasActiveTouchVisuals() ||
            sceneGuidePreview
    }

    fun hasActiveTouchVisuals(): Boolean {
        if (touchActive) return true
        for (i in 0 until maxTouchSparks) {
            if (touchSparks[i].active) return true
        }
        for (i in 0 until maxTouchRipples) {
            if (touchRipples[i].active) return true
        }
        return false
    }

    fun onTouchDown(xPx: Float, yPx: Float) {
        val cfg = configRef.get()
        if (cfg.particlePreset == ParticlePreset.OFF || !cfg.touchFeedbackEnabled) return
        val w = lastSurfaceW.coerceAtLeast(1)
        val h = lastSurfaceH.coerceAtLeast(1)
        val density = (w / 1080f).coerceIn(0.65f, 2.5f)
        val nx = (xPx / w).coerceIn(0f, 1f)
        val ny = (yPx / h).coerceIn(0f, 1f)
        touchActive = true
        touchXNorm = nx
        touchYNorm = ny
        touchVxNorm = 0f
        touchVyNorm = 0f
        touchMoveAccumPx = 0f
        touchDownBurstPending = true

        val mode = cfg.touchFeedbackMode
        if (mode == ParticleTouchMode.RIPPLE || mode == ParticleTouchMode.SCATTER || mode == ParticleTouchMode.ALL) {
            val r = touchRipples[touchRippleCursor]
            touchRippleCursor = (touchRippleCursor + 1) % maxTouchRipples
            r.active = true
            r.xNorm = nx
            r.yNorm = ny
            r.age = 0f
            r.maxAge = 0.48f
            r.maxRadiusPx = cfg.touchRadiusDp.coerceIn(60f, 220f) * density * 1.15f
        }
        if (mode == ParticleTouchMode.TRAIL || mode == ParticleTouchMode.ALL) {
            spawnTouchSparkBurst(nx, ny, 0f, 0f, count = 12, strength = cfg.touchFeedbackStrength)
        }
    }

    fun onTouchMove(xPx: Float, yPx: Float, dxPx: Float, dyPx: Float) {
        val cfg = configRef.get()
        if (cfg.particlePreset == ParticlePreset.OFF || !cfg.touchFeedbackEnabled) return
        val w = lastSurfaceW.coerceAtLeast(1)
        val h = lastSurfaceH.coerceAtLeast(1)
        val nx = (xPx / w).coerceIn(0f, 1f)
        val ny = (yPx / h).coerceIn(0f, 1f)
        touchActive = true
        touchXNorm = nx
        touchYNorm = ny
        touchVxNorm = (touchVxNorm * 0.45f + (dxPx / w) * 38f).coerceIn(-6f, 6f)
        touchVyNorm = (touchVyNorm * 0.45f + (dyPx / h) * 38f).coerceIn(-6f, 6f)

        val mode = cfg.touchFeedbackMode
        val moveDist = kotlin.math.hypot(dxPx, dyPx)
        touchMoveAccumPx += moveDist
        if ((mode == ParticleTouchMode.TRAIL || mode == ParticleTouchMode.ALL) && touchMoveAccumPx >= 12f) {
            touchMoveAccumPx = 0f
            spawnTouchSparkBurst(
                nx = nx,
                ny = ny,
                vxBase = (dxPx / w) * 9.5f,
                vyBase = (dyPx / h) * 9.5f,
                count = if (mode == ParticleTouchMode.ALL) 4 else 5,
                strength = cfg.touchFeedbackStrength
            )
        } else if (mode == ParticleTouchMode.RIPPLE && touchMoveAccumPx >= 110f) {
            touchMoveAccumPx = 0f
            val density = (w / 1080f).coerceIn(0.65f, 2.5f)
            val r = touchRipples[touchRippleCursor]
            touchRippleCursor = (touchRippleCursor + 1) % maxTouchRipples
            r.active = true
            r.xNorm = nx
            r.yNorm = ny
            r.age = 0f
            r.maxAge = 0.42f
            r.maxRadiusPx = cfg.touchRadiusDp.coerceIn(60f, 220f) * density * 0.9f
        }
    }

    fun onTouchUp() {
        touchActive = false
        touchVxNorm *= 0.4f
        touchVyNorm *= 0.4f
    }

    private fun spawnTouchSparkBurst(
        nx: Float,
        ny: Float,
        vxBase: Float,
        vyBase: Float,
        count: Int,
        strength: Float
    ) {
        val sScale = strength.coerceIn(0.3f, 2.0f)
        for (i in 0 until count) {
            val sp = touchSparks[touchSparkCursor]
            touchSparkCursor = (touchSparkCursor + 1) % maxTouchSparks
            val ang = Random.nextFloat() * 6.28318f
            val spd = (0.14f + Random.nextFloat() * 0.28f) * sScale
            sp.active = true
            sp.xNorm = (nx + (Random.nextFloat() - 0.5f) * 0.022f).coerceIn(0f, 1f)
            sp.yNorm = (ny + (Random.nextFloat() - 0.5f) * 0.015f).coerceIn(0f, 1f)
            sp.vx = vxBase + cos(ang) * spd
            sp.vy = vyBase + sin(ang) * spd - 0.05f
            sp.age = 0f
            sp.maxLife = 0.65f + Random.nextFloat() * 0.50f
            sp.radius = 6.5f + Random.nextFloat() * 7.5f
            sp.angle = Random.nextFloat() * 360f
            sp.spin = (Random.nextFloat() - 0.5f) * 320f
            sp.variant = Random.nextInt(2)
        }
    }

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        bgBitmap: Bitmap? = null,
        bgMatrix: Matrix? = null,
        prevBgBitmap: Bitmap? = null,
        prevBgMatrix: Matrix? = null,
        transitionProgress: Float = 1f
    ) {
        val cfg = configRef.get()
        val glassCfg = glassConfigRef.get()
        val particlesActive = cfg.particlePreset != ParticlePreset.OFF && cfg.particleCount > 0
        val unlockAlpha = currentGlassAlpha()
        val shelfActive = glassCfg.enabled && !glassWaitingForUnlock
        val dockInnerMode = cfg.containerMode == ParticleContainerMode.DOCK_INNER && !glassWaitingForUnlock
        if (!particlesActive && !(shelfActive && glassCfg.showBox)) return
        if (width <= 0 || height <= 0) return
        lastSurfaceW = width
        lastSurfaceH = height

        if (particlesActive) {
            ensureSpritesForPreset(cfg.particlePreset)
        }

        val count = if (particlesActive) cfg.particleCount.coerceIn(0, maxFalling) else 0
        val density = (width / 1080f).coerceIn(0.65f, 2.5f)
        val sizeScale = cfg.particleSizeScale.coerceIn(0.4f, 2.4f)
        val stackHeightPx = cfg.maxStackHeightRatio.coerceIn(0.01f, 0.20f) * height
        val cornerR = cfg.stackCornerRadiusDp.coerceIn(0f, 48f) * density * 2.5f

        var shelfCornerPx = 0f
        var shelfPileH = 0f
        if (shelfActive || dockInnerMode) {
            val sw = width * glassCfg.widthRatio.coerceIn(0.70f, 1f)
            val sh = height * glassCfg.heightRatio.coerceIn(0.06f, 0.20f)
            val cx = (width * glassCfg.centerXRatio.coerceIn(0.35f, 0.65f))
                .coerceIn(sw * 0.5f, width - sw * 0.5f)
            val bottom = (height * (1f - glassCfg.bottomMarginRatio.coerceIn(0.01f, 0.25f)))
                .coerceIn(sh, height.toFloat())
            shelfRect.set(cx - sw * 0.5f, bottom - sh, cx + sw * 0.5f, bottom)
            shelfCornerPx = min(
                glassCfg.cornerRadiusDp.coerceIn(0f, 120f) * density * 2.4f,
                min(shelfRect.width(), shelfRect.height()) * 0.5f
            )
            val maxShelfPile = min(shelfRect.height() * 0.52f, 64f * density)
            shelfPileH = if (cfg.stackStyle == ParticleStackStyle.NONE) {
                0f
            } else {
                (stackHeightPx * 0.38f).coerceIn(10f * density, maxShelfPile)
            }
        }

        if (!initialized || lastPhysicsPreset != cfg.particlePreset || lastContainerMode != cfg.containerMode) {
            lastPhysicsPreset = cfg.particlePreset
            lastContainerMode = cfg.containerMode
            initParticles()
            initialized = true
            lastFrameNs = SystemClock.elapsedRealtimeNanos()
        }

        val nowNs = SystemClock.elapsedRealtimeNanos()
        val dt = ((nowNs - lastFrameNs).coerceIn(1_000_000L, 45_000_000L)) / 1_000_000_000f
        lastFrameNs = nowNs
        animTimeSec = (animTimeSec + dt) % 628.3185f

        if (glassSwipeBloom > 0f) {
            glassSwipeBloom = (glassSwipeBloom - dt * 2.1f).coerceAtLeast(0f)
            if (glassSwipeBloom <= 0.01f) glassSwipeBloom = 0f
        }

        if (particlesActive) {
            stepPhysics(dt, cfg, count, width, height, stackHeightPx, cornerR, shelfActive, shelfCornerPx, shelfPileH, density, dockInnerMode)
        }

        // 1. Draw bottom pile ONLY when Dock is NOT enabled and not in DOCK_INNER mode
        if (!glassCfg.enabled && !dockInnerMode && particlesActive &&
            (cfg.stackStyle == ParticleStackStyle.NATURAL_PILE || cfg.stackStyle == ParticleStackStyle.EDGE_GLOW)
        ) {
            val pileBmp = ensurePileBitmap(width, height, cfg, stackHeightPx, cornerR)
            if (pileBmp != null && !pileBmp.isRecycled) {
                canvas.drawBitmap(pileBmp, 0f, cachedPileTopY, pileBitmapPaint)
            }
        }

        // 1b. Draw Apple iOS 26 Liquid Glass box (synced with wallpaper transition) + corner-hugging snowbank
        if (shelfActive) {
            if (glassCfg.showBox) {
                val drewShader = drawLiquidGlassWithRuntimeShader(
                    canvas = canvas,
                    rect = shelfRect,
                    cornerPx = shelfCornerPx,
                    density = density,
                    glassCfg = glassCfg,
                    unlockAlpha = unlockAlpha,
                    bgBitmap = bgBitmap,
                    bgMatrix = bgMatrix,
                    prevBgBitmap = prevBgBitmap,
                    prevBgMatrix = prevBgMatrix,
                    transitionProgress = transitionProgress
                )
                if (!drewShader) {
                    val glassBmp = ensureLiquidGlassBitmap(
                        boxW = shelfRect.width().toInt().coerceAtLeast(16),
                        boxH = shelfRect.height().toInt().coerceAtLeast(16),
                        cornerPx = shelfCornerPx,
                        density = density
                    )
                    if (glassBmp != null && !glassBmp.isRecycled) {
                        pileBitmapPaint.alpha = (unlockAlpha * 255f).toInt().coerceIn(0, 255)
                        canvas.drawBitmap(
                            glassBmp,
                            shelfRect.left - cachedGlassPadPx,
                            shelfRect.top - cachedGlassPadPx,
                            pileBitmapPaint
                        )
                        pileBitmapPaint.alpha = 255
                    }
                }
            }
            if (!dockInnerMode && particlesActive &&
                (cfg.stackStyle == ParticleStackStyle.NATURAL_PILE || cfg.stackStyle == ParticleStackStyle.EDGE_GLOW)
            ) {
                val shelfBmp = ensureShelfPileBitmap(
                    shelfW = shelfRect.width().toInt().coerceAtLeast(16),
                    pileH = shelfPileH,
                    cornerPx = shelfCornerPx,
                    preset = cfg.particlePreset,
                    density = density,
                    convex = cfg.stackCornerConvex,
                    dockInnerMode = false,
                    shelfHeightPx = shelfRect.height()
                )
                if (shelfBmp != null && !shelfBmp.isRecycled) {
                    val pileAlpha = currentShelfPileAlpha()
                    if (pileAlpha > 0.01f) {
                        pileBitmapPaint.alpha = (pileAlpha * 255f).toInt().coerceIn(0, 255)
                        canvas.drawBitmap(
                            shelfBmp,
                            shelfRect.left,
                            shelfRect.top - shelfBmp.height + 1.5f * density,
                            pileBitmapPaint
                        )
                        pileBitmapPaint.alpha = 255
                        drawShelfPileDynamicMotion(
                            canvas = canvas,
                            rect = shelfRect,
                            cornerPx = shelfCornerPx,
                            pileH = shelfPileH,
                            preset = cfg.particlePreset,
                            style = cfg.stackStyle,
                            density = density,
                            convex = cfg.stackCornerConvex,
                            dockInnerMode = false,
                            alphaScale = pileAlpha
                        )
                    }
                }
            }
        }

        if (!particlesActive) return

        val dockClipSave = if (dockInnerMode) {
            val saved = canvas.save()
            dockClipPath.reset()
            dockClipPath.addRoundRect(shelfRect, shelfCornerPx, shelfCornerPx, Path.Direction.CW)
            canvas.clipPath(dockClipPath)
            if (cfg.stackStyle == ParticleStackStyle.NATURAL_PILE || cfg.stackStyle == ParticleStackStyle.EDGE_GLOW) {
                val innerPileH = min(shelfRect.height() * 0.40f, max(8f * density, shelfPileH * 1.15f))
                val innerBmp = ensureShelfPileBitmap(
                    shelfW = shelfRect.width().toInt().coerceAtLeast(16),
                    pileH = innerPileH,
                    cornerPx = shelfCornerPx,
                    preset = cfg.particlePreset,
                    density = density,
                    convex = cfg.stackCornerConvex,
                    dockInnerMode = true,
                    shelfHeightPx = shelfRect.height()
                )
                if (innerBmp != null && !innerBmp.isRecycled) {
                    val pileAlpha = currentShelfPileAlpha()
                    if (pileAlpha > 0.01f) {
                        val isLiquid = cfg.particlePreset == ParticlePreset.KOI_POND ||
                            cfg.particlePreset == ParticlePreset.JELLYFISH ||
                            cfg.particlePreset == ParticlePreset.BUBBLE
                        val sloshDeg = if (isLiquid && cfg.gravityWindEnabled) {
                            (tiltWindX * 3.2f).coerceIn(-3.8f, 3.8f)
                        } else {
                            0f
                        }
                        if (kotlin.math.abs(sloshDeg) > 0.05f) {
                            canvas.save()
                            canvas.rotate(sloshDeg, shelfRect.centerX(), shelfRect.bottom - innerBmp.height * 0.45f)
                        }
                        pileBitmapPaint.alpha = (pileAlpha * 255f).toInt().coerceIn(0, 255)
                        canvas.drawBitmap(
                            innerBmp,
                            shelfRect.left,
                            shelfRect.bottom - innerBmp.height,
                            pileBitmapPaint
                        )
                        pileBitmapPaint.alpha = 255
                        drawShelfPileDynamicMotion(
                            canvas = canvas,
                            rect = shelfRect,
                            cornerPx = shelfCornerPx,
                            pileH = innerPileH,
                            preset = cfg.particlePreset,
                            style = cfg.stackStyle,
                            density = density,
                            convex = cfg.stackCornerConvex,
                            dockInnerMode = true,
                            alphaScale = pileAlpha
                        )
                        if (kotlin.math.abs(sloshDeg) > 0.05f) {
                            canvas.restore()
                        }
                    }
                }
            }
            saved
        } else {
            -1
        }

        try {
        // 2. Draw settled particles & landing pulse feedback
        if (cfg.stackStyle != ParticleStackStyle.NONE) {
            for (i in 0 until maxSettled) {
                val s = settled[i]
                if (!s.active) continue
                if (s.yFrac < 0f && !shelfActive && !dockInnerMode) continue
                val px = s.x * width
                val ridgeY = if (dockInnerMode) {
                    computeInnerDockSurfaceY(px, shelfRect, shelfCornerPx, shelfPileH, cfg.stackStyle, density, cfg.stackCornerConvex)
                } else if (shelfActive && px in shelfRect.left..shelfRect.right && s.yFrac < 0f) {
                    computeShelfSurfaceY(px, shelfRect, shelfCornerPx, shelfPileH, cfg.stackStyle, density, cfg.stackCornerConvex)
                } else {
                    computeTopAndBottomY(
                        normX = s.x,
                        width = width,
                        height = height,
                        stackHeightPx = stackHeightPx,
                        cornerR = cornerR,
                        convex = cfg.stackCornerConvex,
                        style = cfg.stackStyle,
                        density = density
                    ).first
                }
                val r = s.radius * sizeScale * density
                val py = if (dockInnerMode) {
                    val bottomBound = shelfRect.bottom - r * 0.12f
                    if (s.yFrac < 0f) {
                        (ridgeY + 2.5f * density).coerceAtMost(bottomBound)
                    } else {
                        (ridgeY + (bottomBound - ridgeY) * (s.yFrac * 0.55f)).coerceIn(ridgeY, bottomBound)
                    }
                } else if (s.yFrac < 0f) {
                    (ridgeY + 2.5f * density).coerceAtMost(shelfRect.top + 1.5f * density)
                } else {
                    (ridgeY + (height - ridgeY) * s.yFrac).coerceIn(ridgeY, height - r * 0.15f)
                }
                val lifeT = (s.age / s.maxLife.coerceAtLeast(0.4f)).coerceIn(0f, 1f)
                val fadeT = if (lifeT < 0.20f) 1f else {
                    val f = ((lifeT - 0.20f) / 0.80f).coerceIn(0f, 1f)
                    (1f - f) * (1f - f)
                }
                val alphaInt = (s.alpha * fadeT * 255f).toInt().coerceIn(0, 255)
                if (alphaInt <= 2) continue
                val bmp = (if (s.variant == 0) spriteA else (spriteB ?: spriteA)) ?: continue
                drawSprite(canvas, bmp, px, py, r, s.angle, 1f, alphaInt)
            }
        }

        // Landing pulses (subtle, preset-tailored; distinguishes pile vs inner-dock vs outer-dock)
        val pulseBmp = spriteA
        for (i in 0 until maxPulses) {
            val lp = pulses[i]
            if (!lp.active) continue
            val t = (lp.age / lp.maxAge).coerceIn(0f, 1f)
            val ease = 1f - (1f - t) * (1f - t)
            val fade = (1f - t) * (1f - t)
            val curR = lp.radius * (0.45f + ease * 0.85f)
            val rCol = Color.red(lp.color)
            val gCol = Color.green(lp.color)
            val bCol = Color.blue(lp.color)
            if (lp.isPileHit) {
                // Soft, absorbent pile cushion glow only (no sprite flash over settled particle)
                val glowA = (fade * 48f).toInt().coerceIn(0, 255)
                if (glowA > 2) {
                    dynamicGlowPaint.color = Color.argb(glowA, rCol, gCol, bCol)
                    dynamicOvalRect.set(lp.xPx - curR * 1.25f, lp.yPx - curR * 0.45f, lp.xPx + curR * 1.25f, lp.yPx + curR * 0.45f)
                    canvas.drawOval(dynamicOvalRect, dynamicGlowPaint)
                }
            } else {
                // Dock glass border hit: outer Dock slightly crisper than inner Dock, all restrained
                val edgeScale = if (lp.isDockInner) 0.82f else 1.0f
                val glowA = (fade * 120f * edgeScale).toInt().coerceIn(0, 255)
                if (glowA > 2) {
                    dynamicGlowPaint.color = Color.argb(glowA, rCol, gCol, bCol)
                    canvas.drawCircle(lp.xPx, lp.yPx, curR * 0.90f, dynamicGlowPaint)
                }
                when (lp.pulseKind) {
                    1 -> {
                        // Delicate glass contact ring (bubbles / outer glass glint)
                        val ringA = (fade * 135f * edgeScale).toInt().coerceIn(0, 255)
                        if (ringA > 2) {
                            pulseRingPaint.strokeWidth = (1.25f * (1f - t * 0.4f)) * density
                            pulseRingPaint.color = Color.argb(ringA, rCol, gCol, bCol)
                            canvas.drawCircle(lp.xPx, lp.yPx, curR, pulseRingPaint)
                        }
                    }
                    3 -> {
                        // Water / soft oval shimmer (koi, jellyfish, petal)
                        val ringA = (fade * 115f * edgeScale).toInt().coerceIn(0, 255)
                        if (ringA > 2) {
                            pulseRingPaint.strokeWidth = 1.15f * density
                            pulseRingPaint.color = Color.argb(ringA, rCol, gCol, bCol)
                            dynamicOvalRect.set(lp.xPx - curR * 1.25f, lp.yPx - curR * 0.44f, lp.xPx + curR * 1.25f, lp.yPx + curR * 0.44f)
                            canvas.drawOval(dynamicOvalRect, pulseRingPaint)
                        }
                        if (pulseBmp != null) {
                            val sprA = (fade * 85f * edgeScale).toInt().coerceIn(0, 255)
                            if (sprA > 2) drawSprite(canvas, pulseBmp, lp.xPx, lp.yPx, curR * 0.62f, t * 20f, 0.78f, sprA)
                        }
                    }
                    else -> {
                        // Soft sprite glint (snow, dust, spark, firefly, butterfly — no hard ring)
                        if (pulseBmp != null) {
                            val sprA = (fade * 105f * edgeScale).toInt().coerceIn(0, 255)
                            if (sprA > 2) drawSprite(canvas, pulseBmp, lp.xPx, lp.yPx, curR * 0.72f, t * 20f, 0.85f, sprA)
                        }
                    }
                }
            }
        }

        // 3. Draw falling particles
        val touchGlowActive = cfg.touchFeedbackEnabled && touchActive
        val touchGlowRadPx = cfg.touchRadiusDp.coerceIn(60f, 220f) * density
        val touchGlowX = touchXNorm * width
        val touchGlowY = touchYNorm * height
        for (i in 0 until count) {
            val p = falling[i]
            val px = p.x * width
            val py = p.y * height
            var boostScale = 1f
            var boostAlpha = 0f
            if (touchGlowActive) {
                val dTouch = kotlin.math.hypot(px - touchGlowX, py - touchGlowY)
                if (dTouch < touchGlowRadPx) {
                    val f = 1f - dTouch / touchGlowRadPx
                    boostScale = 1f + 0.28f * f * cfg.touchFeedbackStrength.coerceAtMost(1.5f)
                    boostAlpha = 0.35f * f
                }
            }
            val isFloatingScene = cfg.particlePreset == ParticlePreset.FIREFLY ||
                cfg.particlePreset == ParticlePreset.KOI_POND ||
                cfg.particlePreset == ParticlePreset.BUBBLE ||
                cfg.particlePreset == ParticlePreset.AURORA_STAR ||
                cfg.particlePreset == ParticlePreset.BUTTERFLY ||
                cfg.particlePreset == ParticlePreset.JELLYFISH
            val sceneLifeAlpha = if (isFloatingScene) {
                val lifeFrac = (p.lifeAge / p.lifeMax.coerceAtLeast(0.5f)).coerceIn(0f, 1f)
                val enterFade = (lifeFrac / 0.16f).coerceIn(0f, 1f)
                val ageOut = (1f - ((lifeFrac - 0.65f) / 0.35f).coerceIn(0f, 1f))
                val spreadMax = cfg.sceneSpreadRatio.coerceIn(0.05f, 1.0f)
                val distFrac = (kotlin.math.abs(p.spawnY - p.y) / spreadMax).coerceIn(0f, 1f)
                val distOut = (1f - distFrac * distFrac).coerceIn(0f, 1f)
                val fade = if (cfg.particlePreset == ParticlePreset.BUBBLE) {
                    enterFade * min(ageOut, distOut)
                } else {
                    enterFade * ageOut
                }
                fade.coerceIn(0f, 1f)
            } else {
                1f
            }
            val shrinkScale = if (cfg.particlePreset == ParticlePreset.BUTTERFLY) {
                0.38f + 0.62f * sceneLifeAlpha
            } else {
                1f
            }
            val r = p.baseRadius * (0.45f + p.z * 0.85f) * sizeScale * density * boostScale * shrinkScale
            val topFade = if (isFloatingScene) {
                1f
            } else if (dockInnerMode) {
                val dockTopNorm = (shelfRect.top / height.toFloat()).coerceIn(0f, 0.98f)
                ((p.y - dockTopNorm) / 0.018f).coerceIn(0f, 1f)
            } else {
                (p.y / 0.06f).coerceIn(0f, 1f)
            }
            val bottomFade = if ((cfg.stackStyle == ParticleStackStyle.NONE || isFloatingScene) && p.y > 0.94f) {
                (1f - (p.y - 0.94f) / 0.08f).coerceIn(0f, 1f)
            } else {
                1f
            }
            val sparkFlicker = when (cfg.particlePreset) {
                ParticlePreset.SPARK -> 0.78f + 0.22f * sin(p.flipPhase * 2.5f)
                ParticlePreset.FIREFLY -> 0.28f + 0.72f * (0.5f + 0.5f * sin(p.flipPhase * 1.4f))
                ParticlePreset.AURORA_STAR -> 0.40f + 0.60f * (0.5f + 0.5f * sin(p.flipPhase * 1.8f))
                else -> 1f
            }
            val alphaInt = ((p.alpha + boostAlpha).coerceAtMost(1f) * topFade * bottomFade * sceneLifeAlpha * sparkFlicker * 255f).toInt().coerceIn(0, 255)
            if (alphaInt <= 2) continue
            val bmp = if (cfg.particlePreset == ParticlePreset.BUTTERFLY && butterflySprites.isNotEmpty()) {
                val bIdx = ((p.landDepthFrac * 100f).toInt() + p.variant).mod(butterflySprites.size)
                butterflySprites[bIdx] ?: spriteA
            } else {
                if (p.variant == 0) spriteA else (spriteB ?: spriteA)
            } ?: continue
            val scaleX = when (cfg.particlePreset) {
                ParticlePreset.BUTTERFLY -> 0.36f + 0.64f * abs(cos(p.flipPhase * 2.4f))
                else -> 1f
            }
            val scaleY = when (cfg.particlePreset) {
                ParticlePreset.PETAL -> 0.52f + 0.48f * abs(cos(p.flipPhase))
                ParticlePreset.KOI_POND -> {
                    val baseS = 0.92f + 0.08f * sin(p.flipPhase * 3.0f)
                    if (kotlin.math.abs(p.angle) > 90f) -baseS else baseS
                }
                ParticlePreset.JELLYFISH -> 0.85f + 0.15f * sin(p.phase * 2.0f)
                ParticlePreset.SPARK -> 1.35f
                else -> 1f
            }
            drawSprite(canvas, bmp, px, py, r, p.angle, scaleY, alphaInt, scaleX = scaleX)
        }

        // 4. Draw touch shockwave ripples, fingertip halo & micro-dust trail sparks
        if (cfg.touchFeedbackEnabled) {
            val rippleColor = when (cfg.particlePreset) {
                ParticlePreset.PETAL -> Color.rgb(255, 200, 222)
                ParticlePreset.SPARK -> Color.rgb(255, 220, 145)
                ParticlePreset.SNOW -> Color.rgb(215, 240, 255)
                ParticlePreset.DUST -> Color.rgb(255, 248, 220)
                ParticlePreset.FIREFLY -> Color.rgb(185, 255, 130)
                ParticlePreset.KOI_POND -> Color.rgb(130, 235, 248)
                ParticlePreset.BUBBLE -> Color.rgb(215, 248, 255)
                ParticlePreset.AURORA_STAR -> Color.rgb(185, 200, 255)
                ParticlePreset.BUTTERFLY -> Color.rgb(255, 205, 235)
                ParticlePreset.JELLYFISH -> Color.rgb(120, 240, 255)
                ParticlePreset.OFF -> Color.WHITE
            }
            if (touchActive && spriteA != null) {
                val haloR = (cfg.touchRadiusDp.coerceIn(60f, 220f) * 0.42f * density)
                drawSprite(canvas, spriteA!!, touchGlowX, touchGlowY, haloR, 0f, 1f, 55)
            }
            for (i in 0 until maxTouchRipples) {
                val r = touchRipples[i]
                if (!r.active) continue
                val t = (r.age / r.maxAge).coerceIn(0f, 1f)
                val easeOut = 1f - (1f - t) * (1f - t)
                val curRad = (10f * density) + r.maxRadiusPx * easeOut
                val alpha = ((1f - t) * (1f - t) * 210f).toInt().coerceIn(0, 255)
                if (alpha > 2) {
                    val cx = r.xNorm * width
                    val cy = r.yNorm * height
                    val sw = (4.0f * (1f - t * 0.55f) * density).coerceAtLeast(1.2f)
                    touchRipplePaint.color = rippleColor
                    touchRipplePaint.alpha = (alpha * 0.35f).toInt()
                    touchRipplePaint.strokeWidth = sw * 2.5f
                    canvas.drawCircle(cx, cy, curRad, touchRipplePaint)
                    touchRipplePaint.alpha = alpha
                    touchRipplePaint.strokeWidth = sw
                    canvas.drawCircle(cx, cy, curRad, touchRipplePaint)
                }
            }
        }
        for (i in 0 until maxTouchSparks) {
            val sp = touchSparks[i]
            if (!sp.active) continue
            val t = (sp.age / sp.maxLife).coerceIn(0f, 1f)
            val alphaInt = ((1f - t) * 235f).toInt().coerceIn(0, 255)
            if (alphaInt <= 2) continue
            val bmp = (if (sp.variant == 0) spriteA else (spriteB ?: spriteA)) ?: continue
            val rad = sp.radius * sizeScale * density * (1f - t * 0.35f)
            drawSprite(canvas, bmp, sp.xNorm * width, sp.yNorm * height, rad, sp.angle, 1f, alphaInt)
        }

        } finally {
            if (dockClipSave >= 0) {
                canvas.restoreToCount(dockClipSave)
            }
        }

        // 5. Draw live Scene Origin Line & Density-Gradient Diffusion Box while dragging sliders
        if (sceneGuidePreview && particlesActive) {
            val isScene = cfg.particlePreset == ParticlePreset.FIREFLY ||
                cfg.particlePreset == ParticlePreset.KOI_POND ||
                cfg.particlePreset == ParticlePreset.BUBBLE ||
                cfg.particlePreset == ParticlePreset.AURORA_STAR ||
                cfg.particlePreset == ParticlePreset.BUTTERFLY ||
                cfg.particlePreset == ParticlePreset.JELLYFISH
            if (isScene) {
                val originNorm = (1f - cfg.sceneOriginBottomRatio.coerceIn(0f, 0.80f)).coerceIn(0.15f, 1.0f)
                val spreadNorm = cfg.sceneSpreadRatio.coerceIn(0.05f, 1.0f)
                val originYPx = originNorm * height
                val topYPx = ((originNorm - spreadNorm) * height).coerceAtLeast(0f)
                val themeColor = when (cfg.particlePreset) {
                    ParticlePreset.FIREFLY -> Color.rgb(145, 255, 110)
                    ParticlePreset.KOI_POND -> Color.rgb(88, 225, 245)
                    ParticlePreset.BUBBLE -> Color.rgb(165, 238, 255)
                    ParticlePreset.AURORA_STAR -> Color.rgb(165, 185, 255)
                    ParticlePreset.BUTTERFLY -> Color.rgb(255, 165, 215)
                    ParticlePreset.JELLYFISH -> Color.rgb(110, 230, 255)
                    else -> Color.WHITE
                }
                val rC = Color.red(themeColor)
                val gC = Color.green(themeColor)
                val bC = Color.blue(themeColor)

                val boxMargin = 14f * density
                val boxLeft = boxMargin
                val boxRight = width - boxMargin
                if (originYPx > topYPx + 4f) {
                    guideFillPaint.shader = LinearGradient(
                        0f, originYPx, 0f, topYPx,
                        intArrayOf(
                            Color.argb(115, rC, gC, bC),
                            Color.argb(52, rC, gC, bC),
                            Color.argb(12, rC, gC, bC)
                        ),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRoundRect(boxLeft, topYPx, boxRight, originYPx, 12f * density, 12f * density, guideFillPaint)
                    guideFillPaint.shader = null

                    guideLinePaint.color = Color.argb(165, rC, gC, bC)
                    guideLinePaint.strokeWidth = 1.6f * density
                    canvas.drawRoundRect(boxLeft, topYPx, boxRight, originYPx, 12f * density, 12f * density, guideLinePaint)
                }

                guideLinePaint.color = Color.argb(245, rC, gC, bC)
                guideLinePaint.strokeWidth = 3.2f * density
                canvas.drawLine(boxLeft, originYPx, boxRight, originYPx, guideLinePaint)

                guideTextPaint.textSize = 12f * density * 2.2f
                val originLabel = "起始线 · 距底 ${(cfg.sceneOriginBottomRatio * 100f).toInt()}%（最密集）"
                val spreadLabel = "扩散边界 · ${(cfg.sceneSpreadRatio * 100f).toInt()}%（越远越稀疏）"
                val padH = 10f * density
                val oW = guideTextPaint.measureText(originLabel)
                val oTop = (originYPx - 34f * density).coerceIn(8f * density, height - 38f * density)
                canvas.drawRoundRect(boxLeft + 8f * density, oTop, boxLeft + 8f * density + oW + padH * 2, oTop + 26f * density, 8f * density, 8f * density, guideTextBgPaint)
                canvas.drawText(originLabel, boxLeft + 8f * density + padH, oTop + 18f * density, guideTextPaint)

                val sW = guideTextPaint.measureText(spreadLabel)
                val sTop = (topYPx + 8f * density).coerceIn(8f * density, (oTop - 32f * density).coerceAtLeast(8f * density))
                canvas.drawRoundRect(boxLeft + 8f * density, sTop, boxLeft + 8f * density + sW + padH * 2, sTop + 26f * density, 8f * density, 8f * density, guideTextBgPaint)
                canvas.drawText(spreadLabel, boxLeft + 8f * density + padH, sTop + 18f * density, guideTextPaint)
            }
        }
    }

    /**
     * Computes the subtle natural snow ridge (topY) and corner-aware bottomY at normalized x (0..1).
     * Top surface has gentle 3..6dp ripples (never giant mountains).
     * - Convex (正圆角): bottom stays at height, top curves smoothly down into a rounded snow cap.
     * - Concave (反圆角): matches the screenshot crescent hugging a rounded bottom bar.
     */
    private fun computeTopAndBottomY(
        normX: Float,
        width: Int,
        height: Int,
        stackHeightPx: Float,
        cornerR: Float,
        convex: Boolean,
        style: ParticleStackStyle,
        density: Float
    ): Pair<Float, Float> {
        if (style == ParticleStackStyle.NONE) return height.toFloat() to height.toFloat()

        // Subtle, natural micro-ripples (max ~5dp)
        val rippleAmp = min(5.5f * density, stackHeightPx * 0.18f)
        val ripple = (
            0.50f * sin(normX * (5.2f * PI.toFloat()) + 0.4f) +
                0.32f * cos(normX * (11.7f * PI.toFloat()) + 1.3f) +
                0.18f * sin(normX * (23.3f * PI.toFloat()) + 2.6f)
            ) * rippleAmp

        val baseH = when (style) {
            ParticleStackStyle.NATURAL_PILE -> max(4f, stackHeightPx + ripple)
            ParticleStackStyle.EDGE_GLOW -> stackHeightPx * 0.85f
            ParticleStackStyle.FLAT_SCATTER -> stackHeightPx * 0.35f
            ParticleStackStyle.NONE -> 0f
        }
        val rawRidgeY = (height - baseH).coerceAtLeast(height * 0.72f)

        if (cornerR <= 1f || style != ParticleStackStyle.NATURAL_PILE) {
            return rawRidgeY to height.toFloat()
        }

        val xPx = normX * width
        val dx = when {
            xPx < cornerR -> cornerR - xPx
            xPx > width - cornerR -> xPx - (width - cornerR)
            else -> 0f
        }
        if (dx <= 0f) return rawRidgeY to height.toFloat()

        val u = (dx / cornerR).coerceIn(0f, 1f)
        val arc = cornerR * (1f - sqrt(max(0f, 1f - u * u)))

        return if (convex) {
            // 正圆角（外凸雪帽）：顶缘沿圆角平滑下收贴底，底部100%实心
            val drop = min(baseH, arc * 0.95f)
            val topY = (rawRidgeY + drop).coerceAtMost(height.toFloat())
            topY to height.toFloat()
        } else {
            // 反圆角（内凹碗形）：顶缘沿圆角向上弧起，形成内凹曲线，底部100%实心
            val rise = arc * 0.65f
            val topY = (rawRidgeY - rise).coerceAtLeast(height * 0.65f)
            topY to height.toFloat()
        }
    }

    private fun ensurePileBitmap(
        width: Int,
        height: Int,
        cfg: ParallaxEffectConfig,
        stackHeightPx: Float,
        cornerR: Float
    ): Bitmap? {
        val key = "${width}x${height}|${cfg.particlePreset.name}|${cfg.stackStyle.name}|" +
            "${(stackHeightPx).toInt()}|${cornerR.toInt()}|${cfg.stackCornerConvex}"
        val existing = cachedPileBitmap
        if (existing != null && !existing.isRecycled && key == cachedPileKey) {
            return existing
        }
        // Do NOT synchronously recycle existing here so HWUI RenderThread never glitches during slider drag
        cachedPileKey = key

        val (crestColor, baseColor) = when (cfg.particlePreset) {
            ParticlePreset.SNOW -> Color.rgb(245, 250, 255) to Color.rgb(212, 226, 244)
            ParticlePreset.PETAL -> Color.rgb(255, 218, 232) to Color.rgb(242, 168, 198)
            ParticlePreset.DUST -> Color.rgb(255, 240, 200) to Color.rgb(235, 198, 132)
            ParticlePreset.SPARK -> Color.rgb(255, 190, 100) to Color.rgb(220, 108, 38)
            ParticlePreset.FIREFLY -> Color.rgb(92, 184, 96) to Color.rgb(30, 88, 44)
            ParticlePreset.KOI_POND -> Color.rgb(108, 208, 220) to Color.rgb(24, 86, 114)
            ParticlePreset.BUBBLE -> Color.rgb(210, 245, 255) to Color.rgb(148, 210, 240)
            ParticlePreset.AURORA_STAR -> Color.rgb(152, 178, 255) to Color.rgb(52, 38, 118)
            ParticlePreset.BUTTERFLY -> Color.rgb(104, 194, 102) to Color.rgb(38, 102, 52)
            ParticlePreset.JELLYFISH -> Color.rgb(96, 226, 245) to Color.rgb(20, 62, 126)
            ParticlePreset.OFF -> return null
        }

        val bins = 96
        var minTopY = height.toFloat()
        val topYs = FloatArray(bins)
        val botYs = FloatArray(bins)
        val density = (width / 1080f).coerceIn(0.65f, 2.5f)
        for (i in 0 until bins) {
            val normX = i.toFloat() / (bins - 1)
            val (ty, by) = computeTopAndBottomY(
                normX = normX,
                width = width,
                height = height,
                stackHeightPx = stackHeightPx,
                cornerR = cornerR,
                convex = cfg.stackCornerConvex,
                style = cfg.stackStyle,
                density = density
            )
            topYs[i] = ty
            botYs[i] = by
            if (ty < minTopY) minTopY = ty
        }

        val padTop = 10f
        val bmpTop = (minTopY - padTop).coerceAtLeast(0f)
        val bmpH = (height - bmpTop).toInt().coerceIn(8, height)
        cachedPileTopY = bmpTop

        val bmp = Bitmap.createBitmap(width, bmpH, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        if (cfg.stackStyle == ParticleStackStyle.EDGE_GLOW) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, bmpH.toFloat(),
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb(145, Color.red(crestColor), Color.green(crestColor), Color.blue(crestColor)),
                        Color.argb(245, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawRect(0f, 0f, width.toFloat(), bmpH.toFloat(), glowPaint)
            cachedPileBitmap = bmp
            return bmp
        }

        // NATURAL_PILE: solid opaque bottom with fluffy feathered crest & 3-stop natural shading
        val path = Path()
        for (i in 0 until bins) {
            val x = (i.toFloat() / (bins - 1)) * width
            val localY = (topYs[i] - bmpTop).coerceIn(0f, bmpH.toFloat())
            if (i == 0) path.moveTo(x, localY) else path.lineTo(x, localY)
        }
        for (i in (bins - 1) downTo 0) {
            val x = (i.toFloat() / (bins - 1)) * width
            val localBot = (botYs[i] - bmpTop).coerceIn(0f, bmpH.toFloat())
            path.lineTo(x, localBot)
        }
        path.close()

        val midColor = Color.rgb(
            (Color.red(crestColor) + Color.red(baseColor)) / 2,
            (Color.green(crestColor) + Color.green(baseColor)) / 2,
            (Color.blue(crestColor) + Color.blue(baseColor)) / 2
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, padTop, 0f, bmpH.toFloat(),
                intArrayOf(
                    Color.argb(255, Color.red(crestColor), Color.green(crestColor), Color.blue(crestColor)),
                    Color.argb(255, Color.red(midColor), Color.green(midColor), Color.blue(midColor)),
                    Color.argb(255, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                ),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawPath(path, paint)

        if (cfg.particlePreset == ParticlePreset.FIREFLY || cfg.particlePreset == ParticlePreset.BUTTERFLY) {
            val bladePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            for (b in 0 until 64) {
                val u = (b + 0.5f) / 64f
                val binIdx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                val x = u * width
                val baseY = (topYs[binIdx] - bmpTop).coerceIn(2f, bmpH.toFloat())
                val bh = (6f + (b % 5) * 2.8f) * density
                val lean = ((b % 3) - 1) * 4.5f * density
                bladePaint.color = if (b % 2 == 0) Color.argb(225, 118, 212, 112) else Color.argb(210, 74, 158, 78)
                bladePaint.strokeWidth = 2.0f * density
                c.drawLine(x, baseY + 2f * density, x + lean, (baseY - bh).coerceAtLeast(1f), bladePaint)
                if (cfg.particlePreset == ParticlePreset.BUTTERFLY && b % 4 == 1) {
                    val flPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = when (b % 3) {
                            0 -> Color.argb(235, 255, 185, 215)
                            1 -> Color.argb(235, 255, 232, 128)
                            else -> Color.argb(235, 255, 250, 245)
                        }
                    }
                    c.drawCircle(x + lean, (baseY - bh).coerceAtLeast(2f), 2.8f * density, flPaint)
                }
            }
        } else if (cfg.particlePreset == ParticlePreset.KOI_POND) {
            val foamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.2f * density
                color = Color.argb(140, 215, 250, 255)
            }
            for (wIdx in 0 until 24) {
                val u = (wIdx + 0.5f) / 24f
                val binIdx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                val x = u * width
                val y = (topYs[binIdx] - bmpTop + 4f * density).coerceIn(2f, bmpH.toFloat() - 2f)
                c.drawLine(x - 10f * density, y, x + 10f * density, y, foamPaint)
            }
        }

        // Subtle luminous rim highlight + soft fluffy puffs along the crest (baked once!)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f * density
            color = Color.argb(140, 255, 255, 255)
            maskFilter = BlurMaskFilter(2.5f * density, BlurMaskFilter.Blur.NORMAL)
        }
        val rimPath = Path()
        for (i in 0 until bins) {
            val x = (i.toFloat() / (bins - 1)) * width
            val localY = (topYs[i] - bmpTop + 1.5f).coerceIn(0f, bmpH.toFloat())
            if (i == 0) rimPath.moveTo(x, localY) else rimPath.lineTo(x, localY)
        }
        c.drawPath(rimPath, rimPaint)
        cachedPileBitmap = bmp
        return bmp
    }

    private fun computeShelfSurfaceY(
        xPx: Float,
        rect: android.graphics.RectF,
        cornerPx: Float,
        pileH: Float,
        style: ParticleStackStyle,
        density: Float,
        convex: Boolean = true
    ): Float {
        val inset = cornerPx.coerceIn(0f, rect.width() * 0.45f)
        val flatLeft = rect.left + inset
        val flatRight = rect.right - inset
        if (xPx < flatLeft && inset > 1f) {
            val dx = flatLeft - xPx
            val arcDy = sqrt((inset * inset - dx * dx).coerceAtLeast(0f))
            return (rect.top + inset) - arcDy
        }
        if (xPx > flatRight && inset > 1f) {
            val dx = xPx - flatRight
            val arcDy = sqrt((inset * inset - dx * dx).coerceAtLeast(0f))
            return (rect.top + inset) - arcDy
        }
        if (style != ParticleStackStyle.NATURAL_PILE && style != ParticleStackStyle.EDGE_GLOW) return rect.top

        val flatSpan = (rect.width() - inset * 2f).coerceAtLeast(1f)
        val u = ((xPx - flatLeft) / flatSpan).coerceIn(0f, 1f)
        val edgeDist = min(u, 1f - u)
        val rippleAmp = min(4.5f * density, pileH * 0.16f)
        val ripple = (0.5f * sin(u * 7.2f * PI.toFloat()) + 0.5f * cos(u * 16.4f * PI.toFloat())) * rippleAmp
        val localSnowH = if (convex) {
            val taper = (edgeDist / 0.14f).coerceIn(0f, 1f)
            max(0f, (pileH * 0.88f + ripple) * taper)
        } else {
            val edgeFactor = ((0.24f - edgeDist) / 0.24f).coerceIn(0f, 1f)
            val curve = 0.42f + 0.58f * edgeFactor * edgeFactor
            max(0f, pileH * curve + ripple * 0.65f)
        }
        return rect.top - localSnowH
    }

    private fun computeInnerDockSurfaceY(
        xPx: Float,
        rect: android.graphics.RectF,
        cornerPx: Float,
        pileH: Float,
        style: ParticleStackStyle,
        density: Float,
        convex: Boolean
    ): Float {
        if (style == ParticleStackStyle.NONE) return rect.bottom
        val basePileH = min(rect.height() * 0.40f, max(8f * density, pileH * 1.15f))
        val targetPileH = if (!convex) {
            max(basePileH, min(rect.height() * 0.78f, basePileH + cornerPx * 0.55f))
        } else {
            basePileH
        }
        val hInt = targetPileH.coerceIn(8f, 320f)
        val flatSpan = rect.width().coerceAtLeast(4f)
        val u = ((xPx - rect.left) / flatSpan).coerceIn(0f, 1f)
        val edgeDist = min(u, 1f - u)
        val rippleAmp = min(4.5f * density, hInt * 0.16f)
        val ripple = (0.5f * sin(u * 7.2f * PI.toFloat()) + 0.5f * cos(u * 16.4f * PI.toFloat())) * rippleAmp
        val localH = if (convex) {
            val taper = (edgeDist / 0.14f).coerceIn(0f, 1f)
            max(0f, (hInt * 0.88f + ripple) * taper)
        } else {
            val innerCr = cornerPx.coerceIn(0f, rect.width() * 0.45f)
            val cornerBand = (max(innerCr, rect.width() * 0.12f) / flatSpan).coerceIn(0.14f, 0.38f)
            val edgeFactor = ((cornerBand - edgeDist) / cornerBand).coerceIn(0f, 1f)
            val baseFrac = (basePileH / hInt).coerceIn(0.28f, 0.65f) * 0.55f
            val curve = baseFrac + (0.94f - baseFrac) * edgeFactor * edgeFactor
            max(0f, hInt * curve + ripple * 0.60f)
        }
        return (rect.bottom - localH).coerceIn(rect.top, rect.bottom)
    }

    private fun drawLiquidGlassWithRuntimeShader(
        canvas: Canvas,
        rect: android.graphics.RectF,
        cornerPx: Float,
        density: Float,
        glassCfg: LiquidGlassBoxConfig,
        unlockAlpha: Float,
        bgBitmap: Bitmap?,
        bgMatrix: Matrix?,
        prevBgBitmap: Bitmap?,
        prevBgMatrix: Matrix?,
        transitionProgress: Float
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (bgBitmap == null || bgBitmap.isRecycled) return false

        val shader = (liquidGlassShader as? RuntimeShader) ?: try {
            RuntimeShader(LIQUID_GLASS_AGSL).also { liquidGlassShader = it }
        } catch (_: Throwable) {
            return false
        }

        if (lastBgBitmapRef !== bgBitmap || cachedBgShader == null) {
            lastBgBitmapRef = bgBitmap
            cachedBgShader = BitmapShader(bgBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val bgShader = cachedBgShader ?: return false
        bgShader.setLocalMatrix(bgMatrix)

        val effectivePrevBmp = if (prevBgBitmap != null && !prevBgBitmap.isRecycled && transitionProgress < 1f) {
            prevBgBitmap
        } else {
            bgBitmap
        }
        if (lastPrevBitmapRef !== effectivePrevBmp || cachedPrevBgShader == null) {
            lastPrevBitmapRef = effectivePrevBmp
            cachedPrevBgShader = BitmapShader(effectivePrevBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val prevShader = cachedPrevBgShader ?: bgShader
        prevShader.setLocalMatrix(if (effectivePrevBmp === prevBgBitmap) prevBgMatrix else bgMatrix)

        val mat = glassCfg.currentParams()
        val pad = 22f * density
        shader.setInputShader("uBackground", bgShader)
        shader.setInputShader("uBackgroundPrev", prevShader)
        shader.setFloatUniform("uTransition", transitionProgress.coerceIn(0f, 1f))
        shader.setFloatUniform("uCenter", rect.centerX(), rect.centerY())
        shader.setFloatUniform("uHalfSize", rect.width() * 0.5f, rect.height() * 0.5f)
        shader.setFloatUniform("uCornerRadius", cornerPx)
        shader.setFloatUniform("uLightAngle", glassLightAngle)
        shader.setFloatUniform("uDensity", density)
        shader.setIntUniform("uDockStyle", glassCfg.style.ordinal)
        shader.setFloatUniform("uTintOpacity", mat.tintOpacity.coerceIn(0f, 0.75f))
        shader.setFloatUniform("uBlurIntensity", mat.blurIntensity.coerceIn(0f, 1.5f))
        shader.setFloatUniform("uRefraction", mat.refractionStrength.coerceIn(0f, 2.5f))
        shader.setFloatUniform("uDispersion", mat.dispersionStrength.coerceIn(0f, 2.5f))
        shader.setFloatUniform("uRimIntensity", mat.rimIntensity.coerceIn(0f, 2.0f))
        shader.setFloatUniform("uUnlockAlpha", unlockAlpha.coerceIn(0f, 1f))
        shader.setFloatUniform("uAmbientTint", mat.ambientTintStrength.coerceIn(0f, 0.45f))
        shader.setFloatUniform("uGrainStrength", mat.grainStrength.coerceIn(0f, 1f))
        shader.setFloatUniform("uShadowOpacity", mat.shadowOpacity.coerceIn(0f, 0.60f))
        shader.setFloatUniform("uSwipeBloom", glassSwipeBloom.coerceIn(0f, 1f))
        shader.setFloatUniform("uSwipePosX", glassSwipePosX.coerceIn(0f, 1f))
        shader.setFloatUniform("uAdaptiveBrightness", if (glassCfg.adaptiveBrightnessEnabled) 1f else 0f)
        shader.setFloatUniform("uCustomTintEnabled", if (glassCfg.customTintEnabled) 1f else 0f)
        val cHex = glassCfg.customTintColorHex
        shader.setFloatUniform(
            "uCustomTintColor",
            ((cHex shr 16) and 0xFFL) / 255f,
            ((cHex shr 8) and 0xFFL) / 255f,
            (cHex and 0xFFL) / 255f
        )
        shader.setFloatUniform("uAutoWallpaperTint", if (glassCfg.autoWallpaperTintEnabled) 1f else 0f)

        glassShaderPaint.shader = shader
        canvas.drawRect(
            rect.left - pad,
            rect.top - pad,
            rect.right + pad,
            rect.bottom + pad,
            glassShaderPaint
        )
        return true
    }

    /**
     * Pre-bakes an Apple iOS 26 Liquid Glass box (fallback for API 29-32):
     * - Soft ambient depth shadow
     * - Crystal-clear refractive center with subtle optical sheen
     * - Bright diagonal specular rim highlights & subtle border caustics/iridescence
     */
    private fun ensureLiquidGlassBitmap(
        boxW: Int,
        boxH: Int,
        cornerPx: Float,
        density: Float
    ): Bitmap? {
        val key = "${boxW}x${boxH}|${cornerPx.toInt()}"
        val existing = cachedGlassBitmap
        if (existing != null && !existing.isRecycled && key == cachedGlassKey) {
            return existing
        }
        cachedGlassKey = key
        val pad = (18f * density).toInt().coerceIn(12, 48)
        cachedGlassPadPx = pad

        val bmp = Bitmap.createBitmap(boxW + pad * 2, boxH + pad * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rect = android.graphics.RectF(
            pad.toFloat(),
            pad.toFloat(),
            (pad + boxW).toFloat(),
            (pad + boxH).toFloat()
        )

        // 1. Soft layered ambient drop shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(65, 0, 0, 0)
            maskFilter = BlurMaskFilter(12f * density, BlurMaskFilter.Blur.NORMAL)
        }
        val shadowRect = android.graphics.RectF(rect).apply { offset(0f, 4f * density) }
        c.drawRoundRect(shadowRect, cornerPx, cornerPx, shadowPaint)

        // 2. Crystal-clear refractive glass center (keeps center ultra-clean & transparent)
        val glassBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb(42, 255, 255, 255),
                    Color.argb(18, 235, 245, 255),
                    Color.argb(32, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRoundRect(rect, cornerPx, cornerPx, glassBodyPaint)

        // 3. Subtle optical border caustics & inner refraction band
        val causticInset = 2.2f * density
        val innerRect = android.graphics.RectF(
            rect.left + causticInset,
            rect.top + causticInset,
            rect.right - causticInset,
            rect.bottom - causticInset
        )
        val innerCorner = max(0f, cornerPx - causticInset)
        val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * density
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb(115, 210, 245, 255),
                    Color.argb(45, 255, 220, 245),
                    Color.argb(95, 220, 248, 255)
                ),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            maskFilter = BlurMaskFilter(1.5f * density, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawRoundRect(innerRect, innerCorner, innerCorner, causticPaint)

        // 4. Crisp bright specular rim highlight along the outer edge
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(
                    Color.argb(230, 255, 255, 255),
                    Color.argb(75, 220, 238, 255),
                    Color.argb(40, 200, 220, 255),
                    Color.argb(205, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.35f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRoundRect(rect, cornerPx, cornerPx, rimPaint)

        cachedGlassBitmap = bmp
        return bmp
    }

    private fun ensureShelfPileBitmap(
        shelfW: Int,
        pileH: Float,
        cornerPx: Float,
        preset: ParticlePreset,
        density: Float,
        convex: Boolean = true,
        dockInnerMode: Boolean = false,
        shelfHeightPx: Float = pileH * 2f
    ): Bitmap? {
        val targetPileH = if (dockInnerMode && !convex) {
            max(pileH, min(shelfHeightPx * 0.78f, pileH + cornerPx * 0.55f))
        } else {
            pileH
        }
        val hInt = targetPileH.toInt().coerceIn(8, 320)
        val cr = if (dockInnerMode) 0f else cornerPx.coerceIn(0f, shelfW * 0.45f)
        val innerCr = cornerPx.coerceIn(0f, shelfW * 0.45f)
        val key = "${shelfW}x${hInt}|${cr.toInt()}|${innerCr.toInt()}|${preset.name}|$convex|$dockInnerMode"
        val existing = cachedShelfBitmap
        if (existing != null && !existing.isRecycled && key == cachedShelfKey) {
            return existing
        }
        cachedShelfKey = key

        val (crestColor, midColor, baseColor) = when (preset) {
            ParticlePreset.SNOW -> Triple(Color.rgb(252, 254, 255), Color.rgb(234, 243, 253), Color.rgb(194, 214, 238))
            ParticlePreset.PETAL -> Triple(Color.rgb(255, 216, 234), Color.rgb(242, 166, 200), Color.rgb(196, 102, 144))
            ParticlePreset.DUST -> Triple(Color.rgb(255, 242, 208), Color.rgb(228, 188, 122), Color.rgb(168, 122, 68))
            ParticlePreset.SPARK -> Triple(Color.rgb(255, 146, 52), Color.rgb(176, 56, 20), Color.rgb(54, 18, 12))
            ParticlePreset.FIREFLY -> Triple(Color.rgb(92, 172, 104), Color.rgb(46, 114, 62), Color.rgb(16, 48, 30))
            ParticlePreset.KOI_POND -> Triple(Color.rgb(112, 208, 224), Color.rgb(44, 132, 162), Color.rgb(16, 58, 84))
            ParticlePreset.BUBBLE -> Triple(Color.rgb(220, 246, 255), Color.rgb(168, 220, 244), Color.rgb(110, 178, 218))
            ParticlePreset.AURORA_STAR -> Triple(Color.rgb(30, 26, 74), Color.rgb(16, 14, 46), Color.rgb(7, 6, 22))
            ParticlePreset.BUTTERFLY -> Triple(Color.rgb(248, 172, 206), Color.rgb(224, 134, 174), Color.rgb(64, 128, 66))
            ParticlePreset.JELLYFISH -> Triple(Color.rgb(104, 220, 242), Color.rgb(38, 122, 182), Color.rgb(14, 42, 96))
            ParticlePreset.OFF -> return null
        }

        val bmp = Bitmap.createBitmap(shelfW, hInt, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bins = 112
        val xs = FloatArray(bins)
        val ys = FloatArray(bins)
        val rippleAmp = min(4.2f * density, hInt * 0.17f)
        val flatSpan = (shelfW - cr * 2f).coerceAtLeast(4f)

        val path = Path()
        path.moveTo(cr, hInt.toFloat())
        for (i in 0 until bins) {
            val u = i.toFloat() / (bins - 1)
            val x = cr + u * flatSpan
            val edgeDist = min(u, 1f - u)
            val ripple = if (preset == ParticlePreset.FIREFLY) {
                // Distinct clustered grass-tuft peaks & valleys (not a smooth snow ridge!)
                (0.42f * abs(sin(u * 11.5f * PI.toFloat())) +
                    0.34f * sin(u * 23.0f * PI.toFloat() + 0.9f) +
                    0.24f * cos(u * 41.0f * PI.toFloat() + 1.7f)) * rippleAmp * 1.35f
            } else {
                (0.38f * sin(u * 5.3f * PI.toFloat() + 0.4f) +
                    0.28f * cos(u * 13.7f * PI.toFloat() + 1.1f) +
                    0.20f * sin(u * 29.1f * PI.toFloat() + 2.3f) +
                    0.14f * cos(u * 53.3f * PI.toFloat() + 0.7f)) * rippleAmp
            }
            val localH = if (convex) {
                val t = (edgeDist / 0.18f).coerceIn(0f, 1f)
                val smoothT = t * t * (3f - 2f * t)
                max(0f, (hInt * 0.80f + ripple) * smoothT)
            } else {
                val cornerBand = if (dockInnerMode) {
                    (max(innerCr, shelfW * 0.12f) / flatSpan).coerceIn(0.14f, 0.38f)
                } else {
                    0.24f
                }
                val edgeFactor = ((cornerBand - edgeDist) / cornerBand).coerceIn(0f, 1f)
                val smoothEdge = edgeFactor * edgeFactor * (3f - 2f * edgeFactor)
                val baseFrac = if (dockInnerMode) (pileH / hInt.toFloat()).coerceIn(0.28f, 0.65f) * 0.50f else 0.38f
                val curve = baseFrac + (0.88f - baseFrac) * smoothEdge
                max(0f, hInt * curve + ripple * 0.58f)
            }
            val y = (hInt - localH).coerceIn(0f, hInt.toFloat())
            xs[i] = x
            ys[i] = y
            path.lineTo(x, y)
        }
        path.lineTo(cr + flatSpan, hInt.toFloat())
        path.close()

        val isWaterPreset = preset == ParticlePreset.KOI_POND || preset == ParticlePreset.JELLYFISH
        val isGrassPreset = preset == ParticlePreset.FIREFLY || preset == ParticlePreset.BUTTERFLY
        val crestAlpha = when (preset) {
            ParticlePreset.SNOW -> if (dockInnerMode) 228 else 242
            ParticlePreset.PETAL -> if (dockInnerMode) 150 else 168
            ParticlePreset.DUST -> if (dockInnerMode) 155 else 172
            ParticlePreset.SPARK -> if (dockInnerMode) 155 else 172
            ParticlePreset.AURORA_STAR -> if (dockInnerMode) 165 else 185
            ParticlePreset.FIREFLY -> if (dockInnerMode) 205 else 222
            ParticlePreset.BUTTERFLY -> if (dockInnerMode) 185 else 202
            else -> if (dockInnerMode) 78 else 92
        }
        val midAlpha = when (preset) {
            ParticlePreset.SNOW, ParticlePreset.FIREFLY, ParticlePreset.BUTTERFLY -> (crestAlpha * 0.94f).toInt()
            else -> (crestAlpha * 0.80f).toInt()
        }
        val baseAlpha = when (preset) {
            ParticlePreset.SNOW, ParticlePreset.FIREFLY, ParticlePreset.BUTTERFLY -> (crestAlpha * 0.86f).toInt()
            else -> (crestAlpha * 0.55f).toInt()
        }

        c.save()
        c.clipPath(path)
        val blurR = min(
            (when (preset) {
                ParticlePreset.SNOW, ParticlePreset.FIREFLY, ParticlePreset.BUTTERFLY -> 1.2f
                ParticlePreset.DUST -> 3.0f
                else -> 3.4f
            }) * density,
            hInt * 0.22f
        ).coerceAtLeast(0.5f)
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(blurR, BlurMaskFilter.Blur.NORMAL)
            shader = LinearGradient(
                0f, 0f, 0f, hInt.toFloat(),
                intArrayOf(
                    Color.argb(crestAlpha, Color.red(crestColor), Color.green(crestColor), Color.blue(crestColor)),
                    Color.argb(midAlpha, Color.red(midColor), Color.green(midColor), Color.blue(midColor)),
                    Color.argb(baseAlpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawPath(path, bodyPaint)

        val spA = spriteA
        val spB = spriteB ?: spA
        val texPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        when (preset) {
            ParticlePreset.SNOW, ParticlePreset.DUST -> {
                // Fluffy multi-layered puffs + soft fuzzy rim so it feels plush & thick
                val puffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    maskFilter = BlurMaskFilter(4.8f * density, BlurMaskFilter.Blur.NORMAL)
                }
                val isSnow = preset == ParticlePreset.SNOW
                for (k in 0 until 72) {
                    val hHash = ((k * 73856093) xor 0x5f3759df)
                    val u = ((k + 0.5f) / 72f + (((hHash and 0xFF) / 255f) - 0.5f) * 0.02f).coerceIn(0.03f, 0.97f)
                    val idx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                    val px = xs[idx]
                    val spanY = (hInt - ys[idx]).coerceAtLeast(3f)
                    val depth = ((hHash shr 8) and 0xFF) / 255f
                    val py = ys[idx] + depth * spanY * 0.75f
                    val pr = (4.6f + ((hHash shr 16) and 0x7) * 1.35f) * density
                    val pa = (65 + ((hHash shr 20) and 0x37)).coerceIn(55, 125)
                    puffPaint.color = if (isSnow) {
                        if (depth < 0.45f) Color.argb(pa, 255, 255, 255) else Color.argb(pa, 222, 236, 252)
                    } else {
                        if (depth < 0.45f) Color.argb(pa, 255, 240, 198) else Color.argb(pa, 214, 170, 104)
                    }
                    c.drawCircle(px, py, pr, puffPaint)
                }
                if (spA != null && !spA.isRecycled) {
                    val m = Matrix()
                    for (k in 0 until 48) {
                        val hHash = ((k * 19349663) xor 0x2c1b3c6d)
                        val u = ((k + 0.5f) / 48f).coerceIn(0.04f, 0.96f)
                        val idx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                        val px = xs[idx]
                        val py = ys[idx] + (((hHash shr 8) and 0xFF) / 255f) * (hInt - ys[idx]) * 0.70f
                        val r = (3.4f + ((hHash shr 16) and 0x3) * 1.1f) * density
                        val scale = (r * 2f) / spA.width.coerceAtLeast(1)
                        m.reset()
                        m.postTranslate(-spA.width * 0.5f, -spA.height * 0.5f)
                        m.postRotate((((hHash shr 12) and 0xFF) / 255f) * 360f)
                        m.postScale(scale, scale)
                        m.postTranslate(px, py)
                        texPaint.alpha = 110 + ((hHash shr 20) and 0x45)
                        c.drawBitmap(spA, m, texPaint)
                    }
                }
            }
            ParticlePreset.PETAL, ParticlePreset.SPARK -> {
                // Airy sprite-based petal drift or sparse glowing ember coals (no solid vector shards!)
                val isPetal = preset == ParticlePreset.PETAL
                if (spA != null && !spA.isRecycled) {
                    val m = Matrix()
                    val count = if (isPetal) 48 else 48
                    for (k in 0 until count) {
                        val hHash = ((k * 83492791) xor 0x1b873593)
                        val u = ((k + 0.5f) / count + (((hHash and 0xFF) / 255f) - 0.5f) * 0.03f).coerceIn(0.05f, 0.95f)
                        val idx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                        val px = xs[idx]
                        val spanY = (hInt - ys[idx]).coerceAtLeast(3f)
                        val depth = ((hHash shr 8) and 0xFF) / 255f
                        val py = ys[idx] + depth * spanY * 0.76f
                        val r = (if (isPetal) 4.8f else 3.8f + ((hHash shr 16) and 0x3) * 0.85f) * density
                        val bmpSrc = if ((k and 1) == 0 || spB == null || spB.isRecycled) spA else spB
                        val scale = (r * 2f) / bmpSrc.width.coerceAtLeast(1)
                        val rot = (((hHash shr 12) and 0xFF) / 255f) * 360f
                        m.reset()
                        m.postTranslate(-bmpSrc.width * 0.5f, -bmpSrc.height * 0.5f)
                        m.postRotate(rot)
                        m.postScale(scale, scale)
                        m.postTranslate(px, py)
                        val edgeFade = (min(u, 1f - u) / 0.14f).coerceIn(0.35f, 1f)
                        texPaint.alpha = ((110 + ((hHash shr 20) and 0x55)) * edgeFade * (1f - depth * 0.25f)).toInt().coerceIn(75, 205)
                        c.drawBitmap(bmpSrc, m, texPaint)
                    }
                }
            }
            ParticlePreset.AURORA_STAR -> {
                // Deep cosmic nebula ribbons + fine starfield
                val nebPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeWidth = 10f * density
                    maskFilter = BlurMaskFilter(9f * density, BlurMaskFilter.Blur.NORMAL)
                    color = Color.argb(72, 74, 196, 220)
                }
                c.drawLine(shelfW * 0.08f, hInt * 0.72f, shelfW * 0.62f, hInt * 0.34f, nebPaint)
                nebPaint.color = Color.argb(64, 168, 96, 235)
                c.drawLine(shelfW * 0.35f, hInt * 0.76f, shelfW * 0.92f, hInt * 0.38f, nebPaint)
                val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (s in 0 until 85) {
                    val hHash = ((s * 73856093) xor 0x5f3759df)
                    val u = ((hHash and 0xFF) / 255f).coerceIn(0.03f, 0.97f)
                    val idx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                    val sx = xs[idx]
                    val sy = ys[idx] + (((hHash shr 8) and 0xFF) / 255f) * (hInt - ys[idx]) * 0.85f
                    val sr = (0.7f + ((hHash shr 16) and 0x3) * 0.45f) * density
                    val sa = 95 + ((hHash shr 18) and 0x7F)
                    starPaint.color = if ((s % 5) == 0) Color.argb(sa, 175, 225, 255) else Color.argb(sa, 245, 240, 255)
                    c.drawCircle(sx, sy, sr, starPaint)
                }
            }
            ParticlePreset.FIREFLY -> {
                // Multi-layer overlapping moonlit emerald-pine grass mounds
                val bushPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    maskFilter = BlurMaskFilter(2.2f * density, BlurMaskFilter.Blur.NORMAL)
                }
                val bushColors = intArrayOf(
                    Color.argb(225, 106, 188, 118), // Fresh moonlit sage-green crest
                    Color.argb(230, 62, 142, 78),   // Lush meadow emerald
                    Color.argb(235, 32, 92, 48),    // Deep forest green
                    Color.argb(245, 14, 44, 28)     // Night shadow root
                )
                val bushPath = Path()
                for (layer in 0..3) {
                    val hScale = 0.96f - layer * 0.21f
                    val phase = layer * 1.47f
                    bushPath.reset()
                    bushPath.moveTo(cr, hInt.toFloat())
                    for (i in 0 until bins) {
                        val u = i.toFloat() / (bins - 1)
                        val wave = 0.55f + 0.45f * sin(u * (9f + layer * 4f) * PI.toFloat() + phase) *
                            cos(u * (19f + layer * 5f) * PI.toFloat() + phase * 0.7f)
                        val localH = (hInt - ys[i]) * hScale * (0.65f + 0.35f * wave)
                        val ly = (hInt - localH).coerceIn(0f, hInt.toFloat())
                        bushPath.lineTo(xs[i], ly)
                    }
                    bushPath.lineTo(cr + flatSpan, hInt.toFloat())
                    bushPath.close()
                    bushPaint.color = bushColors[layer]
                    c.drawPath(bushPath, bushPaint)
                }
            }
            ParticlePreset.BUTTERFLY -> {
                // Multi-color overlapping floral-cloud mounds + dense dappled flower carpet over green base!
                val moundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    maskFilter = BlurMaskFilter(3.2f * density, BlurMaskFilter.Blur.NORMAL)
                }
                val moundColors = intArrayOf(
                    Color.argb(215, 255, 168, 208), // Sakura pink
                    Color.argb(210, 255, 226, 112), // Buttercup yellow
                    Color.argb(205, 218, 178, 255), // Lavender
                    Color.argb(215, 255, 152, 138), // Coral peach
                    Color.argb(210, 255, 246, 236), // Cream white
                    Color.argb(215, 246, 118, 172), // Deep rose
                    Color.argb(195, 76, 152, 74)    // Fresh leaf-green accent
                )
                val moundOval = android.graphics.RectF()
                // 1. Vibrant overlapping multi-color floral cloud patches covering the upper canopy
                for (mIdx in 0 until 28) {
                    val hx = ((mIdx * 73856093) xor 0x5f3759df)
                    val hy = ((mIdx * 19349663) xor 0x2c1b3c6d)
                    val u = ((mIdx + 0.5f) / 28f + (((hx and 0x1F) / 31f) - 0.5f) * 0.04f).coerceIn(0.03f, 0.97f)
                    val idx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                    val mx = xs[idx]
                    val spanY = (hInt - ys[idx]).coerceAtLeast(3f)
                    val my = ys[idx] + ((hy and 0xFF) / 255f) * spanY * 0.50f
                    val rx = (12f + ((hx shr 8) and 0x7) * 3.2f) * density
                    val ry = (5.0f + ((hy shr 8) and 0x3) * 2.0f) * density
                    moundPaint.color = moundColors[(mIdx + (hx shr 5)) % moundColors.size]
                    moundOval.set(mx - rx, my - ry, mx + rx, my + ry)
                    c.drawOval(moundOval, moundPaint)
                }
                // 2. Dense uncorrelated flower-petal dabs hugging the upper edge & top half!
                val dabPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
                for (d in 0 until 170) {
                    val hx = ((d * 73856093) xor 0x5f3759df)
                    val hy = ((d * 19349663) xor 0x2c1b3c6d)
                    val u = ((hx and 0xFF) / 255f).coerceIn(0.02f, 0.98f)
                    val idx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                    val dx = xs[idx]
                    val spanY = (hInt - ys[idx]).coerceAtLeast(3f)
                    val dy = ys[idx] + ((hy and 0xFF) / 255f) * spanY * 0.52f
                    val dr = (1.4f + ((hx shr 10) and 0x3) * 0.65f) * density
                    val da = 185 + ((hy shr 10) and 0x3F)
                    dabPaint.color = when ((d + (hx shr 6)) % 6) {
                        0 -> Color.argb(da, 255, 178, 214)
                        1 -> Color.argb(da, 255, 232, 118)
                        2 -> Color.argb(da, 255, 250, 242)
                        3 -> Color.argb(da, 220, 186, 255)
                        4 -> Color.argb(da, 255, 158, 144)
                        else -> Color.argb(da, 244, 118, 172)
                    }
                    c.drawCircle(dx, dy, dr, dabPaint)
                }
            }
            else -> {
                // KOI_POND, BUBBLE, JELLYFISH: keep translucent water/foam base + subtle sprite accents
                if (preset == ParticlePreset.BUBBLE && spA != null && !spA.isRecycled) {
                    val m = Matrix()
                    for (k in 0 until 38) {
                        val hHash = ((k * 73856093) xor 0x5f3759df)
                        val u = ((k + 0.5f) / 38f).coerceIn(0.04f, 0.96f)
                        val idx = (u * (bins - 1)).toInt().coerceIn(0, bins - 1)
                        val px = xs[idx]
                        val py = ys[idx] + (((hHash shr 8) and 0xFF) / 255f) * (hInt - ys[idx]) * 0.78f
                        val r = (3.8f + ((hHash shr 16) and 0x7) * 0.85f) * density
                        val scale = (r * 2f) / spA.width.coerceAtLeast(1)
                        m.reset()
                        m.postTranslate(-spA.width * 0.5f, -spA.height * 0.5f)
                        m.postScale(scale, scale)
                        m.postTranslate(px, py)
                        texPaint.alpha = 80 + ((hHash shr 20) and 0x4F)
                        c.drawBitmap(spA, m, texPaint)
                    }
                }
            }
        }
        c.restore()

        cachedShelfBitmap = bmp
        return bmp
    }

    private fun drawShelfPileDynamicMotion(
        canvas: Canvas,
        rect: android.graphics.RectF,
        cornerPx: Float,
        pileH: Float,
        preset: ParticlePreset,
        style: ParticleStackStyle,
        density: Float,
        convex: Boolean,
        dockInnerMode: Boolean,
        alphaScale: Float
    ) {
        if (alphaScale <= 0.02f || preset == ParticlePreset.OFF) return
        val spanW = rect.width().coerceAtLeast(24f)
        val margin = if (dockInnerMode) 12f * density else cornerPx.coerceIn(8f * density, spanW * 0.25f)
        val startX = rect.left + margin
        val usableW = (rect.right - margin - startX).coerceAtLeast(16f)
        val t = animTimeSec
        val windBias = (tiltWindX * 4.5f * density).coerceIn(-10f * density, 10f * density)

        when (preset) {
            ParticlePreset.FIREFLY -> {
                // 36 vibrant, larger blinking fireflies scattered through the moonlit grass
                dynamicPilePaint.style = Paint.Style.FILL
                for (f in 0 until 36) {
                    val hx = ((f * 73856093) xor 0x5f3759df)
                    val hy = ((f * 19349663) xor 0x2c1b3c6d)
                    val uBase = ((hx and 0xFF) / 255f).coerceIn(0.03f, 0.97f)
                    val u = (uBase + sin(t * 0.45f + f * 1.3f) * 0.018f).coerceIn(0.03f, 0.97f)
                    val fx = startX + u * usableW + windBias * 0.45f
                    val surfY = if (dockInnerMode) computeInnerDockSurfaceY(fx, rect, cornerPx, pileH, style, density, convex)
                    else computeShelfSurfaceY(fx, rect, cornerPx, pileH, style, density, convex)
                    val depthFrac = ((hy and 0xFF) / 255f)
                    val fy = surfY + (1.2f + depthFrac * min(pileH * 0.68f, 15f * density))
                    val rawWave = 0.5f + 0.5f * sin(t * (1.6f + ((hx shr 8) and 0x7) * 0.25f) + f * 2.13f)
                    val blink = 0.15f + 0.85f * rawWave * rawWave
                    val ga = (235f * blink * alphaScale).toInt().coerceIn(0, 255)
                    if (ga <= 4) continue
                    val coreR = (1.6f + ((hy shr 8) and 0x3) * 0.35f) * density
                    val warmGold = (f % 3) == 0
                    dynamicGlowPaint.color = if (warmGold) {
                        Color.argb((ga * 0.65f).toInt(), 255, 224, 96)
                    } else {
                        Color.argb((ga * 0.65f).toInt(), 175, 255, 110)
                    }
                    canvas.drawCircle(fx, fy, coreR * 4.2f, dynamicGlowPaint)
                    dynamicPilePaint.color = if (warmGold) {
                        Color.argb(ga, 255, 245, 175)
                    } else {
                        Color.argb(ga, 232, 255, 175)
                    }
                    canvas.drawCircle(fx, fy, coreR, dynamicPilePaint)
                }
            }
            ParticlePreset.BUTTERFLY -> {
                // Densely scattered swaying blossoms hugging the top contour & upper half (uncorrelated X/Y!)
                dynamicPilePaint.style = Paint.Style.FILL
                val flGravityShift = windBias * 0.95f
                for (f in 0 until 44) {
                    val hx = ((f * 73856093) xor 0x5f3759df)
                    val hy = ((f * 19349663) xor 0x2c1b3c6d)
                    val u = ((hx and 0xFF) / 255f).coerceIn(0.03f, 0.97f)
                    val bx = startX + u * usableW + sin(t * 1.5f + f * 1.2f) * (1.8f * density) + flGravityShift
                    val surfY = if (dockInnerMode) computeInnerDockSurfaceY(bx, rect, cornerPx, pileH, style, density, convex)
                    else computeShelfSurfaceY(bx, rect, cornerPx, pileH, style, density, convex)
                    val depthFrac = ((hy and 0xFF) / 255f)
                    val by = surfY + depthFrac * min(pileH * 0.45f, 11f * density)
                    val fa = (225 * alphaScale).toInt().coerceIn(0, 255)
                    val petR = (1.8f + ((hx shr 10) and 0x3) * 0.55f) * density
                    val col = when ((f + (hx shr 6)) % 6) {
                        0 -> Color.argb(fa, 255, 162, 206)
                        1 -> Color.argb(fa, 255, 224, 102)
                        2 -> Color.argb(fa, 255, 248, 240)
                        3 -> Color.argb(fa, 212, 168, 255)
                        4 -> Color.argb(fa, 255, 142, 128)
                        else -> Color.argb(fa, 244, 114, 168)
                    }
                    canvas.save()
                    canvas.translate(bx, by)
                    canvas.rotate(sin(t * 1.9f + f) * 14f + tiltWindX * 26f + (hx and 0x3F))
                    dynamicPilePaint.color = col
                    dynamicOvalRect.set(-petR, -petR * 0.52f, petR, petR * 0.52f)
                    canvas.drawOval(dynamicOvalRect, dynamicPilePaint)
                    dynamicOvalRect.set(-petR * 0.52f, -petR, petR * 0.52f, petR)
                    canvas.drawOval(dynamicOvalRect, dynamicPilePaint)
                    dynamicPilePaint.color = Color.argb(fa, 255, 240, 148)
                    canvas.drawCircle(0f, 0f, petR * 0.34f, dynamicPilePaint)
                    canvas.restore()
                }
            }
            ParticlePreset.KOI_POND, ParticlePreset.JELLYFISH -> {
                // Soft drifting underwater caustic light-blobs (zero rigid sine wires!)
                for (k in 0 until 7) {
                    val dir = if ((k and 1) == 0) 1f else -1f
                    val u = ((k * 0.17f + t * 0.045f * dir) % 1f + 1f) % 1f
                    val cx = startX + u * usableW
                    val surfY = if (dockInnerMode) {
                        computeInnerDockSurfaceY(cx, rect, cornerPx, pileH, style, density, convex)
                    } else {
                        computeShelfSurfaceY(cx, rect, cornerPx, pileH, style, density, convex)
                    }
                    val cy = surfY + (3.0f + (k % 3) * 2.8f) * density
                    val breathe = 0.35f + 0.65f * (0.5f + 0.5f * sin(t * 1.4f + k * 1.6f))
                    val edgeFade = sin(u * PI.toFloat()).coerceIn(0f, 1f)
                    val ca = (44f * breathe * edgeFade * alphaScale).toInt().coerceIn(0, 255)
                    if (ca <= 2) continue
                    dynamicGlowPaint.color = if (preset == ParticlePreset.KOI_POND) {
                        Color.argb(ca, 185, 246, 255)
                    } else {
                        Color.argb(ca, 125, 224, 255)
                    }
                    val rx = (18f + (k % 3) * 8f) * density
                    val ry = (3.2f + (k % 2) * 1.4f) * density
                    dynamicOvalRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
                    canvas.drawOval(dynamicOvalRect, dynamicGlowPaint)
                }
            }
            ParticlePreset.BUBBLE -> {
                // Soft rising micro-bubbles inside the foam cushion
                dynamicPilePaint.style = Paint.Style.STROKE
                dynamicPilePaint.strokeWidth = 0.9f * density
                for (b in 0 until 12) {
                    val phase = (t * (0.35f + (b % 3) * 0.12f) + b * 0.21f) % 1f
                    val u = ((b + 0.5f) / 12f + sin(t * 1.1f + b) * 0.015f).coerceIn(0.05f, 0.95f)
                    val bx = startX + u * usableW
                    val surfY = if (dockInnerMode) {
                        computeInnerDockSurfaceY(bx, rect, cornerPx, pileH, style, density, convex)
                    } else {
                        computeShelfSurfaceY(bx, rect, cornerPx, pileH, style, density, convex)
                    }
                    val by = surfY + (1f - phase) * 8f * density
                    val ba = (145f * sin(phase * PI.toFloat()) * alphaScale).toInt().coerceIn(0, 255)
                    if (ba <= 3) continue
                    val br = (1.6f + (b % 3) * 0.85f) * density
                    dynamicPilePaint.color = Color.argb(ba, 225, 250, 255)
                    canvas.drawCircle(bx, by, br, dynamicPilePaint)
                }
            }
            ParticlePreset.PETAL -> {
                // Surface petals gently fluttering / lifting in gravity wind
                dynamicPilePaint.style = Paint.Style.FILL
                for (pIdx in 0 until 10) {
                    val hHash = ((pIdx * 83492791) xor 0x1b873593)
                    val u = ((pIdx + 0.5f) / 10f + windBias * 0.002f).coerceIn(0.05f, 0.95f)
                    val px = startX + u * usableW + sin(t * 1.5f + pIdx) * 2.5f * density + windBias * 0.65f
                    val surfY = if (dockInnerMode) {
                        computeInnerDockSurfaceY(px, rect, cornerPx, pileH, style, density, convex)
                    } else {
                        computeShelfSurfaceY(px, rect, cornerPx, pileH, style, density, convex)
                    }
                    val windLift = (kotlin.math.abs(tiltWindX) * 5.5f + max(0f, sin(t * 1.3f + pIdx * 1.7f)) * 3.2f) * density
                    val py = surfY - windLift * (0.4f + (pIdx % 3) * 0.25f)
                    val pa = (185 * alphaScale).toInt().coerceIn(0, 255)
                    dynamicPilePaint.color = if ((pIdx and 1) == 0) {
                        Color.argb(pa, 255, 212, 232)
                    } else {
                        Color.argb(pa, 248, 162, 200)
                    }
                    canvas.save()
                    canvas.translate(px, py)
                    canvas.rotate(sin(t * 2.2f + pIdx) * 28f + tiltWindX * 22f)
                    dynamicOvalRect.set(-3.6f * density, -2.0f * density, 3.6f * density, 2.0f * density)
                    canvas.drawOval(dynamicOvalRect, dynamicPilePaint)
                    canvas.restore()
                }
            }
            ParticlePreset.SPARK -> {
                // Sporadic lava / ember hot-spot flares inside & along the coal bed
                dynamicPilePaint.style = Paint.Style.FILL
                for (e in 0 until 14) {
                    val hHash = ((e * 73856093) xor 0x5f3759df)
                    val u = ((e + 0.5f) / 14f).coerceIn(0.05f, 0.95f)
                    val ex = startX + u * usableW
                    val surfY = if (dockInnerMode) {
                        computeInnerDockSurfaceY(ex, rect, cornerPx, pileH, style, density, convex)
                    } else {
                        computeShelfSurfaceY(ex, rect, cornerPx, pileH, style, density, convex)
                    }
                    val ey = surfY + (((hHash shr 4) and 0x7) * 1.3f) * density
                    val w = max(0f, sin(t * (2.2f + (e % 4) * 0.65f) + e * 2.1f))
                    val flare = w * w * w * w
                    val ea = (225f * flare * alphaScale).toInt().coerceIn(0, 255)
                    if (ea <= 4) continue
                    dynamicGlowPaint.color = Color.argb((ea * 0.65f).toInt(), 255, 110, 25)
                    canvas.drawCircle(ex, ey, 4.2f * density, dynamicGlowPaint)
                    dynamicPilePaint.color = Color.argb(ea, 255, 232, 145)
                    canvas.drawCircle(ex, ey, 1.4f * density, dynamicPilePaint)
                }
            }
            ParticlePreset.AURORA_STAR -> {
                // Twinkling stars + dreamy ringed mini-planet & floating crescent boat
                dynamicPilePaint.style = Paint.Style.FILL
                for (g in 0 until 12) {
                    val u = ((g + 0.5f) / 12f).coerceIn(0.05f, 0.95f)
                    val gx = startX + u * usableW
                    val surfY = if (dockInnerMode) {
                        computeInnerDockSurfaceY(gx, rect, cornerPx, pileH, style, density, convex)
                    } else {
                        computeShelfSurfaceY(gx, rect, cornerPx, pileH, style, density, convex)
                    }
                    val gy = surfY + (2.0f + (g % 4) * 2.1f) * density
                    val tw = 0.2f + 0.8f * (0.5f + 0.5f * sin(t * 2.8f + g * 1.7f))
                    val ga = (195f * tw * alphaScale).toInt().coerceIn(0, 255)
                    dynamicPilePaint.color = Color.argb(ga, 225, 238, 255)
                    canvas.drawCircle(gx, gy, (1.0f + (g % 2) * 0.55f) * density, dynamicPilePaint)
                }
                // Dreamy ringed mini-planet on left-center
                val px = startX + usableW * 0.24f
                val pSurf = if (dockInnerMode) computeInnerDockSurfaceY(px, rect, cornerPx, pileH, style, density, convex)
                else computeShelfSurfaceY(px, rect, cornerPx, pileH, style, density, convex)
                val py = pSurf + 4.5f * density + sin(t * 0.9f) * 1.2f * density
                val pr = 4.2f * density
                val pa = (205 * alphaScale).toInt().coerceIn(0, 255)
                dynamicGlowPaint.color = Color.argb((pa * 0.45f).toInt(), 140, 175, 255)
                canvas.drawCircle(px, py, pr * 1.7f, dynamicGlowPaint)
                dynamicPilePaint.color = Color.argb(pa, 178, 198, 255)
                canvas.drawCircle(px, py, pr, dynamicPilePaint)
                dynamicPilePaint.style = Paint.Style.STROKE
                dynamicPilePaint.strokeWidth = 1.0f * density
                dynamicPilePaint.color = Color.argb(pa, 220, 236, 255)
                canvas.save()
                canvas.translate(px, py)
                canvas.rotate(-18f)
                dynamicOvalRect.set(-pr * 1.9f, -pr * 0.48f, pr * 1.9f, pr * 0.48f)
                canvas.drawOval(dynamicOvalRect, dynamicPilePaint)
                canvas.restore()

                // Tiny floating silhouette boat on right-center
                val bx = startX + usableW * 0.74f + sin(t * 0.45f) * 3f * density + windBias * 0.75f
                val bSurf = if (dockInnerMode) computeInnerDockSurfaceY(bx, rect, cornerPx, pileH, style, density, convex)
                else computeShelfSurfaceY(bx, rect, cornerPx, pileH, style, density, convex)
                val by = bSurf + 4.8f * density + sin(t * 1.15f + 1.2f) * 1.3f * density
                dynamicPilePaint.style = Paint.Style.FILL
                dynamicPilePaint.color = Color.argb(pa, 210, 225, 255)
                dynamicWavePath.reset()
                dynamicWavePath.moveTo(bx - 6.5f * density, by - 0.5f * density)
                dynamicWavePath.quadTo(bx, by + 3.4f * density, bx + 6.5f * density, by - 0.5f * density)
                dynamicWavePath.lineTo(bx + 4.2f * density, by + 1.6f * density)
                dynamicWavePath.lineTo(bx - 4.2f * density, by + 1.6f * density)
                dynamicWavePath.close()
                canvas.drawPath(dynamicWavePath, dynamicPilePaint)
            }
            else -> {
                // SNOW / DUST: soft crystal/mote shimmer + gentle wind-lifted dust motes
                dynamicPilePaint.style = Paint.Style.FILL
                val glintCount = 14
                for (g in 0 until glintCount) {
                    val hHash = ((g * 83492791) xor 0x1b873593)
                    val u = ((g + 0.5f) / glintCount + sin(t * 0.45f + g) * 0.015f).coerceIn(0.04f, 0.96f)
                    val gx = startX + u * usableW + if (preset == ParticlePreset.DUST) windBias * 0.5f else 0f
                    val surfY = if (dockInnerMode) {
                        computeInnerDockSurfaceY(gx, rect, cornerPx, pileH, style, density, convex)
                    } else {
                        computeShelfSurfaceY(gx, rect, cornerPx, pileH, style, density, convex)
                    }
                    val pulse = 0.25f + 0.75f * (0.5f + 0.5f * sin(t * 2.4f + g * 1.37f))
                    val ga = (155f * pulse * alphaScale).toInt().coerceIn(0, 255)
                    val gr = (1.15f + (hHash and 0x3) * 0.4f) * density * (0.8f + 0.35f * pulse)
                    val lift = if (preset == ParticlePreset.DUST && (g % 3 == 0)) {
                        (kotlin.math.abs(tiltWindX) * 4.5f + sin(t * 1.6f + g) * 2.0f) * density
                    } else {
                        0f
                    }
                    val gy = surfY + (1.4f + ((hHash shr 4) and 0x3) * 1.3f) * density - lift
                    dynamicPilePaint.color = if (preset == ParticlePreset.DUST) {
                        Color.argb(ga, 255, 232, 165)
                    } else {
                        Color.argb(ga, 250, 253, 255)
                    }
                    canvas.drawCircle(gx, gy, gr, dynamicPilePaint)
                }
            }
        }
    }

    private fun drawSprite(
        canvas: Canvas,
        bmp: Bitmap,
        px: Float,
        py: Float,
        radiusPx: Float,
        angleDeg: Float,
        scaleY: Float,
        alphaInt: Int,
        scaleX: Float = 1f
    ) {
        val s = (radiusPx * 2f) / spriteSize.toFloat()
        drawMatrix.reset()
        drawMatrix.postTranslate(-spriteHalf, -spriteHalf)
        drawMatrix.postScale(s * scaleX, s * scaleY)
        drawMatrix.postRotate(angleDeg)
        drawMatrix.postTranslate(px, py)
        spritePaint.alpha = alphaInt
        canvas.drawBitmap(bmp, drawMatrix, spritePaint)
    }

    private fun initParticles() {
        for (i in 0 until maxFalling) {
            respawnFalling(falling[i], initialScatter = true)
        }
        for (i in 0 until maxSettled) {
            settled[i].active = false
        }
        for (i in 0 until maxPulses) {
            pulses[i].active = false
        }
    }

    private fun respawnFalling(p: FallingParticle, initialScatter: Boolean) {
        val cfg = configRef.get()
        val w = lastSurfaceW.coerceAtLeast(1).toFloat()
        val h = lastSurfaceH.coerceAtLeast(1).toFloat()
        val isDockInner = cfg.containerMode == ParticleContainerMode.DOCK_INNER && shelfRect.width() > 10f
        val dockL = if (isDockInner) (shelfRect.left / w).coerceIn(0f, 1f) else 0f
        val dockR = if (isDockInner) (shelfRect.right / w).coerceIn(dockL + 0.05f, 1f) else 1f
        val dockTop = if (isDockInner) (shelfRect.top / h).coerceIn(0f, 0.96f) else 0f
        val dockBot = if (isDockInner) (shelfRect.bottom / h).coerceIn(dockTop + 0.03f, 0.98f) else 0.94f

        p.isDying = false
        p.sideCollideCooldown = 0f
        p.z = 0.35f + Random.nextFloat() * 0.65f
        p.x = dockL + Random.nextFloat() * (dockR - dockL)
        p.y = if (initialScatter) {
            val rawY = dockTop + Random.nextFloat() * (dockBot - dockTop)
            val glassEnabled = glassConfigRef.get().enabled && !glassWaitingForUnlock && shelfRect.width() > 10f
            if (!isDockInner && glassEnabled && (p.x * w) in shelfRect.left..shelfRect.right && (rawY * h) >= shelfRect.top) {
                val skyLimit = (shelfRect.top / h).coerceIn(0.05f, 0.90f)
                Random.nextFloat() * skyLimit
            } else {
                rawY
            }
        } else {
            dockTop - 0.01f - Random.nextFloat() * 0.05f
        }
        p.vx = (Random.nextFloat() - 0.5f) * 0.025f
        p.vy = 0.06f + Random.nextFloat() * 0.06f
        p.baseRadius = 6.5f + Random.nextFloat() * 8.5f
        p.angle = Random.nextFloat() * 360f
        p.spin = (Random.nextFloat() - 0.5f) * 75f
        p.phase = Random.nextFloat() * 6.28f
        p.flipPhase = Random.nextFloat() * 6.28f
        p.alpha = 0.45f + p.z * 0.50f
        p.variant = if (p.z > 0.65f && Random.nextFloat() > 0.45f) 1 else 0
        p.landDepthFrac = 0.05f + Random.nextFloat() * 0.85f
        p.lifeMax = 3.2f + Random.nextFloat() * 4.2f
        p.lifeAge = if (initialScatter) Random.nextFloat() * p.lifeMax else 0f

        val originY = if (isDockInner) {
            dockBot - (dockBot - dockTop) * 0.15f
        } else {
            (1f - cfg.sceneOriginBottomRatio.coerceIn(0f, 0.80f)).coerceIn(0.15f, 0.98f)
        }
        val spreadMax = if (isDockInner) (dockBot - dockTop).coerceAtLeast(0.03f) else cfg.sceneSpreadRatio.coerceIn(0.05f, 1.0f)
        if (initialScatter && (cfg.particlePreset == ParticlePreset.FIREFLY ||
                cfg.particlePreset == ParticlePreset.BUTTERFLY ||
                cfg.particlePreset == ParticlePreset.JELLYFISH ||
                cfg.particlePreset == ParticlePreset.KOI_POND ||
                cfg.particlePreset == ParticlePreset.AURORA_STAR)
        ) {
            val minY = if (isDockInner) dockTop else (originY - spreadMax).coerceAtLeast(0.03f)
            p.y = if (isDockInner) {
                (minY + Random.nextFloat() * (originY - minY)).coerceIn(0.03f, 0.97f)
            } else {
                val u = Random.nextFloat()
                (originY - (u * u) * (originY - minY)).coerceIn(0.03f, 0.97f)
            }
            p.spawnY = originY
            if (cfg.particlePreset == ParticlePreset.KOI_POND) {
                val dir = if (p.landDepthFrac < 0.48f) 1f else -1f
                p.vx = dir * (0.07f + p.z * 0.07f)
                p.vy = (Random.nextFloat() - 0.5f) * 0.025f
            } else if (cfg.particlePreset == ParticlePreset.AURORA_STAR && p.variant == 1) {
                p.y = minY + Random.nextFloat() * ((originY - minY) * 0.35f)
                p.vx = 0.24f + Random.nextFloat() * 0.14f
                p.vy = 0.18f + Random.nextFloat() * 0.10f
            }
        } else {
            p.spawnY = p.y
        }
    }

    private fun spawnSettledAndPulse(
        p: FallingParticle,
        xPx: Float,
        yPx: Float,
        density: Float,
        onShelf: Boolean = false,
        hitPile: Boolean = true
    ) {
        val cfg = configRef.get()
        val s = settled[settledCursor]
        settledCursor = (settledCursor + 1) % maxSettled
        s.active = true
        s.x = p.x.coerceIn(0f, 1f)
        s.yFrac = if (onShelf) -1f else (p.landDepthFrac * 0.45f)
        s.radius = p.baseRadius * (0.45f + p.z * 0.85f)
        s.angle = p.angle
        s.alpha = p.alpha.coerceIn(0.45f, 1f)
        s.age = 0f
        s.maxLife = 1.9f + Random.nextFloat() * 1.5f
        s.variant = p.variant

        spawnPulseOnly(p, xPx, yPx, density, hitPile = hitPile)
    }

    private fun spawnPulseOnly(
        p: FallingParticle,
        xPx: Float,
        yPx: Float,
        density: Float,
        hitPile: Boolean = true
    ) {
        val cfg = configRef.get()
        val preset = cfg.particlePreset
        val lp = pulses[pulseCursor]
        pulseCursor = (pulseCursor + 1) % maxPulses
        lp.active = true
        lp.xPx = xPx
        lp.yPx = yPx
        lp.age = 0f
        lp.isPileHit = hitPile
        lp.isDockInner = (cfg.containerMode == ParticleContainerMode.DOCK_INNER)
        lp.maxAge = if (hitPile) 0.34f else 0.30f
        lp.radius = (if (hitPile) 5.5f else 6.8f + p.baseRadius * 0.45f) * density
        lp.color = when (preset) {
            ParticlePreset.SNOW -> Color.rgb(225, 244, 255)
            ParticlePreset.PETAL -> Color.rgb(255, 195, 222)
            ParticlePreset.DUST -> Color.rgb(255, 232, 165)
            ParticlePreset.SPARK -> Color.rgb(255, 195, 95)
            ParticlePreset.FIREFLY -> Color.rgb(175, 255, 120)
            ParticlePreset.KOI_POND -> Color.rgb(120, 235, 248)
            ParticlePreset.BUBBLE -> Color.rgb(205, 245, 255)
            ParticlePreset.AURORA_STAR -> Color.rgb(180, 200, 255)
            ParticlePreset.BUTTERFLY -> Color.rgb(255, 190, 230)
            ParticlePreset.JELLYFISH -> Color.rgb(115, 238, 255)
            ParticlePreset.OFF -> Color.WHITE
        }
        lp.pulseKind = when (preset) {
            ParticlePreset.SNOW, ParticlePreset.PETAL, ParticlePreset.DUST -> 0
            ParticlePreset.SPARK -> 2
            ParticlePreset.AURORA_STAR -> 2
            ParticlePreset.KOI_POND, ParticlePreset.BUBBLE, ParticlePreset.JELLYFISH -> 3
            else -> if (hitPile) 0 else 1
        }
        // Natural physical feedback per particle (subtle & tailored)
        val w = lastSurfaceW.coerceAtLeast(1).toFloat()
        val h = lastSurfaceH.coerceAtLeast(1).toFloat()
        val nx = (xPx / w).coerceIn(0f, 1f)
        val ny = (yPx / h).coerceIn(0f, 1f)
        when (preset) {
            ParticlePreset.SNOW -> {
                if (hitPile) {
                    lp.maxAge = 0.34f
                    lp.radius = (5.2f + p.baseRadius * 0.38f) * density
                } else {
                    lp.maxAge = 0.28f
                    lp.radius = (6.0f + p.baseRadius * 0.38f) * density
                }
            }
            ParticlePreset.PETAL, ParticlePreset.DUST -> {
                lp.maxAge = if (hitPile) 0.34f else 0.30f
                lp.radius = (if (hitPile) 5.2f else 6.4f + p.baseRadius * 0.36f) * density
            }
            ParticlePreset.FIREFLY, ParticlePreset.BUTTERFLY -> {
                // Ultra-gentle bioluminescent / wing-dust shimmer — no harsh bursts
                lp.maxAge = 0.28f
                lp.radius = (5.5f + p.baseRadius * 0.35f) * density
                lp.pulseKind = 0
            }
            ParticlePreset.SPARK -> {
                lp.maxAge = if (hitPile) 0.22f else 0.20f
                lp.radius = (4.5f + p.baseRadius * 0.32f) * density
                if (!hitPile) spawnTouchSparkBurst(nx, ny, 0f, -0.03f, 1, 0.18f)
            }
            ParticlePreset.JELLYFISH, ParticlePreset.KOI_POND -> {
                lp.maxAge = 0.24f
                lp.radius = (5.5f + p.baseRadius * 0.45f) * density
            }
            ParticlePreset.BUBBLE -> {
                lp.maxAge = 0.16f
                lp.radius = (5.0f + p.baseRadius * 0.40f) * density
                spawnTouchSparkBurst(nx, ny, 0f, 0f, 2, 0.18f)
            }
            else -> Unit
        }
    }

    private fun stepPhysics(
        dt: Float,
        cfg: ParallaxEffectConfig,
        count: Int,
        width: Int,
        height: Int,
        stackHeightPx: Float,
        cornerR: Float,
        shelfActive: Boolean,
        shelfCornerPx: Float,
        shelfPileH: Float,
        density: Float,
        dockInnerMode: Boolean
    ) {
        if (hasPendingGust) {
            hasPendingGust = false
            for (i in 0 until count) {
                val p = falling[i]
                val swirl = (Random.nextFloat() - 0.35f) * 0.45f
                p.vx += gustImpulseX * (0.45f + p.z * 0.75f) + swirl
                p.vy = max(0.02f, p.vy + gustImpulseY * (0.5f + Random.nextFloat()))
                p.spin += (Random.nextFloat() - 0.5f) * 180f
            }
        }

        for (i in 0 until maxSettled) {
            val s = settled[i]
            if (!s.active) continue
            s.age += dt
            if (s.age >= s.maxLife) s.active = false
        }

        for (i in 0 until maxPulses) {
            val lp = pulses[i]
            if (!lp.active) continue
            lp.age += dt
            if (lp.age >= lp.maxAge) lp.active = false
        }

        for (i in 0 until maxTouchRipples) {
            val r = touchRipples[i]
            if (!r.active) continue
            r.age += dt
            if (r.age >= r.maxAge) r.active = false
        }

        for (i in 0 until maxTouchSparks) {
            val sp = touchSparks[i]
            if (!sp.active) continue
            sp.age += dt
            if (sp.age >= sp.maxLife) {
                sp.active = false
                continue
            }
            sp.vx *= 0.94f
            sp.vy = sp.vy * 0.94f + 0.14f * dt
            sp.xNorm += sp.vx * dt
            sp.yNorm += sp.vy * dt
            sp.angle += sp.spin * dt
        }

        val touchEnabled = cfg.touchFeedbackEnabled && cfg.particlePreset != ParticlePreset.OFF
        val touchRadiusPx = cfg.touchRadiusDp.coerceIn(60f, 220f) * density
        val touchStrength = cfg.touchFeedbackStrength.coerceIn(0.3f, 2.0f)
        val touchX = touchXNorm * width
        val touchY = touchYNorm * height
        if (touchDownBurstPending) {
            touchDownBurstPending = false
            if (touchEnabled) {
                val mode = cfg.touchFeedbackMode
                for (i in 0 until count) {
                    val p = falling[i]
                    val dxT = p.x.coerceIn(0f, 1f) * width - touchX
                    val dyT = p.y * height - touchY
                    val dist = kotlin.math.hypot(dxT, dyT)
                    if (dist < touchRadiusPx && dist > 1f) {
                        val falloff = 1f - dist / touchRadiusPx
                        val nx = dxT / dist
                        val ny = dyT / dist
                        when (mode) {
                            ParticleTouchMode.SCATTER, ParticleTouchMode.RIPPLE, ParticleTouchMode.ALL -> {
                                p.vx += nx * 0.72f * falloff * touchStrength
                                p.vy += (ny * 0.50f - 0.14f) * falloff * touchStrength
                                p.spin += (nx - ny) * 260f * falloff
                            }
                            ParticleTouchMode.ATTRACT -> {
                                p.vx += (-ny * 0.55f - nx * 0.22f) * falloff * touchStrength
                                p.vy += (nx * 0.55f - ny * 0.22f) * falloff * touchStrength
                                p.spin += 280f * falloff
                            }
                            ParticleTouchMode.TRAIL -> Unit
                        }
                    }
                }
                var stirred = 0
                for (i in 0 until maxSettled) {
                    val s = settled[i]
                    if (!s.active) continue
                    val sx = s.x * width
                    val sy = if (s.yFrac < 0f && shelfActive) shelfRect.top else height * 0.96f
                    val dist = kotlin.math.hypot(sx - touchX, sy - touchY)
                    if (dist < touchRadiusPx * 1.15f) {
                        s.active = false
                        spawnPulseOnly(falling[i % count.coerceAtLeast(1)], sx, sy, density)
                        stirred++
                        if (stirred >= 12) break
                    }
                }
            }
        }
        touchVxNorm *= 0.88f
        touchVyNorm *= 0.88f

        val speedScale = cfg.fallSpeedScale.coerceIn(0.2f, 3f)
        val presetFactor = when (cfg.particlePreset) {
            ParticlePreset.DUST -> 0.42f
            ParticlePreset.PETAL -> 0.74f
            ParticlePreset.SNOW -> 0.65f
            ParticlePreset.SPARK -> 0.94f
            ParticlePreset.FIREFLY -> 0.55f
            ParticlePreset.KOI_POND -> 0.68f
            ParticlePreset.BUBBLE -> 0.58f
            ParticlePreset.AURORA_STAR -> 0.75f
            ParticlePreset.BUTTERFLY -> 0.72f
            ParticlePreset.JELLYFISH -> 0.52f
            ParticlePreset.OFF -> 0f
        }
        val density = (width / 1080f).coerceIn(0.65f, 2.5f)
        val isNonFallingScene = cfg.particlePreset == ParticlePreset.FIREFLY ||
            cfg.particlePreset == ParticlePreset.KOI_POND ||
            cfg.particlePreset == ParticlePreset.BUBBLE ||
            cfg.particlePreset == ParticlePreset.AURORA_STAR ||
            cfg.particlePreset == ParticlePreset.BUTTERFLY ||
            cfg.particlePreset == ParticlePreset.JELLYFISH

        for (i in 0 until count) {
            val p = falling[i]
            p.phase += dt * 2.2f
            p.flipPhase += dt * 3.0f
            val sway = when (cfg.particlePreset) {
                ParticlePreset.PETAL -> sin(p.phase + p.z * 3f) * 0.08f
                ParticlePreset.SNOW -> sin(p.phase * 0.85f) * 0.045f
                ParticlePreset.DUST -> sin(p.phase * 0.55f) * 0.025f
                ParticlePreset.SPARK -> cos(p.phase * 1.5f) * 0.05f
                ParticlePreset.FIREFLY -> sin(p.phase * 0.75f + p.z * 4f) * 0.14f
                ParticlePreset.KOI_POND -> cos(p.phase * 0.35f + p.z * 5f) * 0.12f
                ParticlePreset.BUBBLE -> sin(p.phase * 1.1f + p.z * 2f) * 0.06f
                ParticlePreset.AURORA_STAR -> if (p.variant == 1) 0.42f else sin(p.phase * 0.3f) * 0.015f
                ParticlePreset.BUTTERFLY -> sin(p.phase * 1.2f + p.z * 3f) * 0.16f
                ParticlePreset.JELLYFISH -> sin(p.phase * 0.65f + p.z * 2f) * 0.055f
                ParticlePreset.OFF -> 0f
            }

            val depthSpeed = (0.55f + p.z * 0.65f) * speedScale * presetFactor
            val gravityBoost = if (dockInnerMode) 2.15f else 1.0f
            val windAccelX = if (cfg.gravityWindEnabled) tiltWindX * 0.48f * depthSpeed * gravityBoost else 0f
            val followAlpha = (1f - kotlin.math.exp(-4.0f * dt)).coerceIn(0f, 1f)
            val windVX = if (cfg.gravityWindEnabled) tiltWindX * 0.09f * speedScale * gravityBoost else 0f

            when (cfg.particlePreset) {
                ParticlePreset.FIREFLY -> {
                    val dir = if (p.landDepthFrac < 0.48f) 1f else -1f
                    val targetVx = dir * 0.022f * depthSpeed + sin(p.phase * 0.65f + p.z * 4.1f) * 0.045f * depthSpeed + windVX * 1.25f
                    val targetVy = cos(p.phase * 0.55f + p.z * 3.3f) * 0.032f * depthSpeed
                    p.vx += (targetVx - p.vx) * followAlpha
                    p.vy += (targetVy - p.vy) * followAlpha
                }
                ParticlePreset.BUTTERFLY -> {
                    val dir = if (p.landDepthFrac < 0.48f) 1f else -1f
                    val flySpeed = (0.065f + p.z * 0.065f) * speedScale
                    val targetVx = dir * flySpeed * (0.78f + 0.22f * cos(p.phase * 0.45f)) + windVX * 1.25f
                    val targetVy = sin(p.phase * 0.72f + p.z * 3.5f) * 0.048f * speedScale + sin(p.flipPhase * 2.4f) * 0.015f * speedScale
                    p.vx += (targetVx - p.vx) * followAlpha
                    p.vy += (targetVy - p.vy) * followAlpha
                }
                ParticlePreset.KOI_POND -> {
                    val dir = if (p.landDepthFrac < 0.48f) 1f else -1f
                    val swimSpeed = (0.075f + p.z * 0.085f) * speedScale
                    val targetVx = dir * swimSpeed * (0.82f + 0.18f * cos(p.phase * 0.4f)) + windVX * 0.85f
                    val targetVy = sin(p.phase * 0.85f + p.z * 3.7f) * 0.032f * speedScale
                    p.vx += (targetVx - p.vx) * followAlpha
                    p.vy += (targetVy - p.vy) * followAlpha
                }
                ParticlePreset.BUBBLE -> {
                    val riseSpeed = (0.055f + p.z * 0.075f) * speedScale
                    // Buoyancy: bubbles drift toward the elevated side opposite gravity tilt!
                    val targetVx = sin(p.phase * 1.1f + p.z * 2f) * 0.035f * speedScale - windVX * 1.45f
                    val targetVy = -riseSpeed
                    p.vx += (targetVx - p.vx) * followAlpha
                    p.vy += (targetVy - p.vy) * followAlpha
                }
                ParticlePreset.JELLYFISH -> {
                    val pulse = max(0f, sin(p.phase * 1.45f))
                    val dir = if (p.landDepthFrac < 0.48f) 1f else -1f
                    val targetVx = (dir * 0.020f + sin(p.phase * 0.45f + p.z * 2.5f) * 0.016f) * speedScale + windVX * 0.75f
                    val targetVy = (-0.090f * pulse + 0.008f) * speedScale
                    p.vx += (targetVx - p.vx) * followAlpha
                    p.vy += (targetVy - p.vy) * followAlpha
                }
                ParticlePreset.AURORA_STAR -> {
                    if (p.variant == 1) {
                        p.vx = p.vx * 0.98f + 0.08f * dt * speedScale
                        p.vy = p.vy * 0.98f + 0.06f * dt * speedScale
                    } else {
                        p.vx += (sin(p.phase * 0.3f) * 0.006f + windVX * 0.25f - p.vx) * followAlpha
                        p.vy += (cos(p.phase * 0.25f) * 0.005f - p.vy) * followAlpha
                    }
                }
                ParticlePreset.SPARK -> {
                    val thermal = if (cfg.gravityWindEnabled) kotlin.math.abs(tiltWindX) * 0.045f else 0f
                    p.vx = p.vx * 0.93f + (sway + windAccelX * 1.2f) * dt * depthSpeed
                    p.vy = p.vy * 0.93f + (0.28f - thermal) * dt * depthSpeed
                }
                else -> {
                    p.vx = p.vx * 0.93f + (sway + windAccelX) * dt * depthSpeed
                    p.vy = p.vy * 0.93f + 0.28f * dt * depthSpeed
                }
            }

            if (touchEnabled) {
                val pxNow = p.x.coerceIn(0f, 1f) * width
                val pyNow = p.y * height
                val mode = cfg.touchFeedbackMode
                if (touchActive && mode != ParticleTouchMode.TRAIL) {
                    val dxT = pxNow - touchX
                    val dyT = pyNow - touchY
                    val dist = kotlin.math.hypot(dxT, dyT)
                    if (dist < touchRadiusPx && dist > 1f) {
                        val falloff = (1f - dist / touchRadiusPx)
                        val invDist = 1f / dist
                        val nx = dxT * invDist
                        val ny = dyT * invDist
                        when (mode) {
                            ParticleTouchMode.SCATTER, ParticleTouchMode.ALL -> {
                                val push = 12.5f * falloff * touchStrength * dt
                                p.vx += nx * push + touchVxNorm * falloff * 4.5f * touchStrength * dt
                                p.vy += ny * push + touchVyNorm * falloff * 4.5f * touchStrength * dt
                                p.spin += (nx - ny) * 420f * falloff * dt
                            }
                            ParticleTouchMode.ATTRACT -> {
                                val orbitTarget = touchRadiusPx * 0.34f
                                val radialSign = if (dist > orbitTarget) -1f else 0.75f
                                val pull = 10.5f * falloff * touchStrength * dt
                                // Tangential swirl (-ny, nx) + radial pull toward orbit ring
                                p.vx += (nx * radialSign * pull) + (-ny * 14.0f * falloff * touchStrength * dt)
                                p.vy += (ny * radialSign * pull) + (nx * 14.0f * falloff * touchStrength * dt)
                                p.spin += 480f * falloff * dt
                            }
                            ParticleTouchMode.RIPPLE -> {
                                val push = 8.0f * falloff * touchStrength * dt
                                p.vx += nx * push + touchVxNorm * falloff * 3.0f * touchStrength * dt
                                p.vy += ny * push - 2.5f * falloff * touchStrength * dt
                            }
                            ParticleTouchMode.TRAIL -> Unit
                        }
                    }
                }
                if (mode == ParticleTouchMode.RIPPLE || mode == ParticleTouchMode.ALL) {
                    for (ri in 0 until maxTouchRipples) {
                        val r = touchRipples[ri]
                        if (!r.active) continue
                        val t = (r.age / r.maxAge).coerceIn(0f, 1f)
                        val ringRad = r.maxRadiusPx * (1f - (1f - t) * (1f - t))
                        val dxR = pxNow - r.xNorm * width
                        val dyR = pyNow - r.yNorm * height
                        val distR = kotlin.math.hypot(dxR, dyR)
                        val band = 34f * density
                        if (kotlin.math.abs(distR - ringRad) < band && distR > 1f) {
                            val waveFactor = (1f - kotlin.math.abs(distR - ringRad) / band) * (1f - t)
                            val push = 18.0f * waveFactor * touchStrength * dt
                            p.vx += (dxR / distR) * push
                            p.vy += (dyR / distR) * push - 2.2f * waveFactor * touchStrength * dt
                        }
                    }
                }
            }
            val prevXPx = p.x.coerceIn(0f, 1f) * width
            val prevYPx = p.y * height
            if (p.sideCollideCooldown > 0f) {
                p.sideCollideCooldown = (p.sideCollideCooldown - dt).coerceAtLeast(0f)
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            if (cfg.particlePreset == ParticlePreset.KOI_POND) {
                if (kotlin.math.abs(p.vx) > 0.005f || kotlin.math.abs(p.vy) > 0.005f) {
                    p.angle = (kotlin.math.atan2(p.vy.toDouble(), p.vx.toDouble()) * 180.0 / PI).toFloat()
                }
            } else if (cfg.particlePreset == ParticlePreset.BUTTERFLY) {
                if (kotlin.math.abs(p.vx) > 0.005f || kotlin.math.abs(p.vy) > 0.005f) {
                    p.angle = (kotlin.math.atan2(p.vy.toDouble(), p.vx.toDouble()) * 180.0 / PI + 90.0).toFloat()
                }
            } else if (cfg.particlePreset == ParticlePreset.AURORA_STAR && p.variant == 1) {
                p.angle = (kotlin.math.atan2(p.vy.toDouble(), p.vx.toDouble()) * 180.0 / PI + 45.0).toFloat()
            } else if (cfg.particlePreset == ParticlePreset.JELLYFISH) {
                p.angle = (p.vx * 45f).coerceIn(-22f, 22f)
            } else {
                p.angle += p.spin * dt
            }

            val dockL = if (dockInnerMode) (shelfRect.left / width.toFloat()).coerceIn(0f, 1f) else 0f
            val dockR = if (dockInnerMode) (shelfRect.right / width.toFloat()).coerceIn(dockL + 0.05f, 1f) else 1f
            val dockSpanX = (dockR - dockL).coerceAtLeast(0.05f)
            if (dockInnerMode) {
                if (p.x < dockL - 0.02f) p.x += dockSpanX + 0.04f
                if (p.x > dockR + 0.02f) p.x -= dockSpanX + 0.04f
            } else {
                if (p.x < -0.04f) p.x += 1.08f
                if (p.x > 1.04f) p.x -= 1.08f
            }

            if (isNonFallingScene) {
                val originY = if (dockInnerMode) {
                    val innerPileH = min(shelfRect.height() * 0.35f, shelfPileH)
                    ((shelfRect.bottom - innerPileH * 0.5f) / height.toFloat()).coerceIn(0.1f, 0.99f)
                } else {
                    (1f - cfg.sceneOriginBottomRatio.coerceIn(0f, 0.80f)).coerceIn(0.15f, 0.98f)
                }
                val spreadMax = if (dockInnerMode) {
                    ((shelfRect.height() * 0.85f) / height.toFloat()).coerceAtLeast(0.04f)
                } else {
                    cfg.sceneSpreadRatio.coerceIn(0.05f, 1.0f)
                }
                val minZoneY = if (dockInnerMode) {
                    (shelfRect.top / height.toFloat()).coerceIn(0.02f, originY - 0.02f)
                } else {
                    (originY - spreadMax).coerceAtLeast(0.02f)
                }
                val isCreature = cfg.particlePreset == ParticlePreset.FIREFLY ||
                    cfg.particlePreset == ParticlePreset.BUTTERFLY ||
                    cfg.particlePreset == ParticlePreset.KOI_POND ||
                    cfg.particlePreset == ParticlePreset.JELLYFISH
                if (isCreature && !p.isDying) {
                    p.lifeAge = (p.lifeAge + dt * (0.65f + speedScale * 0.35f)).coerceAtMost(p.lifeMax * 0.45f)
                } else {
                    p.lifeAge += dt * (0.65f + speedScale * 0.35f)
                }

                val canCollideDock = dockInnerMode &&
                    cfg.particlePreset != ParticlePreset.AURORA_STAR
                val hitTopEdge = canCollideDock && !p.isDying && p.lifeAge > 0.25f && p.y < minZoneY && p.vy < 0f
                val hitBotEdge = canCollideDock && !p.isDying && p.lifeAge > 0.25f && p.y > originY && p.vy > 0f &&
                    cfg.particlePreset != ParticlePreset.BUBBLE &&
                    cfg.particlePreset != ParticlePreset.JELLYFISH
                val hitDockBoundary = hitTopEdge || hitBotEdge

                if (hitDockBoundary) {
                    spawnPulseOnly(
                        p,
                        (p.x.coerceIn(dockL, dockR) * width),
                        (p.y.coerceIn(minZoneY, originY) * height),
                        density,
                        hitPile = hitBotEdge
                    )
                    if (isCreature) {
                        p.isDying = true
                        p.lifeAge = max(p.lifeAge, p.lifeMax * 0.74f)
                    }
                } else if (cfg.particlePreset == ParticlePreset.BUBBLE && p.lifeAge > 0.25f &&
                    ((p.spawnY - p.y) >= spreadMax || p.y < minZoneY - 0.02f)
                ) {
                    spawnPulseOnly(p, (p.x.coerceIn(dockL, dockR) * width), (p.y.coerceIn(0.02f, 0.98f) * height), density, hitPile = false)
                }

                val instantBoundaryRespawn = hitDockBoundary && !isCreature
                val shouldRespawn = instantBoundaryRespawn || when (cfg.particlePreset) {
                    ParticlePreset.BUBBLE -> p.lifeAge >= p.lifeMax || (p.spawnY - p.y) >= spreadMax || p.y < minZoneY - 0.02f
                    ParticlePreset.AURORA_STAR -> {
                        if (p.variant == 1) (p.lifeAge >= p.lifeMax || p.y > originY || p.x > dockR + 0.03f)
                        else p.lifeAge >= p.lifeMax
                    }
                    else -> if (isCreature) (p.isDying && p.lifeAge >= p.lifeMax) else p.lifeAge >= p.lifeMax
                }

                if (shouldRespawn) {
                    p.isDying = false
        p.sideCollideCooldown = 0f
                    p.lifeMax = 3.2f + Random.nextFloat() * 4.2f
                    p.lifeAge = 0f
                    p.z = 0.35f + Random.nextFloat() * 0.65f
                    p.phase = Random.nextFloat() * 6.28f
                    p.flipPhase = Random.nextFloat() * 6.28f
                    p.landDepthFrac = 0.05f + Random.nextFloat() * 0.85f
                    p.variant = if (p.z > 0.65f && Random.nextFloat() > 0.45f) 1 else 0
                    val dockSpawnX = if (shelfActive && !dockInnerMode && Random.nextFloat() < 0.72f) {
                        val sl = (shelfRect.left / width.toFloat()).coerceIn(0f, 1f)
                        val sr = (shelfRect.right / width.toFloat()).coerceIn(sl + 0.05f, 1f)
                        sl + Random.nextFloat() * (sr - sl)
                    } else {
                        dockL + Random.nextFloat() * dockSpanX
                    }
                    when (cfg.particlePreset) {
                        ParticlePreset.BUBBLE -> {
                            p.x = dockSpawnX
                            p.y = (originY + (Random.nextFloat() - 0.5f) * 0.015f).coerceIn(minZoneY, 0.98f)
                            p.spawnY = p.y
                            p.vx = (Random.nextFloat() - 0.5f) * 0.04f
                            p.vy = -(0.055f + p.z * 0.075f) * speedScale
                        }
                        ParticlePreset.KOI_POND -> {
                            val fromLeft = p.landDepthFrac < 0.48f
                            p.x = if (fromLeft) dockL + Random.nextFloat() * dockSpanX * 0.25f else dockR - Random.nextFloat() * dockSpanX * 0.25f
                            val u = Random.nextFloat()
                            p.y = (originY - (u * u) * (originY - minZoneY)).coerceIn(minZoneY, 0.97f)
                            p.spawnY = originY
                            p.vx = (if (fromLeft) 1f else -1f) * (0.075f + p.z * 0.085f) * speedScale
                            p.vy = (Random.nextFloat() - 0.5f) * 0.025f
                        }
                        ParticlePreset.AURORA_STAR -> {
                            if (p.variant == 1) {
                                p.x = dockL + Random.nextFloat() * dockSpanX * 0.72f
                                p.y = minZoneY + Random.nextFloat() * ((originY - minZoneY) * 0.35f)
                                p.spawnY = p.y
                                p.vx = 0.24f + Random.nextFloat() * 0.16f
                                p.vy = 0.18f + Random.nextFloat() * 0.11f
                            } else {
                                p.x = dockL + Random.nextFloat() * dockSpanX
                                p.y = minZoneY + Random.nextFloat() * (originY - minZoneY).coerceAtLeast(0.02f)
                                p.spawnY = p.y
                                p.vx = 0f
                                p.vy = 0f
                            }
                        }
                        else -> {
                            // FIREFLY, BUTTERFLY, JELLYFISH:
                            p.x = dockSpawnX
                            p.y = if (dockInnerMode) {
                                minZoneY + Random.nextFloat() * (originY - minZoneY).coerceAtLeast(0.02f)
                            } else {
                                (originY - Random.nextFloat() * (originY - minZoneY) * 0.18f).coerceIn(minZoneY, 0.97f)
                            }
                            p.spawnY = originY
                        }
                    }
                } else if (!dockInnerMode && cfg.particlePreset != ParticlePreset.BUBBLE && cfg.particlePreset != ParticlePreset.AURORA_STAR) {
                    val pxOuter = p.x.coerceIn(0f, 1f) * width
                    val pyOuter = p.y * height
                    val hitOuterShelf = shelfActive && !p.isDying && p.lifeAge > 0.25f &&
                        pxOuter in shelfRect.left..shelfRect.right &&
                        pyOuter in shelfRect.top..shelfRect.bottom
                    if (hitOuterShelf) {
                        spawnPulseOnly(p, pxOuter, pyOuter, density, hitPile = false)
                        p.isDying = true
                        p.lifeAge = max(p.lifeAge, p.lifeMax * 0.72f)
                    } else if (!p.isDying && p.lifeAge > 0.25f && (p.y < minZoneY || p.y > originY)) {
                        if (p.y > originY) {
                            spawnPulseOnly(p, pxOuter, originY * height, density, hitPile = true)
                        }
                        p.isDying = true
                        p.lifeAge = max(p.lifeAge, p.lifeMax * 0.72f)
                    }
                }
                continue
            }

            if (dockInnerMode) {
                val xPxInner = p.x.coerceIn(dockL, dockR) * width
                val dockTop = (shelfRect.top / height.toFloat()).coerceIn(0f, 0.98f)
                val dockFloorPx = computeInnerDockSurfaceY(
                    xPx = xPxInner,
                    rect = shelfRect,
                    cornerPx = shelfCornerPx,
                    pileH = shelfPileH,
                    style = cfg.stackStyle,
                    density = density,
                    convex = cfg.stackCornerConvex
                )
                val hitPile = cfg.stackStyle == ParticleStackStyle.NATURAL_PILE || cfg.stackStyle == ParticleStackStyle.EDGE_GLOW
                val effectiveFloorPx = if (hitPile) (dockFloorPx + 3.5f * density).coerceAtMost(shelfRect.bottom - 2f * density) else dockFloorPx
                val dockFloorNorm = (effectiveFloorPx / height.toFloat()).coerceIn(dockTop + 0.01f, 0.99f)
                if (p.y < dockTop - 0.02f) {
                    p.y = dockTop + Random.nextFloat() * (dockFloorNorm - dockTop)
                }
                if (p.y >= dockFloorNorm) {
                    if (cfg.stackStyle != ParticleStackStyle.NONE) {
                        spawnSettledAndPulse(p, xPxInner, effectiveFloorPx, density, onShelf = true, hitPile = hitPile)
                    } else {
                        spawnPulseOnly(p, xPxInner, effectiveFloorPx, density, hitPile = false)
                    }
                    if (!hitPile && cfg.particlePreset == ParticlePreset.SNOW) {
                        // Subtle glass contact glint already emitted; respawn cleanly
                    }
                    respawnFalling(p, initialScatter = false)
                    p.x = dockL + Random.nextFloat() * dockSpanX
                    p.y = dockTop - Random.nextFloat() * 0.02f
                }
                continue
            }

            val curXPx = p.x.coerceIn(0f, 1f) * width
            val curYPx = p.y * height
            if (shelfActive && curYPx in (shelfRect.top + shelfCornerPx * 0.45f)..shelfRect.bottom) {
                val nearLeftGap = shelfRect.left < 28f * density
                val nearRightGap = (width - shelfRect.right) < 28f * density
                val noBouncePreset = cfg.particlePreset == ParticlePreset.SNOW ||
                    cfg.particlePreset == ParticlePreset.PETAL ||
                    cfg.particlePreset == ParticlePreset.DUST
                if (prevXPx <= shelfRect.left + 14f * density && curXPx >= shelfRect.left && p.vx >= -0.005f) {
                    if (p.sideCollideCooldown <= 0f) {
                        spawnPulseOnly(p, shelfRect.left, curYPx, density, hitPile = false)
                        p.sideCollideCooldown = 0.22f
                    }
                    p.vx = if (nearLeftGap || noBouncePreset) 0f else -kotlin.math.abs(p.vx) * 0.25f
                    p.x = ((shelfRect.left - 2.5f * density) / width).coerceIn(0f, 1f)
                } else if (prevXPx >= shelfRect.right - 14f * density && curXPx <= shelfRect.right && p.vx <= 0.005f) {
                    if (p.sideCollideCooldown <= 0f) {
                        spawnPulseOnly(p, shelfRect.right, curYPx, density, hitPile = false)
                        p.sideCollideCooldown = 0.22f
                    }
                    p.vx = if (nearRightGap || noBouncePreset) 0f else kotlin.math.abs(p.vx) * 0.25f
                    p.x = ((shelfRect.right + 2.5f * density) / width).coerceIn(0f, 1f)
                }
            }
            val xPx = p.x.coerceIn(0f, 1f) * width
            if (shelfActive && xPx in shelfRect.left..shelfRect.right) {
                val flatLeft = shelfRect.left + shelfCornerPx
                val flatRight = shelfRect.right - shelfCornerPx
                if (xPx in flatLeft..flatRight) {
                    val shelfSurfaceY = computeShelfSurfaceY(
                        xPx = xPx,
                        rect = shelfRect,
                        cornerPx = shelfCornerPx,
                        pileH = shelfPileH,
                        style = cfg.stackStyle,
                        density = density,
                        convex = cfg.stackCornerConvex
                    )
                    val hitPile = cfg.stackStyle == ParticleStackStyle.NATURAL_PILE && shelfSurfaceY < shelfRect.top - 1.5f * density
                    val collideY = if (hitPile) (shelfSurfaceY + 3.5f * density).coerceAtMost(shelfRect.top + 1.5f * density) else shelfSurfaceY
                    if (prevYPx <= collideY + 14f * density && curYPx >= collideY) {
                        if (cfg.stackStyle != ParticleStackStyle.NONE) {
                            spawnSettledAndPulse(p, xPx, collideY, density, onShelf = true, hitPile = hitPile)
                        } else {
                            spawnPulseOnly(p, xPx, collideY, density, hitPile = hitPile)
                        }
                        respawnFalling(p, initialScatter = false)
                        continue
                    }
                } else if (shelfCornerPx > 1f) {
                    // Rounded corner zone: bare glass arc -> hitPile = false
                    val dx = if (xPx < flatLeft) (flatLeft - xPx) else (xPx - flatRight)
                    val arcDy = kotlin.math.sqrt((shelfCornerPx * shelfCornerPx - dx * dx).coerceAtLeast(0f))
                    val arcTopY = (shelfRect.top + shelfCornerPx) - arcDy
                    if (prevYPx <= arcTopY + 14f * density && curYPx >= arcTopY) {
                        spawnPulseOnly(p, xPx, arcTopY, density, hitPile = false)
                        respawnFalling(p, initialScatter = false)
                        continue
                    }
                }
            }

            val (ridgeTopY, bottomY) = computeTopAndBottomY(
                normX = p.x.coerceIn(0f, 1f),
                width = width,
                height = height,
                stackHeightPx = stackHeightPx,
                cornerR = cornerR,
                convex = cfg.stackCornerConvex,
                style = cfg.stackStyle,
                density = density
            )
            val floorNormY = if (cfg.stackStyle == ParticleStackStyle.NONE) 1.04f else (ridgeTopY / height.toFloat())

            if (p.y >= floorNormY) {
                if (cfg.stackStyle != ParticleStackStyle.NONE) {
                    spawnSettledAndPulse(p, p.x.coerceIn(0f, 1f) * width, ridgeTopY, density)
                }
                respawnFalling(p, initialScatter = false)
            }
        }
    }

    private fun ensureSpritesForPreset(preset: ParticlePreset) {
        if (cachedPreset == preset && spriteA != null) return
        cachedPreset = preset
        spriteA?.recycle()
        spriteB?.recycle()
        spriteA = null
        spriteB = null

        when (preset) {
            ParticlePreset.SNOW -> {
                spriteA = bakeSnowBokehSprite(soft = true)
                spriteB = bakeSnowBokehSprite(soft = false)
            }
            ParticlePreset.PETAL -> {
                spriteA = bakePetalSprite(warmTint = false)
                spriteB = bakePetalSprite(warmTint = true)
            }
            ParticlePreset.DUST -> {
                spriteA = bakeDustSprite()
                spriteB = null
            }
            ParticlePreset.SPARK -> {
                spriteA = bakeSparkSprite()
                spriteB = null
            }
            ParticlePreset.FIREFLY -> {
                spriteA = bakeFireflySprite(warm = false)
                spriteB = bakeFireflySprite(warm = true)
            }
            ParticlePreset.KOI_POND -> {
                spriteA = bakeKoiFishSprite(golden = false)
                spriteB = bakeKoiFishSprite(golden = true)
            }
            ParticlePreset.BUBBLE -> {
                spriteA = bakeBubbleSprite(lavender = false)
                spriteB = bakeBubbleSprite(lavender = true)
            }
            ParticlePreset.AURORA_STAR -> {
                spriteA = bakeAuroraStarSprite(shooting = false)
                spriteB = bakeAuroraStarSprite(shooting = true)
            }
            ParticlePreset.BUTTERFLY -> {
                butterflySprites = Array(6) { idx -> bakeButterflySprite(idx) }
                spriteA = butterflySprites[0]
                spriteB = butterflySprites[1]
            }
            ParticlePreset.JELLYFISH -> {
                spriteA = bakeJellyfishSprite(violet = false)
                spriteB = bakeJellyfishSprite(violet = true)
            }
            ParticlePreset.OFF -> Unit
        }
    }

    private fun bakeFireflySprite(warm: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val core = if (warm) Color.argb(255, 255, 245, 165) else Color.argb(255, 225, 255, 155)
        val mid = if (warm) Color.argb(185, 255, 208, 82) else Color.argb(185, 148, 245, 110)
        val edge = if (warm) Color.argb(0, 220, 160, 40) else Color.argb(0, 80, 210, 85)
        p.shader = RadialGradient(
            spriteHalf, spriteHalf, spriteHalf * 0.92f,
            intArrayOf(Color.WHITE, core, mid, edge),
            floatArrayOf(0f, 0.20f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(spriteHalf, spriteHalf, spriteHalf * 0.92f, p)
        return bmp
    }

    private fun bakeKoiFishSprite(golden: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = spriteHalf
        val cy = spriteHalf
        val bodyPath = Path().apply {
            moveTo(cx + 42f, cy)
            cubicTo(cx + 26f, cy - 20f, cx - 10f, cy - 18f, cx - 34f, cy - 5f)
            lineTo(cx - 54f, cy - 18f)
            cubicTo(cx - 46f, cy - 4f, cx - 46f, cy + 4f, cx - 54f, cy + 18f)
            lineTo(cx - 34f, cy + 5f)
            cubicTo(cx - 10f, cy + 18f, cx + 26f, cy + 20f, cx + 42f, cy)
            close()
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - 50f, cy - 18f, cx + 42f, cy + 18f,
                if (golden) Color.rgb(255, 222, 92) else Color.rgb(255, 248, 240),
                if (golden) Color.rgb(245, 148, 42) else Color.rgb(242, 92, 52),
                Shader.TileMode.CLAMP
            )
        }
        c.drawPath(bodyPath, bodyPaint)
        val spotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (golden) Color.argb(180, 255, 245, 195) else Color.argb(215, 238, 68, 36)
        }
        c.drawOval(cx - 6f, cy - 10f, cx + 18f, cy + 7f, spotPaint)
        val finPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(165, 255, 245, 235)
        }
        c.drawOval(cx - 4f, cy - 24f, cx + 14f, cy - 10f, finPaint)
        c.drawOval(cx - 4f, cy + 10f, cx + 14f, cy + 24f, finPaint)
        return bmp
    }

    private fun bakeBubbleSprite(lavender: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rad = spriteHalf * 0.82f
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                spriteHalf, spriteHalf, rad,
                intArrayOf(
                    Color.argb(12, 255, 255, 255),
                    Color.argb(38, 200, 242, 255),
                    if (lavender) Color.argb(145, 222, 195, 255) else Color.argb(145, 168, 238, 255),
                    Color.argb(0, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.65f, 0.92f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(spriteHalf, spriteHalf, rad, fillPaint)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f
            color = if (lavender) Color.argb(200, 235, 212, 255) else Color.argb(200, 205, 246, 255)
        }
        c.drawCircle(spriteHalf, spriteHalf, rad * 0.90f, rimPaint)
        val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
        }
        c.drawOval(spriteHalf - rad * 0.52f, spriteHalf - rad * 0.58f, spriteHalf - rad * 0.16f, spriteHalf - rad * 0.28f, specPaint)
        return bmp
    }

    private fun bakeAuroraStarSprite(shooting: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (shooting) {
            val tailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 6f
                shader = LinearGradient(
                    spriteHalf - 52f, spriteHalf - 52f, spriteHalf, spriteHalf,
                    Color.argb(0, 180, 215, 255),
                    Color.argb(245, 255, 248, 220),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawLine(spriteHalf - 52f, spriteHalf - 52f, spriteHalf, spriteHalf, tailPaint)
        }
        val aura = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                spriteHalf, spriteHalf, spriteHalf * 0.88f,
                intArrayOf(
                    Color.argb(245, 255, 255, 255),
                    if (shooting) Color.argb(150, 255, 228, 160) else Color.argb(150, 175, 208, 255),
                    Color.argb(0, 130, 160, 255)
                ),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(spriteHalf, spriteHalf, spriteHalf * 0.88f, aura)
        val starPath = Path().apply {
            val rLong = spriteHalf * 0.78f
            val rShort = spriteHalf * 0.16f
            moveTo(spriteHalf, spriteHalf - rLong)
            lineTo(spriteHalf + rShort, spriteHalf - rShort)
            lineTo(spriteHalf + rLong, spriteHalf)
            lineTo(spriteHalf + rShort, spriteHalf + rShort)
            lineTo(spriteHalf, spriteHalf + rLong)
            lineTo(spriteHalf - rShort, spriteHalf + rShort)
            lineTo(spriteHalf - rLong, spriteHalf)
            lineTo(spriteHalf - rShort, spriteHalf - rShort)
            close()
        }
        c.drawPath(starPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        return bmp
    }

    private fun bakeButterflySprite(paletteIdx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = spriteHalf
        val cy = spriteHalf
        val (cTop, cBot) = when (paletteIdx % 6) {
            0 -> Color.argb(235, 145, 222, 255) to Color.argb(225, 128, 162, 255) // Morpho blue
            1 -> Color.argb(235, 255, 195, 222) to Color.argb(225, 255, 138, 178) // Sakura pink
            2 -> Color.argb(235, 255, 206, 112) to Color.argb(225, 244, 126, 54)  // Monarch gold-orange
            3 -> Color.argb(235, 255, 244, 145) to Color.argb(225, 244, 198, 64)  // Sunny yellow
            4 -> Color.argb(235, 222, 185, 255) to Color.argb(225, 168, 118, 242) // Lavender violet
            else -> Color.argb(235, 152, 248, 218) to Color.argb(225, 76, 196, 168) // Mint-cyan
        }
        val wingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - 48f, cy - 42f, cx + 48f, cy + 42f,
                cTop,
                cBot,
                Shader.TileMode.CLAMP
            )
        }
        val leftTop = Path().apply {
            moveTo(cx - 2f, cy - 4f)
            cubicTo(cx - 28f, cy - 48f, cx - 56f, cy - 26f, cx - 34f, cy + 2f)
            close()
        }
        val rightTop = Path().apply {
            moveTo(cx + 2f, cy - 4f)
            cubicTo(cx + 28f, cy - 48f, cx + 56f, cy - 26f, cx + 34f, cy + 2f)
            close()
        }
        val leftBot = Path().apply {
            moveTo(cx - 2f, cy + 2f)
            cubicTo(cx - 38f, cy + 6f, cx - 36f, cy + 42f, cx - 6f, cy + 26f)
            close()
        }
        val rightBot = Path().apply {
            moveTo(cx + 2f, cy + 2f)
            cubicTo(cx + 38f, cy + 6f, cx + 36f, cy + 42f, cx + 6f, cy + 26f)
            close()
        }
        c.drawPath(leftTop, wingPaint)
        c.drawPath(rightTop, wingPaint)
        c.drawPath(leftBot, wingPaint)
        c.drawPath(rightBot, wingPaint)
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 250, 245)
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
        }
        c.drawLine(cx, cy - 18f, cx, cy + 20f, bodyPaint)
        return bmp
    }

    private fun bakeJellyfishSprite(violet: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cx = spriteHalf
        val cy = spriteHalf - 10f
        val bellPath = Path().apply {
            moveTo(cx - 34f, cy + 6f)
            cubicTo(cx - 34f, cy - 36f, cx + 34f, cy - 36f, cx + 34f, cy + 6f)
            cubicTo(cx + 18f, cy + 12f, cx - 18f, cy + 12f, cx - 34f, cy + 6f)
            close()
        }
        val bellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy - 8f, 42f,
                intArrayOf(
                    Color.argb(245, 235, 252, 255),
                    if (violet) Color.argb(195, 205, 148, 255) else Color.argb(195, 92, 228, 255),
                    Color.argb(60, 60, 155, 255)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawPath(bellPath, bellPaint)
        val tentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.0f
            strokeCap = Paint.Cap.ROUND
            color = if (violet) Color.argb(175, 222, 178, 255) else Color.argb(175, 140, 240, 255)
        }
        for (t in -2..2) {
            val sx = cx + t * 11f
            val tp = Path().apply {
                moveTo(sx, cy + 8f)
                cubicTo(sx - 6f, cy + 26f, sx + 7f, cy + 40f, sx - 2f, cy + 56f)
            }
            c.drawPath(tp, tentPaint)
        }
        return bmp
    }

    private fun bakeSnowBokehSprite(soft: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val radius = if (soft) spriteHalf * 0.90f else spriteHalf * 0.78f
        p.shader = RadialGradient(
            spriteHalf, spriteHalf, radius,
            if (soft) {
                intArrayOf(
                    Color.argb(235, 255, 255, 255),
                    Color.argb(175, 245, 250, 255),
                    Color.argb(55, 225, 240, 255),
                    Color.argb(0, 215, 235, 255)
                )
            } else {
                intArrayOf(
                    Color.argb(255, 255, 255, 255),
                    Color.argb(225, 248, 252, 255),
                    Color.argb(95, 230, 242, 255),
                    Color.argb(0, 215, 235, 255)
                )
            },
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(spriteHalf, spriteHalf, radius, p)
        if (!soft) {
            val crystalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(190, 255, 255, 255)
                strokeWidth = 3.2f
                strokeCap = Paint.Cap.ROUND
            }
            val armR = spriteHalf * 0.56f
            for (k in 0 until 3) {
                val a = k * (PI / 3.0)
                val dx = (cos(a) * armR).toFloat()
                val dy = (sin(a) * armR).toFloat()
                c.drawLine(spriteHalf - dx, spriteHalf - dy, spriteHalf + dx, spriteHalf + dy, crystalPaint)
            }
        }
        return bmp
    }

    private fun bakePetalSprite(warmTint: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val path = Path().apply {
            moveTo(0f, -0.82f)
            lineTo(-0.14f, -0.96f)
            cubicTo(-0.78f, -0.86f, -0.84f, 0.25f, 0f, 0.92f)
            cubicTo(0.84f, 0.25f, 0.78f, -0.86f, 0.14f, -0.96f)
            close()
        }
        val m = Matrix().apply {
            postScale(spriteHalf * 0.68f, spriteHalf * 0.78f)
            postTranslate(spriteHalf, spriteHalf)
        }
        path.transform(m)

        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            val topColor = if (warmTint) Color.argb(230, 255, 236, 242) else Color.argb(230, 255, 246, 250)
            val botColor = if (warmTint) Color.argb(215, 255, 168, 198) else Color.argb(215, 255, 185, 212)
            shader = LinearGradient(0f, 16f, 0f, spriteSize - 16f, topColor, botColor, Shader.TileMode.CLAMP)
            maskFilter = BlurMaskFilter(4.5f, BlurMaskFilter.Blur.NORMAL)
        }
        c.drawPath(path, p)
        return bmp
    }

    private fun bakeDustSprite(): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                spriteHalf, spriteHalf, spriteHalf * 0.88f,
                intArrayOf(
                    Color.argb(255, 255, 250, 232),
                    Color.argb(160, 255, 232, 175),
                    Color.argb(50, 255, 212, 130),
                    Color.argb(0, 255, 200, 110)
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(spriteHalf, spriteHalf, spriteHalf * 0.88f, p)
        return bmp
    }

    private fun bakeSparkSprite(): Bitmap {
        val bmp = Bitmap.createBitmap(spriteSize, spriteSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                spriteHalf, spriteHalf, spriteHalf * 0.88f,
                intArrayOf(
                    Color.argb(255, 255, 252, 228),
                    Color.argb(225, 255, 195, 85),
                    Color.argb(110, 255, 120, 30),
                    Color.argb(0, 255, 80, 10)
                ),
                floatArrayOf(0f, 0.25f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawCircle(spriteHalf, spriteHalf, spriteHalf * 0.88f, glow)
        return bmp
    }

    companion object {
        private const val LIQUID_GLASS_AGSL = """
uniform shader uBackground;
uniform shader uBackgroundPrev;
uniform float uTransition;
uniform float2 uCenter;
uniform float2 uHalfSize;
uniform float uCornerRadius;
uniform float uLightAngle;
uniform float uDensity;
uniform int uDockStyle;
uniform float uTintOpacity;
uniform float uBlurIntensity;
uniform float uRefraction;
uniform float uDispersion;
uniform float uRimIntensity;
uniform float uUnlockAlpha;
uniform float uAmbientTint;
uniform float uGrainStrength;
uniform float uShadowOpacity;
uniform float uSwipeBloom;
uniform float uSwipePosX;
uniform float uAdaptiveBrightness;
uniform float uCustomTintEnabled;
uniform float3 uCustomTintColor;
uniform float uAutoWallpaperTint;

float sdSquircle(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float2 squircleNormal(float2 p, float2 b, float r) {
    float e = 1.0;
    float dx = sdSquircle(p + float2(e, 0.0), b, r) - sdSquircle(p - float2(e, 0.0), b, r);
    float dy = sdSquircle(p + float2(0.0, e), b, r) - sdSquircle(p - float2(0.0, e), b, r);
    return normalize(float2(dx, dy) + float2(0.0001));
}

half3 sampleBg(float2 uv) {
    half3 cCur = uBackground.eval(uv).rgb;
    if (uTransition >= 0.999) return cCur;
    half3 cPrev = uBackgroundPrev.eval(uv).rgb;
    return mix(cPrev, cCur, half(uTransition));
}

half3 sampleSoftBlur(float2 uv, float blurPx) {
    if (blurPx <= 0.5) return sampleBg(uv);
    half3 acc = sampleBg(uv) * 2.0;
    acc += sampleBg(uv + float2(blurPx, 0.0));
    acc += sampleBg(uv - float2(blurPx, 0.0));
    acc += sampleBg(uv + float2(0.0, blurPx));
    acc += sampleBg(uv - float2(0.0, blurPx));
    return acc / 6.0;
}

half3 sample9TapBlur(float2 uv, float blurPx) {
    if (blurPx <= 0.5) return sampleBg(uv);
    half3 acc = sampleBg(uv) * 2.0;
    float r1 = blurPx * 0.40;
    float r2 = blurPx * 0.78;
    float r3 = blurPx * 1.18;
    acc += sampleBg(uv + float2(r1, r1));
    acc += sampleBg(uv + float2(-r1, r1));
    acc += sampleBg(uv + float2(r1, -r1));
    acc += sampleBg(uv + float2(-r1, -r1));
    acc += sampleBg(uv + float2(r2, 0.0));
    acc += sampleBg(uv + float2(-r2, 0.0));
    acc += sampleBg(uv + float2(0.0, r2));
    acc += sampleBg(uv + float2(0.0, -r2));
    acc += sampleBg(uv + float2(r2 * 0.7, r2 * 0.7)) * 0.85;
    acc += sampleBg(uv + float2(-r2 * 0.7, r2 * 0.7)) * 0.85;
    acc += sampleBg(uv + float2(r2 * 0.7, -r2 * 0.7)) * 0.85;
    acc += sampleBg(uv + float2(-r2 * 0.7, -r2 * 0.7)) * 0.85;
    acc += sampleBg(uv + float2(r3, r3 * 0.42)) * 0.65;
    acc += sampleBg(uv + float2(-r3, r3 * 0.42)) * 0.65;
    acc += sampleBg(uv + float2(r3 * 0.42, -r3)) * 0.65;
    acc += sampleBg(uv + float2(-r3 * 0.42, -r3)) * 0.65;
    return acc / 16.0;
}

float hashGrain(float2 p) {
    return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - uCenter;
    float d = sdSquircle(p, uHalfSize, uCornerRadius);

    // Outside glass: soft ambient drop shadow (stronger for THICK_ACRYLIC = 5)
    if (d > 1.5 * uDensity) {
        if (uDockStyle == 5) {
            // Acrylic thick bottom bevel check
            float dThick = sdSquircle(p - float2(0.0, 3.8 * uDensity), uHalfSize, uCornerRadius);
            if (dThick <= 0.0 && p.y > 0.0) {
                half3 bevelBg = sampleSoftBlur(fragCoord, 2.0 * uDensity);
                half3 bevelCol = mix(bevelBg, half3(0.95, 0.98, 1.0), half(0.65 * uRimIntensity));
                float bAlpha = smoothstep(1.5 * uDensity, -0.5 * uDensity, dThick) * uUnlockAlpha;
                return half4(bevelCol * half(bAlpha), half(bAlpha));
            }
        }
        float shadowY = (uDockStyle == 5) ? 7.0 * uDensity : 4.5 * uDensity;
        float shadowMul = clamp(uShadowOpacity, 0.0, 0.65);
        float ds = sdSquircle(p - float2(0.0, shadowY), uHalfSize, uCornerRadius);
        float shadowAlpha = smoothstep(20.0 * uDensity, 0.0, max(ds, 0.0)) * shadowMul * uUnlockAlpha;
        return half4(0.0, 0.0, 0.0, half(shadowAlpha));
    }

    float2 n = squircleNormal(p, uHalfSize, uCornerRadius);
    float minSide = min(uHalfSize.x, uHalfSize.y);
    float borderBand = max(12.0 * uDensity, minSide * 0.16);
    float edgeT = clamp(1.0 - max(-d, 0.0) / borderBand, 0.0, 1.0);
    float lensCurve = edgeT * edgeT;
    float theta = atan(n.y, n.x);
    float spec1 = pow(max(0.0, cos(theta - uLightAngle)), 5.0);
    float spec2 = pow(max(0.0, cos(theta - uLightAngle - 3.14159)), 6.0) * 0.45;
    float specFlow = clamp((0.18 + 0.82 * spec1 + 0.35 * spec2) * uRimIntensity, 0.0, 1.0);

    half3 glassColor = half3(0.0);
    float normY = p.y / max(uHalfSize.y, 1.0);
    float domeGlow = smoothstep(0.35, -1.0, normY) * 0.06 * uRimIntensity;

    if (uDockStyle == 0) {
        // 0: iOS 26 LIQUID_GLASS - crystal-clear center, smooth 18% edge convex lens refraction + RGB dispersion + crisp specular rim
        float2 shift = n * (lensCurve * 34.0 * uDensity * uRefraction);
        float disp = pow(edgeT, 1.9) * 8.0 * uDensity * uDispersion;
        half3 baseC = sample9TapBlur(fragCoord - shift, uBlurIntensity * 14.0 * uDensity);
        half r = (disp > 0.1) ? sampleBg(fragCoord - shift + n * disp).r : baseC.r;
        half b = (disp > 0.1) ? sampleBg(fragCoord - shift - n * disp).b : baseC.b;
        glassColor = half3(mix(baseC.r, r, half(0.92)), baseC.g, mix(baseC.b, b, half(0.92)));
        glassColor = mix(glassColor, half3(0.96, 0.99, 1.0), half(clamp(uTintOpacity + pow(edgeT, 2.2) * 0.14, 0.0, 0.65)));
        float rimMask = smoothstep(2.2 * uDensity, 0.0, abs(d));
        glassColor = mix(glassColor, half3(1.0, 1.0, 1.0), half(rimMask * specFlow));
    } else if (uDockStyle == 1) {
        // 1: CRYSTAL_WATER - clear center with smooth edge water-drop refraction + caustic opposite-light glow
        float2 shift = n * (pow(edgeT, 1.45) * 38.0 * uDensity * uRefraction);
        float disp = pow(edgeT, 2.0) * 6.0 * uDensity * uDispersion;
        half3 baseC = sample9TapBlur(fragCoord - shift, uBlurIntensity * 10.0 * uDensity);
        half r = (disp > 0.1) ? sampleBg(fragCoord - shift + n * disp).r : baseC.r;
        half b = (disp > 0.1) ? sampleBg(fragCoord - shift - n * disp).b : baseC.b;
        glassColor = half3(r, baseC.g, b);
        float caustic = pow(max(0.0, cos(theta - uLightAngle - 3.14159)), 4.0) * pow(edgeT, 1.5) * 0.24 * uRimIntensity;
        glassColor += half3(0.85, 0.95, 1.0) * half(caustic + domeGlow);
        glassColor = mix(glassColor, half3(0.92, 0.98, 1.0), half(clamp(uTintOpacity, 0.0, 0.45)));
        float rimMask = smoothstep(2.2 * uDensity, 0.0, abs(d));
        glassColor = mix(glassColor, half3(1.0, 1.0, 1.0), half(rimMask * specFlow));
    } else if (uDockStyle == 2) {
        // 2: AURORA_IRIDESCENT - thin-film interference cyan/violet/rose sheen + ambient harmony
        float2 shift = n * (lensCurve * 26.0 * uDensity * uRefraction);
        float disp = pow(edgeT, 1.8) * 7.5 * uDensity * uDispersion;
        half3 baseC = sample9TapBlur(fragCoord - shift, uBlurIntensity * 16.0 * uDensity);
        half r = (disp > 0.1) ? sampleBg(fragCoord - shift + n * disp).r : baseC.r;
        half b = (disp > 0.1) ? sampleBg(fragCoord - shift - n * disp).b : baseC.b;
        glassColor = half3(r, baseC.g, b);
        float filmPhase = (p.x / max(uHalfSize.x, 1.0)) * 2.4 + (p.y / max(uHalfSize.y, 1.0)) * 1.1 - uLightAngle * 0.9;
        half3 aurora = half3(
            half(0.45 + 0.35 * sin(filmPhase + 0.5)),
            half(0.60 + 0.30 * sin(filmPhase + 2.3)),
            half(0.68 + 0.30 * sin(filmPhase + 4.1))
        );
        glassColor = mix(glassColor, aurora, half(clamp(uTintOpacity + edgeT * 0.14, 0.0, 0.48)));
        glassColor = mix(glassColor, sampleBg(uCenter), half(clamp(uAmbientTint * 0.5, 0.0, 0.25)));
        float rimMask = smoothstep(2.4 * uDensity, 0.0, abs(d));
        glassColor = mix(glassColor, aurora * half(1.25), half(rimMask * clamp(specFlow, 0.0, 1.0)));
    } else if (uDockStyle == 3) {
        // 3: WARM_AMBER_GLASS - champagne/amber optical glass + golden catchlight
        float2 shift = n * (lensCurve * 24.0 * uDensity * uRefraction);
        float disp = pow(edgeT, 2.0) * 5.0 * uDensity * uDispersion;
        half3 baseC = sample9TapBlur(fragCoord - shift, uBlurIntensity * 16.0 * uDensity);
        half r = (disp > 0.1) ? sampleBg(fragCoord - shift + n * disp).r : baseC.r;
        half b = (disp > 0.1) ? sampleBg(fragCoord - shift - n * disp).b : baseC.b;
        glassColor = half3(r, baseC.g, b);
        glassColor = mix(glassColor, half3(0.95, 0.78, 0.52), half(clamp(uTintOpacity + edgeT * 0.10, 0.0, 0.60)));
        glassColor += half3(0.10, 0.07, 0.02) * half(domeGlow * 5.0);
        float rimMask = smoothstep(2.4 * uDensity, 0.0, abs(d));
        glassColor = mix(glassColor, half3(1.0, 0.93, 0.78), half(rimMask * specFlow));
    } else if (uDockStyle == 4) {
        // 4: SMOKED_OBSIDIAN - cool dark translucent obsidian + 13-tap blur + edge refraction + top silver rim
        float2 shift = n * (lensCurve * 22.0 * uDensity * uRefraction);
        half3 baseC = sample9TapBlur(fragCoord - shift, uBlurIntensity * 18.0 * uDensity);
        glassColor = mix(baseC, half3(0.05, 0.06, 0.09), half(clamp(uTintOpacity, 0.0, 0.65)));
        float topEdge = smoothstep(0.0, -0.85, normY);
        float rimMask = smoothstep(2.2 * uDensity, 0.0, abs(d));
        float silverRim = rimMask * clamp((0.25 + 0.75 * topEdge) * (0.45 + 0.55 * spec1) * uRimIntensity, 0.0, 1.0);
        glassColor = mix(glassColor, half3(0.90, 0.94, 1.0), half(silverRim));
    } else if (uDockStyle == 5) {
        // 5: THICK_ACRYLIC - cool white translucent acrylic + 13-tap blur + edge refraction + bright specular rim
        float2 shift = n * (lensCurve * 24.0 * uDensity * uRefraction);
        half3 baseC = sample9TapBlur(fragCoord - shift, uBlurIntensity * 18.0 * uDensity);
        glassColor = mix(baseC, half3(0.92, 0.96, 1.0), half(clamp(uTintOpacity, 0.0, 0.60)));
        float rimMask = smoothstep(2.4 * uDensity, 0.0, abs(d));
        glassColor = mix(glassColor, half3(1.0, 1.0, 1.0), half(rimMask * clamp(specFlow, 0.0, 1.0)));
    } else if (uDockStyle == 6) {
        // 6: FROSTED_MATTE - 13-tap blur + neutral translucent veil + fine high-freq grain noise + soft white rim
        float2 shift = n * (lensCurve * 20.0 * uDensity * uRefraction);
        half3 blurred = sample9TapBlur(fragCoord - shift, uBlurIntensity * 22.0 * uDensity);
        float grain = (hashGrain(fragCoord) - 0.5) * 0.095 * clamp(uGrainStrength, 0.0, 1.0);
        glassColor = mix(blurred, half3(0.93, 0.95, 0.97), half(clamp(uTintOpacity, 0.0, 0.65))) + half3(half(grain));
        float rimMask = smoothstep(2.2 * uDensity, 0.0, abs(d));
        glassColor = mix(glassColor, half3(1.0, 1.0, 1.0), half(rimMask * clamp(0.65 * uRimIntensity, 0.0, 1.0)));
    } else if (uDockStyle == 7) {
        // 7: PRISMATIC_EDGE - clear dark-tinted center + 15% chamfer strong RGB chromatic aberration + rainbow rim
        float2 shift = n * (lensCurve * 28.0 * uDensity * uRefraction);
        float disp = pow(edgeT, 1.8) * 12.0 * uDensity * uDispersion;
        half3 baseC = sample9TapBlur(fragCoord - shift, uBlurIntensity * 14.0 * uDensity);
        half r = sampleBg(fragCoord - shift + n * disp).r;
        half g = sampleBg(fragCoord - shift + n * (disp * 0.15)).g;
        half b = sampleBg(fragCoord - shift - n * disp).b;
        glassColor = mix(baseC, half3(r, g, b), half(clamp(edgeT * 1.15, 0.0, 1.0)));
        glassColor = mix(glassColor, half3(0.08, 0.09, 0.14), half(clamp(uTintOpacity * (1.0 - edgeT * 0.7), 0.0, 0.60)));
        float rimMask = smoothstep(2.4 * uDensity, 0.0, abs(d));
        float phase = theta - uLightAngle;
        half3 rainbow = half3(
            half(0.65 + 0.35 * sin(phase)),
            half(0.65 + 0.35 * sin(phase + 2.094)),
            half(0.65 + 0.35 * sin(phase + 4.188))
        );
        glassColor = mix(glassColor, rainbow, half(rimMask * clamp(specFlow, 0.0, 1.0)));
    } else if (uDockStyle == 8) {
        // 8: HYPEROS_SOFT_LIGHT - soft-focus blur + low-sat ambient color tint + subtle edge refraction + swipe bloom + feathered diffuse rim
        float borderBand12 = max(10.0 * uDensity, minSide * 0.14);
        float edgeT12 = clamp(1.0 - max(-d, 0.0) / borderBand12, 0.0, 1.0);
        float2 shift = n * (edgeT12 * edgeT12 * 22.0 * uDensity * uRefraction);
        half3 blurred = sample9TapBlur(fragCoord - shift, uBlurIntensity * 20.0 * uDensity);

        half3 ambSample = (
            sampleBg(uCenter) +
            sampleBg(uCenter - float2(uHalfSize.x * 0.45, 0.0)) +
            sampleBg(uCenter + float2(uHalfSize.x * 0.45, 0.0))
        ) / 3.0;
        half lumAmb = dot(ambSample, half3(0.299, 0.587, 0.114));
        half3 lowSatAmb = mix(half3(lumAmb), ambSample, half(0.45));
        glassColor = mix(blurred, lowSatAmb, half(clamp(uAmbientTint, 0.0, 0.45)));
        glassColor = mix(glassColor, half3(0.96, 0.97, 0.99), half(clamp(uTintOpacity, 0.0, 0.45)));

        float swipeDistX = (p.x / max(uHalfSize.x, 1.0)) - (uSwipePosX * 2.0 - 1.0);
        float swipeBand = exp(-swipeDistX * swipeDistX * 3.8) * uSwipeBloom;
        glassColor += half3(0.18, 0.20, 0.24) * half(swipeBand);

        float softRimMask = smoothstep(5.5 * uDensity, 0.0, abs(d)) * 0.65 + smoothstep(2.2 * uDensity, 0.0, abs(d)) * 0.35;
        float rimStrength = clamp((0.28 + 0.72 * specFlow + 0.55 * swipeBand) * uRimIntensity, 0.0, 1.0);
        glassColor = mix(glassColor, half3(1.0, 0.99, 0.98), half(softRimMask * rimStrength * 0.72));
    } else {
        // 9: CERAMIC_PORCELAIN - smooth satin porcelain enamel + subtle top glaze highlight
        float2 shift = n * (lensCurve * 12.0 * uDensity * uRefraction);
        half3 blurred = sample9TapBlur(fragCoord - shift, uBlurIntensity * 16.0 * uDensity);
        glassColor = mix(blurred, half3(0.96, 0.96, 0.95), half(clamp(uTintOpacity + 0.22, 0.0, 0.85)));
        glassColor += half3(half(domeGlow * 0.85));
        float rimMask = smoothstep(2.4 * uDensity, 0.0, abs(d));
        glassColor = mix(glassColor, half3(1.0, 1.0, 1.0), half(rimMask * clamp(specFlow * 0.85, 0.0, 1.0)));
    }

    // Universal physical glass depth: top-edge inner catchlight, bottom inner shadow, & tilt-linked specular sheen
    float topInnerCatch = smoothstep(-0.35, -1.0, normY) * pow(edgeT, 1.4) * 0.14 * uRimIntensity;
    float botInnerDepth = smoothstep(0.45, 1.0, normY) * pow(edgeT, 1.5) * 0.10;
    float2 lightDir = float2(cos(uLightAngle), sin(uLightAngle));
    float sheenProj = dot(p / max(uHalfSize.x, 1.0), lightDir);
    float sheenBand = exp(-sheenProj * sheenProj * 4.5) * 0.07 * uRimIntensity;
    glassColor += half3(half(topInnerCatch + sheenBand));
    glassColor = mix(glassColor, half3(0.02, 0.03, 0.05), half(clamp(botInnerDepth, 0.0, 0.18)));

    if (uAutoWallpaperTint > 0.5) {
        half3 wpSample = (
            sampleBg(uCenter) +
            sampleBg(uCenter - float2(uHalfSize.x * 0.45, 0.0)) +
            sampleBg(uCenter + float2(uHalfSize.x * 0.45, 0.0))
        ) / 3.0;
        half wpLum = dot(wpSample, half3(0.299, 0.587, 0.114));
        half3 wpBoosted = clamp(mix(half3(wpLum), wpSample, half(1.35)), half3(0.0), half3(1.0));
        glassColor = mix(glassColor, wpBoosted, half(clamp(uTintOpacity + 0.14, 0.08, 0.65)));
    } else if (uCustomTintEnabled > 0.5) {
        glassColor = mix(glassColor, half3(uCustomTintColor), half(clamp(uTintOpacity, 0.0, 0.75)));
    }

    if (uAdaptiveBrightness > 0.5) {
        half3 ambCheck = (
            sampleBg(uCenter) +
            sampleBg(uCenter - float2(uHalfSize.x * 0.45, 0.0)) +
            sampleBg(uCenter + float2(uHalfSize.x * 0.45, 0.0))
        ) / 3.0;
        float lumCheck = float(dot(ambCheck, half3(0.299, 0.587, 0.114)));
        half3 lowSatHarm = mix(half3(half(lumCheck)), ambCheck, half(0.40));
        glassColor = mix(glassColor, lowSatHarm, half(0.08));
        if (lumCheck > 0.52) {
            float dimAmount = clamp((lumCheck - 0.52) * 0.65, 0.0, 0.34);
            glassColor = mix(glassColor, half3(0.06, 0.07, 0.10), half(dimAmount));
        } else if (lumCheck < 0.16) {
            float liftAmount = clamp((0.16 - lumCheck) * 0.45, 0.0, 0.09);
            glassColor = mix(glassColor, half3(0.85, 0.90, 0.98), half(liftAmount));
        }
    }

    float bodyAlpha = smoothstep(1.0 * uDensity, -0.8 * uDensity, d) * uUnlockAlpha;
    return half4(glassColor * half(bodyAlpha), half(bodyAlpha));
}
"""
    }
}
