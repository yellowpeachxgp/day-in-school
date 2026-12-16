package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.StoredBlobRef
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoursePackageExportTest {
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("test"), ProfileId("local"))
    private val course = CourseAssociation("math", "数学", termId = "term", teachingWeek = 1)
    private val hash = sha256Hex(byteArrayOf(1))
    private val mib = 1024L * 1024
    private val refs = mutableMapOf<String, StoredBlobRef>()

    private fun material(index: Int, size: Long = 1L, extra: Long = 0L): CourseMaterial {
        // 相同原件在不同教学周复用一个本地引用，导出时每个条目都要计入字节总数。
        val id = "blob-original-$size"
        refs[id] = StoredBlobRef(id, scope, hash, "application/octet-stream", size, null)
        val extraction = if (extra == 0L) null else {
            val key = "blob-text-$extra"
            refs[key] = StoredBlobRef(key, scope, hash, VaultKnowledgeRepository.EXTRACTION_MIME, extra, null)
            MaterialExtraction(key, null, hash, 1, 1, ExtractionConfirmationState.USER_CONFIRMED, null)
        }
        return CourseMaterial(
            stableMaterialId("sample-$index"), scope, course.copy(teachingWeek = index % 60 + 1),
            CourseMaterialKind.SLIDES, "课件$index", "", "课件.ppt", "application/vnd.ms-powerpoint",
            id, hash, size, extraction, null,
            DataProvenance("test", scope.schoolId, scope.accountId, "fixture", trust = VerificationLevel.MOCK_TESTED),
            1, Instant.EPOCH, Instant.EPOCH
        )
    }

    private suspend fun prepare(rows: List<CourseMaterial>) = prepareCoursePackage(
        scope, course.courseId, emptySet(), rows, Instant.EPOCH, lookup = { refs[it] },
        read = { check(it.byteCount == 1L); byteArrayOf(1) }
    )

    private suspend fun rejectedBeforeOutput(rows: List<CourseMaterial>, reason: String) {
        var opened = false
        val failure = runCatching {
            prepare(rows).writeTo { opened = true; ByteArrayOutputStream() }
        }.exceptionOrNull()
        assertFalse(opened)
        assertTrue(failure is CoursePackageLimitException)
        assertTrue(failure?.message.orEmpty().contains(reason))
    }

    @Test
    fun fourLargeSlidesAreRefusedBeforeOpeningTheDestination() = runBlocking {
        val slides = List(4) { material(it, 13 * mib) }
        rejectedBeforeOutput(slides, "48 MiB")
        prepare(slides.take(3))
        prepare(slides.drop(3))
        Unit
    }

    @Test
    fun extractionCountsPerEntryAndExactTotalIsAllowed() = runBlocking {
        val rows = List(3) { material(it, 15 * mib, mib) }
        prepare(rows)
        rejectedBeforeOutput(rows.dropLast(1) + material(2, 15 * mib, mib + 1), "48 MiB")
    }

    @Test
    fun materialCountAndUtf8ManifestHaveIndependentLimits() = runBlocking {
        val rows = List(251) { material(it) }
        prepare(rows.take(250))
        rejectedBeforeOutput(rows, "250")
        rejectedBeforeOutput(rows.take(50).map { it.copy(note = "课".repeat(8000)) }, "1 MiB")
    }

    @Test
    fun exactManifestRoundTripsAndOneMoreByteIsRejected() = runBlocking {
        val rows = List(140) { material(it) }
        suspend fun zip(items: List<CourseMaterial>): ByteArray {
            val bytes = ByteArrayOutputStream()
            prepare(items).writeTo { bytes }
            return bytes.toByteArray()
        }
        fun manifestSize(bytes: ByteArray) = ZipInputStream(ByteArrayInputStream(bytes)).use {
            assertEquals("manifest.json", checkNotNull(it.nextEntry).name)
            it.readBytes().size
        }
        val padding = 1024 * 1024 - manifestSize(zip(rows))
        val exact = rows.mapIndexed { index, row ->
            row.copy(note = "a".repeat(padding / rows.size + if (index < padding % rows.size) 1 else 0))
        }
        val bytes = zip(exact)
        assertEquals(1024 * 1024, manifestSize(bytes))
        CoursePackageImport.read(ByteArrayInputStream(bytes), scope, course).use {
            assertEquals(rows.size, it.documents.size)
        }
        rejectedBeforeOutput(exact.dropLast(1) + exact.last().copy(note = exact.last().note + "a"), "1 MiB")
    }

    @Test
    fun missingReferenceAfterSelectionDoesNotOpenDestination() = runBlocking {
        val plan = prepare(listOf(material(0)))
        refs.clear()
        var opened = false
        val failure = runCatching { plan.writeTo { opened = true; ByteArrayOutputStream() } }
        assertTrue(failure.isFailure)
        assertFalse(opened)
    }
}
