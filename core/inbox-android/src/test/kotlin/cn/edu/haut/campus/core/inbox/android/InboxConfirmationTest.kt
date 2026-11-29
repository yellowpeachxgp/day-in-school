package cn.edu.haut.campus.core.inbox.android

import android.os.Looper
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.inboxDatabase
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.vault.VaultRuntimeInstaller
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class InboxConfirmationTest {
    private class Fixture(val session: ActiveSession, val runtime: InboxRuntime) {
        val database: HautDatabase = session.repository.inboxDatabase
        lateinit var sourceDate: LocalDate

        suspend fun seedCourse() {
            val timetable = session.repository.timetableRepository
            val term = checkNotNull(timetable.getDirectScheduleDataSnapshot().term)
            sourceDate = term.startDate.plusDays(8)
            timetable.addManualCourseWithRule(
                term.id, "事务回归课程", null, "A101", sourceDate.dayOfWeek, 3, 4,
                (1..term.weekCount).toSet(), 0xFF333333L
            )
        }

        suspend fun proposal(room: String): InboxProposalView {
            val imported = runtime.ingestText(
                "事务回归课程明天第3-4节调到后天第5-6节，教室$room",
                InboxOrigin.SHARE_SHEET, sourceDate.minusDays(1)
            ) as InboxIngestOutcome.Created
            return runtime.store.getProposals(imported.itemId).single()
        }

        suspend fun targetCount(): Int = database.campusDao().getOccurrenceOverridesSnapshot()
            .count { it.moveRole == OccurrenceOverride.MOVE_ROLE_TARGET }
    }

    private suspend fun fixture(): Fixture {
        val context = RuntimeEnvironment.getApplication()
        VaultRuntimeInstaller.install()
        InboxRuntime.deactivateCurrent()
        val sessions = AccountSessionCoordinator.getInstance(context)
        val initial = sessions.initialize()
        val profile = sessions.createOfflineProfile(initial.school, "收件箱回归")
        val active = switchProfile(sessions, profile.id)
        return Fixture(active, InboxRuntime.bind(context, active))
    }

    private suspend fun switchProfile(sessions: AccountSessionCoordinator, profileId: String): ActiveSession =
        coroutineScope {
            val switch = async(Dispatchers.IO) { sessions.switchProfile(profileId) }
            withTimeout(20_000) {
                while (!switch.isCompleted) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    delay(10)
                }
                switch.await()
            }
        }

    @Test
    fun concurrentCorrectedNoticesWriteExactlyOneMove() = runBlocking {
        val fixture = fixture()
        fixture.seedCourse()
        val views = listOf(fixture.proposal("B202"), fixture.proposal("C303"))
        val confirmed = views.map { fixture.runtime.applier.previewForProposal(it, mapOf("room" to "D404")) }
        assertTrue(confirmed.all { it.preview.applicable })
        assertTrue(confirmed.all { it.preview.fields.single { row -> row.key == "room" }.after == "D404" })
        val results = confirmed.map { preview ->
            async(Dispatchers.Default) { fixture.runtime.applier.applyConfirmed(preview) }
        }.awaitAll()
        assertTrue(results.toString(), results.all { it.applied })
        assertEquals(results.first().refs, results.last().refs)
        assertEquals(1, fixture.targetCount())
        assertTrue(views.all {
            fixture.runtime.store.getProposals(it.entity.inboxItemId).single().status == InboxProposalStatus.APPLIED
        })
        assertFalse(fixture.runtime.applier.applyConfirmed(confirmed.first()).applied)
    }

    @Test
    fun outcomeFailureRollsBackMoveAuditAndReceipt() = runBlocking {
        val fixture = fixture()
        fixture.seedCourse()
        val view = fixture.proposal("B202")
        val confirmed = fixture.runtime.applier.previewForProposal(view, emptyMap())
        assertTrue(confirmed.preview.blockingIssues.toString(), confirmed.preview.applicable)
        val database = fixture.database
        val journalBefore = database.vaultDao().countEntityJournal()
        val outboxBefore = database.vaultDao().countDomainOutbox()
        val sql = database.openHelper.writableDatabase
        sql.execSQL("""
            CREATE TRIGGER reject_inbox_receipt BEFORE UPDATE ON inbox_proposals
            WHEN NEW.status = 'APPLIED'
            BEGIN SELECT RAISE(ABORT, '模拟回执写入失败'); END
        """.trimIndent())
        try {
            assertFalse(fixture.runtime.applier.applyConfirmed(confirmed).applied)
            assertEquals(0, fixture.targetCount())
            assertEquals(journalBefore, database.vaultDao().countEntityJournal())
            assertEquals(outboxBefore, database.vaultDao().countDomainOutbox())
            assertEquals(view, fixture.runtime.store.getProposals(view.entity.inboxItemId).single())
        } finally {
            sql.execSQL("DROP TRIGGER reject_inbox_receipt")
        }
        assertTrue(fixture.runtime.applier.applyConfirmed(confirmed).applied)
        assertEquals(1, fixture.targetCount())
    }

    @Test
    fun changedCourseInstanceInvalidatesDisplayedPreview() = runBlocking {
        val fixture = fixture()
        fixture.seedCourse()
        val view = fixture.proposal("B202")
        val preview = fixture.runtime.applier.previewForProposal(view, emptyMap())
        val term = checkNotNull(fixture.session.repository.timetableRepository.getDirectScheduleDataSnapshot().term)
        val courseId = checkNotNull(preview.plan.source).courseId
        fixture.session.repository.timetableRepository.saveOccurrenceOverride(
            OccurrenceOverride(
                id = "inbox-stale-source",
                courseRuleId = preview.plan.source.ruleId,
                termId = term.id,
                date = fixture.sourceDate,
                courseId = courseId,
                room = "E505"
            )
        )
        assertEquals("preview-changed", fixture.runtime.applier.applyConfirmed(preview).errorKind)
        assertEquals(0, fixture.targetCount())
    }
}
