package cn.edu.haut.campus.core.guide.android

import cn.edu.haut.campus.core.guide.GuidePersistenceException
import cn.edu.haut.campus.core.guide.GuideProgressCodec
import cn.edu.haut.campus.core.guide.ProcedureRunSnapshot
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Instant
import java.time.format.DateTimeParseException

/** 材料记录绑定到基础快照的完整摘要，包含该次写入的身份、定义、版本与修订。 */
internal object ProcedureMaterialProgressCodec {
    private const val SCHEMA = "dis-guide-procedure-materials/v1"
    private const val COMPLETED = "completedMaterials"
    private const val NOTES = "materialNotes"
    private val requiredKeys = setOf("schema", "baseSha256", COMPLETED, NOTES)

    fun encode(snapshot: ProcedureRunSnapshot, baseSha256: String): String =
        Json.canonical(JsonValue.Obj(mapOf(
            "schema" to JsonValue.Str(SCHEMA),
            "baseSha256" to JsonValue.Str(baseSha256),
            COMPLETED to JsonValue.Obj(snapshot.completedMaterials.mapKeys { it.key.toString() }
                .mapValues { JsonValue.Str(it.value.toString()) }),
            NOTES to JsonValue.Obj(snapshot.materialNotes.mapKeys { it.key.toString() }
                .mapValues { JsonValue.Str(it.value) })
        )))

    fun readBase(text: String): ProcedureRunSnapshot = try {
        GuideProgressCodec.decodeProcedureRun(text)
    } catch (error: GuidePersistenceException) {
        // 兼容早期候选已写入的内联材料字段。新写入只使用旧版严格 v1 和独立材料记录。
        val fields = try {
            (Json.parse(text) as? JsonValue.Obj)?.fields
        } catch (_: IllegalArgumentException) {
            null
        }
        if (fields == null || (COMPLETED !in fields && NOTES !in fields)) throw error
        val base = GuideProgressCodec.decodeProcedureRun(Json.canonical(JsonValue.Obj(fields - COMPLETED - NOTES)))
        readOptionalMaterials { attach(base, fields) } ?: base
    }

    fun read(snapshot: ProcedureRunSnapshot, baseSha256: String, text: String): ProcedureRunSnapshot? =
        readOptionalMaterials {
            val fields = (Json.parse(text) as? JsonValue.Obj)?.fields ?: return@readOptionalMaterials null
            if (fields.keys != requiredKeys || fields["schema"] != JsonValue.Str(SCHEMA) ||
                fields["baseSha256"] != JsonValue.Str(baseSha256)
            ) {
                return@readOptionalMaterials null
            }
            attach(snapshot, fields)
        }

    private fun attach(snapshot: ProcedureRunSnapshot, fields: Map<String, JsonValue>): ProcedureRunSnapshot =
        snapshot.copy(
            completedMaterials = materialValues(fields[COMPLETED]) { Instant.parse(it) },
            materialNotes = materialValues(fields[NOTES]) { it }
        )

    private fun <T> materialValues(value: JsonValue?, decode: (String) -> T): Map<Int, T> {
        if (value == null) return emptyMap()
        val fields = (value as? JsonValue.Obj)?.fields
            ?: throw GuidePersistenceException("办事材料记录须为对象")
        return fields.entries.associate { (rawIndex, entry) ->
            val index = rawIndex.toIntOrNull()
            require(index != null && index >= 0 && index.toString() == rawIndex) { "办事材料下标必须是非负规范整数" }
            val text = (entry as? JsonValue.Str)?.value
                ?: throw GuidePersistenceException("办事材料记录值须为字符串")
            index to decode(text)
        }
    }

    private inline fun readOptionalMaterials(read: () -> ProcedureRunSnapshot?): ProcedureRunSnapshot? = try {
        read()
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: DateTimeParseException) {
        null
    }
}
