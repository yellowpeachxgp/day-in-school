package cn.edu.haut.campus.core.knowledge

import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.vault.VaultBlobStore

data class KnowledgeMaterialPreview(
    val material: CourseMaterial,
    val pageIndex: Int?,
    val pageLines: List<String>,
)

/** 从当前账号库读取归档元数据及请求页的完整抽取正文，保留零基页身份。 */
class KnowledgeMaterialReader internal constructor(
    private val database: HautDatabase,
    private val scope: SchoolAccountScope,
    private val materialDocuments: VersionedBlobDocumentStore,
    private val blobStore: VaultBlobStore,
) {
    suspend fun preview(materialId: String, pageIndex: Int?): KnowledgeMaterialPreview? {
        require(pageIndex == null || pageIndex >= 0) { "资料页码不能为负" }
        return database.withTransaction {
            val material = materialDocuments.readScopedMaterial(materialId, scope) ?: return@withTransaction null
            val lines = if (pageIndex != null) {
                material.extraction?.let { blobStore.readKnowledgeLines(it.blobId, scope) }.orEmpty()
                    .filter { it.pageIndex == pageIndex }
                    .sortedBy { it.lineIndex }
                    .map { it.text }
            } else {
                emptyList()
            }
            KnowledgeMaterialPreview(material, pageIndex, lines)
        }
    }
}

internal suspend fun VersionedBlobDocumentStore.readScopedMaterial(
    materialId: String,
    scope: SchoolAccountScope,
): CourseMaterial? = readDocument(materialId)?.let(::decodeCourseMaterialDocument)
    ?.takeIf { it.id == materialId && it.scope == scope }

internal suspend fun VaultBlobStore.readKnowledgeLines(
    blobId: String,
    scope: SchoolAccountScope,
): List<KnowledgeTextLine> {
    val blob = get(blobId, scope) ?: return emptyList()
    return decodeExtractionPayload(blob.content().toString(Charsets.UTF_8)).lines
}
