package com.example.wallpaperchanger.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

data class LiquidGlassBoxConfig(
    val enabled: Boolean = false,
    val showBox: Boolean = true,
    val widthRatio: Float = 0.88f,
    val heightRatio: Float = 0.10f,
    val centerXRatio: Float = 0.50f,
    val bottomMarginRatio: Float = 0.08f,
    val cornerRadiusDp: Float = 24f,
    val glassOpacity: Float = 0.22f,
    val refractionStrength: Float = 1.0f,
    val dispersionStrength: Float = 1.0f,
    val rimHighlightIntensity: Float = 1.0f
)

object LiquidGlassConfigStore {
    private const val PREFS_NAME = "liquid_glass_box_prefs"
    private const val FILE_NAME = "liquid_glass_box_config.json"

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(LiquidGlassBoxConfig())
    val state: StateFlow<LiquidGlassBoxConfig> = _state.asStateFlow()

    fun load(context: Context): LiquidGlassBoxConfig {
        val appCtx = context.applicationContext
        val file = File(appCtx.filesDir, FILE_NAME)
        val cfg = try {
            if (file.exists()) {
                val json = JSONObject(file.readText())
                LiquidGlassBoxConfig(
                    enabled = json.optBoolean("enabled", false),
                    showBox = json.optBoolean("showBox", true),
                    widthRatio = json.optDouble("widthRatio", 0.88).toFloat().coerceIn(0.25f, 1f),
                    heightRatio = json.optDouble("heightRatio", 0.10).toFloat().coerceIn(0.03f, 0.30f),
                    centerXRatio = json.optDouble("centerXRatio", 0.50).toFloat().coerceIn(0.10f, 0.90f),
                    bottomMarginRatio = json.optDouble("bottomMarginRatio", 0.08).toFloat().coerceIn(0f, 0.80f),
                    cornerRadiusDp = json.optDouble("cornerRadiusDp", 24.0).toFloat().coerceIn(0f, 48f),
                    glassOpacity = json.optDouble("glassOpacity", 0.22).toFloat().coerceIn(0f, 0.75f),
                    refractionStrength = json.optDouble("refractionStrength", 1.0).toFloat().coerceIn(0f, 2.5f),
                    dispersionStrength = json.optDouble("dispersionStrength", 1.0).toFloat().coerceIn(0f, 2.5f),
                    rimHighlightIntensity = json.optDouble("rimHighlightIntensity", 1.0).toFloat().coerceIn(0f, 2.0f)
                )
            } else {
                loadFromPrefs(appCtx)
            }
        } catch (_: Throwable) {
            loadFromPrefs(appCtx)
        }
        _state.value = cfg
        return cfg
    }

    private fun loadFromPrefs(context: Context): LiquidGlassBoxConfig {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return LiquidGlassBoxConfig(
            enabled = p.getBoolean("enabled", false),
            showBox = p.getBoolean("showBox", true),
            widthRatio = p.getFloat("widthRatio", 0.88f).coerceIn(0.25f, 1f),
            heightRatio = p.getFloat("heightRatio", 0.10f).coerceIn(0.03f, 0.30f),
            centerXRatio = p.getFloat("centerXRatio", 0.50f).coerceIn(0.10f, 0.90f),
            bottomMarginRatio = p.getFloat("bottomMarginRatio", 0.08f).coerceIn(0f, 0.80f),
            cornerRadiusDp = p.getFloat("cornerRadiusDp", 24f).coerceIn(0f, 48f),
            glassOpacity = p.getFloat("glassOpacity", 0.22f).coerceIn(0f, 0.75f),
            refractionStrength = p.getFloat("refractionStrength", 1.0f).coerceIn(0f, 2.5f),
            dispersionStrength = p.getFloat("dispersionStrength", 1.0f).coerceIn(0f, 2.5f),
            rimHighlightIntensity = p.getFloat("rimHighlightIntensity", 1.0f).coerceIn(0f, 2.0f)
        )
    }

    fun save(context: Context, cfg: LiquidGlassBoxConfig, notifyService: Boolean = true) {
        val appCtx = context.applicationContext
        val clamped = cfg.copy(
            widthRatio = cfg.widthRatio.coerceIn(0.25f, 1f),
            heightRatio = cfg.heightRatio.coerceIn(0.03f, 0.30f),
            centerXRatio = cfg.centerXRatio.coerceIn(0.10f, 0.90f),
            bottomMarginRatio = cfg.bottomMarginRatio.coerceIn(0f, 0.80f),
            cornerRadiusDp = cfg.cornerRadiusDp.coerceIn(0f, 48f),
            glassOpacity = cfg.glassOpacity.coerceIn(0f, 0.75f),
            refractionStrength = cfg.refractionStrength.coerceIn(0f, 2.5f),
            dispersionStrength = cfg.dispersionStrength.coerceIn(0f, 2.5f),
            rimHighlightIntensity = cfg.rimHighlightIntensity.coerceIn(0f, 2.0f)
        )
        _state.value = clamped

        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", clamped.enabled)
            .putBoolean("showBox", clamped.showBox)
            .putFloat("widthRatio", clamped.widthRatio)
            .putFloat("heightRatio", clamped.heightRatio)
            .putFloat("centerXRatio", clamped.centerXRatio)
            .putFloat("bottomMarginRatio", clamped.bottomMarginRatio)
            .putFloat("cornerRadiusDp", clamped.cornerRadiusDp)
            .putFloat("glassOpacity", clamped.glassOpacity)
            .putFloat("refractionStrength", clamped.refractionStrength)
            .putFloat("dispersionStrength", clamped.dispersionStrength)
            .putFloat("rimHighlightIntensity", clamped.rimHighlightIntensity)
            .apply()

        ioExecutor.execute {
            try {
                val json = JSONObject().apply {
                    put("enabled", clamped.enabled)
                    put("showBox", clamped.showBox)
                    put("widthRatio", clamped.widthRatio.toDouble())
                    put("heightRatio", clamped.heightRatio.toDouble())
                    put("centerXRatio", clamped.centerXRatio.toDouble())
                    put("bottomMarginRatio", clamped.bottomMarginRatio.toDouble())
                    put("cornerRadiusDp", clamped.cornerRadiusDp.toDouble())
                    put("glassOpacity", clamped.glassOpacity.toDouble())
                    put("refractionStrength", clamped.refractionStrength.toDouble())
                    put("dispersionStrength", clamped.dispersionStrength.toDouble())
                    put("rimHighlightIntensity", clamped.rimHighlightIntensity.toDouble())
                }
                File(appCtx.filesDir, FILE_NAME).writeText(json.toString())
            } catch (_: Throwable) {
            }
        }

        if (notifyService) {
            WallpaperControlBus.notifySettingsChanged(appCtx)
        }
    }
}
