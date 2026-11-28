package cn.edu.haut.campus.core.guide.android

import android.content.Context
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
class EmbeddedHautOpportunityPackTest {

    @Test
    fun embeddedHautOpportunityPackPassesExactByteSignatureAndSchemaVerification() {
        val context = RuntimeEnvironment.getApplication<Context>()

        val pack = EmbeddedHautOpportunityPack.load(context, LocalDate.parse("2026-11-28"))

        assertEquals("haut.opportunities", pack.packId)
        assertEquals(DisDatapackKind.OPPORTUNITY_CATALOG, pack.kind)
        assertTrue(pack.items.size >= 10)
        assertTrue(pack.items.all { pack.metadataFor(it.id).verificationLevel == VerificationLevel.UNVERIFIED })
        assertTrue(pack.signerFingerprint.isNotBlank())
    }
}
