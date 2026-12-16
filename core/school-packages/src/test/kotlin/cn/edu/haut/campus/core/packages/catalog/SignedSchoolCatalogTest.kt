package cn.edu.haut.campus.core.packages.catalog

import cn.edu.haut.campus.core.model.AcademicProtocolFamily
import cn.edu.haut.campus.core.model.CapabilityKind
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.install.HostEnvironment
import java.io.File
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 读取可从系统文件选择器安装的原始离线示例。全部资料均为 UNVERIFIED。 */
class SignedSchoolCatalogTest {
    private val root = File(checkNotNull(System.getProperty("campus.repo.root")))
    private val publishers = File(root, "core/database/src/debug/assets/cis-schools/publishers.json")
    private val keys = PublisherKeyRegistry(checkNotNull(Json.parse(publishers.readText()).asObjOrNull).fields.mapValues {
        Base64.getDecoder().decode(checkNotNull(it.value.stringOrNull()))
    })
    private fun sample(version: String) =
        File(root, "tools/school-packages/second-school/sample-academy-" + version + ".json").readBytes()

    private var saved: String? = null
    private var failWrite = false
    private val storage = object : SchoolCatalogStorage {
        override fun read() = saved
        override fun replace(text: String) {
            check(!failWrite)
            saved = text
        }
    }

    private fun open(reserved: Set<SchoolId> = emptySet()) =
        SignedSchoolCatalog(storage, keys, HostEnvironment(1, 1), reserved)

    @Test
    fun previewUpgradeRestartDisableAndRollbackKeepOneVerifiedDocument() {
        val catalog = open()
        val first = catalog.preview(sample("1.0.0"))
        assertNull(saved)
        assertTrue(catalog.installed().isEmpty())
        catalog.confirm(first)
        val before = catalog.installed().single()
        assertEquals(VerificationLevel.UNVERIFIED, before.current.school.verification?.level)
        assertEquals(2, before.current.school.campuses.size)
        val system = before.current.school.academicSystems.single()
        assertEquals(AcademicProtocolFamily.EAMS, system.protocolFamily)
        assertTrue(system.baseUrl.isEmpty() && system.allowOrigins.isEmpty())
        assertFalse(system.capability(CapabilityKind.TIMETABLE_READ).isAvailable)
        assertFalse(system.capability(CapabilityKind.GRADES_READ).providerSupports)
        val review = catalog.preview(sample("1.1.0"))
        failWrite = true
        assertTrue(runCatching { catalog.confirm(review) }.isFailure)
        assertEquals(before.current.digest, open().installed().single().current.digest)
        failWrite = false
        catalog.confirm(review)
        assertTrue(runCatching { catalog.confirm(review) }.isFailure)
        assertTrue(runCatching { catalog.setEnabled(before, false) }.isFailure)
        val restarted = open()
        val second = restarted.installed().single()
        assertTrue(second.current.school.academicSystems.single().capability(CapabilityKind.GRADES_READ).providerSupports)
        assertEquals("新馆", second.current.landmarks.last().label)
        assertTrue(second.current.serviceGuide.orEmpty().contains("新馆"))
        assertTrue(runCatching { restarted.preview(sample("1.0.0")) }.isFailure)
        restarted.setEnabled(second, false)
        val paused = open()
        paused.rollback(paused.installed().single())
        val rolled = open().installed().single()
        assertFalse(rolled.enabled)
        assertEquals(before.current.digest, rolled.current.digest)
        assertEquals("旧馆", rolled.current.landmarks.last().label)
        assertEquals(before.current.school, rolled.current.school)
        assertNull(rolled.previous)
    }

    @Test
    fun rejectsModifiedPayloadReservedSchoolAndCorruptJournal() {
        val raw = sample("1.0.0")
        val altered = raw.decodeToString().replace("旧馆", "篡改")
        assertTrue(runCatching { open().preview(altered.toByteArray()) }.isFailure)
        assertTrue(runCatching { open(setOf(SchoolId("sample-academy"))).preview(raw) }.isFailure)
        assertNull(saved)
        val catalog = open()
        catalog.confirm(catalog.preview(raw))
        saved = checkNotNull(saved).replace("旧馆", "篡改")
        assertTrue(runCatching { open() }.isFailure)
    }
}
