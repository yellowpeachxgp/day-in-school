package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** 只恢复原件、教学周和作业截止。旧身份、确认标记、索引与时间流标识均不沿用。 */
class CoursePackageImport private constructor(
    val sourceCourse: CourseAssociation,
    val documents: List<ArchiveMaterialRequest>
) : AutoCloseable {
    override fun close() = documents.forEach { it.contentBytes.fill(0) }

    companion object {
        internal const val MAX_TOTAL = 48 * 1024 * 1024
        internal const val MAX_MANIFEST = 1024 * 1024
        internal const val MAX_MATERIALS = 250
        internal val MATERIAL_ID = Regex("mat-[0-9a-f]{32}")

        suspend fun read(input: InputStream, scope: SchoolAccountScope, destination: CourseAssociation): CoursePackageImport {
            val requests = mutableListOf<ArchiveMaterialRequest>()
            try {
                ZipInputStream(input.buffered()).use { zip ->
                    require(zip.nextEntry?.name == "manifest.json")
                    val manifest = requireNotNull(Json.parse(zip.entryBytes(MAX_MANIFEST).toString(Charsets.UTF_8)).asObjOrNull)
                    require(manifest.requiredString("format") == VaultKnowledgeRepository.EXPORT_FORMAT)
                    val items = manifest.requiredArray("materials")
                    require(items.size in 1..MAX_MATERIALS)
                    val materials = items.map { item ->
                        requireNotNull(decodeCourseMaterialDocument(requireNotNull(item.asObjOrNull)))
                    }
                    val source = materials.first().course
                    require(source.courseId == manifest.requiredString("courseId"))
                    require(materials.distinctBy { it.id }.size == materials.size)
                    var remaining = MAX_TOTAL
                    for (material in materials) {
                        require(material.course.courseId == source.courseId && material.course.termId == source.termId)
                        require(material.id.matches(MATERIAL_ID))
                        val name = safeExportFileName(material.fileName, "material.bin")
                        require(zip.nextEntry?.name == "materials/${material.id}/$name")
                        require(material.byteCount in 1L..minOf(remaining, ArchiveMaterialRequest.MAX_CONTENT_BYTES).toLong())
                        val bytes = zip.entryBytes(material.byteCount.toInt())
                        try {
                            remaining -= bytes.size
                            require(material.byteCount == bytes.size.toLong() && sha256Hex(bytes) == material.contentSha256)
                            requests += ArchiveMaterialRequest(
                                scope, destination.copy(teachingWeek = material.course.teachingWeek), material.kind,
                                material.title, material.note, name, material.mimeType, bytes,
                                material.assignment?.dueAt, material.assignment?.zone ?: java.time.ZoneOffset.UTC
                            )
                        } finally {
                            bytes.fill(0)
                        }
                        if (material.extraction != null) {
                            require(zip.nextEntry?.name == "extractions/${material.id}.json")
                            remaining -= zip.entryBytes(minOf(remaining, ArchiveMaterialRequest.MAX_CONTENT_BYTES)).size
                        }
                    }
                    require(zip.nextEntry == null)
                    return CoursePackageImport(source, requests)
                }
            } catch (error: Throwable) {
                requests.forEach { it.contentBytes.fill(0) }
                throw error
            }
        }

        private suspend fun ZipInputStream.entryBytes(max: Int): ByteArray {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            val result = ByteArrayOutputStream()
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = read(buffer)
                if (count == -1) return result.toByteArray()
                require(count > 0 && result.size() + count <= max)
                result.write(buffer, 0, count)
            }
        }
    }
}
