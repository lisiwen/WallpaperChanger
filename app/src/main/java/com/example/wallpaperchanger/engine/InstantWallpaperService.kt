package com.example.wallpaperchanger.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.preferences.TransitionEffect
import com.example.wallpaperchanger.data.preferences.WallpaperScaleMode
import com.example.wallpaperchanger.widget.ClockPlateMaterial
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.hypot

class InstantWallpaperService : WallpaperService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var switchJob: Job? = null
    private var debugToast: android.widget.Toast? = null
    private var debugOverlayView: android.view.View? = null
    private val debugOverlayHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val removeDebugOverlayRunnable = Runnable { removeDebugOverlayNow() }
    private lateinit var repository: WallpaperRepository
    private val activeEngines = CopyOnWriteArrayList<InstantEngine>()

    private var unlockReceiverRegistered = false
    private var commandReceiverRegistered = false

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    activeEngines.forEach {
                        it.resetParallaxBaseline()
                        it.onScreenLocked()
                        it.onLockOrScreenStateChanged()
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    activeEngines.forEach {
                        it.resetParallaxBaseline()
                        it.onLockOrScreenStateChanged()
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    activeEngines.forEach {
                        it.resetParallaxBaseline()
                        it.onUserUnlockedToDesktop()
                    }
                    serviceScope.launch {
                        val config = withContext(Dispatchers.IO) { repository.getOrCreateConfig() }
                        if (!config.isPaused && config.changeOnUnlock) {
                            triggerNextWallpaperOnAllEngines()
                        }
                    }
                }
            }
        }
    }

    private val commandReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                WallpaperControlBus.ACTION_COMMAND_NEXT -> {
                    triggerNextWallpaperOnAllEngines()
                }

                WallpaperControlBus.ACTION_COMMAND_PREVIOUS -> {
                    triggerPreviousWallpaperOnAllEngines()
                }

                WallpaperControlBus.ACTION_COMMAND_SET_PATH -> {
                    val path = intent.getStringExtra(WallpaperControlBus.EXTRA_FILE_PATH)
                    if (!path.isNullOrBlank()) {
                        triggerSpecificWallpaperOnAllEngines(path)
                    }
                }

                WallpaperControlBus.ACTION_COMMAND_SWITCH_GROUP -> {
                    val groupId = intent.getLongExtra(WallpaperControlBus.EXTRA_GROUP_ID, -1L)
                    triggerSwitchGroupOnAllEngines(groupId)
                }

                WallpaperControlBus.ACTION_COMMAND_SWITCH_FOLDERS -> {
                    val folderIds = intent.getLongArrayExtra(WallpaperControlBus.EXTRA_FOLDER_IDS)
                        ?.toList().orEmpty()
                    triggerSwitchFoldersOnAllEngines(folderIds)
                }

                WallpaperControlBus.ACTION_COMMAND_NEXT_ALBUM -> {
                    triggerNextAlbumOnAllEngines()
                }

                WallpaperControlBus.ACTION_COMMAND_RELOAD_SETTINGS -> {
                    activeEngines.forEach { it.refreshCachedSettings() }
                }

                WallpaperControlBus.ACTION_COMMAND_SHAKE_PARTICLES -> {
                    activeEngines.forEach { it.triggerShakeParticles() }
                }

                WallpaperControlBus.ACTION_COMMAND_SCENE_GUIDE_PREVIEW -> {
                    val active = intent.getBooleanExtra(WallpaperControlBus.EXTRA_ACTIVE, false)
                    activeEngines.forEach { it.setSceneGuidePreview(active) }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = WallpaperRepository.getInstance(applicationContext)

        if (!unlockReceiverRegistered) {
            val unlockFilter = IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            ContextCompat.registerReceiver(
                this,
                unlockReceiver,
                unlockFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
            unlockReceiverRegistered = true
        }

        if (!commandReceiverRegistered) {
            val commandFilter = IntentFilter().apply {
                addAction(WallpaperControlBus.ACTION_COMMAND_NEXT)
                addAction(WallpaperControlBus.ACTION_COMMAND_PREVIOUS)
                addAction(WallpaperControlBus.ACTION_COMMAND_SET_PATH)
                addAction(WallpaperControlBus.ACTION_COMMAND_SWITCH_GROUP)
                addAction(WallpaperControlBus.ACTION_COMMAND_SWITCH_FOLDERS)
                addAction(WallpaperControlBus.ACTION_COMMAND_NEXT_ALBUM)
                addAction(WallpaperControlBus.ACTION_COMMAND_RELOAD_SETTINGS)
                addAction(WallpaperControlBus.ACTION_COMMAND_SHAKE_PARTICLES)
                addAction(WallpaperControlBus.ACTION_COMMAND_SCENE_GUIDE_PREVIEW)
            }
            ContextCompat.registerReceiver(
                this,
                commandReceiver,
                commandFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            commandReceiverRegistered = true
        }
    }

    override fun onDestroy() {
        if (unlockReceiverRegistered) {
            try {
                unregisterReceiver(unlockReceiver)
            } catch (_: IllegalArgumentException) {
            }
            unlockReceiverRegistered = false
        }
        if (commandReceiverRegistered) {
            try {
                unregisterReceiver(commandReceiver)
            } catch (_: IllegalArgumentException) {
            }
            commandReceiverRegistered = false
        }
        removeDebugOverlayNow()
        switchJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onCreateEngine(): Engine {
        val engine = InstantEngine()
        activeEngines.add(engine)
        return engine
    }

    private val wallpaperHistory = ArrayDeque<String>()
    private var currentDisplayedPath: String? = null

    private fun recordHistoryBeforeSwitch(newPath: String) {
        val cur = currentDisplayedPath
        if (!cur.isNullOrBlank() && cur != newPath) {
            if (wallpaperHistory.lastOrNull() != cur) {
                wallpaperHistory.addLast(cur)
                while (wallpaperHistory.size > 30) wallpaperHistory.removeFirst()
            }
        }
        currentDisplayedPath = newPath
    }

    private fun removeDebugOverlayNow() {
        debugOverlayHandler.removeCallbacks(removeDebugOverlayRunnable)
        val view = debugOverlayView ?: return
        debugOverlayView = null
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager
            wm?.removeViewImmediate(view)
        } catch (_: Throwable) {
        }
    }

    private fun showDebugMessage(msg: String) {
        android.util.Log.d("InstantWallpaperFx", msg)
        if (com.example.wallpaperchanger.core.storage.StoragePermissionHelper.canDrawOverlays(applicationContext)) {
            try {
                removeDebugOverlayNow()
                val wm = getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager
                if (wm != null) {
                    val density = resources.displayMetrics.density
                    val bg = android.graphics.drawable.GradientDrawable().apply {
                        setColor(android.graphics.Color.argb(215, 24, 26, 32))
                        cornerRadius = 20f * density
                        setStroke((1f * density).toInt().coerceAtLeast(1), android.graphics.Color.argb(60, 255, 255, 255))
                    }
                    val tv = android.widget.TextView(applicationContext).apply {
                        text = msg
                        setTextColor(android.graphics.Color.WHITE)
                        textSize = 13f
                        setPadding(
                            (16 * density).toInt(),
                            (9 * density).toInt(),
                            (16 * density).toInt(),
                            (9 * density).toInt()
                        )
                        background = bg
                        elevation = 8f * density
                    }
                    val params = android.view.WindowManager.LayoutParams(
                        android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                        android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                        android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        android.graphics.PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
                        y = (112 * density).toInt()
                    }
                    wm.addView(tv, params)
                    debugOverlayView = tv
                    debugOverlayHandler.postDelayed(removeDebugOverlayRunnable, 2200L)
                    return
                }
            } catch (_: Throwable) {
            }
        }
        debugToast?.cancel()
        debugToast = android.widget.Toast.makeText(
            applicationContext,
            msg,
            android.widget.Toast.LENGTH_SHORT
        ).also { it.show() }
    }

    private fun triggerNextWallpaperOnAllEngines() {
        activeEngines.forEach { it.snapOngoingTransitionForNewSwitch() }
        switchJob?.cancel()
        switchJob = serviceScope.launch {
            val (nextPath, fxSpec) = withContext(Dispatchers.IO) {
                val cur = repository.getOrCreateConfig().currentWallpaperPath
                if (currentDisplayedPath == null) currentDisplayedPath = cur
                val path = repository.pickNextWallpaper()
                val spec = repository.resolveNextFxSpec()
                path to spec
            }
            if (nextPath != null) {
                recordHistoryBeforeSwitch(nextPath)
                activeEngines.forEach { it.loadAndDisplay(nextPath, animate = true, fxSpec = fxSpec) }
            } else {
                android.widget.Toast.makeText(applicationContext, "暂无可用壁纸，请先在应用中启用相册", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun triggerPreviousWallpaperOnAllEngines() {
        activeEngines.forEach { it.snapOngoingTransitionForNewSwitch() }
        switchJob?.cancel()
        switchJob = serviceScope.launch {
            var prevPath: String? = null
            while (wallpaperHistory.isNotEmpty()) {
                val candidate = wallpaperHistory.removeLast()
                if (File(candidate).isFile) {
                    prevPath = candidate
                    break
                }
            }
            if (prevPath == null) {
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(applicationContext, "暂无上一张壁纸记录", android.widget.Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            val fxSpec = withContext(Dispatchers.IO) {
                repository.recordDisplayedWallpaper(prevPath)
                repository.resolveNextFxSpec()
            }
            currentDisplayedPath = prevPath
            activeEngines.forEach { it.loadAndDisplay(prevPath, animate = true, fxSpec = fxSpec) }
        }
    }

    private fun triggerSpecificWallpaperOnAllEngines(filePath: String) {
        serviceScope.launch {
            val fxSpec = withContext(Dispatchers.IO) {
                if (!File(filePath).isFile) return@withContext null
                repository.recordDisplayedWallpaper(filePath)
                repository.resolveNextFxSpec()
            } ?: return@launch
            activeEngines.forEach { it.loadAndDisplay(filePath, animate = true, fxSpec = fxSpec) }
        }
    }

    private fun triggerSwitchGroupOnAllEngines(groupId: Long) {
        serviceScope.launch {
            val (nextPath, fxSpec) = withContext(Dispatchers.IO) {
                if (groupId > 0L) {
                    WallpaperDatabase.getInstance(applicationContext)
                        .wallpaperDao()
                        .setGroupEnabled(groupId, true)
                }
                val path = repository.pickNextWallpaper(groupIdOverride = groupId)
                val spec = repository.resolveNextFxSpec()
                path to spec
            }
            if (nextPath != null) {
                activeEngines.forEach { it.loadAndDisplay(nextPath, animate = true, fxSpec = fxSpec) }
            }
        }
    }

    private fun triggerSwitchFoldersOnAllEngines(folderIds: List<Long>) {
        serviceScope.launch {
            val (nextPath, fxSpec) = withContext(Dispatchers.IO) {
                val includeFav = WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID in folderIds
                val validRealIds = folderIds.filter { it > 0L }
                if (includeFav || validRealIds.isNotEmpty()) {
                    com.example.wallpaperchanger.data.preferences.FavoritesStore
                        .setEnabledInRotation(applicationContext, includeFav)
                    val dao = WallpaperDatabase.getInstance(applicationContext).wallpaperDao()
                    dao.setOnlyFoldersEnabled(validRealIds)
                    repository.updateConfig { it.copy(activeFolderId = -1L) }
                }
                val validOverride = buildList {
                    if (includeFav) add(WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID)
                    addAll(validRealIds)
                }
                val path = repository.pickNextWallpaper(folderIdsOverride = validOverride)
                val spec = repository.resolveNextFxSpec()
                path to spec
            }
            if (nextPath != null) {
                activeEngines.forEach { it.loadAndDisplay(nextPath, animate = true, fxSpec = fxSpec) }
            }
        }
    }

    private fun triggerNextAlbumOnAllEngines() {
        serviceScope.launch {
            val (nextPath, fxSpec) = withContext(Dispatchers.IO) {
                val dao = WallpaperDatabase.getInstance(applicationContext).wallpaperDao()
                val folders = dao.getAllFolders().filter { it.imageCount > 0 }
                if (folders.isEmpty()) return@withContext null to null
                val enabledIdx = folders.indexOfFirst { it.isEnabled }
                val nextFolder = folders[(enabledIdx + 1).mod(folders.size)]
                dao.setOnlyFoldersEnabled(listOf(nextFolder.id))
                repository.updateConfig { it.copy(activeFolderId = -1L) }
                val path = repository.pickNextWallpaper(folderIdsOverride = listOf(nextFolder.id))
                val spec = repository.resolveNextFxSpec()
                path to spec
            }
            if (nextPath != null && fxSpec != null) {
                activeEngines.forEach { it.loadAndDisplay(nextPath, animate = true, fxSpec = fxSpec) }
            }
        }
    }

    inner class InstantEngine : Engine() {

        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private fun currentDisplayRefreshRate(): Float {
            val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return 120f
            val peakSupported = display.supportedModes.maxOfOrNull { it.refreshRate } ?: display.refreshRate
            return maxOf(display.refreshRate, peakSupported).coerceIn(60f, 240f)
        }

        private val renderer = WallpaperRenderer(
            holderProvider = { surfaceHolder },
            isVisibleProvider = { isVisible },
            displayRefreshRateProvider = { currentDisplayRefreshRate() }
        )

        private var loadJob: Job? = null
        private var settingsJob: Job? = null
        private var currentPath: String? = null
        @Volatile
        private var skipNextAnimation: Boolean = false

        @Volatile
        private var doubleTapEnabled: Boolean = true

        @Volatile
        private var gravityParallaxEnabled: Boolean = false
        private var particleGravityWindEnabled: Boolean = true
        private var gravityParallaxIntensity: Int = 130
        private var gravityRollEnabled: Boolean = false
        private var gravitySensitivityPercent: Int = 100
        private var gravityAutoCenterEnabled: Boolean = true
        private var landscapeMode: com.example.wallpaperchanger.data.preferences.LandscapeWallpaperMode =
            com.example.wallpaperchanger.data.preferences.LandscapeWallpaperMode.FILL_CENTER
        private var autoRotateAngle: Int = 90
        private var autoRotateMirror: Boolean = false
        private var lastPageNormX: Float = 0f
        private var launcherReportsOffsets: Boolean = false
        private var initialXOffset: Float = Float.NaN
        private var snapNextDesktopOffset: Boolean = true
        private var particleLoopRunning = false
        private var glassLightSensorRegistered = false
        private val glassRotMatrix = FloatArray(9)
        private val glassOrientation = FloatArray(3)
        private val glassLightListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (!isActiveOnDesktop()) return
                SensorManager.getRotationMatrixFromVector(glassRotMatrix, event.values)
                SensorManager.getOrientation(glassRotMatrix, glassOrientation)
                val angle = -0.78f + glassOrientation[2] * 1.4f - glassOrientation[1] * 0.6f
                renderer.particleOverlay.updateGlassLightAngle(angle)
                if (!particleLoopRunning && !renderer.isTransitionRunning()) {
                    renderer.drawStaticFrame()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        private val choreographer = Choreographer.getInstance()
        private val powerManager by lazy {
            getSystemService(Context.POWER_SERVICE) as? PowerManager
        }

        private fun isScreenInteractive(): Boolean {
            return powerManager?.isInteractive ?: true
        }

        private fun isActiveOnDesktop(): Boolean {
            return isVisible && isScreenInteractive()
        }

        private val particleFrameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val panDt = if (lastPanFrameNs == 0L) {
                    1f / currentDisplayRefreshRate().coerceIn(60f, 240f)
                } else {
                    ((frameTimeNanos - lastPanFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                }
                lastPanFrameNs = frameTimeNanos
                val needParticles = renderer.particleOverlay.isActive() || renderer.particleOverlay.isGlassFadeInRunning()
                val needParallax = stepSmoothParallax(frameTimeNanos)
                val needPagePan = renderer.stepLauncherPagePan(panDt)
                val needLoop = isActiveOnDesktop() && (needParticles || needParallax || needPagePan)
                if (!particleLoopRunning || !needLoop) {
                    particleLoopRunning = false
                    lastParallaxFrameNs = 0L
                    lastPanFrameNs = 0L
                    return
                }
                if (!renderer.isTransitionRunning()) {
                    renderer.drawStaticFrame()
                }
                choreographer.postFrameCallback(this)
            }
        }

        private val sensorManager by lazy {
            getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }
        private var sensorRegistered = false
        private var usingRotationVector = false
        private var baselineInitialized = false
        private var warmupSamples = 0
        private var lastSensorDrawMs = 0L
        private var baselineGx = 0f
        private var baselineGy = 0f
        private var filteredGx = 0f
        private var filteredGy = 0f
        private var lastRenderedNormX = 0f
        private var lastRenderedNormY = 0f
        private var targetParallaxNormX = 0f
        private var targetParallaxNormY = 0f
        private var currentParallaxNormX = 0f
        private var currentParallaxNormY = 0f
        private var lastParallaxFrameNs = 0L
        private var parallaxAnimating = false
        private val rotationMatrix = FloatArray(9)
        private val orientationAngles = FloatArray(3)

        private fun stepSmoothParallax(frameTimeNanos: Long): Boolean {
            if (!gravityParallaxEnabled || !parallaxAnimating) return false
            val dt = if (lastParallaxFrameNs == 0L) {
                1f / currentDisplayRefreshRate().coerceIn(60f, 144f)
            } else {
                ((frameTimeNanos - lastParallaxFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            }
            lastParallaxFrameNs = frameTimeNanos

            val sens = (gravitySensitivityPercent.coerceIn(50, 200) / 100f)
            val followRate = (14f + 10f * sens).coerceIn(12f, 32f)
            val lerpAlpha = 1f - kotlin.math.exp(-followRate * dt)

            currentParallaxNormX += (targetParallaxNormX - currentParallaxNormX) * lerpAlpha
            currentParallaxNormY += (targetParallaxNormY - currentParallaxNormY) * lerpAlpha

            val intensityFactor = (gravityParallaxIntensity.coerceIn(50, 250) / 100f)
            val scaledX = (-currentParallaxNormX * intensityFactor).coerceIn(-1.2f, 1.2f)
            val scaledY = (currentParallaxNormY * intensityFactor).coerceIn(-1.2f, 1.2f)
            val tiltDeg = if (gravityRollEnabled) (-currentParallaxNormX * 1.1f * intensityFactor) else 0f
            renderer.updateParallaxTiltOnly(
                normX = scaledX,
                normY = scaledY,
                tiltDeg = tiltDeg
            )

            val done = abs(targetParallaxNormX - currentParallaxNormX) < 0.0008f &&
                abs(targetParallaxNormY - currentParallaxNormY) < 0.0008f
            if (done) {
                currentParallaxNormX = targetParallaxNormX
                currentParallaxNormY = targetParallaxNormY
                parallaxAnimating = false
            }
            return !done
        }

        private val gravityListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if ((!gravityParallaxEnabled && !(renderer.particleOverlay.isActive() && particleGravityWindEnabled)) ||
                    !isActiveOnDesktop()
                ) return

                val rawX: Float
                val rawY: Float
                if (usingRotationVector) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    // Gimbal-lock-free projection of world +Z ("up") in phone coordinates:
                    // negative rawX = tilted left, positive rawX = tilted right
                    rawX = kotlin.math.atan2(
                        -rotationMatrix[6],
                        hypot(rotationMatrix[7], rotationMatrix[8])
                    )
                    rawY = kotlin.math.atan2(rotationMatrix[8], rotationMatrix[7])
                } else {
                    rawX = -event.values[0]
                    rawY = -event.values[1]
                }

                if (warmupSamples > 0) {
                    warmupSamples--
                    return
                }

                if (!baselineInitialized) {
                    if (gravityAutoCenterEnabled) {
                        baselineGx = rawX
                        baselineGy = rawY
                    } else if (usingRotationVector) {
                        baselineGx = 0f
                        baselineGy = 0f
                    } else {
                        baselineGx = 0f
                        baselineGy = -4.5f
                    }
                    filteredGx = rawX
                    filteredGy = rawY
                    baselineInitialized = true
                    lastSensorDrawMs = SystemClock.uptimeMillis()
                    return
                }

                val sens = (gravitySensitivityPercent.coerceIn(50, 200) / 100f)
                val alpha = (0.36f * sens).coerceIn(0.20f, 0.65f)
                filteredGx += alpha * wrapAngleDelta(rawX - filteredGx, usingRotationVector)
                filteredGy += alpha * wrapAngleDelta(rawY - filteredGy, usingRotationVector)

                val deltaX = wrapAngleDelta(filteredGx - baselineGx, usingRotationVector)
                val deltaY = wrapAngleDelta(filteredGy - baselineGy, usingRotationVector)
                val rangeDiv = if (usingRotationVector) {
                    (0.36f / sens).coerceIn(0.15f, 0.80f)
                } else {
                    (4.2f / sens).coerceIn(1.8f, 8.0f)
                }
                val normX = (deltaX / rangeDiv).coerceIn(-1f, 1f)
                val normY = (deltaY / rangeDiv).coerceIn(-1f, 1f)

                renderer.particleOverlay.updateGravityTilt(normX)

                if (gravityParallaxEnabled &&
                    (abs(normX - targetParallaxNormX) > 0.002f ||
                        abs(normY - targetParallaxNormY) > 0.002f)
                ) {
                    targetParallaxNormX = normX
                    targetParallaxNormY = normY
                    lastRenderedNormX = normX
                    lastRenderedNormY = normY
                    parallaxAnimating = true
                    syncParticleLoopAndSensors()
                }
            }

            private fun wrapAngleDelta(delta: Float, isRadians: Boolean): Float {
                if (!isRadians) return delta
                var d = delta
                val twoPi = (Math.PI * 2.0).toFloat()
                val pi = Math.PI.toFloat()
                while (d > pi) d -= twoPi
                while (d < -pi) d += twoPi
                return d
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        // Double-tap gesture tracking with drag-rejection
        private val touchSlop = ViewConfiguration.get(this@InstantWallpaperService).scaledTouchSlop.toFloat()
        private val doubleTapSlopPx = 48f * resources.displayMetrics.density
        private var downX = 0f
        private var downY = 0f
        private var downTime = 0L
        private var isPointerMoved = false
        private var lastTapUpTime = 0L
        private var lastTapUpX = 0f
        private var lastTapUpY = 0f
        private var touchPanActive = false
        private var touchPanLastX = 0f
        private var touchPanNormX = 0f
        private var particleTouchLastX = 0f
        private var particleTouchLastY = 0f
        private var lastPanFrameNs = 0L
        private var touchVelocityTracker: android.view.VelocityTracker? = null

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            setOffsetNotificationsEnabled(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            if (km?.isKeyguardLocked == true) {
                renderer.particleOverlay.markGlassLocked()
            }
            refreshCachedSettings()
        }

        fun refreshCachedSettings() {
            settingsJob?.cancel()
            settingsJob = engineScope.launch {
                val (triple, dispOpts, effectivePair) = withContext(Dispatchers.IO) {
                    val t = Triple(
                        repository.getOrCreateConfig(),
                        ParallaxConfigStore.load(applicationContext),
                        LiquidGlassConfigStore.load(applicationContext)
                    )
                    val d = com.example.wallpaperchanger.data.preferences.AppPreferences
                        .getInstance(applicationContext)
                        .readDisplayOptionsMultiProcess()
                    val eff = resolveEffectiveOverlayConfigs(
                        filePath = currentPath ?: t.first.currentWallpaperPath,
                        baseParticle = t.second,
                        baseGlass = t.third
                    )
                    Triple(t, d, eff)
                }
                val config = triple.first
                val pCfg = effectivePair.first
                val gCfg = effectivePair.second
                val nextLandscapeMode = dispOpts.landscapeWallpaperMode
                val nextRotateAngle = dispOpts.autoRotateAngle
                val nextRotateMirror = dispOpts.autoRotateMirror
                val nextFitBlur = dispOpts.fitBlurBackgroundEnabled
                val nextFitBlurStrength = dispOpts.fitBlurStrength
                val wasAutoRotate = landscapeMode == com.example.wallpaperchanger.data.preferences.LandscapeWallpaperMode.AUTO_ROTATE
                val isAutoRotate = nextLandscapeMode == com.example.wallpaperchanger.data.preferences.LandscapeWallpaperMode.AUTO_ROTATE
                val rotationChanged = (wasAutoRotate != isAutoRotate) ||
                    (isAutoRotate && (autoRotateAngle != nextRotateAngle || autoRotateMirror != nextRotateMirror))
                landscapeMode = nextLandscapeMode
                if (nextLandscapeMode != com.example.wallpaperchanger.data.preferences.LandscapeWallpaperMode.SCROLL_WITH_LAUNCHER) {
                    touchPanNormX = 0f
                }
                autoRotateAngle = nextRotateAngle
                autoRotateMirror = nextRotateMirror

                doubleTapEnabled = !config.isPaused && config.changeOnDoubleTap
                gravityParallaxEnabled = config.gravityParallaxEnabled
                particleGravityWindEnabled = pCfg.gravityWindEnabled
                gravityParallaxIntensity = config.gravityParallaxIntensity
                gravityRollEnabled = config.gravityRollEnabled
                gravitySensitivityPercent = config.gravitySensitivityPercent
                gravityAutoCenterEnabled = config.gravityAutoCenterEnabled

                val scaleMode = WallpaperScaleMode.entries
                    .firstOrNull { it.name == config.scaleModeName } ?: WallpaperScaleMode.FILL
                val wpMaterial = ClockPlateMaterial.entries
                    .firstOrNull { it.name == config.wallpaperMaterialName } ?: ClockPlateMaterial.NONE
                renderer.updateRenderOptions(
                    newScaleMode = scaleMode,
                    newDimPercent = config.dimPercent,
                    newParallaxEnabled = config.gravityParallaxEnabled,
                    newLandscapeMode = nextLandscapeMode,
                    newFitBlurBackground = nextFitBlur,
                    newFitBlurStrength = nextFitBlurStrength,
                    newWallpaperMaterial = wpMaterial,
                    newWallpaperMaterialAlpha = config.wallpaperMaterialAlpha
                )
                renderer.particleOverlay.updateConfig(pCfg)
                renderer.particleOverlay.updateLiquidGlassConfig(gCfg)
                syncSensorRegistration()
                syncParticleLoopAndSensors()
                syncGlassLightSensor(gCfg.enabled && gCfg.showBox)
                if (rotationChanged && currentPath != null) {
                    loadAndDisplay(currentPath!!, animate = false, fxSpec = null)
                } else if (!renderer.particleOverlay.isActive() && !renderer.isTransitionRunning()) {
                    renderer.drawStaticFrame()
                }
            }
        }

        fun triggerShakeParticles() {
            if (renderer.particleOverlay.isActive()) {
                renderer.particleOverlay.triggerShake(1.25f, 0.08f)
                if (!renderer.isTransitionRunning()) {
                    renderer.drawStaticFrame()
                }
            }
        }

        fun setSceneGuidePreview(active: Boolean) {
            renderer.particleOverlay.setSceneGuidePreview(active)
            syncParticleLoopAndSensors()
            if (!renderer.isTransitionRunning()) {
                renderer.drawStaticFrame()
            }
        }

        private fun syncParticleLoopAndSensors() {
            val active = (renderer.particleOverlay.isActive() ||
                renderer.particleOverlay.isGlassFadeInRunning() ||
                renderer.isLauncherPagePanAnimating() ||
                (gravityParallaxEnabled && parallaxAnimating)) &&
                isActiveOnDesktop()
            renderer.syncParticleSurfaceFrameRate(active)
            if (active && !particleLoopRunning) {
                particleLoopRunning = true
                choreographer.postFrameCallback(particleFrameCallback)
            } else if (!active && particleLoopRunning) {
                particleLoopRunning = false
                choreographer.removeFrameCallback(particleFrameCallback)
            }
        }

        private fun isKeyguardLockedNow(): Boolean {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            return km?.isKeyguardLocked == true
        }

        fun onScreenLocked() {
            touchPanActive = false
            snapNextDesktopOffset = true
            renderer.particleOverlay.markGlassLocked()
            if (!renderer.isTransitionRunning()) {
                renderer.drawStaticFrame()
            }
        }

        fun onUserUnlockedToDesktop() {
            snapNextDesktopOffset = true
            renderer.particleOverlay.triggerGlassUnlockFadeIn()
            onLockOrScreenStateChanged()
            if (!renderer.isTransitionRunning() && !particleLoopRunning) {
                renderer.drawStaticFrame()
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int
        ) {
            super.onOffsetsChanged(xOffset, yOffset, xOffsetStep, yOffsetStep, xPixelOffset, yPixelOffset)
            if (isKeyguardLockedNow()) {
                return
            }
            if (xOffsetStep > 0f && !xOffsetStep.isNaN()) {
                launcherReportsOffsets = true
            } else if (xOffset.isFinite()) {
                if (initialXOffset.isNaN()) {
                    initialXOffset = xOffset
                } else if (kotlin.math.abs(xOffset - initialXOffset) > 0.005f) {
                    launcherReportsOffsets = true
                }
                if (xOffset > 0.005f && kotlin.math.abs(xOffset - 0.5f) > 0.005f) {
                    launcherReportsOffsets = true
                }
            }
            val normX = if (launcherReportsOffsets && xOffset.isFinite()) {
                (xOffset.coerceIn(0f, 1f) - 0.5f) * 2f
            } else {
                0f
            }
            val shouldSnap = !isVisible || snapNextDesktopOffset
            if (launcherReportsOffsets && snapNextDesktopOffset) {
                snapNextDesktopOffset = false
            }
            val deltaNormX = if (shouldSnap) 0f else (normX - lastPageNormX)
            lastPageNormX = normX
            if (launcherReportsOffsets) {
                touchPanNormX = normX
            }
            if (!shouldSnap) {
                renderer.particleOverlay.onLauncherPageSwipe(normX, deltaNormX)
            }
            renderer.updateLauncherPageOffset(normX, snap = shouldSnap)
            if (shouldSnap && isVisible && !renderer.isTransitionRunning()) {
                renderer.drawStaticFrame()
            }
            syncParticleLoopAndSensors()
        }

        private fun syncGlassLightSensor(enabled: Boolean) {
            val shouldReg = enabled && isActiveOnDesktop()
            val sm = sensorManager ?: return
            if (shouldReg && !glassLightSensorRegistered) {
                val rot = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                    ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                if (rot != null) {
                    sm.registerListener(glassLightListener, rot, SensorManager.SENSOR_DELAY_UI)
                    glassLightSensorRegistered = true
                }
            } else if (!shouldReg && glassLightSensorRegistered) {
                sm.unregisterListener(glassLightListener)
                glassLightSensorRegistered = false
            }
        }

        fun onLockOrScreenStateChanged() {
            if (!isActiveOnDesktop()) {
                renderer.snapOngoingTransitionIfAny()
            }
            syncSensorRegistration()
            syncParticleLoopAndSensors()
            val gCfg = LiquidGlassConfigStore.state.value
            syncGlassLightSensor(gCfg.enabled && gCfg.showBox)
        }

        private fun syncSensorRegistration() {
            val needForParticles = renderer.particleOverlay.isActive() && particleGravityWindEnabled
            val shouldRegister = (gravityParallaxEnabled || needForParticles) && isActiveOnDesktop()
            val sm = sensorManager ?: return
            if (shouldRegister && !sensorRegistered) {
                val rotSensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                    ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                val sensor = rotSensor
                    ?: sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
                    ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                if (sensor != null) {
                    usingRotationVector = (sensor == rotSensor)
                    sm.registerListener(gravityListener, sensor, SensorManager.SENSOR_DELAY_GAME)
                    sensorRegistered = true
                }
            } else if (!shouldRegister && sensorRegistered) {
                sm.unregisterListener(gravityListener)
                sensorRegistered = false
            }
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            val frame = holder.surfaceFrame
            if (frame.width() > 0 && frame.height() > 0) {
                renderer.onSurfaceSizeChanged(frame.width(), frame.height())
                ensureInitialWallpaperLoaded()
            }
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            renderer.onSurfaceSizeChanged(width, height)
            if (currentPath == null) {
                ensureInitialWallpaperLoaded()
            } else {
                val path = currentPath
                if (path != null) {
                    loadAndDisplay(path, animate = false, fxSpec = null)
                }
            }
        }

        fun resetParallaxBaseline() {
            baselineInitialized = false
            warmupSamples = 2
            lastRenderedNormX = 0f
            lastRenderedNormY = 0f
            targetParallaxNormX = 0f
            targetParallaxNormY = 0f
            currentParallaxNormX = 0f
            currentParallaxNormY = 0f
            parallaxAnimating = false
            lastParallaxFrameNs = 0L
            if (gravityParallaxEnabled) {
                renderer.updateParallaxTilt(0f, 0f, 0f)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            if (!visible || !isScreenInteractive()) {
                renderer.snapOngoingTransitionIfAny()
            }
            resetParallaxBaseline()
            syncSensorRegistration()
            syncParticleLoopAndSensors()
            if (visible) {
                snapNextDesktopOffset = true
                val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
                if (km?.isKeyguardLocked == true) {
                    renderer.particleOverlay.markGlassLocked()
                } else {
                    renderer.particleOverlay.ensureGlassUnlockedIfWaiting()
                }
                refreshCachedSettings()
                debugOverlayHandler.postDelayed({ syncParticleLoopAndSensors() }, 120L)
            } else {
                val gCfg = LiquidGlassConfigStore.state.value
                syncGlassLightSensor(gCfg.enabled && gCfg.showBox)
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            super.onTouchEvent(event)
            val canTouchPan = !launcherReportsOffsets &&
                !isKeyguardLockedNow() &&
                landscapeMode == com.example.wallpaperchanger.data.preferences.LandscapeWallpaperMode.SCROLL_WITH_LAUNCHER
            val canParticleTouch = renderer.particleOverlay.isActive()
            if (!doubleTapEnabled && !canTouchPan && !canParticleTouch) return

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    downTime = SystemClock.uptimeMillis()
                    isPointerMoved = false
                    touchPanActive = false
                    touchPanLastX = event.x
                    particleTouchLastX = event.x
                    particleTouchLastY = event.y
                    if (canParticleTouch) {
                        renderer.particleOverlay.onTouchDown(event.x, event.y)
                        syncParticleLoopAndSensors()
                    }
                    if (canTouchPan) {
                        touchVelocityTracker?.recycle()
                        touchVelocityTracker = android.view.VelocityTracker.obtain().apply {
                            addMovement(event)
                        }
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    if (canParticleTouch) {
                        val pdx = event.x - particleTouchLastX
                        val pdy = event.y - particleTouchLastY
                        particleTouchLastX = event.x
                        particleTouchLastY = event.y
                        renderer.particleOverlay.onTouchMove(event.x, event.y, pdx, pdy)
                        syncParticleLoopAndSensors()
                    }
                    if (!isPointerMoved) {
                        val dist = hypot(event.x - downX, event.y - downY)
                        if (dist > touchSlop) {
                            isPointerMoved = true
                        }
                    }
                    if (canTouchPan) {
                        touchVelocityTracker?.addMovement(event)
                        val totalDx = kotlin.math.abs(event.x - downX)
                        val totalDy = kotlin.math.abs(event.y - downY)
                        if (!touchPanActive && totalDx > touchSlop && totalDx > totalDy * 1.15f) {
                            touchPanActive = true
                            touchPanLastX = event.x
                        }
                        if (touchPanActive) {
                            val dx = event.x - touchPanLastX
                            touchPanLastX = event.x
                            val viewW = renderer.getSurfaceSize().first.takeIf { it > 0 }
                                ?: resources.displayMetrics.widthPixels.coerceAtLeast(1)
                            touchPanNormX = (touchPanNormX - dx / (viewW * 1.65f)).coerceIn(-1f, 1f)
                            val deltaNormX = touchPanNormX - lastPageNormX
                            lastPageNormX = touchPanNormX
                            renderer.particleOverlay.onLauncherPageSwipe(touchPanNormX, deltaNormX)
                            renderer.updateLauncherPageOffset(touchPanNormX)
                            syncParticleLoopAndSensors()
                        }
                    }
                }

                MotionEvent.ACTION_UP -> {
                    if (canParticleTouch) {
                        renderer.particleOverlay.onTouchUp()
                    }
                    val wasTouchPan = touchPanActive
                    touchPanActive = false
                    if (wasTouchPan && canTouchPan) {
                        touchVelocityTracker?.let { vt ->
                            vt.addMovement(event)
                            vt.computeCurrentVelocity(1000)
                            val vx = vt.xVelocity
                            if (kotlin.math.abs(vx) > 120f) {
                                val viewW = renderer.getSurfaceSize().first.takeIf { it > 0 }
                                    ?: resources.displayMetrics.widthPixels.coerceAtLeast(1)
                                touchPanNormX = (touchPanNormX - (vx / (viewW * 1.65f)) * 0.24f).coerceIn(-1f, 1f)
                                renderer.updateLauncherPageOffset(touchPanNormX)
                                syncParticleLoopAndSensors()
                            }
                        }
                    }
                    touchVelocityTracker?.recycle()
                    touchVelocityTracker = null
                    if (doubleTapEnabled && !wasTouchPan) {
                        val now = SystemClock.uptimeMillis()
                        val pressDuration = now - downTime
                        if (!isPointerMoved && pressDuration < TAP_MAX_DURATION_MS) {
                            val sinceLastTap = now - lastTapUpTime
                            val tapDist = hypot(event.x - lastTapUpX, event.y - lastTapUpY)
                            if (sinceLastTap in DOUBLE_TAP_MIN_GAP_MS..DOUBLE_TAP_MAX_GAP_MS &&
                                tapDist <= doubleTapSlopPx
                            ) {
                                lastTapUpTime = 0L
                                triggerNextWallpaperOnAllEngines()
                            } else {
                                lastTapUpTime = now
                                lastTapUpX = event.x
                                lastTapUpY = event.y
                            }
                        } else {
                            lastTapUpTime = 0L
                        }
                    }
                }

                MotionEvent.ACTION_CANCEL -> {
                    if (canParticleTouch) {
                        renderer.particleOverlay.onTouchUp()
                    }
                    isPointerMoved = true
                    touchPanActive = false
                    touchVelocityTracker?.recycle()
                    touchVelocityTracker = null
                    lastTapUpTime = 0L
                }
            }
        }

        private suspend fun resolveEffectiveOverlayConfigs(
            filePath: String?,
            baseParticle: ParallaxEffectConfig,
            baseGlass: LiquidGlassBoxConfig
        ): Pair<ParallaxEffectConfig, LiquidGlassBoxConfig> {
            val bindings = FolderEffectBindingStore.load(applicationContext)
            var folderId: Long? = null
            if (!filePath.isNullOrBlank()) {
                val favs = com.example.wallpaperchanger.data.preferences.FavoritesStore.load(applicationContext)
                val dao = WallpaperDatabase.getInstance(applicationContext).wallpaperDao()
                val img = dao.getImageByPath(filePath)
                folderId = when {
                    img != null -> img.folderId
                    filePath in favs -> WallpaperRepository.FAVORITES_VIRTUAL_FOLDER_ID
                    else -> null
                }
            }
            val binding = folderId?.let { bindings[it] }
            val nextParticle = if (binding?.particlePreset != null) {
                baseParticle.copy(particlePreset = binding.particlePreset)
            } else {
                baseParticle
            }
            val isSystemNight = (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val effectiveStyle = when {
                binding?.dockStyle != null -> binding.dockStyle
                baseGlass.autoDarkDockEnabled && isSystemNight -> DockGlassStyle.SMOKED_OBSIDIAN
                else -> baseGlass.style
            }
            val nextGlass = if (effectiveStyle != baseGlass.style) {
                baseGlass.copy(style = effectiveStyle)
            } else {
                baseGlass
            }
            return nextParticle to nextGlass
        }

        override fun onDestroy() {
            particleLoopRunning = false
            choreographer.removeFrameCallback(particleFrameCallback)
            if (glassLightSensorRegistered) {
                sensorManager?.unregisterListener(glassLightListener)
                glassLightSensorRegistered = false
            }
            if (sensorRegistered) {
                sensorManager?.unregisterListener(gravityListener)
                sensorRegistered = false
            }
            activeEngines.remove(this)
            loadJob?.cancel()
            settingsJob?.cancel()
            renderer.release()
            engineScope.cancel()
            super.onDestroy()
        }

        private fun ensureInitialWallpaperLoaded() {
            engineScope.launch {
                val initialPath = withContext(Dispatchers.IO) {
                    val config = repository.getOrCreateConfig()
                    val saved = config.currentWallpaperPath
                    if (saved != null && File(saved).isFile) {
                        saved
                    } else {
                        repository.pickNextWallpaper()
                    }
                }
                if (initialPath != null) {
                    loadAndDisplay(initialPath, animate = false, fxSpec = null)
                } else {
                    renderer.drawStaticFrame()
                }
            }
        }

        fun snapOngoingTransitionForNewSwitch() {
            if (renderer.isTransitionRunning()) {
                renderer.snapOngoingTransitionIfAny()
            }
        }

        fun loadAndDisplay(filePath: String, animate: Boolean, fxSpec: ResolvedFxSpec?) {
            val (surfW, surfH) = renderer.getSurfaceSize()
            val reqW = if (surfW > 0) surfW else resources.displayMetrics.widthPixels
            val reqH = if (surfH > 0) surfH else resources.displayMetrics.heightPixels
            val useAutoRotate = landscapeMode == com.example.wallpaperchanger.data.preferences.LandscapeWallpaperMode.AUTO_ROTATE
            val useRotateAngle = autoRotateAngle
            val useRotateMirror = autoRotateMirror

            skipNextAnimation = false
            loadJob?.cancel()
            loadJob = engineScope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    val raw = BitmapDecoder.decodeSampledBitmap(filePath, reqW, reqH)
                    if (raw != null) {
                        BitmapDecoder.applyAutoRotationIfNeeded(
                            bitmap = raw,
                            targetWidth = reqW,
                            targetHeight = reqH,
                            autoRotateEnabled = useAutoRotate,
                            rotateAngle = useRotateAngle,
                            mirror = useRotateMirror
                        )
                    } else {
                        null
                    }
                }
                if (bitmap != null) {
                    currentPath = filePath
                    val (effPair, debugLevel) = withContext(Dispatchers.IO) {
                        val pair = resolveEffectiveOverlayConfigs(
                            filePath = filePath,
                            baseParticle = ParallaxConfigStore.getCachedOrLoad(applicationContext),
                            baseGlass = LiquidGlassConfigStore.getCachedOrLoad(applicationContext)
                        )
                        val lvl = com.example.wallpaperchanger.data.preferences.AppPreferences
                            .getInstance(applicationContext)
                            .readFxBehaviorOptionsMultiProcess()
                            .fxDebugLevel
                        pair to lvl
                    }
                    val (effParticle, effGlass) = effPair
                    renderer.particleOverlay.updateConfig(effParticle)
                    renderer.particleOverlay.updateLiquidGlassConfig(effGlass)
                    particleGravityWindEnabled = effParticle.gravityWindEnabled
                    syncSensorRegistration()
                    val shouldAnimate = animate && isActiveOnDesktop() && fxSpec != null && !skipNextAnimation
                    skipNextAnimation = false
                    if (shouldAnimate) {
                        renderer.transitionTo(bitmap, fxSpec!!)
                    } else {
                        renderer.setBitmapImmediate(bitmap)
                    }
                    if (animate) {
                        when (debugLevel) {
                            com.example.wallpaperchanger.data.preferences.FxDebugLevel.OFF -> Unit
                            com.example.wallpaperchanger.data.preferences.FxDebugLevel.BASIC -> {
                                showDebugMessage("已切换壁纸")
                            }
                            com.example.wallpaperchanger.data.preferences.FxDebugLevel.VERBOSE -> {
                                val msg = if (fxSpec != null) {
                                    "已切换壁纸 · 动效 #${fxSpec.preset.id} ${fxSpec.preset.name} (${fxSpec.ease.name})"
                                } else {
                                    "已切换壁纸"
                                }
                                showDebugMessage(msg)
                            }
                        }
                    }
                    syncParticleLoopAndSensors()
                    syncGlassLightSensor(effGlass.enabled && effGlass.showBox)
                }
            }
        }
    }

    companion object {
        private const val TAP_MAX_DURATION_MS = 220L
        private const val DOUBLE_TAP_MIN_GAP_MS = 40L
        private const val DOUBLE_TAP_MAX_GAP_MS = 320L
    }
}
