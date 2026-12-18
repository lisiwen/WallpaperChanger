package com.example.wallpaperchanger.core.bitmap

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.exifinterface.media.ExifInterface
import com.example.wallpaperchanger.data.preferences.WallpaperScaleMode
import java.io.File
import kotlin.math.max
import kotlin.math.min

object BitmapDecoder {

    private const val MAX_BITMAP_DIMENSION = 4096

    /**
     * Memory-safe decoding of a local image file:
     * 1. Reads bounds only (`inJustDecodeBounds = true`)
     * 2. Computes `inSampleSize` matching target screen dimensions
     * 3. Reads EXIF orientation and rotates/flips if necessary
     * 4. Handles OutOfMemoryError gracefully by retrying with doubled sample size
     */
    fun decodeSampledBitmap(
        filePath: String,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        val file = File(filePath)
        if (!file.exists() || !file.isFile || !file.canRead()) return null

        val safeReqW = reqWidth.coerceIn(1, MAX_BITMAP_DIMENSION)
        val safeReqH = reqHeight.coerceIn(1, MAX_BITMAP_DIMENSION)

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(filePath, boundsOptions)

        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return null
        }

        val exifOrientation = readExifOrientation(filePath)
        val isRotated90Or270 = exifOrientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            exifOrientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE

        val srcW = if (isRotated90Or270) boundsOptions.outHeight else boundsOptions.outWidth
        val srcH = if (isRotated90Or270) boundsOptions.outWidth else boundsOptions.outHeight

        var sampleSize = calculateInSampleSize(srcW, srcH, safeReqW, safeReqH)

        var decoded: Bitmap? = null
        for (attempt in 0..2) {
            try {
                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = if (attempt < 2) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
                    inMutable = false
                }
                decoded = BitmapFactory.decodeFile(filePath, decodeOptions)
                if (decoded != null) break
            } catch (_: OutOfMemoryError) {
                sampleSize *= 2
            }
        }

        if (decoded == null) return null

        return applyExifTransformation(decoded, exifOrientation)
    }

    /**
     * Automatically rotates (and optionally mirrors horizontally) a decoded bitmap
     * when its orientation differs from the target surface orientation.
     */
    fun applyAutoRotationIfNeeded(
        bitmap: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        autoRotateEnabled: Boolean,
        rotateAngle: Int,
        mirror: Boolean
    ): Bitmap {
        if (!autoRotateEnabled || targetWidth <= 0 || targetHeight <= 0) return bitmap
        val bmpW = bitmap.width
        val bmpH = bitmap.height
        if (bmpW == bmpH || targetWidth == targetHeight) return bitmap

        val isBmpLandscape = bmpW > bmpH
        val isTargetLandscape = targetWidth > targetHeight
        if (isBmpLandscape == isTargetLandscape) return bitmap

        val matrix = Matrix()
        val angle = if (rotateAngle == 270) 270f else 90f
        matrix.setRotate(angle)
        if (mirror) {
            matrix.postScale(-1f, 1f)
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bmpW, bmpH, matrix, true)
            if (rotated != bitmap) {
                bitmap.recycle()
            }
            rotated
        } catch (_: OutOfMemoryError) {
            bitmap
        }
    }

    /**
     * Computes a transformation matrix for [WallpaperScaleMode.FILL], [WallpaperScaleMode.FIT],
     * or [WallpaperScaleMode.STRETCH] with an optional [extraScale] (used for Zoom-Fade transition).
     */
    fun computeMatrix(
        bitmapWidth: Int,
        bitmapHeight: Int,
        viewWidth: Int,
        viewHeight: Int,
        scaleMode: WallpaperScaleMode,
        extraScale: Float = 1f
    ): Matrix {
        val matrix = Matrix()
        if (bitmapWidth <= 0 || bitmapHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            return matrix
        }

        val scaleX = viewWidth.toFloat() / bitmapWidth.toFloat()
        val scaleY = viewHeight.toFloat() / bitmapHeight.toFloat()

        when (scaleMode) {
            WallpaperScaleMode.STRETCH -> {
                val finalScaleX = scaleX * extraScale
                val finalScaleY = scaleY * extraScale
                val dx = (viewWidth - bitmapWidth * finalScaleX) * 0.5f
                val dy = (viewHeight - bitmapHeight * finalScaleY) * 0.5f
                matrix.setScale(finalScaleX, finalScaleY)
                matrix.postTranslate(dx, dy)
            }

            WallpaperScaleMode.FIT -> {
                val baseScale = min(scaleX, scaleY)
                val finalScale = baseScale * extraScale
                val dx = (viewWidth - bitmapWidth * finalScale) * 0.5f
                val dy = (viewHeight - bitmapHeight * finalScale) * 0.5f
                matrix.setScale(finalScale, finalScale)
                matrix.postTranslate(dx, dy)
            }

            WallpaperScaleMode.FILL -> {
                val baseScale = max(scaleX, scaleY)
                val finalScale = baseScale * extraScale
                val dx = (viewWidth - bitmapWidth * finalScale) * 0.5f
                val dy = (viewHeight - bitmapHeight * finalScale) * 0.5f
                matrix.setScale(finalScale, finalScale)
                matrix.postTranslate(dx, dy)
            }
        }
        return matrix
    }

    /**
     * Computes a CenterCrop transformation matrix with an optional extraScale
     * (used for Zoom-Fade transition).
     */
    fun computeCenterCropMatrix(
        bitmapWidth: Int,
        bitmapHeight: Int,
        viewWidth: Int,
        viewHeight: Int,
        extraScale: Float = 1f
    ): Matrix = computeMatrix(
        bitmapWidth = bitmapWidth,
        bitmapHeight = bitmapHeight,
        viewWidth = viewWidth,
        viewHeight = viewHeight,
        scaleMode = WallpaperScaleMode.FILL,
        extraScale = extraScale
    )

    /**
     * Decodes a local image and center-crops it into a square Bitmap for pinned shortcuts.
     */
    fun decodeSquareShortcutIcon(filePath: String, sizePx: Int = 256): Bitmap? {
        val sampled = decodeSampledBitmap(filePath, sizePx * 2, sizePx * 2) ?: return null
        val target = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val srcSize = min(sampled.width, sampled.height)
        val srcLeft = (sampled.width - srcSize) / 2
        val srcTop = (sampled.height - srcSize) / 2
        val srcRect = android.graphics.Rect(srcLeft, srcTop, srcLeft + srcSize, srcTop + srcSize)
        val dstRect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())

        canvas.drawBitmap(sampled, srcRect, dstRect, paint)
        if (sampled != target) {
            sampled.recycle()
        }
        return target
    }

    private fun calculateInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (srcHeight > reqHeight || srcWidth > reqWidth) {
            val halfHeight = srcHeight / 2
            val halfWidth = srcWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight &&
                (halfWidth / inSampleSize) >= reqWidth
            ) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun readExifOrientation(filePath: String): Int {
        return try {
            ExifInterface(filePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifTransformation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }

        return try {
            val transformed = Bitmap.createBitmap(
                bitmap,
                0,
                0,
                bitmap.width,
                bitmap.height,
                matrix,
                true
            )
            if (transformed != bitmap) {
                bitmap.recycle()
            }
            transformed
        } catch (_: OutOfMemoryError) {
            bitmap
        }
    }
}
