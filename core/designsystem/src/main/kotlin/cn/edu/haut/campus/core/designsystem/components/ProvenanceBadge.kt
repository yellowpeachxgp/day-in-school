package cn.edu.haut.campus.core.designsystem.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.R
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SemanticColorPair
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel

/**
 * `ProvenanceBadge` 的 UI 展示语义分类。
 *
 * 注意：该枚举仅用于设计系统徽章的视觉编码（颜色/图标/文案/无障碍语义），
 * 领域数据模型必须继续使用 `:core:model` 的 [DataProvenance]、[VerificationLevel] 与 [Staleness]。
 */
enum class ProvenanceBadgeKind(
    @StringRes val labelRes: Int,
    @StringRes val accessibilityDescriptionRes: Int,
    val icon: ImageVector
) {
    OFFICIAL(
        labelRes = R.string.cis_ds_provenance_official_label,
        accessibilityDescriptionRes = R.string.cis_ds_provenance_official_a11y,
        icon = Icons.Rounded.Verified
    ),
    DERIVED(
        labelRes = R.string.cis_ds_provenance_derived_label,
        accessibilityDescriptionRes = R.string.cis_ds_provenance_derived_a11y,
        icon = Icons.Rounded.Calculate
    ),
    ESTIMATED(
        labelRes = R.string.cis_ds_provenance_estimated_label,
        accessibilityDescriptionRes = R.string.cis_ds_provenance_estimated_a11y,
        icon = Icons.Rounded.Insights
    ),
    USER_REPORTED(
        labelRes = R.string.cis_ds_provenance_user_reported_label,
        accessibilityDescriptionRes = R.string.cis_ds_provenance_user_reported_a11y,
        icon = Icons.Rounded.Groups
    ),
    PREDICTED(
        labelRes = R.string.cis_ds_provenance_predicted_label,
        accessibilityDescriptionRes = R.string.cis_ds_provenance_predicted_a11y,
        icon = Icons.Rounded.AutoGraph
    ),
    SIMULATED(
        labelRes = R.string.cis_ds_provenance_simulated_label,
        accessibilityDescriptionRes = R.string.cis_ds_provenance_simulated_a11y,
        icon = Icons.Rounded.Science
    ),
    STALE(
        labelRes = R.string.cis_ds_provenance_stale_label,
        accessibilityDescriptionRes = R.string.cis_ds_provenance_stale_a11y,
        icon = Icons.Rounded.History
    ),
    UNVERIFIED(
        labelRes = R.string.cis_ds_provenance_unverified_label,
        accessibilityDescriptionRes = R.string.cis_ds_provenance_unverified_a11y,
        icon = Icons.Rounded.GppMaybe
    );

    fun colors(isDark: Boolean): SemanticColorPair = when (this) {
        OFFICIAL -> if (isDark) ColorTokens.Provenance.OfficialDark else ColorTokens.Provenance.OfficialLight
        DERIVED -> if (isDark) ColorTokens.Provenance.DerivedDark else ColorTokens.Provenance.DerivedLight
        ESTIMATED -> if (isDark) ColorTokens.Provenance.EstimatedDark else ColorTokens.Provenance.EstimatedLight
        USER_REPORTED -> if (isDark) ColorTokens.Provenance.UserReportedDark else ColorTokens.Provenance.UserReportedLight
        PREDICTED -> if (isDark) ColorTokens.Provenance.PredictedDark else ColorTokens.Provenance.PredictedLight
        SIMULATED -> if (isDark) ColorTokens.Provenance.SimulatedDark else ColorTokens.Provenance.SimulatedLight
        STALE -> if (isDark) ColorTokens.Provenance.StaleDark else ColorTokens.Provenance.StaleLight
        UNVERIFIED -> if (isDark) ColorTokens.Provenance.UnverifiedDark else ColorTokens.Provenance.UnverifiedLight
    }

    companion object {
        /**
         * 7 种主展示语义集合（对应 MASTER_PLAN §4.6 与 N-01 卡片）。
         */
        val coreSevenKinds: List<ProvenanceBadgeKind> = listOf(
            OFFICIAL,
            DERIVED,
            ESTIMATED,
            USER_REPORTED,
            PREDICTED,
            SIMULATED,
            STALE
        )

        fun fromWireOrNull(raw: String?): ProvenanceBadgeKind? {
            if (raw.isNullOrBlank()) return null
            val normalized = raw.trim().uppercase()
            return entries.firstOrNull { it.name == normalized }
        }
    }
}

/**
 * 将 `:core:model` 的 [VerificationLevel] 与 [Staleness] 保守映射为徽章展示语义。
 *
 * 严格遵守 D1 诚实原则：[VerificationLevel.UNVERIFIED] 永远映射为 [ProvenanceBadgeKind.UNVERIFIED]，
 * [VerificationLevel.MOCK_TESTED] 永远映射为 [ProvenanceBadgeKind.SIMULATED]，绝不冒充官方数据。
 */
fun VerificationLevel.toProvenanceBadgeKind(
    staleness: Staleness = Staleness.FRESH
): ProvenanceBadgeKind = when {
    this == VerificationLevel.UNVERIFIED -> ProvenanceBadgeKind.UNVERIFIED
    this == VerificationLevel.MOCK_TESTED -> ProvenanceBadgeKind.SIMULATED
    staleness == Staleness.STALE -> ProvenanceBadgeKind.STALE
    else -> ProvenanceBadgeKind.OFFICIAL
}

/**
 * 将 `:core:model` 的 [DataProvenance] 与 [Staleness] 映射为徽章展示语义。
 */
fun DataProvenance.toProvenanceBadgeKind(
    staleness: Staleness = Staleness.FRESH
): ProvenanceBadgeKind = trust.toProvenanceBadgeKind(staleness = staleness)

/**
 * 统一的数据来源与可信状态徽章。
 *
 * - 同时通过颜色、图标和中文标签三重编码区分全部来源语义（满足色弱友好与 WCAG AA 对比度）。
 * - 所有面向用户与 TalkBack 文案均来自 `strings.xml`，不依赖外部猜测。
 * - 当传入 [onClick] 时，自动包裹不少于 `48.dp` 的无障碍触控热区，并在语义描述中提示可点击查看依据。
 */
@Composable
fun ProvenanceBadge(
    kind: ProvenanceBadgeKind,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    customLabel: String? = null,
    detailHint: String? = null,
    onClick: (() -> Unit)? = null
) {
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val palette = kind.colors(isDark = isDark)

    val label = customLabel?.takeIf { it.isNotBlank() } ?: stringResource(kind.labelRes)
    val baseA11y = stringResource(kind.accessibilityDescriptionRes)
    val detailA11y = if (!detailHint.isNullOrBlank()) {
        stringResource(R.string.cis_ds_provenance_a11y_with_detail, baseA11y, detailHint)
    } else {
        baseA11y
    }
    val finalA11y = if (onClick != null) {
        stringResource(R.string.cis_ds_provenance_a11y_clickable_suffix, detailA11y)
    } else {
        detailA11y
    }

    val shape = RoundedCornerShape(RadiusTokens.Pill)
    val containerColor = if (isLiquid) {
        palette.container.copy(alpha = (XPeachTheme.glassCardAlpha * 0.92f).coerceIn(0.68f, 0.96f))
    } else {
        palette.container
    }
    val borderColor = if (isLiquid) {
        palette.border.copy(
            alpha = if (isDark) AlphaTokens.ProvenanceLiquidBorderDark else AlphaTokens.ProvenanceLiquidBorderLight
        )
    } else {
        palette.border
    }

    val badgeVisual: @Composable (Modifier) -> Unit = { visualModifier ->
        Row(
            modifier = visualModifier
                .defaultMinSize(
                    minHeight = if (compact) {
                        TouchTargetTokens.ProvenanceBadgeCompactMinHeight
                    } else {
                        TouchTargetTokens.ProvenanceBadgeMinHeight
                    }
                )
                .clip(shape)
                .background(containerColor)
                .border(BorderTokens.Subtle, borderColor, shape)
                .padding(
                    horizontal = if (compact) SpacingTokens.Md else SpacingTokens.Regular,
                    vertical = if (compact) SpacingTokens.Xxs else SpacingTokens.Xs
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) SpacingTokens.Xs else SpacingTokens.Sm)
        ) {
            Icon(
                imageVector = kind.icon,
                contentDescription = null,
                tint = palette.onContainer,
                modifier = Modifier.size(if (compact) TouchTargetTokens.IconXxs else TouchTargetTokens.IconXs)
            )
            Text(
                text = label,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.onContainer
            )
        }
    }

    if (onClick != null) {
        Box(
            modifier = modifier
                .defaultMinSize(
                    minWidth = TouchTargetTokens.MinTouchTarget,
                    minHeight = TouchTargetTokens.MinTouchTarget
                )
                .clip(shape)
                .semantics(mergeDescendants = true) {
                    contentDescription = finalA11y
                }
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            badgeVisual(Modifier)
        }
    } else {
        badgeVisual(
            modifier.semantics(mergeDescendants = true) {
                contentDescription = finalA11y
            }
        )
    }
}

/**
 * 直接消费 `:core:model` [DataProvenance] 与 [Staleness] 的便捷重载。
 */
@Composable
fun ProvenanceBadge(
    provenance: DataProvenance,
    modifier: Modifier = Modifier,
    staleness: Staleness = Staleness.FRESH,
    compact: Boolean = false,
    detailHint: String? = null,
    onClick: (() -> Unit)? = null
) {
    ProvenanceBadge(
        kind = provenance.toProvenanceBadgeKind(staleness = staleness),
        modifier = modifier,
        compact = compact,
        detailHint = detailHint ?: provenance.sourceSystem.takeIf { it.isNotBlank() },
        onClick = onClick
    )
}

/**
 * 直接消费 `:core:model` [VerificationLevel] 与 [Staleness] 的便捷重载。
 */
@Composable
fun ProvenanceBadge(
    verificationLevel: VerificationLevel,
    modifier: Modifier = Modifier,
    staleness: Staleness = Staleness.FRESH,
    compact: Boolean = false,
    detailHint: String? = null,
    onClick: (() -> Unit)? = null
) {
    ProvenanceBadge(
        kind = verificationLevel.toProvenanceBadgeKind(staleness = staleness),
        modifier = modifier,
        compact = compact,
        detailHint = detailHint,
        onClick = onClick
    )
}
