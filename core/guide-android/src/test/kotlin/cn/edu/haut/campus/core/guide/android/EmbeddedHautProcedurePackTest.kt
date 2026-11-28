package cn.edu.haut.campus.core.guide.android

import cn.edu.haut.campus.core.guide.FlowRunner
import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.guide.InMemoryGuideProgressStore
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import java.time.LocalDate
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
        assertEquals(10, pack.items.size)
        assertEquals("e500477c292f3f736b70895b95659ff89a32a6d70043b524eac3535ea984bc2a", pack.artifactSha256)
        assertEquals("2026.11.29", pack.version)
        assertTrue(pack.items.all { pack.metadataFor(it.id).verificationLevel == VerificationLevel.UNVERIFIED })
        assertTrue(pack.signerFingerprint.isNotBlank())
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
