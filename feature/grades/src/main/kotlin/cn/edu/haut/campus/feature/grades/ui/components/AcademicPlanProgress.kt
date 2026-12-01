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
import cn.edu.haut.campus.core.model.CourseCategory
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.OfficialGpaSnapshot
import cn.edu.haut.campus.core.model.RetakeInclusionStrategy
import cn.edu.haut.campus.core.plan.AttemptAggregator
import cn.edu.haut.campus.core.plan.CompletedCourse
import cn.edu.haut.campus.core.plan.DegreeProgressCalculator
import cn.edu.haut.campus.core.plan.PlanCourseRef
import cn.edu.haut.campus.core.plan.PlanSource
import cn.edu.haut.campus.core.plan.Provenance
import cn.edu.haut.campus.core.plan.RequirementGroup
import cn.edu.haut.campus.core.plan.RequirementKind
import cn.edu.haut.campus.core.plan.TrainingPlan
import cn.edu.haut.campus.feature.grades.R
import java.math.BigDecimal

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AcademicPlanProgressSection(
    attempts: List<GradeAttempt>,
    retakeStrategy: RetakeInclusionStrategy,
    officialSnapshot: OfficialGpaSnapshot?,
    privacyMasked: Boolean,
    studentMajor: String? = null,
    competitions: List<CampusCompetitionItem> = emptyList(),
    navigateToCompetitions: () -> Unit = {}
) {
    val stackRows = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val aggregation = remember(attempts, retakeStrategy) {
        AttemptAggregator.aggregate(attempts, retakeStrategy)
    }
    val completedCourses = remember(aggregation) {
        aggregation.decisions.mapNotNull { decision ->
            if (decision.creditedCredits > BigDecimal.ZERO) {
                CompletedCourse(
                    courseKey = decision.courseKey,
                    courseName = decision.courseName,
                    credits = decision.creditedCredits
                )
            } else null
        }
    }
    val estimatedPlan = remember(attempts) {
        val groups = CourseCategory.entries.map { cat ->
            val refs = attempts.filter { it.category == cat }
                .distinctBy { it.courseKey }
                .map { PlanCourseRef(code = it.courseKey, name = it.name) }
            val kind = when (cat) {
                CourseCategory.COMPULSORY -> RequirementKind.REQUIRED
                CourseCategory.ELECTIVE -> RequirementKind.ELECTIVE
                CourseCategory.PUBLIC_ELECTIVE -> RequirementKind.GENERAL
                CourseCategory.PRACTICE -> RequirementKind.PRACTICE
            }
            val defaultTarget = when (cat) {
                CourseCategory.COMPULSORY -> BigDecimal("90.0")
                CourseCategory.ELECTIVE -> BigDecimal("30.0")
                CourseCategory.PRACTICE -> BigDecimal("24.0")
                CourseCategory.PUBLIC_ELECTIVE -> BigDecimal("14.0")
            }
            RequirementGroup(
                id = "group-${cat.name.lowercase()}",
                title = cat.label,
                kind = kind,
                requiredCredits = defaultTarget,
                courses = refs
            )
        }
        TrainingPlan(
            id = "local-reference-plan",
            title = "培养方案",
            version = "参考方案",
            applicableGradeYears = setOf(1, 2, 3, 4),
            source = PlanSource.UNKNOWN,
            confirmedForStudent = false,
            groups = groups
        )
    }
    val degreeProgress = remember(estimatedPlan, completedCourses) {
        DegreeProgressCalculator.evaluate(estimatedPlan, completedCourses)
    }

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
                    kind = if (officialSnapshot != null) ProvenanceBadgeKind.OFFICIAL else ProvenanceBadgeKind.DERIVED,
                    compact = true
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            Text(
                text = buildString {
                    append("已获学分：")
                    append(if (privacyMasked) "∗∗.∗" else "${aggregation.totalCreditedCredits.toPlainString()} 学分")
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
                        text = stringResource(R.string.cis_grades_plan_progress_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ProvenanceBadge(
                    kind = when (degreeProgress.provenance) {
                        Provenance.OFFICIAL -> ProvenanceBadgeKind.OFFICIAL
                        Provenance.DERIVED -> ProvenanceBadgeKind.DERIVED
                        Provenance.ESTIMATED -> ProvenanceBadgeKind.ESTIMATED
                    },
                    compact = true
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            degreeProgress.groups.forEachIndexed { idx, grp ->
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
                text = stringResource(R.string.cis_grades_plan_reference_disclaimer),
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
