package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.EntityType
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 调课提案在确认/应用时的有效参数。缺失字段默认沿用源节次，预览必须如实展示默认值来源。 */
data class EffectiveRescheduleParams(
    val targetDate: LocalDate,
    val startPeriod: Int,
    val endPeriod: Int,
    val room: String,
    val periodInherited: Boolean,
    val roomInherited: Boolean
)

/** 预览与应用共用的纯 JVM 规划器：同一份 diff 既驱动确认页展示，也在写入前复核。 */
class InboxApplyPlanner(
    private val occurrenceLookup: InboxOccurrenceLookup,
    private val appliedFingerprintLookup: InboxAppliedFingerprintLookup,
    private val fingerprintOf: (ProposedAction) -> String
) {

    suspend fun buildPreview(actions: List<ProposedAction>, proposalKeys: List<String>? = null): ApplyPreview {
        val items = actions.mapIndexed { index, action ->
            val key = proposalKeys?.getOrNull(index) ?: ("preview-" + index)
            buildItem(key, action)
        }
        return ApplyPreview(items)
    }

    suspend fun buildItem(key: String, action: ProposedAction): ApplyPreviewItem {
        val duplicates = runCatching {
            appliedFingerprintLookup.findAppliedRefs(fingerprintOf(action), null)
        }.getOrDefault(emptyList())
        val duplicateWarnings = if (duplicates.isNotEmpty()) {
            listOf("相同内容的通知此前已应用过；确认后将收敛到已有记录，不重复创建")
        } else {
            emptyList()
        }
        return when (action) {
            is ProposedAction.ModifyCourseOccurrence -> buildCourseChangeItem(key, action, duplicates, duplicateWarnings)
            is ProposedAction.CreateEvent -> buildCreateEventItem(key, action, duplicates, duplicateWarnings)
            is ProposedAction.CreateTask -> buildCreateTaskItem(key, action, duplicates, duplicateWarnings)
            is ProposedAction.UpdateExisting -> buildUpdateExistingItem(key, action, duplicates, duplicateWarnings)
        }
    }

    private suspend fun buildCourseChangeItem(
        key: String,
        action: ProposedAction.ModifyCourseOccurrence,
        duplicates: List<cn.edu.haut.campus.core.model.EntityRef>,
        duplicateWarnings: List<String>
    ): ApplyPreviewItem {
        val occurrence = occurrenceLookup.findOccurrence(action.courseRef, action.date)
        val blocking = ArrayList<String>()
        val warnings = ArrayList<String>(duplicateWarnings)
        if (occurrence == null) {
            blocking += "未能在当前课表找到 " + action.date + " 的该课程节次；请核对通知日期或学期"
        }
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
                    after = change.reason ?: "（通知未说明）",
                    confidence = action.confidence["reason"],
                    editable = true
                )
            }
            is OccurrenceChange.Reschedule -> {
                kindLabel = "单次调课"
                title = courseLabel + " " + action.date + " 调课"
                if (occurrence != null) {
                    val effective = resolveRescheduleParams(change, occurrence)
                    if (effective.periodInherited) {
                        warnings += "未识别调入节次，默认沿用原节次；可在确认前修正"
                    }
                    if (effective.roomInherited) {
                        warnings += "未识别调入教室，默认沿用原教室；可在确认前修正"
                    }
                    fields += ApplyPreviewField(
                        key = "date",
                        label = "日期",
                        before = occurrence.date.toString(),
                        after = effective.targetDate.toString(),
                        confidence = action.confidence["targetDate"],
                        editable = true
                    )
                    fields += ApplyPreviewField(
                        key = "period",
                        label = "节次",
                        before = occurrence.periodLabel,
                        after = if (effective.startPeriod == effective.endPeriod) {
                            "第" + effective.startPeriod + "节"
                        } else {
                            "第" + effective.startPeriod + "-" + effective.endPeriod + "节"
                        },
                        confidence = action.confidence["targetPeriod"],
                        editable = true
                    )
                    val beforeTime = formatTimeRange(occurrence.startTime, occurrence.endTime)
                    val afterTime = if (change.startTime != null && change.endTime != null) {
                        formatTimeRange(change.startTime, change.endTime)
                    } else {
                        beforeTime
                    }
                    fields += ApplyPreviewField(
                        key = "time",
                        label = "时间",
                        before = beforeTime,
                        after = afterTime,
                        confidence = action.confidence["targetTime"]
                    )
                    fields += ApplyPreviewField(
                        key = "room",
                        label = "教室",
                        before = occurrence.room.ifBlank { "（无）" },
                        after = effective.room.ifBlank { "（无）" },
                        confidence = action.confidence["room"],
                        editable = true
                    )
                }
            }
            is OccurrenceChange.ChangeRoom -> {
                kindLabel = "单次换教室"
                title = courseLabel + " " + action.date + " 换教室"
                if (occurrence != null) {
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
            duplicateAppliedRefs = duplicates
        )
    }

    private fun buildCreateEventItem(
        key: String,
        action: ProposedAction.CreateEvent,
        duplicates: List<cn.edu.haut.campus.core.model.EntityRef>,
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
                ApplyPreviewField("end", "结束", null, endText ?: "（截止点）", action.confidence["date"], editable = true),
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
        duplicates: List<cn.edu.haut.campus.core.model.EntityRef>,
        duplicateWarnings: List<String>
    ): ApplyPreviewItem {
        val dueText = action.due?.toString() ?: "（无截止时间）"
        val warnings = ArrayList<String>(duplicateWarnings)
        if (action.due == null) {
            warnings += "未识别截止时间；可在确认前补充，或按无截止待办创建"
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
        duplicates: List<cn.edu.haut.campus.core.model.EntityRef>,
        duplicateWarnings: List<String>
    ): ApplyPreviewItem {
        val blocking = ArrayList<String>()
        // 切片二范围内没有任何解析器会产生 UpdateExisting；一旦未来解析器输出它，
        // 也必须等逐字段更新写入实现后才能应用，这里 fail-closed 而不是静默创建。
        blocking += "「更新已有事项」将在后续切片支持写入；本期仅展示差异，不可应用"
        if (action.target.type != EntityType.PERSONAL_EVENT) {
            blocking += "首期仅计划支持个人日程类目标；该目标类型不在支持范围"
        }
        val fields = action.diff.changes.map { change ->
            ApplyPreviewField(
                key = change.path,
                label = change.path,
                before = change.before?.toString(),
                after = change.after?.toString(),
                confidence = action.confidence[change.path],
                editable = false
            )
        }
        return ApplyPreviewItem(
            key = key,
            action = action,
            title = "更新 " + action.target.id,
            kindLabel = "更新已有事项",
            fields = fields,
            warnings = duplicateWarnings,
            blockingIssues = blocking,
            duplicateAppliedRefs = duplicates
        )
    }

    companion object {
        /** 调课有效参数的唯一出处：预览展示与写入执行必须使用同一结果，保证所见即所得。 */
        fun resolveRescheduleParams(
            change: OccurrenceChange.Reschedule,
            occurrence: InboxOccurrenceSnapshot
        ): EffectiveRescheduleParams {
            val startPeriod = change.startPeriod ?: occurrence.startPeriod
            val endPeriod = change.endPeriod ?: run {
                if (change.startPeriod != null) {
                    // 只识别出开始节次时，按源节次跨度平移，避免把多节连排压缩成单节。
                    val span = occurrence.endPeriod - occurrence.startPeriod
                    minOf(30, change.startPeriod + span)
                } else {
                    occurrence.endPeriod
                }
            }
            return EffectiveRescheduleParams(
                targetDate = change.targetDate,
                startPeriod = startPeriod,
                endPeriod = maxOf(startPeriod, endPeriod),
                room = change.room ?: occurrence.room,
                periodInherited = change.startPeriod == null,
                roomInherited = change.room == null
            )
        }

        private fun formatTimeRange(start: java.time.LocalTime?, end: java.time.LocalTime?): String {
            if (start == null || end == null) return "（时间待确认）"
            return start.toString() + "-" + end.toString()
        }
    }
}
