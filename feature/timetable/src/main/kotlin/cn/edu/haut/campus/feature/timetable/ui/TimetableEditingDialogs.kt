package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCoursePalette
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.domain.WeeksSetParser
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.feature.timetable.LocalTimetableCourseSpace
import cn.edu.haut.campus.feature.timetable.R
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.state.TimetableUiState
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteCompletion
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteKind
import cn.edu.haut.campus.feature.timetable.state.UnscheduledPracticalCourseUiModel
import java.time.LocalDate
import java.time.LocalTime

@Composable
private fun CourseColorSwatchPicker(
    palette: List<Long>,
    selectedColor: Long,
    onSelect: (Long) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
        modifier = Modifier
            .testTag("timetable_color_swatch_picker")
            .padding(top = SpacingTokens.Xs)
            .horizontalScroll(rememberScrollState())
    ) {
        palette.forEachIndexed { index, colorHex ->
            val isSelected = selectedColor == colorHex
            val swatchA11y = stringResource(R.string.cis_timetable_color_swatch_a11y, index + 1)
            Box(
                modifier = Modifier
                    .testTag("timetable_color_swatch_$index")
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinInteractive,
                        minHeight = TouchTargetTokens.MinInteractive
                    )
                    .clip(CircleShape)
                    .semantics(mergeDescendants = true) {
                        selected = isSelected
                        contentDescription = swatchA11y
                    }
                    .clickable(role = Role.RadioButton) { onSelect(colorHex) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(SizeTokens.SwatchMd)
                        .clip(CircleShape)
                        .background(Color(colorHex))
                        .border(
                            width = if (isSelected) BorderTokens.Heavy else BorderTokens.None,
                            color = MaterialTheme.colorScheme.onSurface,
                            shape = CircleShape
                        )
                )
            }
        }
    }
}

@Composable
private fun PeriodRangeInputs(
    startPeriod: String,
    onStartPeriodChange: (String) -> Unit,
    endPeriod: String,
    onEndPeriodChange: (String) -> Unit,
    stackVertically: Boolean,
    maxPeriod: Int = 12
) {
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)
    if (stackVertically) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            OutlinedTextField(
                value = startPeriod,
                onValueChange = { onStartPeriodChange(it.filter(Char::isDigit).take(2)) },
                label = { Text("起始节(1-$maxPeriod)") },
                singleLine = true,
                shape = fieldShape,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = endPeriod,
                onValueChange = { onEndPeriodChange(it.filter(Char::isDigit).take(2)) },
                label = { Text("结束节(1-$maxPeriod)") },
                singleLine = true,
                shape = fieldShape,
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            OutlinedTextField(
                value = startPeriod,
                onValueChange = { onStartPeriodChange(it.filter(Char::isDigit).take(2)) },
                label = { Text("起始节(1-$maxPeriod)") },
                singleLine = true,
                shape = fieldShape,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = endPeriod,
                onValueChange = { onEndPeriodChange(it.filter(Char::isDigit).take(2)) },
                label = { Text("结束节(1-$maxPeriod)") },
                singleLine = true,
                shape = fieldShape,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimetableEditingDialogs(
    editingOccurrence: TimetableEditingOccurrence?,
    onEditingOccurrenceDismiss: () -> Unit,
    editingMasterRule: CourseScheduleRule?,
    onEditingMasterRuleDismiss: () -> Unit,
    confirmDeleteMasterRule: CourseScheduleRule?,
    onConfirmDeleteMasterRuleChange: (CourseScheduleRule?) -> Unit,
    schedulingPracticalCourse: UnscheduledPracticalCourseUiModel?,
    schedulingPracticalCourseIsCurrent: Boolean = true,
    onSchedulingPracticalCourseDismiss: () -> Unit,
    showAddCourseDialog: Boolean,
    onAddCourseDialogDismiss: () -> Unit,
    showTermSwitcherDialog: Boolean,
    onTermSwitcherDialogDismiss: () -> Unit,
    term: cn.edu.haut.campus.core.model.Term?,
    terms: List<cn.edu.haut.campus.core.model.Term>,
    examsByTerm: Map<String, Int> = emptyMap(),
    schedule: TimetableUiState? = null,
    courses: List<Course>,
    rules: List<CourseScheduleRule>,
    today: LocalDate,
    writeCompletions: Map<String, TimetableWriteCompletion>,
    onAction: (TimetableUiAction) -> Unit,
    onNavigateToImporter: () -> Unit,
    onNavigateToMapWithRoom: (String) -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val controlShape = RoundedCornerShape(RadiusTokens.Control)

    val editingOccurrenceTarget = editingOccurrence
    if (editingOccurrenceTarget != null) {
        val occToEdit = editingOccurrenceTarget.occurrence
        val ownerTermId = editingOccurrenceTarget.ownerTermId
        val targetCourse = courses.firstOrNull { it.id == occToEdit.courseId }
        val targetRule = rules.firstOrNull {
            it.id == occToEdit.ruleId && it.termId == ownerTermId && it.courseId == occToEdit.courseId
        }
        val preview = remember(schedule) { schedule?.let { SchedulePreview(it) } }
        val changes = remember(occToEdit, schedule?.occurrenceOverrides) {
            schedule?.occurrenceOverrides.orEmpty().adjustmentRows(ownerTermId, occToEdit)
        }
        val originalRules = rules.filter { row ->
            row.termId == ownerTermId && row.courseId == occToEdit.courseId &&
                (row.id in occToEdit.mergedRuleIds || changes.any { it.courseRuleId == row.id })
        }
        val originalStart = originalRules.minOfOrNull { it.startPeriod } ?: occToEdit.startPeriod
        val originalEnd = originalRules.maxOfOrNull { it.endPeriod } ?: occToEdit.endPeriod

        var editScopeMode by remember(occToEdit) {
            mutableIntStateOf(1)
        } // 0 全学期规则，1 只改这次，2 保留原课另加一次
        val addingMakeup = editScopeMode == 2 && targetRule != null
        val makeup = schedule?.occurrenceOverrides?.firstOrNull {
            it.termId == ownerTermId && it.id == occToEdit.overrideId && it.id.startsWith("ov_makeup_") &&
                it.courseRuleId == null && it.moveId == null
        }
        val maxPeriod = if (editScopeMode == 1) 12 else 30
        var editedName by remember(occToEdit) { mutableStateOf(occToEdit.courseName) }
        var editedRoom by remember(occToEdit, editScopeMode) {
            mutableStateOf(if (editScopeMode == 0) targetRule?.rawRoom.orEmpty() else occToEdit.rawRoom)
        }
        var editedTeacher by remember(occToEdit) { mutableStateOf(occToEdit.teacher.orEmpty()) }
        var editedWeekday by remember(occToEdit, targetRule) {
            mutableIntStateOf(targetRule?.weekday?.value ?: occToEdit.weekday.value)
        }
        var editedWeeksText by remember(targetRule) {
            mutableStateOf(targetRule?.let { WeeksSetParser.format(it.weeks) } ?: "1-16周")
        }
        var editedStartPeriod by remember(occToEdit, editScopeMode) {
            mutableStateOf((if (editScopeMode == 0) originalStart else occToEdit.startPeriod).toString())
        }
        var editedEndPeriod by remember(occToEdit, editScopeMode) {
            mutableStateOf((if (editScopeMode == 0) originalEnd else occToEdit.endPeriod).toString())
        }
        var targetDateText by remember(occToEdit, editScopeMode) { mutableStateOf(occToEdit.date.toString()) }
        var singleDateError by remember(occToEdit, editScopeMode, editedStartPeriod, editedEndPeriod, editedWeeksText) {
            mutableStateOf<String?>(null)
        }
        var confirmDelete by remember(occToEdit, editScopeMode) { mutableStateOf(false) }
        var selectedColor by remember(occToEdit) { mutableLongStateOf(occToEdit.colorArgb) }
        val writeLifecycle = rememberTimetableWriteLifecycle(
            key = occToEdit,
            writeCompletions = writeCompletions,
            onConsumeCompletion = { token ->
                onAction(TimetableUiAction.ConsumeWriteCompletion(token))
            },
            onWriteSuccess = onEditingOccurrenceDismiss
        )
        val writePending = writeLifecycle.pending
        val palette = XPeachCoursePalette.SwatchesArgb

        XPeachAlertDialog(
            onDismissRequest = { if (!writePending) onEditingOccurrenceDismiss() },
            title = { Text(occToEdit.courseName, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Text(
                        text = "${occToEdit.date} (${occToEdit.weekday.ChineseLabel}) · ${occToEdit.formatTimeOrPeriodRange(PERIOD_TIME_FMT)} (${occToEdit.periodRangeText})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = XPeachTheme.readablePrimary
                    )
                    Text(
                        listOfNotNull(
                            occToEdit.teacher?.takeIf { it.isNotBlank() },
                            targetRule?.let { WeeksSetParser.format(it.weeks) },
                            when (targetCourse?.source) {
                                cn.edu.haut.campus.core.model.CourseSource.MANUAL -> "手动添加"
                                cn.edu.haut.campus.core.model.CourseSource.OFFICIAL_JW -> "教务同步"
                                cn.edu.haut.campus.core.model.CourseSource.CSV_ICS -> "文件导入"
                                cn.edu.haut.campus.core.model.CourseSource.OCR -> "图片识别"
                                null -> null
                            }
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall
                    )
                    CourseSpaceAction(occToEdit.courseId, ownerTermId, enabled = !writePending)
                    singleDateError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    writeLifecycle.errorMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (targetRule != null) {
                        XPeachSegmentedTabs(
                            items = listOf("整学期", "只改这次", "补课"),
                            selectedIndex = editScopeMode,
                            onSelect = { if (!writePending) editScopeMode = it }
                        )
                    }
                    if (editScopeMode == 0 && targetRule != null) {
                        Text(
                            "整学期修改会影响所选周次，包含已上过的课。名称、教师和配色会用于这门课的全部时段。",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = editedName,
                            onValueChange = { editedName = it },
                            label = { Text("课程名称") },
                            singleLine = true,
                            shape = controlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editedRoom,
                            onValueChange = { editedRoom = it },
                            label = { Text("教室") },
                            singleLine = true,
                            shape = controlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editedTeacher,
                            onValueChange = { editedTeacher = it },
                            label = { Text("教师") },
                            singleLine = true,
                            shape = controlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "星期与节次",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            val dayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                            for (d in 1..7) {
                                XPeachFilterPill(
                                    label = dayLabels[d - 1],
                                    selected = editedWeekday == d,
                                    onClick = { editedWeekday = d }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            for ((sp, ep) in listOf("1" to "2", "3" to "4", "5" to "6", "7" to "8", "9" to "10", "11" to "12")) {
                                XPeachFilterPill(
                                    label = "${sp}-${ep}节",
                                    selected = editedStartPeriod == sp && editedEndPeriod == ep,
                                    onClick = {
                                        editedStartPeriod = sp
                                        editedEndPeriod = ep
                                    }
                                )
                            }
                        }
                        PeriodRangeInputs(
                            startPeriod = editedStartPeriod,
                            onStartPeriodChange = { editedStartPeriod = it },
                            endPeriod = editedEndPeriod,
                            onEndPeriodChange = { editedEndPeriod = it },
                            stackVertically = isLargeFont,
                            maxPeriod = maxPeriod
                        )
                        OutlinedTextField(
                            value = editedWeeksText,
                            onValueChange = { editedWeeksText = it },
                            label = { Text("周次") },
                            singleLine = true,
                            shape = controlShape,
                            modifier = Modifier.fillMaxWidth()
                        )
                        CourseColorSwatchPicker(
                            palette = palette,
                            selectedColor = selectedColor,
                            onSelect = { selectedColor = it }
                        )
                    } else {
                        OutlinedTextField(
                            value = editedRoom,
                            onValueChange = { editedRoom = it },
                            label = { Text("当日临时教室") },
                            singleLine = true,
                            enabled = !writePending,
                            shape = controlShape,
                            modifier = Modifier.fillMaxWidth().testTag("timetable_once_room")
                        )
                        Text(
                            if (addingMakeup) "保留原课，按所选日期和作息另加一次。" else "只调整这一次，其他周不变。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                            if (occToEdit.rawRoom.isNotBlank()) {
                                CampusTonalButton(
                                    label = "找教室",
                                    leadingIcon = Icons.Default.LocationOn,
                                    onClick = {
                                        onEditingOccurrenceDismiss()
                                        onNavigateToMapWithRoom(occToEdit.rawRoom)
                                    },
                                    enabled = !writePending
                                )
                            }
                            if (makeup != null) {
                                CampusTextButton(
                                    label = "撤销补课",
                                    enabled = !writePending,
                                    onClick = {
                                        val token = writeLifecycle.begin(TimetableWriteKind.DeleteMakeup)
                                        onAction(TimetableUiAction.DeleteMakeup(makeup, token))
                                    }
                                )
                            }
                            if (!addingMakeup) CampusOutlinedButton(
                                label = "本节停课",
                                onClick = {
                                    val token = writeLifecycle.begin(TimetableWriteKind.CancelClassOccurrence)
                                    onAction(TimetableUiAction.CancelClassOccurrence(occToEdit, ownerTermId, token))
                                },
                                enabled = !writePending
                            )
                            if (!addingMakeup && changes.isNotEmpty()) {
                                CampusTextButton(
                                    label = if (changes.first().moveId != null) "撤销本次调课" else "撤销本次调整",
                                    enabled = !writePending,
                                    onClick = {
                                        val token = writeLifecycle.begin(TimetableWriteKind.RestoreCanceledGroup)
                                        onAction(TimetableUiAction.RestoreCanceledGroup(ownerTermId, changes, changes, token))
                                    }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = targetDateText,
                            onValueChange = {
                                targetDateText = it
                                singleDateError = null
                            },
                            label = { Text("上课日期 (YYYY-MM-DD)") },
                            singleLine = true,
                            shape = controlShape,
                            modifier = Modifier.fillMaxWidth().testTag("timetable_once_date")
                        )
                        val targetDate = runCatching { LocalDate.parse(targetDateText.trim()) }.getOrNull()
                        val first = editedStartPeriod.toIntOrNull()
                        val last = editedEndPeriod.toIntOrNull()
                        if (targetDate != null && first != null && last != null && preview != null) {
                            val sameDay = targetDate == occToEdit.date && !addingMakeup
                            val slot = preview.slot(
                                targetDate, first, last, targetRule?.customStartTime?.takeIf { sameDay },
                                targetRule?.customEndTime?.takeIf { sameDay }, occToEdit.takeUnless { addingMakeup }
                            )
                            Text(
                                slot.summary,
                                color = if (slot.conflicts.isEmpty()) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.error
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            for ((sp, ep) in listOf("1" to "2", "3" to "4", "5" to "6", "7" to "8", "9" to "10", "11" to "12")) {
                                XPeachFilterPill(
                                    label = "${sp}-${ep}节",
                                    selected = editedStartPeriod == sp && editedEndPeriod == ep,
                                    onClick = {
                                        editedStartPeriod = sp
                                        editedEndPeriod = ep
                                    }
                                )
                            }
                        }
                        PeriodRangeInputs(
                            startPeriod = editedStartPeriod,
                            onStartPeriodChange = { editedStartPeriod = it },
                            endPeriod = editedEndPeriod,
                            onEndPeriodChange = { editedEndPeriod = it },
                            stackVertically = isLargeFont,
                            maxPeriod = maxPeriod
                        )
                    }
                    if (targetRule != null && editScopeMode == 0) {
                        cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton(
                            onClick = {
                                if (!confirmDelete) {
                                    confirmDelete = true
                                    return@TextButton
                                }
                                val writeToken = writeLifecycle.begin(TimetableWriteKind.DeleteCourseScheduleRules)
                                onAction(
                                    TimetableUiAction.DeleteCourseScheduleRules(
                                        ruleIds = occToEdit.mergedRuleIds.ifEmpty { listOf(targetRule.id) },
                                        contextDate = occToEdit.date,
                                        writeToken = writeToken
                                    )
                                )
                            },
                            enabled = !writePending,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = TouchTargetTokens.MinInteractive)
                        ) {
                            Text(
                                text = if (confirmDelete) "确认删除整学期此时段及其单次调整" else "删除该排课时段",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        // 节次校验：非法输入明确提示，不静默夹取
                        val spRaw = editedStartPeriod.toIntOrNull()
                        val epRaw = editedEndPeriod.toIntOrNull()
                        if (spRaw == null || spRaw !in 1..maxPeriod) {
                            singleDateError = "开始节次必须是 1-$maxPeriod 的数字"
                            return@Button
                        }
                        if (epRaw == null || epRaw !in 1..maxPeriod || epRaw < spRaw) {
                            singleDateError = "结束节次必须是 1-$maxPeriod 且不小于开始节次"
                            return@Button
                        }
                        val sp = spRaw
                        val ep = epRaw
                        if (editScopeMode != 0 || targetRule == null) {
                            val parsedTargetDate = runCatching { LocalDate.parse(targetDateText.trim()) }.getOrNull()
                            if (parsedTargetDate == null) {
                                singleDateError = "请输入有效日期 (YYYY-MM-DD)"
                                return@Button
                            }
                            if (term == null || term.id != ownerTermId ||
                                (parsedTargetDate != occToEdit.date &&
                                    cn.edu.haut.campus.core.domain.TeachingWeekCalculator.calculateRawTeachingWeek(parsedTargetDate, term) == null)
                            ) {
                                singleDateError = "请选择当前学期内的上课日期"
                                return@Button
                            }
                            val cleanRoom = editedRoom.trim().ifEmpty { occToEdit.rawRoom }
                            if (addingMakeup && targetRule != null) {
                                if (parsedTargetDate == occToEdit.date && sp <= occToEdit.endPeriod && ep >= occToEdit.startPeriod) {
                                    singleDateError = "补课与原课重叠，请调整日期或节次"
                                    return@Button
                                }
                                val token = writeLifecycle.begin(TimetableWriteKind.AddMakeup)
                                onAction(TimetableUiAction.AddMakeup(targetRule, parsedTargetDate, sp, ep, cleanRoom, token))
                                return@Button
                            }
                            val writeToken = writeLifecycle.begin(TimetableWriteKind.SaveSingleDayOccurrenceEdit)
                            onAction(
                                TimetableUiAction.SaveSingleDayOccurrenceEdit(
                                    occurrence = occToEdit,
                                    termId = ownerTermId,
                                    targetDate = parsedTargetDate,
                                    newStartPeriod = sp,
                                    newEndPeriod = ep,
                                    newRoom = cleanRoom,
                                    writeToken = writeToken
                                )
                            )
                        } else {
                            val parsedWeeks = parseScheduleWeeks(editedWeeksText)
                            if (parsedWeeks.isEmpty()) {
                                singleDateError = "请填写有效周次范围（如 1-16周 或 3,5,7周）"
                                return@Button
                            }
                            if (parsedWeeks.any { it !in 1..30 }) {
                                singleDateError = "周次必须在 1-30 之间"
                                return@Button
                            }
                            if (targetCourse != null) {
                                val writeToken = writeLifecycle.begin(TimetableWriteKind.SaveMergedCourseRuleEdit)
                                onAction(
                                    TimetableUiAction.SaveMergedCourseRuleEdit(
                                        course = targetCourse,
                                        primaryRule = targetRule,
                                        mergedRuleIds = occToEdit.mergedRuleIds.ifEmpty { listOf(targetRule.id) },
                                        contextDate = occToEdit.date,
                                        name = editedName,
                                        teacher = editedTeacher,
                                        room = editedRoom,
                                        weekday = editedWeekday,
                                        startPeriod = sp,
                                        endPeriod = ep,
                                        weeks = parsedWeeks,
                                        colorArgb = selectedColor,
                                        writeToken = writeToken
                                    )
                                )
                            } else {
                                onEditingOccurrenceDismiss()
                            }
                        }
                    },
                    enabled = !writePending,
                    shape = controlShape,
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                ) {
                    Text(when {
                        writePending -> "写入中…"
                        addingMakeup -> "添加补课"
                        editScopeMode == 1 -> "保存本次"
                        else -> "保存整学期"
                    })
                }
            },
            dismissButton = {
                CampusTextButton(
                    label = "取消",
                    onClick = { onEditingOccurrenceDismiss() },
                    enabled = !writePending
                )
            }
        )
    }

    val masterRuleToEdit = editingMasterRule
    if (masterRuleToEdit != null) {
        val targetCourse = courses.firstOrNull { it.id == masterRuleToEdit.courseId }
        var editedName by remember(masterRuleToEdit, targetCourse) { mutableStateOf(targetCourse?.name ?: "") }
        var editedRoom by remember(masterRuleToEdit) { mutableStateOf(masterRuleToEdit.rawRoom) }
        var editedTeacher by remember(masterRuleToEdit, targetCourse) { mutableStateOf(targetCourse?.teacher.orEmpty()) }
        var editedWeekday by remember(masterRuleToEdit) { mutableIntStateOf(masterRuleToEdit.weekday.value) }
        var editedStartPeriod by remember(masterRuleToEdit) { mutableStateOf(masterRuleToEdit.startPeriod.toString()) }
        var editedEndPeriod by remember(masterRuleToEdit) { mutableStateOf(masterRuleToEdit.endPeriod.toString()) }
        var editedWeeksText by remember(masterRuleToEdit) {
            mutableStateOf(WeeksSetParser.format(masterRuleToEdit.weeks))
        }
        var customStart by remember(masterRuleToEdit) {
            mutableStateOf(masterRuleToEdit.customStartTime?.toString().orEmpty())
        }
        var customEnd by remember(masterRuleToEdit) {
            mutableStateOf(masterRuleToEdit.customEndTime?.toString().orEmpty())
        }
        var masterEditError by remember(masterRuleToEdit) { mutableStateOf<String?>(null) }
        var selectedColor by remember(targetCourse) {
            mutableLongStateOf(targetCourse?.colorArgb ?: ColorTokens.HautBlueSeedArgb)
        }
        val writeLifecycle = rememberTimetableWriteLifecycle(
            key = masterRuleToEdit,
            writeCompletions = writeCompletions,
            onConsumeCompletion = { token ->
                onAction(TimetableUiAction.ConsumeWriteCompletion(token))
            },
            onWriteSuccess = onEditingMasterRuleDismiss
        )
        val writePending = writeLifecycle.pending
        val palette = XPeachCoursePalette.SwatchesArgb

        XPeachAlertDialog(
            onDismissRequest = { if (!writePending) onEditingMasterRuleDismiss() },
            title = { Text("编辑排课规则") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    CourseSpaceAction(masterRuleToEdit.courseId, masterRuleToEdit.termId, enabled = !writePending)
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = { Text("课程名称") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editedRoom,
                        onValueChange = { editedRoom = it },
                        label = { Text("上课教室") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editedTeacher,
                        onValueChange = { editedTeacher = it },
                        label = { Text("教师") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "星期",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        val dayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                        for (d in 1..7) {
                            XPeachFilterPill(
                                label = dayLabels[d - 1],
                                selected = editedWeekday == d,
                                onClick = { editedWeekday = d }
                            )
                        }
                    }
                    Text(
                        text = "节次",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for ((sp, ep) in listOf("1" to "2", "3" to "4", "5" to "6", "7" to "8", "9" to "10", "11" to "12")) {
                            XPeachFilterPill(
                                label = "${sp}-${ep}节",
                                selected = editedStartPeriod == sp && editedEndPeriod == ep,
                                onClick = {
                                    editedStartPeriod = sp
                                    editedEndPeriod = ep
                                }
                            )
                        }
                    }
                    PeriodRangeInputs(
                        startPeriod = editedStartPeriod,
                        onStartPeriodChange = { editedStartPeriod = it },
                        endPeriod = editedEndPeriod,
                        onEndPeriodChange = { editedEndPeriod = it },
                        stackVertically = isLargeFont,
                        maxPeriod = 30
                    )
                    OutlinedTextField(
                        value = editedWeeksText,
                        onValueChange = { editedWeeksText = it },
                        label = { Text("周次范围") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("指定时刻优先于节次，留空则跟随当天作息。", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = customStart,
                        onValueChange = { customStart = it },
                        label = { Text("开始时间（时:分）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("master_custom_start")
                    )
                    OutlinedTextField(
                        value = customEnd,
                        onValueChange = { customEnd = it },
                        label = { Text("结束时间（时:分）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("master_custom_end")
                    )
                    (masterEditError ?: writeLifecycle.errorMessage)?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    CourseColorSwatchPicker(
                        palette = palette,
                        selectedColor = selectedColor,
                        onSelect = { selectedColor = it }
                    )
                    cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton(
                        onClick = { onConfirmDeleteMasterRuleChange(masterRuleToEdit) },
                        enabled = !writePending,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTargetTokens.MinInteractive)
                    ) {
                        Text(
                            text = "删除该排课时段",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        // 输入校验：非法节次/空周次明确提示，不静默兜底
                        val spRaw = editedStartPeriod.toIntOrNull()
                        val epRaw = editedEndPeriod.toIntOrNull()
                        val parsedWeeks = parseScheduleWeeks(editedWeeksText)
                        val start = runCatching { LocalTime.parse(customStart.trim()) }.getOrNull()
                        val end = runCatching { LocalTime.parse(customEnd.trim()) }.getOrNull()
                        masterEditError = when {
                            (customStart.isNotBlank() || customEnd.isNotBlank()) &&
                                (start == null || end == null || end <= start) -> "请填写有效的起止时间，如 11:25 至 13:40"
                            spRaw == null || spRaw !in 1..30 -> "开始节次必须是 1-30 的数字"
                            epRaw == null || epRaw !in 1..30 -> "结束节次必须是 1-30 的数字"
                            epRaw < spRaw -> "结束节次不能小于开始节次"
                            parsedWeeks.isEmpty() -> "请填写有效周次范围（如 1-16周 或 3,5,7周）"
                            parsedWeeks.any { it !in 1..30 } -> "周次必须在 1-30 之间"
                            else -> null
                        }
                        if (masterEditError != null) return@Button
                        if (targetCourse != null) {
                            val writeToken = writeLifecycle.begin(TimetableWriteKind.SaveMasterCourseRuleEdit)
                            onAction(
                                TimetableUiAction.SaveMasterCourseRuleEdit(
                                    course = targetCourse,
                                    rule = masterRuleToEdit.copy(customStartTime = start, customEndTime = end),
                                    name = editedName,
                                    teacher = editedTeacher,
                                    room = editedRoom,
                                    weekday = editedWeekday,
                                    startPeriod = checkNotNull(spRaw),
                                    endPeriod = checkNotNull(epRaw),
                                    weeks = parsedWeeks,
                                    colorArgb = selectedColor,
                                    writeToken = writeToken
                                )
                            )
                        } else {
                            onEditingMasterRuleDismiss()
                        }
                    },
                    enabled = !writePending,
                    shape = controlShape,
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                ) {
                    Text(if (writePending) "写入中…" else "保存")
                }
            },
            dismissButton = {
                CampusTextButton(
                    label = "取消",
                    onClick = { onEditingMasterRuleDismiss() },
                    enabled = !writePending
                )
            }
        )
    }

    val pendingDeleteMaster = confirmDeleteMasterRule
    if (pendingDeleteMaster != null) {
        val pendingCourse = courses.firstOrNull { it.id == pendingDeleteMaster.courseId }
        val isPractical = pendingCourse?.externalId?.startsWith("sjk:") == true
        val writeLifecycle = rememberTimetableWriteLifecycle(
            key = pendingDeleteMaster,
            writeCompletions = writeCompletions,
            onConsumeCompletion = { token ->
                onAction(TimetableUiAction.ConsumeWriteCompletion(token))
            },
            onWriteSuccess = {
                onConfirmDeleteMasterRuleChange(null)
                onEditingMasterRuleDismiss()
            }
        )
        val writePending = writeLifecycle.pending
        XPeachAlertDialog(
            onDismissRequest = { if (!writePending) onConfirmDeleteMasterRuleChange(null) },
            title = { Text("确认删除排课时段？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    Text(
                        text = if (isPractical) {
                            "确认删除「${pendingCourse?.name ?: "实践课"}」的该自定义时段吗？删除全部时段后，课程将安全退回「时间待定实践课」列表，可随时重新设置时间。"
                        } else {
                            "确认删除「${pendingCourse?.name ?: "课程"}」（${pendingDeleteMaster.weekday.ChineseLabel} 第${pendingDeleteMaster.startPeriod}-${pendingDeleteMaster.endPeriod}节）的全学期排课时段吗？若仅需某一天停课，请在周课表点击对应卡片选择「单次停课」。"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    writeLifecycle.errorMessage?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                CampusPrimaryButton(
                    label = if (writePending) "删除中…" else "确认删除",
                    onClick = {
                        val writeToken = writeLifecycle.begin(TimetableWriteKind.DeleteCourseScheduleRule)
                        onAction(TimetableUiAction.DeleteCourseScheduleRule(pendingDeleteMaster.id, writeToken = writeToken))
                    },
                    enabled = !writePending
                )
            },
            dismissButton = {
                CampusTextButton(
                    label = "取消",
                    onClick = { onConfirmDeleteMasterRuleChange(null) },
                    enabled = !writePending
                )
            }
        )
    }

    val pracToSchedule = schedulingPracticalCourse
    if (pracToSchedule != null) {
        PracticeCourseScheduleMatrixDialogWithSeeds(
            unscheduled = pracToSchedule,
            schedule = schedule,
            writeCompletions = writeCompletions,
            snapshotIsCurrent = schedulingPracticalCourseIsCurrent,
            onDismiss = onSchedulingPracticalCourseDismiss,
            onAction = onAction
        )
    }

    if (showAddCourseDialog) {
        var newName by remember { mutableStateOf("") }
        var newRoom by remember { mutableStateOf("") }
        var newTeacher by remember { mutableStateOf("") }
        var newWeekday by remember { mutableIntStateOf(today.dayOfWeek.value) }
        var newStartPeriod by remember { mutableStateOf("1") }
        var newEndPeriod by remember { mutableStateOf("2") }
        var newWeeks by remember { mutableStateOf("1-16周") }
        var addError by remember { mutableStateOf<String?>(null) }
        val writeLifecycle = rememberTimetableWriteLifecycle(
            key = "add-course",
            writeCompletions = writeCompletions,
            onConsumeCompletion = { token ->
                onAction(TimetableUiAction.ConsumeWriteCompletion(token))
            },
            onWriteSuccess = onAddCourseDialogDismiss
        )
        val writePending = writeLifecycle.pending

        XPeachAlertDialog(
            onDismissRequest = { if (!writePending) onAddCourseDialogDismiss() },
            title = { Text("添加课程") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("课程名称") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newRoom,
                        onValueChange = { newRoom = it },
                        label = { Text("上课教室") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newTeacher,
                        onValueChange = { newTeacher = it },
                        label = { Text("教师（选填）") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "星期",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        val dayLabels = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                        for (d in 1..7) {
                            XPeachFilterPill(
                                label = dayLabels[d - 1],
                                selected = newWeekday == d,
                                onClick = { newWeekday = d }
                            )
                        }
                    }
                    Text(
                        text = "节次",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for ((sp, ep) in listOf("1" to "2", "3" to "4", "5" to "6", "7" to "8", "9" to "10", "11" to "12")) {
                            XPeachFilterPill(
                                label = "${sp}-${ep}节",
                                selected = newStartPeriod == sp && newEndPeriod == ep,
                                onClick = {
                                    newStartPeriod = sp
                                    newEndPeriod = ep
                                }
                            )
                        }
                    }
                    PeriodRangeInputs(
                        startPeriod = newStartPeriod,
                        onStartPeriodChange = { newStartPeriod = it },
                        endPeriod = newEndPeriod,
                        onEndPeriodChange = { newEndPeriod = it },
                        stackVertically = isLargeFont
                    )
                    Text(
                        text = "周次",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for ((label, expr) in listOf(
                            "1-16周" to "1-16周",
                            "单周" to "1,3,5,7,9,11,13,15周",
                            "双周" to "2,4,6,8,10,12,14,16周",
                            "前8周" to "1-8周",
                            "后8周" to "9-16周"
                        )) {
                            XPeachFilterPill(
                                label = label,
                                selected = newWeeks == expr,
                                onClick = { newWeeks = expr }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newWeeks,
                        onValueChange = { newWeeks = it },
                        label = { Text("周次范围") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    (addError ?: writeLifecycle.errorMessage)?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val activeTermId = term?.id ?: AcademicTermResolver.defaultTermId()
                        // 输入校验：空课程名/非法节次/空或无效周次明确提示，绝不静默兜底保存错误课程
                        val spRaw = newStartPeriod.trim().toIntOrNull()
                        val epRaw = newEndPeriod.trim().toIntOrNull()
                        val parsedWeeks = parseScheduleWeeks(newWeeks)
                        addError = when {
                            newName.isBlank() -> "课程名称不能为空"
                            spRaw == null || spRaw !in 1..12 -> "开始节次必须是 1-12 的数字"
                            epRaw == null || epRaw !in 1..12 -> "结束节次必须是 1-12 的数字"
                            epRaw < spRaw -> "结束节次不能小于开始节次"
                            parsedWeeks.isEmpty() -> "请填写有效周次范围（如 1-16周 或 3,5,7周）"
                            parsedWeeks.any { it !in 1..30 } -> "周次必须在 1-30 之间"
                            else -> null
                        }
                        if (addError != null) return@Button
                        val writeToken = writeLifecycle.begin(TimetableWriteKind.AddManualCourse)
                        onAction(
                            TimetableUiAction.AddManualCourse(
                                termId = activeTermId,
                                name = newName.trim(),
                                teacher = newTeacher.trim().ifBlank { null },
                                rawRoom = newRoom.trim().ifBlank { "待定" },
                                weekday = newWeekday,
                                startPeriod = checkNotNull(spRaw),
                                endPeriod = checkNotNull(epRaw),
                                weeks = parsedWeeks,
                                colorArgb = ColorTokens.HautBlueSeedArgb,
                                writeToken = writeToken
                            )
                        )
                    },
                    enabled = !writePending,
                    shape = controlShape,
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                ) {
                    Text(if (writePending) "写入中…" else "添加")
                }
            },
            dismissButton = {
                CampusTextButton(
                    label = "取消",
                    onClick = { onAddCourseDialogDismiss() },
                    enabled = !writePending
                )
            }
        )
    }

    if (showTermSwitcherDialog) {
        var startDateInput by remember(term?.id, term?.startDate) {
            mutableStateOf(term?.startDate?.toString() ?: "2026-08-31")
        }
        var dateError by remember { mutableStateOf<String?>(null) }
        val writeLifecycle = rememberTimetableWriteLifecycle(
            key = "term-switcher",
            writeCompletions = writeCompletions,
            onConsumeCompletion = { token ->
                onAction(TimetableUiAction.ConsumeWriteCompletion(token))
            },
            onWriteSuccess = onTermSwitcherDialogDismiss
        )
        val writePending = writeLifecycle.pending

        XPeachAlertDialog(
            onDismissRequest = { if (!writePending) onTermSwitcherDialogDismiss() },
            title = { Text("学期与校历") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Text(
                        text = "仅切换本页查看的学期，不改变后台同步目标。",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    writeLifecycle.errorMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    for (t in terms) {
                        val isCurrent = t.id == term?.id
                        val count = rules.filter { it.termId == t.id }.distinctBy { it.courseId }.size
                        val exams = examsByTerm[t.id] ?: 0
                        val label = if (t.id == cn.edu.haut.campus.core.model.AcademicTermResolver.defaultTermId(today)) "本学期" else "其他学期"
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .clip(controlShape)
                                .background(
                                    if (isCurrent) XPeachTheme.primaryAccentCardColor
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                )
                                .clickable(enabled = !writePending, role = Role.Button) {
                                    val writeToken = writeLifecycle.begin(TimetableWriteKind.SelectCurrentTerm)
                                    onAction(TimetableUiAction.SelectCurrentTerm(t.id, writeToken = writeToken))
                                }
                                .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Column {
                                Text(
                                    text = t.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "$label · ${t.startDate} 开学 · ${t.weekCount} 周 · $count 门课 · $exams 场考试",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (writePending) "切换中…" else if (isCurrent) "查看中" else "查看",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isCurrent) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

                    Text(
                        text = "第一周周一日期",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = startDateInput,
                        onValueChange = {
                            startDateInput = it
                            dateError = null
                        },
                        label = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        shape = controlShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    dateError?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (isLargeFont) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            CampusTonalButton(
                                label = if (writePending) "写入中…" else "保存日期",
                                onClick = {
                                    val parsedDate = runCatching { LocalDate.parse(startDateInput.trim()) }.getOrNull()
                                    val activeTermId = term?.id
                                    if (parsedDate == null || activeTermId == null) {
                                        dateError = "日期格式无效 (YYYY-MM-DD)"
                                    } else {
                                        val writeToken = writeLifecycle.begin(TimetableWriteKind.UpdateTermStartDate)
                                        onAction(TimetableUiAction.UpdateTermStartDate(activeTermId, parsedDate, writeToken = writeToken))
                                    }
                                },
                                enabled = !writePending,
                                modifier = Modifier.fillMaxWidth()
                            )
                            CampusTonalButton(
                                label = "前往导入",
                                onClick = {
                                    onTermSwitcherDialogDismiss()
                                    onNavigateToImporter()
                                },
                                enabled = !writePending,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    val parsedDate = runCatching { LocalDate.parse(startDateInput.trim()) }.getOrNull()
                                    val activeTermId = term?.id
                                    if (parsedDate == null || activeTermId == null) {
                                        dateError = "日期格式无效 (YYYY-MM-DD)"
                                    } else {
                                        val writeToken = writeLifecycle.begin(TimetableWriteKind.UpdateTermStartDate)
                                        onAction(TimetableUiAction.UpdateTermStartDate(activeTermId, parsedDate, writeToken = writeToken))
                                    }
                                },
                                enabled = !writePending,
                                shape = controlShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = TouchTargetTokens.MinInteractive)
                            ) {
                                Text(if (writePending) "写入中…" else "保存日期", maxLines = 1, softWrap = false)
                            }
                            FilledTonalButton(
                                onClick = {
                                    onTermSwitcherDialogDismiss()
                                    onNavigateToImporter()
                                },
                                enabled = !writePending,
                                shape = controlShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = TouchTargetTokens.MinInteractive)
                            ) {
                                Text("前往导入", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                CampusTextButton(
                    label = "关闭",
                    onClick = { onTermSwitcherDialogDismiss() },
                    enabled = !writePending
                )
            }
        )
    }
}

/** 在详情上层打开，保留本次查看的周次、原始课次和未提交的编辑内容。 */
@Composable
private fun CourseSpaceAction(courseId: String, termId: String, enabled: Boolean) {
    val content = LocalTimetableCourseSpace.current ?: return
    var open by remember(courseId, termId) { mutableStateOf(false) }
    CampusOutlinedButton(
        label = "课程空间",
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().testTag("timetable-course-space"),
        onClick = { open = true }
    )
    if (open) {
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
        ) {
            content(courseId, termId) { open = false }
        }
    }
}
