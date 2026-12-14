package com.example.wallpaperchanger.shortcut

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.lifecycleScope
import com.example.wallpaperchanger.engine.WallpaperControlBus
import com.example.wallpaperchanger.engine.WallpaperRepository
import com.example.wallpaperchanger.ui.components.OpenWithAppDialog
import com.example.wallpaperchanger.ui.theme.WallpaperChangerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ShortcutPickerDialogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        disableTransitions()
        super.onCreate(savedInstanceState)

        when (intent?.action) {
            ShortcutHelper.ACTION_FOLDER_PICKER -> {
                setContent {
                    Dialog(
                        onDismissRequest = { finish() },
                        properties = DialogProperties(usePlatformDefaultWidth = false)
                    ) {
                        ThemedShortcutOverlayWrapper(onDismiss = { finish() }) { requestClose ->
                            LargeFolderPickerCard(
                                onSelectAll = {
                                    lifecycleScope.launch(Dispatchers.IO) {
                                        WallpaperRepository.getInstance(applicationContext)
                                            .updateConfig { it.copy(activeFolderId = -1L) }
                                    }
                                    WallpaperControlBus.requestNextWallpaper(this@ShortcutPickerDialogActivity)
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
        const val EXTRA_FILE_PATH = "extra_file_path"
    }
}
