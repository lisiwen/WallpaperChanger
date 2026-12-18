package com.example.wallpaperchanger.ui.screens.settings

import android.graphics.Bitmap
import android.graphics.Rect
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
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
import com.example.wallpaperchanger.engine.DockGlassStyle
import com.example.wallpaperchanger.engine.DockThemePreset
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
    initialTab: Int = 0,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val config by ParallaxConfigStore.state.collectAsState()
    val glassConfig by LiquidGlassConfigStore.state.collectAsState()
    var activeTab by remember(initialTab) { mutableStateOf(initialTab.coerceIn(0, 1)) }
    var alignTop by remember(activeTab) { mutableStateOf(activeTab == 1) }
    var panelExpanded by remember { mutableStateOf(true) }
    var activeSliderKey by remember { mutableStateOf<String?>(null) }
    var editingParticleSlot by remember { mutableStateOf<com.example.wallpaperchanger.engine.CustomParticleSlot?>(null) }
    var editingDockSlot by remember { mutableStateOf<com.example.wallpaperchanger.engine.CustomDockSlot?>(null) }

    fun applyAndSave(next: ParallaxEffectConfig, notify: Boolean = true) {
        ParallaxConfigStore.save(context, next, notifyService = notify)
    }

    fun applyAndSaveGlass(next: LiquidGlassBoxConfig, notify: Boolean = true) {
        LiquidGlassConfigStore.save(context, next, notifyService = notify)
    }

    LaunchedEffect(Unit) {
        ParallaxConfigStore.load(context)
        LiquidGlassConfigStore.load(context)
    }

    LaunchedEffect(activeSliderKey) {
        val showGuide = activeSliderKey == "pSceneOrigin" || activeSliderKey == "pSceneSpread"
        com.example.wallpaperchanger.engine.WallpaperControlBus.setSceneGuidePreview(context, showGuide)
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

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0E14))) {
        // Top bar (hidden during Ghost-Drag)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .alpha(chromeAlpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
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
                    text = if (activeTab == 0) "重力粒子飘落实验室" else "桌面玻璃 Dock 实验室",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }
            Text(
                text = if (alignTop) "弹窗置底" else "弹窗置顶",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { alignTop = !alignTop }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        // Collapsible frosted settings panel (Top or Bottom)
        Column(
            modifier = Modifier
                .align(if (alignTop) Alignment.TopCenter else Alignment.BottomCenter)
                .then(
                    if (alignTop) Modifier.statusBarsPadding().padding(top = 56.dp)
                    else Modifier.navigationBarsPadding()
                )
                .fillMaxWidth()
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        label = { Text("粒子飘落") },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color.White,
                            selectedLabelColor = Color.Black,
                            selectedContainerColor = Color.White
                        )
                    )
                    FilterChip(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        label = { Text("玻璃 Dock") },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color.White,
                            selectedLabelColor = Color.Black,
                            selectedContainerColor = Color.White
                        )
                    )
                }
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
                        .verticalScroll(rememberScrollState(), enabled = activeSliderKey == null),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeTab == 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(chromeAlpha),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                com.example.wallpaperchanger.engine.WallpaperControlBus.requestShakeParticles(context)
                            },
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
                                Toast.makeText(context, "已恢复默认粒子参数", Toast.LENGTH_SHORT).show()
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            config.customSlots.forEach { slot ->
                                FilterChip(
                                    selected = false,
                                    onClick = { applyAndSave(config.applyCustomSlot(slot)) },
                                    label = { Text("★ ${slot.name}") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "编辑${slot.name}",
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { editingParticleSlot = slot }
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "删除${slot.name}",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    applyAndSave(config.deleteCustomSlot(slot.slotIndex))
                                                    Toast.makeText(context, "已删除${slot.name}", Toast.LENGTH_SHORT).show()
                                                }
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = Color(0xFFFFE082))
                                )
                            }
                            for (idx in 1..2) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        applyAndSave(config.saveToCustomSlot(idx))
                                        Toast.makeText(context, "已保存当前粒子到预设 $idx", Toast.LENGTH_SHORT).show()
                                    },
                                    label = { Text("+ 存预设$idx") },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = Color.White.copy(alpha = 0.85f))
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
                            onValueChange = {
                                applyAndSave(config.copy(particleSizeScale = it.roundToIntPct()), notify = false)
                            }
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
                            onValueChange = {
                                applyAndSave(config.copy(fallSpeedScale = it.roundToIntPct()), notify = false)
                            }
                        )
                        GhostDragSliderRow(
                            key = "pStack",
                            activeKey = activeSliderKey,
                            label = "堆积高度",
                            valueText = "${(config.maxStackHeightRatio * 100).roundToInt()}%",
                            value = config.maxStackHeightRatio,
                            range = 0.01f..0.12f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = {
                                applyAndSave(config.copy(maxStackHeightRatio = it.roundToIntPct()), notify = false)
                            }
                        )
                        GhostDragSliderRow(
                            key = "pCorner",
                            activeKey = activeSliderKey,
                            label = "底部圆角",
                            valueText = "${config.stackCornerRadiusDp.roundToInt()}dp",
                            value = config.stackCornerRadiusDp,
                            range = 0f..48f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = {
                                applyAndSave(config.copy(stackCornerRadiusDp = it.roundToInt().toFloat()), notify = false)
                            }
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
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            com.example.wallpaperchanger.engine.ParticleContainerMode.entries.forEach { cMode ->
                                FilterChip(
                                    selected = config.containerMode == cMode,
                                    onClick = { applyAndSave(config.copy(containerMode = cMode)) },
                                    label = { Text(cMode.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        labelColor = Color.White,
                                        selectedLabelColor = Color.Black,
                                        selectedContainerColor = Color.White
                                    )
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("重力倾斜风吹效果", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = config.gravityWindEnabled,
                                onCheckedChange = { applyAndSave(config.copy(gravityWindEnabled = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("手部触摸粒子反馈", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = config.touchFeedbackEnabled,
                                onCheckedChange = { applyAndSave(config.copy(touchFeedbackEnabled = it)) }
                            )
                        }
                        if (config.touchFeedbackEnabled) {
                            Column(modifier = Modifier.alpha(chromeAlpha)) {
                                Text(
                                    text = "触摸反馈模式",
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
                                    com.example.wallpaperchanger.engine.ParticleTouchMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = config.touchFeedbackMode == mode,
                                            onClick = { applyAndSave(config.copy(touchFeedbackMode = mode)) },
                                            label = { Text(mode.label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                labelColor = Color.White,
                                                selectedLabelColor = Color.Black,
                                                selectedContainerColor = Color.White
                                            )
                                        )
                                    }
                                }
                            }
                            GhostDragSliderRow(
                                key = "pTouchStrength",
                                activeKey = activeSliderKey,
                                label = "触摸反馈力度",
                                valueText = "${(config.touchFeedbackStrength * 100f).roundToInt()}%",
                                value = config.touchFeedbackStrength,
                                range = 0.3f..2.0f,
                                onActiveChange = { activeSliderKey = it },
                                onValueChange = { applyAndSave(config.copy(touchFeedbackStrength = it.roundToIntPct()), notify = false) }
                            )
                            GhostDragSliderRow(
                                key = "pTouchRadius",
                                activeKey = activeSliderKey,
                                label = "触摸感应半径",
                                valueText = "${config.touchRadiusDp.roundToInt()}dp",
                                value = config.touchRadiusDp,
                                range = 60f..220f,
                                onActiveChange = { activeSliderKey = it },
                                onValueChange = { applyAndSave(config.copy(touchRadiusDp = it.roundToInt().toFloat()), notify = false) }
                            )
                        }
                        if (config.containerMode == com.example.wallpaperchanger.engine.ParticleContainerMode.FULLSCREEN &&
                            (config.particlePreset == ParticlePreset.FIREFLY ||
                            config.particlePreset == ParticlePreset.KOI_POND ||
                            config.particlePreset == ParticlePreset.BUBBLE ||
                            config.particlePreset == ParticlePreset.AURORA_STAR ||
                            config.particlePreset == ParticlePreset.BUTTERFLY ||
                            config.particlePreset == ParticlePreset.JELLYFISH)
                        ) {
                            GhostDragSliderRow(
                                key = "pSceneOrigin",
                                activeKey = activeSliderKey,
                                label = "底部出现位置",
                                valueText = "${(config.sceneOriginBottomRatio * 100f).roundToInt()}%",
                                value = config.sceneOriginBottomRatio,
                                range = 0f..0.80f,
                                onActiveChange = { activeSliderKey = it },
                                onValueChange = { applyAndSave(config.copy(sceneOriginBottomRatio = it.roundToIntPct()), notify = false) }
                            )
                            GhostDragSliderRow(
                                key = "pSceneSpread",
                                activeKey = activeSliderKey,
                                label = "扩散最远距离",
                                valueText = "${(config.sceneSpreadRatio * 100f).roundToInt()}%",
                                value = config.sceneSpreadRatio,
                                range = 0.05f..1.0f,
                                onActiveChange = { activeSliderKey = it },
                                onValueChange = { applyAndSave(config.copy(sceneSpreadRatio = it.roundToIntPct()), notify = false) }
                            )
                        }
                    }
                    } else {

                    // Liquid Glass Box can be used completely standalone even when particles are OFF
                    Row(
                        modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("桌面玻璃 Dock 栏", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "重置",
                                color = Color.White.copy(alpha = 0.75f),
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        applyAndSaveGlass(
                                            LiquidGlassBoxConfig(
                                                enabled = glassConfig.enabled,
                                                showBox = true,
                                                customSlots = glassConfig.customSlots
                                            )
                                        )
                                        Toast.makeText(context, "已恢复默认玻璃 Dock 参数", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                            Switch(
                                checked = glassConfig.enabled,
                                onCheckedChange = { applyAndSaveGlass(glassConfig.copy(enabled = it)) }
                            )
                        }
                    }
                    if (glassConfig.enabled) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .alpha(chromeAlpha),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DockGlassStyle.entries.forEach { st ->
                                FilterChip(
                                    selected = glassConfig.style == st,
                                    onClick = { applyAndSaveGlass(glassConfig.copy(style = st)) },
                                    label = { Text(st.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        labelColor = Color.White,
                                        selectedLabelColor = Color.Black,
                                        selectedContainerColor = Color.White
                                    )
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("显示玻璃框体", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = glassConfig.showBox,
                                onCheckedChange = { applyAndSaveGlass(glassConfig.copy(showBox = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("解锁渐显动效", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = glassConfig.unlockFadeInEnabled,
                                onCheckedChange = { applyAndSaveGlass(glassConfig.copy(unlockFadeInEnabled = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("自适应壁纸明暗（亮压暗 / 暗提亮）", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = glassConfig.adaptiveBrightnessEnabled,
                                onCheckedChange = { applyAndSaveGlass(glassConfig.copy(adaptiveBrightnessEnabled = it)) }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("自动提取壁纸色", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = glassConfig.autoWallpaperTintEnabled,
                                onCheckedChange = {
                                    applyAndSaveGlass(glassConfig.copy(autoWallpaperTintEnabled = it))
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("自定义玻璃颜色", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = glassConfig.customTintEnabled,
                                onCheckedChange = {
                                    applyAndSaveGlass(glassConfig.copy(customTintEnabled = it))
                                }
                            )
                        }
                        if (glassConfig.customTintEnabled) {
                            val presetColors = listOf(
                                0xFFEAF4FFL to "冰晶白",
                                0xFF93C5FDL to "晴空蓝",
                                0xFFC4B5FDL to "极光紫",
                                0xFFFDA4AFL to "樱花粉",
                                0xFFFCD34DL to "香槟金",
                                0xFF6EE7B7L to "翡翠青",
                                0xFF1E293BL to "深曜黑"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .alpha(chromeAlpha),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                presetColors.forEach { (hex, label) ->
                                    val selected = glassConfig.customTintColorHex == hex
                                    FilterChip(
                                        selected = selected,
                                        onClick = { applyAndSaveGlass(glassConfig.copy(customTintColorHex = hex)) },
                                        leadingIcon = {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                                    .background(Color(hex))
                                            )
                                        },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            labelColor = Color.White,
                                            selectedLabelColor = Color.Black,
                                            selectedContainerColor = Color.White
                                        )
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("夜间自动切换暗夜曜石", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                            Switch(
                                checked = glassConfig.autoDarkDockEnabled,
                                onCheckedChange = { applyAndSaveGlass(glassConfig.copy(autoDarkDockEnabled = it)) }
                            )
                        }
                        Text(
                            text = "风格 + 位置一键方案 & 自定义槽位",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            modifier = Modifier.alpha(chromeAlpha)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .alpha(chromeAlpha),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DockThemePreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = false,
                                    onClick = { applyAndSaveGlass(glassConfig.applyThemePreset(preset)) },
                                    label = { Text(preset.label) },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = Color.White)
                                )
                            }
                            glassConfig.customSlots.forEach { slot ->
                                FilterChip(
                                    selected = false,
                                    onClick = { applyAndSaveGlass(glassConfig.applyCustomSlot(slot)) },
                                    label = { Text("★ ${slot.name}") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "编辑${slot.name}",
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { editingDockSlot = slot }
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "删除${slot.name}",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable {
                                                    applyAndSaveGlass(glassConfig.deleteCustomSlot(slot.slotIndex))
                                                    Toast.makeText(context, "已删除${slot.name}", Toast.LENGTH_SHORT).show()
                                                }
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = Color(0xFFFFE082))
                                )
                            }
                            for (idx in 1..2) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        applyAndSaveGlass(glassConfig.saveToCustomSlot(idx))
                                        Toast.makeText(context, "已保存当前 Dock 到方案 $idx", Toast.LENGTH_SHORT).show()
                                    },
                                    label = { Text("+ 存为方案$idx") },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = Color.White.copy(alpha = 0.85f))
                                )
                            }
                        }
                        GhostDragSliderRow(
                            key = "sWidth",
                            activeKey = activeSliderKey,
                            label = "框体宽度",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", glassConfig.widthRatio * 100f),
                            value = glassConfig.widthRatio,
                            range = 0.70f..1f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = {
                                applyAndSaveGlass(glassConfig.copy(widthRatio = it.roundToTenthPct()), notify = false)
                            }
                        )
                        GhostDragSliderRow(
                            key = "sHeight",
                            activeKey = activeSliderKey,
                            label = "框体高度",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", glassConfig.heightRatio * 100f),
                            value = glassConfig.heightRatio,
                            range = 0.06f..0.20f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = {
                                applyAndSaveGlass(glassConfig.copy(heightRatio = it.roundToTenthPct()), notify = false)
                            }
                        )
                        GhostDragSliderRow(
                            key = "sX",
                            activeKey = activeSliderKey,
                            label = "框体左右位置",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", glassConfig.centerXRatio * 100f),
                            value = glassConfig.centerXRatio,
                            range = 0.35f..0.65f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = {
                                val pct = it.roundToTenthPct()
                                val snapped = if (kotlin.math.abs(pct - 0.50f) < 0.008f) 0.50f else pct
                                applyAndSaveGlass(glassConfig.copy(centerXRatio = snapped), notify = false)
                            },
                            onValueChangeFinished = {
                                com.example.wallpaperchanger.engine.WallpaperControlBus.notifySettingsChanged(context)
                            }
                        )
                        GhostDragSliderRow(
                            key = "sY",
                            activeKey = activeSliderKey,
                            label = "框体距底高度",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", glassConfig.bottomMarginRatio * 100f),
                            value = glassConfig.bottomMarginRatio,
                            range = 0.01f..0.25f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = {
                                applyAndSaveGlass(glassConfig.copy(bottomMarginRatio = it.roundToTenthPct()), notify = false)
                            }
                        )
                        GhostDragSliderRow(
                            key = "sCorner",
                            activeKey = activeSliderKey,
                            label = "框体圆角",
                            valueText = String.format(java.util.Locale.US, "%.1fdp", glassConfig.cornerRadiusDp),
                            value = glassConfig.cornerRadiusDp,
                            range = 0f..120f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = {
                                applyAndSaveGlass(glassConfig.copy(cornerRadiusDp = (it * 10f).roundToInt() / 10f), notify = false)
                            }
                        )
                        val mat = glassConfig.currentParams()
                        GhostDragSliderRow(
                            key = "sTint",
                            activeKey = activeSliderKey,
                            label = "${glassConfig.style.label} · 底色浓度",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", mat.tintOpacity * 100f),
                            value = mat.tintOpacity,
                            range = 0f..0.60f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { v ->
                                applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(tintOpacity = v.roundToTenthPct()) }, notify = false)
                            }
                        )
                        GhostDragSliderRow(
                            key = "sBlur",
                            activeKey = activeSliderKey,
                            label = "${glassConfig.style.label} · 磨砂模糊",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", mat.blurIntensity * 100f),
                            value = mat.blurIntensity,
                            range = 0f..1.5f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { v ->
                                applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(blurIntensity = v.roundToTenthPct()) }, notify = false)
                            }
                        )
                        GhostDragSliderRow(
                            key = "sRefract",
                            activeKey = activeSliderKey,
                            label = "${glassConfig.style.label} · 边缘折射",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", mat.refractionStrength * 100f),
                            value = mat.refractionStrength,
                            range = 0f..2.5f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { v ->
                                applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(refractionStrength = v.roundToTenthPct()) }, notify = false)
                            }
                        )
                        if (glassConfig.style == DockGlassStyle.LIQUID_GLASS ||
                            glassConfig.style == DockGlassStyle.PRISMATIC_EDGE ||
                            glassConfig.style == DockGlassStyle.CRYSTAL_WATER ||
                            glassConfig.style == DockGlassStyle.AURORA_IRIDESCENT ||
                            glassConfig.style == DockGlassStyle.WARM_AMBER_GLASS
                        ) {
                            GhostDragSliderRow(
                                key = "sDisp",
                                activeKey = activeSliderKey,
                                label = "${glassConfig.style.label} · 光谱色散",
                                valueText = String.format(java.util.Locale.US, "%.1f%%", mat.dispersionStrength * 100f),
                                value = mat.dispersionStrength,
                                range = 0f..2.5f,
                                onActiveChange = { activeSliderKey = it },
                                onValueChange = { v ->
                                    applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(dispersionStrength = v.roundToTenthPct()) }, notify = false)
                                }
                            )
                        }
                        if (glassConfig.style == DockGlassStyle.FROSTED_MATTE) {
                            GhostDragSliderRow(
                                key = "sGrain",
                                activeKey = activeSliderKey,
                                label = "${glassConfig.style.label} · 噪点颗粒感",
                                valueText = String.format(java.util.Locale.US, "%.1f%%", mat.grainStrength * 100f),
                                value = mat.grainStrength,
                                range = 0f..1.0f,
                                onActiveChange = { activeSliderKey = it },
                                onValueChange = { v ->
                                    applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(grainStrength = v.roundToTenthPct()) }, notify = false)
                                }
                            )
                        }
                        GhostDragSliderRow(
                            key = "sRim",
                            activeKey = activeSliderKey,
                            label = "${glassConfig.style.label} · 高光边强度",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", mat.rimIntensity * 100f),
                            value = mat.rimIntensity,
                            range = 0f..2.0f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { v ->
                                applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(rimIntensity = v.roundToTenthPct()) }, notify = false)
                            }
                        )
                        if (glassConfig.style == DockGlassStyle.HYPEROS_SOFT_LIGHT ||
                            glassConfig.style == DockGlassStyle.AURORA_IRIDESCENT
                        ) {
                            GhostDragSliderRow(
                                key = "sAmb",
                                activeKey = activeSliderKey,
                                label = "${glassConfig.style.label} · 环境色融合",
                                valueText = String.format(java.util.Locale.US, "%.1f%%", mat.ambientTintStrength * 100f),
                                value = mat.ambientTintStrength,
                                range = 0f..0.45f,
                                onActiveChange = { activeSliderKey = it },
                                onValueChange = { v ->
                                    applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(ambientTintStrength = v.roundToTenthPct()) }, notify = false)
                                }
                            )
                        }
                        GhostDragSliderRow(
                            key = "sShadow",
                            activeKey = activeSliderKey,
                            label = "${glassConfig.style.label} · 投影深度",
                            valueText = String.format(java.util.Locale.US, "%.1f%%", mat.shadowOpacity * 100f),
                            value = mat.shadowOpacity,
                            range = 0f..0.60f,
                            onActiveChange = { activeSliderKey = it },
                            onValueChange = { v ->
                                applyAndSaveGlass(glassConfig.withUpdatedCurrentParams { it.copy(shadowOpacity = v.roundToTenthPct()) }, notify = false)
                            }
                        )
                    }
                    }

                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }

    editingParticleSlot?.let { slot ->
        var nameInput by remember(slot.slotIndex) { mutableStateOf(slot.name) }
        AlertDialog(
            onDismissRequest = { editingParticleSlot = null },
            title = { Text("编辑粒子预设") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        label = { Text("预设名称") }
                    )
                    Text(
                        "保存后将同时用当前滑块参数覆盖该预设",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val saved = config.saveToCustomSlot(slot.slotIndex, nameInput.trim().ifEmpty { slot.name })
                    applyAndSave(saved)
                    editingParticleSlot = null
                    Toast.makeText(context, "已更新粒子预设", Toast.LENGTH_SHORT).show()
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingParticleSlot = null }) { Text("取消") }
            }
        )
    }

    editingDockSlot?.let { slot ->
        var nameInput by remember(slot.slotIndex) { mutableStateOf(slot.name) }
        AlertDialog(
            onDismissRequest = { editingDockSlot = null },
            title = { Text("编辑 Dock 方案") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        label = { Text("方案名称") }
                    )
                    Text(
                        "保存后将使用当前 Dock 位置与材质参数覆盖该方案",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val saved = glassConfig.saveToCustomSlot(slot.slotIndex, nameInput.trim().ifEmpty { slot.name })
                    applyAndSaveGlass(saved)
                    editingDockSlot = null
                    Toast.makeText(context, "已更新 Dock 方案", Toast.LENGTH_SHORT).show()
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingDockSlot = null }) { Text("取消") }
            }
        )
    }
}

private fun Float.roundToIntPct(): Float = (this * 100f).roundToInt() / 100f
private fun Float.roundToTenthPct(): Float = (this * 1000f).roundToInt() / 1000f

@Composable
private fun GhostDragSliderRow(
    key: String,
    activeKey: String?,
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onActiveChange: (String?) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {}
) {
    val context = LocalContext.current
    val visibleAlpha = if (activeKey == null || activeKey == key) 1f else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(visibleAlpha)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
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
        com.example.wallpaperchanger.ui.components.PrecisionSlider(
            value = value.coerceIn(range.start, range.endInclusive),
            range = range,
            onDragStart = { onActiveChange(key) },
            onValueChange = {
                onActiveChange(key)
                onValueChange(it)
            },
            onValueChangeFinished = {
                onActiveChange(null)
                onValueChangeFinished()
                com.example.wallpaperchanger.engine.WallpaperControlBus.notifySettingsChanged(context)
            }
        )
    }
}
