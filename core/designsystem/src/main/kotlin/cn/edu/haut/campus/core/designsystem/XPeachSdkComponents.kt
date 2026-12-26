package cn.edu.haut.campus.core.designsystem

import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.MotionSlot
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens

/**
 * 全局语义设计 Token（间距、圆角、边框、动效、透明度与标准尺寸），
 * 全部委托给 `tokens/` 规范集合，保持与既有 `:app` 与 `:feature:*` 引用 100% 兼容。
 */
object XPeachTokens {

    object Spacing {
        val XXS: Dp = SpacingTokens.Xxs
        val XS: Dp = SpacingTokens.Xs
        val SM: Dp = SpacingTokens.Sm
        val MD: Dp = SpacingTokens.Md
        val Regular: Dp = SpacingTokens.Regular
        val LG: Dp = SpacingTokens.Lg
        val LGPlus: Dp = SpacingTokens.LgPlus
        val XL: Dp = SpacingTokens.Xl
        val XLPlus: Dp = SpacingTokens.XlPlus
        val XXL: Dp = SpacingTokens.Xxl
        val XXLPlus: Dp = SpacingTokens.XxlPlus
        val XXXL: Dp = SpacingTokens.Xxxl
        val SectionMD: Dp = SpacingTokens.SectionMd
        val SectionLG: Dp = SpacingTokens.SectionLg
        val SectionXL: Dp = SpacingTokens.SectionXl
        val SectionXXL: Dp = SpacingTokens.SectionXxl
        val PageHorizontal: Dp = FlutterM3Tokens.PageHorizontalPadding
        val SectionGap: Dp = FlutterM3Tokens.SectionSpacing
        val CardPadding: Dp = FlutterM3Tokens.CardPadding
        val WellPadding: Dp = FlutterM3Tokens.WellPadding
        val FloatingDockClearance: Dp = SpacingTokens.FloatingDockClearance
    }

    object Radius {
        val XXS: Dp = RadiusTokens.Xxs
        val XS: Dp = RadiusTokens.Xs
        val SM: Dp = RadiusTokens.Sm
        val MD: Dp = RadiusTokens.Md
        val Control: Dp = FlutterM3Tokens.ControlCornerRadius
        val Well: Dp = FlutterM3Tokens.WellCornerRadius
        val LiquidWell: Dp = FlutterM3Tokens.LiquidWellCornerRadius
        val Card: Dp = FlutterM3Tokens.CardCornerRadius
        val LiquidCard: Dp = FlutterM3Tokens.LiquidCardCornerRadius
        val Sheet: Dp = RadiusTokens.Sheet
        val Pill: Dp = RadiusTokens.Pill
    }

    object Border {
        val Hairline: Dp = BorderTokens.Hairline
        val Subtle: Dp = BorderTokens.Subtle
        val SpecularRim: Dp = BorderTokens.SpecularRim
        val Strong: Dp = BorderTokens.Strong
        val AccentRing: Dp = BorderTokens.AccentRing
        val Medium: Dp = BorderTokens.Medium
        val Heavy: Dp = BorderTokens.Heavy
    }

    object Motion {
        const val FastMs: Int = MotionTokens.FastMs
        const val MediumMs: Int = MotionTokens.MediumMs
        const val SlowMs: Int = MotionTokens.SlowMs
        const val PressScaleCard: Float = MotionTokens.PressScaleCard
        const val PressScalePill: Float = MotionTokens.PressScalePill
        const val PressScaleIcon: Float = MotionTokens.PressScaleIcon

        fun <T> snappySpring() = MotionTokens.snappySpring<T>()
    }

    object Alpha {
        const val SubtleFillLight: Float = AlphaTokens.SubtleFillLight
        const val SubtleFillDark: Float = AlphaTokens.SubtleFillDark
        const val ContainerSoft: Float = AlphaTokens.ContainerSoft
        const val MutedText: Float = AlphaTokens.MutedText
        const val Disabled: Float = AlphaTokens.Disabled
    }

    object Size {
        val TopBarIconButton: Dp = FlutterM3Tokens.IconButtonSize
        val ButtonMinHeight: Dp = FlutterM3Tokens.ButtonMinHeight
        val CompactButtonMinHeight: Dp = FlutterM3Tokens.CompactButtonMinHeight
        val FilterPillMinHeight: Dp = FlutterM3Tokens.FilterPillMinHeight
        val CompactFilterPillMinHeight: Dp = FlutterM3Tokens.CompactFilterPillMinHeight
        val SegmentedControlHeight: Dp = FlutterM3Tokens.SegmentedControlMinHeight
        val BadgeMinHeight: Dp = FlutterM3Tokens.BadgeMinHeight
        val LeadingIconBox: Dp = TouchTargetTokens.LeadingIconBox
        val LeadingIconGlyph: Dp = TouchTargetTokens.IconLg
        val IconDefault: Dp = SizeTokens.IconDefault
        val MinTouchTarget: Dp = SizeTokens.MinTouchTarget
        val FloatingDockClearance: Dp = SizeTokens.FloatingDockClearance
    }
}

/**
 * 统一的课程卡片色板（委托给 [ColorTokens.CourseSwatchesArgb]）。
 */
object XPeachCoursePalette {
    val SwatchesArgb: List<Long> = ColorTokens.CourseSwatchesArgb

    fun colorForIndex(index: Int): Long =
        SwatchesArgb[index.mod(SwatchesArgb.size)]
}

/**
 * 室外 GIS 矢量底图与室内楼层平面图的语义色彩 Token（委托给 [ColorTokens.Map]）。
 */
object XPeachMapTokens {
    fun canvasBackground(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.CanvasBgDark else ColorTokens.Map.CanvasBgLight

    fun campusBoundaryFill(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.CampusBoundaryDark else ColorTokens.Map.CampusBoundaryLight

    fun greenSpaceFill(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.GreenSpaceDark else ColorTokens.Map.GreenSpaceLight

    fun waterBodyFill(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.WaterBodyDark else ColorTokens.Map.WaterBodyLight

    fun sportsFieldFill(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.SportsFieldDark else ColorTokens.Map.SportsFieldLight

    fun roadCasing(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.RoadCasingDark else ColorTokens.Map.RoadCasingLight

    fun roadCore(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.RoadCoreDark else ColorTokens.Map.RoadCoreLight

    fun buildingShadow(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.BuildingShadowDark else ColorTokens.Map.BuildingShadowLight

    fun indoorFloorPlateFill(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.IndoorFloorPlateDark else ColorTokens.Map.IndoorFloorPlateLight

    fun indoorCorridorFill(isDark: Boolean): Color =
        if (isDark) ColorTokens.Map.IndoorCorridorDark else ColorTokens.Map.IndoorCorridorLight
}

enum class XPeachFeedbackTone {
    INFO,
    SUCCESS,
    WARNING,
    DANGER,
}

/**
 * 统一的顶部/内嵌状态反馈横幅，自动兼容 Flutter M3、Liquid Glass 与减少动画模式。
 */
@Composable
fun XPeachFeedbackBanner(
    message: String?,
    modifier: Modifier = Modifier,
    tone: XPeachFeedbackTone = XPeachFeedbackTone.INFO,
    leadingIcon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val reducedMotion = XPeachTheme.reducedMotion
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = if (reducedMotion) {
            EnterTransition.None
        } else {
            expandVertically(tween(XPeachTokens.Motion.MediumMs, easing = FastOutSlowInEasing)) +
                fadeIn(tween(XPeachTokens.Motion.FastMs))
        },
        exit = if (reducedMotion) {
            ExitTransition.None
        } else {
            shrinkVertically(tween(XPeachTokens.Motion.FastMs)) +
                fadeOut(tween(XPeachTokens.Motion.FastMs))
        },
    ) {
        val text = message.orEmpty()
        val isDark = XPeachTheme.isDark
        val isLiquid = XPeachTheme.isLiquidGlass
        val hasBackdrop = XPeachTheme.hasActiveBackdrop
        val glassAlpha = XPeachTheme.glassCardAlpha

        val (rawContainer, fgColor, defaultIcon) = when (tone) {
            XPeachFeedbackTone.SUCCESS -> Triple(
                XPeachTheme.successContainer,
                XPeachTheme.onSuccessContainer,
                Icons.Rounded.CheckCircle,
            )
            XPeachFeedbackTone.WARNING -> Triple(
                XPeachTheme.warnContainer,
                XPeachTheme.onWarnContainer,
                Icons.Rounded.WarningAmber,
            )
            XPeachFeedbackTone.DANGER -> Triple(
                XPeachTheme.dangerContainer,
                XPeachTheme.onDangerContainer,
                Icons.Rounded.ErrorOutline,
            )
            XPeachFeedbackTone.INFO -> Triple(
                MaterialTheme.colorScheme.primaryContainer,
                XPeachTheme.readablePrimary,
                Icons.Rounded.Info,
            )
        }

        val containerColor = if (isLiquid || hasBackdrop) {
            rawContainer.copy(alpha = (glassAlpha * 0.88f).coerceIn(0.28f, 0.92f))
        } else {
            rawContainer
        }
        val borderColor = fgColor.copy(alpha = if (isDark) 0.36f else 0.24f)
        val cornerRadius = if (isLiquid) XPeachTokens.Radius.LiquidWell else XPeachTokens.Radius.Well
        val shape = RoundedCornerShape(cornerRadius)

        Row(
            modifier = modifier
                .xiaxiaChange(MotionSlot.BANNER, text, onEnter = true)
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (isLiquid) {
                        Modifier.liquidGlassEffect(
                            enabled = true,
                            isDark = isDark,
                            cornerRadius = cornerRadius,
                            baseColor = containerColor,
                            material = LiquidGlassMaterial.CLEAR,
                            accentTint = fgColor,
                            nested = true
                        )
                    } else {
                        Modifier
                            .background(containerColor)
                            .border(XPeachTokens.Border.Subtle, borderColor, shape)
                    }
                )
                .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
        ) {
            Icon(
                imageVector = leadingIcon ?: defaultIcon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(TouchTargetTokens.IconRegular),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = fgColor,
                modifier = Modifier.weight(1f),
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                TextButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Xxs),
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = TouchTargetTokens.MinInteractive,
                            minHeight = TouchTargetTokens.MinInteractive,
                        )
                        .heightIn(min = TouchTargetTokens.MinInteractive)
                        .minimumInteractiveComponentSize(),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fgColor,
                    )
                }
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = TouchTargetTokens.MinInteractive,
                            minHeight = TouchTargetTokens.MinInteractive,
                        )
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cis_ds_action_dismiss_banner),
                        tint = fgColor.copy(alpha = 0.8f),
                        modifier = Modifier.size(TouchTargetTokens.IconSm),
                    )
                }
            }
        }
    }
}

/**
 * 统一的圆角搜索输入框（内置搜索图标、一键清空按钮与键盘搜索触发，兼容毛玻璃半透明背景）。
 */
@Composable
fun XPeachSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val isLiquid = XPeachTheme.isLiquidGlass
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha
    val shape = RoundedCornerShape(if (isLiquid) XPeachTokens.Radius.LiquidWell else XPeachTokens.Radius.Control)
    val containerBg = if (isLiquid || hasBackdrop) {
        MaterialTheme.colorScheme.surface.copy(alpha = (glassAlpha * 0.82f).coerceIn(0.24f, 0.92f))
    } else {
        MaterialTheme.colorScheme.surface
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(TouchTargetTokens.IconRegular),
            )
        },
        trailingIcon = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs),
            ) {
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = TouchTargetTokens.MinInteractive,
                                minHeight = TouchTargetTokens.MinInteractive,
                            )
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cis_ds_action_clear_input),
                            modifier = Modifier.size(TouchTargetTokens.IconMd),
                        )
                    }
                }
                trailingAction?.invoke()
            }
        },
        singleLine = true,
        shape = shape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = containerBg,
            unfocusedContainerColor = containerBg,
        ),
        modifier = modifier.fillMaxWidth().xiaxiaChange(MotionSlot.INPUT, value),
    )
}

/**
 * 统一的设置项开关行（整行可点击切换，支持主标题、副标题与前置图标）。
 */
@Composable
fun XPeachSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val switchStateDesc = stringResource(
        if (checked) R.string.cis_ds_a11y_switch_on else R.string.cis_ds_a11y_switch_off
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(XPeachTokens.Radius.MD))
            .semantics(mergeDescendants = true) {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
                stateDescription = switchStateDesc
            }
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(vertical = SpacingTokens.Xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = SpacingTokens.Lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
        ) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(TouchTargetTokens.SwitchLeadingIconBox)
                        .clip(RoundedCornerShape(RadiusTokens.Md))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null, // decorative
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(TouchTargetTokens.IconRegular),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = XPeachTokens.Alpha.Disabled)
                    },
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (LocalXiaxia.current.effect(MotionSlot.SWITCH) != null) {
            XPeachSwitch(checked, null, Modifier.minimumInteractiveComponentSize().clearAndSetSemantics {}, enabled)
        } else if (XPeachTheme.isLiquidGlass) {
            LiquidGlassSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                interactive = false,
            )
        } else {
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clearAndSetSemantics {},
            )
        }
    }
}

/**
 * 统一的可点击服务入口行（支持前置圆角图标、主副标题、状态徽标与右向箭头）。
 */
@Composable
fun XPeachActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingAccentColor: Color = XPeachTheme.readablePrimary,
    badgeText: String? = null,
    badgeContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    badgeContentColor: Color = XPeachTheme.readablePrimary,
    showChevron: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(XPeachTokens.Radius.MD))
            .clickable(onClick = onClick)
            .padding(vertical = SpacingTokens.Xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = SpacingTokens.Regular),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
        ) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(XPeachTokens.Size.LeadingIconBox)
                        .clip(RoundedCornerShape(RadiusTokens.IconBox))
                        .background(leadingAccentColor.copy(alpha = if (XPeachTheme.isDark) 0.18f else 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null, // decorative
                        tint = leadingAccentColor,
                        modifier = Modifier.size(XPeachTokens.Size.LeadingIconGlyph),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        ) {
            if (!badgeText.isNullOrBlank()) {
                XPeachStatusBadge(
                    text = badgeText,
                    containerColor = badgeContainerColor,
                    contentColor = badgeContentColor,
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null, // decorative
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(TouchTargetTokens.IconRegular),
                )
            }
        }
    }
}

/**
 * 统一的空状态占位组件（保留兼容签名；新页面优先选用 [cn.edu.haut.campus.core.designsystem.components.CampusStateView]）。
 */
@Composable
fun XPeachEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onActionClick: (() -> Unit)? = null,
) {
    val resolvedAction = onAction ?: onActionClick
    XPeachWell(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SpacingTokens.Lg, horizontal = SpacingTokens.Md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(TouchTargetTokens.EmptyIconContainer)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null, // decorative
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(TouchTargetTokens.IconXl),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (!actionLabel.isNullOrBlank() && resolvedAction != null) {
                Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                FilledTonalButton(
                    onClick = resolvedAction,
                    shape = RoundedCornerShape(XPeachTokens.Radius.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.CompactButtonHorizontal,
                        vertical = SpacingTokens.CompactButtonVertical
                    ),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

/**
 * 统一的 Bento 双列紧凑磁贴组件，供「今日校园」、「学业中心」及「新手引导」复用。
 */
@Composable
fun XPeachBentoTile(
    title: String,
    badgeText: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accentColor: Color = XPeachTheme.readablePrimary,
    onClick: (() -> Unit)? = null,
) {
    val reducedMotion = XPeachTheme.reducedMotion
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed && onClick != null) {
            XPeachTokens.Motion.PressScaleCard
        } else {
            MotionTokens.ScaleRest
        },
        animationSpec = MotionTokens.specOrSnap(reducedMotion) { XPeachTokens.Motion.snappySpring() },
        label = "bentoTileScale",
    )

    XPeachCard(
        modifier = modifier
            .xiaxiaPress(interactionSource, MotionSlot.CARD)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            ),
        contentPadding = PaddingValues(horizontal = SpacingTokens.CardInnerHorizontal, vertical = SpacingTokens.Lg),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    modifier = Modifier.weight(1f),
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(TouchTargetTokens.IconMd),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (badgeText.isNotBlank()) {
                    XPeachStatusBadge(
                        text = badgeText,
                        containerColor = accentColor.copy(alpha = if (XPeachTheme.isDark) 0.20f else 0.12f),
                        contentColor = accentColor,
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
