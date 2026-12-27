package cn.edu.haut.campus.feature.settings.root.theme.state

import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.database.WallpaperReadScope
import cn.edu.haut.campus.core.database.XiaxiaMixWriteToken

/** 主题与外观分区用户动作面；粒度与拆分前 Repository 调用一致。 */
interface SettingsThemeUiAction {
    suspend fun captureXiaxiaMixWriteToken(): XiaxiaMixWriteToken
    suspend fun setXiaxiaMix(mix: XiaxiaMix, token: XiaxiaMixWriteToken)
    suspend fun setThemeMode(mode: String)
    suspend fun setUiDesignStyle(styleKey: String)
    suspend fun applyCuratedThemePreset(
        designStyleKey: String,
        paletteKey: String,
        clearWallpaper: Boolean = false
    )
    suspend fun setUseDynamicColor(enabled: Boolean)
    suspend fun setThemePalette(paletteKey: String, customSeedArgb: Long? = null)
    fun captureWallpaperRead(): WallpaperReadScope?
    suspend fun applyWallpaperRead(
        read: WallpaperReadScope,
        localPath: String?,
        primarySeedArgb: Long,
        extractedSwatches: List<Long>,
        enableLiquidGlass: Boolean = false
    ): Boolean
    suspend fun updateWallpaperVisualParams(
        alpha: Float? = null,
        blurDp: Float? = null,
        cardAlpha: Float? = null
    )
    suspend fun resetWallpaperVisualParams()
    suspend fun clearCustomWallpaperTheme()
    suspend fun updateHomeCardLayout(
        order: List<String>,
        hidden: Set<String>,
        fullWidth: Set<String>
    )
    suspend fun resetHomeCardLayout()
}
