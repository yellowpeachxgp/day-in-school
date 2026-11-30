package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.PeriodTime
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 课表实际写入的调课参数与目标日期作息。 */
data class EffectiveRescheduleParams(
    val targetDate: LocalDate,
    val startPeriod: Int,
    val endPeriod: Int,
    val room: String,
    val startTime: LocalTime?,
    val endTime: LocalTime?
)

/** 生成确认页的有效差异，调课写入直接使用这里计算的参数。 */
object InboxApplyPlanner {
    fun buildItem(
        key: String,
        action: ProposedAction,
        occurrence: InboxOccurrenceSnapshot? = null,
        targetPeriods: Map<Int, PeriodTime> = emptyMap(),
        duplicates: List<EntityRef> = emptyList(),
        courseIssue: String? = null,
        existingTitle: String? = null,
        zone: ZoneId = ZoneId.of("Asia/Shanghai"),
        receivedAt: Instant? = null
    ): ApplyPreviewItem {
        val duplicateWarnings = if (duplicates.isNotEmpty()) {
            listOf("此通知已应用。确认后会关联原记录")
        } else {
            emptyList()
        }
        val preview = when (action) {
            is ProposedAction.ModifyCourseOccurrence ->
                buildCourseChangeItem(key, action, occurrence, targetPeriods, courseIssue, duplicates, duplicateWarnings)
            is ProposedAction.CreateEvent -> buildCreateEventItem(key, action, duplicates, duplicateWarnings)
            is ProposedAction.CreateTask -> buildCreateTaskItem(key, action, duplicates, duplicateWarnings, zone, receivedAt)
            is ProposedAction.UpdateExisting -> buildUpdateExistingItem(key, action, duplicates, duplicateWarnings, existingTitle, zone)
        }
        return if (action.generation == ProposalGeneration.MODEL_GENERATED) {
            preview.copy(warnings = listOf("候选字段由模型生成，请逐项核对") + preview.warnings)
        } else {
            preview
        }
    }

    private fun buildCourseChangeItem(
        key: String,
        action: ProposedAction.ModifyCourseOccurrence,
        occurrence: InboxOccurrenceSnapshot?,
        targetPeriods: Map<Int, PeriodTime>,
        courseIssue: String?,
        duplicates: List<EntityRef>,
        duplicateWarnings: List<String>
    ): ApplyPreviewItem {
        val blocking = ArrayList<String>()
        val warnings = ArrayList<String>(duplicateWarnings)
        if (action.expectedOccurrenceId != null) warnings += "此通知将更新已识别的课程实例"
        if (duplicates.isEmpty()) {
            if (courseIssue != null) blocking += courseIssue
            if (occurrence == null && courseIssue == null) {
                blocking += "未能在当前课表找到 " + action.date + " 的唯一课程实例，请核对原通知"
            }
        }
        var effectiveReschedule: EffectiveRescheduleParams? = null
        val courseLabel = occurrence?.courseName ?: action.courseRef.id
        val fields = ArrayList<ApplyPreviewField>()
        var title = courseLabel
        val kindLabel: String
        when (val change = action.change) {
            is OccurrenceChange.Cancel -> {
                kindLabel = "单次停课"
                title = courseLabel + " " + action.date + " 停课"
                if (occurrence != null) {
                    fields += ApplyPreviewField(
                        key = "occurrence",
                        label = "原节次",
                        before = occurrence.date.toString() + " " + occurrence.periodLabel +
                            (if (occurrence.room.isNotBlank()) " " + occurrence.room else ""),
                        after = "停课",
                        confidence = action.confidence["course"]
                    )
                }
                fields += ApplyPreviewField(
                    key = "reason",
                    label = "原因",
                    before = null,
                    after = change.reason ?: "单次停课",
                    confidence = action.confidence["reason"],
                    editable = true
                )
            }
            is OccurrenceChange.Reschedule -> {
                kindLabel = "单次调课"
                title = courseLabel + " " + action.date + " 调课"
                if (occurrence != null) {
                    val effective = resolveRescheduleParams(change, occurrence, targetPeriods, warnings, blocking)
                    effectiveReschedule = effective
                    fields += ApplyPreviewField(
                        "date", "日期", occurrence.date.toString(), change.targetDate.toString(),
                        action.confidence["targetDate"], editable = true
                    )
                    fields += ApplyPreviewField(
                        "period", "节次", occurrence.periodLabel,
                        effective?.let { periodLabel(it.startPeriod, it.endPeriod) } ?: "请选择节次",
                        action.confidence["targetPeriod"], editable = true
                    )
                    fields += ApplyPreviewField(
                        "time", "时间", formatTimeRange(occurrence.startTime, occurrence.endTime),
                        formatTimeRange(effective?.startTime, effective?.endTime),
                        action.confidence["targetTime"]
                    )
                    fields += ApplyPreviewField(
                        "room", "教室", occurrence.room.ifBlank { "（无）" },
                        effective?.room?.ifBlank { "（无）" } ?: (change.room ?: occurrence.room).ifBlank { "（无）" },
                        action.confidence["room"], editable = true
                    )
                }
            }
            is OccurrenceChange.ChangeRoom -> {
                kindLabel = "单次换教室"
                title = courseLabel + " " + action.date + " 换教室"
                if (occurrence != null) {
                    if (occurrence.endPeriod > 12) blocking += "原节次超出课表可写范围"
                    fields += ApplyPreviewField(
                        key = "room",
                        label = "教室",
                        before = occurrence.room.ifBlank { "（无）" },
                        after = change.room,
                        confidence = action.confidence["room"],
                        editable = true
                    )
                }
            }
        }
        return ApplyPreviewItem(
            key = key,
            action = action,
            title = title,
            kindLabel = kindLabel,
            fields = fields,
            warnings = warnings,
            blockingIssues = blocking,
            duplicateAppliedRefs = duplicates,
            effectiveReschedule = effectiveReschedule
        )
    }

    private fun buildCreateEventItem(
        key: String,
        action: ProposedAction.CreateEvent,
        duplicates: List<EntityRef>,
        duplicateWarnings: List<String>
    ): ApplyPreviewItem {
        val draft = action.draft
        val warnings = ArrayList<String>(duplicateWarnings)
        if ((action.confidence["title"] ?: Confidence.HIGH) == Confidence.LOW) {
            warnings += "标题置信度低，请在确认前核对"
        }
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val startText = draft.start.atZone(draft.zone).toLocalDateTime().format(formatter)
        val endText = draft.end?.atZone(draft.zone)?.toLocalDateTime()?.format(formatter)
        return ApplyPreviewItem(
            key = key,
            action = action,
            title = draft.title,
            kindLabel = "新建日程",
            fields = listOf(
                ApplyPreviewField("title", "标题", null, draft.title, action.confidence["title"], editable = true),
                ApplyPreviewField("start", "开始", null, startText, action.confidence["date"], editable = true),
                ApplyPreviewField("end", "结束", null, endText ?: "（未注明）", action.confidence["date"], editable = true),
                ApplyPreviewField("place", "地点", null, draft.placeText ?: "（无）", action.confidence["place"], editable = true),
                ApplyPreviewField("note", "备注", null, draft.note ?: "（无）", null, editable = true)
            ),
            warnings = warnings,
            blockingIssues = emptyList(),
            duplicateAppliedRefs = duplicates
        )
    }

    private fun buildCreateTaskItem(
        key: String,
        action: ProposedAction.CreateTask,
        duplicates: List<EntityRef>,
        duplicateWarnings: List<String>,
        zone: ZoneId,
        receivedAt: Instant?
    ): ApplyPreviewItem {
        val dueText = action.due?.let { displayInstant(it, zone) } ?: "（无截止时间）"
        val warnings = ArrayList<String>(duplicateWarnings)
        if (action.due == null) {
            warnings += if (receivedAt == null) {
                "待办没有截止时间，可在确认前补充"
            } else {
                "待办没有截止时间，按通知接收时间排列（" + displayInstant(receivedAt, zone) + "）"
            }
        }
        return ApplyPreviewItem(
            key = key,
            action = action,
            title = action.title,
            kindLabel = "新建待办",
            fields = listOf(
                ApplyPreviewField("title", "标题", null, action.title, action.confidence["title"], editable = true),
                ApplyPreviewField("due", "截止时间", null, dueText, action.confidence["date"], editable = true),
                ApplyPreviewField(
                    "checklist",
                    "清单",
                    null,
                    if (action.checklist.isEmpty()) "（无）" else action.checklist.joinToString("；"),
                    null,
                    editable = true
                )
            ),
            warnings = warnings,
            blockingIssues = emptyList(),
            duplicateAppliedRefs = duplicates
        )
    }

    private fun buildUpdateExistingItem(
        key: String,
        action: ProposedAction.UpdateExisting,
        duplicates: List<EntityRef>,
        duplicateWarnings: List<String>,
        existingTitle: String?,
        zone: ZoneId
    ): ApplyPreviewItem {
        val blocking = if (
            action.target.type != EntityType.PERSONAL_EVENT || existingTitle == null && duplicates.isEmpty()
        ) listOf("原事项缺失或已经变化，请核对原记录") else emptyList()
        val fields = action.diff.changes.map { change ->
            val label = when (change.path) {
                "/start" -> "时间"
                "/end" -> "结束时间"
                "/placeText" -> "地点"
                else -> "事项字段"
            }
            fun display(value: String?): String? {
                return if (value != null && change.path in setOf("/start", "/end")) {
                    displayInstant(Instant.parse(value), zone)
                } else {
                    value
                }
            }
            ApplyPreviewField(
                change.path, label, display(change.before?.stringOrNull()), display(change.after?.stringOrNull()),
                action.confidence[change.path]
            )
        }
        return ApplyPreviewItem(
            key = key,
            action = action,
            title = existingTitle ?: "更新已有事项",
            kindLabel = "更新已有事项",
            fields = fields,
            warnings = duplicateWarnings,
            blockingIssues = blocking,
            duplicateAppliedRefs = duplicates
        )
    }

    private fun displayInstant(instant: Instant, zone: ZoneId): String =
        instant.atZone(zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))

    private fun resolveRescheduleParams(
        change: OccurrenceChange.Reschedule,
        occurrence: InboxOccurrenceSnapshot,
        targetPeriods: Map<Int, PeriodTime>,
        warnings: MutableList<String>,
        blocking: MutableList<String>
    ): EffectiveRescheduleParams? {
        if (change.clockRequiresSelection) {
            blocking += "通知中的多个钟点无法确定调入范围。请输入目标节次，或填写「原节次」。"
            return null
        }
        val span = occurrence.endPeriod - occurrence.startPeriod
        val hasClock = change.startTime != null || change.endTime != null
        val clockRange = if (hasClock) {
            val rawTime = (change.startTime?.toString() ?: "未注明") + "–" + (change.endTime?.toString() ?: "未注明")
            val match = clockPeriodRange(change, span, targetPeriods)
            if (match == null) {
                blocking += "通知钟点 $rawTime 无法唯一对应目标日期的作息。请输入目标节次，或填写「原节次」。"
                return null
            }
            warnings += "通知钟点 $rawTime 按目标日期的作息转换为 " + periodLabel(match.first, match.second)
            if ((change.startTime == null && change.startPeriod == null) ||
                (change.endTime == null && change.endPeriod == null)
            ) {
                warnings += "未注明的边界按原课程节数推算，最终钟点见上方"
            }
            match
        } else {
            null
        }
        val start = clockRange?.first ?: change.startPeriod ?: occurrence.startPeriod
        val end = clockRange?.second ?: change.endPeriod ?: if (change.startPeriod == null) {
            occurrence.endPeriod
        } else {
            start + occurrence.endPeriod - occurrence.startPeriod
        }
        if (change.startPeriod != null && change.endPeriod == null && clockRange == null) {
            warnings += "通知只提供开始节次，按原课程节数预览为 " + periodLabel(start, end)
        }
        val room = (change.room ?: occurrence.room).trim().ifBlank { occurrence.room }
        if (clockRange == null && change.startPeriod == null) warnings += "调入沿用原节次，钟点按目标日作息显示"
        if (change.room == null) warnings += "调入沿用原教室"
        if (!validPeriodRange(start, end, targetPeriods)) {
            blocking += "目标日作息不包含完整有效的节次范围，请重新选择调入节次"
            return null
        }
        return EffectiveRescheduleParams(
            change.targetDate, start, end, room,
            targetPeriods.getValue(start).startLocalTime, targetPeriods.getValue(end).endLocalTime
        )
    }

    private fun clockPeriodRange(
        change: OccurrenceChange.Reschedule,
        span: Int,
        periods: Map<Int, PeriodTime>
    ): Pair<Int, Int>? {
        val starts = periods.values.filter {
            (change.startTime == null || it.startLocalTime == change.startTime) &&
                (change.startPeriod == null || it.periodNo == change.startPeriod)
        }
        val ends = periods.values.filter {
            (change.endTime == null || it.endLocalTime == change.endTime) &&
                (change.endPeriod == null || it.periodNo == change.endPeriod)
        }
        val needsSpan = change.startTime == null && change.startPeriod == null ||
            change.endTime == null && change.endPeriod == null
        return starts.flatMap { start ->
            ends.filter { end ->
                (!needsSpan || end.periodNo - start.periodNo == span) &&
                    validPeriodRange(start.periodNo, end.periodNo, periods)
            }.map { end -> start.periodNo to end.periodNo }
        }.singleOrNull()
    }

    private fun validPeriodRange(start: Int, end: Int, periods: Map<Int, PeriodTime>): Boolean {
        if (start !in 1..12 || end !in start..12) return false
        val rows = (start..end).map { periods[it] ?: return false }
        return rows.all { it.endLocalTime.isAfter(it.startLocalTime) } &&
            rows.zipWithNext().all { (a, b) -> !b.startLocalTime.isBefore(a.endLocalTime) }
    }

    private fun periodLabel(start: Int, end: Int): String =
        if (start == end) "第${start}节" else "第${start}-${end}节"

    private fun formatTimeRange(start: LocalTime?, end: LocalTime?): String =
        if (start == null || end == null) "（时间待确认）" else "$start–$end"
}
