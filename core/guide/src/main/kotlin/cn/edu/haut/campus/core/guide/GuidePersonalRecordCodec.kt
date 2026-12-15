package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.model.json.JsonValue.Arr
import cn.edu.haut.campus.core.model.json.JsonValue.Obj
import cn.edu.haut.campus.core.model.json.JsonValue.Str
import java.time.DateTimeException
import java.time.Instant

/** 独立记录保留旧版严格进度格式。用基础记录摘要同时绑定账号、条目、版本和修订。 */
object GuidePersonalRecordCodec {
    const val MIME_TYPE = "application/dis-guide-personal+json"

    private fun time(at: Instant?): JsonValue = at?.let { Str(it.toString()) } ?: JsonValue.Null
    private fun JsonValue?.instant() = if (this == JsonValue.Null) null else Instant.parse(requireNotNull(this?.stringOrNull()))
    private fun JsonValue?.strings() = requireNotNull(this?.asObjOrNull).fields.mapValues { requireNotNull(it.value.stringOrNull()) }

    fun encode(record: GuidePersonalRecord, baseSha256: String): String =
        Json.canonical(Obj(mapOf(
            "schema" to Str("dis-guide-personal/v1"),
            "baseSha256" to Str(baseSha256),
            "title" to Str(record.title),
            "materials" to Arr(record.materialNames.map(::Str)),
            "steps" to Obj(record.stepNames.mapValues { Str(it.value) }),
            "fingerprints" to Obj(record.fingerprints.mapValues { Str(it.value) }),
            "tasks" to Arr(record.tasks.map { task ->
                Obj(mapOf(
                    "id" to Str(task.id), "title" to Str(task.title), "at" to time(task.at),
                    "note" to Str(task.note), "completed" to JsonValue.Bool(task.completed)
                ))
            }),
            "versions" to Obj(record.versions.mapKeys { it.key.toString() }.mapValues {
                Obj(mapOf("version" to Str(it.value.version), "validUntil" to time(it.value.validUntil)))
            })
        )))

    fun read(text: String, baseSha256: String): GuidePersonalRecord? {
        return try {
            val root = Json.parse(text)
            val fields = requireNotNull(root.asObjOrNull).fields
            if (fields["baseSha256"] != Str(baseSha256)) return null
            val record = GuidePersonalRecord(
                title = requireNotNull(fields["title"]?.stringOrNull()),
                materialNames = requireNotNull(fields["materials"]?.asArrOrNull).items.map { requireNotNull(it.stringOrNull()) },
                stepNames = fields["steps"].strings(),
                fingerprints = fields["fingerprints"].strings(),
                tasks = requireNotNull(fields["tasks"]?.asArrOrNull).items.map { row ->
                    val task = requireNotNull(row.asObjOrNull).fields
                    OpportunityTask(
                        requireNotNull(task["id"]?.stringOrNull()), requireNotNull(task["title"]?.stringOrNull()),
                        task["at"].instant(), requireNotNull(task["note"]?.stringOrNull()),
                        requireNotNull(task["completed"]?.boolOrNull())
                    )
                },
                versions = requireNotNull(fields["versions"]?.asObjOrNull).fields.mapKeys { it.key.toInt() }.mapValues {
                    val version = requireNotNull(it.value.asObjOrNull).fields
                    MaterialRevision(requireNotNull(version["version"]?.stringOrNull()), version["validUntil"].instant())
                }
            )
            // 结构必须完全一致，拒绝未知字段、非规范下标和不支持的版本。
            record.takeIf { encode(it, baseSha256) == Json.canonical(root) }
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DateTimeException) {
            null
        }
    }
}
