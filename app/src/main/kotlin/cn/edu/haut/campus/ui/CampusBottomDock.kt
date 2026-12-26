package cn.edu.haut.campus.ui

import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.MotionSlot
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.PrimaryBottomTab
import cn.edu.haut.campus.core.designsystem.LiquidGlassMaterial
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.liquidGlassEffect
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 宿主悬浮椭圆胶囊底栏：
 * - 支持按住左右连续滑动选框（Pan Scrubbing）、单击切换与 TalkBack 语义点击；
 * - 适配工大蓝 `#053968`、Liquid Glass、动态取色、自定义背景图与深浅模式；
 * - 使用自适应最小高度与 `>= 48dp` Tab 触控区，保障 `fontScale = 2.0f` 下 5 个 Tab 零裁切、零重叠；
 * - 遵守 [cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion]，开启减少动画时跳过弹性形变。
 */
@Composable
fun XPeachBottomDock(
    currentTab: PrimaryBottomTab,
    onSelectTab: (PrimaryBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = PrimaryBottomTab.entries
    val selectedIndex = tabs.indexOf(currentTab).coerceAtLeast(0)
    val haptic = LocalHapticFeedback.current
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val latestCurrentTab by rememberUpdatedState(currentTab)
    val reducedMotion = XPeachTheme.reducedMotion
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var isPressing by remember { mutableStateOf(false) }

    val targetFraction = dragFraction ?: selectedIndex.toFloat()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = MotionTokens.springOrSnap(
            reducedMotion = reducedMotion,
            dampingRatio = MotionTokens.CardPressDamping,
            stiffness = 400f
        ),
        label = "liquidOvalFraction"
    )

    val travelDelta = abs(targetFraction - animatedFraction)
    val pillScaleX by animateFloatAsState(
        targetValue = if (reducedMotion) {
            MotionTokens.ScaleRest
        } else {
            MotionTokens.ScaleRest + (travelDelta * 0.28f).coerceAtMost(0.24f) + (if (isPressing) 0.05f else 0f)
        },
        animationSpec = MotionTokens.springOrSnap(
            reducedMotion = reducedMotion,
            dampingRatio = MotionTokens.SegmentedScaleDamping,
            stiffness = MotionTokens.SegmentedScaleStiffness
        ),
        label = "pillScaleX"
    )
    val pillScaleY by animateFloatAsState(
        targetValue = if (reducedMotion) {
            MotionTokens.ScaleRest
        } else {
            MotionTokens.ScaleRest - (travelDelta * 0.09f).coerceAtMost(0.09f) + (if (isPressing) 0.03f else 0f)
        },
        animationSpec = MotionTokens.springOrSnap(
            reducedMotion = reducedMotion,
            dampingRatio = MotionTokens.SegmentedScaleDamping,
            stiffness = MotionTokens.SegmentedScaleStiffness
        ),
        label = "pillScaleY"
    )

    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha

    val dockSurfaceColor = when {
        isLiquid -> {
            val base = if (isDark) ColorTokens.LiquidGlassDarkFloor else ColorTokens.LiquidDialogBaseLight
            base.copy(alpha = (glassAlpha * 0.88f).coerceIn(0.48f, 0.90f))
        }
        hasBackdrop -> {
            val base = if (isDark) ColorTokens.LiquidGlassDarkFloor else ColorTokens.LiquidDialogBaseLight
            base.copy(alpha = glassAlpha.coerceIn(AlphaTokens.HudSurfaceMinAlpha, AlphaTokens.HudSurfaceMaxAlpha))
        }
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
    }
    val dockBorderStroke = if (isLiquid || hasBackdrop) {
        BorderStroke(width = BorderTokens.Cream, brush = XPeachTheme.specularRimBrush(intensity = 0.95f))
    } else {
        BorderStroke(
            width = BorderTokens.Subtle,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.48f else 0.42f)
        )
    }
    val dockHorizontalPadding = if (isLargeFont) SpacingTokens.Lg else SpacingTokens.PageHorizontal

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = dockHorizontalPadding, vertical = SpacingTokens.Regular),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = TouchTargetTokens.StateCardMaxWidth)
                .fillMaxWidth()
                .heightIn(min = SizeTokens.Size64)
                .then(
                    if (!isLiquid && !hasBackdrop) {
                        Modifier.graphicsLayer {
                            shadowElevation = ElevationTokens.Level5.toPx()
                            shape = CircleShape
                            clip = false
                        }
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape)
                .liquidGlassEffect(
                    enabled = isLiquid,
                    isDark = isDark,
                    cornerRadius = RadiusTokens.Pill,
                    baseColor = dockSurfaceColor,
                    material = LiquidGlassMaterial.REGULAR,
                    nested = false,
                    refractionDp = 24f
                ),
            shape = CircleShape,
            color = if (isLiquid) Color.Transparent else dockSurfaceColor,
            tonalElevation = ElevationTokens.None,
            shadowElevation = ElevationTokens.None,
            border = if (isLiquid) null else dockBorderStroke
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SpacingTokens.Xs)
                    .pointerInput(tabs.size) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            isPressing = true
                            val totalWidthPx = size.width.toFloat().coerceAtLeast(1f)
                            val slotWidthPx = totalWidthPx / tabs.size

                            var lastTriggeredIndex = (down.position.x / slotWidthPx)
                                .toInt()
                                .coerceIn(0, tabs.lastIndex)
                            var hasDragged = false
                            var completedAsTap = false

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) {
                                        if (!hasDragged && change.changedToUp()) {
                                            completedAsTap = true
                                        }
                                        change.consume()
                                        break
                                    }
                                    val moveDx = abs(change.position.x - down.position.x)
                                    if (moveDx > viewConfiguration.touchSlop * 0.45f) {
                                        hasDragged = true
                                    }
                                    if (hasDragged) {
                                        change.consume()
                                        val rawFraction = ((change.position.x / slotWidthPx) - 0.5f)
                                            .coerceIn(0f, (tabs.size - 1).toFloat())
                                        dragFraction = rawFraction
                                        val hoveredIndex = rawFraction.roundToInt().coerceIn(0, tabs.lastIndex)
                                        if (hoveredIndex != lastTriggeredIndex) {
                                            lastTriggeredIndex = hoveredIndex
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnSelectTab(tabs[hoveredIndex])
                                        }
                                    }
                                }

                                if (hasDragged) {
                                    val finalIndex = (dragFraction ?: selectedIndex.toFloat())
                                        .roundToInt()
                                        .coerceIn(0, tabs.lastIndex)
                                    if (tabs[finalIndex] != latestCurrentTab) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnSelectTab(tabs[finalIndex])
                                    }
                                } else if (completedAsTap) {
                                    val tappedIndex = (down.position.x / slotWidthPx)
                                        .toInt()
                                        .coerceIn(0, tabs.lastIndex)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestOnSelectTab(tabs[tappedIndex])
                                }
                            } finally {
                                isPressing = false
                                dragFraction = null
                            }
                        }
                    }
            ) {
                val tabWidth = maxWidth / tabs.size
                val indicatorOffset = tabWidth * animatedFraction

                val pillBaseColor = when {
                    isLiquid -> {
                        if (isDark) {
                            ColorTokens.CardLight.copy(alpha = 0.14f)
                        } else {
                            ColorTokens.CardLight.copy(alpha = (glassAlpha * 0.72f).coerceIn(0.38f, 0.76f))
                        }
                    }
                    isDark -> XPeachTheme.readablePrimary.copy(alpha = 0.18f)
                    else -> MaterialTheme.colorScheme.primaryContainer.copy(
                        alpha = if (hasBackdrop) (glassAlpha * 0.78f).coerceIn(0.45f, 0.84f) else 0.76f
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                ) {
                    // 动态液态椭圆选中框（CLEAR 级内嵌材质，避免与外层 REGULAR 双重叠加）
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .xiaxiaChange(MotionSlot.NAV, selectedIndex)
                            .width(tabWidth)
                            .fillMaxHeight()
                            .graphicsLayer {
                                scaleX = pillScaleX
                                scaleY = pillScaleY
                            }
                            .clip(CircleShape)
                            .then(
                                if (isLiquid) {
                                    Modifier.liquidGlassEffect(
                                        enabled = true,
                                        isDark = isDark,
                                        cornerRadius = RadiusTokens.Pill,
                                        baseColor = pillBaseColor,
                                        material = LiquidGlassMaterial.CLEAR,
                                        accentTint = null,
                                        nested = true,
                                        refractionDp = 16f,
                                        pressProgress = if (!reducedMotion && isPressing) 1f else 0f
                                    )
                                } else {
                                    Modifier
                                        .background(pillBaseColor)
                                        .border(
                                            width = BorderTokens.Subtle,
                                            color = if (isDark) {
                                                XPeachTheme.readablePrimary.copy(alpha = 0.28f)
                                            } else {
                                                XPeachTheme.readablePrimary.copy(alpha = 0.18f)
                                            },
                                            shape = CircleShape
                                        )
                                }
                            )
                    )

                    // 5 个主导航 Tab（今天 / 课表 / 学业 / 校园 / 我的）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                selectableGroup()
                                isTraversalGroup = true
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabs.forEachIndexed { index, tab ->
                            val distance = abs(animatedFraction - index)
                            val visuallySelected = distance < 0.5f
                            val isCurrentTab = tab == currentTab
                            val contentColor by animateColorAsState(
                                targetValue = if (visuallySelected) {
                                    XPeachTheme.readablePrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = MotionTokens.springOrSnap(
                                    reducedMotion = reducedMotion,
                                    stiffness = 500f
                                ),
                                label = "tabColor"
                            )
                            val itemScale by animateFloatAsState(
                                targetValue = if (reducedMotion || isLargeFont) {
                                    MotionTokens.ScaleRest
                                } else if (visuallySelected) {
                                    1.06f
                                } else {
                                    0.95f
                                },
                                animationSpec = MotionTokens.springOrSnap(
                                    reducedMotion = reducedMotion,
                                    dampingRatio = MotionTokens.IconPressDamping,
                                    stiffness = 420f
                                ),
                                label = "tabScale"
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(
                                        minWidth = TouchTargetTokens.MinInteractive,
                                        minHeight = SizeTokens.Size56
                                    )
                                    .testTag(tab.dockTestTag)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Tab
                                        selected = isCurrentTab
                                        onClick {
                                            latestOnSelectTab(tab)
                                            true
                                        }
                                    }
                                    .padding(
                                        horizontal = SpacingTokens.Xxs,
                                        vertical = SpacingTokens.Sm
                                    )
                                    .graphicsLayer {
                                        scaleX = itemScale
                                        scaleY = itemScale
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(SizeTokens.IconLg)
                                )
                                Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (visuallySelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = contentColor,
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
    }
}
