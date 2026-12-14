package com.example.wallpaperchanger.shortcut

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import java.io.File
import java.io.FileOutputStream

object PresetIconStore {

    private const val PRESET_DIR = "preset_shortcut_icons"

    fun getPresetDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, PRESET_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Ensures a few tasteful built-in preset gradient icons exist on first launch,
     * and returns all saved preset icon files (both built-in and user-cropped).
     */
    fun listPresetIcons(context: Context): List<File> {
        val dir = getPresetDir(context)
        ensureBuiltInPresets(dir)
        return (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
    }

    fun saveCroppedPresetIcon(context: Context, bitmap: Bitmap, prefix: String = "custom"): File {
        val dir = getPresetDir(context)
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun saveTempCroppedIcon(context: Context, bitmap: Bitmap): File {
        val file = File(context.applicationContext.cacheDir, "cropped_sc_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun deletePresetIcon(file: File) {
        if (file.exists()) file.delete()
    }

    private fun ensureBuiltInPresets(dir: File) {
        val marker = File(dir, ".initialized_v1")
        if (marker.exists()) return

        val specs = listOf(
            Triple("preset_aurora.png", Color.parseColor("#2563EB"), Color.parseColor("#7C3AED")),
            Triple("preset_sunset.png", Color.parseColor("#F97316"), Color.parseColor("#EC4899")),
            Triple("preset_forest.png", Color.parseColor("#059669"), Color.parseColor("#10B981")),
            Triple("preset_midnight.png", Color.parseColor("#1E293B"), Color.parseColor("#475569"))
        )

        for ((name, c1, c2) in specs) {
            val outFile = File(dir, name)
            if (!outFile.exists()) {
                val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(0f, 0f, 256f, 256f, c1, c2, Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f, 0f, 256f, 256f, paint)
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(190, 255, 255, 255)
                    style = Paint.Style.STROKE
                    strokeWidth = 14f
                }
                canvas.drawCircle(128f, 128f, 62f, ringPaint)
                FileOutputStream(outFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                bmp.recycle()
            }
        }
        marker.createNewFile()
    }
}
