package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.StoredBlobRef
import cn.edu.haut.campus.core.model.json.JsonValue
import java.io.BufferedOutputStream
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class CoursePackageLimitException internal constructor(reason: String) :
    IllegalArgumentException("$reason。请在导出时选择「分批选择」，减少本次资料后重试。")

/** 只保留本次清单字节和内容寻址的引用，等待文件选择期间不持有原件或输出流。 */
fun interface CoursePackageExport {
    suspend fun writeTo(openOutput: () -> OutputStream): KnowledgeExportSummary
}

internal suspend fun prepareCoursePackage(
    scope: SchoolAccountScope,
    courseId: String,
    teachingWeeks: Set<Int>,
    materials: List<CourseMaterial>,
    exportedAt: Instant,
    lookup: suspend (String) -> StoredBlobRef?,
    read: suspend (StoredBlobRef) -> ByteArray
): CoursePackageExport {
    require(materials.isNotEmpty()) { "没有可导出的资料" }
    if (materials.size > CoursePackageImport.MAX_MATERIALS) {
        throw CoursePackageLimitException("已选 ${materials.size} 份资料，单包最多 ${CoursePackageImport.MAX_MATERIALS} 份")
    }
    val term = materials.first().course.termId
    require(materials.all {
        it.scope == scope && it.course.courseId == courseId && it.course.termId == term &&
            it.id.matches(CoursePackageImport.MATERIAL_ID)
    } && materials.distinctBy { it.id }.size == materials.size) { "请核对资料归属和学期" }

    val manifest = canonicalJson(jsonObjectOf(
        "format" to JsonValue.Str(VaultKnowledgeRepository.EXPORT_FORMAT),
        "exportedAt" to JsonValue.Str(exportedAt.toString()),
        "courseId" to JsonValue.Str(courseId),
        "teachingWeeks" to JsonValue.Arr(teachingWeeks.sorted().map { JsonValue.Num(it.toString()) }),
        "materials" to JsonValue.Arr(materials.map(::encodeCourseMaterialDocument))
    )).toByteArray(Charsets.UTF_8)
    if (manifest.size > CoursePackageImport.MAX_MANIFEST) {
        throw CoursePackageLimitException("资料清单超过 1 MiB")
    }

    val entries = mutableListOf<Pair<String, StoredBlobRef>>()
    var remaining = CoursePackageImport.MAX_TOTAL.toLong()
    suspend fun include(path: String, id: String, original: CourseMaterial? = null) {
        currentCoroutineContext().ensureActive()
        val ref = checkNotNull(lookup(id)) { "资料文件缺失" }
        check(ref.scope == scope && ref.blobId == id)
        if (original != null) {
            check(ref.byteCount == original.byteCount && ref.sha256 == original.contentSha256)
        }
        check(ref.byteCount in 1L..ArchiveMaterialRequest.MAX_CONTENT_BYTES.toLong())
        // 同一文件关联多周时会在压缩包里出现多次。清单另有限额，不占用迁入正文预算。
        if (ref.byteCount > remaining) {
            throw CoursePackageLimitException("原件和识别内容解压后合计超过 48 MiB")
        }
        remaining -= ref.byteCount
        entries += path to ref
    }
    for (material in materials) {
        val name = safeExportFileName(material.fileName, "material.bin")
        include("materials/${material.id}/$name", material.contentBlobId, material)
        material.extraction?.let { include("extractions/${material.id}.json", it.blobId) }
    }

    return CoursePackageExport { openOutput ->
        // 用户选址期间可能发生擦除。重新核对每个引用，绝不临时替换成另一批资料。
        for ((_, ref) in entries) check(lookup(ref.blobId) == ref) { "资料已变化，请重新选择" }
        currentCoroutineContext().ensureActive()
        ZipOutputStream(BufferedOutputStream(openOutput())).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest)
            zip.closeEntry()
            for ((path, ref) in entries) {
                currentCoroutineContext().ensureActive()
                val bytes = read(ref)
                try {
                    check(bytes.size.toLong() == ref.byteCount && sha256Hex(bytes) == ref.sha256)
                    currentCoroutineContext().ensureActive()
                    zip.putNextEntry(ZipEntry(path))
                    zip.write(bytes)
                    zip.closeEntry()
                } finally {
                    bytes.fill(0)
                }
            }
        }
        KnowledgeExportSummary(VaultKnowledgeRepository.EXPORT_FORMAT, materials.size, entries.size, courseId)
    }
}
