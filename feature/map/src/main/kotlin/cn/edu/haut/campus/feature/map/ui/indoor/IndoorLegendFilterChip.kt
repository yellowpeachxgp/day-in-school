package cn.edu.haut.campus.feature.map.ui.indoor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.R as DesignSystemR
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.map.R

/**
 * 室内平面图房间类别筛选胶囊：
 * - 外层触控热区强制 >= 48dp × 48dp，内层胶囊紧凑居中且随 200% 字号自适应扩展；
 * - 内置中文 TalkBack `contentDescription` / `stateDescription` 与 `Role.Tab` 语义。
 */
@Composable
internal fun IndoorLegendFilterChip(
    label: String,
    dotColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isGlass = XPeachTheme.isLiquidGlass
    val isDark = XPeachTheme.isDark
    val containerColor = when {
        selected && isGlass -> XPeachTheme.readablePrimary.copy(alpha = if (isDark) 0.28f else 0.18f)
        selected && isDark -> XPeachTheme.readablePrimary.copy(alpha = 0.20f)
        selected -> MaterialTheme.colorScheme.primaryContainer
        isGlass -> XPeachTheme.glassChipColor
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }
    val borderColor = when {
        selected -> XPeachTheme.readablePrimary.copy(alpha = if (isGlass) 0.55f else 0.45f)
        isGlass -> XPeachTheme.glassBorderColor
        isDark -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        else -> Color.Transparent
    }
    val filterDesc = stringResource(R.string.cis_indoor_a11y_legend_filter, label)
    val stateDesc = stringResource(
        if (selected) DesignSystemR.string.cis_ds_a11y_selected else DesignSystemR.string.cis_ds_a11y_unselected
    )
    val pillShape = RoundedCornerShape(RadiusTokens.Pill)

    Box(
        modifier = modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinInteractive,
                minHeight = TouchTargetTokens.MinInteractive
            )
            .clip(pillShape)
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
                contentDescription = filterDesc
                stateDescription = stateDesc
            }
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        XPeachGlassSurface(
            shape = pillShape,
            containerColor = containerColor,
            borderColor = borderColor,
            borderWidth = if (borderColor == Color.Transparent) BorderTokens.None else BorderTokens.Fresh,
            shadowElevation = ElevationTokens.None
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = SpacingTokens.Regular,
                    vertical = SpacingTokens.Sm
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Box(
                    modifier = Modifier
                        .size(SizeTokens.IndicatorMd)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) {
                        XPeachTheme.readablePrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
