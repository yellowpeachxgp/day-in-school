package cn.edu.haut.campus.core.vault

import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope

data class VaultCourseMaterialPreview(
    val material: KnowledgeArchiveCodec.MaterialHeader,
    val pageIndex: Int?,
    val pageLines: List<String>,
)

/** 资料定位只读取当前账号归档，信封、资料身份与正文共用一个 Room 快照。 */
class VaultCourseMaterialReader(
    private val database: HautDatabase,
    private val scope: SchoolAccountScope,
) {
    private val blobs = VaultBlobStore(database)

    suspend fun preview(materialId: String, pageIndex: Int?): VaultCourseMaterialPreview? {
        require(pageIndex == null || pageIndex >= 0) { "资料页码不能为负" }
        val owner = EntityRef(EntityType.COURSE_MATERIAL, materialId, scope)
        return database.withTransaction {
            // DAO 按 rowid 升序返回。同毫秒连续写入、删除墓碑均以最后一行作准。
            val head = database.vaultDao().getBlobMetadataForOwner(
                schoolId = scope.schoolId.value,
                accountId = scope.accountId.value,
                profileId = scope.profileId.value,
                ownerEntityType = owner.type.name,
                ownerEntityId = owner.id,
                mimeType = KnowledgeArchiveCodec.MATERIAL_MIME,
            ).lastOrNull { it.scopeCampusId == scope.campusId?.value } ?: return@withTransaction null
            val stored = blobs.get(head.blobId, scope) ?: return@withTransaction null
            if (stored.ref.owner != owner || stored.ref.mimeType != KnowledgeArchiveCodec.MATERIAL_MIME) {
                return@withTransaction null
            }
            val envelope = KnowledgeArchiveCodec.decodeEnvelope(stored.content().toString(Charsets.UTF_8))
            if (envelope.ownerId != materialId) return@withTransaction null
            val material = KnowledgeArchiveCodec.decodeMaterialHeader(envelope.document)
                ?.takeIf { it.id == materialId && it.scope == scope } ?: return@withTransaction null
            val lines = if (pageIndex != null && material.extractionBlobId != null) {
                readPage(material.extractionBlobId, pageIndex)
            } else {
                emptyList()
            }
            VaultCourseMaterialPreview(material, pageIndex, lines)
        }
    }

    private suspend fun readPage(blobId: String, pageIndex: Int): List<String> {
        // 抽取 blob 在现有归档格式中按当前 scope 做内容去重，不要求绑定资料 owner。
        val stored = blobs.get(blobId, scope) ?: return emptyList()
        if (stored.ref.mimeType != KnowledgeArchiveCodec.EXTRACTION_MIME) return emptyList()
        return KnowledgeArchiveCodec.decodeExtraction(stored.content().toString(Charsets.UTF_8)).lines
            .map(KnowledgeArchiveCodec::decodeTextLine)
            .filter { it.pageIndex == pageIndex }
            .sortedBy { it.lineIndex }
            .map { it.text }
    }
}
