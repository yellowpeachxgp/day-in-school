package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.ZoneId

/**
 * 一个旧版本对应一份只读个人记录。只提供查阅和持久化能力，不暴露可用于当前资格、
 * 材料复用或提醒调度的进度对象。归档不嵌套，也不保存从成绩重新计算的事实。
 */
class OpportunityArchive private constructor(private val record: OpportunityProgressSnapshot) {
    val revision: Long get() = record.revision

    fun description(zone: ZoneId): String = record.personalHistory(zone, archived = true)

    fun belongsTo(current: OpportunityProgressSnapshot): Boolean =
        record.scope == current.scope && record.packId == current.packId && record.itemId == current.itemId &&
            revision < current.revision

    fun encode(): String {
        val progress = GuideProgressCodec.encodeOpportunityProgress(record)
        val personal = record.personal?.let {
            Json.parse(GuidePersonalRecordCodec.encode(it, Digests.sha256Hex(progress)))
        }
        return Json.canonical(JsonValue.Obj(mapOf(
            "schema" to JsonValue.Str(SCHEMA),
            "progress" to Json.parse(progress),
            "personal" to (personal ?: JsonValue.Null)
        )))
    }

    override fun equals(other: Any?) = other is OpportunityArchive && record == other.record
    override fun hashCode(): Int = record.hashCode()

    companion object {
        const val MIME_TYPE = "application/dis-guide-opportunity-history+json"
        private const val SCHEMA = "dis-guide-opportunity-history/v1"

        internal fun capture(old: OpportunityProgressSnapshot): OpportunityArchive = OpportunityArchive(
            old.copy(
                facts = old.facts.filterValues { it.source == RequirementFactSource.USER_ATTESTATION },
                completedMaterials = old.completedMaterials.toMap(),
                personal = old.personal?.let {
                    it.copy(
                        materialNames = it.materialNames.toList(),
                        stepNames = it.stepNames.toMap(),
                        fingerprints = it.fingerprints.toMap(),
                        tasks = it.tasks.toList(),
                        versions = it.versions.toMap()
                    )
                },
                archives = emptyList()
            )
        )

        fun decode(text: String): OpportunityArchive {
            val root = Json.parse(text)
            val fields = root.asObjOrNull?.fields ?: throw GuidePersistenceException("旧版申请记录格式不正确")
            if (fields["schema"] != JsonValue.Str(SCHEMA) || fields.keys != setOf("schema", "progress", "personal")) {
                throw GuidePersistenceException("旧版申请记录格式不支持")
            }
            val progress = Json.canonical(fields.getValue("progress"))
            val base = GuideProgressCodec.decodeOpportunityProgress(progress)
            val extra = fields.getValue("personal")
            val personal = if (extra == JsonValue.Null) null else {
                GuidePersonalRecordCodec.read(Json.canonical(extra), Digests.sha256Hex(progress))
                    ?: throw GuidePersistenceException("旧版申请记录与个人材料不一致")
            }
            val archive = capture(base.copy(personal = personal))
            if (archive.encode() != Json.canonical(root)) throw GuidePersistenceException("旧版申请记录内容不一致")
            return archive
        }
    }
}
