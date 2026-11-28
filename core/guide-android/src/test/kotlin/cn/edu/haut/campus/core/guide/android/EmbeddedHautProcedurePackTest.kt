package cn.edu.haut.campus.core.guide.android

import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        assertTrue(question.options.any { it.nextStepId == "emergency-no-referral" })
    }
}
