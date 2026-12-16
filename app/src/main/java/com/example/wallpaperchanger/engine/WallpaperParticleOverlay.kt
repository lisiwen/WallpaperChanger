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
    }

    private val configRef = AtomicReference(ParallaxEffectConfig())
    private val glassConfigRef = AtomicReference(LiquidGlassBoxConfig())
    private val maxFalling = 300
    private val maxSettled = 90
    private val maxPulses = 24
    private val falling = Array(maxFalling) { FallingParticle() }
    private val settled = Array(maxSettled) { SettledParticle() }
    private val pulses = Array(maxPulses) { LandingPulse() }
    private var settledCursor = 0
    private var pulseCursor = 0

    @Volatile private var gustImpulseX = 0f
    @Volatile private var gustImpulseY = 0f
    @Volatile private var hasPendingGust = false
    @Volatile private var glassLightAngle = -0.78f // ~top-left default, updated by Rotation Vector

    private var initialized = false
    private var lastFrameMs = 0L

    private val spriteSize = 128
    private val spriteHalf = spriteSize / 2f
    private var cachedPreset: ParticlePreset? = null
    private var spriteA: Bitmap? = null
    private var spriteB: Bitmap? = null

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

    fun triggerShake(ix: Float = 1.0f, iy: Float = 0.05f) {
        gustImpulseX = ix
        gustImpulseY = iy
        hasPendingGust = true
    }

    fun isActive(): Boolean {
        val cfg = configRef.get()
        val glass = glassConfigRef.get()
        return (cfg.particlePreset != ParticlePreset.OFF && cfg.particleCount > 0) ||
            (glass.enabled && glass.showBox)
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
        val shelfActive = glassCfg.enabled
        if (!particlesActive && !(shelfActive && glassCfg.showBox)) return
        if (width <= 0 || height <= 0) return

        if (particlesActive) {
            ensureSpritesForPreset(cfg.particlePreset)
        }

        if (!initialized) {
            initParticles()
            initialized = true
            lastFrameMs = SystemClock.elapsedRealtime()
        }

        val now = SystemClock.elapsedRealtime()
        val dt = ((now - lastFrameMs).coerceIn(1L, 45L)) / 1000f
        lastFrameMs = now

        val count = if (particlesActive) cfg.particleCount.coerceIn(0, maxFalling) else 0
        val density = (width / 1080f).coerceIn(0.65f, 2.5f)
        val sizeScale = cfg.particleSizeScale.coerceIn(0.4f, 2.4f)
        val stackHeightPx = cfg.maxStackHeightRatio.coerceIn(0.01f, 0.20f) * height
        val cornerR = cfg.stackCornerRadiusDp.coerceIn(0f, 48f) * density * 2.5f

        var shelfCornerPx = 0f
        var shelfPileH = 0f
        if (shelfActive) {
            val sw = width * glassCfg.widthRatio.coerceIn(0.25f, 1f)
            val sh = height * glassCfg.heightRatio.coerceIn(0.03f, 0.30f)
            val cx = (width * glassCfg.centerXRatio.coerceIn(0.10f, 0.90f))
                .coerceIn(sw * 0.5f, width - sw * 0.5f)
            val bottom = (height * (1f - glassCfg.bottomMarginRatio.coerceIn(0f, 0.80f)))
                .coerceIn(sh, height.toFloat())
            shelfRect.set(cx - sw * 0.5f, bottom - sh, cx + sw * 0.5f, bottom)
            shelfCornerPx = min(
                glassCfg.cornerRadiusDp.coerceIn(0f, 48f) * density * 1.6f,
                min(shelfRect.width(), shelfRect.height()) * 0.5f
            )
            shelfPileH = max(8f * density, stackHeightPx * 0.85f)
        }

        if (particlesActive) {
            stepPhysics(dt, cfg, count, width, height, stackHeightPx, cornerR, shelfActive, shelfCornerPx, shelfPileH, density)
        }

        // 1. Draw bottom pile ONLY when shelf is NOT enabled (prevents showing 2 piles at once!)
        if (!shelfActive && particlesActive &&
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
                        canvas.drawBitmap(
                            glassBmp,
                            shelfRect.left - cachedGlassPadPx,
                            shelfRect.top - cachedGlassPadPx,
                            pileBitmapPaint
                        )
                    }
                }
            }
            if (particlesActive && cfg.stackStyle == ParticleStackStyle.NATURAL_PILE) {
                val shelfBmp = ensureShelfPileBitmap(
                    shelfW = shelfRect.width().toInt().coerceAtLeast(16),
                    pileH = shelfPileH,
                    cornerPx = shelfCornerPx,
                    preset = cfg.particlePreset,
                    density = density
                )
                if (shelfBmp != null && !shelfBmp.isRecycled) {
                    canvas.drawBitmap(shelfBmp, shelfRect.left, shelfRect.top - shelfPileH, pileBitmapPaint)
                }
            }
        }

        if (!particlesActive) return

        // 2. Draw settled particles & landing pulse feedback
        if (cfg.stackStyle != ParticleStackStyle.NONE) {
            for (i in 0 until maxSettled) {
                val s = settled[i]
                if (!s.active) continue
                val px = s.x * width
                val ridgeY = if (shelfActive && px in shelfRect.left..shelfRect.right && s.yFrac < 0f) {
                    computeShelfSurfaceY(px, shelfRect, shelfCornerPx, shelfPileH, cfg.stackStyle, density)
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
                val py = if (s.yFrac < 0f) {
                    ridgeY - r * 0.1f
                } else {
                    (ridgeY + (height - ridgeY) * s.yFrac).coerceIn(ridgeY - r * 0.15f, height - r * 0.15f)
                }
                val fadeT = if (s.age > s.maxLife - 1.4f) {
                    (1f - (s.age - (s.maxLife - 1.4f)) / 1.4f).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val alphaInt = (s.alpha * fadeT * 255f).toInt().coerceIn(0, 255)
                if (alphaInt <= 2) continue
                val bmp = (if (s.variant == 0) spriteA else (spriteB ?: spriteA)) ?: continue
                drawSprite(canvas, bmp, px, py, r, s.angle, 1f, alphaInt)
            }

            // Landing ripple pulses (soft glow flash right where particles touch down)
            val pulseBmp = spriteA
            if (pulseBmp != null) {
                for (i in 0 until maxPulses) {
                    val lp = pulses[i]
                    if (!lp.active) continue
                    val t = (lp.age / lp.maxAge).coerceIn(0f, 1f)
                    val curR = lp.radius * (0.6f + t * 1.1f)
                    val alphaInt = ((1f - t) * 190f).toInt().coerceIn(0, 255)
                    if (alphaInt > 2) {
                        drawSprite(canvas, pulseBmp, lp.xPx, lp.yPx, curR, 0f, 0.55f, alphaInt)
                    }
                }
            }
        }

        // 3. Draw falling particles
        for (i in 0 until count) {
            val p = falling[i]
            val px = p.x * width
            val py = p.y * height
            val r = p.baseRadius * (0.45f + p.z * 0.85f) * sizeScale * density

            val bottomFade = if (cfg.stackStyle == ParticleStackStyle.NONE && p.y > 0.88f) {
                (1f - (p.y - 0.88f) / 0.14f).coerceIn(0f, 1f)
            } else {
                1f
            }
            val alphaInt = (p.alpha * bottomFade * 255f).toInt().coerceIn(0, 255)
            if (alphaInt <= 2) continue
            val bmp = (if (p.variant == 0) spriteA else (spriteB ?: spriteA)) ?: continue
            val scaleY = when (cfg.particlePreset) {
                ParticlePreset.PETAL -> 0.52f + 0.48f * abs(cos(p.flipPhase))
                ParticlePreset.SPARK -> 1.35f
                else -> 1f
            }
            drawSprite(canvas, bmp, px, py, r, p.angle, scaleY, alphaInt)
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
        density: Float
    ): Float {
        val xLocal = (xPx - rect.left).coerceIn(0f, rect.width())
        val inset = cornerPx.coerceIn(0f, rect.width() * 0.45f)
        val flatSpan = (rect.width() - inset * 2f).coerceAtLeast(1f)
        val u = ((xLocal - inset) / flatSpan).coerceIn(0f, 1f)
        if (style != ParticleStackStyle.NATURAL_PILE) return rect.top

        // Smooth taper to 0 right at the start of the rounded corners (left+cornerPx .. right-cornerPx)
        val edgeDist = min(u, 1f - u)
        val taper = (edgeDist / 0.14f).coerceIn(0f, 1f)
        val rippleAmp = min(4.5f * density, pileH * 0.16f)
        val ripple = (0.5f * sin(u * 7.2f * PI.toFloat()) + 0.5f * cos(u * 16.4f * PI.toFloat())) * rippleAmp
        val localSnowH = max(0f, (pileH + ripple) * taper)
        return rect.top - localSnowH
    }

    private fun drawLiquidGlassWithRuntimeShader(
        canvas: Canvas,
        rect: android.graphics.RectF,
        cornerPx: Float,
        density: Float,
        glassCfg: LiquidGlassBoxConfig,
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

        val pad = 22f * density
        shader.setInputShader("uBackground", bgShader)
        shader.setInputShader("uBackgroundPrev", prevShader)
        shader.setFloatUniform("uTransition", transitionProgress.coerceIn(0f, 1f))
        shader.setFloatUniform("uCenter", rect.centerX(), rect.centerY())
        shader.setFloatUniform("uHalfSize", rect.width() * 0.5f, rect.height() * 0.5f)
        shader.setFloatUniform("uCornerRadius", cornerPx)
        shader.setFloatUniform("uLightAngle", glassLightAngle)
        shader.setFloatUniform("uDensity", density)
        shader.setFloatUniform("uGlassOpacity", glassCfg.glassOpacity.coerceIn(0f, 0.75f))
        shader.setFloatUniform("uRefraction", glassCfg.refractionStrength.coerceIn(0f, 2.5f))
        shader.setFloatUniform("uDispersion", glassCfg.dispersionStrength.coerceIn(0f, 2.5f))
        shader.setFloatUniform("uRimIntensity", glassCfg.rimHighlightIntensity.coerceIn(0f, 2.0f))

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
        density: Float
    ): Bitmap? {
        val hInt = pileH.toInt().coerceIn(8, 240)
        val cr = cornerPx.coerceIn(0f, shelfW * 0.45f)
        val key = "${shelfW}x${hInt}|${cr.toInt()}|${preset.name}"
        val existing = cachedShelfBitmap
        if (existing != null && !existing.isRecycled && key == cachedShelfKey) {
            return existing
        }
        cachedShelfKey = key

        val (crestColor, baseColor) = when (preset) {
            ParticlePreset.SNOW -> Color.rgb(248, 252, 255) to Color.rgb(212, 226, 244)
            ParticlePreset.PETAL -> Color.rgb(255, 222, 235) to Color.rgb(242, 168, 198)
            ParticlePreset.DUST -> Color.rgb(255, 242, 205) to Color.rgb(235, 198, 132)
            ParticlePreset.SPARK -> Color.rgb(255, 195, 108) to Color.rgb(220, 108, 38)
            ParticlePreset.OFF -> return null
        }

        val bmp = Bitmap.createBitmap(shelfW, hInt, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bins = 80
        val path = Path()
        val rippleAmp = min(4.5f * density, hInt * 0.16f)
        val flatSpan = (shelfW - cr * 2f).coerceAtLeast(4f)

        // Snowbank sits ONLY on the flat top [cr .. shelfW - cr] and tapers cleanly at the corners
        path.moveTo(cr, hInt.toFloat())
        for (i in 0 until bins) {
            val u = i.toFloat() / (bins - 1)
            val x = cr + u * flatSpan
            val edgeDist = min(u, 1f - u)
            val taper = (edgeDist / 0.14f).coerceIn(0f, 1f)
            val ripple = (0.5f * sin(u * 7.2f * PI.toFloat()) + 0.5f * cos(u * 16.4f * PI.toFloat())) * rippleAmp
            val localH = max(0f, (hInt * 0.88f + ripple) * taper)
            val y = (hInt - localH).coerceIn(0f, hInt.toFloat())
            path.lineTo(x, y)
        }
        path.lineTo(cr + flatSpan, hInt.toFloat())
        path.close()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                0f, 0f, 0f, hInt.toFloat(),
                Color.argb(255, Color.red(crestColor), Color.green(crestColor), Color.blue(crestColor)),
                Color.argb(255, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)),
                Shader.TileMode.CLAMP
            )
        }
        c.drawPath(path, paint)
        cachedShelfBitmap = bmp
        return bmp
    }

    private fun drawSprite(
        canvas: Canvas,
        bmp: Bitmap,
        px: Float,
        py: Float,
        radiusPx: Float,
        angleDeg: Float,
        scaleY: Float,
        alphaInt: Int
    ) {
        val s = (radiusPx * 2f) / spriteSize.toFloat()
        drawMatrix.reset()
        drawMatrix.postTranslate(-spriteHalf, -spriteHalf)
        drawMatrix.postScale(s, s * scaleY)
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
        p.z = 0.35f + Random.nextFloat() * 0.65f
        p.x = Random.nextFloat()
        p.y = if (initialScatter) Random.nextFloat() * 0.94f else -0.02f - Random.nextFloat() * 0.08f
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
    }

    private fun spawnSettledAndPulse(
        p: FallingParticle,
        xPx: Float,
        yPx: Float,
        density: Float,
        onShelf: Boolean = false
    ) {
        val s = settled[settledCursor]
        settledCursor = (settledCursor + 1) % maxSettled
        s.active = true
        s.x = p.x.coerceIn(0f, 1f)
        s.yFrac = if (onShelf) -1f else p.landDepthFrac
        s.radius = p.baseRadius * (0.45f + p.z * 0.50f)
        s.angle = p.angle
        s.alpha = p.alpha * 0.90f
        s.age = 0f
        s.maxLife = 4.5f + Random.nextFloat() * 3.5f
        s.variant = p.variant

        val lp = pulses[pulseCursor]
        pulseCursor = (pulseCursor + 1) % maxPulses
        lp.active = true
        lp.xPx = xPx
        lp.yPx = yPx
        lp.age = 0f
        lp.maxAge = 0.36f
        lp.radius = (10f + p.baseRadius) * density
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
        density: Float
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

        val speedScale = cfg.fallSpeedScale.coerceIn(0.2f, 3f)
        val presetFactor = when (cfg.particlePreset) {
            ParticlePreset.DUST -> 0.42f
            ParticlePreset.PETAL -> 0.74f
            ParticlePreset.SNOW -> 0.65f
            ParticlePreset.SPARK -> 0.94f
            ParticlePreset.OFF -> 0f
        }
        val density = (width / 1080f).coerceIn(0.65f, 2.5f)

        for (i in 0 until count) {
            val p = falling[i]
            p.phase += dt * 2.2f
            p.flipPhase += dt * 3.0f
            val sway = when (cfg.particlePreset) {
                ParticlePreset.PETAL -> sin(p.phase + p.z * 3f) * 0.08f
                ParticlePreset.SNOW -> sin(p.phase * 0.85f) * 0.045f
                ParticlePreset.DUST -> sin(p.phase * 0.55f) * 0.025f
                ParticlePreset.SPARK -> cos(p.phase * 1.5f) * 0.05f
                ParticlePreset.OFF -> 0f
            }

            val depthSpeed = (0.55f + p.z * 0.65f) * speedScale * presetFactor
            p.vx = p.vx * 0.93f + sway * dt * depthSpeed
            p.vy = p.vy * 0.93f + 0.28f * dt * depthSpeed
            val xPx = p.x.coerceIn(0f, 1f) * width
            val prevYPx = p.y * height
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.angle += p.spin * dt

            if (p.x < -0.04f) p.x += 1.08f
            if (p.x > 1.04f) p.x -= 1.08f

            val curYPx = p.y * height
            if (shelfActive && xPx in (shelfRect.left + shelfCornerPx)..(shelfRect.right - shelfCornerPx)) {
                val shelfSurfaceY = computeShelfSurfaceY(
                    xPx = xPx,
                    rect = shelfRect,
                    cornerPx = shelfCornerPx,
                    pileH = shelfPileH,
                    style = cfg.stackStyle,
                    density = density
                )
                if (prevYPx <= shelfSurfaceY + 14f * density && curYPx >= shelfSurfaceY) {
                    if (cfg.stackStyle != ParticleStackStyle.NONE) {
                        spawnSettledAndPulse(p, xPx, shelfSurfaceY, density, onShelf = true)
                    }
                    respawnFalling(p, initialScatter = false)
                    continue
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
            val targetLandY = ridgeTopY + (bottomY - ridgeTopY) * p.landDepthFrac
            val floorNormY = if (cfg.stackStyle == ParticleStackStyle.NONE) 1.04f else (targetLandY / height.toFloat())

            if (p.y >= floorNormY) {
                if (cfg.stackStyle != ParticleStackStyle.NONE) {
                    spawnSettledAndPulse(p, p.x.coerceIn(0f, 1f) * width, targetLandY, density)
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
            ParticlePreset.OFF -> Unit
        }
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
uniform float uGlassOpacity;
uniform float uRefraction;
uniform float uDispersion;
uniform float uRimIntensity;

float sdSquircle(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float2 squircleNormal(float2 p, float2 b, float r) {
    float e = 1.5;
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

half3 sampleFrostedBg(float2 uv, float blurPx) {
    if (blurPx <= 0.5) return sampleBg(uv);
    half3 acc = sampleBg(uv) * 2.0;
    acc += sampleBg(uv + float2(blurPx, 0.0));
    acc += sampleBg(uv - float2(blurPx, 0.0));
    acc += sampleBg(uv + float2(0.0, blurPx));
    acc += sampleBg(uv - float2(0.0, blurPx));
    return acc / 6.0;
}

half4 main(float2 fragCoord) {
    float2 p = fragCoord - uCenter;
    float d = sdSquircle(p, uHalfSize, uCornerRadius);

    // Outside glass: soft ambient drop shadow
    if (d > 1.5 * uDensity) {
        float2 sp = p - float2(0.0, 5.0 * uDensity);
        float ds = sdSquircle(sp, uHalfSize, uCornerRadius);
        float shadowAlpha = smoothstep(20.0 * uDensity, 0.0, max(ds, 0.0)) * 0.28;
        return half4(0.0, 0.0, 0.0, half(shadowAlpha));
    }

    float2 n = squircleNormal(p, uHalfSize, uCornerRadius);
    float minSide = min(uHalfSize.x, uHalfSize.y);
    float borderBand = max(14.0 * uDensity, minSide * 0.24);
    float edgeT = clamp(1.0 - max(-d, 0.0) / borderBand, 0.0, 1.0);
    float lensCurve = edgeT * edgeT;

    // 1. Optical convex-lens refraction at border + micro-frosted glass center
    float2 refractShift = n * (lensCurve * 26.0 * uDensity * uRefraction) + p * (-0.025 * uRefraction * (1.0 - edgeT));
    float disp = pow(edgeT, 2.4) * 6.0 * uDensity * uDispersion;
    float blurRadius = uGlassOpacity * 8.0 * uDensity;

    half3 baseCenter = sampleFrostedBg(fragCoord - refractShift, blurRadius);
    half r = (disp > 0.1) ? sampleBg(fragCoord - refractShift + n * disp).r : baseCenter.r;
    half b = (disp > 0.1) ? sampleBg(fragCoord - refractShift - n * disp).b : baseCenter.b;
    half3 glassColor = half3(mix(baseCenter.r, r, half(0.85)), baseCenter.g, mix(baseCenter.b, b, half(0.85)));

    // Frosted glass veil + top sheen + border caustics
    float topSheen = smoothstep(0.35, -1.0, p.y / max(uHalfSize.y, 1.0)) * 0.10;
    float caustic = pow(edgeT, 2.2) * 0.18;
    float veil = clamp(uGlassOpacity * 0.42 + topSheen + caustic, 0.0, 0.78);
    glassColor = mix(glassColor, half3(0.95, 0.98, 1.0), half(veil));

    // 2. Crisp Specular Rim Highlight linked to device Rotation Vector light angle
    float rimMask = smoothstep(2.6 * uDensity, 0.0, abs(d));
    float theta = atan(n.y, n.x);
    float spec1 = pow(max(0.0, cos(theta - uLightAngle)), 5.0);
    float spec2 = pow(max(0.0, cos(theta - uLightAngle - 3.14159)), 6.0) * 0.5;
    float specTotal = clamp((0.20 + 0.80 * spec1 + 0.35 * spec2) * uRimIntensity, 0.0, 1.0);
    half3 rimTint = mix(half3(0.76, 0.90, 1.0), half3(1.0, 1.0, 1.0), half(specTotal));
    glassColor = mix(glassColor, rimTint, half(rimMask * specTotal));

    float bodyAlpha = smoothstep(1.5 * uDensity, -0.5 * uDensity, d);
    return half4(glassColor * half(bodyAlpha), half(bodyAlpha));
}
"""
    }
}
