package cn.edu.haut.campus.feature.grades.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CampusCompetitionItem
import cn.edu.haut.campus.core.model.CampusMajorTrack
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.OfficialGpaSnapshot
import cn.edu.haut.campus.core.model.RetakeInclusionStrategy
import cn.edu.haut.campus.core.plan.AttemptAggregator
import cn.edu.haut.campus.core.plan.Provenance
import cn.edu.haut.campus.feature.grades.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AcademicPlanProgressSection(
    attempts: List<GradeAttempt>,
    retakeStrategy: RetakeInclusionStrategy,
    officialSnapshot: OfficialGpaSnapshot?,
    privacyMasked: Boolean,
    report: cn.edu.haut.campus.core.plan.AuditReport? = null,
    issue: String? = null,
    studentMajor: String? = null,
    competitions: List<CampusCompetitionItem> = emptyList(),
    navigateToCompetitions: () -> Unit = {}
) {
    val stackRows = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val aggregation = remember(attempts, retakeStrategy) {
        AttemptAggregator.aggregate(attempts, retakeStrategy)
    }
    val recognized = report?.totalEarnedCredits ?: aggregation.totalCreditedCredits

    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_grades_plan_credits_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                ProvenanceBadge(
                    kind = if (report == null || report.trust == Provenance.ESTIMATED) ProvenanceBadgeKind.ESTIMATED else ProvenanceBadgeKind.DERIVED,
                    compact = true
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            Text(
                text = buildString {
                    append(if (report == null) "成绩学分估算：" else "方案认定学分：")
                    append(if (privacyMasked) "∗∗.∗" else "${recognized.toPlainString()} 学分")
                    append("\n重修/补考：${aggregation.multiAttemptCourseCount} 门")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (aggregation.multiAttemptCourseCount > 0) {
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                Text(
                    text = stringResource(R.string.cis_grades_plan_retake_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = XPeachTheme.readablePrimary
                )
            }
        }

        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.cis_grades_plan_progress_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = issue ?: report?.let { "当前方案 · " + it.planVersion } ?: "未激活方案，暂不能核算毕业要求",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ProvenanceBadge(
                    kind = when (report?.trust ?: Provenance.ESTIMATED) {
                        Provenance.OFFICIAL -> ProvenanceBadgeKind.OFFICIAL
                        Provenance.DERIVED -> ProvenanceBadgeKind.DERIVED
                        Provenance.ESTIMATED -> ProvenanceBadgeKind.ESTIMATED
                    },
                    compact = true
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            report?.groups.orEmpty().forEachIndexed { idx, grp ->
                if (idx > 0) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)
                }
                val earnedLine = "已修 ${if (privacyMasked) "∗∗" else grp.earnedCredits.toPlainString()} / ${grp.requiredCredits.toPlainString()} 学分"
                val remainLine = if (privacyMasked) "缺 ∗∗" else "差 ${grp.remainingCredits.toPlainString()} 学分"

                if (stackRows) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                    ) {
                        Text(
                            text = "${grp.title}（${grp.kind.label}）",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = earnedLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = remainLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpacingTokens.Sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${grp.title}（${grp.kind.label}）",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = earnedLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = remainLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
            Text(
                text = when {
                    issue != null -> "读取恢复前不展示毕业缺口"
                    report == null -> "仅按成绩估算，导入并激活培养方案后可查看各组缺口"
                    privacyMasked -> report.personalPlanningDisclaimer
                    else -> "总要求 " + report.totalRequiredCredits.toPlainString() + " 学分，还差 " +
                        report.totalRemainingCredits.toPlainString() + " 学分。 " + report.personalPlanningDisclaimer
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (competitions.isNotEmpty()) {
            val inferredTrack = remember(studentMajor, attempts) {
                CampusMajorTrack.inferFromMajorText(studentMajor)
                    ?: CampusMajorTrack.inferFromMajorText(
                        attempts.take(12).joinToString(" ") { it.name }
                    )
            }
            val topRecommended = remember(competitions, inferredTrack) {
                competitions
                    .filter { it.matchesMajorTrack(inferredTrack) }
                    .sortedWith(
                        compareByDescending<CampusCompetitionItem> {
                            it.isCoreForMajorTrack(inferredTrack)
                        }.thenByDescending { it.pinned }.thenBy { it.sortOrder }
                    )
                    .take(3)
            }

            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                        Text(
                            text = stringResource(R.string.cis_grades_plan_competitions_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.cis_grades_plan_competitions_sub),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    XPeachStatusDotText(
                        text = inferredTrack?.shortLabel ?: stringResource(R.string.cis_grades_plan_competitions_general),
                        dotColor = XPeachTheme.readablePrimary
                    )
                }

                Spacer(modifier = Modifier.height(SpacingTokens.Md))

                topRecommended.forEachIndexed { idx, comp ->
                    if (idx > 0) {
                        XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpacingTokens.Xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = SpacingTokens.Regular),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                        ) {
                            Text(
                                text = comp.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${comp.tierBadge} · ${comp.registrationWindow}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        XPeachFilterPill(
                            label = stringResource(R.string.cis_grades_action_view),
                            selected = true,
                            compact = true,
                            onClick = navigateToCompetitions
                        )
                    }
                }
            }
        }
    }
}
