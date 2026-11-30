package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Instant
import java.time.format.DateTimeParseException

/** 材料记录绑定到基础快照的完整摘要，包含该次写入的身份、定义、版本与修订。 */
object ProcedureMaterialProgressCodec {
    const val BASE_MIME_TYPE = "application/dis-guide-progress+json"
    const val MIME_TYPE = "application/dis-guide-procedure-materials+json"
    private const val OWNER_PREFIX = "guide-progress/procedure/"
    private val ownerPattern = Regex(OWNER_PREFIX + "[0-9a-f]{48}")
    private const val SCHEMA = "dis-guide-procedure-materials/v1"
    private const val COMPLETED = "completedMaterials"
    private const val NOTES = "materialNotes"
    private val requiredKeys = setOf("schema", "baseSha256", COMPLETED, NOTES)

    fun ownerId(scope: SchoolAccountScope, packId: String, itemId: String): String =
        OWNER_PREFIX + Digests.sha256Hex(
            "procedure", scope.schoolId.value, scope.accountId.value, scope.profileId.value,
            scope.campusId?.value.orEmpty(), packId, itemId
        ).take(48)

    fun isProcedureOwner(id: String): Boolean = ownerPattern.matches(id)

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
        if (fields == null || !hasInlineMaterials(fields)) throw error
        val base = decodeInlineBase(fields)
        readOptionalMaterials { attach(base, fields) } ?: base
    }

    /** 导出须保全已存在的材料。目标旧记录损坏时停止导出，避免把降级读取当成修复。 */
    fun readLegacyInline(text: String): ProcedureRunSnapshot? {
        val fields = (Json.parse(text) as? JsonValue.Obj)?.fields
            ?: throw GuidePersistenceException("办事进度记录须为对象")
        if (!hasInlineMaterials(fields)) return null
        val base = decodeInlineBase(fields)
        return try {
            attach(base, fields)
        } catch (_: DateTimeParseException) {
            throw GuidePersistenceException("办事材料完成时间非法")
        }
    }

    private fun hasInlineMaterials(fields: Map<String, JsonValue>): Boolean =
        COMPLETED in fields || NOTES in fields

    private fun decodeInlineBase(fields: Map<String, JsonValue>): ProcedureRunSnapshot =
        GuideProgressCodec.decodeProcedureRun(Json.canonical(JsonValue.Obj(fields - COMPLETED - NOTES)))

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
