package cn.edu.haut.campus.core.designsystem.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.XiaxiaSkin
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens

/**
 * 统一主操作按钮：强制满足最小 48dp 无障碍触控区域，适配 200% 大字号不截断文案。
 */
@Composable
fun CampusPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    contentDescription: String? = null
) {
    val source = remember { MutableInteractionSource() }
    val skin = LocalXiaxia.current.skin
    val shape = RoundedCornerShape(when {
        skin != XiaxiaSkin.BASE -> skin.finish.radius.dp
        XPeachTheme.isLiquidGlass -> RadiusTokens.Pill
        else -> RadiusTokens.Control
    })
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        shape = shape,
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.ButtonHorizontal,
            vertical = SpacingTokens.ButtonVertical
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = modifier
            .xiaxiaPress(source)
            .defaultMinSize(
                minWidth = TouchTargetTokens.ActionButtonMinWidth,
                minHeight = TouchTargetTokens.ActionButtonMinHeight
            )
            .semantics {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            }
    ) {
        CampusButtonContent(label = label, leadingIcon = leadingIcon)
    }
}

/**
 * 统一柔和次级主操作按钮（Filled Tonal）：满足 >= 48dp 无障碍触控区域。
 */
@Composable
fun CampusTonalButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    contentDescription: String? = null
) {
    val source = remember { MutableInteractionSource() }
    val skin = LocalXiaxia.current.skin
    val shape = RoundedCornerShape(when {
        skin != XiaxiaSkin.BASE -> skin.finish.radius.dp
        XPeachTheme.isLiquidGlass -> RadiusTokens.Pill
        else -> RadiusTokens.Control
    })
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        shape = shape,
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.ButtonHorizontal,
            vertical = SpacingTokens.ButtonVertical
        ),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        modifier = modifier
            .xiaxiaPress(source)
            .defaultMinSize(
                minWidth = TouchTargetTokens.ActionButtonMinWidth,
                minHeight = TouchTargetTokens.ActionButtonMinHeight
            )
            .semantics {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            }
    ) {
        CampusButtonContent(label = label, leadingIcon = leadingIcon)
    }
}

/**
 * 统一描边次操作按钮：满足 >= 48dp 无障碍触控区域。
 */
@Composable
fun CampusOutlinedButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    contentDescription: String? = null
) {
    val source = remember { MutableInteractionSource() }
    val skin = LocalXiaxia.current.skin
    val shape = RoundedCornerShape(when {
        skin != XiaxiaSkin.BASE -> skin.finish.radius.dp
        XPeachTheme.isLiquidGlass -> RadiusTokens.Pill
        else -> RadiusTokens.Control
    })
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        shape = shape,
        border = BorderStroke(BorderTokens.Strong, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.ButtonHorizontal,
            vertical = SpacingTokens.ButtonVertical
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = XPeachTheme.readablePrimary
        ),
        modifier = modifier
            .xiaxiaPress(source)
            .defaultMinSize(
                minWidth = TouchTargetTokens.ActionButtonMinWidth,
                minHeight = TouchTargetTokens.ActionButtonMinHeight
            )
            .semantics {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            }
    ) {
        CampusButtonContent(label = label, leadingIcon = leadingIcon)
    }
}

/**
 * 统一文字操作按钮：满足 >= 48dp 无障碍触控区域。
 */
@Composable
fun CampusTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    contentDescription: String? = null
) {
    val source = remember { MutableInteractionSource() }
    val skin = LocalXiaxia.current.skin
    val shape = RoundedCornerShape(when {
        skin != XiaxiaSkin.BASE -> skin.finish.radius.dp
        XPeachTheme.isLiquidGlass -> RadiusTokens.Pill
        else -> RadiusTokens.Control
    })
    TextButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = source,
        shape = shape,
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.Lg,
            vertical = SpacingTokens.ButtonVertical
        ),
        colors = ButtonDefaults.textButtonColors(
            contentColor = XPeachTheme.readablePrimary
        ),
        modifier = modifier
            .xiaxiaPress(source)
            .defaultMinSize(
                minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                minHeight = TouchTargetTokens.ActionButtonMinHeight
            )
            .semantics {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
            }
    ) {
        CampusButtonContent(label = label, leadingIcon = leadingIcon)
    }
}

@Composable
private fun CampusButtonContent(
    label: String,
    leadingIcon: ImageVector?
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(TouchTargetTokens.IconRegular)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}
