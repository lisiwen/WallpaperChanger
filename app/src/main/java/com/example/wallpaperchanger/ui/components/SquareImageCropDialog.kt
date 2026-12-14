package com.example.wallpaperchanger.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import com.example.wallpaperchanger.shortcut.PresetIconStore
import java.io.File
import kotlin.math.max

/**
 * Large interactive 1:1 square image cropper supporting pinch-to-zoom, zoom slider,
 * true aspect-ratio panning, and strict boundary clamping so the image never leaves empty gaps.
 */
@Composable
fun SquareImageCropDialog(
    sourceFilePath: String,
    onDismiss: () -> Unit,
    onCropped: (savedIconPath: String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val cropBoxDp = 280.dp
    val cropBoxPx = with(density) { cropBoxDp.toPx() }

    val sourceBitmap = remember(sourceFilePath) {
        BitmapDecoder.decodeSampledBitmap(sourceFilePath, 1280, 1280)
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var saveToPresets by remember { mutableStateOf(true) }

    fun clampOffset(raw: Offset, currentScale: Float): Offset {
        val bmp = sourceBitmap ?: return Offset.Zero
        if (cropBoxPx <= 0f || bmp.width <= 0 || bmp.height <= 0) return Offset.Zero

        val baseScale = max(cropBoxPx / bmp.width.toFloat(), cropBoxPx / bmp.height.toFloat())
        val renderedW = bmp.width * baseScale * currentScale
        val renderedH = bmp.height * baseScale * currentScale
        val maxDx = ((renderedW - cropBoxPx) * 0.5f).coerceAtLeast(0f)
        val maxDy = ((renderedH - cropBoxPx) * 0.5f).coerceAtLeast(0f)
        return Offset(
            x = raw.x.coerceIn(-maxDx, maxDx),
            y = raw.y.coerceIn(-maxDy, maxDy)
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "自由裁剪方形图标",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "双指缩放或拖动滑块，单指平移取景",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (sourceBitmap == null) {
                    Text("无法读取图片文件")
                } else {
                    val baseScale = max(
                        cropBoxPx / sourceBitmap.width.toFloat(),
                        cropBoxPx / sourceBitmap.height.toFloat()
                    )
                    val renderedWDp = with(density) { (sourceBitmap.width * baseScale * scale).toDp() }
                    val renderedHDp = with(density) { (sourceBitmap.height * baseScale * scale).toDp() }

                    Box(
                        modifier = Modifier
                            .size(cropBoxDp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black)
                            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                            .pointerInput(sourceBitmap) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                    scale = nextScale
                                    offset = clampOffset(offset + pan, nextScale)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = sourceBitmap.asImageBitmap(),
                            contentDescription = "裁剪预览",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .requiredSize(renderedWDp, renderedHDp)
                                .graphicsLayer(
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "缩放 ${String.format("%.1fx", scale)}",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(68.dp)
                        )
                        Slider(
                            value = scale,
                            onValueChange = { next ->
                                scale = next
                                offset = clampOffset(offset, next)
                            },
                            valueRange = 1f..4f,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = saveToPresets,
                            onCheckedChange = { saveToPresets = it },
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "同时保存到预置图标库",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("取消")
                    }
                    Button(
                        enabled = sourceBitmap != null,
                        onClick = {
                            val bmp = sourceBitmap ?: return@Button
                            val cropped = renderCroppedSquareBitmap(
                                src = bmp,
                                viewportPx = cropBoxPx,
                                userScale = scale,
                                userOffset = offset,
                                outputSizePx = 256
                            )
                            val outFile = if (saveToPresets) {
                                PresetIconStore.saveCroppedPresetIcon(
                                    context,
                                    cropped,
                                    File(sourceFilePath).nameWithoutExtension.take(12)
                                )
                            } else {
                                PresetIconStore.saveTempCroppedIcon(context, cropped)
                            }
                            cropped.recycle()
                            onCropped(outFile.absolutePath)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("确认裁剪")
                    }
                }
            }
        }
    }
}

private fun renderCroppedSquareBitmap(
    src: Bitmap,
    viewportPx: Float,
    userScale: Float,
    userOffset: Offset,
    outputSizePx: Int
): Bitmap {
    val out = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    val baseCropScale = max(
        outputSizePx.toFloat() / src.width.toFloat(),
        outputSizePx.toFloat() / src.height.toFloat()
    )
    val finalScale = baseCropScale * userScale
    val ratioToOutput = outputSizePx.toFloat() / viewportPx.coerceAtLeast(1f)

    val matrix = Matrix().apply {
        setScale(finalScale, finalScale)
        val baseDx = (outputSizePx - src.width * finalScale) * 0.5f
        val baseDy = (outputSizePx - src.height * finalScale) * 0.5f
        postTranslate(
            baseDx + userOffset.x * ratioToOutput,
            baseDy + userOffset.y * ratioToOutput
        )
    }

    canvas.drawBitmap(src, matrix, paint)
    return out
}
