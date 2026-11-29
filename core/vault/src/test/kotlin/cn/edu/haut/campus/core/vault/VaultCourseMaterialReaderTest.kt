package cn.edu.haut.campus.core.vault

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class VaultCourseMaterialReaderTest {
    private val scope = SchoolAccountScope(SchoolId("fixture-school"), AccountId("fixture-account"), ProfileId("fixture-profile"))
    private val fixed = Instant.parse("2026-03-01T08:00:00Z")
    private val id = "fixture-material"
    private lateinit var database: HautDatabase
    private lateinit var blobs: VaultBlobStore
    private lateinit var reader: VaultCourseMaterialReader

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java)
            .allowMainThreadQueries().build()
        blobs = VaultBlobStore(database, clock = { fixed })
        reader = VaultCourseMaterialReader(database, scope)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun existingArchiveOpensLatestMetadataAndExactPageInLineOrder() = runBlocking {
        val extraction = storeExtraction(scope)
        storeVersion(id, "first", material(extraction, "旧标题"))
        storeVersion(id, "second", material(extraction, "新标题"))

        val metadata = checkNotNull(reader.preview(id, null))
        assertEquals(id, metadata.material.id)
        assertEquals(scope, metadata.material.scope)
        assertEquals("新标题", metadata.material.title)
        assertEquals("线性代数", metadata.material.courseName)
        assertEquals("fixture-term", metadata.material.termId)
        assertEquals(7, metadata.material.teachingWeek)
        assertEquals("fixture.pdf", metadata.material.fileName)
        assertNull(metadata.pageIndex)
        assertTrue(metadata.pageLines.isEmpty())
        val page = checkNotNull(reader.preview(id, 2))
        assertEquals(2, page.pageIndex)
        assertEquals(listOf("指定页第一行", "指定页第二行"), page.pageLines)
        assertTrue(checkNotNull(reader.preview(id, 1)).pageLines.isEmpty())
    }

    @Test
    fun onlyTheCurrentProfileAndCampusCanReadMaterialAndExtraction() = runBlocking {
        val otherProfile = scope.copy(profileId = ProfileId("fixture-other-profile"))
        val otherCampus = scope.copy(campusId = CampusId("fixture-other-campus"))
        val foreignExtraction = storeExtraction(otherProfile)
        storeVersion(id, "scope-check", material(foreignExtraction, "仅本账号可见"))

        assertNull(VaultCourseMaterialReader(database, otherProfile).preview(id, 2))
        assertNull(VaultCourseMaterialReader(database, otherCampus).preview(id, 2))
        assertTrue(checkNotNull(reader.preview(id, 2)).pageLines.isEmpty())

        storeVersion(id, "document-scope-mismatch", material(null, "异账号快照", profileId = otherProfile.profileId.value))
        assertNull(reader.preview(id, null))
    }

    @Test
    fun tombstoneAndWrongEnvelopeIdentityDoNotFallBackToOlderVersions() = runBlocking {
        storeVersion(id, "valid", material(null, "当前资料"))
        assertEquals(id, reader.preview(id, null)?.material?.id)
        storeVersion(id, "wrong-owner", material(null, "不匹配的资料"), envelopeOwner = "fixture-other-id")
        assertNull(reader.preview(id, null))
        storeVersion(id, "removed", """{"format":"course-material/v1","deleted":true}""")
        assertNull(reader.preview(id, 2))
    }

    private suspend fun storeExtraction(ownerScope: SchoolAccountScope): String = blobs.put(
        content = """
            {"format":"knowledge-extraction/v1","plainText":"目录与指定页",
              "lines":[{"lineIndex":3,"pageIndex":2,"text":"指定页第二行","confidence":null,"bounds":null,"coordinateSpace":"PDF_POINT_TOP_LEFT"},
                       {"lineIndex":0,"pageIndex":0,"text":"目录","confidence":null,"bounds":null,"coordinateSpace":"PDF_POINT_TOP_LEFT"},
                       {"lineIndex":2,"pageIndex":2,"text":"指定页第一行","confidence":null,"bounds":null,"coordinateSpace":"PDF_POINT_TOP_LEFT"}]}
        """.trimIndent().toByteArray(),
        mimeType = "application/vnd.dis.knowledge-extraction+json",
        scope = ownerScope,
    ).blobId

    private suspend fun storeVersion(
        materialId: String,
        nonce: String,
        document: String,
        envelopeOwner: String = materialId,
    ) {
        blobs.put(
            content = """
                {"format":"versioned-knowledge-document/v1","ownerId":"$envelopeOwner",
                 "writeAtEpochMs":${fixed.toEpochMilli()},"writeNonce":"$nonce","document":$document}
            """.trimIndent().toByteArray(),
            mimeType = "application/vnd.dis.course-material+json",
            scope = scope,
            owner = EntityRef(EntityType.COURSE_MATERIAL, materialId, scope),
        )
    }

    private fun material(extraction: String?, title: String, profileId: String = scope.profileId.value): String {
        val extractionField = if (extraction == null) "null" else """{"blobId":"$extraction"}"""
        return """
            {"format":"course-material/v1","deleted":false,"id":"$id",
             "scope":{"schoolId":"${scope.schoolId.value}","accountId":"${scope.accountId.value}","profileId":"$profileId","campusId":null},
             "course":{"courseId":"fixture-course","courseName":"线性代数","courseCode":"MAT001","termId":"fixture-term","teachingWeek":7},
             "title":"$title","note":null,"fileName":"fixture.pdf","extraction":$extractionField}
        """.trimIndent()
    }
}
