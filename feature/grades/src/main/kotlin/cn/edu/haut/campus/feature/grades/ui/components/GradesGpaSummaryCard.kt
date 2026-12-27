package cn.edu.haut.campus.feature.grades.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSlider as Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.GpaReport
import cn.edu.haut.campus.core.model.OfficialGpaSnapshot
import cn.edu.haut.campus.feature.grades.R
import java.util.Locale

/**
 * 学业页核心 GPA 汇总卡片（含来源徽章、本学期/学年/学分统计、绩点测算器与学期走势图）。
 *
 * - [ProvenanceBadge] 置于标题元数据行，主 KPI 数值独占一行，严禁覆盖或挤压主值；
 * - 取消走势分段条 `184.dp` 固定宽度，改为自适应全宽排布以兼容 200% 字号；
 * - 折叠展开使用 [ReducedAnimatedVisibility] 与 [HautMotion] 遵守减少动画偏好。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GradesGpaSummaryCard(
    gpaReport: GpaReport,
    officialSnapshot: OfficialGpaSnapshot?,
    privacyMasked: Boolean,
    selectedTermFilter: String?,
    activeTermId: String,
    hasAttempts: Boolean,
    showSimulatorSection: Boolean,
    onToggleSimulator: () -> Unit,
    showTrendSection: Boolean,
    onToggleTrend: () -> Unit,
    simulatedNewCredits: Float,
    onSimulatedNewCreditsChange: (Float) -> Unit,
    simulatedNewGpa: Float,
    onSimulatedNewGpaChange: (Float) -> Unit,
    trendMetricIndex: Int,
    onTrendMetricIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val stackStats = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val simulationBase = gpaReport.cumulativeGpa?.takeUnless { privacyMasked }
    val provenanceKind = if (officialSnapshot != null) {
        ProvenanceBadgeKind.OFFICIAL
    } else {
        ProvenanceBadgeKind.DERIVED
    }

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("grades_gpa_summary_card")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            // 标题与数据来源徽章放在独立 FlowRow，绝不遮挡下方主 KPI 数值
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_grades_gpa_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .semantics { heading() }
                )
                ProvenanceBadge(
                    kind = provenanceKind,
                    compact = true,
                    detailHint = officialSnapshot?.fieldDefinitionNote,
                    modifier = Modifier.testTag("grades_gpa_provenance_badge")
                )
            }

            // 主 GPA 数值独占一行
            Text(
                text = if (privacyMasked) "∗.∗∗" else (gpaReport.cumulativeGpa?.toPlainString() ?: "—"),
                style = MaterialTheme.typography.displaySmall,
                color = XPeachTheme.readablePrimary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.testTag("grades_gpa_primary_value")
            )

            // 测算/趋势快捷胶囊采用 FlowRow 自动折行，200% 字号下不挤压主值
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                if (simulationBase != null) {
                    XPeachFilterPill(
                        label = stringResource(
                            if (showSimulatorSection) R.string.cis_grades_gpa_action_simulator_close
                            else R.string.cis_grades_gpa_action_simulator_open
                        ),
                        selected = showSimulatorSection,
                        compact = true,
                        onClick = onToggleSimulator,
                        modifier = Modifier.testTag("grades_toggle_simulator")
                    )
                }
                if (gpaReport.termTrends.isNotEmpty()) {
                    XPeachFilterPill(
                        label = stringResource(
                            if (showTrendSection) R.string.cis_grades_gpa_action_trend_close
                            else R.string.cis_grades_gpa_action_trend_open
                        ),
                        selected = showTrendSection,
                        compact = true,
                        onClick = onToggleTrend,
                        modifier = Modifier.testTag("grades_toggle_trend")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.LgPlus))

        XPeachWell(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                horizontal = SpacingTokens.CardInnerHorizontal,
                vertical = SpacingTokens.Lg
            )
        ) {
            val termVal = if (privacyMasked) "∗.∗∗" else (gpaReport.currentTermGpa?.toPlainString() ?: "—")
            val yearVal = if (privacyMasked) "∗.∗∗" else (gpaReport.currentAcademicYearGpa?.toPlainString() ?: "—")
            val creditVal = if (privacyMasked) "∗∗.∗" else gpaReport.totalEarnedCredits.toPlainString()

            if (stackStats) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    GpaCompactStat(
                        label = stringResource(R.string.cis_grades_gpa_stat_term),
                        value = termVal
                    )
                    GpaCompactStat(
                        label = stringResource(R.string.cis_grades_gpa_stat_year),
                        value = yearVal
                    )
                    GpaCompactStat(
                        label = stringResource(R.string.cis_grades_gpa_stat_credits),
                        value = creditVal
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GpaCompactStat(
                        label = stringResource(R.string.cis_grades_gpa_stat_term),
                        value = termVal,
                        modifier = Modifier.weight(1f)
                    )
                    GpaCompactStat(
                        label = stringResource(R.string.cis_grades_gpa_stat_year),
                        value = yearVal,
                        modifier = Modifier.weight(1f)
                    )
                    GpaCompactStat(
                        label = stringResource(R.string.cis_grades_gpa_stat_credits),
                        value = creditVal,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (selectedTermFilter == null && gpaReport.currentTermGpa == null && hasAttempts) {
                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                Text(
                    text = stringResource(R.string.cis_grades_gpa_current_term_pending, activeTermId),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 目标绩点与新修学分测算
        val reducedMotion = LocalReducedMotion.current
        ReducedAnimatedVisibility(
            visible = showSimulatorSection && simulationBase != null,
            enter = expandVertically(tween(MotionTokens.durationMs(MotionTokens.MediumMs, reducedMotion))) +
                fadeIn(tween(MotionTokens.durationMs(MotionTokens.ToggleMs, reducedMotion))),
            exit = shrinkVertically(tween(MotionTokens.durationMs(MotionTokens.ToggleMs, reducedMotion))) +
                fadeOut(tween(MotionTokens.durationMs(MotionTokens.FastMs, reducedMotion))),
            label = "gradesSimulatorVisibility"
        ) {
            // 退出动画期间仍可能保留内容，切换遮罩时立即移除测算值。
            val baseGpa = simulationBase?.toFloat() ?: return@ReducedAnimatedVisibility
            Column(modifier = Modifier.testTag("grades_simulator_section")) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)
                val baseCredits = gpaReport.gpaIncludedCredits.toFloat().coerceAtLeast(0f)
                val totalSimCredits = (baseCredits + simulatedNewCredits).coerceAtLeast(1f)
                val projectedGpa = ((baseCredits * baseGpa) + (simulatedNewCredits * simulatedNewGpa)) / totalSimCredits

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Text(
                            text = stringResource(R.string.cis_grades_gpa_projected_label),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                        ProvenanceBadge(
                            kind = ProvenanceBadgeKind.ESTIMATED,
                            compact = true
                        )
                    }
                    Text(
                        text = String.format(Locale.US, "%.2f", projectedGpa),
                        style = MaterialTheme.typography.titleLarge,
                        color = XPeachTheme.readablePrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                val creditsLabel = stringResource(R.string.cis_grades_gpa_sim_credits_label)
                val creditsValue = String.format(Locale.US, "%.2f", simulatedNewCredits).trimEnd('0').trimEnd('.')
                val creditsState = stringResource(R.string.cis_grades_gpa_sim_credits_state, creditsValue)
                Text(
                    text = stringResource(R.string.cis_grades_gpa_sim_readout, creditsLabel, creditsValue),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = simulatedNewCredits,
                    onValueChange = onSimulatedNewCreditsChange,
                    modifier = Modifier.semantics {
                        contentDescription = creditsLabel
                        stateDescription = creditsState
                    },
                    valueRange = 2f..60f
                )
                val gpaLabel = stringResource(R.string.cis_grades_gpa_sim_gpa_label)
                val gpaValue = String.format(Locale.US, "%.2f", simulatedNewGpa)
                val gpaState = stringResource(R.string.cis_grades_gpa_sim_gpa_state, gpaValue)
                Text(
                    text = stringResource(R.string.cis_grades_gpa_sim_readout, gpaLabel, gpaValue),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = simulatedNewGpa,
                    onValueChange = onSimulatedNewGpaChange,
                    modifier = Modifier.semantics {
                        contentDescription = gpaLabel
                        stateDescription = gpaState
                    },
                    valueRange = 2.0f..4.5f
                )
            }
        }

        // 可折叠趋势与分布：取消 184.dp 固定宽，改为自适应全宽分段条
        ReducedAnimatedVisibility(
            visible = showTrendSection && gpaReport.termTrends.isNotEmpty(),
            enter = expandVertically(tween(MotionTokens.durationMs(MotionTokens.MediumMs, reducedMotion))) +
                fadeIn(tween(MotionTokens.durationMs(MotionTokens.ToggleMs, reducedMotion))),
            exit = shrinkVertically(tween(MotionTokens.durationMs(MotionTokens.ToggleMs, reducedMotion))) +
                fadeOut(tween(MotionTokens.durationMs(MotionTokens.FastMs, reducedMotion))),
            label = "gradesTrendVisibility"
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("grades_trend_section"),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)
                Text(
                    text = stringResource(R.string.cis_grades_gpa_trend_title),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.semantics { heading() }
                )
                XPeachSegmentedTabs(
                    items = listOf(
                        stringResource(R.string.cis_grades_metric_gpa),
                        stringResource(R.string.cis_grades_metric_avg),
                        stringResource(R.string.cis_grades_metric_credits)
                    ),
                    selectedIndex = trendMetricIndex,
                    onSelect = onTrendMetricIndexChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grades_trend_metric_tabs")
                )
                TermTrendChart(
                    points = gpaReport.termTrends,
                    metricIndex = trendMetricIndex,
                    privacyMasked = privacyMasked
                )
            }
        }
    }
}
