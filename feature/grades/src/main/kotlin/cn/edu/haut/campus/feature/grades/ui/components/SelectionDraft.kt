package cn.edu.haut.campus.feature.grades.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.DraftEntry
import cn.edu.haut.campus.core.selection.SelectionCandidate
import cn.edu.haut.campus.core.selection.SelectionConflictAnalyzer
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selection.SelectionScope
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.selection.TimetableOccupancy
import cn.edu.haut.campus.feature.grades.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectionDraftSection(
    scope: SelectionScope,
    draft: SelectionDraft,
    onDraftChange: (SelectionDraft) -> Unit,
    courses: List<Course>,
    scheduleRules: List<CourseScheduleRule>
) {
    var courseNameInput by remember { mutableStateOf("") }
    var classIdInput by remember { mutableStateOf("01班") }
    var selectedWeekday by remember { mutableIntStateOf(1) }
    var startSection by remember { mutableIntStateOf(3) }
    var endSection by remember { mutableIntStateOf(4) }
    var submissionNotice by remember { mutableStateOf<String?>(null) }

    val timetableOccupied = remember(scope.termId, courses, scheduleRules) {
        TimetableOccupancy.fromScheduleRules(scope.termId, courses, scheduleRules)
    }

    val previewCandidate = remember(courseNameInput, classIdInput, selectedWeekday, startSection, endSection, scope.termId) {
        val name = courseNameInput.trim().ifBlank { "候选课程" }
        val cls = classIdInput.trim().ifBlank { "01班" }
        SelectionCandidate(
            offeringId = "draft-$name",
            courseName = name,
            teachingClassId = cls,
            termId = scope.termId,
            slots = listOf(
                ClassSlot(
                    weekday = selectedWeekday,
                    startSection = minOf(startSection, endSection),
                    endSection = maxOf(startSection, endSection),
                    weeks = TeachingWeeks.range(1, 16)
                )
            )
        )
    }

    val conflictReport = remember(previewCandidate, timetableOccupied, draft) {
        val otherDraftSlots = draft.occupiedSlots()
            .filterNot { it.courseName == previewCandidate.courseName }
        SelectionConflictAnalyzer.analyze(previewCandidate, timetableOccupied + otherDraftSlots)
    }

    val addedNoticeText = stringResource(R.string.cis_grades_draft_added_notice)

    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_grades_draft_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.DERIVED,
                    compact = true
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            Text(
                text = stringResource(R.string.cis_grades_draft_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))
            OutlinedTextField(
                value = courseNameInput,
                onValueChange = { courseNameInput = it.take(40) },
                label = { Text(stringResource(R.string.cis_grades_draft_course_name_label)) },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            OutlinedTextField(
                value = classIdInput,
                onValueChange = { classIdInput = it.take(24) },
                label = { Text(stringResource(R.string.cis_grades_draft_class_id_label)) },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (day in 1..7) {
                    XPeachFilterPill(
                        label = ClassSlot.weekdayLabelOf(day),
                        selected = selectedWeekday == day,
                        onClick = { selectedWeekday = day }
                    )
                }
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                val pairs = listOf(1 to 2, 3 to 4, 5 to 6, 7 to 8, 9 to 10)
                for ((s, e) in pairs) {
                    XPeachFilterPill(
                        label = "第${s}-${e}节",
                        selected = startSection == s && endSection == e,
                        onClick = {
                            startSection = s
                            endSection = e
                        }
                    )
                }
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
            XPeachStatusDotText(
                text = conflictReport.summary,
                dotColor = if (conflictReport.hasConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                textColor = if (conflictReport.hasConflict) MaterialTheme.colorScheme.error else XPeachTheme.readablePrimary
            )
            conflictReport.details.forEach { detail ->
                Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                Text(
                    text = "• ${detail.message}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))
            CampusPrimaryButton(
                label = stringResource(R.string.cis_grades_action_add_draft),
                enabled = courseNameInput.isNotBlank(),
                onClick = {
                    val name = courseNameInput.trim()
                    val cls = classIdInput.trim().ifBlank { "01班" }
                    onDraftChange(
                        draft.add(
                            DraftEntry(
                                offeringId = "draft-$name",
                                courseName = name,
                                teachingClassId = cls,
                                slots = previewCandidate.slots
                            )
                        ).draft
                    )
                    courseNameInput = ""
                    submissionNotice = addedNoticeText
                },
                modifier = Modifier.fillMaxWidth()
            )
            submissionNotice?.let { notice ->
                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                Text(
                    text = notice,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!draft.isEmpty) {
            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.cis_grades_draft_selected_header, draft.entries.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    CampusTextButton(
                        label = stringResource(R.string.cis_grades_action_clear),
                        onClick = { onDraftChange(draft.clear().draft) }
                    )
                }
                draft.entries.forEachIndexed { idx, entry ->
                    if (idx > 0) {
                        XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)
                    }
                    val slotText = entry.slots.joinToString("；") { "${it.weekdayLabel} ${it.sectionText}" }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpacingTokens.Sm),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.courseName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${entry.teachingClassId} · $slotText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        CampusTextButton(
                            label = stringResource(R.string.cis_grades_action_remove),
                            onClick = { onDraftChange(draft.remove(entry.offeringId).draft) }
                        )
                    }
                }
            }
        }
    }
}
