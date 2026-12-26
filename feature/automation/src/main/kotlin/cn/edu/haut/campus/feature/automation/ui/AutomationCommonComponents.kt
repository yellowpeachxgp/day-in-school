package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.automation.R

/** 严格满足 >= 48dp 无障碍触控热区的顶部栏图标按钮。 */
@Composable
internal fun AutomationTopIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false
) {
    val isDark = XPeachTheme.isDark
    val containerColor = when {
        emphasized -> MaterialTheme.colorScheme.primaryContainer
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surface
    }
    val tint = if (emphasized) {
        XPeachTheme.readablePrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val shape = if (XPeachTheme.isLiquidGlass) CircleShape else RoundedCornerShape(RadiusTokens.IconButton)
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)

    IconButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(
            minWidth = TouchTargetTokens.MinInteractive,
            minHeight = TouchTargetTokens.MinInteractive
        )
    ) {
        Box(
            modifier = Modifier
                .size(SizeTokens.Size40)
                .clip(shape)
                .background(containerColor)
                .border(BorderTokens.Hairline, borderColor, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(TouchTargetTokens.IconLg)
            )
        }
    }
}

/** 支持 200% 字号折行与 >= 48dp 关闭按钮的反馈横幅。 */
@Composable
internal fun AutomationNoticeBanner(
    text: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (isError) XPeachTheme.dangerContainer else MaterialTheme.colorScheme.primaryContainer
    val contentColor = if (isError) XPeachTheme.onDangerContainer else XPeachTheme.readablePrimary
    val icon = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.Info
    val stackVertically = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    XPeachWell(
        modifier = modifier.fillMaxWidth(),
        containerColor = containerColor,
        borderColor = contentColor.copy(alpha = AlphaTokens.ContainerSoft),
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md)
    ) {
        if (stackVertically) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(TouchTargetTokens.IconRegular)
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = contentColor,
                        modifier = Modifier.weight(1f)
                    )
                }
                CampusTextButton(
                    label = stringResource(R.string.cis_automation_action_dismiss),
                    onClick = onDismiss
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(TouchTargetTokens.IconRegular)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    modifier = Modifier.weight(1f)
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_automation_action_dismiss),
                    onClick = onDismiss
                )
            }
        }
    }
}

/** 明确声明本地确定性边界（不调用 BYOK AI、陈旧数据不触发确定性结论）的说明卡片。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutomationSafetyGuardrailCard(modifier: Modifier = Modifier) {
    XPeachCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentPadding = PaddingValues(SpacingTokens.Lg)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Box(
                        modifier = Modifier
                            .size(SizeTokens.Size32)
                            .clip(RoundedCornerShape(RadiusTokens.Sm))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clearAndSetSemantics {},
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = XPeachTheme.readablePrimary,
                            modifier = Modifier.size(TouchTargetTokens.IconRegular)
                        )
                    }
                    Text(
                        text = stringResource(R.string.cis_automation_guardrail_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.DERIVED,
                    compact = true
                )
            }
            Text(
                text = stringResource(R.string.cis_automation_guardrail_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 触发器 → 条件 → 动作卡片流的可视化步骤标题头。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutomationStepHeader(
    stepBadge: String,
    title: String,
    subtitle: String,
    trailingBadge: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            XPeachStatusBadge(
                text = stepBadge,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = XPeachTheme.readablePrimary
            )
            if (!trailingBadge.isNullOrBlank()) {
                XPeachStatusBadge(
                    text = trailingBadge,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
