package cn.edu.haut.campus.core.designsystem.components

import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.MotionSlot
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.LiquidGlassMaterial
import cn.edu.haut.campus.core.designsystem.LiquidGlassSpringPreset
import cn.edu.haut.campus.core.designsystem.R
import cn.edu.haut.campus.core.designsystem.liquidGlassEffect
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.FlutterM3Tokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun XPeachSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = SpacingTokens.Xxs)
                )
            }
        }
        if (trailing != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing
            )
        }
    }
}

@Composable
fun XPeachStatusDotText(
    text: String,
    modifier: Modifier = Modifier,
    dotColor: Color = XPeachTheme.readablePrimary,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val resolvedDot = XPeachTheme.readableAccent(dotColor)
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
    ) {
        Box(
            modifier = Modifier
                .size(TouchTargetTokens.StatusDotSize)
                .background(resolvedDot, CircleShape)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun XPeachTopBar(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    onSubtitleClick: (() -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val topBarBg = XPeachTheme.pageContainerBackground
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(topBarBg)
            .statusBarsPadding()
            .semantics { isTraversalGroup = true }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = FlutterM3Tokens.PageHorizontalPadding, vertical = SpacingTokens.Lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = SpacingTokens.Md)
            ) {
                if (navigationIcon != null) {
                    navigationIcon()
                    Spacer(modifier = Modifier.width(SpacingTokens.Regular))
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .semantics { heading() }
                        )
                        if (!badgeText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(SpacingTokens.Md))
                            XPeachStatusDotText(text = badgeText)
                        }
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.padding(top = SpacingTokens.Hairline))
                        if (onSubtitleClick != null) {
                            Text(
                                text = "$subtitle ▾",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = XPeachTheme.readablePrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(RadiusTokens.Xs))
                                    .clickable(role = Role.Button, onClick = onSubtitleClick)
                                    .padding(vertical = SpacingTokens.Xxs)
                            )
                        } else {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
    }
}

@Composable
fun XPeachIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = XPeachTheme.isDark
    val iconTint = if (isDark) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    XPeachIconButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(TouchTargetTokens.IconRegular)
        )
    }
}

@Composable
fun XPeachIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha
    val reducedMotion = XPeachTheme.reducedMotion

    val baseBg = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
    val bgColor = if (isLiquid || hasBackdrop) {
        baseBg.copy(alpha = (glassAlpha * 0.85f).coerceIn(0.22f, 0.94f))
    } else {
        baseBg
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) 1f else 0f,
        animationSpec = MotionTokens.specOrSnap(reducedMotion) {
            if (isPressed) LiquidGlassSpringPreset.PRESS.toSpringSpec()
            else LiquidGlassSpringPreset.RELEASE.toSpringSpec()
        },
        label = "iconBtnPressProgress"
    )
    val scale by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) {
            if (isLiquid) MotionTokens.PressScaleIconLiquid else MotionTokens.PressScaleIcon
        } else {
            MotionTokens.ScaleRest
        },
        animationSpec = MotionTokens.specOrSnap(reducedMotion) {
            if (isLiquid) {
                if (isPressed) LiquidGlassSpringPreset.PRESS.toSpringSpec()
                else LiquidGlassSpringPreset.RELEASE.toSpringSpec()
            } else {
                MotionTokens.springOrSnap(
                    reducedMotion = false,
                    dampingRatio = MotionTokens.IconPressDamping,
                    stiffness = MotionTokens.IconPressStiffness
                )
            }
        },
        label = "iconBtnCustomScale"
    )
    val shape = if (isLiquid) CircleShape else RoundedCornerShape(FlutterM3Tokens.IconButtonCornerRadius)
    val borderMod = if (isLiquid) {
        Modifier
    } else {
        val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.42f else 0.35f)
        Modifier.border(BorderTokens.Hairline, borderColor, shape)
    }

    Box(
        modifier = modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinInteractive,
                minHeight = TouchTargetTokens.MinInteractive
            )
            .minimumInteractiveComponentSize()
            .semantics(mergeDescendants = true) {}
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(FlutterM3Tokens.IconButtonSize)
                .xiaxiaPress(interactionSource)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .then(
                    if (isLiquid) {
                        Modifier.liquidGlassEffect(
                            enabled = true,
                            isDark = isDark,
                            cornerRadius = RadiusTokens.Pill,
                            baseColor = bgColor,
                            material = LiquidGlassMaterial.CLEAR,
                            nested = true,
                            refractionDp = 16f,
                            pressProgress = pressProgress
                        )
                    } else {
                        Modifier.background(bgColor)
                    }
                )
                .then(borderMod),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
fun XPeachFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    compact: Boolean = false
) {
    val isDark = XPeachTheme.isDark
    val reducedMotion = XPeachTheme.reducedMotion
    val selectedFg = XPeachTheme.readablePrimary
    val unselectedFg = if (isDark) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val fg by animateColorAsState(
        targetValue = if (selected) selectedFg else unselectedFg,
        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion),
        label = "pillIconFg"
    )
    if (leadingIcon != null) {
        XPeachFilterPill(
            label = label,
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            compact = compact,
            leadingIcon = {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(TouchTargetTokens.IconXs)
                )
            }
        )
    } else {
        XPeachFilterPillInternal(
            label = label,
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            compact = compact,
            leadingIcon = null
        )
    }
}

@Composable
fun XPeachFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    leadingIcon: @Composable () -> Unit
) {
    XPeachFilterPillInternal(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        compact = compact,
        leadingIcon = leadingIcon
    )
}

@Composable
private fun XPeachFilterPillInternal(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha
    val reducedMotion = XPeachTheme.reducedMotion

    val unselectedBg = if (isLiquid || hasBackdrop) {
        val base = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
        base.copy(alpha = (glassAlpha * 0.76f).coerceIn(0.20f, 0.88f))
    } else if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)
    }
    val selectedBg = if (isDark) {
        XPeachTheme.readablePrimary.copy(alpha = if (isLiquid) 0.26f else 0.20f)
    } else if (isLiquid || hasBackdrop) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = (glassAlpha * 0.92f).coerceIn(0.32f, 0.95f))
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val selectedFg = XPeachTheme.readablePrimary
    val unselectedFg = if (isDark) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bg by animateColorAsState(
        targetValue = if (selected) selectedBg else unselectedBg,
        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion),
        label = "pillBgCustom"
    )
    val border by animateColorAsState(
        targetValue = when {
            selected -> XPeachTheme.readablePrimary.copy(alpha = if (isDark) 0.55f else 0.42f)
            isLiquid -> if (isDark) ColorTokens.PureWhite.copy(alpha = 0.18f) else ColorTokens.PureWhite.copy(alpha = 0.68f)
            else -> Color.Transparent
        },
        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion),
        label = "pillBorderCustom"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) selectedFg else unselectedFg,
        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion),
        label = "pillFgCustom"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) 1f else 0f,
        animationSpec = MotionTokens.specOrSnap(reducedMotion) {
            if (isPressed) LiquidGlassSpringPreset.PRESS.toSpringSpec()
            else LiquidGlassSpringPreset.RELEASE.toSpringSpec()
        },
        label = "pillPressProgress"
    )
    val scale by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) {
            if (isLiquid) MotionTokens.PressScalePillLiquid else MotionTokens.PressScalePill
        } else {
            MotionTokens.ScaleRest
        },
        animationSpec = MotionTokens.specOrSnap(reducedMotion) {
            if (isLiquid) {
                if (isPressed) LiquidGlassSpringPreset.PRESS.toSpringSpec()
                else LiquidGlassSpringPreset.RELEASE.toSpringSpec()
            } else {
                MotionTokens.springOrSnap(
                    reducedMotion = false,
                    dampingRatio = MotionTokens.PillPressDamping,
                    stiffness = MotionTokens.PillPressStiffness
                )
            }
        },
        label = "pillCustomScale"
    )
    val pillShape = RoundedCornerShape(RadiusTokens.Pill)
    val pillStateDesc = stringResource(
        if (selected) R.string.cis_ds_a11y_selected else R.string.cis_ds_a11y_unselected
    )

    Row(
        modifier = modifier
            .xiaxiaPress(interactionSource)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .defaultMinSize(
                minHeight = if (compact) FlutterM3Tokens.CompactFilterPillMinHeight else FlutterM3Tokens.FilterPillMinHeight
            )
            .clip(pillShape)
            .then(
                if (isLiquid) {
                    Modifier.liquidGlassEffect(
                        enabled = true,
                        isDark = isDark,
                        cornerRadius = RadiusTokens.Pill,
                        baseColor = bg,
                        material = LiquidGlassMaterial.CLEAR,
                        accentTint = if (selected) selectedFg else null,
                        nested = true,
                        refractionDp = 16f,
                        pressProgress = pressProgress
                    )
                } else {
                    Modifier
                        .background(bg)
                        .then(
                            if (border != Color.Transparent) {
                                Modifier.border(BorderTokens.Subtle, border, pillShape)
                            } else {
                                Modifier
                            }
                        )
                }
            )
            .semantics(mergeDescendants = true) {
                this.selected = selected
                this.stateDescription = pillStateDesc
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(
                horizontal = if (compact) SpacingTokens.Regular else SpacingTokens.Lg,
                vertical = if (compact) SpacingTokens.Xs else SpacingTokens.Sm
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(modifier = Modifier.width(SpacingTokens.Xs))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun <T> XPeachSegmentedTabs(
    options: List<T>,
    selectedOption: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha
    val reducedMotion = XPeachTheme.reducedMotion
    val latestOptions by rememberUpdatedState(options)
    val latestOnSelect by rememberUpdatedState(onSelect)

    val trackBg = when {
        isLiquid || hasBackdrop -> {
            val base = if (isDark) ColorTokens.SegmentedTrackGlassDark else MaterialTheme.colorScheme.surfaceVariant
            base.copy(alpha = (glassAlpha * 0.76f).coerceIn(0.28f, 0.88f))
        }
        isDark -> ColorTokens.SegmentedTrackDark
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    }
    val selectedThumbBg = when {
        isLiquid || hasBackdrop -> {
            val base = if (isDark) MaterialTheme.colorScheme.surfaceContainerHighest else ColorTokens.PureWhite
            base.copy(alpha = (glassAlpha * 0.94f).coerceIn(0.45f, 0.96f))
        }
        isDark -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.surface
    }
    val outerRadius = if (isLiquid) RadiusTokens.Pill else FlutterM3Tokens.SegmentedContainerRadius
    val innerRadius = if (isLiquid) RadiusTokens.Pill else FlutterM3Tokens.SegmentedThumbRadius
    val containerShape = RoundedCornerShape(outerRadius)
    val thumbShape = RoundedCornerShape(innerRadius)
    val count = options.size.coerceAtLeast(1)
    val selectedIdx = options.indexOf(selectedOption).coerceIn(0, count - 1)

    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var isPressing by remember { mutableStateOf(false) }

    val targetFraction = dragFraction ?: selectedIdx.toFloat()
    val animatedIndex by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = MotionTokens.specOrSnap(reducedMotion) {
            if (isLiquid) {
                LiquidGlassSpringPreset.MORPH.toSpringSpec()
            } else {
                MotionTokens.springOrSnap(
                    reducedMotion = false,
                    dampingRatio = MotionTokens.SegmentedThumbDamping,
                    stiffness = MotionTokens.SegmentedThumbStiffness
                )
            }
        },
        label = "segSlidingThumbOffset"
    )
    val pressProgress by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressing && isLiquid) 1f else 0f,
        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.FastMs, reducedMotion),
        label = "segPressProgress"
    )

    val travelDelta = abs(targetFraction - animatedIndex)
    val thumbScaleX by animateFloatAsState(
        targetValue = if (!reducedMotion && isLiquid) {
            1f + (travelDelta * 0.24f).coerceAtMost(0.20f) + (if (isPressing) 0.045f else 0f)
        } else MotionTokens.ScaleRest,
        animationSpec = MotionTokens.springOrSnap(
            reducedMotion = reducedMotion,
            dampingRatio = MotionTokens.SegmentedScaleDamping,
            stiffness = MotionTokens.SegmentedScaleStiffness
        ),
        label = "segThumbScaleX"
    )
    val thumbScaleY by animateFloatAsState(
        targetValue = if (!reducedMotion && isLiquid) {
            1f - (travelDelta * 0.08f).coerceAtMost(0.08f) + (if (isPressing) 0.025f else 0f)
        } else MotionTokens.ScaleRest,
        animationSpec = MotionTokens.springOrSnap(
            reducedMotion = reducedMotion,
            dampingRatio = MotionTokens.SegmentedScaleDamping,
            stiffness = MotionTokens.SegmentedScaleStiffness
        ),
        label = "segThumbScaleY"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = FlutterM3Tokens.SegmentedControlMinHeight)
            .clip(containerShape)
            .then(
                if (isLiquid) {
                    Modifier.liquidGlassEffect(
                        enabled = true,
                        isDark = isDark,
                        cornerRadius = outerRadius,
                        baseColor = trackBg,
                        material = LiquidGlassMaterial.CLEAR,
                        nested = true,
                        refractionDp = 20f
                    )
                } else {
                    Modifier.background(trackBg)
                }
            )
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isPressing = true
                    val totalW = size.width.toFloat().coerceAtLeast(1f)
                    val slotW = totalW / count
                    var lastIdx = (down.position.x / slotW).toInt().coerceIn(0, count - 1)
                    var hasDragged = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        if (abs(change.position.x - down.position.x) > viewConfiguration.touchSlop * 0.45f) {
                            hasDragged = true
                        }
                        if (hasDragged) {
                            change.consume()
                            val rawFrac = ((change.position.x / slotW) - 0.5f).coerceIn(0f, (count - 1).toFloat())
                            dragFraction = rawFrac
                            val hovered = rawFrac.roundToInt().coerceIn(0, count - 1)
                            if (hovered != lastIdx) {
                                lastIdx = hovered
                                latestOptions.getOrNull(hovered)?.let { latestOnSelect(it) }
                            }
                        }
                    }
                    isPressing = false
                    if (hasDragged) {
                        val finalIdx = (dragFraction ?: selectedIdx.toFloat()).roundToInt().coerceIn(0, count - 1)
                        dragFraction = null
                        latestOptions.getOrNull(finalIdx)?.let { latestOnSelect(it) }
                    } else {
                        dragFraction = null
                        val tappedIdx = (down.position.x / slotW).toInt().coerceIn(0, count - 1)
                        latestOptions.getOrNull(tappedIdx)?.let { latestOnSelect(it) }
                    }
                }
            }
            .padding(SpacingTokens.Compact)
    ) {
        val slotWidth = maxWidth / count
        val thumbOffsetX = slotWidth * animatedIndex
        val innerMinHeight = FlutterM3Tokens.SegmentedControlMinHeight - (SpacingTokens.Compact * 2)
        val tabVerticalPadding = if (LocalDensity.current.fontScale > 1.15f) {
            SpacingTokens.Xs
        } else {
            SpacingTokens.None
        }

        val thumbBorderMod = if (isLiquid) {
            Modifier
        } else {
            val selectedThumbBorder = if (isDark) {
                XPeachTheme.readablePrimary.copy(alpha = 0.30f)
            } else {
                ColorTokens.ElevationShadowInk.copy(alpha = 0.04f)
            }
            Modifier.border(BorderTokens.Hairline, selectedThumbBorder, thumbShape)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = innerMinHeight)
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX)
                    .xiaxiaChange(MotionSlot.NAV, selectedIdx)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = thumbScaleX
                        scaleY = thumbScaleY
                    }
                    .then(
                        if (!isDark && !isLiquid) {
                            Modifier.shadow(
                                elevation = ElevationTokens.SegmentedThumb,
                                shape = thumbShape,
                                ambientColor = ColorTokens.ElevationShadowInk.copy(alpha = 0.12f),
                                spotColor = ColorTokens.ElevationShadowInk.copy(alpha = 0.16f)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(thumbShape)
                    .then(
                        if (isLiquid) {
                            Modifier.liquidGlassEffect(
                                enabled = true,
                                isDark = isDark,
                                cornerRadius = innerRadius,
                                baseColor = selectedThumbBg,
                                material = LiquidGlassMaterial.CLEAR,
                                accentTint = XPeachTheme.readablePrimary,
                                nested = true,
                                refractionDp = 20f,
                                pressProgress = pressProgress
                            )
                        } else {
                            Modifier.background(selectedThumbBg)
                        }
                    )
                    .then(thumbBorderMod)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = innerMinHeight)
                    .semantics { isTraversalGroup = true },
                verticalAlignment = Alignment.CenterVertically
            ) {
                val selectedDesc = stringResource(R.string.cis_ds_a11y_selected)
                val unselectedDesc = stringResource(R.string.cis_ds_a11y_unselected)
                options.forEachIndexed { idx, option ->
                    val isSelected = abs(animatedIndex - idx) < 0.5f
                    val optionLabel = labelProvider(option)
                    val tabFg by animateColorAsState(
                        targetValue = if (isSelected) {
                            if (isLiquid) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f)
                        },
                        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.FastMs, reducedMotion),
                        label = "segTabFg_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(
                                horizontal = if (options.size >= 4) SpacingTokens.Compact else SpacingTokens.Sm,
                                vertical = tabVerticalPadding
                            )
                            .semantics(mergeDescendants = true) {
                                this.role = Role.Tab
                                this.selected = isSelected
                                this.contentDescription = optionLabel
                                this.stateDescription = if (isSelected) selectedDesc else unselectedDesc
                                this.onClick(label = optionLabel) {
                                    latestOnSelect(option)
                                    true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = optionLabel,
                            style = if (options.size >= 3) {
                                MaterialTheme.typography.labelMedium
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = tabFg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun XPeachSegmentedTabs(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val indices = items.indices.toList()
    XPeachSegmentedTabs(
        options = indices,
        selectedOption = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        labelProvider = { idx -> items.getOrElse(idx) { "" } },
        onSelect = onSelect,
        modifier = modifier
    )
}

@Composable
fun XPeachStatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    borderColor: Color = Color.Transparent
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val resolvedContentColor = when (contentColor) {
        scheme.onPrimary,
        scheme.onSecondary,
        scheme.onTertiary,
        scheme.onError,
        scheme.onSurface,
        scheme.onSurfaceVariant,
        XPeachTheme.onSuccessContainer,
        XPeachTheme.onWarnContainer,
        XPeachTheme.onDangerContainer,
        ColorTokens.PureWhite -> contentColor
        scheme.primary -> XPeachTheme.readablePrimary
        else -> XPeachTheme.readableAccent(contentColor)
    }
    val resolvedContainerColor = when {
        isDark && containerColor == scheme.primaryContainer -> XPeachTheme.readablePrimary.copy(alpha = 0.18f)
        isDark && containerColor == scheme.secondaryContainer -> XPeachTheme.readableAccent(scheme.secondary).copy(alpha = 0.18f)
        isDark && containerColor == scheme.tertiaryContainer -> XPeachTheme.readableAccent(scheme.tertiary).copy(alpha = 0.18f)
        else -> containerColor
    }
    val effectiveBorderColor = when {
        borderColor != Color.Transparent -> borderColor
        isLiquid -> resolvedContentColor.copy(alpha = if (isDark) 0.34f else 0.26f)
        else -> Color.Transparent
    }
    val badgeShape = RoundedCornerShape(RadiusTokens.Pill)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = FlutterM3Tokens.BadgeMinHeight)
            .clip(badgeShape)
            .background(resolvedContainerColor)
            .then(
                if (effectiveBorderColor != Color.Transparent) {
                    Modifier.border(BorderTokens.Default, effectiveBorderColor, badgeShape)
                } else Modifier
            )
            .padding(horizontal = SpacingTokens.BadgeHorizontal, vertical = SpacingTokens.BadgeVertical),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = resolvedContentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
