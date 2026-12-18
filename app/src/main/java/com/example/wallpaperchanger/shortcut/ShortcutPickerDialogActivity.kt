package com.example.wallpaperchanger.shortcut

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.lifecycleScope
import com.example.wallpaperchanger.MainActivity
import com.example.wallpaperchanger.core.storage.ExternalAppOpener
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.ui.components.OpenWithAppDialog
import com.example.wallpaperchanger.ui.theme.WallpaperChangerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ShortcutPickerDialogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        disableTransitions()
        super.onCreate(savedInstanceState)

        when (intent?.action) {
            ACTION_WALLPAPER_MENU -> {
                setContent {
                    var subPicker by remember { mutableStateOf<String?>(null) }
                    val autoCloseMenu = true
                    Dialog(
                        onDismissRequest = { finish() },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        BackHandler { finish() }
                        ThemedShortcutOverlayWrapper(onDismiss = { finish() }) { requestClose ->
                            when {
                                subPicker == ShortcutOverlayService.MODE_FOLDER_PICKER -> LargeFolderPickerCard(
                                    onSelectAll = {
                                        val appCtx = applicationContext
                                        CoroutineScope(Dispatchers.IO).launch {
                                            WallpaperRepository.getInstance(appCtx)
                                                .updateConfig { it.copy(activeFolderId = -1L) }
                                            WallpaperControlBus.requestNextWallpaper(appCtx)
                                        }
                                        finish()
                                    },
                                    onSelectFolder = { folder ->
                                        WallpaperControlBus.requestSwitchFolders(
                                            this@ShortcutPickerDialogActivity,
                                            listOf(folder.id)
                                        )
                                        finish()
                                    },
                                    onDismiss = { finish() },
                                    requestClose = requestClose
                                )

                                subPicker == ShortcutOverlayService.MODE_WALLPAPER_PICKER -> LargeWallpaperPickerCard(
                                    onSelectPath = { path ->
                                        WallpaperControlBus.requestDisplayPath(
                                            this@ShortcutPickerDialogActivity,
                                            path
                                        )
                                        finish()
                                    },
                                    onDismiss = { finish() },
                                    requestClose = requestClose
                                )

                                else -> WallpaperQuickMenuCard(
                                    onNextWallpaper = {
                                        WallpaperControlBus.requestNextWallpaper(this@ShortcutPickerDialogActivity)
                                    },
                                    onOpenFolderPicker = { subPicker = ShortcutOverlayService.MODE_FOLDER_PICKER },
                                    onOpenWallpaperPicker = { subPicker = ShortcutOverlayService.MODE_WALLPAPER_PICKER },
                                    onViewOriginal = {
                                        lifecycleScope.launch(Dispatchers.IO) {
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
                                                            putExtra(EXTRA_FILE_PATH, path)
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
                                    onDismiss = { finish() },
                                    autoCloseMenu = autoCloseMenu,
                                    requestClose = requestClose
                                )
                            }
                        }
                    }
                }
            }

            ShortcutHelper.ACTION_FOLDER_PICKER -> {
                setContent {
                    Dialog(
                        onDismissRequest = { finish() },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        BackHandler { finish() }
                        ThemedShortcutOverlayWrapper(onDismiss = { finish() }) { requestClose ->
                            LargeFolderPickerCard(
                                onSelectAll = {
                                    val appCtx = applicationContext
                                    CoroutineScope(Dispatchers.IO).launch {
                                        WallpaperRepository.getInstance(appCtx)
                                            .updateConfig { it.copy(activeFolderId = -1L) }
                                        WallpaperControlBus.requestNextWallpaper(appCtx)
                                    }
                                    finish()
                                },
                                onSelectFolder = { folder ->
                                    WallpaperControlBus.requestSwitchFolders(
                                        this@ShortcutPickerDialogActivity,
                                        listOf(folder.id)
                                    )
                                    finish()
                                },
                                onDismiss = { finish() },
                                requestClose = requestClose
                            )
                        }
                    }
                }
            }

            ShortcutHelper.ACTION_VIEW_ORIGINAL -> {
                val path = intent?.getStringExtra(EXTRA_FILE_PATH)
                if (path.isNullOrBlank()) {
                    finish()
                    return
                }
                setContent {
                    WallpaperChangerTheme {
                        OpenWithAppDialog(
                            filePath = path,
                            onDismiss = { finish() }
                        )
                    }
                }
            }

            else -> {
                setContent {
                    Dialog(
                        onDismissRequest = { finish() },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        BackHandler { finish() }
                        ThemedShortcutOverlayWrapper(onDismiss = { finish() }) { requestClose ->
                            LargeWallpaperPickerCard(
                                onSelectPath = { path ->
                                    WallpaperControlBus.requestDisplayPath(
                                        this@ShortcutPickerDialogActivity,
                                        path
                                    )
                                    finish()
                                },
                                onDismiss = { finish() },
                                requestClose = requestClose
                            )
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun disableTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val ACTION_WALLPAPER_MENU = "com.example.wallpaperchanger.shortcut.WALLPAPER_MENU"
        const val EXTRA_FILE_PATH = "extra_file_path"
    }
}
