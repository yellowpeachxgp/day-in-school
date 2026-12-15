package cn.edu.haut.campus.feature.opportunities

import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.GuideItemMetadata
import cn.edu.haut.campus.core.guide.GuidePackage
import cn.edu.haut.campus.core.guide.InMemoryGuideProgressStore
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.OpportunityProgressTracker
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.AttemptType
import cn.edu.haut.campus.core.model.CourseCategory
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackMaterial
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.OpportunityCategory
import cn.edu.haut.campus.core.packages.datapack.OpportunityRequirement
import cn.edu.haut.campus.feature.opportunities.state.EditorMode
import cn.edu.haut.campus.feature.opportunities.state.LinkOperation
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesStatus
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiAction
import cn.edu.haut.campus.feature.opportunities.state.OpportunityEditor
import cn.edu.haut.campus.feature.opportunities.state.OpportunityLinkEffect
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ViewModel 级回归：成绩事实、用户线索、人工修正、材料与申请状态闭环。 */
class OpportunitiesViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC)
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("account-opportunities-test"),
        profileId = ProfileId("profile-opportunities-test")
    )
    private val source = DataPackSource("https://example.com/notice", "公开来源", "2026-11-20")
    private val item = DisDatapackItem.OpportunityCatalog(
        id = "demo-scholarship",
        title = "测试奖学金",
        summary = "合成机会",
        category = OpportunityCategory.SCHOLARSHIP,
        organizer = "测试单位",
        deadlineAt = "2026-12-05T17:00:00+08:00",
        requirements = listOf(
            OpportunityRequirement("no-failed-course", "评选年度内无不及格科目", computable = true),
            OpportunityRequirement("mentor", "有指导教师或学院确认", computable = false)
        ),
        materials = listOf(DataPackMaterial("申请审批表", required = true, validDays = 30)),
        applicationUrl = "https://example.com/apply"
    )
    private val pack = GuidePackage(
        packId = "haut.opportunities",
        schoolId = "haut",
        kind = DisDatapackKind.OPPORTUNITY_CATALOG,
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
    fun catalogComputesGradeEvidenceWithoutTurningMissingInformationIntoEligible() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store, listOf(passingGrade()))
        try {
            waitFor { vm.uiState.value.status == OpportunitiesStatus.READY }
            val uiItem = vm.uiState.value.items.single()

            assertEquals(EligibilityState.NEEDS_VERIFICATION, uiItem.effectiveEligibility)
            val gradeRequirement = uiItem.requirements.first { it.id == "no-failed-course" }
            assertEquals(RequirementFactSource.COMPUTED, gradeRequirement.factSource)
            assertEquals(RequirementSatisfaction.SATISFIED, gradeRequirement.automaticSatisfaction)
            assertTrue(uiItem.missingRequirementIds.contains("mentor"))
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun trackingPersistsComputedFactsAndUserAttestationStillNeedsVerification() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store, listOf(passingGrade()))
        try {
            waitFor { vm.uiState.value.status == OpportunitiesStatus.READY }
            vm.onAction(OpportunitiesUiAction.Track(item.id))
            waitFor {
                store.loadOpportunityProgress(scope, pack.packId, item.id)
                    ?.facts?.get("no-failed-course")?.source == RequirementFactSource.COMPUTED
            }

            vm.onAction(
                OpportunitiesUiAction.RecordUserFact(
                    item.id,
                    "mentor",
                    RequirementSatisfaction.SATISFIED
                )
            )
            waitFor {
                store.loadOpportunityProgress(scope, pack.packId, item.id)
                    ?.facts?.get("mentor")?.source == RequirementFactSource.USER_ATTESTATION
            }
            waitFor { vm.uiState.value.items.single().requirements.first { it.id == "mentor" }.factSource == RequirementFactSource.USER_ATTESTATION }

            val uiItem = vm.uiState.value.items.single()
            val mentor = uiItem.requirements.first { it.id == "mentor" }
            assertEquals(RequirementSatisfaction.SATISFIED, mentor.satisfaction)
            assertEquals(RequirementSatisfaction.UNKNOWN, mentor.automaticSatisfaction)
            assertEquals(EligibilityState.NEEDS_VERIFICATION, uiItem.effectiveEligibility)
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun manualOverrideMaterialAndApplicationStatusRoundTrip() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store, listOf(passingGrade()))
        try {
            waitFor { vm.uiState.value.status == OpportunitiesStatus.READY }
            vm.onAction(OpportunitiesUiAction.Track(item.id))
            waitFor { store.loadOpportunityProgress(scope, pack.packId, item.id) != null }

            vm.onAction(OpportunitiesUiAction.SetMaterialCompleted(item.id, 0, true))
            waitFor { store.loadOpportunityProgress(scope, pack.packId, item.id)?.completedMaterials?.containsKey(0) == true }
            vm.onAction(OpportunitiesUiAction.SetApplicationStatus(item.id, OpportunityApplicationStatus.SUBMITTED))
            waitFor { store.loadOpportunityProgress(scope, pack.packId, item.id)?.applicationStatus == OpportunityApplicationStatus.SUBMITTED }

            vm.onAction(OpportunitiesUiAction.OpenOverride(item.id))
            vm.onAction(OpportunitiesUiAction.OverrideStateChanged(EligibilityState.ELIGIBLE))
            vm.onAction(OpportunitiesUiAction.OverrideReasonChanged("学院书面确认可申报"))
            vm.onAction(OpportunitiesUiAction.SubmitOverride)
            waitFor { vm.uiState.value.items.single().effectiveEligibility == EligibilityState.ELIGIBLE }

            val uiItem = vm.uiState.value.items.single()
            assertEquals(EligibilityState.NEEDS_VERIFICATION, uiItem.baseEligibility)
            assertEquals(EligibilityState.ELIGIBLE, uiItem.effectiveEligibility)
            assertTrue(uiItem.manuallyOverridden)
            assertTrue(uiItem.materials.single().effectivelyCompleted)
            assertNotNull(uiItem.materials.single().expiresAt)
            assertEquals(OpportunityApplicationStatus.SUBMITTED, uiItem.applicationStatus)
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun applicationAndSourceRequireCatalogMembershipAndNeverSubmit() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store, emptyList())
        try {
            waitFor { vm.uiState.value.status == OpportunitiesStatus.READY }
            for (url in listOf(requireNotNull(item.applicationUrl), source.url)) {
                val opening = async(start = CoroutineStart.UNDISPATCHED) { vm.effects.first() }
                vm.onAction(OpportunitiesUiAction.Link(item.id, "https://example.com/other", LinkOperation.OPEN))
                vm.onAction(OpportunitiesUiAction.Link(item.id, url, LinkOperation.OPEN))
                assertEquals(OpportunityLinkEffect.Open(item.id, url), withTimeout(3000) { opening.await() })
                vm.onAction(OpportunitiesUiAction.LinkOpenFailed(item.id, url))
                val draft = requireNotNull(vm.uiState.value.linkFeedback)
                assertTrue(draft.openFailed && draft.draft.contains(url))
                val copying = async(start = CoroutineStart.UNDISPATCHED) { vm.effects.first() }
                vm.onAction(OpportunitiesUiAction.Link(item.id, url, LinkOperation.COPY))
                assertEquals(url, (withTimeout(3000) { copying.await() } as OpportunityLinkEffect.Copy).text)
                vm.onAction(OpportunitiesUiAction.CloseLinkFeedback)
            }
            assertEquals(null, store.loadOpportunityProgress(scope, pack.packId, item.id))
        } finally {
            vm.closeForSessionEnd()
        }
    }

    @Test
    fun reconfirmMovesCertificateToReadOnlyDetailsEvenAfterReopeningAndSourceRemoval() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val tracker = OpportunityProgressTracker(store, clock)
        tracker.track(scope, pack, item.id)
        tracker.setOverride(scope, pack, item.id, EligibilityState.ELIGIBLE, "旧版人工修正")
        val original = createViewModel(store, emptyList())
        try {
            waitFor { original.uiState.value.items.singleOrNull()?.tracked == true }
            val ui = original.uiState.value.items.single()
            val evidence = OpportunityEditor(ui, EditorMode.EVIDENCE,
                requirement = ui.requirements.single { it.id == "mentor" }, note = "合成证书依据")
            original.onAction(OpportunitiesUiAction.Edit(evidence))
            original.onAction(OpportunitiesUiAction.SaveEditor)
            waitFor { original.uiState.value.items.single().requirements.any { it.factNote == "合成证书依据" } }
        } finally {
            original.closeForSessionEnd()
        }

        val changed = pack.copy(artifactSha256 = "d".repeat(64))
        val review = createViewModel(store, emptyList(), catalog = changed)
        try {
            waitFor { review.uiState.value.items.singleOrNull()?.definitionChanged == true }
            assertTrue("合成证书依据" in review.uiState.value.history.single())
            val draft = OpportunityEditor(review.uiState.value.items.single(), EditorMode.RECONFIRM)
            review.onAction(OpportunitiesUiAction.Edit(draft))
            review.onAction(OpportunitiesUiAction.SaveEditor)
            waitFor { review.uiState.value.items.single().tracked }
            assertTrue("合成证书依据" in review.uiState.value.items.single().archivedRecords.single())
            assertTrue(review.uiState.value.history.isEmpty())
        } finally {
            review.closeForSessionEnd()
        }

        val reopened = createViewModel(store, emptyList(), catalog = changed)
        try {
            waitFor { reopened.uiState.value.items.singleOrNull()?.tracked == true }
            val current = reopened.uiState.value.items.single()
            assertEquals(EligibilityState.NEEDS_VERIFICATION, current.effectiveEligibility)
            assertTrue(!current.manuallyOverridden && current.manualOverrideReason == null)
            val requirement = current.requirements.single { it.id == "mentor" }
            assertTrue(requirement.factNote == null && requirement.factSource == null)
            val history = current.archivedRecords.single()
            assertTrue("只读历史" in history && "合成证书依据" in history && "旧版人工修正" in history)
        } finally {
            reopened.closeForSessionEnd()
        }

        val missing = createViewModel(store, emptyList(), catalog = null)
        try {
            waitFor { missing.uiState.value.status == OpportunitiesStatus.READY }
            assertTrue(missing.uiState.value.items.isEmpty())
            assertEquals(1, missing.uiState.value.history.count { "合成证书依据" in it })
        } finally {
            missing.closeForSessionEnd()
        }
    }

    @Test
    fun removedAndUpdatedSourcesKeepOldProgressAndNeverReapplyIt() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val tracker = OpportunityProgressTracker(store, clock)
        tracker.track(scope, pack, item.id)
        tracker.setMaterialCompleted(scope, pack, item.id, 0, true)
        tracker.setOverride(scope, pack, item.id, EligibilityState.ELIGIBLE, "旧依据")
        val original = tracker.setApplicationStatus(scope, pack, item.id, OpportunityApplicationStatus.SUBMITTED).snapshot
        val changed = pack.copy(
            artifactSha256 = "d".repeat(64),
            items = listOf(item.copy(deadlineAt = null, materials = listOf(DataPackMaterial("新版表格"))))
        )
        for (catalog in listOf(null, pack.copy(items = emptyList(), itemMetadata = emptyMap()), changed)) {
            val vm = createViewModel(store, listOf(passingGrade()), catalog = catalog)
            try {
                waitFor { vm.uiState.value.status == OpportunitiesStatus.READY }
                val state = vm.uiState.value
                val history = state.history.single()
                assertTrue(history.contains("申请审批表") && history.contains("已提交") && history.contains("旧依据"))
                if (catalog == changed) {
                    assertTrue(history.contains("截止时间") && history.contains("材料"))
                    val updated = state.items.single()
                    assertTrue(updated.definitionChanged && !updated.tracked)
                    assertTrue(!updated.materials.single().effectivelyCompleted && !updated.manuallyOverridden)
                } else {
                    assertTrue(state.items.isEmpty())
                }
                assertEquals(original, store.loadOpportunityProgress(scope, pack.packId, item.id))
            } finally {
                vm.closeForSessionEnd()
            }
        }
    }

    @Test
    fun taskPlanningValidationPersistenceAndRuleConfirmation() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val vm = createViewModel(store, emptyList())
        try {
            vm.onAction(OpportunitiesUiAction.Track(item.id))
            waitFor { vm.uiState.value.items.singleOrNull()?.tracked == true }
            val tracked = vm.uiState.value.items.single()
            val invalid = OpportunityEditor(tracked, EditorMode.TASK, title = "查审核", note = "模拟凭证",
                dateTime = "2027-02-29 09:00")
            vm.onAction(OpportunitiesUiAction.Edit(invalid))
            vm.onAction(OpportunitiesUiAction.SaveEditor)
            assertNotNull(vm.uiState.value.editor?.error)
            vm.onAction(OpportunitiesUiAction.Edit(invalid.copy(dateTime = "2027-02-28 09:00")))
            vm.onAction(OpportunitiesUiAction.SaveEditor)
            waitFor { vm.uiState.value.items.single().tasks.size == 1 && vm.uiState.value.editor == null }
            val withTask = vm.uiState.value.items.single()
            val original = withTask.tasks.single()
            assertEquals("模拟凭证", original.note)
            assertEquals(Instant.parse("2027-02-28T09:00:00Z"), original.at)
            vm.onAction(OpportunitiesUiAction.ToggleTask(withTask, original.id))
            waitFor { vm.uiState.value.items.single().tasks.single().completed }
            val plan = OpportunityEditor(vm.uiState.value.items.single(), EditorMode.PLAN,
                interval = "90", dateTime = "2027-12-01 09:00")
            assertEquals(4, plan.previewPlan().size)
            vm.onAction(OpportunitiesUiAction.Edit(plan))
            vm.onAction(OpportunitiesUiAction.SaveEditor)
            waitFor { vm.uiState.value.items.single().tasks.size == 5 }
        } finally {
            vm.closeForSessionEnd()
        }
        val changed = pack.copy(artifactSha256 = "f".repeat(64))
        val resumed = createViewModel(store, emptyList(), catalog = changed)
        try {
            waitFor { resumed.uiState.value.items.singleOrNull()?.definitionChanged == true }
            val review = OpportunityEditor(resumed.uiState.value.items.single(), EditorMode.RECONFIRM)
            resumed.onAction(OpportunitiesUiAction.Edit(review))
            resumed.onAction(OpportunitiesUiAction.SaveEditor)
            waitFor { resumed.uiState.value.items.single().tracked }
            val ui = resumed.uiState.value.items.single()
            assertEquals(5, ui.tasks.size)
            assertTrue(ui.tasks.first().completed && ui.tasks.first().note == "模拟凭证")
            assertTrue(resumed.uiState.value.history.isEmpty())
        } finally {
            resumed.closeForSessionEnd()
        }
    }

    @Test
    fun audienceFilterAndCertificateNoteAreCluesOnly() = runBlocking {
        val store = InMemoryGuideProgressStore()
        val entry = item.copy(summary = "二年级计算机专业")
        val vm = createViewModel(store, emptyList(), catalog = pack.copy(items = listOf(entry)))
        try {
            vm.onAction(OpportunitiesUiAction.Track(item.id))
            waitFor { vm.uiState.value.items.singleOrNull()?.tracked == true }
            vm.onAction(OpportunitiesUiAction.AudienceChanged("研究生"))
            assertTrue(vm.uiState.value.items.isEmpty())
            vm.onAction(OpportunitiesUiAction.AudienceChanged("二年级"))
            vm.onAction(OpportunitiesUiAction.QueryChanged("计算机"))
            val tracked = vm.uiState.value.items.single()
            val clause = tracked.requirements.single { it.id == "mentor" }
            val draft = OpportunityEditor(tracked, EditorMode.EVIDENCE, requirement = clause, note = "模拟证书依据")
            vm.onAction(OpportunitiesUiAction.Edit(draft))
            vm.onAction(OpportunitiesUiAction.SaveEditor)
            waitFor { vm.uiState.value.items.single().requirements.any { it.factNote == "模拟证书依据" } }
            val assessed = vm.uiState.value.items.single()
            assertEquals(EligibilityState.NEEDS_VERIFICATION, assessed.effectiveEligibility)
            assertEquals(RequirementFactSource.USER_ATTESTATION, assessed.requirements.single { it.id == "mentor" }.factSource)
        } finally {
            vm.closeForSessionEnd()
        }
    }

    private fun createViewModel(
        store: InMemoryGuideProgressStore,
        attempts: List<GradeAttempt>,
        officialGpa: BigDecimal? = null,
        catalog: GuidePackage? = pack
    ): OpportunitiesViewModel = OpportunitiesViewModel(
        accountScope = scope,
        guidePackage = catalog,
        tracker = OpportunityProgressTracker(store, clock),
        progressStore = store,
        gradeAttemptsFlow = MutableStateFlow(attempts),
        officialGpaFlow = MutableStateFlow(officialGpa),
        clock = clock
    )

    private fun passingGrade() = GradeAttempt(
        id = "ga-math",
        termId = "2025-2026-1",
        academicYear = "2025-2026",
        termNumber = 1,
        courseKey = "MATH",
        name = "高等数学",
        category = CourseCategory.COMPULSORY,
        credits = BigDecimal("3.0"),
        rawGrade = "85",
        numericScore = BigDecimal("85"),
        gradePoint = BigDecimal("3.5"),
        attemptType = AttemptType.NORMAL,
        passed = true,
        syncedAt = Instant.parse("2026-11-01T00:00:00Z")
    )

    private suspend fun waitFor(condition: suspend () -> Boolean) {
        withTimeout(3_000) {
            while (!condition()) delay(10)
        }
    }
}
