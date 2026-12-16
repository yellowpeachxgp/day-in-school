package cn.edu.haut.campus.core.guide.android

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.FlowRunner
import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.guide.GuideSecurityException
import cn.edu.haut.campus.core.guide.InMemoryGuideProgressStore
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.timeline.TimeWindow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class EmbeddedHautProcedurePackTest {

    @Test
    fun embeddedHautProcedurePackPassesExactByteSignatureAndSchemaVerification() {
        val context = RuntimeEnvironment.getApplication()

        val pack = EmbeddedHautProcedurePack.load(context, LocalDate.parse("2026-11-28"))

        assertEquals("haut.procedures", pack.packId)
        assertEquals(DisDatapackKind.PROCEDURE_GUIDE, pack.kind)
        val refs = pack.items.flatMap { row ->
            val procedure = requireNotNull(pack.procedureOrNull(row.id))
            listOfNotNull(procedure.placeRef) + procedure.steps.mapNotNull { it.placeRef }
        }
        assertEquals(20, refs.size)
        assertEquals(17, refs.count { "/campus/" in it })
        assertEquals(3, refs.count { "/building/" in it })
        assertEquals(10, pack.items.size)
        assertEquals("e500477c292f3f736b70895b95659ff89a32a6d70043b524eac3535ea984bc2a", pack.artifactSha256)
        assertEquals("2026.11.29", pack.version)
        assertTrue(pack.items.all { pack.metadataFor(it.id).verificationLevel == VerificationLevel.UNVERIFIED })
        assertTrue(pack.signerFingerprint.isNotBlank())
    }

    @Test
    fun invalidProcedureSignatureLeavesSharedRuntimeUsable() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val zone = ZoneId.of("Asia/Shanghai")
        val opportunity = EmbeddedHautOpportunityPack.load(context, LocalDate.of(2026, 11, 29))
        val database = Room.inMemoryDatabaseBuilder(context, HautDatabase::class.java).build()
        try {
            val runtime = GuideAndroidRuntime(
                opportunityResult = Result.success(opportunity),
                procedurePackage = Result.failure(GuideSecurityException("办事流程包验签失败")),
                progressStore = VaultGuideProgressStore.forDatabase(database),
                zone = zone
            )
            val scope = SchoolAccountScope(SchoolId("haut"), AccountId("test-account"), ProfileId("test-profile"))
            val window = TimeWindow(Instant.parse("2026-11-29T00:00:00Z"), Instant.parse("2026-11-30T00:00:00Z"))

            assertTrue(runtime.procedurePackage.isFailure)
            assertEquals(opportunity, runtime.opportunityPackage)
            assertTrue(runtime.timelineSource.observe(scope, window).first().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun embeddedPackContainsEndToEndConditionalReimbursementBranch() {
        val context = RuntimeEnvironment.getApplication()
        val pack = EmbeddedHautProcedurePack.load(context, LocalDate.parse("2026-11-28"))
        val item = pack.procedureOrNull("medical-expense-reimbursement")

        assertTrue(item != null)
        assertTrue(item!!.questions.any { it.id == "reimbursement-kind" })
        val question = item.questions.single { it.id == "reimbursement-kind" }
        assertTrue(question.options.any { it.nextStepId == "regular-referral" })
        assertTrue(question.options.any { it.nextStepId == "submit-review" })

        val regular = cn.edu.haut.campus.core.guide.ProcedurePathEvaluator.evaluate(
            item,
            mapOf("reimbursement-kind" to "regular-referral"),
            emptyList()
        )
        val emergency = cn.edu.haut.campus.core.guide.ProcedurePathEvaluator.evaluate(
            item,
            mapOf("reimbursement-kind" to "emergency"),
            emptyList()
        )
        assertTrue(regular.path.steps.any { it.id == "regular-referral" })
        assertTrue(regular.path.steps.any { it.id == "submit-review" })
        assertTrue(emergency.path.steps.none { it.id == "regular-referral" })
        assertTrue(emergency.path.steps.any { it.id == "submit-review" })
    }

    @Test
    fun graduateCertificateBranchRetainsOriginalMaterialIndicesAndRejectsOffPathWrites() = runTest {
        val pack = EmbeddedHautProcedurePack.load(RuntimeEnvironment.getApplication(), LocalDate.of(2026, 12, 16))
        val scope = SchoolAccountScope(SchoolId("haut"), AccountId("test-account"), ProfileId("test-profile"))
        val runner = FlowRunner(InMemoryGuideProgressStore())
        val id = "graduate-id-reissue-or-replace"
        runner.start(scope, pack, id)
        val lost = runner.answer(scope, pack, id, "certificate-case", "lost")
        assertTrue(lost.path.materials.any { it.name.contains("报纸") && it.required })
        assertTrue(lost.path.materials.none { it.name == "破损研究生证" })
        runner.setMaterialCompleted(scope, pack, id, 0, true)
        runner.clearAnswerFrom(scope, pack, id, "certificate-case")
        val damaged = runner.answer(scope, pack, id, "certificate-case", "damaged")
        assertTrue(damaged.path.materials.none { it.name.contains("报纸") })
        assertTrue(damaged.path.materials.any { it.name == "破损研究生证" && it.required })
        val error = runCatching { runner.setMaterialNote(scope, pack, id, 0, "过期操作") }.exceptionOrNull()
        assertTrue(error is cn.edu.haut.campus.core.guide.GuideOperationException)
        assertTrue(runner.setMaterialCompleted(scope, pack, id, 5, true).snapshot.completedMaterials.containsKey(5))
    }

    @Test
    fun realEmbeddedMedicalReimbursementRunsEndToEndOnBothBranches() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val pack = EmbeddedHautProcedurePack.load(context, LocalDate.parse("2026-11-28"))
        val scope = SchoolAccountScope(
            schoolId = SchoolId("haut"),
            accountId = AccountId("embedded-procedure-test"),
            profileId = ProfileId("embedded-procedure-test-profile")
        )
        val cases = listOf(
            "regular-referral" to listOf("confirm-scope", "prepare-materials", "regular-referral", "submit-review", "review-register-fill"),
            "emergency" to listOf("confirm-scope", "prepare-materials", "submit-review", "review-register-fill")
        )

        cases.forEach { (answer, expectedSteps) ->
            val store = InMemoryGuideProgressStore()
            val runner = FlowRunner(store)
            var state = runner.start(scope, pack, "medical-expense-reimbursement")
            assertEquals(GuideRunStatus.AWAITING_QUESTION, state.status)

            state = runner.answer(scope, pack, "medical-expense-reimbursement", "reimbursement-kind", answer)
            assertEquals(expectedSteps, state.path.steps.map { it.id })
            assertTrue(state.path.complete)

            expectedSteps.forEach { stepId ->
                state = runner.completeCurrentStep(scope, pack, "medical-expense-reimbursement", stepId)
            }
            assertEquals(GuideRunStatus.COMPLETED, state.status)
            assertEquals(expectedSteps.size, state.completedCount)
        }
    }
}
