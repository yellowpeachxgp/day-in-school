package cn.edu.haut.campus.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-01 设计系统 Roborazzi 截图测试矩阵：
 * 完整覆盖浅色、深色、200% 字号三套配置，展示：
 * 1. 全部 7+1 种 ProvenanceBadge（标准/紧凑）；
 * 2. 全部 9 种非内容态状态矩阵（分组 A/B/C，含 Loading 帧控制与 Reduced Motion 静态加载）；
 * 3. 工大蓝 #053968 主题、通用组件与 Content+Stale 状态容器；
 * 4. Liquid Glass 风格兼容验证。
 *
 * 所有 golden 基线只在 devbox Linux 通过 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class DesignSystemRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. ProvenanceBadge（全部 7 种核心语义 + UNVERIFIED） ---

    @Test
    fun provenanceBadges_light() = captureShowcase(darkTheme = false, fontScale = 1f) {
        ProvenanceBadgeShowcase()
    }

    @Test
    fun provenanceBadges_dark() = captureShowcase(darkTheme = true, fontScale = 1f) {
        ProvenanceBadgeShowcase()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun provenanceBadges_font200() = captureShowcase(darkTheme = false, fontScale = 2f) {
        ProvenanceBadgeShowcase()
    }

    // --- 2. 状态矩阵 A（Loading / Empty / Partial） ---

    @Test
    fun stateMatrixGroupA_light() = captureShowcase(
        darkTheme = false,
        fontScale = 1f,
        reduceMotion = false,
        advanceMillis = 160L
    ) {
        StateMatrixGroupAShowcase()
    }

    @Test
    fun stateMatrixGroupA_dark() = captureShowcase(
        darkTheme = true,
        fontScale = 1f,
        reduceMotion = false,
        advanceMillis = 160L
    ) {
        StateMatrixGroupAShowcase()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun stateMatrixGroupA_font200() = captureShowcase(
        darkTheme = false,
        fontScale = 2f,
        reduceMotion = true
    ) {
        StateMatrixGroupAShowcase()
    }

    // --- 3. 状态矩阵 B（Stale / Error / NeedsPermission） ---

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun stateMatrixGroupB_light() = captureShowcase(darkTheme = false, fontScale = 1f) {
        StateMatrixGroupBShowcase()
    }

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun stateMatrixGroupB_dark() = captureShowcase(darkTheme = true, fontScale = 1f) {
        StateMatrixGroupBShowcase()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun stateMatrixGroupB_font200() = captureShowcase(darkTheme = false, fontScale = 2f) {
        StateMatrixGroupBShowcase()
    }

    // --- 4. 状态矩阵 C（NeedsLogin / Offline / Unsupported） ---

    @Test
    fun stateMatrixGroupC_light() = captureShowcase(darkTheme = false, fontScale = 1f) {
        StateMatrixGroupCShowcase()
    }

    @Test
    fun stateMatrixGroupC_dark() = captureShowcase(darkTheme = true, fontScale = 1f) {
        StateMatrixGroupCShowcase()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun stateMatrixGroupC_font200() = captureShowcase(darkTheme = false, fontScale = 2f) {
        StateMatrixGroupCShowcase()
    }

    // --- 5. 工大蓝主题、通用按钮与 Content 容器约定 ---

    @Test
    fun themeAndComponents_light() = captureShowcase(darkTheme = false, fontScale = 1f) {
        ThemeAndComponentsShowcase()
    }

    @Test
    fun themeAndComponents_dark() = captureShowcase(darkTheme = true, fontScale = 1f) {
        ThemeAndComponentsShowcase()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun themeAndComponents_font200() = captureShowcase(darkTheme = false, fontScale = 2f) {
        ThemeAndComponentsShowcase()
    }

    // --- 6. Liquid Glass 主题兼容 ---

    @Test
    fun liquidGlassTheme_light() = captureShowcase(
        darkTheme = false,
        fontScale = 1f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        LiquidGlassShowcase()
    }

    @Test
    fun liquidGlassTheme_dark() = captureShowcase(
        darkTheme = true,
        fontScale = 1f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        LiquidGlassShowcase()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun liquidGlassTheme_font200() = captureShowcase(
        darkTheme = false,
        fontScale = 2f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        LiquidGlassShowcase()
    }

    private fun captureShowcase(
        darkTheme: Boolean,
        fontScale: Float,
        reduceMotion: Boolean = true,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
        advanceMillis: Long = 0L,
        content: @Composable () -> Unit
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = reduceMotion,
                uiDesignStyleKey = uiDesignStyleKey,
                themePaletteKey = themePaletteKey
            ) {
                content()
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        if (advanceMillis > 0L) {
            composeRule.mainClock.advanceTimeBy(advanceMillis)
            composeRule.mainClock.advanceTimeByFrame()
        }
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val TALL_STANDARD_QUALIFIERS = "w393dp-h1000dp-440dpi"
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProvenanceBadgeShowcase() {
    Column(
        modifier = Modifier.padding(SpacingTokens.Xl),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xl)
    ) {
        XPeachSectionHeader(
            title = "数据来源与可信等级徽章",
            subtitle = "覆盖 7 种主展示语义与 D1 未经核验态"
        )
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)) {
                Text(
                    text = "标准徽章（颜色 + 图标 + 中文文案）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    ProvenanceBadgeKind.entries.forEach { kind ->
                        ProvenanceBadge(kind = kind)
                    }
                }
            }
        }
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)) {
                Text(
                    text = "紧凑徽章（适用于列表行与角标）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    ProvenanceBadgeKind.entries.forEach { kind ->
                        ProvenanceBadge(kind = kind, compact = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun StateMatrixGroupAShowcase() {
    Column(
        modifier = Modifier.padding(SpacingTokens.Xl),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
    ) {
        CampusStateView(
            state = CampusViewState.Loading(
                title = "正在同步课程与考试",
                description = "本地数据已就绪，正在核对教务最新变更"
            )
        )
        CampusStateView(
            state = CampusViewState.Empty(
                title = "当前学期暂无考试安排",
                description = "学校公布考场安排后可一键同步至日程",
                primaryAction = CampusStateAction("立即刷新", onClick = {})
            )
        )
        CampusStateView(
            state = CampusViewState.Partial(
                title = "仅获取到部分楼宇信息",
                description = "仍有 2 栋教学楼数据待补充，已展示可用结果",
                provenanceKind = ProvenanceBadgeKind.ESTIMATED,
                primaryAction = CampusStateAction("重试拉取", onClick = {})
            )
        )
    }
}

@Composable
private fun StateMatrixGroupBShowcase() {
    Column(
        modifier = Modifier.padding(SpacingTokens.Xl),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
    ) {
        CampusStateView(
            state = CampusViewState.Stale(
                title = "课表快照已超过 24 小时",
                description = "建议联网刷新以确认最新调停课变化",
                lastUpdatedText = "昨天 18:30",
                primaryAction = CampusStateAction("立即刷新", onClick = {})
            )
        )
        CampusStateView(
            state = CampusViewState.Error(
                title = "无法连接教务网关",
                description = "请求超时，当前未改动本地已保存的课程记录",
                retryable = true,
                errorCode = "TIMEOUT",
                primaryAction = CampusStateAction("重试", onClick = {}),
                secondaryAction = CampusStateAction("查看诊断", onClick = {})
            )
        )
        CampusStateView(
            state = CampusViewState.NeedsPermission(
                title = "需要通知权限",
                description = "用于课前 15 分钟提醒与调课变更通知",
                permissionSummary = "仅本机触发，不上传任何校园凭据",
                primaryAction = CampusStateAction("前往授权", onClick = {})
            )
        )
    }
}

@Composable
private fun StateMatrixGroupCShowcase() {
    Column(
        modifier = Modifier.padding(SpacingTokens.Xl),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
    ) {
        CampusStateView(
            state = CampusViewState.NeedsLogin(
                title = "请先登录校园教务账号",
                description = "凭据仅加密保存在本机当前 Profile，不上传云端",
                primaryAction = CampusStateAction("前往登录", onClick = {})
            )
        )
        CampusStateView(
            state = CampusViewState.Offline(
                title = "当前处于离线模式",
                description = "您仍可查阅离线课表、考试倒计时与校园地图",
                primaryAction = CampusStateAction("重试连接", onClick = {})
            )
        )
        CampusStateView(
            state = CampusViewState.Unsupported(
                title = "当前学校暂未开放该能力",
                capabilityState = CapabilityState.NOT_OPEN,
                primaryAction = CampusStateAction("查看说明", onClick = {})
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeAndComponentsShowcase() {
    Column(
        modifier = Modifier.padding(SpacingTokens.Xl),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
    ) {
        XPeachSectionHeader(
            title = "工大蓝主题与核心组件",
            subtitle = "主色 #053968 · 48dp 无障碍交互按钮"
        )
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
                ) {
                    Box(
                        modifier = Modifier
                            .size(TouchTargetTokens.LeadingIconBox)
                            .clip(RoundedCornerShape(RadiusTokens.Control))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Column {
                        Text(
                            text = "工大校徽深蓝 (#053968)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Surface / Container / Outline 语义色板",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                XPeachInsetDivider()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    CampusPrimaryButton(
                        label = "主操作",
                        leadingIcon = Icons.Rounded.Refresh,
                        onClick = {}
                    )
                    CampusTonalButton(label = "次主操作", onClick = {})
                    CampusOutlinedButton(label = "描边操作", onClick = {})
                    CampusTextButton(label = "文字操作", onClick = {})
                }
            }
        }
        XPeachSegmentedTabs(
            items = listOf("今日", "课表", "学业"),
            selectedIndex = 1,
            onSelect = {}
        )
        CampusStateContainer(
            state = CampusViewState.Stale(
                title = "内容容器叠加陈旧横幅",
                description = "缓存快照仍可读，点击可刷新",
                lastUpdatedText = "35 分钟前",
                primaryAction = CampusStateAction("立即刷新", onClick = {})
            )
        ) {
            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "高等数学 A（上）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "莲花街校区 · 3201 教室 · 08:30–10:05",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ProvenanceBadge(kind = ProvenanceBadgeKind.OFFICIAL, compact = true)
                }
            }
        }
    }
}

@Composable
private fun LiquidGlassShowcase() {
    Column(
        modifier = Modifier.padding(SpacingTokens.Xl),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
    ) {
        XPeachSectionHeader(
            title = "Liquid Glass 液态毛玻璃主题",
            subtitle = "保留光学折射与高对比度文本层次"
        )
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "图书馆座位预约",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    ProvenanceBadge(kind = ProvenanceBadgeKind.USER_REPORTED, compact = true)
                }
                Text(
                    text = "液态卡片与嵌套容器在深浅色模式下均保持清晰可读",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    XPeachFilterPill(label = "三楼阅览室", selected = true, onClick = {})
                    XPeachFilterPill(label = "四楼自习区", selected = false, onClick = {})
                }
            }
        }
        CampusStateView(
            state = CampusViewState.Offline(
                title = "液态风格离线横幅",
                description = "离线状态下仍可查看本地已缓存记录",
                primaryAction = CampusStateAction("重试", onClick = {})
            ),
            compact = true
        )
        Box(modifier = Modifier.height(SpacingTokens.Xs))
    }
}
