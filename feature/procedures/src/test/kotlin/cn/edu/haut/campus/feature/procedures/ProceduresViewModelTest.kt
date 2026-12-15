package cn.edu.haut.campus.feature.procedures

import cn.edu.haut.campus.core.guide.FlowRunner
import cn.edu.haut.campus.core.guide.GuideItemMetadata
import cn.edu.haut.campus.core.guide.GuidePackage
import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.guide.GuideTimelineSource
import cn.edu.haut.campus.core.guide.InMemoryGuideProgressStore
import cn.edu.haut.campus.core.guide.ProcedureRunSnapshot
import cn.edu.haut.campus.core.guide.ScheduledStep
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackMaterial
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.ProcedureQuestion
import cn.edu.haut.campus.core.packages.datapack.ProcedureQuestionOption
import cn.edu.haut.campus.core.packages.datapack.ProcedureStep
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackKind
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiEffect
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ViewModel 级端到端：目录搜索、分支答案、个人材料/步骤清单、显式提醒进入 Timeline、反馈草稿。 */
class ProceduresViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC)
    private val zone: ZoneId = ZoneOffset.UTC
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("account-procedures-test"),
        profileId = ProfileId("profile-procedures-test")
    )
    private val source = DataPackSource("https://example.com/hospital-notice", "校医院公开通知（测试）", "2026-11-20")
    private val item = DisDatapackItem.ProcedureGuide(
        id = "medical-expense-reimbursement",
        title = "转外门诊或急诊医疗费报销",
        summary = "测试用合成流程",
        steps = listOf(
            ProcedureStep("confirm-scope", "确认报销范围", "确认费用属于公开通知范围", "haut/lianhuajie/building/b_hospital", 10),
            ProcedureStep("regular-referral", "普通转外先取得转诊证明", "普通门诊需转诊证明", "haut/lianhuajie/building/b_hospital", 20),
            ProcedureStep("submit-review", "提交审核", "按通知时间地点提交", "haut/lianhuajie/building/b_hospital", 30)
        ),
        questions = listOf(
            ProcedureQuestion(
                id = "reimbursement-kind",
                question = "要报销的是普通转外门诊还是急诊？",
                options = listOf(
                    ProcedureQuestionOption("regular-referral", "普通转外门诊", nextStepId = "regular-referral"),
                    ProcedureQuestionOption("emergency", "急诊", nextStepId = "submit-review")
                )
            )
        ),
        materials = listOf(
            DataPackMaterial("门诊收费票据", required = true),
            DataPackMaterial("转诊证明", required = false, note = "普通转外门诊需要；急诊不需要")
        ),
        placeRef = "haut/lianhuajie/building/b_hospital",
        officeHours = "每周二下午（测试）"
    )
    private val pack = GuidePackage(
        packId = "haut.procedures",
        schoolId = "haut",
        kind = DisDatapackKind.PROCEDURE_GUIDE,
        version = "2026.11.28",
        artifactSha256 = "a".repeat(64),
        payloadSha256 = "b".repeat(64),
        signerFingerprint = "c".repeat(64),
        freshness = DataPackFreshness.CURRENT,
        verificationLevel = VerificationLevel.UNVERIFIED,
        sources = listOf(source),
        items = listOf(item),
        itemMetadata = mapOf(
            item.id to GuideItemMetadata(
                sources = listOf(source),
                verifiedAt = LocalDate.parse("2026-11-20"),
                reviewBy = LocalDate.parse("2027-05-20"),
                verificationLevel = VerificationLevel.UNVERIFIED,
                freshness = DataPackFreshness.CURRENT
            )
        )
    )

    @Test
    fun conditionalBranchEndToEndMaterialProgressAndReminderTimeline() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store)
        try {
            waitFor { vm.uiState.value.status == ProceduresStatus.READY }
            vm.onAction(ProceduresUiAction.Start(item.id))
            waitFor { vm.uiState.value.items.single().tracked }
            assertTrue(vm.uiState.value.items.single().materials[1].awaitingBranch)

            vm.onAction(ProceduresUiAction.Answer(item.id, "reimbursement-kind", "regular-referral"))
            waitFor { vm.uiState.value.items.single().steps.map { it.id }.contains("regular-referral") }
            var uiItem = vm.uiState.value.items.single()
            assertEquals(listOf("confirm-scope", "regular-referral", "submit-review"), uiItem.steps.map { it.id })
            assertTrue(uiItem.pathComplete)
            assertTrue(uiItem.materials[1].required)
            assertEquals(2, uiItem.requiredMaterialCount)

            vm.onAction(ProceduresUiAction.SetMaterialCompleted(item.id, 0, true))
            vm.onAction(ProceduresUiAction.SetMaterialNote(item.id, 1, "急诊不需要；普通转外需要"))
            waitFor {
                val snapshot = store.loadProcedureRun(scope, pack.packId, item.id)
                snapshot?.completedMaterials?.containsKey(0) == true && snapshot.materialNotes[1] != null
            }

            vm.onAction(ProceduresUiAction.OpenSchedule(item.id, "regular-referral"))
            vm.onAction(ProceduresUiAction.ScheduleDateTimeChanged("2026-12-01 09:00"))
            vm.onAction(ProceduresUiAction.ScheduleDurationChanged("30"))
            vm.onAction(ProceduresUiAction.SubmitSchedule)
            waitFor {
                store.loadProcedureRun(scope, pack.packId, item.id)?.scheduledSteps?.containsKey("regular-referral") == true
            }

            vm.onAction(ProceduresUiAction.CompleteCurrentStep(item.id, "confirm-scope"))
            waitFor { vm.uiState.value.items.single().currentStepId == "regular-referral" }
            vm.onAction(ProceduresUiAction.CompleteCurrentStep(item.id, "regular-referral"))
            waitFor { vm.uiState.value.items.single().currentStepId == "submit-review" }
            vm.onAction(ProceduresUiAction.CompleteCurrentStep(item.id, "submit-review"))
            waitFor { vm.uiState.value.items.single().runStatus == GuideRunStatus.COMPLETED }

            uiItem = vm.uiState.value.items.single()
            assertEquals(3, uiItem.completedCount)
            assertEquals(1, uiItem.materials.count { it.completed })
            assertEquals("急诊不需要；普通转外需要", uiItem.materials[1].userNote)

            val events = GuideTimelineSource(listOf(pack), store, zone)
                .observe(scope, TimeWindow(Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2026-12-02T00:00:00Z")))
                .first()
            val reminder = events.singleOrNull { it.kind == TimelineKind.PROCEDURE_STEP }
            assertNotNull(reminder)
            assertEquals("regular-referral", reminder!!.sourceMetadata["stepId"])
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun emergencyBranchOmitsReferralProofFromPersonalChecklist() = runBlocking {
        val vm = createViewModel(InMemoryGuideProgressStore())
        try {
            waitFor { vm.uiState.value.status == ProceduresStatus.READY }
            vm.onAction(ProceduresUiAction.Start(item.id))
            waitFor { vm.uiState.value.items.single().questions.single().actionable }
            vm.onAction(ProceduresUiAction.Answer(item.id, "reimbursement-kind", "emergency"))
            waitFor { vm.uiState.value.items.single().pathComplete }

            val checklist = vm.uiState.value.items.single().materials
            assertEquals(listOf("门诊收费票据"), checklist.map { it.name })
            assertEquals(0, checklist.single().index)
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun catalogSearchCoversTitleMaterialsStepsAndContacts() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store)
        try {
            waitFor { vm.uiState.value.status == ProceduresStatus.READY }
            vm.onAction(ProceduresUiAction.QueryChanged("提交审核"))
            waitFor { vm.uiState.value.items.size == 1 && vm.uiState.value.query == "提交审核" }
            assertEquals(item.id, vm.uiState.value.items.single().id)

            vm.onAction(ProceduresUiAction.QueryChanged("转诊证明"))
            waitFor { vm.uiState.value.items.size == 1 && vm.uiState.value.query == "转诊证明" }
            assertEquals(item.id, vm.uiState.value.items.single().id)

            vm.onAction(ProceduresUiAction.QueryChanged("不存在的窗口"))
            waitFor { vm.uiState.value.items.isEmpty() && vm.uiState.value.query == "不存在的窗口" }
            assertEquals(1, vm.uiState.value.totalCount)
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun feedbackDraftIncludesSourceArtifactAndNeverClaimsAutomaticUpload() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store)
        try {
            waitFor { vm.uiState.value.status == ProceduresStatus.READY }
            vm.onAction(ProceduresUiAction.OpenFeedback(item.id))
            vm.onAction(ProceduresUiAction.FeedbackKindSelected(ProcedureFeedbackKind.CONTACT_INVALID))
            vm.onAction(ProceduresUiAction.FeedbackNoteChanged("联系电话无法接通"))
            vm.onAction(ProceduresUiAction.GenerateFeedback)
            waitFor { vm.uiState.value.feedbackDraft?.generatedText != null }

            val generated = vm.uiState.value.feedbackDraft!!.generatedText!!
            assertTrue(generated.contains(item.id))
            assertTrue(generated.contains("artifact aaaa"))
            assertTrue(generated.contains(source.url))
            assertTrue(generated.contains("没有自动上传"))
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun failedSourceOpenExposesTheLinkAndOffersLocalFeedback() = runBlocking {
        val vm = createViewModel(InMemoryGuideProgressStore())
        try {
            waitFor { vm.uiState.value.status == ProceduresStatus.READY }
            val pendingEffect = async(start = CoroutineStart.UNDISPATCHED) { vm.effects.first() }
            vm.onAction(ProceduresUiAction.OpenSource(item.id, source.url))
            val effect = withTimeout(3_000) { pendingEffect.await() } as ProceduresUiEffect.OpenUrl
            vm.onAction(ProceduresUiAction.LinkOpenFailed(effect.url, effect.sourceItemId))

            assertEquals(source.url, vm.uiState.value.linkOpenFailure?.url)
            assertNull(vm.uiState.value.feedbackDraft)
            val copy = async(start = CoroutineStart.UNDISPATCHED) { vm.effects.first() }
            vm.onAction(ProceduresUiAction.CopySource(item.id, source.url))
            assertEquals(source.url, (withTimeout(3_000) { copy.await() } as ProceduresUiEffect.CopyText).text)
            vm.onAction(ProceduresUiAction.FeedbackOnLinkFailure)
            val draft = requireNotNull(vm.uiState.value.feedbackDraft)
            assertEquals(ProcedureFeedbackKind.SOURCE_UNAVAILABLE, draft.kind)
            assertTrue(draft.note.contains(source.url))
            assertNull(vm.uiState.value.linkOpenFailure)
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun campusOnlyMapClickEmitsACanonicalDestination() = runBlocking {
        val vm = createViewModel(InMemoryGuideProgressStore())
        try {
            val placeRef = "haut/songshanlu/campus/songshanlu"
            val pendingEffect = async(start = CoroutineStart.UNDISPATCHED) { vm.effects.first() }
            vm.onAction(ProceduresUiAction.OpenMap(placeRef))
            assertEquals(ProceduresUiEffect.OpenMap(placeRef), withTimeout(3_000) { pendingEffect.await() })
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun sourceReviewRefreshesAtMidnightInTheSchoolZoneWithoutProgressChanges() = runTest {
        val start = Instant.parse("2027-05-20T15:59:59Z")
        val schoolZone = ZoneId.of("Asia/Shanghai")
        val testClock = object : Clock() {
            override fun instant(): Instant = start.plusMillis(testScheduler.currentTime)
            override fun getZone(): ZoneId = schoolZone
            override fun withZone(zone: ZoneId): Clock = Clock.fixed(instant(), zone)
        }
        val store = InMemoryGuideProgressStore()
        val vm = ProceduresViewModel(scope, pack, FlowRunner(store, testClock), store, schoolZone, testClock, StandardTestDispatcher(testScheduler))
        try {
            runCurrent()
            assertEquals(DataPackFreshness.CURRENT, vm.uiState.value.items.single().freshness)

            advanceTimeBy(1_000)
            runCurrent()

            assertEquals(DataPackFreshness.REVIEW_DUE, vm.uiState.value.items.single().freshness)
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun impossibleDatesAreShownInScheduleDialogAndNeverSaved() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store)
        try {
            waitFor { vm.uiState.value.status == ProceduresStatus.READY }
            vm.onAction(ProceduresUiAction.Start(item.id))
            waitFor { vm.uiState.value.items.single().tracked }
            vm.onAction(ProceduresUiAction.OpenSchedule(item.id, "confirm-scope"))

            for (text in listOf("2026-02-30 09:00", "2027-02-29 09:00", "2028-02-29 24:00")) {
                vm.onAction(ProceduresUiAction.ScheduleDateTimeChanged(text))
                vm.onAction(ProceduresUiAction.SubmitSchedule)
                assertNotNull(vm.uiState.value.scheduleDraft?.errorMessage)
                assertTrue(requireNotNull(store.loadProcedureRun(scope, pack.packId, item.id)).scheduledSteps.isEmpty())
            }
            vm.onAction(ProceduresUiAction.ScheduleDateTimeChanged("2028-02-29 09:00"))
            vm.onAction(ProceduresUiAction.SubmitSchedule)
            waitFor { vm.uiState.value.scheduleDraft == null }
            val schedule = store.loadProcedureRun(scope, pack.packId, item.id)?.scheduledSteps?.get("confirm-scope")
            assertEquals(Instant.parse("2028-02-29T09:00:00Z"), schedule?.startAt)
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun definitionChangedProgressIsFrozenAndNeverProjectedOntoNewArtifact() = runBlocking {
        val store = InMemoryGuideProgressStore()
        store.saveProcedureRun(
            ProcedureRunSnapshot(
                scope = scope,
                packId = pack.packId,
                itemId = item.id,
                packVersion = pack.version,
                artifactSha256 = "d".repeat(64),
                answers = mapOf("reimbursement-kind" to "regular-referral"),
                completedMaterials = mapOf(0 to Instant.parse("2026-11-20T00:00:00Z")),
                materialNotes = mapOf(0 to "旧 artifact 备注"),
                scheduledSteps = mapOf(
                    "regular-referral" to ScheduledStep(Instant.parse("2026-12-01T01:00:00Z"), Duration.ofMinutes(30))
                ),
                createdAt = Instant.parse("2026-11-20T00:00:00Z"),
                updatedAt = Instant.parse("2026-11-20T01:00:00Z"),
                revision = 2
            )
        )
        val vm = createViewModel(store)
        try {
            waitFor { vm.uiState.value.status == ProceduresStatus.READY }
            val uiItem = vm.uiState.value.items.single()

            assertTrue(uiItem.definitionChanged)
            assertEquals(1, vm.uiState.value.outdatedProgressCount)
            assertTrue(uiItem.questions.none { it.answeredValue != null })
            assertTrue(uiItem.steps.none { it.scheduledStartAt != null })
            assertTrue(uiItem.materials.none { it.completed || it.userNote != null })
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun unavailableGuideStillShowsLocalMaterialsAndAppointments() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val runner = FlowRunner(store, clock)
        runner.start(scope, pack, item.id)
        runner.setMaterialCompleted(scope, pack, item.id, 0, true)
        runner.setMaterialNote(scope, pack, item.id, 0, "纸质材料")
        runner.scheduleStep(scope, pack, item.id, "confirm-scope", Instant.parse("2026-12-01T09:00:00Z"))
        for (catalog in listOf(null, pack.copy(items = emptyList(), itemMetadata = emptyMap()))) {
            val vm = createViewModel(store, catalog)
            try {
                waitFor { vm.uiState.value.status == ProceduresStatus.READY }
                val state = vm.uiState.value
                assertTrue(state.items.isEmpty())
                val history = state.history.single()
                assertTrue(history.contains("门诊收费票据") && history.contains("纸质材料"))
                assertTrue(history.contains("09:00") && history.contains("重新确认"))
            } finally {
                vm.closeForSessionEnd()
            }
        }
    }

    private fun createViewModel(store: InMemoryGuideProgressStore, catalog: GuidePackage? = pack): ProceduresViewModel = ProceduresViewModel(
        accountScope = scope,
        guidePackage = catalog,
        flowRunner = FlowRunner(store, clock),
        progressStore = store,
        zone = zone,
        clock = clock
    )

    private suspend fun waitFor(condition: suspend () -> Boolean) {
        withTimeout(3_000) {
            while (!condition()) delay(10)
        }
    }
}
