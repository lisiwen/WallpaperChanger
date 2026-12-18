package com.example.wallpaperchanger.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

enum class ParticlePreset(val label: String) {
    OFF("关闭"),
    DUST("微光尘埃"),
    PETAL("花瓣"),
    SNOW("细雪"),
    SPARK("星火"),
    FIREFLY("萤火虫草地"),
    KOI_POND("锦鲤池塘"),
    BUBBLE("梦幻泡泡"),
    AURORA_STAR("流星银河"),
    BUTTERFLY("蝴蝶花海"),
    JELLYFISH("深海水母")
}

enum class ParticleStackStyle(val label: String) {
    NATURAL_PILE("自然堆积"),
    FLAT_SCATTER("平铺散落"),
    EDGE_GLOW("底边微光"),
    NONE("不堆叠")
}

enum class ParticleTouchMode(val label: String) {
    SCATTER("拨开散射"),
    ATTRACT("指尖旋绕"),
    TRAIL("指尖生尘"),
    RIPPLE("水波震荡"),
    ALL("全效融合")
}

enum class ParticleContainerMode(val label: String) {
    FULLSCREEN("全屏桌面"),
    DOCK_INNER("仅限 Dock 内")
}

data class CustomParticleSlot(
    val slotIndex: Int,
    val name: String,
    val particlePreset: ParticlePreset,
    val particleSizeScale: Float,
    val particleCount: Int,
    val fallSpeedScale: Float,
    val maxStackHeightRatio: Float,
    val stackStyle: ParticleStackStyle,
    val stackCornerRadiusDp: Float,
    val stackCornerConvex: Boolean,
    val gravityWindEnabled: Boolean,
    val touchFeedbackEnabled: Boolean = true,
    val touchFeedbackMode: ParticleTouchMode = ParticleTouchMode.SCATTER,
    val touchFeedbackStrength: Float = 1.0f,
    val touchRadiusDp: Float = 120f,
    val sceneOriginBottomRatio: Float = 0.08f,
    val sceneSpreadRatio: Float = 0.32f,
    val containerMode: ParticleContainerMode = ParticleContainerMode.FULLSCREEN
)

data class ParallaxEffectConfig(
    val enabled: Boolean = false,
    val parallaxStrength: Float = 0.65f,
    val dampingFactor: Float = 0.55f,
    val blurIntensity: Float = 0.35f,
    val aberrationIntensity: Float = 0.45f,
    val particlePreset: ParticlePreset = ParticlePreset.SNOW,
    val particleSizeScale: Float = 1.0f,
    val particleCount: Int = 90,
    val fallSpeedScale: Float = 1.0f,
    val maxStackHeightRatio: Float = 0.04f,
    val stackStyle: ParticleStackStyle = ParticleStackStyle.NATURAL_PILE,
    val stackCornerRadiusDp: Float = 24f,
    val stackCornerConvex: Boolean = true,
    val gravityWindEnabled: Boolean = true,
    val touchFeedbackEnabled: Boolean = true,
    val touchFeedbackMode: ParticleTouchMode = ParticleTouchMode.SCATTER,
    val touchFeedbackStrength: Float = 1.0f,
    val touchRadiusDp: Float = 120f,
    val sceneOriginBottomRatio: Float = 0.08f,
    val sceneSpreadRatio: Float = 0.32f,
    val containerMode: ParticleContainerMode = ParticleContainerMode.FULLSCREEN,
    val customSlots: List<CustomParticleSlot> = emptyList()
) {
    fun saveToCustomSlot(slotIndex: Int, name: String = "粒子预设 $slotIndex"): ParallaxEffectConfig {
        val slot = CustomParticleSlot(
            slotIndex = slotIndex,
            name = name,
            particlePreset = particlePreset,
            particleSizeScale = particleSizeScale,
            particleCount = particleCount,
            fallSpeedScale = fallSpeedScale,
            maxStackHeightRatio = maxStackHeightRatio,
            stackStyle = stackStyle,
            stackCornerRadiusDp = stackCornerRadiusDp,
            stackCornerConvex = stackCornerConvex,
            gravityWindEnabled = gravityWindEnabled,
            touchFeedbackEnabled = touchFeedbackEnabled,
            touchFeedbackMode = touchFeedbackMode,
            touchFeedbackStrength = touchFeedbackStrength,
            touchRadiusDp = touchRadiusDp,
            sceneOriginBottomRatio = sceneOriginBottomRatio,
            sceneSpreadRatio = sceneSpreadRatio,
            containerMode = containerMode
        )
        val updated = customSlots.filterNot { it.slotIndex == slotIndex } + slot
        return copy(customSlots = updated.sortedBy { it.slotIndex })
    }

    fun renameCustomSlot(slotIndex: Int, newName: String): ParallaxEffectConfig {
        val clean = newName.trim().ifEmpty { return this }
        return copy(customSlots = customSlots.map {
            if (it.slotIndex == slotIndex) it.copy(name = clean) else it
        })
    }

    fun applyCustomSlot(slot: CustomParticleSlot): ParallaxEffectConfig = copy(
        particlePreset = slot.particlePreset,
        particleSizeScale = slot.particleSizeScale,
        particleCount = slot.particleCount,
        fallSpeedScale = slot.fallSpeedScale,
        maxStackHeightRatio = slot.maxStackHeightRatio,
        stackStyle = slot.stackStyle,
        stackCornerRadiusDp = slot.stackCornerRadiusDp,
        stackCornerConvex = slot.stackCornerConvex,
        gravityWindEnabled = slot.gravityWindEnabled,
        touchFeedbackEnabled = slot.touchFeedbackEnabled,
        touchFeedbackMode = slot.touchFeedbackMode,
        touchFeedbackStrength = slot.touchFeedbackStrength,
        touchRadiusDp = slot.touchRadiusDp,
        sceneOriginBottomRatio = slot.sceneOriginBottomRatio,
        sceneSpreadRatio = slot.sceneSpreadRatio,
        containerMode = slot.containerMode
    )

    fun deleteCustomSlot(slotIndex: Int): ParallaxEffectConfig =
        copy(customSlots = customSlots.filterNot { it.slotIndex == slotIndex })
}

object ParallaxConfigStore {
    private const val PREFS_NAME = "parallax_3d_effect_prefs"
    private const val FILE_NAME = "parallax_3d_config.json"

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(ParallaxEffectConfig())
    val state: StateFlow<ParallaxEffectConfig> = _state.asStateFlow()

    @Volatile
    private var loadedOnce = false

    fun load(context: Context): ParallaxEffectConfig {
        val appCtx = context.applicationContext
        val file = File(appCtx.filesDir, FILE_NAME)
        val cfg = try {
            if (file.exists()) {
                val json = JSONObject(file.readText())
                val slotsArr = json.optJSONArray("customSlots")
                val parsedSlots = buildList {
                    if (slotsArr != null) {
                        for (i in 0 until slotsArr.length()) {
                            val sl = slotsArr.optJSONObject(i) ?: continue
                            add(
                                CustomParticleSlot(
                                    slotIndex = sl.optInt("slotIndex", i + 1),
                                    name = sl.optString("name", "粒子预设 ${i + 1}"),
                                    particlePreset = ParticlePreset.entries.firstOrNull { it.name == sl.optString("particlePreset") }
                                        ?: ParticlePreset.SNOW,
                                    particleSizeScale = sl.optDouble("particleSizeScale", 1.0).toFloat().coerceIn(0.5f, 2.2f),
                                    particleCount = sl.optInt("particleCount", 90).coerceIn(0, 300),
                                    fallSpeedScale = sl.optDouble("fallSpeedScale", 1.0).toFloat().coerceIn(0.3f, 2.5f),
                                    maxStackHeightRatio = sl.optDouble("maxStackHeightRatio", 0.04).toFloat().coerceIn(0.01f, 0.20f),
                                    stackStyle = ParticleStackStyle.entries.firstOrNull { it.name == sl.optString("stackStyle") }
                                        ?: ParticleStackStyle.NATURAL_PILE,
                                    stackCornerRadiusDp = sl.optDouble("stackCornerRadiusDp", 24.0).toFloat().coerceIn(0f, 48f),
                                    stackCornerConvex = sl.optBoolean("stackCornerConvex", true),
                                    gravityWindEnabled = sl.optBoolean("gravityWindEnabled", true),
                                    touchFeedbackEnabled = sl.optBoolean("touchFeedbackEnabled", true),
                                    touchFeedbackMode = ParticleTouchMode.entries.firstOrNull {
                                        it.name == sl.optString("touchFeedbackMode")
                                    } ?: ParticleTouchMode.SCATTER,
                                    touchFeedbackStrength = sl.optDouble("touchFeedbackStrength", 1.0).toFloat().coerceIn(0.3f, 2.0f),
                                    touchRadiusDp = sl.optDouble("touchRadiusDp", 120.0).toFloat().coerceIn(60f, 220f),
                                    sceneOriginBottomRatio = sl.optDouble("sceneOriginBottomRatio", 0.08).toFloat().coerceIn(0f, 0.80f),
                                    sceneSpreadRatio = sl.optDouble("sceneSpreadRatio", 0.32).toFloat().coerceIn(0.05f, 1.0f),
                                    containerMode = ParticleContainerMode.entries.firstOrNull {
                                        it.name == sl.optString("containerMode")
                                    } ?: ParticleContainerMode.FULLSCREEN
                                )
                            )
                        }
                    }
                }
                ParallaxEffectConfig(
                    enabled = json.optBoolean("enabled", false),
                    parallaxStrength = json.optDouble("parallaxStrength", 0.65).toFloat().coerceIn(0f, 1.5f),
                    dampingFactor = json.optDouble("dampingFactor", 0.55).toFloat().coerceIn(0.15f, 1f),
                    blurIntensity = json.optDouble("blurIntensity", 0.35).toFloat().coerceIn(0f, 1f),
                    aberrationIntensity = json.optDouble("aberrationIntensity", 0.45).toFloat().coerceIn(0f, 1f),
                    particlePreset = ParticlePreset.entries.firstOrNull { it.name == json.optString("particlePreset") }
                        ?: ParticlePreset.SNOW,
                    particleSizeScale = json.optDouble("particleSizeScale", 1.0).toFloat().coerceIn(0.5f, 2.2f),
                    particleCount = json.optInt("particleCount", 90).coerceIn(0, 300),
                    fallSpeedScale = json.optDouble("fallSpeedScale", 1.0).toFloat().coerceIn(0.3f, 2.5f),
                    maxStackHeightRatio = json.optDouble("maxStackHeightRatio", 0.04).toFloat().coerceIn(0.01f, 0.20f),
                    stackStyle = ParticleStackStyle.entries.firstOrNull { it.name == json.optString("stackStyle") }
                        ?: ParticleStackStyle.NATURAL_PILE,
                    stackCornerRadiusDp = json.optDouble("stackCornerRadiusDp", 24.0).toFloat().coerceIn(0f, 48f),
                    stackCornerConvex = json.optBoolean("stackCornerConvex", true),
                    gravityWindEnabled = json.optBoolean("gravityWindEnabled", true),
                    touchFeedbackEnabled = json.optBoolean("touchFeedbackEnabled", true),
                    touchFeedbackMode = ParticleTouchMode.entries.firstOrNull {
                        it.name == json.optString("touchFeedbackMode")
                    } ?: ParticleTouchMode.SCATTER,
                    touchFeedbackStrength = json.optDouble("touchFeedbackStrength", 1.0).toFloat().coerceIn(0.3f, 2.0f),
                    touchRadiusDp = json.optDouble("touchRadiusDp", 120.0).toFloat().coerceIn(60f, 220f),
                    sceneOriginBottomRatio = json.optDouble("sceneOriginBottomRatio", 0.08).toFloat().coerceIn(0f, 0.80f),
                    sceneSpreadRatio = json.optDouble("sceneSpreadRatio", 0.32).toFloat().coerceIn(0.05f, 1.0f),
                    containerMode = ParticleContainerMode.entries.firstOrNull {
                        it.name == json.optString("containerMode")
                    } ?: ParticleContainerMode.FULLSCREEN,
                    customSlots = parsedSlots
                )
            } else {
                loadFromPrefs(appCtx)
            }
        } catch (_: Throwable) {
            loadFromPrefs(appCtx)
        }
        _state.value = cfg
        loadedOnce = true
        return cfg
    }

    private fun loadFromPrefs(context: Context): ParallaxEffectConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ParallaxEffectConfig(
            enabled = p.getBoolean("enabled", false),
            parallaxStrength = p.getFloat("parallaxStrength", 0.65f).coerceIn(0f, 1.5f),
            dampingFactor = p.getFloat("dampingFactor", 0.55f).coerceIn(0.15f, 1f),
            blurIntensity = p.getFloat("blurIntensity", 0.35f).coerceIn(0f, 1f),
            aberrationIntensity = p.getFloat("aberrationIntensity", 0.45f).coerceIn(0f, 1f),
            particlePreset = ParticlePreset.entries.firstOrNull {
                it.name == p.getString("particlePreset", ParticlePreset.SNOW.name)
            } ?: ParticlePreset.SNOW,
            particleSizeScale = p.getFloat("particleSizeScale", 1.0f).coerceIn(0.5f, 2.2f),
            particleCount = p.getInt("particleCount", 90).coerceIn(0, 300),
            fallSpeedScale = p.getFloat("fallSpeedScale", 1.0f).coerceIn(0.3f, 2.5f),
            maxStackHeightRatio = p.getFloat("maxStackHeightRatio", 0.04f).coerceIn(0.01f, 0.20f),
            stackStyle = ParticleStackStyle.entries.firstOrNull {
                it.name == p.getString("stackStyle", ParticleStackStyle.NATURAL_PILE.name)
            } ?: ParticleStackStyle.NATURAL_PILE,
            stackCornerRadiusDp = p.getFloat("stackCornerRadiusDp", 24f).coerceIn(0f, 48f),
            stackCornerConvex = p.getBoolean("stackCornerConvex", true),
            gravityWindEnabled = p.getBoolean("gravityWindEnabled", true),
            touchFeedbackEnabled = p.getBoolean("touchFeedbackEnabled", true),
            touchFeedbackMode = ParticleTouchMode.entries.firstOrNull {
                it.name == p.getString("touchFeedbackMode", ParticleTouchMode.SCATTER.name)
            } ?: ParticleTouchMode.SCATTER,
            touchFeedbackStrength = p.getFloat("touchFeedbackStrength", 1.0f).coerceIn(0.3f, 2.0f),
            touchRadiusDp = p.getFloat("touchRadiusDp", 120f).coerceIn(60f, 220f),
            sceneOriginBottomRatio = p.getFloat("sceneOriginBottomRatio", 0.08f).coerceIn(0f, 0.80f),
            sceneSpreadRatio = p.getFloat("sceneSpreadRatio", 0.32f).coerceIn(0.05f, 1.0f),
            containerMode = ParticleContainerMode.entries.firstOrNull {
                it.name == p.getString("containerMode", ParticleContainerMode.FULLSCREEN.name)
            } ?: ParticleContainerMode.FULLSCREEN
        )
    }

    fun save(context: Context, cfg: ParallaxEffectConfig, notifyService: Boolean = true) {
        val appCtx = context.applicationContext
        val clamped = cfg.copy(
            parallaxStrength = cfg.parallaxStrength.coerceIn(0f, 1.5f),
            dampingFactor = cfg.dampingFactor.coerceIn(0.15f, 1f),
            blurIntensity = cfg.blurIntensity.coerceIn(0f, 1f),
            aberrationIntensity = cfg.aberrationIntensity.coerceIn(0f, 1f),
            particleSizeScale = cfg.particleSizeScale.coerceIn(0.5f, 2.2f),
            particleCount = cfg.particleCount.coerceIn(0, 300),
            fallSpeedScale = cfg.fallSpeedScale.coerceIn(0.3f, 2.5f),
            maxStackHeightRatio = cfg.maxStackHeightRatio.coerceIn(0.01f, 0.20f),
            stackCornerRadiusDp = cfg.stackCornerRadiusDp.coerceIn(0f, 48f),
            touchFeedbackStrength = cfg.touchFeedbackStrength.coerceIn(0.3f, 2.0f),
            touchRadiusDp = cfg.touchRadiusDp.coerceIn(60f, 220f),
            sceneOriginBottomRatio = cfg.sceneOriginBottomRatio.coerceIn(0f, 0.80f),
            sceneSpreadRatio = cfg.sceneSpreadRatio.coerceIn(0.05f, 1.0f)
        )
        _state.value = clamped
        loadedOnce = true

        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", clamped.enabled)
            .putFloat("parallaxStrength", clamped.parallaxStrength)
            .putFloat("dampingFactor", clamped.dampingFactor)
            .putFloat("blurIntensity", clamped.blurIntensity)
            .putFloat("aberrationIntensity", clamped.aberrationIntensity)
            .putString("particlePreset", clamped.particlePreset.name)
            .putFloat("particleSizeScale", clamped.particleSizeScale)
            .putInt("particleCount", clamped.particleCount)
            .putFloat("fallSpeedScale", clamped.fallSpeedScale)
            .putFloat("maxStackHeightRatio", clamped.maxStackHeightRatio)
            .putString("stackStyle", clamped.stackStyle.name)
            .putFloat("stackCornerRadiusDp", clamped.stackCornerRadiusDp)
            .putBoolean("stackCornerConvex", clamped.stackCornerConvex)
            .putBoolean("gravityWindEnabled", clamped.gravityWindEnabled)
            .putBoolean("touchFeedbackEnabled", clamped.touchFeedbackEnabled)
            .putString("touchFeedbackMode", clamped.touchFeedbackMode.name)
            .putFloat("touchFeedbackStrength", clamped.touchFeedbackStrength)
            .putFloat("touchRadiusDp", clamped.touchRadiusDp)
            .putFloat("sceneOriginBottomRatio", clamped.sceneOriginBottomRatio)
            .putFloat("sceneSpreadRatio", clamped.sceneSpreadRatio)
            .putString("containerMode", clamped.containerMode.name)
            .apply()

        ioExecutor.execute {
            try {
                val slotsJson = JSONArray().apply {
                    clamped.customSlots.forEach { sl ->
                        put(JSONObject().apply {
                            put("slotIndex", sl.slotIndex)
                            put("name", sl.name)
                            put("particlePreset", sl.particlePreset.name)
                            put("particleSizeScale", sl.particleSizeScale.toDouble())
                            put("particleCount", sl.particleCount)
                            put("fallSpeedScale", sl.fallSpeedScale.toDouble())
                            put("maxStackHeightRatio", sl.maxStackHeightRatio.toDouble())
                            put("stackStyle", sl.stackStyle.name)
                            put("stackCornerRadiusDp", sl.stackCornerRadiusDp.toDouble())
                            put("stackCornerConvex", sl.stackCornerConvex)
                            put("gravityWindEnabled", sl.gravityWindEnabled)
                            put("touchFeedbackEnabled", sl.touchFeedbackEnabled)
                            put("touchFeedbackMode", sl.touchFeedbackMode.name)
                            put("touchFeedbackStrength", sl.touchFeedbackStrength.toDouble())
                            put("touchRadiusDp", sl.touchRadiusDp.toDouble())
                            put("sceneOriginBottomRatio", sl.sceneOriginBottomRatio.toDouble())
                            put("sceneSpreadRatio", sl.sceneSpreadRatio.toDouble())
                            put("containerMode", sl.containerMode.name)
                        })
                    }
                }
                val json = JSONObject().apply {
                    put("enabled", clamped.enabled)
                    put("parallaxStrength", clamped.parallaxStrength.toDouble())
                    put("dampingFactor", clamped.dampingFactor.toDouble())
                    put("blurIntensity", clamped.blurIntensity.toDouble())
                    put("aberrationIntensity", clamped.aberrationIntensity.toDouble())
                    put("particlePreset", clamped.particlePreset.name)
                    put("particleSizeScale", clamped.particleSizeScale.toDouble())
                    put("particleCount", clamped.particleCount)
                    put("fallSpeedScale", clamped.fallSpeedScale.toDouble())
                    put("maxStackHeightRatio", clamped.maxStackHeightRatio.toDouble())
                    put("stackStyle", clamped.stackStyle.name)
                    put("stackCornerRadiusDp", clamped.stackCornerRadiusDp.toDouble())
                    put("stackCornerConvex", clamped.stackCornerConvex)
                    put("gravityWindEnabled", clamped.gravityWindEnabled)
                    put("touchFeedbackEnabled", clamped.touchFeedbackEnabled)
                    put("touchFeedbackMode", clamped.touchFeedbackMode.name)
                    put("touchFeedbackStrength", clamped.touchFeedbackStrength.toDouble())
                    put("touchRadiusDp", clamped.touchRadiusDp.toDouble())
                    put("sceneOriginBottomRatio", clamped.sceneOriginBottomRatio.toDouble())
                    put("sceneSpreadRatio", clamped.sceneSpreadRatio.toDouble())
                    put("containerMode", clamped.containerMode.name)
                    put("customSlots", slotsJson)
                }
                val target = File(appCtx.filesDir, FILE_NAME)
                val tmp = File(appCtx.filesDir, "$FILE_NAME.tmp")
                tmp.writeText(json.toString())
                if (!tmp.renameTo(target)) {
                    target.writeText(json.toString())
                    tmp.delete()
                }
            } catch (_: Throwable) {
            }
            if (notifyService) {
                WallpaperControlBus.notifySettingsChanged(appCtx)
            }
        }
    }

    fun getCachedOrLoad(context: Context): ParallaxEffectConfig {
        return if (loadedOnce) _state.value else load(context)
    }
}
