package cn.edu.haut.campus.feature.settings.root.theme

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.core.database.WallpaperReadScope
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.WallpaperThemeEngine
import cn.edu.haut.campus.core.designsystem.xiaxia.paletteSkin
import cn.edu.haut.campus.feature.settings.root.ui.ThemePaletteAndCardLayoutSection
import cn.edu.haut.campus.feature.settings.root.ui.XiaxiaStudioEdit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal const val XiaxiaSavedFeedback = "已保存当前档案的界面与动效搭配"
private const val LayoutSaved = "已更新首页卡片布局"
private const val LayoutReset = "已恢复默认首页卡片布局"
private const val LayoutConflict = "首页卡片布局已变化，本次操作未保存，请重新调整"
private const val LayoutWriteFailed = "卡片布局保存失败，请重试"

private fun isLayoutFeedback(message: String?) = when (message) {
    LayoutSaved, LayoutReset, LayoutConflict, LayoutWriteFailed -> true
    else -> false
}

internal fun isPinnedThemeFeedback(message: String?) = message == XiaxiaSavedFeedback || isLayoutFeedback(message)

/** 打开新草稿时先撤下上次的搭配回执。冻结或写入失败都不能沿用旧成功提示。 */
internal suspend fun freezeXiaxiaWithFeedback(
    currentFeedback: () -> String?,
    onFeedback: (String?) -> Unit,
    freeze: suspend () -> XiaxiaStudioEdit
): XiaxiaStudioEdit {
    if (currentFeedback() == XiaxiaSavedFeedback) onFeedback(null)
    val edit = freeze()
    return XiaxiaStudioEdit(edit.saved) { mix ->
        edit.apply(mix)
        currentCoroutineContext().ensureActive()
        onFeedback(XiaxiaSavedFeedback)
    }
}

/** 设置「主题与外观」分区 Route：平台壁纸权限/图片选择在此装配，UI 保持纯渲染。 */
@Composable
fun SettingsThemeRouteSection(
    repository: CampusRepository,
    onFeedback: (String?) -> Unit,
    currentFeedback: () -> String?,
    onRefreshWidgets: () -> Unit,
    viewModelStoreOwner: ViewModelStoreOwner
) {
    val context = LocalContext.current
    val sessions = remember(context) { AccountSessionCoordinator.getInstance(context) }
    val sessionState by sessions.states.collectAsStateWithLifecycle()
    val active = (sessionState as? AccountSessionState.Ready)?.active ?: return
    if (active.repository !== repository) return
    val viewModel: SettingsThemeViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = SettingsThemeViewModel.key(active),
        factory = SettingsThemeViewModel.factory(active, sessions)
    )
    val scope = rememberCoroutineScope()

    // 异步读取壁纸时用户可能已换搭配。写入完成后再判断配色来源，首读未完成时只确认保存。
    fun paletteFeedback(saved: String, applied: String? = null) {
        val state = viewModel.uiState.value
        val skin = state.prefs.xiaxia.paletteSkin
        when {
            !state.preferencesLoaded -> onFeedback(saved)
            skin != null -> onFeedback("$saved，当前使用「${skin.title}」配色")
            applied != null -> onFeedback(applied)
        }
    }

    // 外部回调只能消费启动时冻结的世代，缺失时丢弃，不能按返回时的档案重新申请。
    var pickerRead by remember(viewModel) { mutableStateOf<WallpaperReadScope?>(null) }
    var permissionRead by remember(viewModel) { mutableStateOf<WallpaperReadScope?>(null) }

    fun beginRead(): WallpaperReadScope? = viewModel.captureWallpaperRead().also {
        if (it == null) onFeedback("档案暂不可用，请稍后重试")
    }

    fun readWallpaper(read: WallpaperReadScope, uri: Uri? = null, colorsOnly: Boolean = false) {
        scope.launch {
            onFeedback(if (uri == null) "正在读取系统桌面…" else "正在读取背景图片…")
            try {
                val primary: Long
                val saved: Boolean
                val message: String
                if (colorsOnly) {
                    val swatches = WallpaperThemeEngine.extractSystemDesktopColorsOnly(context).getOrThrow()
                    primary = swatches.firstOrNull() ?: 0xFF0EA5E9L
                    saved = viewModel.applyWallpaperRead(read, null, primary, swatches)
                    message = "已提取并应用系统桌面主题色"
                } else {
                    val image = if (uri == null) {
                        WallpaperThemeEngine.syncSystemDesktopWallpaper(context)
                    } else {
                        WallpaperThemeEngine.importWallpaperAndExtractPalette(context, uri)
                    }.getOrThrow()
                    primary = image.primarySeedArgb
                    saved = viewModel.applyWallpaperRead(
                        read, image.localFilePath, primary, image.extractedSwatches,
                        enableLiquidGlass = uri == null
                    )
                    message = if (uri == null) image.statusMessage else "已应用自定义背景图"
                }
                if (saved) {
                    onRefreshWidgets()
                    val hex = String.format("#%06X", 0xFFFFFF and primary.toInt())
                    paletteFeedback(
                        if (colorsOnly) "已保存桌面取色 $hex" else "已更新背景并保存基础配色 $hex",
                        "$message ($hex)"
                    )
                } else {
                    onFeedback("档案已切换或清除，本次读取未应用")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onFeedback("未能应用背景或主题色，请重试")
            }
        }
    }

    val desktopWallpaperPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        val read = permissionRead
        permissionRead = null
        if (read != null) readWallpaper(read)
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val read = pickerRead
        pickerRead = null
        if (uri != null && read != null) readWallpaper(read, uri)
    }

    // 同档案、同数字世代也可能换宿主，首份偏好和未完成的弹窗须一起隔离。
    key(viewModel) {
        val state = viewModel.uiState.collectAsStateWithLifecycle().value
        val layoutScope = rememberCoroutineScope()
        var latestLayoutClick by remember { mutableStateOf<Any?>(null) }
        // 两种编辑共用一个提示区。搭配保存成功后，先前的布局回执不能再覆盖它。
        fun studioFeedback(message: String?) {
            if (message == XiaxiaSavedFeedback) latestLayoutClick = null
            onFeedback(message)
        }

        // 冻结产生点击的那一帧。协程真正执行时不能借用新一轮读取的就绪状态。
        fun commitLayout(replacement: HomeCardLayout?) {
            if (!viewModel.acceptsLayoutFeedback(state)) return
            val click = Any()
            latestLayoutClick = click
            layoutScope.launch {
                if (!viewModel.acceptsLayoutFeedback(state)) return@launch
                if (latestLayoutClick === click && isLayoutFeedback(currentFeedback())) onFeedback(null)
                val message = try {
                    if (viewModel.commitHomeCardLayout(state, replacement)) {
                        if (replacement == null) LayoutReset else LayoutSaved
                    } else {
                        LayoutConflict
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: java.io.IOException) {
                    LayoutWriteFailed
                }
                currentCoroutineContext().ensureActive()
                if (latestLayoutClick === click && viewModel.acceptsLayoutFeedback(state)) {
                    onFeedback(message)
                }
            }
        }
        ThemePaletteAndCardLayoutSection(
                prefs = state.prefs,
                layoutWipeGeneration = state.layoutWipeState?.generation,
                preferencesLoaded = state.preferencesLoaded,
                retryPreferences = if (state.preferencesReadFailed) viewModel::retryPreferences else null,
                openXiaxiaEdit = {
                    freezeXiaxiaWithFeedback(currentFeedback, ::studioFeedback) {
                        val token = viewModel.captureXiaxiaMixWriteToken()
                        XiaxiaStudioEdit(token.saved) { mix -> viewModel.setXiaxiaMix(mix, token) }
                    }
                },
                onSelectThemeMode = { mode ->
                    scope.launch { viewModel.setThemeMode(mode) }
                },
                onSelectUiDesignStyle = { styleKey ->
                    scope.launch {
                        viewModel.setUiDesignStyle(styleKey)
                        onRefreshWidgets()
                        val chosenStyle = UiDesignStyle.fromKey(styleKey)
                        onFeedback("已切换为「${chosenStyle.label}」视觉风格")
                    }
                },
                onApplyCuratedPreset = { styleKey, paletteKey, title ->
                    scope.launch {
                        viewModel.applyCuratedThemePreset(styleKey, paletteKey)
                        onRefreshWidgets()
                        paletteFeedback("已保存「$title」套装", "已应用「$title」清新套装")
                    }
                },
                onToggleDynamicColor = { enabled ->
                    scope.launch {
                        viewModel.setUseDynamicColor(enabled)
                        paletteFeedback(if (enabled) "已开启系统取色" else "已关闭系统取色")
                    }
                },
                onSelectPalette = { key, seedArgb ->
                    scope.launch {
                        viewModel.setThemePalette(key, seedArgb)
                        onRefreshWidgets()
                        val label = PresetThemePalette.fromKey(key)?.label ?: "自定义颜色"
                        paletteFeedback(
                            "已保存基础配色「$label」",
                            when (key) {
                                PresetThemePalette.LIQUID_GLASS.key -> "已启用 Liquid Glass 主题"
                                PresetThemePalette.HAUT_BLUE.key -> "已切换为工大校徽深蓝 (#053968)"
                                else -> "已更新主题配色"
                            }
                        )
                    }
                },
                onSyncDesktopWallpaper = {
                    if (permissionRead == null) beginRead()?.let { read ->
                        if (WallpaperThemeEngine.hasSystemWallpaperPermission(context)) {
                            readWallpaper(read)
                        } else {
                            permissionRead = read
                            desktopWallpaperPermLauncher.launch(WallpaperThemeEngine.requiredWallpaperPermissionName())
                        }
                    }
                },
                onExtractDesktopColors = {
                    beginRead()?.let { readWallpaper(it, colorsOnly = true) }
                },
                onPickWallpaperImage = {
                    if (pickerRead == null) beginRead()?.let { read ->
                        pickerRead = read
                        wallpaperPickerLauncher.launch("image/*")
                    }
                },
                onUpdateWallpaperParams = { alpha, blurDp, cardAlpha ->
                    scope.launch {
                        viewModel.updateWallpaperVisualParams(
                            alpha = alpha,
                            blurDp = blurDp,
                            cardAlpha = cardAlpha
                        )
                    }
                },
                onResetWallpaperParams = {
                    scope.launch {
                        viewModel.resetWallpaperVisualParams()
                        onFeedback("已恢复默认 Liquid Glass 参数")
                    }
                },
                onClearWallpaper = {
                    scope.launch {
                        viewModel.clearCustomWallpaperTheme()
                        onFeedback("已移除自定义背景图片")
                    }
                },
                onUpdateCardLayout = { order, hidden, fullWidth ->
                    commitLayout(HomeCardLayout(order, hidden, fullWidth))
                },
                onResetCardLayout = { commitLayout(null) }
        )
    }
}
