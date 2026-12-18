package com.example.wallpaperchanger.shortcut

import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.wallpaperchanger.MainActivity
import com.example.wallpaperchanger.core.storage.ExternalAppOpener
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
        val widgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        showOverlay(mode, widgetId)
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

    private fun showOverlay(mode: String, widgetId: Int) {
        removeOverlay()

        val container = object : FrameLayout(this) {
            private var backCallback: OnBackInvokedCallback? = null

            override fun onAttachedToWindow() {
                super.onAttachedToWindow()
                requestFocus()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val cb = OnBackInvokedCallback { stopSelf() }
                    backCallback = cb
                    findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                        OnBackInvokedDispatcher.PRIORITY_OVERLAY,
                        cb
                    )
                }
            }

            override fun onDetachedFromWindow() {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    backCallback?.let { cb ->
                        findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(cb)
                    }
                    backCallback = null
                }
                super.onDetachedFromWindow()
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    stopSelf()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        container.isFocusable = true
        container.isFocusableInTouchMode = true
        container.setViewTreeLifecycleOwner(this)
        container.setViewTreeSavedStateRegistryOwner(this)

        val composeView = ComposeView(this).apply {
            setContent {
                var activeMode by remember { mutableStateOf(mode) }
                val autoCloseMenu = true
                ThemedShortcutOverlayWrapper(onDismiss = { stopSelf() }) { requestClose ->
                    when (activeMode) {
                        MODE_WALLPAPER_MENU -> WallpaperQuickMenuCard(
                            onNextWallpaper = {
                                WallpaperControlBus.requestNextWallpaper(this@ShortcutOverlayService)
                            },
                            onOpenFolderPicker = { activeMode = MODE_FOLDER_PICKER },
                            onOpenWallpaperPicker = { activeMode = MODE_WALLPAPER_PICKER },
                            onViewOriginal = {
                                CoroutineScope(Dispatchers.IO).launch {
                                    val path = WallpaperRepository.getInstance(applicationContext)
                                        .getOrCreateConfig().currentWallpaperPath
                                    val preferred = ExternalAppOpener.getPreferredPackage(applicationContext)
                                    withContext(Dispatchers.Main) {
                                        if (path.isNullOrBlank() || !File(path).exists()) {
                                            Toast.makeText(applicationContext, "当前暂无壁纸", Toast.LENGTH_SHORT).show()
                                        } else if (!preferred.isNullOrBlank()) {
                                            ExternalAppOpener.openWithRawFilePath(applicationContext, path, preferred)
                                        } else {
                                            startActivity(
                                                Intent(applicationContext, ShortcutPickerDialogActivity::class.java).apply {
                                                    action = ShortcutHelper.ACTION_VIEW_ORIGINAL
                                                    putExtra(ShortcutPickerDialogActivity.EXTRA_FILE_PATH, path)
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    }
                                }
                            },
                            onOpenWallpaperSettings = {
                                startActivity(
                                    Intent(applicationContext, MainActivity::class.java).apply {
                                        putExtra(MainActivity.EXTRA_INITIAL_TAB, 2)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                    }
                                )
                            },
                            onDismiss = { stopSelf() },
                            autoCloseMenu = autoCloseMenu,
                            requestClose = requestClose
                        )

                        MODE_FOLDER_PICKER -> LargeFolderPickerCard(
                            onSelectAll = {
                                val appCtx = applicationContext
                                CoroutineScope(Dispatchers.IO).launch {
                                    WallpaperRepository.getInstance(appCtx)
                                        .updateConfig { it.copy(activeFolderId = -1L) }
                                    WallpaperControlBus.requestNextWallpaper(appCtx)
                                }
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

                        else -> LargeWallpaperPickerCard(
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
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        try {
            windowManager?.addView(container, params)
            container.post { container.requestFocus() }
            rootContainer = container
        } catch (_: Throwable) {
            rootContainer = null
            stopSelf()
        }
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
        const val MODE_WALLPAPER_MENU = "wallpaper_menu"
    }
}
