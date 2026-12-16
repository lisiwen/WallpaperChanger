package com.example.wallpaperchanger.ui.screens.settings

import android.graphics.Bitmap
import android.graphics.Rect
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.wallpaperchanger.core.bitmap.BitmapDecoder
import com.example.wallpaperchanger.engine.LiquidGlassBoxConfig
import com.example.wallpaperchanger.engine.LiquidGlassConfigStore
import com.example.wallpaperchanger.engine.ParallaxConfigStore
import com.example.wallpaperchanger.engine.ParallaxEffectConfig
import com.example.wallpaperchanger.engine.ParticlePreset
import com.example.wallpaperchanger.engine.ParticleStackStyle
import com.example.wallpaperchanger.engine.WallpaperParticleOverlay
import com.example.wallpaperchanger.engine.WallpaperRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ParallaxEffectSettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val config by ParallaxConfigStore.state.collectAsState()
    val glassConfig by LiquidGlassConfigStore.state.collectAsState()
    var panelExpanded by remember { mutableStateOf(true) }
    var activeSliderKey by remember { mutableStateOf<String?>(null) }
    var bgBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val particleOverlay = remember { WallpaperParticleOverlay() }

    fun applyAndSave(next: ParallaxEffectConfig, notify: Boolean = true) {
        particleOverlay.updateConfig(next)
        ParallaxConfigStore.save(context, next, notifyService = notify)
    }

    fun applyAndSaveGlass(next: LiquidGlassBoxConfig, notify: Boolean = true) {
        particleOverlay.updateLiquidGlassConfig(next)
        LiquidGlassConfigStore.save(context, next, notifyService = notify)
    }

    LaunchedEffect(Unit) {
        ParallaxConfigStore.load(context).let {
            particleOverlay.updateConfig(it)
        }
        LiquidGlassConfigStore.load(context).let {
            particleOverlay.updateLiquidGlassConfig(it)
        }
        val bmp = withContext(Dispatchers.IO) {
            val repo = WallpaperRepository.getInstance(context)
            val cur = repo.getOrCreateConfig().currentWallpaperPath
            val path = if (!cur.isNullOrBlank() && File(cur).isFile) cur else repo.pickNextWallpaper()
            if (!path.isNullOrBlank()) BitmapDecoder.decodeSampledBitmap(path, 1080, 1920) else null
        }
        bgBitmap = bmp
    }

    LaunchedEffect(activeSliderKey) {
        if (activeSliderKey == null) {
            com.example.wallpaperchanger.engine.WallpaperControlBus.notifySettingsChanged(context)
        }
    }

    val isGhostDragging = activeSliderKey != null
    val chromeAlpha by animateFloatAsState(
        targetValue = if (isGhostDragging) 0f else 1f,
        label = "ghostChromeAlpha"
    )
    val panelBgAlpha by animateFloatAsState(
        targetValue = if (isGhostDragging) 0f else 0.78f,
        label = "ghostPanelBgAlpha"
    )

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        // Isolated full-screen Canvas preview so slider recompositions never jitter the wallpaper
        ParticlePreviewCanvas(
            bgBitmap = bgBitmap,
            particleOverlay = particleOverlay
        )

        // Top bar (hidden during Ghost-Drag)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .alpha(chromeAlpha),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(end = 14.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = Color.White
                    )
                }
                Text(
                    text = "重力粒子飘落实验室",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
        }

        // Bottom collapsible frosted settings panel
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF10131A).copy(alpha = panelBgAlpha))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(chromeAlpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "桌面粒子效果（实时叠加于壁纸与过渡动效）",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
                IconButton(onClick = { panelExpanded = !panelExpanded }) {
                    Icon(
                        imageVector = if (panelExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = "展开/收起",
                        tint = Color.White
                    )
                }
            }

            AnimatedVisibility(visible = panelExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { particleOverlay.triggerShake(0.75f, 0.05f) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Default.Vibration, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("模拟阵风")
                        }
                        OutlinedButton(
                            onClick = {
                                applyAndSave(ParallaxEffectConfig())
                                applyAndSaveGlass(LiquidGlassBoxConfig())
                                Toast.makeText(context, "已恢复默认粒子与液态玻璃参数", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("恢复默认", color = Color.White)
                        }
                    }

                    Column(modifier = Modifier.alpha(chromeAlpha)) {
                        Text(
                            text = "粒子样式",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ParticlePreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = config.particlePreset == preset,
                                    onClick = { applyAndSave(config.copy(particlePreset = preset)) },
                                    label = { Text(preset.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        labelColor = Color.White,
                                        selectedLabelColor = Color.Black,
                                        selectedContainerColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    if (config.particlePreset != ParticlePreset.OFF) {
                        GhostDragSliderRow(
                            key = "pSize",
                            activeKey = activeSliderKey,
                            label = "粒子大小",
                            valueText = "${(config.particleSizeScale * 100).roundToInt()}%",
                            value = config.particleSizeScale,
                            range = 0.5f..2.2f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSave(config.copy(particleSizeScale = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "pCount",
                            activeKey = activeSliderKey,
                            label = "粒子数量",
                            valueText = "${config.particleCount}",
                            value = config.particleCount.toFloat(),
                            range = 10f..300f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = {
                                applyAndSave(config.copy(particleCount = it.roundToInt().coerceIn(0, 300)), notify = false)
                            }
                        )
                        GhostDragSliderRow(
                            key = "pSpeed",
                            activeKey = activeSliderKey,
                            label = "下落速度",
                            valueText = "${(config.fallSpeedScale * 100).roundToInt()}%",
                            value = config.fallSpeedScale,
                            range = 0.3f..2.5f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSave(config.copy(fallSpeedScale = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "pStack",
                            activeKey = activeSliderKey,
                            label = "堆积高度",
                            valueText = "${(config.maxStackHeightRatio * 100).roundToInt()}%",
                            value = config.maxStackHeightRatio,
                            range = 0.01f..0.20f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSave(config.copy(maxStackHeightRatio = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "pCorner",
                            activeKey = activeSliderKey,
                            label = "底部圆角",
                            valueText = "${config.stackCornerRadiusDp.roundToInt()}dp",
                            value = config.stackCornerRadiusDp,
                            range = 0f..48f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSave(config.copy(stackCornerRadiusDp = it), notify = false) }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = config.stackCornerConvex,
                                onClick = { applyAndSave(config.copy(stackCornerConvex = true)) },
                                label = { Text("正圆角（外凸贴合）") },
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = Color.White,
                                    selectedLabelColor = Color.Black,
                                    selectedContainerColor = Color.White
                                )
                            )
                                FilterChip(
                                selected = !config.stackCornerConvex,
                                onClick = { applyAndSave(config.copy(stackCornerConvex = false)) },
                                label = { Text("反圆角（内凹）") },
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = Color.White,
                                    selectedLabelColor = Color.Black,
                                    selectedContainerColor = Color.White
                                )
                            )
                        }

                        Column(modifier = Modifier.alpha(chromeAlpha)) {
                            Text(
                                text = "底部堆积样式",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ParticleStackStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = config.stackStyle == style,
                                        onClick = { applyAndSave(config.copy(stackStyle = style)) },
                                        label = { Text(style.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            labelColor = Color.White,
                                            selectedLabelColor = Color.Black,
                                            selectedContainerColor = Color.White
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Liquid Glass Box can be used completely standalone even when particles are OFF
                    Row(
                        modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("液态玻璃停落框（iOS 26 质感）", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Switch(
                            checked = glassConfig.enabled,
                            onCheckedChange = { applyAndSaveGlass(glassConfig.copy(enabled = it)) }
                        )
                    }
                    if (glassConfig.enabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("显示液态玻璃框体", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = glassConfig.showBox,
                                onCheckedChange = { applyAndSaveGlass(glassConfig.copy(showBox = it)) }
                            )
                        }
                        GhostDragSliderRow(
                            key = "sWidth",
                            activeKey = activeSliderKey,
                            label = "框体宽度",
                            valueText = "${(glassConfig.widthRatio * 100).roundToInt()}%",
                            value = glassConfig.widthRatio,
                            range = 0.25f..1f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(widthRatio = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "sHeight",
                            activeKey = activeSliderKey,
                            label = "框体高度",
                            valueText = "${(glassConfig.heightRatio * 100).roundToInt()}%",
                            value = glassConfig.heightRatio,
                            range = 0.03f..0.30f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(heightRatio = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "sX",
                            activeKey = activeSliderKey,
                            label = "框体左右位置",
                            valueText = "${(glassConfig.centerXRatio * 100).roundToInt()}%",
                            value = glassConfig.centerXRatio,
                            range = 0.10f..0.90f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(centerXRatio = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "sY",
                            activeKey = activeSliderKey,
                            label = "框体距底高度",
                            valueText = "${(glassConfig.bottomMarginRatio * 100).roundToInt()}%",
                            value = glassConfig.bottomMarginRatio,
                            range = 0f..0.80f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(bottomMarginRatio = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "sCorner",
                            activeKey = activeSliderKey,
                            label = "框体圆角",
                            valueText = "${glassConfig.cornerRadiusDp.roundToInt()}dp",
                            value = glassConfig.cornerRadiusDp,
                            range = 0f..48f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(cornerRadiusDp = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "sOpacity",
                            activeKey = activeSliderKey,
                            label = "玻璃磨砂透明度",
                            valueText = "${(glassConfig.glassOpacity * 100).roundToInt()}%",
                            value = glassConfig.glassOpacity,
                            range = 0f..0.75f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(glassOpacity = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "sRefract",
                            activeKey = activeSliderKey,
                            label = "边缘折射强度",
                            valueText = "${(glassConfig.refractionStrength * 100).roundToInt()}%",
                            value = glassConfig.refractionStrength,
                            range = 0f..2.5f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(refractionStrength = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "sDisp",
                            activeKey = activeSliderKey,
                            label = "边缘色散强度",
                            valueText = "${(glassConfig.dispersionStrength * 100).roundToInt()}%",
                            value = glassConfig.dispersionStrength,
                            range = 0f..2.5f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(dispersionStrength = it), notify = false) }
                        )
                        GhostDragSliderRow(
                            key = "sRim",
                            activeKey = activeSliderKey,
                            label = "镜面高光亮度",
                            valueText = "${(glassConfig.rimHighlightIntensity * 100).roundToInt()}%",
                            value = glassConfig.rimHighlightIntensity,
                            range = 0f..2.0f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { applyAndSaveGlass(glassConfig.copy(rimHighlightIntensity = it), notify = false) }
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun ParticlePreviewCanvas(
    bgBitmap: Bitmap?,
    particleOverlay: WallpaperParticleOverlay
) {
    var frameTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { ms -> frameTick = ms }
        }
    }
    val previewMatrix = remember { android.graphics.Matrix() }
    val previewPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG) }
    Canvas(modifier = Modifier.fillMaxSize()) {
        @Suppress("UNUSED_EXPRESSION")
        frameTick
        val nativeCanvas = drawContext.canvas.nativeCanvas
        val w = size.width.toInt().coerceAtLeast(1)
        val h = size.height.toInt().coerceAtLeast(1)
        val bmp = bgBitmap
        var usedMatrix: android.graphics.Matrix? = null
        if (bmp != null && !bmp.isRecycled) {
            val scale = maxOf(w.toFloat() / bmp.width, h.toFloat() / bmp.height)
            val dx = (w - bmp.width * scale) * 0.5f
            val dy = (h - bmp.height * scale) * 0.5f
            previewMatrix.reset()
            previewMatrix.postScale(scale, scale)
            previewMatrix.postTranslate(dx, dy)
            nativeCanvas.drawBitmap(bmp, previewMatrix, previewPaint)
            usedMatrix = previewMatrix
        }
        particleOverlay.draw(nativeCanvas, w, h, bmp, usedMatrix)
    }
}

@Composable
private fun GhostDragSliderRow(
    key: String,
    activeKey: String?,
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onActiveChange: (String?) -> Unit,
    onValueChange: (Float) -> Unit
) {
    val visibleAlpha = if (activeKey == null || activeKey == key) 1f else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(visibleAlpha)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = {
                onActiveChange(key)
                onValueChange(it)
            },
            onValueChangeFinished = { onActiveChange(null) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
            )
        )
    }
}
