package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/**
 * 确认页逐字段修正的唯一入口。edits 只包含用户真正改过的字段；
 * 修正后的字段置信度升为 HIGH（用户确认是最强证据），sourceSpans 保持不变。
 * 与确认页「留空保持预览值」的承诺一致：空白输入一律视为未修正；
 * 待办截止时间可用显式「无」清除。所有解析失败都以中文消息 fail-closed，绝不用猜测值静默替换。
 */
object InboxActionEditor {
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT)
    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT)

    fun applyEdits(action: ProposedAction, edits: Map<String, String>, zone: ZoneId): ProposedAction {
        val values = edits.filterValues { it.isNotBlank() }
        if (values.isEmpty()) return action
        return when (action) {
            is ProposedAction.ModifyCourseOccurrence -> editCourseChange(action, values)
            is ProposedAction.CreateEvent -> editCreateEvent(action, values, zone)
            is ProposedAction.CreateTask -> editCreateTask(action, values, zone)
            is ProposedAction.UpdateExisting -> throw IllegalArgumentException("请核对原事项和通知中的更新内容")
        }
    }

    private fun editCourseChange(
        action: ProposedAction.ModifyCourseOccurrence,
        edits: Map<String, String>
    ): ProposedAction.ModifyCourseOccurrence {
        val change = action.change
        val newChange = when (change) {
            is OccurrenceChange.Cancel -> {
                val reason = edits["reason"]?.trim()?.takeIf { it.isNotEmpty() }
                if (reason != null) {
                    change.copy(reason = reason)
                } else {
                    change
                }
            }
            is OccurrenceChange.Reschedule -> {
                var targetDate = change.targetDate
                var clockRequiresSelection = change.clockRequiresSelection
                var startTime = change.startTime
                var endTime = change.endTime
                var startPeriod = change.startPeriod
                var endPeriod = change.endPeriod
                var room = change.room
                var touched = false
                edits["date"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                    targetDate = parseDate(raw)
                    touched = true
                }
                edits["period"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                    val range = if (raw == "原节次") null else parsePeriodRange(raw)
                    startPeriod = range?.first
                    endPeriod = range?.second
                    startTime = null
                    endTime = null
                    clockRequiresSelection = false
                    touched = true
                }
                edits["room"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                    // 与确认页「留空保持预览值」的承诺一致：空白一律不改动，不清空已有教室。
                    room = raw
                    touched = true
                }
                if (touched) {
                    OccurrenceChange.Reschedule(
                        targetDate = targetDate,
                        startTime = startTime,
                        endTime = endTime,
                        startPeriod = startPeriod,
                        endPeriod = endPeriod,
                        room = room,
                        clockRequiresSelection = clockRequiresSelection
                    )
                } else {
                    change
                }
            }
            is OccurrenceChange.ChangeRoom -> {
                val room = edits["room"]?.trim()?.takeIf { it.isNotEmpty() }
                if (room != null) change.copy(room = room) else change
            }
        }
        return action.copy(
            change = newChange,
            confidence = action.confidence + edits.keys.associateWith { Confidence.HIGH }
        )
    }

    private fun editCreateEvent(
        action: ProposedAction.CreateEvent,
        edits: Map<String, String>,
        zone: ZoneId
    ): ProposedAction.CreateEvent {
        var draft = action.draft
        edits["title"]?.trim()?.takeIf { it.isNotEmpty() }?.let { draft = draft.copy(title = it) }
        val start = edits["start"]?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { parseDateTime(it).atZone(zone).toInstant() } ?: draft.start
        val end = edits["end"]?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { parseDateTime(it).atZone(zone).toInstant() } ?: draft.end
        draft = draft.copy(
            start = start,
            end = end,
            timeSemantics = if (end == null) draft.timeSemantics else TimelineTimeSemantics.TIMED
        )
        edits["place"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            draft = draft.copy(placeText = raw)
        }
        edits["note"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            draft = draft.copy(note = raw)
        }
        return action.copy(
            draft = draft,
            confidence = action.confidence + edits.keys.associateWith { Confidence.HIGH }
        )
    }

    private fun editCreateTask(
        action: ProposedAction.CreateTask,
        edits: Map<String, String>,
        zone: ZoneId
    ): ProposedAction.CreateTask {
        var title = action.title
        var due = action.due
        var checklist = action.checklist
        edits["title"]?.trim()?.takeIf { it.isNotEmpty() }?.let { title = it }
        edits["due"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            due = if (raw == "无") {
                null
            } else {
                parseDateTime(raw).atZone(zone).toInstant()
            }
        }
        edits["checklist"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            checklist = raw.split('\n', '；', ';')
                .map { it.trim().removePrefix("-").trim() }
                .filter { it.isNotEmpty() }
                .take(100)
        }
        return action.copy(
            title = title,
            due = due,
            checklist = checklist,
            confidence = action.confidence + edits.keys.associateWith { Confidence.HIGH }
        )
    }

    private fun parseDate(raw: String): LocalDate {
        return try {
            LocalDate.parse(raw, dateFormatter)
        } catch (error: DateTimeParseException) {
            throw IllegalArgumentException("日期格式应为 yyyy-MM-dd，例如 2026-12-01")
        }
    }

    private fun parseDateTime(raw: String): LocalDateTime {
        return try {
            LocalDateTime.parse(raw, dateTimeFormatter)
        } catch (error: DateTimeParseException) {
            throw IllegalArgumentException("时间格式应为 yyyy-MM-dd HH:mm，例如 2026-12-01 19:00")
        }
    }

    /** 接受「第3-4节」「3-4」「3」「第3节」；上界校验沿用 OccurrenceChange 自身 invariant。 */
    internal fun parsePeriodRange(raw: String): Pair<Int, Int> {
        val cleaned = raw.replace("第", "").replace("节", "").trim()
        val parts = cleaned.split('-', '—', '~', '－').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty() || parts.size > 2) throw IllegalArgumentException("节次格式应为 3-4 或 第3-4节")
        val start = parts[0].toIntOrNull() ?: throw IllegalArgumentException("节次必须是数字")
        val end = if (parts.size == 2) {
            parts[1].toIntOrNull() ?: throw IllegalArgumentException("节次必须是数字")
        } else {
            start
        }
        if (start !in 1..30 || end !in 1..30 || end < start) throw IllegalArgumentException("节次范围非法")
        return start to end
    }
}
