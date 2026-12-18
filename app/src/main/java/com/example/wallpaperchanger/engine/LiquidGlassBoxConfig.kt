package com.example.wallpaperchanger.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

enum class DockGlassStyle(val label: String) {
    LIQUID_GLASS("iOS 26 液态玻璃"),
    CRYSTAL_WATER("水滴凝露玻璃"),
    AURORA_IRIDESCENT("极光流彩玻璃"),
    WARM_AMBER_GLASS("暖珀琥珀玻璃"),
    SMOKED_OBSIDIAN("熏黑曜石玻璃"),
    THICK_ACRYLIC("亚克力厚边托盘"),
    FROSTED_MATTE("细腻噪点磨砂"),
    PRISMATIC_EDGE("棱镜色散玻璃"),
    HYPEROS_SOFT_LIGHT("小米澎湃柔光玻璃"),
    CERAMIC_PORCELAIN("白瓷釉面质感")
}

enum class DockLayoutPreset(
    val label: String,
    val widthRatio: Float,
    val heightRatio: Float,
    val centerXRatio: Float,
    val bottomMarginRatio: Float,
    val cornerRadiusDp: Float
) {
    USER_DEFAULT("默认位置", 0.984f, 0.088f, 0.50f, 0.045f, 36.8f),
    STANDARD_5("标准 5 图标", 0.92f, 0.10f, 0.50f, 0.05f, 26f),
    COMPACT_4("紧凑 4 图标", 0.80f, 0.09f, 0.50f, 0.06f, 24f),
    FULLSCREEN_LOW("全面屏低位", 0.94f, 0.09f, 0.50f, 0.03f, 28f)
}

enum class DockThemePreset(
    val label: String,
    val style: DockGlassStyle,
    val layout: DockLayoutPreset,
    val params: GlassMaterialParams
) {
    LIQUID_PURE(
        label = "极简液态",
        style = DockGlassStyle.LIQUID_GLASS,
        layout = DockLayoutPreset.USER_DEFAULT,
        params = GlassMaterialParams(
            tintOpacity = 0.06f, blurIntensity = 0.05f, refractionStrength = 1.35f,
            dispersionStrength = 0.75f, rimIntensity = 1.20f, shadowOpacity = 0.22f
        )
    ),
    OBSIDIAN_NIGHT(
        label = "暗夜曜石",
        style = DockGlassStyle.SMOKED_OBSIDIAN,
        layout = DockLayoutPreset.USER_DEFAULT,
        params = GlassMaterialParams(
            tintOpacity = 0.34f, blurIntensity = 0.42f, refractionStrength = 0.45f,
            dispersionStrength = 0f, rimIntensity = 1.15f, shadowOpacity = 0.34f
        )
    ),
    FROSTED_CREAM(
        label = "奶油磨砂",
        style = DockGlassStyle.FROSTED_MATTE,
        layout = DockLayoutPreset.USER_DEFAULT,
        params = GlassMaterialParams(
            tintOpacity = 0.22f, blurIntensity = 0.88f, refractionStrength = 0.28f,
            dispersionStrength = 0f, rimIntensity = 0.95f, grainStrength = 0.40f, shadowOpacity = 0.22f
        )
    ),
    PRISMATIC_NEON(
        label = "棱镜霓虹",
        style = DockGlassStyle.PRISMATIC_EDGE,
        layout = DockLayoutPreset.USER_DEFAULT,
        params = GlassMaterialParams(
            tintOpacity = 0.10f, blurIntensity = 0.14f, refractionStrength = 1.25f,
            dispersionStrength = 1.75f, rimIntensity = 1.30f, shadowOpacity = 0.28f
        )
    ),
    HYPEROS_SOFT(
        label = "澎湃柔光",
        style = DockGlassStyle.HYPEROS_SOFT_LIGHT,
        layout = DockLayoutPreset.USER_DEFAULT,
        params = GlassMaterialParams(
            tintOpacity = 0.14f, blurIntensity = 0.72f, refractionStrength = 0.48f,
            dispersionStrength = 0f, rimIntensity = 1.05f, ambientTintStrength = 0.22f, shadowOpacity = 0.22f
        )
    )
}

data class CustomDockSlot(
    val slotIndex: Int,
    val name: String,
    val style: DockGlassStyle,
    val widthRatio: Float,
    val heightRatio: Float,
    val centerXRatio: Float,
    val bottomMarginRatio: Float,
    val cornerRadiusDp: Float,
    val params: GlassMaterialParams,
    val customTintEnabled: Boolean = false,
    val customTintColorHex: Long = 0xFFEAF4FFL,
    val autoWallpaperTintEnabled: Boolean = false
)

data class GlassMaterialParams(
    val tintOpacity: Float,
    val blurIntensity: Float,
    val refractionStrength: Float,
    val dispersionStrength: Float,
    val rimIntensity: Float,
    val ambientTintStrength: Float = 0f,
    val grainStrength: Float = 0f,
    val shadowOpacity: Float = 0.24f
) {
    companion object {
        fun defaultsFor(style: DockGlassStyle): GlassMaterialParams = when (style) {
            DockGlassStyle.LIQUID_GLASS -> GlassMaterialParams(
                tintOpacity = 0.07f,
                blurIntensity = 0.08f,
                refractionStrength = 1.35f,
                dispersionStrength = 0.75f,
                rimIntensity = 1.20f,
                shadowOpacity = 0.24f
            )
            DockGlassStyle.CRYSTAL_WATER -> GlassMaterialParams(
                tintOpacity = 0.04f,
                blurIntensity = 0.02f,
                refractionStrength = 1.85f,
                dispersionStrength = 0.45f,
                rimIntensity = 1.35f,
                shadowOpacity = 0.22f
            )
            DockGlassStyle.AURORA_IRIDESCENT -> GlassMaterialParams(
                tintOpacity = 0.12f,
                blurIntensity = 0.22f,
                refractionStrength = 1.15f,
                dispersionStrength = 1.10f,
                rimIntensity = 1.30f,
                ambientTintStrength = 0.24f,
                shadowOpacity = 0.26f
            )
            DockGlassStyle.WARM_AMBER_GLASS -> GlassMaterialParams(
                tintOpacity = 0.16f,
                blurIntensity = 0.18f,
                refractionStrength = 1.10f,
                dispersionStrength = 0.40f,
                rimIntensity = 1.15f,
                shadowOpacity = 0.26f
            )
            DockGlassStyle.SMOKED_OBSIDIAN -> GlassMaterialParams(
                tintOpacity = 0.30f,
                blurIntensity = 0.35f,
                refractionStrength = 0.35f,
                dispersionStrength = 0f,
                rimIntensity = 1.05f,
                shadowOpacity = 0.30f
            )
            DockGlassStyle.THICK_ACRYLIC -> GlassMaterialParams(
                tintOpacity = 0.15f,
                blurIntensity = 0.28f,
                refractionStrength = 0.65f,
                dispersionStrength = 0f,
                rimIntensity = 1.25f,
                shadowOpacity = 0.34f
            )
            DockGlassStyle.FROSTED_MATTE -> GlassMaterialParams(
                tintOpacity = 0.18f,
                blurIntensity = 0.78f,
                refractionStrength = 0.25f,
                dispersionStrength = 0f,
                rimIntensity = 0.85f,
                grainStrength = 0.45f,
                shadowOpacity = 0.24f
            )
            DockGlassStyle.PRISMATIC_EDGE -> GlassMaterialParams(
                tintOpacity = 0.10f,
                blurIntensity = 0.12f,
                refractionStrength = 1.15f,
                dispersionStrength = 1.65f,
                rimIntensity = 1.20f,
                shadowOpacity = 0.26f
            )
            DockGlassStyle.HYPEROS_SOFT_LIGHT -> GlassMaterialParams(
                tintOpacity = 0.14f,
                blurIntensity = 0.65f,
                refractionStrength = 0.42f,
                dispersionStrength = 0f,
                rimIntensity = 1.00f,
                ambientTintStrength = 0.18f,
                shadowOpacity = 0.22f
            )
            DockGlassStyle.CERAMIC_PORCELAIN -> GlassMaterialParams(
                tintOpacity = 0.48f,
                blurIntensity = 0.45f,
                refractionStrength = 0.18f,
                dispersionStrength = 0f,
                rimIntensity = 1.10f,
                shadowOpacity = 0.28f
            )
        }

        fun defaultMap(): Map<DockGlassStyle, GlassMaterialParams> =
            DockGlassStyle.entries.associateWith { defaultsFor(it) }
    }
}

data class LiquidGlassBoxConfig(
    val enabled: Boolean = false,
    val showBox: Boolean = true,
    val unlockFadeInEnabled: Boolean = true,
    val adaptiveBrightnessEnabled: Boolean = false,
    val autoDarkDockEnabled: Boolean = false,
    val style: DockGlassStyle = DockGlassStyle.LIQUID_GLASS,
    // Shared position & dimensions across all glass styles
    val widthRatio: Float = 0.984f,
    val heightRatio: Float = 0.088f,
    val centerXRatio: Float = 0.50f,
    val bottomMarginRatio: Float = 0.045f,
    val cornerRadiusDp: Float = 36.8f,
    // Per-material independent parameters
    val customTintEnabled: Boolean = false,
    val customTintColorHex: Long = 0xFFEAF4FFL,
    val autoWallpaperTintEnabled: Boolean = false,
    val styleParams: Map<DockGlassStyle, GlassMaterialParams> = GlassMaterialParams.defaultMap(),
    val customSlots: List<CustomDockSlot> = emptyList()
) {
    fun currentParams(): GlassMaterialParams =
        styleParams[style] ?: GlassMaterialParams.defaultsFor(style)

    fun applyLayoutPreset(preset: DockLayoutPreset): LiquidGlassBoxConfig = copy(
        widthRatio = preset.widthRatio,
        heightRatio = preset.heightRatio,
        centerXRatio = preset.centerXRatio,
        bottomMarginRatio = preset.bottomMarginRatio,
        cornerRadiusDp = preset.cornerRadiusDp
    )

    fun applyThemePreset(preset: DockThemePreset): LiquidGlassBoxConfig {
        val nextMap = styleParams.toMutableMap().apply { put(preset.style, preset.params) }
        return copy(
            enabled = true,
            showBox = true,
            style = preset.style,
            styleParams = nextMap
        )
    }

    fun saveToCustomSlot(slotIndex: Int, name: String = "方案 $slotIndex"): LiquidGlassBoxConfig {
        val slot = CustomDockSlot(
            slotIndex = slotIndex,
            name = name,
            style = style,
            widthRatio = widthRatio,
            heightRatio = heightRatio,
            centerXRatio = centerXRatio,
            bottomMarginRatio = bottomMarginRatio,
            cornerRadiusDp = cornerRadiusDp,
            params = currentParams(),
            customTintEnabled = customTintEnabled,
            customTintColorHex = customTintColorHex,
            autoWallpaperTintEnabled = autoWallpaperTintEnabled
        )
        val updated = customSlots.filterNot { it.slotIndex == slotIndex } + slot
        return copy(customSlots = updated.sortedBy { it.slotIndex })
    }

    fun applyCustomSlot(slot: CustomDockSlot): LiquidGlassBoxConfig {
        val nextMap = styleParams.toMutableMap().apply { put(slot.style, slot.params) }
        return copy(
            enabled = true,
            showBox = true,
            style = slot.style,
            widthRatio = slot.widthRatio,
            heightRatio = slot.heightRatio,
            centerXRatio = slot.centerXRatio,
            bottomMarginRatio = slot.bottomMarginRatio,
            cornerRadiusDp = slot.cornerRadiusDp,
            customTintEnabled = slot.customTintEnabled,
            customTintColorHex = slot.customTintColorHex,
            autoWallpaperTintEnabled = slot.autoWallpaperTintEnabled,
            styleParams = nextMap
        )
    }

    fun deleteCustomSlot(slotIndex: Int): LiquidGlassBoxConfig =
        copy(customSlots = customSlots.filterNot { it.slotIndex == slotIndex })

    fun withUpdatedCurrentParams(transform: (GlassMaterialParams) -> GlassMaterialParams): LiquidGlassBoxConfig {
        val next = transform(currentParams())
        val clamped = next.copy(
            tintOpacity = next.tintOpacity.coerceIn(0f, 0.60f),
            blurIntensity = next.blurIntensity.coerceIn(0f, 1.50f),
            refractionStrength = next.refractionStrength.coerceIn(0f, 2.50f),
            dispersionStrength = next.dispersionStrength.coerceIn(0f, 2.50f),
            rimIntensity = next.rimIntensity.coerceIn(0f, 2.00f),
            ambientTintStrength = next.ambientTintStrength.coerceIn(0f, 0.45f),
            grainStrength = next.grainStrength.coerceIn(0f, 1.00f),
            shadowOpacity = next.shadowOpacity.coerceIn(0f, 0.60f)
        )
        return copy(styleParams = styleParams.toMutableMap().apply { put(style, clamped) })
    }
}

object LiquidGlassConfigStore {
    private const val FILE_NAME = "liquid_glass_box_config.json"

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(LiquidGlassBoxConfig())
    val state: StateFlow<LiquidGlassBoxConfig> = _state.asStateFlow()

    @Volatile
    private var loadedOnce = false

    fun getCachedOrLoad(context: Context): LiquidGlassBoxConfig {
        return if (loadedOnce) _state.value else load(context)
    }

    fun load(context: Context): LiquidGlassBoxConfig {
        val appCtx = context.applicationContext
        val file = File(appCtx.filesDir, FILE_NAME)
        val cfg = try {
            if (file.exists()) {
                val json = JSONObject(file.readText())
                val style = DockGlassStyle.entries.firstOrNull {
                    it.name == json.optString("style")
                } ?: DockGlassStyle.LIQUID_GLASS

                val paramsObj = json.optJSONObject("styleParams")
                val parsedMap = DockGlassStyle.entries.associateWith { s ->
                    val def = GlassMaterialParams.defaultsFor(s)
                    val sObj = paramsObj?.optJSONObject(s.name)
                    if (sObj != null) {
                        GlassMaterialParams(
                            tintOpacity = sObj.optDouble("tintOpacity", def.tintOpacity.toDouble()).toFloat().coerceIn(0f, 0.75f),
                            blurIntensity = sObj.optDouble("blurIntensity", def.blurIntensity.toDouble()).toFloat().coerceIn(0f, 1.5f),
                            refractionStrength = sObj.optDouble("refractionStrength", def.refractionStrength.toDouble()).toFloat().coerceIn(0f, 2.5f),
                            dispersionStrength = sObj.optDouble("dispersionStrength", def.dispersionStrength.toDouble()).toFloat().coerceIn(0f, 2.5f),
                            rimIntensity = sObj.optDouble("rimIntensity", def.rimIntensity.toDouble()).toFloat().coerceIn(0f, 2.0f),
                            ambientTintStrength = sObj.optDouble("ambientTintStrength", def.ambientTintStrength.toDouble()).toFloat().coerceIn(0f, 0.45f),
                            grainStrength = sObj.optDouble("grainStrength", def.grainStrength.toDouble()).toFloat().coerceIn(0f, 1.0f),
                            shadowOpacity = sObj.optDouble("shadowOpacity", def.shadowOpacity.toDouble()).toFloat().coerceIn(0f, 0.60f)
                        )
                    } else {
                        def
                    }
                }

                val slotsArr = json.optJSONArray("customSlots")
                val parsedSlots = buildList {
                    if (slotsArr != null) {
                        for (i in 0 until slotsArr.length()) {
                            val sl = slotsArr.optJSONObject(i) ?: continue
                            val st = DockGlassStyle.entries.firstOrNull { it.name == sl.optString("style") }
                                ?: DockGlassStyle.LIQUID_GLASS
                            val def = GlassMaterialParams.defaultsFor(st)
                            val pObj = sl.optJSONObject("params")
                            val p = if (pObj != null) {
                                GlassMaterialParams(
                                    tintOpacity = pObj.optDouble("tintOpacity", def.tintOpacity.toDouble()).toFloat().coerceIn(0f, 0.60f),
                                    blurIntensity = pObj.optDouble("blurIntensity", def.blurIntensity.toDouble()).toFloat().coerceIn(0f, 1.5f),
                                    refractionStrength = pObj.optDouble("refractionStrength", def.refractionStrength.toDouble()).toFloat().coerceIn(0f, 2.5f),
                                    dispersionStrength = pObj.optDouble("dispersionStrength", def.dispersionStrength.toDouble()).toFloat().coerceIn(0f, 2.5f),
                                    rimIntensity = pObj.optDouble("rimIntensity", def.rimIntensity.toDouble()).toFloat().coerceIn(0f, 2.0f),
                                    ambientTintStrength = pObj.optDouble("ambientTintStrength", def.ambientTintStrength.toDouble()).toFloat().coerceIn(0f, 0.45f),
                                    grainStrength = pObj.optDouble("grainStrength", def.grainStrength.toDouble()).toFloat().coerceIn(0f, 1.0f),
                                    shadowOpacity = pObj.optDouble("shadowOpacity", def.shadowOpacity.toDouble()).toFloat().coerceIn(0f, 0.60f)
                                )
                            } else def
                            add(
                                CustomDockSlot(
                                    slotIndex = sl.optInt("slotIndex", i + 1),
                                    name = sl.optString("name", "方案 ${i + 1}"),
                                    style = st,
                                    widthRatio = sl.optDouble("widthRatio", 0.98).toFloat().coerceIn(0.70f, 1f),
                                    heightRatio = sl.optDouble("heightRatio", 0.09).toFloat().coerceIn(0.06f, 0.20f),
                                    centerXRatio = sl.optDouble("centerXRatio", 0.50).toFloat().coerceIn(0.35f, 0.65f),
                                    bottomMarginRatio = sl.optDouble("bottomMarginRatio", 0.05).toFloat().coerceIn(0.01f, 0.25f),
                                    cornerRadiusDp = sl.optDouble("cornerRadiusDp", 36.8).toFloat().coerceIn(0f, 120f),
                                    params = p,
                                    customTintEnabled = sl.optBoolean("customTintEnabled", false),
                                    customTintColorHex = sl.optLong("customTintColorHex", 0xFFEAF4FFL),
                                    autoWallpaperTintEnabled = sl.optBoolean("autoWallpaperTintEnabled", false)
                                )
                            )
                        }
                    }
                }

                LiquidGlassBoxConfig(
                    enabled = json.optBoolean("enabled", false),
                    showBox = json.optBoolean("showBox", true),
                    unlockFadeInEnabled = json.optBoolean("unlockFadeInEnabled", true),
                    adaptiveBrightnessEnabled = json.optBoolean("adaptiveBrightnessEnabled", false),
                    autoDarkDockEnabled = json.optBoolean("autoDarkDockEnabled", false),
                    customTintEnabled = json.optBoolean("customTintEnabled", false),
                    customTintColorHex = json.optLong("customTintColorHex", 0xFFEAF4FFL),
                    autoWallpaperTintEnabled = json.optBoolean("autoWallpaperTintEnabled", false),
                    style = style,
                    widthRatio = json.optDouble("widthRatio", 0.984).toFloat().coerceIn(0.70f, 1f),
                    heightRatio = json.optDouble("heightRatio", 0.088).toFloat().coerceIn(0.06f, 0.20f),
                    centerXRatio = json.optDouble("centerXRatio", 0.50).toFloat().coerceIn(0.35f, 0.65f),
                    bottomMarginRatio = json.optDouble("bottomMarginRatio", 0.045).toFloat().coerceIn(0.01f, 0.25f),
                    cornerRadiusDp = json.optDouble("cornerRadiusDp", 36.8).toFloat().coerceIn(0f, 120f),
                    styleParams = parsedMap,
                    customSlots = parsedSlots
                )
            } else {
                LiquidGlassBoxConfig()
            }
        } catch (_: Throwable) {
            LiquidGlassBoxConfig()
        }
        _state.value = cfg
        loadedOnce = true
        return cfg
    }

    fun save(context: Context, cfg: LiquidGlassBoxConfig, notifyService: Boolean = true) {
        val appCtx = context.applicationContext
        val clampedMap = DockGlassStyle.entries.associateWith { s ->
            val p = cfg.styleParams[s] ?: GlassMaterialParams.defaultsFor(s)
            p.copy(
                tintOpacity = p.tintOpacity.coerceIn(0f, 0.60f),
                blurIntensity = p.blurIntensity.coerceIn(0f, 1.5f),
                refractionStrength = p.refractionStrength.coerceIn(0f, 2.5f),
                dispersionStrength = p.dispersionStrength.coerceIn(0f, 2.5f),
                rimIntensity = p.rimIntensity.coerceIn(0f, 2.0f),
                ambientTintStrength = p.ambientTintStrength.coerceIn(0f, 0.45f),
                grainStrength = p.grainStrength.coerceIn(0f, 1.0f),
                shadowOpacity = p.shadowOpacity.coerceIn(0f, 0.60f)
            )
        }
        val clamped = cfg.copy(
            widthRatio = cfg.widthRatio.coerceIn(0.70f, 1f),
            heightRatio = cfg.heightRatio.coerceIn(0.06f, 0.20f),
            centerXRatio = cfg.centerXRatio.coerceIn(0.35f, 0.65f),
            bottomMarginRatio = cfg.bottomMarginRatio.coerceIn(0.01f, 0.25f),
            cornerRadiusDp = cfg.cornerRadiusDp.coerceIn(0f, 120f),
            styleParams = clampedMap
        )
        _state.value = clamped
        loadedOnce = true

        ioExecutor.execute {
            try {
                val paramsJson = JSONObject().apply {
                    clamped.styleParams.forEach { (s, p) ->
                        put(
                            s.name,
                            JSONObject().apply {
                                put("tintOpacity", p.tintOpacity.toDouble())
                                put("blurIntensity", p.blurIntensity.toDouble())
                                put("refractionStrength", p.refractionStrength.toDouble())
                                put("dispersionStrength", p.dispersionStrength.toDouble())
                                put("rimIntensity", p.rimIntensity.toDouble())
                                put("ambientTintStrength", p.ambientTintStrength.toDouble())
                                put("grainStrength", p.grainStrength.toDouble())
                                put("shadowOpacity", p.shadowOpacity.toDouble())
                            }
                        )
                    }
                }
                val slotsJson = org.json.JSONArray().apply {
                    clamped.customSlots.forEach { sl ->
                        put(JSONObject().apply {
                            put("slotIndex", sl.slotIndex)
                            put("name", sl.name)
                            put("style", sl.style.name)
                            put("widthRatio", sl.widthRatio.toDouble())
                            put("heightRatio", sl.heightRatio.toDouble())
                            put("centerXRatio", sl.centerXRatio.toDouble())
                            put("bottomMarginRatio", sl.bottomMarginRatio.toDouble())
                            put("cornerRadiusDp", sl.cornerRadiusDp.toDouble())
                            put("customTintEnabled", sl.customTintEnabled)
                            put("customTintColorHex", sl.customTintColorHex)
                            put("autoWallpaperTintEnabled", sl.autoWallpaperTintEnabled)
                            put("params", JSONObject().apply {
                                put("tintOpacity", sl.params.tintOpacity.toDouble())
                                put("blurIntensity", sl.params.blurIntensity.toDouble())
                                put("refractionStrength", sl.params.refractionStrength.toDouble())
                                put("dispersionStrength", sl.params.dispersionStrength.toDouble())
                                put("rimIntensity", sl.params.rimIntensity.toDouble())
                                put("ambientTintStrength", sl.params.ambientTintStrength.toDouble())
                                put("grainStrength", sl.params.grainStrength.toDouble())
                                put("shadowOpacity", sl.params.shadowOpacity.toDouble())
                            })
                        })
                    }
                }
                val json = JSONObject().apply {
                    put("enabled", clamped.enabled)
                    put("showBox", clamped.showBox)
                    put("unlockFadeInEnabled", clamped.unlockFadeInEnabled)
                    put("adaptiveBrightnessEnabled", clamped.adaptiveBrightnessEnabled)
                    put("autoDarkDockEnabled", clamped.autoDarkDockEnabled)
                    put("customTintEnabled", clamped.customTintEnabled)
                    put("customTintColorHex", clamped.customTintColorHex)
                    put("autoWallpaperTintEnabled", clamped.autoWallpaperTintEnabled)
                    put("style", clamped.style.name)
                    put("widthRatio", clamped.widthRatio.toDouble())
                    put("heightRatio", clamped.heightRatio.toDouble())
                    put("centerXRatio", clamped.centerXRatio.toDouble())
                    put("bottomMarginRatio", clamped.bottomMarginRatio.toDouble())
                    put("cornerRadiusDp", clamped.cornerRadiusDp.toDouble())
                    put("styleParams", paramsJson)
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
}
