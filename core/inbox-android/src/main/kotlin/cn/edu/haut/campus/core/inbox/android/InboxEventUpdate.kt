package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.FieldChange
import cn.edu.haut.campus.core.model.FieldChangeKind
import cn.edu.haut.campus.core.model.FieldDiff
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import java.time.Duration
import java.time.Instant

/** 更新只接受收件箱理解并展示的字段；地点文本变化时清除旧的地点引用。 */
internal object InboxEventUpdate {
    const val START = "/start"
    const val END = "/end"
    const val PLACE = "/placeText"

    fun propose(
        original: PersonalEventDraft,
        proposed: ProposedAction,
        newStart: Instant?,
        newPlace: String?
    ): ProposedAction.UpdateExisting? {
        val fields = mutableListOf<FieldChange>()
        if (newStart != null && original.start != newStart) {
            fields += change(START, original.start.toString(), newStart.toString())
            original.end?.let { end ->
                fields += change(END, end.toString(), newStart.plus(Duration.between(original.start, end)).toString())
            }
        }
        if (newPlace != null && newPlace != original.placeText) {
            fields += change(PLACE, displayPlace(original), newPlace)
        }
        if (fields.isEmpty()) return null
        val ref = EntityRef(EntityType.PERSONAL_EVENT, checkNotNull(original.id).value, original.scope)
        return ProposedAction.UpdateExisting(ref, FieldDiff(fields), proposed.confidence, proposed.sourceSpans)
    }

    data class Plan(val original: RoomPersonalEventStore.VersionedDraft, val draft: PersonalEventDraft)

    fun plan(original: RoomPersonalEventStore.VersionedDraft, update: ProposedAction.UpdateExisting): Plan? {
        val before = original.draft
        val expected = mapOf(START to before.start.toString(), END to before.end?.toString(), PLACE to displayPlace(before))
        val changes = update.diff.changes.associateBy { it.path }
        if (changes.any { (path, diff) ->
                path !in expected || diff.kind != FieldChangeKind.MODIFIED ||
                    diff.before != value(expected[path]) || diff.after?.stringOrNull() == null
            }
        ) return null
        val start = changes[START]?.after?.stringOrNull()?.let(Instant::parse) ?: before.start
        val end = changes[END]?.after?.stringOrNull()?.let(Instant::parse) ?: before.end
        val place = changes[PLACE]?.after?.stringOrNull()
        val draft = before.copy(start = start, end = end, placeText = place ?: before.placeText,
            place = if (place == null) before.place else null)
        return Plan(original, draft)
    }

    private fun displayPlace(draft: PersonalEventDraft): String? = draft.placeText ?: draft.place?.id

    private fun change(path: String, before: String?, after: String) =
        FieldChange(path, FieldChangeKind.MODIFIED, value(before), JsonValue.Str(after))

    private fun value(value: String?): JsonValue = value?.let(JsonValue::Str) ?: JsonValue.Null
}
