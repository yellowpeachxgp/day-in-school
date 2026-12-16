package cn.edu.haut.campus.core.uiruntime

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.packages.v2.PluginCommandDeclaration

/** 纯声明式卡片渲染器。输入必须来自已验签包或合成 fixture；这里没有任何反射、脚本或代码加载。 */
@Composable
fun FeatureUiCardContent(
    card: FeatureUiCardModel,
    commands: List<PluginCommandDeclaration>,
    grantedPermissions: Set<String>,
    allowedOrigins: Set<String>,
    allowedHostRoutes: Set<String>,
    pluginId: String,
    maxNodes: Int,
    onCommand: (ResolvedDeclarativeCommand) -> Unit,
    modifier: Modifier = Modifier,
    showPluginProvenance: Boolean = true,
    signedArtifactPaths: Set<String>? = null
) {
    val cardAccessibilityLabel = card.accessibilityLabel?.takeIf { it.isNotBlank() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                isTraversalGroup = true
                if (cardAccessibilityLabel != null) {
                    contentDescription = cardAccessibilityLabel
                }
            },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        if (showPluginProvenance) {
            ProvenanceBadge(
                kind = ProvenanceBadgeKind.UNVERIFIED,
                compact = true,
                customLabel = stringResource(R.string.ui_runtime_third_party_badge),
                detailHint = stringResource(R.string.ui_runtime_third_party_badge_detail, pluginId)
            )
        }
        card.nodes.take(maxNodes).forEach { node ->
            FeatureUiNodeContent(
                node = node,
                slotId = card.slot,
                signedArtifactPaths = signedArtifactPaths,
                pluginId = pluginId,
                commands = commands,
                grantedPermissions = grantedPermissions,
                allowedOrigins = allowedOrigins,
                allowedHostRoutes = allowedHostRoutes,
                onCommand = onCommand
            )
        }
        if (card.nodes.size > maxNodes) {
            Text(
                text = stringResource(R.string.ui_runtime_nodes_omitted, card.nodes.size - maxNodes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FeatureUiNodeContent(
    node: FeatureUiNode,
    slotId: String,
    signedArtifactPaths: Set<String>?,
    pluginId: String,
    commands: List<PluginCommandDeclaration>,
    grantedPermissions: Set<String>,
    allowedOrigins: Set<String>,
    allowedHostRoutes: Set<String>,
    onCommand: (ResolvedDeclarativeCommand) -> Unit
) {
    when (node) {
        is FeatureUiNode.TextNode -> TextNodeView(node = node)
        is FeatureUiNode.MetricNode -> MetricNodeView(node = node)
        is FeatureUiNode.KeyValueNode -> KeyValueNodeView(node = node)
        is FeatureUiNode.BadgeNode -> BadgeNodeView(node = node)
        is FeatureUiNode.ActionButtonNode -> ActionButtonNodeView(
            node = node,
            slotId = slotId,
            signedArtifactPaths = signedArtifactPaths,
            pluginId = pluginId,
            commands = commands,
            grantedPermissions = grantedPermissions,
            allowedOrigins = allowedOrigins,
            allowedHostRoutes = allowedHostRoutes,
            onCommand = onCommand
        )
        is FeatureUiNode.ListNode -> ListNodeView(node = node)
        is FeatureUiNode.EmptyStateNode -> CampusStateView(
            state = CampusViewState.Empty(
                title = node.label,
                description = node.value ?: stringResource(R.string.ui_runtime_empty_default)
            ),
            compact = true
        )
        is FeatureUiNode.ErrorStateNode -> CampusStateView(
            state = CampusViewState.Error(
                title = node.label,
                description = node.value ?: stringResource(R.string.ui_runtime_error_default),
                retryable = false
            ),
            compact = true
        )
        is FeatureUiNode.UnsupportedNode -> CampusStateView(
            state = CampusViewState.Error(
                title = stringResource(R.string.ui_runtime_unsupported_node_title),
                description = node.reason,
                retryable = false,
                errorCode = node.kind
            ),
            compact = true
        )
    }
}

@Composable
private fun TextNodeView(node: FeatureUiNode.TextNode) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
    ) {
        Text(
            text = node.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        node.value?.takeIf { it.isNotBlank() }?.let { value ->
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricNodeView(node: FeatureUiNode.MetricNode) {
    val displayValue = node.value.orEmpty().ifBlank { stringResource(R.string.ui_runtime_value_placeholder) }
    XPeachWell(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        containerColor = XPeachTheme.elevatedWellColor,
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder),
        contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
            Text(
                text = node.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = displayValue,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = XPeachTheme.readablePrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun KeyValueNodeView(node: FeatureUiNode.KeyValueNode) {
    val stackLayout = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val displayValue = node.value.orEmpty().ifBlank { stringResource(R.string.ui_runtime_value_placeholder) }
    if (stackLayout) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = node.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = displayValue,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {},
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = node.label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = displayValue,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BadgeNodeView(node: FeatureUiNode.BadgeNode) {
    val parsedKind = if (node.value.isNullOrBlank()) {
        ProvenanceBadgeKind.fromWireOrNull(node.label)
    } else {
        ProvenanceBadgeKind.fromWireOrNull(node.value)
    }
    if (parsedKind != null) {
        // D1 诚实红线：第三方插件节点绝不允许伪装为校方官方数据，也不得将不可信标签透传进官方提示。
        val downgradedFromOfficial = parsedKind == ProvenanceBadgeKind.OFFICIAL
        val safeKind = if (downgradedFromOfficial) {
            ProvenanceBadgeKind.UNVERIFIED
        } else {
            parsedKind
        }
        val detailHint = when {
            downgradedFromOfficial -> stringResource(R.string.ui_runtime_official_downgrade_detail)
            node.value.isNullOrBlank() -> null
            else -> node.label.takeIf {
                it.isNotBlank() &&
                    it != node.value &&
                    ProvenanceBadgeKind.fromWireOrNull(it) == null
            }
        }
        ProvenanceBadge(
            kind = safeKind,
            compact = true,
            detailHint = detailHint
        )
        return
    }
    val badgeText = node.value?.takeIf { it.isNotBlank() }?.let { value ->
        stringResource(R.string.ui_runtime_badge_pair_format, node.label, value)
    } ?: node.label
    Surface(
        modifier = Modifier.heightIn(min = TouchTargetTokens.BadgeMinHeight),
        shape = RoundedCornerShape(RadiusTokens.Pill),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(
            BorderTokens.Hairline,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
        )
    ) {
        Text(
            text = badgeText,
            modifier = Modifier.padding(
                horizontal = SpacingTokens.Regular,
                vertical = SpacingTokens.Xs
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ActionButtonNodeView(
    node: FeatureUiNode.ActionButtonNode,
    slotId: String,
    signedArtifactPaths: Set<String>?,
    pluginId: String,
    commands: List<PluginCommandDeclaration>,
    grantedPermissions: Set<String>,
    allowedOrigins: Set<String>,
    allowedHostRoutes: Set<String>,
    onCommand: (ResolvedDeclarativeCommand) -> Unit
) {
    val decision = ExtensionSlotSdk.resolve(
        slotId = slotId,
        signedArtifactPaths = signedArtifactPaths,
        pluginId = pluginId,
        commandName = node.command,
        declarations = commands,
        grantedPermissions = grantedPermissions,
        allowedOrigins = allowedOrigins,
        allowedHostRoutes = allowedHostRoutes
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        CampusPrimaryButton(
            label = node.label,
            onClick = {
                if (decision is DeclarativeCommandDecision.Allowed) onCommand(decision.command)
            },
            enabled = decision is DeclarativeCommandDecision.Allowed
        )
        node.value?.takeIf { it.isNotBlank() }?.let { subtitle ->
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (decision is DeclarativeCommandDecision.Blocked) {
            val blockedA11y = stringResource(R.string.ui_runtime_action_blocked_a11y, decision.message)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {
                        contentDescription = blockedA11y
                    },
                shape = RoundedCornerShape(RadiusTokens.Sm),
                color = XPeachTheme.dangerContainer
            ) {
                Text(
                    text = decision.message,
                    modifier = Modifier.padding(
                        horizontal = SpacingTokens.Md,
                        vertical = SpacingTokens.Xs
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = XPeachTheme.onDangerContainer
                )
            }
        }
    }
}

@Composable
private fun ListNodeView(node: FeatureUiNode.ListNode) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        Text(
            text = node.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        val rows = node.value.orEmpty()
            .lines()
            .flatMap { it.split('；', ';') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(6)
        if (rows.isEmpty()) {
            Text(
                text = stringResource(R.string.ui_runtime_list_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            rows.forEach { row ->
                Text(
                    text = stringResource(R.string.ui_runtime_list_item_format, row),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
