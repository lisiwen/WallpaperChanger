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
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Display
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import com.example.wallpaperchanger.data.local.WallpaperDatabase
import com.example.wallpaperchanger.data.preferences.TransitionEffect
import com.example.wallpaperchanger.data.preferences.WallpaperScaleMode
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
            if (intent.action == Intent.ACTION_USER_PRESENT) {
                serviceScope.launch {
                    val config = withContext(Dispatchers.IO) { repository.getOrCreateConfig() }
                    if (!config.isPaused && config.changeOnUnlock) {
                        triggerNextWallpaperOnAllEngines()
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
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = WallpaperRepository.getInstance(applicationContext)

        if (!unlockReceiverRegistered) {
            val unlockFilter = IntentFilter(Intent.ACTION_USER_PRESENT)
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
                addAction(WallpaperControlBus.ACTION_COMMAND_SET_PATH)
                addAction(WallpaperControlBus.ACTION_COMMAND_SWITCH_GROUP)
                addAction(WallpaperControlBus.ACTION_COMMAND_SWITCH_FOLDERS)
                addAction(WallpaperControlBus.ACTION_COMMAND_NEXT_ALBUM)
                addAction(WallpaperControlBus.ACTION_COMMAND_RELOAD_SETTINGS)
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

    private fun triggerNextWallpaperOnAllEngines() {
        serviceScope.launch {
            val (nextPath, fxSpec) = withContext(Dispatchers.IO) {
                val path = repository.pickNextWallpaper()
                val spec = repository.resolveNextFxSpec()
                path to spec
            }
            if (nextPath != null) {
                activeEngines.forEach { it.loadAndDisplay(nextPath, animate = true, fxSpec = fxSpec) }
            }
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
                val dao = WallpaperDatabase.getInstance(applicationContext).wallpaperDao()
                for (id in folderIds) {
                    if (id > 0L) dao.setFolderEnabled(id, true)
                }
                val path = repository.pickNextWallpaper(folderIdsOverride = folderIds)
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
                val currentFolderId = repository.getOrCreateConfig().activeFolderId
                val curIdx = folders.indexOfFirst { it.id == currentFolderId }
                val nextFolder = folders[(curIdx + 1).mod(folders.size)]
                dao.setFolderEnabled(nextFolder.id, true)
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
        private val renderer = WallpaperRenderer(
            holderProvider = { surfaceHolder },
            isVisibleProvider = { isVisible },
            displayRefreshRateProvider = {
                val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
                dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 120f
            }
        )

        private var loadJob: Job? = null
        private var currentPath: String? = null

        @Volatile
        private var doubleTapEnabled: Boolean = true

        @Volatile
        private var gravityParallaxEnabled: Boolean = false

        private val sensorManager by lazy {
            getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }
        private var sensorRegistered = false
        private var filteredGx = 0f
        private var filteredGy = 0f
        private var lastRenderedNormX = 0f
        private var lastRenderedNormY = 0f

        private val gravityListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (!gravityParallaxEnabled || !isVisible) return

                val gx = event.values[0]
                val gy = event.values[1]
                filteredGx += 0.14f * (gx - filteredGx)
                filteredGy += 0.14f * (gy - filteredGy)

                // Map gravity (~ -6..+6 m/s^2 tilt) to normalized -1..+1 shift & subtle tilt
                val normX = (filteredGx / 6.5f).coerceIn(-1f, 1f)
                val normY = ((filteredGy - 4.5f) / 6.5f).coerceIn(-1f, 1f)

                if (abs(normX - lastRenderedNormX) > 0.008f ||
                    abs(normY - lastRenderedNormY) > 0.008f
                ) {
                    lastRenderedNormX = normX
                    lastRenderedNormY = normY
                    renderer.updateParallaxTilt(
                        normX = normX,
                        normY = normY,
                        tiltDeg = -normX * 1.4f
                    )
                }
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
                val config = withContext(Dispatchers.IO) { repository.getOrCreateConfig() }
                doubleTapEnabled = !config.isPaused && config.changeOnDoubleTap
                gravityParallaxEnabled = config.gravityParallaxEnabled
                val scaleMode = WallpaperScaleMode.entries
                    .firstOrNull { it.name == config.scaleModeName } ?: WallpaperScaleMode.FILL
                renderer.updateRenderOptions(scaleMode, config.dimPercent, config.gravityParallaxEnabled)
                syncSensorRegistration()
            }
        }

        private fun syncSensorRegistration() {
            val shouldRegister = gravityParallaxEnabled && isVisible
            val sm = sensorManager ?: return
            if (shouldRegister && !sensorRegistered) {
                val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
                    ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                if (sensor != null) {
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
                // Re-decode cleanly if orientation changed significantly
                val path = currentPath
                if (path != null) {
                    loadAndDisplay(path, animate = false, fxSpec = null)
                }
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            syncSensorRegistration()
            if (visible) {
                renderer.drawStaticFrame()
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

        fun loadAndDisplay(filePath: String, animate: Boolean, fxSpec: ResolvedFxSpec?) {
            val (surfW, surfH) = renderer.getSurfaceSize()
            val reqW = if (surfW > 0) surfW else resources.displayMetrics.widthPixels
            val reqH = if (surfH > 0) surfH else resources.displayMetrics.heightPixels

            loadJob?.cancel()
            loadJob = engineScope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    BitmapDecoder.decodeSampledBitmap(filePath, reqW, reqH)
                }
                if (bitmap != null) {
                    currentPath = filePath
                    if (animate && fxSpec != null) {
                        renderer.transitionTo(bitmap, fxSpec)
                    } else {
                        renderer.setBitmapImmediate(bitmap)
                    }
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
