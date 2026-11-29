package cn.edu.haut.campus.core.inbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.FieldChange
import cn.edu.haut.campus.core.model.FieldChangeKind
import cn.edu.haut.campus.core.model.FieldDiff
import cn.edu.haut.campus.core.model.PlaceRef
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * ProposedAction 的确定性 JSON 编解码。inbox_proposals.actionJson 是唯一持久化载体：
 * 进程死亡后确认页仍要能精确重建动作，因此编解码必须完整往返，不允许丢失字段。
 */
object InboxActionJsonCodec {
    const val CODEC_VERSION: Int = 1

    /** decode 占位：invariant 要求非空 confidence；withMetadata 必须用持久化列覆盖，不得遗漏。 */
    private val DECODE_PLACEHOLDER_CONFIDENCE = mapOf("decode-placeholder" to Confidence.LOW)

    fun encodeAction(action: ProposedAction): JsonValue {
        val fields = LinkedHashMap<String, JsonValue>()
        fields["v"] = JsonValue.Num(CODEC_VERSION.toString())
        if (action.generation != ProposalGeneration.RULE_BASED) fields["generation"] = JsonValue.Str(action.generation.name)
        when (action) {
            is ProposedAction.CreateEvent -> {
                fields["type"] = JsonValue.Str("create-event")
                fields["draft"] = encodePersonalEventDraft(action.draft)
            }
            is ProposedAction.CreateTask -> {
                fields["type"] = JsonValue.Str("create-task")
                fields["title"] = JsonValue.Str(action.title)
                fields["due"] = action.due?.let { JsonValue.Str(it.toString()) } ?: JsonValue.Null
                fields["checklist"] = JsonValue.Arr(action.checklist.map { JsonValue.Str(it) })
            }
            is ProposedAction.ModifyCourseOccurrence -> {
                fields["type"] = JsonValue.Str("modify-course-occurrence")
                fields["courseRef"] = encodeEntityRef(action.courseRef)
                fields["date"] = JsonValue.Str(action.date.toString())
                action.expectedOccurrenceId?.let { fields["expectedOccurrenceId"] = JsonValue.Str(it) }
                fields["change"] = encodeOccurrenceChange(action.change)
            }
            is ProposedAction.UpdateExisting -> {
                fields["type"] = JsonValue.Str("update-existing")
                fields["target"] = encodeEntityRef(action.target)
                fields["diff"] = encodeFieldDiff(action.diff)
            }
        }
        return JsonValue.Obj(fields)
    }

    fun decodeAction(value: JsonValue): ProposedAction {
        val obj = value.asObjOrNull ?: throw IllegalArgumentException("actionJson 不是对象")
        val type = obj.str("type") ?: throw IllegalArgumentException("actionJson 缺少 type")
        val generation = obj.str("generation")?.let(ProposalGeneration::valueOf) ?: ProposalGeneration.RULE_BASED
        return when (type) {
            "create-event" -> ProposedAction.CreateEvent(
                draft = decodePersonalEventDraft(requireObj(obj, "draft")),
                confidence = DECODE_PLACEHOLDER_CONFIDENCE,
                sourceSpans = listOf(TextSpan(0, 1)),
                generation = generation
            )
            "create-task" -> ProposedAction.CreateTask(
                title = obj.str("title") ?: throw IllegalArgumentException("create-task 缺少 title"),
                due = obj.obj("due")?.stringOrNull()?.let(Instant::parse),
                checklist = obj.arr("checklist")?.mapNotNull { it.stringOrNull() } ?: emptyList(),
                confidence = DECODE_PLACEHOLDER_CONFIDENCE,
                sourceSpans = listOf(TextSpan(0, 1)),
                generation = generation
            )
            "modify-course-occurrence" -> ProposedAction.ModifyCourseOccurrence(
                courseRef = decodeEntityRef(requireObj(obj, "courseRef")),
                date = LocalDate.parse(obj.str("date") ?: throw IllegalArgumentException("缺少 date")),
                change = decodeOccurrenceChange(requireObj(obj, "change")),
                confidence = DECODE_PLACEHOLDER_CONFIDENCE,
                sourceSpans = listOf(TextSpan(0, 1)),
                generation = generation,
                expectedOccurrenceId = obj.str("expectedOccurrenceId")
            )
            "update-existing" -> ProposedAction.UpdateExisting(
                target = decodeEntityRef(requireObj(obj, "target")),
                diff = decodeFieldDiff(requireObj(obj, "diff")),
                confidence = DECODE_PLACEHOLDER_CONFIDENCE,
                sourceSpans = listOf(TextSpan(0, 1)),
                generation = generation
            )
            else -> throw IllegalArgumentException("未知 action type: " + type)
        }
    }

    /** 用持久化的 confidence/spans 覆盖 decode 占位元数据，恢复完整 ProposedAction。 */
    fun withMetadata(
        action: ProposedAction,
        confidence: Map<String, Confidence>,
        sourceSpans: List<TextSpan>
    ): ProposedAction = when (action) {
        is ProposedAction.CreateEvent -> action.copy(confidence = confidence, sourceSpans = sourceSpans)
        is ProposedAction.CreateTask -> action.copy(confidence = confidence, sourceSpans = sourceSpans)
        is ProposedAction.ModifyCourseOccurrence -> action.copy(confidence = confidence, sourceSpans = sourceSpans)
        is ProposedAction.UpdateExisting -> action.copy(confidence = confidence, sourceSpans = sourceSpans)
    }

    fun encodeConfidence(confidence: Map<String, Confidence>): JsonValue {
        return JsonValue.Obj(confidence.mapValues { JsonValue.Str(it.value.name) })
    }

    fun decodeConfidence(value: JsonValue): Map<String, Confidence> {
        val obj = value.asObjOrNull ?: return emptyMap()
        return obj.fields.mapNotNull { (key, raw) ->
            raw.stringOrNull()?.let { runCatching { Confidence.valueOf(it) }.getOrNull() }?.let { key to it }
        }.toMap()
    }

    fun encodeSpans(spans: List<TextSpan>): JsonValue {
        return JsonValue.Arr(
            spans.map { span ->
                JsonValue.Obj(
                    mapOf(
                        "start" to JsonValue.Num(span.startOffset.toString()),
                        "end" to JsonValue.Num(span.endOffset.toString()),
                        "line" to (span.lineIndex?.let { JsonValue.Num(it.toString()) } ?: JsonValue.Null),
                        "page" to (span.pageIndex?.let { JsonValue.Num(it.toString()) } ?: JsonValue.Null)
                    )
                )
            }
        )
    }

    fun decodeSpans(value: JsonValue): List<TextSpan> {
        val items = value.asArrOrNull?.items ?: return emptyList()
        return items.mapNotNull { item ->
            val obj = item.asObjOrNull ?: return@mapNotNull null
            val start = obj.obj("start")?.intOrNull() ?: return@mapNotNull null
            val end = obj.obj("end")?.intOrNull() ?: return@mapNotNull null
            runCatching {
                TextSpan(
                    startOffset = start,
                    endOffset = end,
                    lineIndex = obj.obj("line")?.intOrNull(),
                    pageIndex = obj.obj("page")?.intOrNull()
                )
            }.getOrNull()
        }
    }

    fun encodeEntityRef(ref: EntityRef): JsonValue {
        return JsonValue.Obj(
            mapOf(
                "type" to JsonValue.Str(ref.type.name),
                "id" to JsonValue.Str(ref.id),
                "scope" to encodeScope(ref.scope)
            )
        )
    }

    fun decodeEntityRef(value: JsonValue): EntityRef {
        val obj = value.asObjOrNull ?: throw IllegalArgumentException("EntityRef 不是对象")
        return EntityRef(
            type = EntityType.valueOf(obj.str("type") ?: throw IllegalArgumentException("EntityRef 缺少 type")),
            id = obj.str("id") ?: throw IllegalArgumentException("EntityRef 缺少 id"),
            scope = decodeScope(requireObj(obj, "scope"))
        )
    }

    fun encodeScope(scope: SchoolAccountScope): JsonValue {
        return JsonValue.Obj(
            mapOf(
                "school" to JsonValue.Str(scope.schoolId.value),
                "account" to JsonValue.Str(scope.accountId.value),
                "profile" to JsonValue.Str(scope.profileId.value),
                "campus" to (scope.campusId?.let { JsonValue.Str(it.value) } ?: JsonValue.Null)
            )
        )
    }

    fun decodeScope(value: JsonValue): SchoolAccountScope {
        val obj = value.asObjOrNull ?: throw IllegalArgumentException("scope 不是对象")
        return SchoolAccountScope(
            schoolId = SchoolId(obj.str("school") ?: throw IllegalArgumentException("scope 缺少 school")),
            accountId = AccountId(obj.str("account") ?: throw IllegalArgumentException("scope 缺少 account")),
            profileId = ProfileId(obj.str("profile") ?: throw IllegalArgumentException("scope 缺少 profile")),
            campusId = obj.obj("campus")?.stringOrNull()?.let(::CampusId)
        )
    }

    private fun encodeOccurrenceChange(change: OccurrenceChange): JsonValue {
        val fields = LinkedHashMap<String, JsonValue>()
        when (change) {
            is OccurrenceChange.Cancel -> {
                fields["kind"] = JsonValue.Str("cancel")
                fields["reason"] = change.reason?.let { JsonValue.Str(it) } ?: JsonValue.Null
            }
            is OccurrenceChange.Reschedule -> {
                fields["kind"] = JsonValue.Str("reschedule")
                fields["targetDate"] = JsonValue.Str(change.targetDate.toString())
                fields["startTime"] = change.startTime?.let { JsonValue.Str(it.toString()) } ?: JsonValue.Null
                fields["endTime"] = change.endTime?.let { JsonValue.Str(it.toString()) } ?: JsonValue.Null
                fields["startPeriod"] = change.startPeriod?.let { JsonValue.Num(it.toString()) } ?: JsonValue.Null
                fields["endPeriod"] = change.endPeriod?.let { JsonValue.Num(it.toString()) } ?: JsonValue.Null
                fields["room"] = change.room?.let { JsonValue.Str(it) } ?: JsonValue.Null
                if (change.clockRequiresSelection) fields["clockRequiresSelection"] = JsonValue.Bool(true)
            }
            is OccurrenceChange.ChangeRoom -> {
                fields["kind"] = JsonValue.Str("change-room")
                fields["room"] = JsonValue.Str(change.room)
                fields["buildingId"] = change.buildingId?.let { JsonValue.Str(it) } ?: JsonValue.Null
            }
        }
        return JsonValue.Obj(fields)
    }

    private fun decodeOccurrenceChange(value: JsonValue): OccurrenceChange {
        val obj = value.asObjOrNull ?: throw IllegalArgumentException("change 不是对象")
        return when (obj.str("kind")) {
            "cancel" -> OccurrenceChange.Cancel(reason = obj.obj("reason")?.stringOrNull())
            "reschedule" -> OccurrenceChange.Reschedule(
                targetDate = LocalDate.parse(obj.str("targetDate") ?: throw IllegalArgumentException("缺少 targetDate")),
                startTime = obj.obj("startTime")?.stringOrNull()?.let(LocalTime::parse),
                endTime = obj.obj("endTime")?.stringOrNull()?.let(LocalTime::parse),
                startPeriod = obj.obj("startPeriod")?.intOrNull(),
                endPeriod = obj.obj("endPeriod")?.intOrNull(),
                room = obj.obj("room")?.stringOrNull(),
                clockRequiresSelection = obj.obj("clockRequiresSelection")?.boolOrNull() == true
            )
            "change-room" -> OccurrenceChange.ChangeRoom(
                room = obj.str("room") ?: throw IllegalArgumentException("缺少 room"),
                buildingId = obj.obj("buildingId")?.stringOrNull()
            )
            else -> throw IllegalArgumentException("未知 change kind")
        }
    }

    private fun encodeFieldDiff(diff: FieldDiff): JsonValue {
        return JsonValue.Obj(
            mapOf(
                "changes" to JsonValue.Arr(
                    diff.changes.map { change ->
                        JsonValue.Obj(
                            mapOf(
                                "path" to JsonValue.Str(change.path),
                                "kind" to JsonValue.Str(change.kind.name),
                                "before" to (change.before ?: JsonValue.Null),
                                "after" to (change.after ?: JsonValue.Null),
                                "beforePresent" to JsonValue.Bool(change.before != null),
                                "afterPresent" to JsonValue.Bool(change.after != null)
                            )
                        )
                    }
                )
            )
        )
    }

    private fun decodeFieldDiff(value: JsonValue): FieldDiff {
        val obj = value.asObjOrNull ?: throw IllegalArgumentException("diff 不是对象")
        val changes = obj.arr("changes")?.map { item ->
            val changeObj = item.asObjOrNull ?: throw IllegalArgumentException("change 不是对象")
            val beforePresent = changeObj.obj("beforePresent")?.boolOrNull() == true
            val afterPresent = changeObj.obj("afterPresent")?.boolOrNull() == true
            FieldChange(
                path = changeObj.str("path") ?: throw IllegalArgumentException("change 缺少 path"),
                kind = FieldChangeKind.valueOf(changeObj.str("kind") ?: throw IllegalArgumentException("change 缺少 kind")),
                before = if (beforePresent) changeObj.obj("before") else null,
                after = if (afterPresent) changeObj.obj("after") else null
            )
        } ?: emptyList()
        return FieldDiff(changes)
    }

    private fun encodePersonalEventDraft(draft: PersonalEventDraft): JsonValue {
        return JsonValue.Obj(
            mapOf(
                "id" to (draft.id?.let { JsonValue.Str(it.value) } ?: JsonValue.Null),
                "scope" to encodeScope(draft.scope),
                "kind" to JsonValue.Str(draft.kind.name),
                "title" to JsonValue.Str(draft.title),
                "note" to (draft.note?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                "start" to JsonValue.Str(draft.start.toString()),
                "end" to (draft.end?.let { JsonValue.Str(it.toString()) } ?: JsonValue.Null),
                "timeSemantics" to JsonValue.Str(draft.timeSemantics.name),
                "zone" to JsonValue.Str(draft.zone.id),
                "placeText" to (draft.placeText?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                "place" to (draft.place?.let { encodePlaceRef(it) } ?: JsonValue.Null),
                "status" to JsonValue.Str(draft.status.name),
                "busy" to JsonValue.Str(draft.busy.name),
                "termId" to (draft.termId?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                "provenance" to encodeProvenance(draft.provenance),
                "sourceEntity" to (draft.sourceEntity?.let { encodeEntityRef(it) } ?: JsonValue.Null),
                "links" to JsonValue.Arr(draft.links.map { encodeEntityRef(it) })
            )
        )
    }

    private fun decodePersonalEventDraft(value: JsonValue): PersonalEventDraft {
        val obj = value.asObjOrNull ?: throw IllegalArgumentException("draft 不是对象")
        return PersonalEventDraft(
            id = obj.obj("id")?.stringOrNull()?.let(::TimelineEventId),
            scope = decodeScope(requireObj(obj, "scope")),
            kind = TimelineKind.valueOf(obj.str("kind") ?: throw IllegalArgumentException("draft 缺少 kind")),
            title = obj.str("title") ?: throw IllegalArgumentException("draft 缺少 title"),
            note = obj.obj("note")?.stringOrNull(),
            start = Instant.parse(obj.str("start") ?: throw IllegalArgumentException("draft 缺少 start")),
            end = obj.obj("end")?.stringOrNull()?.let(Instant::parse),
            timeSemantics = TimelineTimeSemantics.valueOf(
                obj.str("timeSemantics") ?: throw IllegalArgumentException("draft 缺少 timeSemantics")
            ),
            zone = ZoneId.of(obj.str("zone") ?: throw IllegalArgumentException("draft 缺少 zone")),
            placeText = obj.obj("placeText")?.stringOrNull(),
            place = obj.obj("place")?.asObjOrNull?.let { decodePlaceRef(it) },
            status = EventStatus.valueOf(obj.str("status") ?: "SCHEDULED"),
            busy = BusyLevel.valueOf(obj.str("busy") ?: "BUSY"),
            termId = obj.obj("termId")?.stringOrNull(),
            provenance = decodeProvenance(requireObj(obj, "provenance")),
            sourceEntity = obj.obj("sourceEntity")?.asObjOrNull?.let { decodeEntityRef(it) },
            links = obj.arr("links")?.map { decodeEntityRef(it) } ?: emptyList()
        )
    }

    private fun encodePlaceRef(place: PlaceRef): JsonValue {
        return JsonValue.Obj(
            mapOf(
                "id" to JsonValue.Str(place.id),
                "school" to JsonValue.Str(place.schoolId.value),
                "campus" to JsonValue.Str(place.campusId.value)
            )
        )
    }

    private fun decodePlaceRef(obj: JsonValue.Obj): PlaceRef {
        return PlaceRef(
            id = obj.str("id") ?: throw IllegalArgumentException("place 缺少 id"),
            schoolId = SchoolId(obj.str("school") ?: throw IllegalArgumentException("place 缺少 school")),
            campusId = CampusId(obj.str("campus") ?: throw IllegalArgumentException("place 缺少 campus"))
        )
    }

    private fun encodeProvenance(provenance: DataProvenance): JsonValue {
        return JsonValue.Obj(
            mapOf(
                "providerId" to JsonValue.Str(provenance.providerId),
                "schoolId" to JsonValue.Str(provenance.schoolId.value),
                "accountId" to JsonValue.Str(provenance.accountId.value),
                "sourceSystem" to JsonValue.Str(provenance.sourceSystem),
                "sourceRecordId" to (provenance.sourceRecordId?.let { JsonValue.Str(it) } ?: JsonValue.Null),
                "fetchedAt" to (provenance.fetchedAt?.let { JsonValue.Str(it.toString()) } ?: JsonValue.Null),
                "completeness" to JsonValue.Str(provenance.completeness.name),
                "trust" to JsonValue.Str(provenance.trust.name),
                "schemaVersion" to JsonValue.Num(provenance.schemaVersion.toString()),
                "contentRevision" to (provenance.contentRevision?.let { JsonValue.Str(it) } ?: JsonValue.Null)
            )
        )
    }

    private fun decodeProvenance(value: JsonValue): DataProvenance {
        val obj = value.asObjOrNull ?: throw IllegalArgumentException("provenance 不是对象")
        return DataProvenance(
            providerId = obj.str("providerId") ?: throw IllegalArgumentException("provenance 缺少 providerId"),
            schoolId = SchoolId(obj.str("schoolId") ?: throw IllegalArgumentException("provenance 缺少 schoolId")),
            accountId = AccountId(obj.str("accountId") ?: throw IllegalArgumentException("provenance 缺少 accountId")),
            sourceSystem = obj.str("sourceSystem") ?: throw IllegalArgumentException("provenance 缺少 sourceSystem"),
            sourceRecordId = obj.obj("sourceRecordId")?.stringOrNull(),
            fetchedAt = obj.obj("fetchedAt")?.stringOrNull()?.let(Instant::parse),
            completeness = SnapshotCompleteness.valueOf(obj.str("completeness") ?: "UNKNOWN"),
            trust = VerificationLevel.valueOf(obj.str("trust") ?: "UNVERIFIED"),
            schemaVersion = obj.obj("schemaVersion")?.intOrNull() ?: 1,
            contentRevision = obj.obj("contentRevision")?.stringOrNull()
        )
    }

    private fun requireObj(obj: JsonValue.Obj, key: String): JsonValue {
        return obj.obj(key) ?: throw IllegalArgumentException("缺少字段 " + key)
    }
}
