package cn.edu.haut.campus.feature.grades.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.grades.R
import cn.edu.haut.campus.feature.grades.state.TermMismatchBanner

/**
 * `#12` 学期不一致提示条独立组件（N-03 精修版）。
 *
 * - 顶部元数据区展示紧凑 [ProvenanceBadge]（历史/锁定学期提醒）与显式高对比状态点 [XPeachStatusDotText]；
 * - 保持整卡 >= 48dp 无障碍触控热区及 `grades_term_mismatch_banner` 语义兼容；
 * - 当传入 [onSyncTerm] 时，呈现「切换到本学期 / 同步该学期」主次操作按钮；
 * - 在 `fontScale >= 1.5f`（含 200% 字号）下自动纵向折行与全宽堆叠，无溢出截断。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GradesTermMismatchBanner(
    banner: TermMismatchBanner,
    onSwitchToNaturalTerm: () -> Unit,
    modifier: Modifier = Modifier,
    onSyncTerm: (() -> Unit)? = null
) {
    val stackVertically = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val onContainer = MaterialTheme.colorScheme.onSecondaryContainer
    val naturalDesc = stringResource(R.string.cis_grades_term_mismatch_natural_prefix, banner.naturalTermId) +
        if (banner.isLockedByUser) stringResource(R.string.cis_grades_term_mismatch_locked_suffix) else ""
    val guideText = stringResource(
        if (banner.isLockedByUser) {
            R.string.cis_grades_n03_term_mismatch_guide_locked
        } else {
            R.string.cis_grades_n03_term_mismatch_guide_auto
        },
        banner.naturalTermId
    )
    val a11yDescription = stringResource(
        R.string.cis_grades_a11y_term_mismatch_banner,
        banner.text,
        banner.naturalTermId
    )
    val badgeLabel = stringResource(
        if (banner.isLockedByUser) R.string.cis_grades_n03_term_badge_locked
        else R.string.cis_grades_n03_term_badge_historical
    )
    val actionText = stringResource(R.string.cis_grades_action_tap_to_switch)

    val cardModifier = if (onSyncTerm == null) {
        modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .testTag("grades_term_mismatch_banner")
            .semantics(mergeDescendants = true) {
                isTraversalGroup = true
                role = Role.Button
                contentDescription = a11yDescription
            }
    } else {
        modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .testTag("grades_term_mismatch_banner")
            .semantics {
                isTraversalGroup = true
            }
    }

    XPeachCard(
        modifier = cardModifier,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = AlphaTokens.ContainerSoft),
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.CardInnerHorizontal,
            vertical = SpacingTokens.Lg
        ),
        onClick = if (onSyncTerm == null) onSwitchToNaturalTerm else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.STALE,
                    compact = true,
                    customLabel = badgeLabel,
                    modifier = Modifier.testTag("grades_term_mismatch_provenance_badge")
                )
                XPeachStatusDotText(
                    text = actionText,
                    dotColor = onContainer,
                    textColor = onContainer,
                    modifier = Modifier.testTag("grades_term_mismatch_status_dot")
                )
            }

            Text(
                text = banner.text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = onContainer
            )

            Text(
                text = naturalDesc,
                style = MaterialTheme.typography.labelSmall,
                color = onContainer
            )

            Text(
                text = guideText,
                style = MaterialTheme.typography.bodySmall,
                color = onContainer
            )

            if (onSyncTerm != null) {
                val switchLabel = stringResource(R.string.cis_grades_n03_action_switch_natural)
                val switchA11y = stringResource(
                    R.string.cis_grades_n03_a11y_switch_natural_fmt,
                    banner.viewingTermId,
                    banner.naturalTermId
                )
                val syncLabel = stringResource(R.string.cis_grades_n03_action_sync_term)
                val syncA11y = stringResource(R.string.cis_grades_n03_a11y_sync_term_fmt, banner.viewingTermId)

                if (stackVertically) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grades_term_mismatch_actions_stacked"),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        CampusPrimaryButton(
                            label = switchLabel,
                            onClick = onSwitchToNaturalTerm,
                            contentDescription = switchA11y,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grades_term_mismatch_switch_action")
                        )
                        CampusOutlinedButton(
                            label = syncLabel,
                            onClick = onSyncTerm,
                            contentDescription = syncA11y,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("grades_term_mismatch_sync_action")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grades_term_mismatch_actions_row"),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CampusPrimaryButton(
                            label = switchLabel,
                            onClick = onSwitchToNaturalTerm,
                            contentDescription = switchA11y,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("grades_term_mismatch_switch_action")
                        )
                        CampusOutlinedButton(
                            label = syncLabel,
                            onClick = onSyncTerm,
                            contentDescription = syncA11y,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("grades_term_mismatch_sync_action")
                        )
                    }
                }
            }
        }
    }
}
