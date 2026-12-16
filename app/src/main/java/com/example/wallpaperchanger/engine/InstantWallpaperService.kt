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
                        it.onLockOrScreenStateChanged()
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

    private fun triggerNextWallpaperOnAllEngines() {
        if (activeEngines.any { it.finishOngoingTransitionIfAny() }) {
            return
        }
        serviceScope.launch {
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
            }
        }
    }

    private fun triggerPreviousWallpaperOnAllEngines() {
        if (activeEngines.any { it.finishOngoingTransitionIfAny() }) {
            return
        }
        serviceScope.launch {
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
                val validIds = folderIds.filter { it > 0L }
                if (validIds.isNotEmpty()) {
                    val dao = WallpaperDatabase.getInstance(applicationContext).wallpaperDao()
                    dao.setOnlyFoldersEnabled(validIds)
                    repository.updateConfig { it.copy(activeFolderId = -1L) }
                }
                val path = repository.pickNextWallpaper(folderIdsOverride = validIds)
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
            return dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 120f
        }

        private val renderer = WallpaperRenderer(
            holderProvider = { surfaceHolder },
            isVisibleProvider = { isVisible },
            displayRefreshRateProvider = { currentDisplayRefreshRate() }
        )

        private var loadJob: Job? = null
        private var currentPath: String? = null
        @Volatile
        private var skipNextAnimation: Boolean = false

        @Volatile
        private var doubleTapEnabled: Boolean = true

        @Volatile
        private var gravityParallaxEnabled: Boolean = false
        private var gravityParallaxIntensity: Int = 130
        private var gravitySensitivityPercent: Int = 100
        private var gravityAutoCenterEnabled: Boolean = true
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
                if (!particleLoopRunning || !isActiveOnDesktop() || !renderer.particleOverlay.isActive()) {
                    particleLoopRunning = false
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
        private val rotationMatrix = FloatArray(9)
        private val orientationAngles = FloatArray(3)

        private val gravityListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (!gravityParallaxEnabled || !isActiveOnDesktop()) return

                val nowMs = SystemClock.uptimeMillis()
                val minIntervalMs = (900f / currentDisplayRefreshRate()).toLong().coerceIn(5L, 16L)
                if (nowMs - lastSensorDrawMs < minIntervalMs) return

                val rawX: Float
                val rawY: Float
                if (usingRotationVector) {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    rawX = -orientationAngles[2]
                    rawY = -orientationAngles[1]
                } else {
                    rawX = event.values[0]
                    rawY = event.values[1]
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
                        baselineGy = 4.5f
                    }
                    filteredGx = rawX
                    filteredGy = rawY
                    baselineInitialized = true
                    lastSensorDrawMs = nowMs
                    return
                }

                val sens = (gravitySensitivityPercent.coerceIn(50, 200) / 100f)
                val alpha = (0.34f * sens).coerceIn(0.18f, 0.60f)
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

                if (abs(normX - lastRenderedNormX) > 0.008f ||
                    abs(normY - lastRenderedNormY) > 0.008f
                ) {
                    lastSensorDrawMs = nowMs
                    lastRenderedNormX = normX
                    lastRenderedNormY = normY
                    val intensityFactor = gravityParallaxIntensity.coerceIn(50, 250) / 100f
                    renderer.updateParallaxTilt(
                        normX = normX,
                        normY = normY,
                        tiltDeg = -normX * 1.8f * intensityFactor
                    )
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

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            refreshCachedSettings()
        }

        fun refreshCachedSettings() {
            engineScope.launch {
                val triple = withContext(Dispatchers.IO) {
                    Triple(
                        repository.getOrCreateConfig(),
                        ParallaxConfigStore.load(applicationContext),
                        LiquidGlassConfigStore.load(applicationContext)
                    )
                }
                val config = triple.first
                val pCfg = triple.second
                val gCfg = triple.third
                doubleTapEnabled = !config.isPaused && config.changeOnDoubleTap
                gravityParallaxEnabled = config.gravityParallaxEnabled
                gravityParallaxIntensity = config.gravityParallaxIntensity
                gravitySensitivityPercent = config.gravitySensitivityPercent
                gravityAutoCenterEnabled = config.gravityAutoCenterEnabled

                val scaleMode = WallpaperScaleMode.entries
                    .firstOrNull { it.name == config.scaleModeName } ?: WallpaperScaleMode.FILL
                renderer.updateRenderOptions(
                    newScaleMode = scaleMode,
                    newDimPercent = config.dimPercent,
                    newParallaxEnabled = config.gravityParallaxEnabled
                )
                renderer.particleOverlay.updateConfig(pCfg)
                renderer.particleOverlay.updateLiquidGlassConfig(gCfg)
                syncSensorRegistration()
                syncParticleLoopAndSensors()
                syncGlassLightSensor(gCfg.enabled && gCfg.showBox)
                if (!renderer.particleOverlay.isActive() && !renderer.isTransitionRunning()) {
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

        private fun syncParticleLoopAndSensors() {
            val active = renderer.particleOverlay.isActive() && isActiveOnDesktop()
            renderer.syncParticleSurfaceFrameRate(active)
            if (active && !particleLoopRunning) {
                particleLoopRunning = true
                choreographer.postFrameCallback(particleFrameCallback)
            } else if (!active && particleLoopRunning) {
                particleLoopRunning = false
                choreographer.removeFrameCallback(particleFrameCallback)
            }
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
            val shouldRegister = gravityParallaxEnabled && isActiveOnDesktop()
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
                refreshCachedSettings()
            }
        }

        override fun onTouchEvent(event: MotionEvent) {
            super.onTouchEvent(event)
            if (!doubleTapEnabled) return

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    downTime = SystemClock.uptimeMillis()
                    isPointerMoved = false
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!isPointerMoved) {
                        val dist = hypot(event.x - downX, event.y - downY)
                        if (dist > touchSlop) {
                            isPointerMoved = true
                        }
                    }
                }

                MotionEvent.ACTION_UP -> {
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

                MotionEvent.ACTION_CANCEL -> {
                    isPointerMoved = true
                    lastTapUpTime = 0L
                }
            }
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

        fun finishOngoingTransitionIfAny(): Boolean {
            if (loadJob?.isActive == true) {
                skipNextAnimation = true
                return true
            }
            return false
        }

        fun loadAndDisplay(filePath: String, animate: Boolean, fxSpec: ResolvedFxSpec?) {
            val (surfW, surfH) = renderer.getSurfaceSize()
            val reqW = if (surfW > 0) surfW else resources.displayMetrics.widthPixels
            val reqH = if (surfH > 0) surfH else resources.displayMetrics.heightPixels

            skipNextAnimation = false
            loadJob?.cancel()
            loadJob = engineScope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    BitmapDecoder.decodeSampledBitmap(filePath, reqW, reqH)
                }
                if (bitmap != null) {
                    currentPath = filePath
                    val shouldAnimate = animate && isActiveOnDesktop() && fxSpec != null && !skipNextAnimation
                    skipNextAnimation = false
                    if (shouldAnimate) {
                        renderer.transitionTo(bitmap, fxSpec!!)
                    } else {
                        renderer.setBitmapImmediate(bitmap)
                    }
                    syncParticleLoopAndSensors()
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
