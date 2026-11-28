package cn.edu.haut.campus.core.inbox.ai

import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.NoticeFingerprintFactory
import cn.edu.haut.campus.core.inbox.NoticeProposalValidator
import cn.edu.haut.campus.core.inbox.OccurrenceChange
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.ParseIssue
import cn.edu.haut.campus.core.inbox.ParseIssueKind
import cn.edu.haut.campus.core.inbox.ProposalGeneration
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** strict JSON + 原文证据反查 + 共用候选验证。AI 输出的任何实体 id 都不会被信任。 */
class AiNoticeResponseDecoder(
    private val maxActions: Int = MAX_ACTIONS,
    private val maxResponseChars: Int = MAX_RESPONSE_CHARS
) {
    init {
        require(maxActions in 1..32) { "AI 动作数量上限非法" }
        require(maxResponseChars in 4096..512_000) { "AI 响应长度上限非法" }
    }

    fun decode(
        responseText: String,
        input: ExtractedText,
        ctx: ParseContext
    ): AiNoticeDecodeResult {
        if (responseText.isBlank() || responseText.length > maxResponseChars) {
            return AiNoticeDecodeResult.invalidResponse()
        }
        val root = try {
            Json.parse(responseText)
        } catch (_: Exception) {
            return AiNoticeDecodeResult.invalidResponse()
        }
        val rootObject = root.asObjOrNull ?: return AiNoticeDecodeResult.invalidResponse()
        val actionValues = rootObject.arr("actions") ?: return AiNoticeDecodeResult.invalidResponse()
        if (actionValues.size > maxActions) return AiNoticeDecodeResult.invalidResponse()

        val validCandidates = ArrayList<ProposedAction>()
        val issues = ArrayList<ParseIssue>()
        var rejectedCount = 0
        actionValues.forEachIndexed { index, value ->
            when (val decoded = decodeCandidate(value, input, ctx)) {
                is CandidateDecode.Valid -> {
                    val validation = NoticeProposalValidator.validate(listOf(decoded.action), input, ctx)
                    if (validation.actions.isEmpty()) {
                        rejectedCount += 1
                        issues += ParseIssue(
                            kind = ParseIssueKind.INVALID_CANDIDATE,
                            message = "第 " + (index + 1) + " 个 AI 候选未通过共用候选验证"
                        )
                    } else {
                        validCandidates += decoded.action
                    }
                }
                is CandidateDecode.Invalid -> {
                    rejectedCount += 1
                    issues += ParseIssue(
                        kind = ParseIssueKind.INVALID_CANDIDATE,
                        message = "第 " + (index + 1) + " 个 AI 候选无效：" + decoded.reason
                    )
                }
            }
        }

        val deduped = LinkedHashMap<String, ProposedAction>()
        validCandidates.forEach { action ->
            val fingerprint = runCatching { NoticeFingerprintFactory.fingerprint(ctx.scope, action) }.getOrNull()
            if (fingerprint == null) {
                rejectedCount += 1
                issues += ParseIssue(ParseIssueKind.INVALID_CANDIDATE, "AI 候选无法生成稳定指纹")
            } else if (deduped.putIfAbsent(fingerprint, action) != null) {
                rejectedCount += 1
                issues += ParseIssue(ParseIssueKind.INVALID_CANDIDATE, "AI 候选与前一候选语义重复")
            }
        }
        return AiNoticeDecodeResult(
            invalidResponse = false,
            actions = deduped.values.toList(),
            issues = issues.distinct(),
            rejectedCandidateCount = rejectedCount
        )
    }

    private fun decodeCandidate(
        value: JsonValue,
        input: ExtractedText,
        ctx: ParseContext
    ): CandidateDecode {
        return try {
            val obj = value.asObjOrNull ?: invalidCandidate("候选必须是 object")
            val evidence = decodeEvidence(obj, input)
            val confidence = decodeConfidence(obj)
            val action = when (requiredString(obj, "type", 64)) {
                "create_event" -> decodeCreateEvent(obj, evidence, confidence, ctx)
                "create_task" -> decodeCreateTask(obj, evidence, confidence, ctx)
                "modify_course_occurrence" -> decodeModifyCourse(obj, evidence, confidence, ctx)
                "update_existing" -> invalidCandidate("AI 不得伪造 UpdateExisting 目标")
                else -> invalidCandidate("未知候选类型")
            }
            CandidateDecode.Valid(action)
        } catch (invalid: InvalidCandidate) {
            CandidateDecode.Invalid(invalid.reason)
        } catch (_: IllegalArgumentException) {
            CandidateDecode.Invalid("候选字段未通过领域 invariant")
        }
    }

    private fun decodeCreateEvent(
        obj: JsonValue.Obj,
        evidence: List<TextSpan>,
        confidence: Map<String, Confidence>,
        ctx: ParseContext
    ): ProposedAction {
        val title = requiredString(obj, "title", 256)
        val date = requiredDate(obj, "date")
        val startTime = requiredTime(obj, "startTime")
        val endTime = optionalTime(obj, "endTime")
        val placeText = optionalString(obj, "placeText", 512)
        val note = optionalString(obj, "note", 2048)
        requireConfidence(
            confidence,
            listOfNotNull("title", "date", "time", "action", if (endTime != null) "endTime" else null, if (placeText != null) "room" else null, if (note != null) "note" else null)
        )
        val start = date.atTime(startTime).atZone(ctx.zone).toInstant()
        val end = endTime?.let { date.atTime(it).atZone(ctx.zone).toInstant() }
        if (end != null && !end.isAfter(start)) invalidCandidate("活动结束时间必须晚于开始时间")
        val draft = PersonalEventDraft(
            scope = ctx.scope,
            kind = TimelineKind.PERSONAL,
            title = title,
            note = note,
            start = start,
            end = end,
            timeSemantics = if (end == null) TimelineTimeSemantics.UNCERTAIN else TimelineTimeSemantics.TIMED,
            zone = ctx.zone,
            placeText = placeText,
            busy = if (end == null) BusyLevel.FREE else BusyLevel.BUSY,
            termId = ctx.term.termId,
            provenance = ctx.provenance,
            links = emptyList()
        )
        return ProposedAction.CreateEvent(
            draft = draft,
            confidence = confidence,
            sourceSpans = evidence,
            generation = ProposalGeneration.MODEL_GENERATED
        )
    }

    private fun decodeCreateTask(
        obj: JsonValue.Obj,
        evidence: List<TextSpan>,
        confidence: Map<String, Confidence>,
        ctx: ParseContext
    ): ProposedAction {
        val title = requiredString(obj, "title", 256)
        val dueDate = requiredDate(obj, "dueDate")
        val dueTime = optionalTime(obj, "dueTime")
        val rawChecklist = obj.obj("checklist")
        val checklistValue = when {
            rawChecklist == null -> emptyList()
            rawChecklist == JsonValue.Null -> invalidCandidate("字段 checklist 必须是 string array")
            else -> rawChecklist.asArrOrNull?.items ?: invalidCandidate("字段 checklist 必须是 string array")
        }
        if (checklistValue.size > 100) invalidCandidate("任务清单数量超限")
        val checklist = checklistValue.map { item ->
            val text = (item as? JsonValue.Str)?.value ?: invalidCandidate("任务清单项必须是字符串")
            if (text.isBlank() || text.length > 512 || text.any { it.isISOControl() }) invalidCandidate("任务清单项非法")
            text
        }
        val requiredKeys = arrayListOf("title", "date", "action")
        if (dueTime != null || confidence.containsKey("dueTime")) requiredKeys += "dueTime"
        if (checklist.isNotEmpty()) requiredKeys += "checklist"
        requireConfidence(confidence, requiredKeys)
        val effectiveConfidence = if (dueTime == null) confidence + ("dueTime" to Confidence.LOW) else confidence
        val due = dueDate.atTime(dueTime ?: LocalTime.of(23, 59)).atZone(ctx.zone).toInstant()
        return ProposedAction.CreateTask(
            title = title,
            due = due,
            checklist = checklist,
            confidence = effectiveConfidence,
            sourceSpans = evidence,
            generation = ProposalGeneration.MODEL_GENERATED
        )
    }

    private fun decodeModifyCourse(
        obj: JsonValue.Obj,
        evidence: List<TextSpan>,
        confidence: Map<String, Confidence>,
        ctx: ParseContext
    ): ProposedAction {
        val courseIndex = requiredInt(obj, "courseIndex")
        if (courseIndex !in 1..ctx.courses.size) invalidCandidate("courseIndex 不在课程目录内")
        val sourceDate = requiredDate(obj, "sourceDate")
        val changeObj = obj.obj("change")?.asObjOrNull ?: invalidCandidate("缺少字段 change")
        val change = when (requiredString(changeObj, "kind", 32)) {
            "cancel" -> OccurrenceChange.Cancel(reason = optionalString(changeObj, "reason", 512))
            "reschedule" -> OccurrenceChange.Reschedule(
                targetDate = requiredDate(changeObj, "targetDate"),
                startTime = optionalTime(changeObj, "startTime"),
                endTime = optionalTime(changeObj, "endTime"),
                startPeriod = optionalInt(changeObj, "startPeriod"),
                endPeriod = optionalInt(changeObj, "endPeriod"),
                room = optionalString(changeObj, "room", 128)
            )
            "change_room" -> OccurrenceChange.ChangeRoom(
                room = requiredString(changeObj, "room", 128),
                // buildingId 是实体/图数据标识，绝不能信任模型输出；只有后续本地 campus graph
                // 白名单映射能填它。这里显式丢弃模型给出的任何 buildingId。
                buildingId = null
            )
            else -> invalidCandidate("未知课程变更类型")
        }
        val requiredKeys = arrayListOf("course", "date", "action")
        when (val current = change) {
            is OccurrenceChange.Cancel -> if (current.reason != null) requiredKeys += "reason"
            is OccurrenceChange.Reschedule -> {
                requiredKeys += "targetDate"
                if (current.startTime != null || current.endTime != null) requiredKeys += "targetTime"
                if (current.startPeriod != null || current.endPeriod != null) requiredKeys += "targetPeriod"
                if (current.room != null) requiredKeys += "room"
            }
            is OccurrenceChange.ChangeRoom -> requiredKeys += "room"
        }
        requireConfidence(confidence, requiredKeys)
        return ProposedAction.ModifyCourseOccurrence(
            courseRef = ctx.courses[courseIndex - 1].ref,
            date = sourceDate,
            change = change,
            confidence = confidence,
            sourceSpans = evidence,
            generation = ProposalGeneration.MODEL_GENERATED
        )
    }

    private fun decodeEvidence(obj: JsonValue.Obj, input: ExtractedText): List<TextSpan> {
        val values = obj.arr("evidence") ?: invalidCandidate("缺少字段 evidence")
        if (values.isEmpty() || values.size > 8) invalidCandidate("evidence 数量非法")
        val spans = values.map { value ->
            val evidence = value.asObjOrNull ?: invalidCandidate("evidence 必须是 object")
            val lineIndex = requiredInt(evidence, "lineIndex")
            val text = requiredString(evidence, "text", 120)
            if (text.length < 2 || text.none { it.isLetterOrDigit() }) invalidCandidate("evidence 文本过短或无有效字符")
            val line = input.lines.firstOrNull { it.lineIndex == lineIndex } ?: invalidCandidate("evidence 行号不存在")
            val positions = ArrayList<Int>()
            var position = line.text.indexOf(text)
            while (position >= 0) {
                positions += position
                position = line.text.indexOf(text, position + 1)
            }
            if (positions.size != 1) invalidCandidate("evidence 必须在对应行唯一出现")
            val start = line.startOffset + positions.single()
            input.span(start, start + text.length)
        }.distinct()
        if (spans.size != values.size) invalidCandidate("evidence 不能重复")
        return spans
    }

    private fun decodeConfidence(obj: JsonValue.Obj): Map<String, Confidence> {
        val confidenceObj = obj.obj("confidence")?.asObjOrNull ?: invalidCandidate("缺少字段 confidence")
        if (confidenceObj.fields.isEmpty()) invalidCandidate("confidence 不能为空")
        val decoded = LinkedHashMap<String, Confidence>()
        confidenceObj.fields.forEach { (key, value) ->
            if (key.isBlank() || key.length > 64 || key.any { it.isISOControl() || it.isWhitespace() }) {
                invalidCandidate("confidence 字段名非法")
            }
            val raw = (value as? JsonValue.Str)?.value ?: invalidCandidate("confidence 值必须是字符串")
            decoded[key] = when (raw.lowercase(Locale.ROOT)) {
                // 模型自评 HIGH 不等于规则解析的确定性 HIGH；进入候选管道前统一降一档。
                "high" -> Confidence.MEDIUM
                "medium" -> Confidence.MEDIUM
                "low" -> Confidence.LOW
                else -> invalidCandidate("confidence 值非法")
            }
        }
        return decoded
    }

    private fun requireConfidence(confidence: Map<String, Confidence>, requiredKeys: List<String>) {
        requiredKeys.distinct().forEach { key ->
            if (!confidence.containsKey(key)) invalidCandidate("缺少 confidence." + key)
        }
    }

    private fun requiredString(obj: JsonValue.Obj, key: String, maxLength: Int): String {
        val value = obj.str(key) ?: invalidCandidate("缺少字段 " + key)
        if (value.isBlank() || value.length > maxLength || value.any { it.isISOControl() }) {
            invalidCandidate("字段 " + key + " 非法")
        }
        return value
    }

    private fun optionalString(obj: JsonValue.Obj, key: String, maxLength: Int): String? {
        val raw = obj.obj(key) ?: return null
        if (raw == JsonValue.Null) return null
        val value = raw.stringOrNull() ?: invalidCandidate("字段 " + key + " 必须是字符串或 null")
        if (value.isBlank() || value.length > maxLength || value.any { it.isISOControl() }) {
            invalidCandidate("字段 " + key + " 非法")
        }
        return value
    }

    private fun requiredDate(obj: JsonValue.Obj, key: String): LocalDate {
        val raw = requiredString(obj, key, 10)
        if (!raw.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) invalidCandidate("字段 " + key + " 必须是 ISO 日期")
        return runCatching { LocalDate.parse(raw) }.getOrElse { invalidCandidate("字段 " + key + " 必须是有效日期") }
    }

    private fun requiredTime(obj: JsonValue.Obj, key: String): LocalTime {
        val raw = requiredString(obj, key, 5)
        return parseTime(raw, key)
    }

    private fun optionalTime(obj: JsonValue.Obj, key: String): LocalTime? {
        val raw = optionalString(obj, key, 5) ?: return null
        return parseTime(raw, key)
    }

    private fun parseTime(raw: String, key: String): LocalTime {
        if (!raw.matches(Regex("\\d{2}:\\d{2}"))) invalidCandidate("字段 " + key + " 必须是 HH:mm")
        return runCatching { LocalTime.parse(raw) }.getOrElse { invalidCandidate("字段 " + key + " 必须是有效时刻") }
    }

    private fun requiredInt(obj: JsonValue.Obj, key: String): Int {
        val raw = obj.obj(key) ?: invalidCandidate("缺少字段 " + key)
        return strictInt(raw) ?: invalidCandidate("字段 " + key + " 必须是整数")
    }

    private fun optionalInt(obj: JsonValue.Obj, key: String): Int? {
        val raw = obj.obj(key) ?: return null
        if (raw == JsonValue.Null) return null
        return strictInt(raw) ?: invalidCandidate("字段 " + key + " 必须是整数或 null")
    }

    private fun strictInt(value: JsonValue): Int? =
        (value as? JsonValue.Num)?.literal?.toIntOrNull()

    private fun invalidCandidate(reason: String): Nothing = throw InvalidCandidate(reason)

    private class InvalidCandidate(val reason: String) : Exception(null, null, false, false)

    private sealed interface CandidateDecode {
        data class Valid(val action: ProposedAction) : CandidateDecode
        data class Invalid(val reason: String) : CandidateDecode
    }

    companion object {
        const val MAX_ACTIONS = 8
        const val MAX_RESPONSE_CHARS = 96_000
    }
}

data class AiNoticeDecodeResult(
    val invalidResponse: Boolean,
    val actions: List<ProposedAction> = emptyList(),
    val issues: List<ParseIssue> = emptyList(),
    val rejectedCandidateCount: Int = 0
) {
    init {
        require(rejectedCandidateCount >= 0) { "AI 拒绝候选计数不能为负" }
        if (invalidResponse) {
            require(actions.isEmpty() && issues.isEmpty() && rejectedCandidateCount == 0) {
                "整体无效响应不能携带部分候选"
            }
        }
    }

    companion object {
        fun invalidResponse(): AiNoticeDecodeResult = AiNoticeDecodeResult(invalidResponse = true)
    }
}
