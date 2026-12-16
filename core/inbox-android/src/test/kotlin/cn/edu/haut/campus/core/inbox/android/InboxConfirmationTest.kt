package cn.edu.haut.campus.core.inbox.android

import android.os.Looper
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.inboxDatabase
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.timeline.ScheduleOccurrenceExpander
import cn.edu.haut.campus.core.vault.VaultBlobStore
import cn.edu.haut.campus.core.vault.VaultRuntimeInstaller
import cn.edu.haut.campus.core.textextract.ExtractedText
import cn.edu.haut.campus.core.textextract.ExtractedTextLine
import cn.edu.haut.campus.core.textextract.ExtractionEngineInfo
import cn.edu.haut.campus.core.textextract.ExtractionMetadata
import cn.edu.haut.campus.core.textextract.ExtractionSourceKind
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.TextBoundingBox
import cn.edu.haut.campus.core.textextract.TextCoordinateSpace
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextExtractPort
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = InboxWorkTestApplication::class)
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
    fun sharedClockRangeMapsToTargetDayAndCommitsTheShownPeriods() = runBlocking {
        val fixture = fixture()
        fixture.seedCourse()
        val data = fixture.session.repository.timetableRepository.getDirectScheduleDataSnapshot()
        val periods = ScheduleOccurrenceExpander.periodMapForDate(
            fixture.sourceDate.plusDays(1), checkNotNull(data.term), data.periodTimes
        )
        val start = periods.getValue(7).startLocalTime
        val end = periods.getValue(8).endLocalTime
        val imported = fixture.runtime.ingestText(
            "事务回归课程明天调至后天 $start–$end，教室 B202",
            InboxOrigin.SHARE_SHEET,
            fixture.sourceDate.minusDays(1)
        ) as InboxIngestOutcome.Created
        val view = fixture.runtime.store.getProposals(imported.itemId).single()
        val preview = fixture.runtime.applier.previewForProposal(view, emptyMap())
        assertTrue(preview.preview.blockingIssues.toString(), preview.preview.applicable)
        assertEquals("第7-8节", preview.preview.fields.single { it.key == "period" }.after)
        assertEquals("$start–$end", preview.preview.fields.single { it.key == "time" }.after)
        assertTrue(fixture.runtime.applier.applyConfirmed(preview).applied)
        val written = fixture.database.campusDao().getOccurrenceOverridesSnapshot()
            .single { it.moveRole == OccurrenceOverride.MOVE_ROLE_TARGET }
        assertEquals(7, written.startPeriod)
        assertEquals(8, written.endPeriod)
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
    fun revisionWithOriginalTimeUpdatesSameEventAndRetainsBothSources() = runBlocking {
        val fixture = fixture()
        val firstText = "学术讲座 2026-12-03 14:00 在 A101 举行"
        val original = applyText(fixture, firstText).refs.single()
        val revisedText = "学术讲座原定 2026-12-03 14:00，现改至 2026-12-04 15:00 在 B202 举行"
        val outcome = fixture.runtime.ingestText(revisedText, InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.Created
        val proposal = fixture.runtime.store.getProposals(outcome.itemId).single()
        assertTrue(proposal.action is ProposedAction.UpdateExisting)
        val preview = fixture.runtime.applier.previewForProposal(proposal, emptyMap())
        val time = preview.preview.fields.single { it.label == "时间" }
        assertEquals("2026-12-03 14:00", time.before)
        assertEquals("2026-12-04 15:00", time.after)
        assertEquals(1, fixture.database.vaultDao().countPersonalEvents())
        val update = fixture.runtime.applier.applyConfirmed(preview)
        assertEquals(listOf(original), update.refs)
        assertEquals(1, fixture.database.vaultDao().countPersonalEvents())
        val revised = checkNotNull(fixture.database.vaultDao().getPersonalEvent(original.id))
        assertEquals(2L, revised.revision)
        assertTrue(revised.linksJson.contains(outcome.itemId))
        val ref = fixture.runtime.originalsForItem(outcome.itemId).single()
        assertEquals(revisedText, fixture.runtime.openOriginal(outcome.itemId, ref.blobId)?.content()?.toString(Charsets.UTF_8))
        assertNotNull(fixture.runtime.store.getItem(checkNotNull(revised.sourceEntityId)))
        Unit
    }

    @Test
    fun duplicateScanThenRoomRevisionKeepsPhysicalEvidenceAndOneConfirmedEvent() = runBlocking {
        val fixture = fixture()
        fixture.seedCourse()
        val runtime = fixture.runtime
        val scope = runtime.scope
        val blobs = VaultBlobStore(fixture.database)
        var calls = 0
        val adapter = InboxTextExtractionAdapter(blobs, scope) {
            object : TextExtractPort {
                override fun close() = Unit
                override suspend fun extractImage(request: ImageExtractionRequest): Nothing = error("仅测试文档")

                override suspend fun extractPdf(request: PdfExtractionRequest): ExtractedText {
                    calls++
                    val updated = request.pdfBytes.last() == 2.toByte()
                    val body = if (updated) "更新通知：学术讲座 明天 14:00 在 B202 举行"
                        else "学术讲座 明天 14:00 在 A101 举行"
                    val lines = listOf("通知编号：J16", body).mapIndexed { index, text ->
                        ExtractedTextLine(
                            index, index * 2, text, 0.9f, TextBoundingBox.axisAligned(20f, 30f, 330f, 50f),
                            TextCoordinateSpace.PDF_POINT_TOP_LEFT
                        )
                    }
                    return ExtractedText(
                        ExtractionSourceKind.PDF_WITH_PAGE_OCR, checkNotNull(request.context.sourceRecordId),
                        lines, lines.joinToString("\n") { it.text },
                        DataProvenance("测试", scope.schoolId, scope.accountId, "合成扫描件", trust = VerificationLevel.UNVERIFIED),
                        ExtractionMetadata(ExtractionEngineInfo("测试", "1"), Instant.EPOCH, 1, pageCount = 3)
                    )
                }
            }
        }
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val intake = InboxIngestService(
            fixture.session.repository, runtime.store, blobs, adapter, scope, InboxSessionGuard(sessions, fixture.session)
        )
        suspend fun share(version: Byte) = intake.ingestPdf(byteArrayOf(8, version), InboxOrigin.SHARE_SHEET)
        suspend fun supplyDate(id: String): InboxProposalView {
            assertTrue(runtime.ingest.reparse(id, fixture.sourceDate) is InboxIngestOutcome.Created)
            val proposal = runtime.store.getProposals(id).single()
            assertTrue(proposal.sourceSpans.all { it.pageIndex == 2 && it.lineIndex == 1 })
            return proposal
        }

        val first = share(1) as InboxIngestOutcome.ParseFailed
        assertEquals("date-basis-missing", first.reasonKind)
        assertEquals(InboxIngestOutcome.Duplicate(first.itemId), share(1))
        assertEquals(1, calls)
        assertEquals(1, fixture.database.inboxDao().countItems())
        assertEquals(1, runtime.originalsForItem(first.itemId).size)
        val firstPreview = runtime.applier.previewForProposal(supplyDate(first.itemId), emptyMap())
        val original = runtime.applier.applyConfirmed(firstPreview).refs.single()
        val revision = share(2) as InboxIngestOutcome.ParseFailed
        val update = supplyDate(revision.itemId)
        assertTrue(update.action is ProposedAction.UpdateExisting)
        val preview = runtime.applier.previewForProposal(update, emptyMap())
        val place = preview.preview.fields.single { it.label == "地点" }
        assertEquals("A101", place.before)
        assertEquals("B202", place.after)
        val vault = fixture.database.vaultDao()
        assertEquals("A101", vault.getPersonalEvent(original.id)?.placeText)
        assertEquals(listOf(original), runtime.applier.applyConfirmed(preview).refs)
        assertEquals("B202", vault.getPersonalEvent(original.id)?.placeText)
        assertEquals(1, vault.countPersonalEvents())
        assertEquals(0, fixture.targetCount())
        assertEquals(2, fixture.database.inboxDao().countItems())
    }

    @Test
    fun createCandidateCannotOverwriteAnExistingEventWithoutReceipt() = runBlocking {
        val fixture = fixture()
        val text = "学术讲座 2026-12-03 14:00 在 A101 举行"
        val first = applyText(fixture, text)
        val event = checkNotNull(fixture.database.vaultDao().getPersonalEvent(first.refs.single().id))
        fixture.database.inboxDao().deleteProposalById(first.key)

        val imported = fixture.runtime.ingestText("$text。", InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.Created
        val pending = fixture.runtime.store.getProposals(imported.itemId).single()
        val preview = fixture.runtime.applier.previewForProposal(pending, emptyMap())
        assertFalse(preview.preview.applicable)
        assertFalse(fixture.runtime.applier.applyConfirmed(preview).applied)
        assertEquals(listOf(event), fixture.database.vaultDao().getPersonalEventsSnapshot())
    }

    @Test
    fun ambiguousRevisionDoesNotCreateOrChangeAnEvent() = runBlocking {
        val fixture = fixture()
        applyText(fixture, "学术讲座 2026-12-03 14:00 在 A101 举行")
        applyText(fixture, "学术讲座 2026-12-03 14:00 在 B202 举行")
        val before = fixture.database.vaultDao().getPersonalEventsSnapshot()
        val revised = fixture.runtime.ingestText(
            "学术讲座原定 2026-12-03 14:00，现改至 2026-12-04 15:00",
            InboxOrigin.SHARE_SHEET
        ) as InboxIngestOutcome.ParseFailed
        assertTrue(fixture.runtime.store.getProposals(revised.itemId).isEmpty())
        assertTrue(fixture.runtime.store.getItem(revised.itemId)?.parserError.orEmpty().contains("UPDATE_TARGET_UNRESOLVED"))
        assertEquals(before, fixture.database.vaultDao().getPersonalEventsSnapshot())
    }

    @Test
    fun courseRevisionMovesTheIdentifiedTargetWithoutAddingASecondMove() = runBlocking {
        val fixture = fixture()
        fixture.seedCourse()
        val ref = fixture.sourceDate.minusDays(1)
        val original = applyText(fixture, "通知编号：K42\n事务回归课程明天第3-4节调到后天第5-6节，教室B202", ref)
        val revised = fixture.runtime.ingestText(
            "通知编号：K42\n更新通知：事务回归课程明天第3-4节调到大后天第7-8节，教室C303", InboxOrigin.SHARE_SHEET, ref
        ) as InboxIngestOutcome.Created
        val view = fixture.runtime.store.getProposals(revised.itemId).single()
        assertEquals(original.refs.single().id, (view.action as ProposedAction.ModifyCourseOccurrence).expectedOccurrenceId)
        val preview = fixture.runtime.applier.previewForProposal(view, emptyMap())
        assertEquals(fixture.sourceDate.plusDays(1).toString(), preview.preview.fields.single { it.key == "date" }.before)
        assertTrue(fixture.runtime.applier.applyConfirmed(preview).applied)
        assertEquals(1, fixture.targetCount())
        assertEquals(fixture.sourceDate.plusDays(2).toString(), fixture.database.campusDao().getOccurrenceOverridesSnapshot()
            .single { it.moveRole == OccurrenceOverride.MOVE_ROLE_TARGET }.dateIso)
    }

    private suspend fun applyText(fixture: Fixture, text: String, referenceDate: LocalDate? = null): InboxApplyItemResult {
        val imported = fixture.runtime.ingestText(text, InboxOrigin.SHARE_SHEET, referenceDate)
        check(imported is InboxIngestOutcome.Created) { "样本解析失败：$imported" }
        val view = fixture.runtime.store.getProposals(imported.itemId).single()
        val preview = fixture.runtime.applier.previewForProposal(view, emptyMap())
        assertTrue(preview.preview.blockingIssues.toString(), preview.preview.applicable)
        return fixture.runtime.applier.applyConfirmed(preview).also { assertTrue(it.toString(), it.applied) }
    }

    @Test
    fun clearingTaskDueDoesNotPersistAnInventedDeadline() = runBlocking {
        val fixture = fixture()
        val share = fixture.runtime.ingestText("实验报告截止 2026-12-03 14:00", InboxOrigin.SHARE_SHEET)
            as InboxIngestOutcome.Created
        val proposal = fixture.runtime.store.getProposals(share.itemId).single()
        val preview = fixture.runtime.applier.previewForProposal(proposal, mapOf("due" to "无"))
        assertTrue(preview.preview.warnings.any { it.contains("按通知接收时间排列") })
        assertEquals("（无截止时间）", preview.preview.fields.single { it.key == "due" }.after)
        val applied = fixture.runtime.applier.applyConfirmed(preview)
        val row = checkNotNull(fixture.database.vaultDao().getPersonalEvent(applied.refs.single().id))
        assertEquals("UNCERTAIN", row.timeSemantics)
        assertEquals(fixture.runtime.store.getItem(share.itemId)?.receivedAtEpochMs, row.startAtEpochMs)
    }

    @Test
    fun switchingAwayAndBackRejectsOldShareAndConfirmation() = runBlocking {
        val fixture = fixture()
        fixture.seedCourse()
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val old = fixture.session
        val notice = fixture.proposal("B202")
        val preview = fixture.runtime.applier.previewForProposal(notice, emptyMap())
        val extractionStarted = CompletableDeferred<Unit>()
        val resumeExtraction = CompletableDeferred<Unit>()
        val service = pausedPdfIngest(fixture, extractionStarted, resumeExtraction)
        val intake = async(Dispatchers.Default) {
            service.ingestPdf(byteArrayOf(1, 2, 3), InboxOrigin.SHARE_SHEET)
        }
        try {
            withTimeout(10_000) { extractionStarted.await() }
            val other = sessions.createOfflineProfile(old.school, "另一离线身份")
            val previousCount = fixture.database.inboxDao().countItems()
            assertEquals(0, switchProfile(sessions, other.id).repository.inboxDatabase.inboxDao().countItems())
            val restored = switchProfile(sessions, old.profileId)
            assertTrue(restored.generation > old.generation)
            val restoredRuntime = InboxRuntime.bind(RuntimeEnvironment.getApplication(), restored)
            resumeExtraction.complete(Unit)
            assertEquals(InboxIngestOutcome.Rejected("session-changed"), intake.await())
            assertEquals(previousCount, fixture.database.inboxDao().countItems())
            assertEquals("session-changed", restoredRuntime.applier.applyConfirmed(preview).errorKind)
            assertEquals(0, fixture.targetCount())
        } finally {
            resumeExtraction.complete(Unit)
        }
    }

    @Test
    fun pdfExtractionFromBeforeWipeCannotCommitAfterReconfiguration() = runBlocking {
        val fixture = fixture()
        val extractionStarted = CompletableDeferred<Unit>()
        val resumeExtraction = CompletableDeferred<Unit>()
        val service = pausedPdfIngest(fixture, extractionStarted, resumeExtraction)
        val intake = async(Dispatchers.Default) {
            service.ingestPdf(byteArrayOf(1, 2, 3), InboxOrigin.SHARE_SHEET)
        }
        try {
            withTimeout(10_000) { extractionStarted.await() }
            val repository = fixture.session.repository
            repository.profileDataWiper.wipeAllPersonalData()
            repository.campusServicesRepository.completeOnboarding()
            resumeExtraction.complete(Unit)
            assertEquals(InboxIngestOutcome.Rejected("session-changed"), intake.await())
            assertEquals(0, fixture.database.inboxDao().countItems())
            assertEquals(0, fixture.database.vaultDao().countBlobStore())
        } finally {
            resumeExtraction.complete(Unit)
        }
    }

    private fun pausedPdfIngest(
        fixture: Fixture,
        extractionStarted: CompletableDeferred<Unit>,
        resumeExtraction: CompletableDeferred<Unit>
    ): InboxIngestService {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val blobs = VaultBlobStore(fixture.database)
        val adapter = InboxTextExtractionAdapter(blobs, fixture.runtime.scope) {
            object : TextExtractPort {
                override suspend fun extractPdf(request: PdfExtractionRequest): Nothing {
                    extractionStarted.complete(Unit)
                    resumeExtraction.await()
                    error("模拟抽取失败")
                }
                override suspend fun extractImage(request: ImageExtractionRequest): Nothing = error("仅 PDF")
                override fun close() = Unit
            }
        }
        return InboxIngestService(
            fixture.session.repository, fixture.runtime.store, blobs, adapter,
            fixture.runtime.scope, InboxSessionGuard(sessions, fixture.session)
        )
    }

    @Test
    fun pdfOriginalBelongsToItsProfileAndWipeRevokesItsViewer() = runBlocking {
        val fixture = fixture()
        val context = RuntimeEnvironment.getApplication()
        val sessions = AccountSessionCoordinator.getInstance(context)
        val bytes = "%PDF-1.4\n合成原件\n%%EOF\n".toByteArray()
        val service = InboxIngestService(
            fixture.session.repository, fixture.runtime.store, VaultBlobStore(fixture.database),
            extractionAdapter = null, scope = fixture.runtime.scope,
            sessionGuard = InboxSessionGuard(sessions, fixture.session)
        )
        val outcome = service.ingestPdf(bytes, InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.ParseFailed
        val blobId = fixture.runtime.originalsForItem(outcome.itemId).single().blobId
        val stored = checkNotNull(fixture.runtime.openOriginal(outcome.itemId, blobId))
        assertTrue(bytes.contentEquals(stored.content()))
        val initialGeneration = fixture.runtime.wipeState.value.generation

        val other = sessions.createOfflineProfile(fixture.session.school, "原件隔离测试身份")
        val otherSession = switchProfile(sessions, other.id)
        val otherRuntime = InboxRuntime.bind(context, otherSession)
        assertEquals(null, fixture.runtime.openOriginal(outcome.itemId, blobId))
        assertEquals(null, otherRuntime.openOriginal(outcome.itemId, blobId))
        assertTrue(!fixture.runtime.isCurrent(initialGeneration))

        val restored = switchProfile(sessions, fixture.session.profileId)
        val runtime = InboxRuntime.bind(context, restored)
        val generation = runtime.wipeState.value.generation
        assertTrue(bytes.contentEquals(checkNotNull(runtime.openOriginal(outcome.itemId, blobId)).content()))
        val revoked = async { runtime.awaitRevocation(generation) }
        try {
            restored.repository.profileDataWiper.wipeAllPersonalData()
            withTimeout(10_000) { revoked.await() }
        } finally {
            revoked.cancel()
        }
        assertTrue(!runtime.isCurrent(generation))
        assertEquals(null, runtime.openOriginal(outcome.itemId, blobId))
        assertEquals(0, restored.repository.inboxDatabase.inboxDao().countItems())
        assertEquals(0, restored.repository.inboxDatabase.vaultDao().countBlobStore())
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
