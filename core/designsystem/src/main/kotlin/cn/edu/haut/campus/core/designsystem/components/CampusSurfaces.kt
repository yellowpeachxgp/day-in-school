package cn.edu.haut.campus.core.designsystem.components

import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.MotionSlot
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.XiaxiaSkin
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.designsystem.LiquidGlassMaterial
import cn.edu.haut.campus.core.designsystem.LiquidGlassOptics
import cn.edu.haut.campus.core.designsystem.LiquidGlassSpringPreset
import cn.edu.haut.campus.core.designsystem.liquidGlassEffect
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.FlutterM3Tokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens

@Composable
fun XPeachCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder),
    cornerRadius: Dp = FlutterM3Tokens.CardCornerRadius,
    contentPadding: PaddingValues = PaddingValues(FlutterM3Tokens.CardPadding),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val skin = LocalXiaxia.current.skin
    val scheme = MaterialTheme.colorScheme
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val isFreshBreeze = XPeachTheme.isFreshBreeze
    val isCreamPastel = XPeachTheme.isCreamPastel
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha
    val reducedMotion = XPeachTheme.reducedMotion

    val baseContainerColor = when (containerColor) {
        scheme.primaryContainer -> XPeachTheme.primaryAccentCardColor
        scheme.secondaryContainer -> XPeachTheme.secondaryAccentCardColor
        scheme.tertiaryContainer -> XPeachTheme.tertiaryAccentCardColor
        scheme.errorContainer -> XPeachTheme.errorAccentCardColor
        else -> containerColor
    }
    val resolvedContainerColor = if ((isLiquid || hasBackdrop) && baseContainerColor.alpha > 0.90f) {
        baseContainerColor.copy(alpha = glassAlpha.coerceIn(0.18f, 0.98f))
    } else {
        baseContainerColor
    }

    val defaultBorder = scheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
    val customAccentBorder = if (borderColor != defaultBorder && borderColor != Color.Transparent) {
        borderColor
    } else {
        when (containerColor) {
            scheme.primaryContainer -> scheme.primary
            scheme.secondaryContainer -> scheme.secondary
            scheme.tertiaryContainer -> scheme.tertiary
            scheme.errorContainer -> scheme.error
            else -> null
        }
    }

    val resolvedBorderStroke: BorderStroke? = when {
        isLiquid -> {
            BorderStroke(
                width = BorderTokens.LiquidCardRim,
                brush = XPeachTheme.specularRimBrush(
                    accentTint = customAccentBorder,
                    intensity = if (customAccentBorder != null) 1.18f else 1.0f
                )
            )
        }
        borderColor == Color.Transparent -> null
        skin != XiaxiaSkin.BASE && borderColor == defaultBorder ->
            BorderStroke(skin.finish.edge.dp, customAccentBorder ?: scheme.outlineVariant)
        isFreshBreeze && borderColor == defaultBorder -> {
            val freshBorder = if (isDark) {
                (customAccentBorder ?: scheme.primary).copy(alpha = 0.26f)
            } else {
                (customAccentBorder ?: scheme.primary).copy(alpha = 0.18f)
            }
            BorderStroke(BorderTokens.Fresh, freshBorder)
        }
        isCreamPastel && borderColor == defaultBorder -> {
            val creamBorder = if (isDark) {
                scheme.outlineVariant.copy(alpha = 0.38f)
            } else {
                lerp(ColorTokens.CreamCardBorderBaseLight, customAccentBorder ?: scheme.primary, 0.22f).copy(alpha = 0.65f)
            }
            BorderStroke(BorderTokens.Cream, creamBorder)
        }
        borderColor == defaultBorder -> {
            val m3Border = if (isDark) {
                customAccentBorder?.copy(alpha = 0.30f) ?: scheme.outlineVariant.copy(alpha = 0.36f)
            } else {
                scheme.outlineVariant.copy(alpha = 0.30f)
            }
            BorderStroke(BorderTokens.Hairline, m3Border)
        }
        else -> BorderStroke(BorderTokens.Default, borderColor)
    }

    val targetCornerRadius by animateDpAsState(
        targetValue = when {
            cornerRadius != FlutterM3Tokens.CardCornerRadius -> cornerRadius
            skin != XiaxiaSkin.BASE -> skin.finish.radius.dp
            isCreamPastel -> RadiusTokens.CreamPastelCard
            isFreshBreeze -> RadiusTokens.FreshBreezeCard
            isLiquid -> FlutterM3Tokens.LiquidCardCornerRadius
            else -> cornerRadius
        },
        animationSpec = MotionTokens.springOrSnap(
            reducedMotion = reducedMotion,
            dampingRatio = MotionTokens.CardCornerDamping,
            stiffness = MotionTokens.CardCornerStiffness
        ),
        label = "cardCornerRadius"
    )

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressProgress by animateFloatAsState(
        targetValue = if (!reducedMotion && onClick != null && isPressed) 1f else 0f,
        animationSpec = MotionTokens.specOrSnap(reducedMotion) {
            if (isPressed) LiquidGlassSpringPreset.PRESS.toSpringSpec()
            else LiquidGlassSpringPreset.RELEASE.toSpringSpec()
        },
        label = "cardPressProgress"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (!reducedMotion && onClick != null && isPressed) {
            if (isLiquid) MotionTokens.PressScaleCardLiquid else MotionTokens.PressScaleCardM3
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
                    dampingRatio = MotionTokens.CardPressDamping,
                    stiffness = MotionTokens.CardPressStiffness
                )
            }
        },
        label = "cardPressScale"
    )
    val shape = RoundedCornerShape(targetCornerRadius)
    Surface(
        modifier = modifier
            .then(if (onClick == null) Modifier else Modifier.xiaxiaPress(interactionSource, MotionSlot.CARD))
            .finishCard(skin, targetCornerRadius)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .liquidGlassEffect(
                enabled = isLiquid,
                isDark = isDark,
                cornerRadius = targetCornerRadius,
                baseColor = resolvedContainerColor,
                material = LiquidGlassMaterial.REGULAR,
                accentTint = customAccentBorder,
                nested = false,
                pressProgress = pressProgress
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = if (isLiquid) Color.Transparent else resolvedContainerColor,
        contentColor = scheme.onSurface,
        tonalElevation = ElevationTokens.Card,
        shadowElevation = ElevationTokens.Card,
        border = if (isLiquid) null else resolvedBorderStroke
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun XPeachWell(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FlutterM3Tokens.WellCornerRadius,
    borderColor: Color = Color.Transparent,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentPadding: PaddingValues = PaddingValues(FlutterM3Tokens.WellPadding),
    content: @Composable ColumnScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val isSoftFresh = XPeachTheme.isSoftFreshStyle
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha

    val resolvedWellColor = if ((isLiquid || hasBackdrop) && containerColor.alpha > 0.90f) {
        containerColor.copy(alpha = (glassAlpha * 0.85f).coerceIn(0.15f, 0.94f))
    } else {
        containerColor
    }
    val effectiveRadius = when {
        cornerRadius != FlutterM3Tokens.WellCornerRadius -> cornerRadius
        isSoftFresh -> RadiusTokens.SoftFreshWell
        isLiquid -> LiquidGlassOptics.concentricRadius(
            FlutterM3Tokens.LiquidCardCornerRadius,
            SpacingTokens.LiquidInsetOffset
        )
        else -> cornerRadius
    }
    val resolvedBorder: BorderStroke? = when {
        isLiquid -> null
        borderColor != Color.Transparent -> BorderStroke(BorderTokens.Hairline, borderColor)
        else -> null
    }
    val shape = RoundedCornerShape(effectiveRadius)

    Surface(
        modifier = modifier
            .clip(shape)
            .liquidGlassEffect(
                enabled = isLiquid,
                isDark = isDark,
                cornerRadius = effectiveRadius,
                baseColor = resolvedWellColor,
                material = LiquidGlassMaterial.CLEAR,
                accentTint = borderColor.takeIf { it != Color.Transparent },
                nested = true
            ),
        shape = shape,
        color = if (isLiquid) Color.Transparent else resolvedWellColor,
        contentColor = scheme.onSurface,
        tonalElevation = ElevationTokens.Well,
        shadowElevation = ElevationTokens.Well,
        border = resolvedBorder
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * 统一的双设计语言悬浮表面组件 (`XPeachGlassSurface`)。
 */
@Composable
fun XPeachGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(RadiusTokens.Card),
    containerColor: Color = XPeachTheme.hudSurfaceColor,
    accentTint: Color? = null,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = BorderTokens.Default,
    shadowElevation: Dp = ElevationTokens.HudSurface,
    contentPadding: PaddingValues = PaddingValues(SpacingTokens.None),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha
    val resolvedColor = if ((isLiquid || hasBackdrop) && containerColor.alpha > 0.92f) {
        containerColor.copy(alpha = glassAlpha.coerceIn(0.35f, 0.94f))
    } else {
        containerColor
    }
    val effectiveTint = accentTint ?: borderColor.takeIf { it != Color.Unspecified && it != Color.Transparent }
    val borderStroke: BorderStroke? = when {
        borderWidth <= BorderTokens.None -> null
        isLiquid -> null
        borderColor != Color.Unspecified && borderColor != Color.Transparent -> BorderStroke(borderWidth, borderColor)
        else -> BorderStroke(
            borderWidth,
            effectiveTint ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.55f)
        )
    }
    Surface(
        modifier = modifier
            .clip(shape)
            .liquidGlassEffect(
                enabled = isLiquid,
                isDark = isDark,
                cornerRadius = RadiusTokens.GlassSurface,
                baseColor = resolvedColor,
                material = LiquidGlassMaterial.REGULAR,
                accentTint = effectiveTint,
                nested = false
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = if (isLiquid) Color.Transparent else resolvedColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = ElevationTokens.None,
        shadowElevation = if (isLiquid) ElevationTokens.None else shadowElevation,
        border = borderStroke
    ) {
        Box(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

/**
 * 统一的双设计语言模态弹窗组件 (`XPeachAlertDialog`)。
 */
@Composable
fun XPeachAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape? = null,
    containerColor: Color = Color.Unspecified,
    iconContentColor: Color = MaterialTheme.colorScheme.secondary,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    textContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    tonalElevation: Dp = ElevationTokens.None,
    properties: DialogProperties = DialogProperties()
) {
    val isLiquid = XPeachTheme.isLiquidGlass
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val isDark = XPeachTheme.isDark
    val effectiveShape = shape ?: RoundedCornerShape(if (isLiquid) RadiusTokens.LiquidDialog else RadiusTokens.Dialog)
    val effectiveContainerColor = if (containerColor != Color.Unspecified) {
        containerColor
    } else {
        XPeachTheme.dialogSurfaceColor
    }

    if (isLiquid || hasBackdrop) {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = properties
        ) {
            Surface(
                modifier = modifier
                    .widthIn(min = TouchTargetTokens.DialogMinWidth, max = TouchTargetTokens.DialogMaxWidth)
                    .fillMaxWidth()
                    .clip(effectiveShape)
                    .liquidGlassEffect(
                        enabled = true,
                        isDark = isDark,
                        cornerRadius = RadiusTokens.LiquidDialog,
                        baseColor = effectiveContainerColor,
                        material = LiquidGlassMaterial.REGULAR,
                        nested = false
                    ),
                shape = effectiveShape,
                color = Color.Transparent,
                contentColor = titleContentColor,
                tonalElevation = ElevationTokens.None,
                shadowElevation = ElevationTokens.None,
                border = null
            ) {
                Column(
                    modifier = Modifier.padding(
                        start = SpacingTokens.DialogContent,
                        top = SpacingTokens.DialogContent,
                        end = SpacingTokens.DialogContent,
                        bottom = SpacingTokens.DialogBottom
                    )
                ) {
                    if (icon != null) {
                        CompositionLocalProvider(LocalContentColor provides iconContentColor) {
                            Box(
                                modifier = Modifier
                                    .padding(bottom = SpacingTokens.Lg)
                                    .align(Alignment.CenterHorizontally)
                            ) {
                                icon()
                            }
                        }
                    }
                    if (title != null) {
                        CompositionLocalProvider(LocalContentColor provides titleContentColor) {
                            ProvideTextStyle(MaterialTheme.typography.titleLarge) {
                                Box(
                                    modifier = Modifier
                                        .padding(bottom = if (text != null) SpacingTokens.Lg else SpacingTokens.Xl)
                                        .align(if (icon == null) Alignment.Start else Alignment.CenterHorizontally)
                                ) {
                                    title()
                                }
                            }
                        }
                    }
                    if (text != null) {
                        CompositionLocalProvider(LocalContentColor provides textContentColor) {
                            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                Box(
                                    modifier = Modifier
                                        .weight(weight = 1f, fill = false)
                                        .padding(bottom = SpacingTokens.DialogBottom)
                                        .align(Alignment.Start)
                                ) {
                                    text()
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (dismissButton != null) {
                            dismissButton()
                            Spacer(modifier = Modifier.width(SpacingTokens.Md))
                        }
                        confirmButton()
                    }
                }
            }
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = effectiveShape,
            containerColor = effectiveContainerColor,
            iconContentColor = iconContentColor,
            titleContentColor = titleContentColor,
            textContentColor = textContentColor,
            tonalElevation = tonalElevation,
            properties = properties
        )
    }
}

@Composable
fun XPeachInsetDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = SpacingTokens.None,
    verticalPadding: Dp = SpacingTokens.Md
) {
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val divColor = if (isLiquid) {
        if (isDark) {
            ColorTokens.PureWhite.copy(alpha = AlphaTokens.DividerLiquidDark)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DividerLiquidLight)
        }
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(
            alpha = if (isDark) AlphaTokens.DividerDark else AlphaTokens.DividerLight
        )
    }
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent, top = verticalPadding, bottom = verticalPadding),
        thickness = BorderTokens.Hairline,
        color = divColor
    )
}
