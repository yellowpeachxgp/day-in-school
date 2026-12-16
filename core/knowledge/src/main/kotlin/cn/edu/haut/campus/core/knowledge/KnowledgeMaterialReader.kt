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
    /** 页、原件与锚点必须来自同一归档版本。调用方只持有渲染结果，原件不会跨页留存。 */
    suspend fun <T> readOriginal(
        materialId: String,
        pageIndex: Int,
        courseId: String? = null,
        termId: String? = null,
        revision: Long? = null,
        lineIndex: Int? = null,
        excerpt: String? = null,
        render: (CourseMaterial, List<KnowledgeTextLine>, ByteArray) -> T
    ): T? {
        require(pageIndex >= 0 && (lineIndex == null || lineIndex >= 0))
        var bytes: ByteArray? = null
        try {
            val snapshot = database.withTransaction {
                val material = materialDocuments.readScopedMaterial(materialId, scope) ?: return@withTransaction null
                if ((courseId != null && material.course.courseId != courseId) ||
                    ((courseId != null || termId != null) && material.course.termId != termId) ||
                    (revision != null && material.revision != revision)
                ) return@withTransaction null
                val extraction = material.extraction
                val allLines = extraction?.let { blobStore.readKnowledgeLines(it.blobId, scope) }.orEmpty()
                if (extraction != null && (allLines.size != extraction.lineCount ||
                        allLines.any { it.pageIndex !in 0 until extraction.pageCount })
                ) return@withTransaction null
                val lines = allLines.filter { it.pageIndex == pageIndex }.sortedBy { it.lineIndex }
                if (lineIndex != null || excerpt != null) {
                    if (lineIndex == null || locateKnowledgePassages(lines, lineIndex = lineIndex, excerpt = excerpt).isEmpty()) {
                        return@withTransaction null
                    }
                }
                bytes = blobStore.get(material.contentBlobId, scope)?.content() ?: return@withTransaction null
                material to lines
            } ?: return null
            val content = checkNotNull(bytes)
            if (sha256Hex(content) != snapshot.first.contentSha256) return null
            // 文本原件直接由校验过的字节复原物理行，同时核对索引，避免正文与旧摘录不符。
            val lines = if (snapshot.first.mimeType.startsWith("text/")) {
                if (pageIndex != 0) return null
                val original = prepareNoteExtraction(content).payload.lines
                if (original != snapshot.second) return null
                original
            } else snapshot.second
            val result = render(snapshot.first, lines, content)
            return result.takeIf { materialDocuments.readScopedMaterial(materialId, scope) == snapshot.first }
        } finally {
            bytes?.fill(0)
        }
    }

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
