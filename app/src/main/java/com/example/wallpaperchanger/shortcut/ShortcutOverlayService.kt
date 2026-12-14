package com.example.wallpaperchanger.shortcut

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * WindowManager overlay service for zero-flash desktop shortcut pickers
 * when SYSTEM_ALERT_WINDOW is granted.
 */
class ShortcutOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private var windowManager: WindowManager? = null
    private var rootContainer: FrameLayout? = null

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_WALLPAPER_PICKER
        showOverlay(mode)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        removeOverlay()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    private fun showOverlay(mode: String) {
        removeOverlay()

        val container = object : FrameLayout(this) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    stopSelf()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        container.setViewTreeLifecycleOwner(this)
        container.setViewTreeSavedStateRegistryOwner(this)

        val composeView = ComposeView(this).apply {
            setContent {
                ThemedShortcutOverlayWrapper(onDismiss = { stopSelf() }) { requestClose ->
                    if (mode == MODE_FOLDER_PICKER) {
                        LargeFolderPickerCard(
                            onSelectAll = {
                                CoroutineScope(Dispatchers.IO).launch {
                                    WallpaperRepository.getInstance(applicationContext)
                                        .updateConfig { it.copy(activeFolderId = -1L) }
                                }
                                WallpaperControlBus.requestNextWallpaper(this@ShortcutOverlayService)
                                stopSelf()
                            },
                            onSelectFolder = { folder ->
                                WallpaperControlBus.requestSwitchFolders(
                                    this@ShortcutOverlayService,
                                    listOf(folder.id)
                                )
                                stopSelf()
                            },
                            onDismiss = { stopSelf() },
                            requestClose = requestClose
                        )
                    } else {
                        LargeWallpaperPickerCard(
                            onSelectPath = { path ->
                                WallpaperControlBus.requestDisplayPath(
                                    this@ShortcutOverlayService,
                                    path
                                )
                                stopSelf()
                            },
                            onDismiss = { stopSelf() },
                            requestClose = requestClose
                        )
                    }
                }
            }
        }
        container.addView(composeView)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        windowManager?.addView(container, params)
        rootContainer = container
    }

    private fun removeOverlay() {
        rootContainer?.let { view ->
            try {
                windowManager?.removeViewImmediate(view)
            } catch (_: Exception) {
            }
        }
        rootContainer = null
    }

    companion object {
        const val EXTRA_MODE = "extra_mode"
        const val MODE_WALLPAPER_PICKER = "wallpaper_picker"
        const val MODE_FOLDER_PICKER = "folder_picker"
    }
}
