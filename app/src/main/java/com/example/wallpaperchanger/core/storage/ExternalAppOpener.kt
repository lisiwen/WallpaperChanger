package com.example.wallpaperchanger.core.storage

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.StrictMode
import android.widget.Toast
import java.io.File
import java.util.Locale

data class TargetAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

object ExternalAppOpener {

    private const val PREFS_NAME = "external_app_prefs"
    private const val KEY_PREFERRED_PACKAGE = "preferred_image_app_pkg"

    fun getPreferredPackage(context: Context): String? {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREFERRED_PACKAGE, null)
    }

    fun setPreferredPackage(context: Context, packageName: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PREFERRED_PACKAGE, packageName)
            .apply()
    }

    fun queryImageAndFileApps(context: Context): List<TargetAppInfo> {
        val pm = context.packageManager
        val dummyFileUri = Uri.fromFile(File("/storage/emulated/0/test.jpg"))

        val imageViewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(dummyFileUri, "image/*")
        }
        val resolveList = pm.queryIntentActivities(
            imageViewIntent,
            PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_ALL
        )

        val seenPackages = LinkedHashMap<String, TargetAppInfo>()
        for (ri in resolveList) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName) continue
            if (!seenPackages.containsKey(pkg)) {
                val label = ri.loadLabel(pm).toString()
                val icon = try {
                    ri.loadIcon(pm)
                } catch (_: Exception) {
                    null
                }
                seenPackages[pkg] = TargetAppInfo(pkg, label, icon)
            }
        }

        // Also include known file managers / viewers if installed
        val extraPackages = listOf(
            "bin.mt.plus",
            "com.mi.android.globalFileexplorer",
            "com.android.fileexplorer"
        )
        for (pkg in extraPackages) {
            if (!seenPackages.containsKey(pkg)) {
                try {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    val label = pm.getApplicationLabel(appInfo).toString()
                    val icon = pm.getApplicationIcon(appInfo)
                    seenPackages[pkg] = TargetAppInfo(pkg, label, icon)
                } catch (_: PackageManager.NameNotFoundException) {
                }
            }
        }

        return seenPackages.values.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    /**
     * Opens [filePath] in [targetPackage] using the RAW `file://` URI and raw string path extras
     * (never `content://`).
     */
    fun openWithRawFilePath(
        context: Context,
        filePath: String,
        targetPackage: String
    ): Boolean {
        val file = File(filePath)
        if (!file.exists()) {
            Toast.makeText(context, "原图文件不存在或已被移动", Toast.LENGTH_SHORT).show()
            return false
        }

        // Allow exposing raw file:// URI to the target app without FileUriExposedException
        val previousPolicy = StrictMode.getVmPolicy()
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())

        return try {
            val mimeType = when (file.extension.lowercase(Locale.ROOT)) {
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val rawUri = Uri.fromFile(file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(rawUri, mimeType)
                setPackage(targetPackage)
                putExtra("path", file.absolutePath)
                putExtra("file_path", file.absolutePath)
                putExtra(Intent.EXTRA_TEXT, file.absolutePath)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            setPreferredPackage(context, targetPackage)
            true
        } catch (_: Exception) {
            // Fallback for file managers (like MT Manager) that prefer launch intent with path extra
            try {
                val launch = context.packageManager.getLaunchIntentForPackage(targetPackage)?.apply {
                    action = Intent.ACTION_VIEW
                    data = Uri.fromFile(file)
                    putExtra("path", file.absolutePath)
                    putExtra("file_path", file.absolutePath)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launch != null) {
                    context.startActivity(launch)
                    setPreferredPackage(context, targetPackage)
                    true
                } else {
                    Toast.makeText(context, "该应用不支持直接打开此文件路径", Toast.LENGTH_SHORT).show()
                    false
                }
            } catch (e: Exception) {
                Toast.makeText(context, "打开失败: ${e.message}", Toast.LENGTH_SHORT).show()
                false
            }
        } finally {
            StrictMode.setVmPolicy(previousPolicy)
        }
    }
}
