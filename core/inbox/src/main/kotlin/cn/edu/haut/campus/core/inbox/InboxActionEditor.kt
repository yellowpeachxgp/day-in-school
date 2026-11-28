package cn.edu.haut.campus.core.inbox

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * 确认页逐字段修正的唯一入口。edits 只包含用户真正改过的字段；
 * 修正后的字段置信度升为 HIGH（用户确认是最强证据），sourceSpans 保持不变。
 * 所有解析失败都以中文消息 fail-closed，绝不用猜测值静默替换。
 */
object InboxActionEditor {
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun applyEdits(action: ProposedAction, edits: Map<String, String>, zone: ZoneId): ProposedAction {
        if (edits.isEmpty()) return action
        return when (action) {
            is ProposedAction.ModifyCourseOccurrence -> editCourseChange(action, edits)
            is ProposedAction.CreateEvent -> editCreateEvent(action, edits, zone)
            is ProposedAction.CreateTask -> editCreateTask(action, edits, zone)
            is ProposedAction.UpdateExisting -> throw IllegalArgumentException("更新类候选暂不支持逐字段修正")
        }
    }

    private fun editCourseChange(
        action: ProposedAction.ModifyCourseOccurrence,
        edits: Map<String, String>
    ): ProposedAction.ModifyCourseOccurrence {
        val change = action.change
        val newChange = when (change) {
            is OccurrenceChange.Cancel -> {
                val reason = edits["reason"]?.trim()
                if (reason != null) {
                    change.copy(reason = reason.ifBlank { null })
                } else {
                    change
                }
            }
            is OccurrenceChange.Reschedule -> {
                var targetDate = change.targetDate
                var startPeriod = change.startPeriod
                var endPeriod = change.endPeriod
                var room = change.room
                var touched = false
                edits["date"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                    targetDate = parseDate(raw)
                    touched = true
                }
                edits["period"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                    val range = parsePeriodRange(raw)
                    startPeriod = range.first
                    endPeriod = range.second
                    touched = true
                }
                edits["room"]?.trim()?.let { raw ->
                    room = raw.ifBlank { null }
                    touched = true
                }
                if (touched) {
                    OccurrenceChange.Reschedule(
                        targetDate = targetDate,
                        startTime = change.startTime,
                        endTime = change.endTime,
                        startPeriod = startPeriod,
                        endPeriod = endPeriod,
                        room = room
                    )
                } else {
                    change
                }
            }
            is OccurrenceChange.ChangeRoom -> {
                val room = edits["room"]?.trim()
                if (!room.isNullOrEmpty()) change.copy(room = room) else change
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
        edits["start"]?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
            val local = parseDateTime(raw)
            draft = draft.copy(start = local.atZone(zone).toInstant())
        }
        edits["end"]?.trim()?.let { raw ->
            if (raw.isEmpty()) {
                // 清空结束时间意味着改为截止点语义；TIMED 不允许 null end，需同步调整。
                draft = draft.copy(
                    end = null,
                    timeSemantics = TimelineTimeSemanticsSafe.deadlineOrKeep(draft.timeSemantics)
                )
            } else {
                val local = parseDateTime(raw)
                draft = draft.copy(end = local.atZone(zone).toInstant())
            }
        }
        edits["place"]?.trim()?.let { raw ->
            draft = draft.copy(placeText = raw.ifBlank { null })
        }
        edits["note"]?.trim()?.let { raw ->
            draft = draft.copy(note = raw.ifBlank { null })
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
        edits["due"]?.trim()?.let { raw ->
            due = if (raw.isEmpty()) {
                null
            } else {
                parseDateTime(raw).atZone(zone).toInstant()
            }
        }
        edits["checklist"]?.let { raw ->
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

/** TIMED 语义下清空 end 是非法组合；转 DEADLINE，其他语义保持。 */
private object TimelineTimeSemanticsSafe {
    fun deadlineOrKeep(current: cn.edu.haut.campus.core.timeline.TimelineTimeSemantics): cn.edu.haut.campus.core.timeline.TimelineTimeSemantics {
        return when (current) {
            cn.edu.haut.campus.core.timeline.TimelineTimeSemantics.TIMED ->
                cn.edu.haut.campus.core.timeline.TimelineTimeSemantics.DEADLINE
            else -> current
        }
    }
}
