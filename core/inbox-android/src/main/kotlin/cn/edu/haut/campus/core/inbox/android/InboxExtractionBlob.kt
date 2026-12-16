package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.ExtractedTextLine
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.inbox.InboxLineBounds
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.VaultBlobStore

internal const val EXTRACTION_MIME = "application/vnd.cis.inbox-extraction+json"

/** 旧版只有原文。新版每行记录行号、物理页、UTF-16 半开区间及可选行框，不重复保存行文本。 */
internal suspend fun VaultBlobStore.saveExtraction(owner: EntityRef, text: ExtractedText): String {
    val rows = text.lines.map { line ->
        val fields = mutableListOf<JsonValue>(
            JsonValue.Num(line.lineIndex.toString()),
            line.pageIndex?.let { JsonValue.Num(it.toString()) } ?: JsonValue.Null,
            JsonValue.Num(line.startOffset.toString()),
            JsonValue.Num(line.endOffset.toString())
        )
        line.bounds?.let { box ->
            listOf(box.left, box.top, box.right, box.bottom).forEach { fields += JsonValue.Num(it.toString()) }
        }
        JsonValue.Arr(fields)
    }
    val payload = Json.canonical(JsonValue.Obj(mapOf(
        "itemId" to JsonValue.Str(owner.id),
        "text" to JsonValue.Str(text.plainText),
        "lines" to JsonValue.Arr(rows)
    )))
    return put(payload.toByteArray(Charsets.UTF_8), EXTRACTION_MIME, owner.scope, owner).blobId
}

internal suspend fun loadExtraction(
    item: InboxItemEntity,
    blobs: VaultBlobStore,
    scope: SchoolAccountScope
): ExtractedText? {
    val blob = blobs.get(item.extractionBlobId ?: return null, scope) ?: return null
    if (blob.ref.owner != EntityRef(EntityType.INBOX_ITEM, item.id, scope)) return null
    val content = blob.content().toString(Charsets.UTF_8)
    if (blob.ref.mimeType == "text/plain") {
        return ExtractedText.fromPlainText(InboxIngestDecisions.sanitizeSharedText(content))
    }
    if (blob.ref.mimeType != EXTRACTION_MIME) return null
    return try {
        val payload = Json.parse(content)
        if (payload.str("itemId") != item.id) return null
        val text = payload.str("text") ?: return null
        if (payload.obj("lines") == null) return ExtractedText.fromPlainText(text)
        val rows = payload.arr("lines") ?: return null
        ExtractedText(text, rows.map { value ->
            val fields = requireNotNull(value.asArrOrNull).items
            require(fields.size == 4 || fields.size == 8)
            fun number(index: Int) = requireNotNull(fields[index] as? JsonValue.Num).literal
            val start = number(2).toInt()
            val end = number(3).toInt()
            require(start in 0..end && end <= text.length)
            ExtractedTextLine(
                lineIndex = number(0).toInt(),
                pageIndex = if (fields[1] == JsonValue.Null) null else number(1).toInt(),
                startOffset = start,
                endOffset = end,
                text = text.substring(start, end),
                bounds = if (fields.size == 4) null else InboxLineBounds(
                    number(4).toFloat(), number(5).toFloat(), number(6).toFloat(), number(7).toFloat()
                )
            )
        })
    } catch (_: IllegalArgumentException) {
        null
    }
}

internal suspend fun loadExtractedText(
    item: InboxItemEntity,
    blobs: VaultBlobStore,
    scope: SchoolAccountScope
): String? = loadExtraction(item, blobs, scope)?.plainText
