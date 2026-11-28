package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.Term
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** W0-03 学期上下文回归：自动推进、手动锁定与对外 TermContext 事实必须一致。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class TermContextRepositoryTest {
    private lateinit var fixture: RepairTestFixture

    @Before
    fun setUp() {
        fixture = RepairTestFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_term_context_" + System.nanoTime()
        )
    }

    @After
    fun tearDown() {
        fixture.close()
    }

    @Test
    fun upgradedUserOn202520262WithoutManualLockAdvancesTo202620271() = runBlocking {
        upsertTerm(id = "2025-2026-2", current = true)
        fixture.dataStore.edit { prefs ->
            prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM] = "2025"
            prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM] = "12"
        }
        val fixedToday = LocalDate.of(2026, 10, 15)

        fixture.repository.termRepository.ensureSeasonalTermRolloverIfNeeded(fixedToday)

        assertEquals("2026-2027-1", fixture.dao.getCurrentTerm()?.id)
        val context = fixture.repository.termRepository.currentTermContext(fixedToday)
        assertEquals("2026-2027-1", context.viewingTermId)
        assertEquals("2026-2027-1", context.naturalTermId)
        assertFalse(context.isLockedByUser)
        assertFalse(context.mismatchesNaturalTerm)
        val prefs = fixture.dataStore.data.first()
        assertEquals("2026", prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM])
        assertEquals("3", prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM])
    }

    @Test
    fun manualLockedOldTermStaysAndContextReportsUserLock() = runBlocking {
        val fixedToday = LocalDate.of(2026, 10, 15)
        val naturalTermId = "2026-2027-1"
        val lockedTermId = "2025-2026-2"

        fixture.repository.termRepository.selectCurrentTermForDate(lockedTermId, fixedToday)
        fixture.repository.termRepository.ensureSeasonalTermRolloverIfNeeded(fixedToday)

        assertEquals("手动锁定旧学期时 rollover 不得抢走激活学期", lockedTermId, fixture.dao.getCurrentTerm()?.id)
        val lockedContext = fixture.repository.termRepository.currentTermContext(fixedToday)
        assertEquals(lockedTermId, lockedContext.viewingTermId)
        assertEquals(naturalTermId, lockedContext.naturalTermId)
        assertTrue(lockedContext.isLockedByUser)
        assertTrue(lockedContext.mismatchesNaturalTerm)

        fixture.repository.termRepository.selectCurrentTermForDate(naturalTermId, fixedToday)
        val restoredContext = fixture.repository.termRepository.currentTermContext(fixedToday)
        assertEquals(naturalTermId, restoredContext.viewingTermId)
        assertFalse(restoredContext.isLockedByUser)
        assertFalse(restoredContext.mismatchesNaturalTerm)
    }

    @Test
    fun missingCurrentTermFallsBackToNaturalTermWithoutPretendingUserLock() = runBlocking {
        val fixedToday = LocalDate.of(2026, 10, 15)
        val context = fixture.repository.termRepository.currentTermContext(fixedToday)

        assertEquals("2026-2027-1", context.viewingTermId)
        assertEquals("2026-2027-1", context.naturalTermId)
        assertFalse(context.isLockedByUser)
    }

    @Test
    fun snapshotUsesSameNewestTermFallbackAsCurrentTermFlow() = runBlocking {
        upsertTerm(id = "2025-2026-2", current = false)

        val context = fixture.repository.termRepository.currentTermContext(LocalDate.of(2026, 10, 15))

        assertEquals("2025-2026-2", context.viewingTermId)
        assertEquals("2026-2027-1", context.naturalTermId)
        assertFalse(context.isLockedByUser)
        assertTrue(context.mismatchesNaturalTerm)
    }

    @Test
    fun termContextFlowExposesCurrentRepositoryFact() = runBlocking {
        val today = LocalDate.now(fixture.repository.timeZone)
        val naturalTermId = AcademicTermResolver.defaultTermId(today)
        fixture.repository.termRepository.selectCurrentTermForDate(naturalTermId, today)

        val emitted = fixture.repository.termRepository.termContextFlow.first()

        assertEquals(naturalTermId, emitted.viewingTermId)
        assertEquals(AcademicTermResolver.defaultTermId(), emitted.naturalTermId)
        assertFalse(emitted.isLockedByUser)
    }

    private suspend fun upsertTerm(id: String, current: Boolean) {
        val parts = id.split("-")
        fixture.dao.upsertTerms(
            listOf(
                Term(
                    id = id,
                    academicYear = parts[0] + "-" + parts[1],
                    termNumber = parts[2].toInt(),
                    startDate = if (parts[2] == "1") {
                        LocalDate.of(parts[0].toInt(), 8, 31)
                    } else {
                        LocalDate.of(parts[1].toInt(), 3, 2)
                    },
                    weekCount = 20,
                    current = current
                ).toEntity()
            )
        )
    }
}
