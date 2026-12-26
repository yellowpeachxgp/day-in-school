package cn.edu.haut.campus.core.designsystem.components

import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaLoader
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LockPerson
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import cn.edu.haut.campus.core.designsystem.R
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SemanticColorPair
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState

/**
 * 统一状态矩阵枚举：覆盖完整 10 态（9 种非内容态 + Content）。
 */
enum class CampusUiStateKind {
    LOADING,
    EMPTY,
    CONTENT,
    PARTIAL,
    STALE,
    ERROR,
    NEEDS_PERMISSION,
    NEEDS_LOGIN,
    OFFLINE,
    UNSUPPORTED;

    val isContentBearing: Boolean
        get() = this == CONTENT || this == PARTIAL || this == STALE

    companion object {
        val nonContentKinds: List<CampusUiStateKind> = entries.filter { it != CONTENT }
    }
}

/**
 * 状态视图可执行的交互动作（重试 / 刷新 / 授权 / 登录 / 查看详情等）。
 */
@Immutable
data class CampusStateAction(
    val label: String,
    val onClick: () -> Unit,
    val contentDescription: String? = null,
    val enabled: Boolean = true
)

/**
 * 常用状态矩阵交互动作快捷构造器，统一复用 `strings.xml` 中文标准文案。
 */
object CampusStateActions {
    @Composable
    fun retry(onClick: () -> Unit, enabled: Boolean = true): CampusStateAction =
        CampusStateAction(label = stringResource(R.string.cis_ds_action_retry), onClick = onClick, enabled = enabled)

    @Composable
    fun refresh(onClick: () -> Unit, enabled: Boolean = true): CampusStateAction =
        CampusStateAction(label = stringResource(R.string.cis_ds_action_refresh), onClick = onClick, enabled = enabled)

    @Composable
    fun grantPermission(onClick: () -> Unit, enabled: Boolean = true): CampusStateAction =
        CampusStateAction(
            label = stringResource(R.string.cis_ds_action_grant_permission),
            onClick = onClick,
            enabled = enabled
        )

    @Composable
    fun login(onClick: () -> Unit, enabled: Boolean = true): CampusStateAction =
        CampusStateAction(label = stringResource(R.string.cis_ds_action_login), onClick = onClick, enabled = enabled)

    @Composable
    fun back(onClick: () -> Unit, enabled: Boolean = true): CampusStateAction =
        CampusStateAction(label = stringResource(R.string.cis_ds_action_back), onClick = onClick, enabled = enabled)

    @Composable
    fun learnMore(onClick: () -> Unit, enabled: Boolean = true): CampusStateAction =
        CampusStateAction(
            label = stringResource(R.string.cis_ds_action_learn_more),
            onClick = onClick,
            enabled = enabled
        )

    @Composable
    fun viewBasis(onClick: () -> Unit, enabled: Boolean = true): CampusStateAction =
        CampusStateAction(
            label = stringResource(R.string.cis_ds_action_view_basis),
            onClick = onClick,
            enabled = enabled
        )
}

/**
 * 统一状态矩阵视图契约，覆盖全部 9 种非内容态与 [Content] 容器约定。
 */
@Immutable
sealed interface CampusViewState {
    val kind: CampusUiStateKind

    @Immutable
    data class Loading(
        val title: String? = null,
        val description: String? = null,
        val progress: Float? = null
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.LOADING
    }

    @Immutable
    data class Empty(
        val title: String? = null,
        val description: String? = null,
        val primaryAction: CampusStateAction? = null,
        val secondaryAction: CampusStateAction? = null
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.EMPTY
    }

    @Immutable
    data class Partial(
        val title: String? = null,
        val description: String? = null,
        val provenanceKind: ProvenanceBadgeKind? = null,
        val primaryAction: CampusStateAction? = null,
        val secondaryAction: CampusStateAction? = null
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.PARTIAL
    }

    @Immutable
    data class Stale(
        val title: String? = null,
        val description: String? = null,
        val lastUpdatedText: String? = null,
        val primaryAction: CampusStateAction? = null,
        val secondaryAction: CampusStateAction? = null
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.STALE
    }

    @Immutable
    data class Error(
        val title: String? = null,
        val description: String? = null,
        val retryable: Boolean = true,
        val errorCode: String? = null,
        val primaryAction: CampusStateAction? = null,
        val secondaryAction: CampusStateAction? = null
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.ERROR
    }

    @Immutable
    data class NeedsPermission(
        val title: String? = null,
        val description: String? = null,
        val permissionSummary: String? = null,
        val primaryAction: CampusStateAction? = null,
        val secondaryAction: CampusStateAction? = null
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.NEEDS_PERMISSION
    }

    @Immutable
    data class NeedsLogin(
        val title: String? = null,
        val description: String? = null,
        val primaryAction: CampusStateAction? = null,
        val secondaryAction: CampusStateAction? = null
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.NEEDS_LOGIN
    }

    @Immutable
    data class Offline(
        val title: String? = null,
        val description: String? = null,
        val primaryAction: CampusStateAction? = null,
        val secondaryAction: CampusStateAction? = null,
        val hasCachedContent: Boolean = false
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.OFFLINE
    }

    @Immutable
    data class Unsupported(
        val title: String? = null,
        val description: String? = null,
        val capabilityState: CapabilityState? = null,
        val primaryAction: CampusStateAction? = null,
        val secondaryAction: CampusStateAction? = null
    ) : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.UNSUPPORTED
    }

    @Immutable
    data object Content : CampusViewState {
        override val kind: CampusUiStateKind = CampusUiStateKind.CONTENT
    }
}

/**
 * 将 `:core:model` 的 [CapabilityState] 映射为面向用户的中文资源 ID。
 */
@StringRes
fun CapabilityState.toDescriptionStringRes(): Int = when (this) {
    CapabilityState.ENABLED -> R.string.cis_ds_capability_enabled
    CapabilityState.NEEDS_USER_CONSENT -> R.string.cis_ds_capability_needs_consent
    CapabilityState.NEEDS_USER_LOGIN -> R.string.cis_ds_capability_needs_login
    CapabilityState.NEEDS_VERIFICATION -> R.string.cis_ds_capability_needs_verification
    CapabilityState.NOT_OPEN -> R.string.cis_ds_capability_not_open
    CapabilityState.UNSUPPORTED -> R.string.cis_ds_capability_unsupported
    CapabilityState.REVOKED -> R.string.cis_ds_capability_revoked
}

/**
 * 统一状态容器约定：
 * - [CampusViewState.Content]：直接渲染 [content]；
 * - [CampusViewState.Partial] / [CampusViewState.Stale]：当 [overlayContentOnPartialAndStale] 为 `true` 时，
 *   在 [content] 顶部呈现紧凑状态横幅并保留已获取/缓存的数据可读；为 `false` 时展示完整状态卡片；
 * - [CampusViewState.Offline]：当 [overlayContentOnOffline] 为 `true` 或 `state.hasCachedContent` 为 `true` 时，
 *   在 [content] 顶部呈现紧凑离线横幅并保留离线缓存内容可读；否则展示完整离线状态卡片；
 * - 其余非内容态：呈现对应的 [CampusStateView]。
 */
@Composable
fun CampusStateContainer(
    state: CampusViewState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    overlayContentOnPartialAndStale: Boolean = true,
    overlayContentOnOffline: Boolean = false,
    content: @Composable () -> Unit
) {
    when (state) {
        CampusViewState.Content -> {
            Box(
                modifier = modifier
                    .testTag("campus_state_content_container")
                    .semantics { isTraversalGroup = true }
            ) {
                content()
            }
        }
        is CampusViewState.Partial,
        is CampusViewState.Stale -> {
            if (overlayContentOnPartialAndStale) {
                StateBannerWithContentOverlay(
                    state = state,
                    modifier = modifier,
                    content = content
                )
            } else {
                CampusStateView(state = state, modifier = modifier, compact = compact)
            }
        }
        is CampusViewState.Offline -> {
            if (overlayContentOnOffline || state.hasCachedContent) {
                StateBannerWithContentOverlay(
                    state = state,
                    modifier = modifier,
                    content = content
                )
            } else {
                CampusStateView(state = state, modifier = modifier, compact = compact)
            }
        }
        else -> {
            CampusStateView(state = state, modifier = modifier, compact = compact)
        }
    }
}

@Composable
private fun StateBannerWithContentOverlay(
    state: CampusViewState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
    ) {
        CampusStateBanner(
            state = state,
            modifier = Modifier.semantics { traversalIndex = 0f }
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("campus_state_content_container")
                .semantics { traversalIndex = 1f }
        ) {
            content()
        }
    }
}

/**
 * 行内状态横幅快捷入口（适用于 Partial / Stale / Offline 等与内容并存的提示场景）。
 */
@Composable
fun CampusStateBanner(
    state: CampusViewState,
    modifier: Modifier = Modifier
) {
    if (state is CampusViewState.Content) return
    CampusStateView(
        state = state,
        modifier = modifier,
        compact = true
    )
}

/**
 * 统一非内容状态视图组件：覆盖全部 9 种非内容态，内置：
 * - 颜色 + 图标 + 中文文案三重编码（全部来自 Design Tokens 与 `strings.xml`）；
 * - TalkBack 完整 `contentDescription`、`heading` 与显式 `isTraversalGroup` / `traversalIndex` 焦点顺序；
 * - 主/次操作按钮强制 >= 48dp 无障碍触控区域，并在 200% 字号下自动纵向堆叠避免挤压截断；
 * - 减少动画模式（Reduced Motion）：[CampusViewState.Loading] 自动切换为静态进度指示，无连续旋转动画。
 */
@Composable
fun CampusStateView(
    state: CampusViewState,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (state is CampusViewState.Content) return

    val isDark = XPeachTheme.isDark
    val reducedMotion = XPeachTheme.reducedMotion
    val fontScale = LocalDensity.current.fontScale
    val spec = resolveStateSpec(state = state, isDark = isDark)

    val summaryA11y = if (!spec.description.isNullOrBlank()) {
        stringResource(R.string.cis_ds_state_a11y_summary, spec.a11yPrefix, spec.title, spec.description)
    } else {
        stringResource(R.string.cis_ds_state_a11y_summary_title_only, spec.a11yPrefix, spec.title)
    }

    val stateTag = "campus_state_${state.kind.name.lowercase()}"

    if (compact) {
        CampusCompactStateCard(
            state = state,
            spec = spec,
            summaryA11y = summaryA11y,
            reducedMotion = reducedMotion,
            fontScale = fontScale,
            modifier = modifier.testTag(stateTag)
        )
    } else {
        CampusFullStateCard(
            state = state,
            spec = spec,
            summaryA11y = summaryA11y,
            reducedMotion = reducedMotion,
            fontScale = fontScale,
            modifier = modifier.testTag(stateTag)
        )
    }
}

@Composable
private fun CampusFullStateCard(
    state: CampusViewState,
    spec: ResolvedStateSpec,
    summaryA11y: String,
    reducedMotion: Boolean,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    val stackButtons = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val shouldUseLiveRegion = state is CampusViewState.Loading || state is CampusViewState.Error

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = TouchTargetTokens.StateCardMaxWidth)
            .semantics { isTraversalGroup = true },
        borderColor = spec.colors.border,
        contentPadding = PaddingValues(SpacingTokens.StateCardPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("campus_state_summary_${state.kind.name.lowercase()}")
                    .semantics(mergeDescendants = false) {
                        traversalIndex = 0f
                        contentDescription = summaryA11y
                        if (shouldUseLiveRegion) {
                            liveRegion = LiveRegionMode.Polite
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                StateVisualGlyph(
                    state = state,
                    spec = spec,
                    reducedMotion = reducedMotion,
                    compact = false
                )

                if (spec.badgeKind != null) {
                    ProvenanceBadge(
                        kind = spec.badgeKind,
                        compact = true
                    )
                }

                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )

                if (!spec.description.isNullOrBlank()) {
                    Text(
                        text = spec.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (!spec.supplementaryNote.isNullOrBlank()) {
                    Text(
                        text = spec.supplementaryNote,
                        style = MaterialTheme.typography.labelMedium,
                        color = spec.colors.onContainer,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (spec.primaryAction != null || spec.secondaryAction != null) {
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                StateActionGroup(
                    stateKind = state.kind,
                    primaryAction = spec.primaryAction,
                    secondaryAction = spec.secondaryAction,
                    stackVertically = stackButtons
                )
            }
        }
    }
}

@Composable
private fun CampusCompactStateCard(
    state: CampusViewState,
    spec: ResolvedStateSpec,
    summaryA11y: String,
    reducedMotion: Boolean,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    val stackLayout = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val shape = RoundedCornerShape(
        if (XPeachTheme.isLiquidGlass) RadiusTokens.LiquidWell else RadiusTokens.Well
    )
    val shouldUseLiveRegion = state is CampusViewState.Loading || state is CampusViewState.Error

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(spec.colors.container)
            .border(BorderTokens.Subtle, spec.colors.border, shape)
            .padding(
                horizontal = SpacingTokens.StateBannerHorizontal,
                vertical = SpacingTokens.StateBannerVertical
            )
            .semantics { isTraversalGroup = true }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("campus_state_summary_${state.kind.name.lowercase()}")
                    .semantics(mergeDescendants = false) {
                        traversalIndex = 0f
                        contentDescription = summaryA11y
                        if (shouldUseLiveRegion) {
                            liveRegion = LiveRegionMode.Polite
                        }
                    },
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
            ) {
                StateVisualGlyph(
                    state = state,
                    spec = spec,
                    reducedMotion = reducedMotion,
                    compact = true
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    if (spec.badgeKind != null) {
                        ProvenanceBadge(
                            kind = spec.badgeKind,
                            compact = true
                        )
                    }
                    Text(
                        text = spec.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = spec.colors.onContainer,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (!spec.description.isNullOrBlank()) {
                        Text(
                            text = spec.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = ColorTokens.State.compactDescriptionColor(isDark = XPeachTheme.isDark)
                        )
                    }
                    if (!spec.supplementaryNote.isNullOrBlank()) {
                        Text(
                            text = spec.supplementaryNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = spec.colors.onContainer
                        )
                    }
                }
            }

            if (spec.primaryAction != null || spec.secondaryAction != null) {
                StateActionGroup(
                    stateKind = state.kind,
                    primaryAction = spec.primaryAction,
                    secondaryAction = spec.secondaryAction,
                    stackVertically = stackLayout
                )
            }
        }
    }
}

@Composable
private fun StateVisualGlyph(
    state: CampusViewState,
    spec: ResolvedStateSpec,
    reducedMotion: Boolean,
    compact: Boolean
) {
    val containerSize = if (compact) {
        TouchTargetTokens.CompactStateIconContainer
    } else {
        TouchTargetTokens.StateIconContainer
    }
    Box(
        modifier = Modifier
            .size(containerSize)
            .clip(CircleShape)
            .background(spec.colors.container)
            .border(BorderTokens.Hairline, spec.colors.border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (state is CampusViewState.Loading) {
            val indicatorSize = if (compact) {
                TouchTargetTokens.CompactLoadingIndicatorSize
            } else {
                TouchTargetTokens.LoadingIndicatorSize
            }
            val strokeWidth = if (compact) {
                TouchTargetTokens.CompactLoadingStrokeWidth
            } else {
                TouchTargetTokens.LoadingStrokeWidth
            }
            val explicitProgress = state.progress?.coerceIn(0f, 1f)
            when {
                explicitProgress != null -> {
                    CircularProgressIndicator(
                        progress = { explicitProgress },
                        modifier = Modifier
                            .size(indicatorSize)
                            .testTag("campus_state_loading_determinate"),
                        color = spec.colors.onContainer,
                        strokeWidth = strokeWidth
                    )
                }
                reducedMotion -> {
                    val reducedHint = stringResource(R.string.cis_ds_state_loading_reduced_motion_hint)
                    CircularProgressIndicator(
                        progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                        modifier = Modifier
                            .size(indicatorSize)
                            .testTag("campus_state_loading_reduced_motion")
                            .semantics { contentDescription = reducedHint },
                        color = spec.colors.onContainer,
                        strokeWidth = strokeWidth
                    )
                }
                else -> {
                    val glyph = Modifier.size(indicatorSize).testTag("campus_state_loading_indeterminate")
                    XiaxiaLoader(glyph, spec.colors.onContainer) {
                        CircularProgressIndicator(
                            modifier = glyph,
                            color = spec.colors.onContainer,
                            strokeWidth = strokeWidth
                        )
                    }
                }
            }
        } else {
            Icon(
                imageVector = spec.icon,
                contentDescription = null, // decorative
                tint = spec.colors.onContainer,
                modifier = Modifier.size(
                    if (compact) TouchTargetTokens.IconCompactState else TouchTargetTokens.IconState
                )
            )
        }
    }
}

@Composable
private fun StateActionGroup(
    stateKind: CampusUiStateKind,
    primaryAction: CampusStateAction?,
    secondaryAction: CampusStateAction?,
    stackVertically: Boolean
) {
    val primaryTag = "campus_state_primary_action_${stateKind.name.lowercase()}"
    val secondaryTag = "campus_state_secondary_action_${stateKind.name.lowercase()}"

    if (stackVertically || (primaryAction != null && secondaryAction != null && primaryAction.label.length + secondaryAction.label.length > 10)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            if (primaryAction != null) {
                CampusPrimaryButton(
                    label = primaryAction.label,
                    onClick = primaryAction.onClick,
                    enabled = primaryAction.enabled,
                    contentDescription = primaryAction.contentDescription,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(primaryTag)
                        .semantics { traversalIndex = 1f }
                )
            }
            if (secondaryAction != null) {
                CampusOutlinedButton(
                    label = secondaryAction.label,
                    onClick = secondaryAction.onClick,
                    enabled = secondaryAction.enabled,
                    contentDescription = secondaryAction.contentDescription,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(secondaryTag)
                        .semantics { traversalIndex = 2f }
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (primaryAction != null) {
                CampusPrimaryButton(
                    label = primaryAction.label,
                    onClick = primaryAction.onClick,
                    enabled = primaryAction.enabled,
                    contentDescription = primaryAction.contentDescription,
                    modifier = Modifier
                        .testTag(primaryTag)
                        .semantics { traversalIndex = 1f }
                )
            }
            if (secondaryAction != null) {
                CampusOutlinedButton(
                    label = secondaryAction.label,
                    onClick = secondaryAction.onClick,
                    enabled = secondaryAction.enabled,
                    contentDescription = secondaryAction.contentDescription,
                    modifier = Modifier
                        .testTag(secondaryTag)
                        .semantics { traversalIndex = 2f }
                )
            }
        }
    }
}

private data class ResolvedStateSpec(
    val icon: ImageVector,
    val colors: SemanticColorPair,
    val title: String,
    val description: String?,
    val supplementaryNote: String?,
    val a11yPrefix: String,
    val badgeKind: ProvenanceBadgeKind?,
    val primaryAction: CampusStateAction?,
    val secondaryAction: CampusStateAction?
)

@Composable
private fun resolveStateSpec(
    state: CampusViewState,
    isDark: Boolean
): ResolvedStateSpec = when (state) {
    is CampusViewState.Loading -> ResolvedStateSpec(
        icon = Icons.Rounded.Sync,
        colors = if (isDark) ColorTokens.State.LoadingDark else ColorTokens.State.LoadingLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_loading_title),
        description = state.description ?: stringResource(R.string.cis_ds_state_loading_desc),
        supplementaryNote = null,
        a11yPrefix = stringResource(R.string.cis_ds_state_loading_a11y_prefix),
        badgeKind = null,
        primaryAction = null,
        secondaryAction = null
    )
    is CampusViewState.Empty -> ResolvedStateSpec(
        icon = Icons.Rounded.Inbox,
        colors = if (isDark) ColorTokens.State.EmptyDark else ColorTokens.State.EmptyLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_empty_title),
        description = state.description ?: stringResource(R.string.cis_ds_state_empty_desc),
        supplementaryNote = null,
        a11yPrefix = stringResource(R.string.cis_ds_state_empty_a11y_prefix),
        badgeKind = null,
        primaryAction = state.primaryAction,
        secondaryAction = state.secondaryAction
    )
    is CampusViewState.Partial -> ResolvedStateSpec(
        icon = Icons.Rounded.WarningAmber,
        colors = if (isDark) ColorTokens.State.PartialDark else ColorTokens.State.PartialLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_partial_title),
        description = state.description ?: stringResource(R.string.cis_ds_state_partial_desc),
        supplementaryNote = null,
        a11yPrefix = stringResource(R.string.cis_ds_state_partial_a11y_prefix),
        badgeKind = state.provenanceKind,
        primaryAction = state.primaryAction,
        secondaryAction = state.secondaryAction
    )
    is CampusViewState.Stale -> ResolvedStateSpec(
        icon = Icons.Rounded.History,
        colors = if (isDark) ColorTokens.State.StaleDark else ColorTokens.State.StaleLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_stale_title),
        description = state.description ?: stringResource(R.string.cis_ds_state_stale_desc),
        supplementaryNote = state.lastUpdatedText?.takeIf { it.isNotBlank() }?.let {
            stringResource(R.string.cis_ds_state_stale_updated_at, it)
        },
        a11yPrefix = stringResource(R.string.cis_ds_state_stale_a11y_prefix),
        badgeKind = ProvenanceBadgeKind.STALE,
        primaryAction = state.primaryAction,
        secondaryAction = state.secondaryAction
    )
    is CampusViewState.Error -> ResolvedStateSpec(
        icon = Icons.Rounded.ErrorOutline,
        colors = if (isDark) ColorTokens.State.ErrorDark else ColorTokens.State.ErrorLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_error_title),
        description = state.description ?: stringResource(
            if (state.retryable) R.string.cis_ds_state_error_retryable_desc
            else R.string.cis_ds_state_error_terminal_desc
        ),
        supplementaryNote = state.errorCode?.takeIf { it.isNotBlank() }?.let {
            stringResource(R.string.cis_ds_state_error_code_format, it)
        },
        a11yPrefix = stringResource(R.string.cis_ds_state_error_a11y_prefix),
        badgeKind = null,
        primaryAction = state.primaryAction,
        secondaryAction = state.secondaryAction
    )
    is CampusViewState.NeedsPermission -> ResolvedStateSpec(
        icon = Icons.Rounded.Security,
        colors = if (isDark) ColorTokens.State.NeedsPermissionDark else ColorTokens.State.NeedsPermissionLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_needs_permission_title),
        description = state.description ?: stringResource(R.string.cis_ds_state_needs_permission_desc),
        supplementaryNote = state.permissionSummary?.takeIf { it.isNotBlank() },
        a11yPrefix = stringResource(R.string.cis_ds_state_needs_permission_a11y_prefix),
        badgeKind = null,
        primaryAction = state.primaryAction,
        secondaryAction = state.secondaryAction
    )
    is CampusViewState.NeedsLogin -> ResolvedStateSpec(
        icon = Icons.Rounded.LockPerson,
        colors = if (isDark) ColorTokens.State.NeedsLoginDark else ColorTokens.State.NeedsLoginLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_needs_login_title),
        description = state.description ?: stringResource(R.string.cis_ds_state_needs_login_desc),
        supplementaryNote = null,
        a11yPrefix = stringResource(R.string.cis_ds_state_needs_login_a11y_prefix),
        badgeKind = null,
        primaryAction = state.primaryAction,
        secondaryAction = state.secondaryAction
    )
    is CampusViewState.Offline -> ResolvedStateSpec(
        icon = Icons.Rounded.CloudOff,
        colors = if (isDark) ColorTokens.State.OfflineDark else ColorTokens.State.OfflineLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_offline_title),
        description = state.description ?: stringResource(R.string.cis_ds_state_offline_desc),
        supplementaryNote = null,
        a11yPrefix = stringResource(R.string.cis_ds_state_offline_a11y_prefix),
        badgeKind = null,
        primaryAction = state.primaryAction,
        secondaryAction = state.secondaryAction
    )
    is CampusViewState.Unsupported -> ResolvedStateSpec(
        icon = Icons.Rounded.Block,
        colors = if (isDark) ColorTokens.State.UnsupportedDark else ColorTokens.State.UnsupportedLight,
        title = state.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.cis_ds_state_unsupported_title),
        description = state.description
            ?: state.capabilityState?.let { stringResource(it.toDescriptionStringRes()) }
            ?: stringResource(R.string.cis_ds_state_unsupported_desc),
        supplementaryNote = null,
        a11yPrefix = stringResource(R.string.cis_ds_state_unsupported_a11y_prefix),
        badgeKind = null,
        primaryAction = state.primaryAction,
        secondaryAction = state.secondaryAction
    )
    CampusViewState.Content -> error("CampusViewState.Content does not resolve to a non-content state spec")
}
