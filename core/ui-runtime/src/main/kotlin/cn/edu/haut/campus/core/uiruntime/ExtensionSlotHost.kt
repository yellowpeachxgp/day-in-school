package cn.edu.haut.campus.core.uiruntime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens

/** 宿主声明式命令回调；宿主只执行 open_url/open_host_route/show_data 三类静态语义。 */
fun interface DeclarativeCommandHandler {
    fun invoke(command: ResolvedDeclarativeCommand)
}

/** 仅用于预览。正式宿主必须传入实际绑定的路由，不能借此扩大当前槽位的权限。 */
val DEFAULT_EXTENSION_HOST_ROUTES = ExtensionSlotPolicies.all.values.flatMap { it.routes }.toSet()

/** 六个宿主槽位共用的渲染入口：数量上限、尺寸约束、停用/出错/无权限占位都在这里统一执行。 */
@Composable
fun ExtensionSlotHost(
    slotId: String,
    contributions: List<ExtensionUiContribution>,
    modifier: Modifier = Modifier,
    showEmptyState: Boolean = false,
    allowedHostRoutes: Set<String> = emptySet(),
    onCommand: DeclarativeCommandHandler = DeclarativeCommandHandler { }
) {
    val policy = ExtensionSlotPolicies.policyFor(slotId) ?: return
    val slotContributions = contributions.filter { it.slotId == slotId }
    if (slotContributions.isEmpty()) {
        if (showEmptyState) {
            SlotMessageCard(
                title = stringResource(R.string.ui_runtime_slot_empty_title),
                message = stringResource(R.string.ui_runtime_slot_empty_desc),
                modifier = modifier
            )
        }
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        slotContributions.take(policy.maxItems).forEach { contribution ->
            ExtensionContributionCard(
                contribution = contribution,
                policy = policy,
                allowedHostRoutes = allowedHostRoutes,
                onCommand = onCommand
            )
        }
        val overflow = slotContributions.size - policy.maxItems
        if (overflow > 0) {
            val overflowText = stringResource(R.string.ui_runtime_slot_overflow_notice, overflow)
            XPeachWell(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = overflowText
                    },
                containerColor = XPeachTheme.elevatedWellColor,
                borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder),
                contentPadding = PaddingValues(
                    horizontal = SpacingTokens.Lg,
                    vertical = SpacingTokens.Md
                )
            ) {
                Text(
                    text = overflowText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtensionContributionCard(
    contribution: ExtensionUiContribution,
    policy: ExtensionSlotPolicy,
    allowedHostRoutes: Set<String>,
    onCommand: DeclarativeCommandHandler
) {
    val stackHeader = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val cardTitle = contribution.card?.title ?: contribution.pluginName
    val statusLabel = statusLabelFor(contribution.status)
    val subtitle = stringResource(
        R.string.ui_runtime_slot_subtitle_format,
        contribution.pluginName,
        contribution.activeVersion
    )
    val cardA11y = stringResource(
        R.string.ui_runtime_slot_card_a11y,
        cardTitle,
        contribution.publisherId,
        contribution.activeVersion,
        statusLabel
    )
    val cardBorderColor = when (contribution.status) {
        ExtensionContributionStatus.ERROR -> MaterialTheme.colorScheme.error.copy(alpha = AlphaTokens.DefaultCardBorder)
        ExtensionContributionStatus.PERMISSION_DENIED -> XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.DefaultCardBorder)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
    }

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = policy.maxHeightDp.dp)
            .clipToBounds()
            .semantics {
                isTraversalGroup = true
                contentDescription = cardA11y
            },
        borderColor = cardBorderColor,
        contentPadding = PaddingValues(SpacingTokens.CardInnerHorizontal)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            if (stackHeader) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = cardTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        StatusPill(status = contribution.status, label = statusLabel)
                        ProvenanceBadge(
                            kind = ProvenanceBadgeKind.UNVERIFIED,
                            compact = true,
                            customLabel = stringResource(R.string.ui_runtime_third_party_badge),
                            detailHint = stringResource(
                                R.string.ui_runtime_third_party_badge_detail,
                                contribution.pluginId
                            )
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = cardTitle,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { heading() },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(status = contribution.status, label = statusLabel)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        ProvenanceBadge(
                            kind = ProvenanceBadgeKind.UNVERIFIED,
                            compact = true,
                            customLabel = stringResource(R.string.ui_runtime_third_party_badge),
                            detailHint = stringResource(
                                R.string.ui_runtime_third_party_badge_detail,
                                contribution.pluginId
                            ),
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        Text(
                            text = subtitle,
                            modifier = Modifier.align(Alignment.CenterVertically),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            when (contribution.status) {
                ExtensionContributionStatus.READY -> {
                    val card = contribution.card
                    if (card != null && card.slot == policy.slotId) {
                        FeatureUiCardContent(
                            card = card,
                            commands = contribution.commands,
                            grantedPermissions = contribution.grantedPermissions,
                            allowedOrigins = contribution.allowedOrigins,
                            allowedHostRoutes = allowedHostRoutes,
                            pluginId = contribution.pluginId,
                            maxNodes = policy.maxNodes,
                            onCommand = { onCommand.invoke(it) },
                            signedArtifactPaths = contribution.signedArtifactPaths,
                            showPluginProvenance = false
                        )
                    } else {
                        CampusStateView(
                            state = CampusViewState.Error(
                                title = stringResource(R.string.ui_runtime_slot_error_title),
                                description = stringResource(R.string.ui_runtime_slot_missing_card_desc),
                                retryable = false
                            ),
                            compact = true
                        )
                    }
                }
                ExtensionContributionStatus.DISABLED -> CampusStateView(
                    state = CampusViewState.Unsupported(
                        title = stringResource(R.string.ui_runtime_slot_disabled_title),
                        description = contribution.errorMessage
                            ?: stringResource(R.string.ui_runtime_slot_unavailable_desc)
                    ),
                    compact = true
                )
                ExtensionContributionStatus.ERROR -> CampusStateView(
                    state = CampusViewState.Error(
                        title = stringResource(R.string.ui_runtime_slot_error_title),
                        description = contribution.errorMessage
                            ?: stringResource(R.string.ui_runtime_slot_unavailable_desc),
                        retryable = false
                    ),
                    compact = true
                )
                ExtensionContributionStatus.PERMISSION_DENIED -> CampusStateView(
                    state = CampusViewState.NeedsPermission(
                        title = stringResource(R.string.ui_runtime_slot_permission_denied_title),
                        description = contribution.errorMessage
                            ?: stringResource(R.string.ui_runtime_slot_permission_denied_desc)
                    ),
                    compact = true
                )
            }
        }
    }
}

@Composable
private fun statusLabelFor(status: ExtensionContributionStatus): String = when (status) {
    ExtensionContributionStatus.READY -> stringResource(R.string.ui_runtime_slot_status_ready)
    ExtensionContributionStatus.DISABLED -> stringResource(R.string.ui_runtime_slot_status_disabled)
    ExtensionContributionStatus.ERROR -> stringResource(R.string.ui_runtime_slot_status_error)
    ExtensionContributionStatus.PERMISSION_DENIED -> stringResource(R.string.ui_runtime_slot_status_permission_denied)
}

@Composable
private fun StatusPill(status: ExtensionContributionStatus, label: String) {
    val containerColor = when (status) {
        ExtensionContributionStatus.READY -> XPeachTheme.successContainer
        ExtensionContributionStatus.DISABLED -> MaterialTheme.colorScheme.surfaceVariant
        ExtensionContributionStatus.ERROR -> XPeachTheme.dangerContainer
        ExtensionContributionStatus.PERMISSION_DENIED -> XPeachTheme.warnContainer
    }
    val contentColor = when (status) {
        ExtensionContributionStatus.READY -> XPeachTheme.onSuccessContainer
        ExtensionContributionStatus.DISABLED -> MaterialTheme.colorScheme.onSurfaceVariant
        ExtensionContributionStatus.ERROR -> XPeachTheme.onDangerContainer
        ExtensionContributionStatus.PERMISSION_DENIED -> XPeachTheme.onWarnContainer
    }
    Surface(
        modifier = Modifier.heightIn(min = TouchTargetTokens.BadgeMinHeight),
        shape = RoundedCornerShape(RadiusTokens.Pill),
        color = containerColor,
        border = BorderStroke(
            BorderTokens.Hairline,
            contentColor.copy(alpha = AlphaTokens.DividerLight)
        )
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(
                horizontal = SpacingTokens.Md,
                vertical = SpacingTokens.Xs
            ),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SlotMessageCard(title: String, message: String, modifier: Modifier = Modifier) {
    CampusStateView(
        state = CampusViewState.Empty(
            title = title,
            description = message
        ),
        modifier = modifier,
        compact = true
    )
}
