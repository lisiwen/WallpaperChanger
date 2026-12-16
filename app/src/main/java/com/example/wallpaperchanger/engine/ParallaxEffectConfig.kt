package com.example.wallpaperchanger.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

enum class ParticlePreset(val label: String) {
    OFF("关闭"),
    DUST("微光尘埃"),
    PETAL("花瓣"),
    SNOW("细雪"),
    SPARK("星火")
}

enum class ParticleStackStyle(val label: String) {
    NATURAL_PILE("自然堆积"),
    FLAT_SCATTER("平铺散落"),
    EDGE_GLOW("底边微光"),
    NONE("不堆叠")
}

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
    val stackCornerConvex: Boolean = true
)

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
                    stackCornerConvex = json.optBoolean("stackCornerConvex", true)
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
            stackCornerConvex = p.getBoolean("stackCornerConvex", true)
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
            stackCornerRadiusDp = cfg.stackCornerRadiusDp.coerceIn(0f, 48f)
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
            .apply()

        ioExecutor.execute {
            try {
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
                }
                File(appCtx.filesDir, FILE_NAME).writeText(json.toString())
            } catch (_: Throwable) {
            }
        }

        if (notifyService) {
            WallpaperControlBus.notifySettingsChanged(appCtx)
        }
    }

    fun getCachedOrLoad(context: Context): ParallaxEffectConfig {
        return if (loadedOnce) _state.value else load(context)
    }
}
