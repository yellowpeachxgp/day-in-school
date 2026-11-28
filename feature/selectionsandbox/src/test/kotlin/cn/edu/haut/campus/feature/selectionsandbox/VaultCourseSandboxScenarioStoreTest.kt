package cn.edu.haut.campus.feature.selectionsandbox

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.plan.RequirementKind
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenario
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioSelection
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioStatus
import cn.edu.haut.campus.core.selectionsandbox.RequirementGapMatch
import cn.edu.haut.campus.core.selectionsandbox.ScenarioMetrics
import java.math.BigDecimal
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

/** Vault 多方案存储端到端回归；全部合成数据，不触碰网络或教务提交。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class VaultCourseSandboxScenarioStoreTest {
    private lateinit var database: HautDatabase
    private lateinit var store: VaultCourseSandboxScenarioStore
    private var now: Instant = Instant.parse("2026-03-01T08:00:00Z")
    private val scope = SchoolAccountScope(SchoolId("school"), AccountId("acct"), ProfileId("prof"))

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = SelectionSandboxRuntimeFactory.create(database, scope, clock = { now })
    }

    @After
    fun tearDown() {
        store.close()
        database.close()
    }

    @Test
    fun saveListUpdateAndDeleteAreJournalizedAndScoped() = runBlocking {
        val first = scenario("scenario-a", "方案 A", Instant.parse("2026-03-01T08:00:00Z"))
        val second = scenario("scenario-b", "方案 B", Instant.parse("2026-03-01T08:01:00Z"))
        store.save(first)
        store.save(second)

        assertEquals(listOf("scenario-b", "scenario-a"), store.list().map { it.id })
        assertTrue(database.vaultDao().countEntityJournal() >= 2)
        val journalBeforeIdempotentSave = database.vaultDao().countEntityJournal()
        store.save(first.copy(updatedAt = Instant.parse("2026-03-01T08:01:30Z")))
        assertEquals("同一求解内容重复保存不得制造 journal 噪声", journalBeforeIdempotentSave, database.vaultDao().countEntityJournal())

        val updated = first.copy(name = "方案 A 改", updatedAt = Instant.parse("2026-03-01T08:02:00Z"))
        store.save(updated)
        assertEquals("方案 A 改", store.load(first.id)?.name)

        val otherScope = scope.copy(profileId = ProfileId("other-profile"))
        val otherStore = SelectionSandboxRuntimeFactory.create(database, otherScope, clock = { now })
        try {
            assertTrue("不同 Profile 不得读到方案", otherStore.list().isEmpty())
        } finally {
            otherStore.close()
        }

        assertTrue(store.delete(first.id))
        assertNull(store.load(first.id))
        assertTrue(database.vaultDao().countEntityJournal() >= 4)
    }

    private fun scenario(id: String, name: String, at: Instant): CourseSandboxScenario = CourseSandboxScenario(
        id = id,
        name = name,
        scope = scope,
        termId = "2026-spring",
        createdAt = at,
        updatedAt = at,
        status = CourseSandboxScenarioStatus.FEASIBLE,
        selections = listOf(
            CourseSandboxScenarioSelection(
                offeringId = "off-cs101",
                teachingClassId = "cs101-a",
                courseName = "程序设计基础",
                credits = BigDecimal("3"),
                slots = listOf(ClassSlot(1, 1, 2, TeachingWeeks.range(1, 16), "A101")),
                requirementGaps = listOf(
                    RequirementGapMatch("req-cs", "学科基础", RequirementKind.REQUIRED, BigDecimal("3"), "程序设计基础", matchedByCode = true)
                )
            )
        ),
        metrics = ScenarioMetrics(
            totalCredits = BigDecimal("3"),
            early8Count = 16,
            gapMinutes = 0,
            travelMinutes = 0,
            unknownTravelPairs = 0,
            maxDailySections = 2,
            overloadedDayCount = 0,
            unknownCapacityClassCount = 0,
            unknownWeeksClassCount = 0,
            coveredRequirementCount = 1,
            estimatedCoveredCredits = BigDecimal("3")
        ),
        requirementCoverages = emptyList()
    )
}
