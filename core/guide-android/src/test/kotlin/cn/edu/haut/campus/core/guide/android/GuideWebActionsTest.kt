package cn.edu.haut.campus.core.guide.android

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class GuideWebActionsTest {
    @Test
    fun signedCatalogLinksDispatchOriginalAddressAndCopyWithoutOpeningAgain() {
        val app = RuntimeEnvironment.getApplication()
        val date = LocalDate.of(2026, 12, 16)
        val procedures = EmbeddedHautProcedurePack.load(app, date)
        val opportunities = EmbeddedHautOpportunityPack.load(app, date)
        val items = opportunities.items.filterIsInstance<DisDatapackItem.OpportunityCatalog>()
        assertEquals(12, items.size)
        assertTrue(items.all { it.deadlineAt == null })
        val application = requireNotNull(items.single { it.applicationUrl != null }.applicationUrl)
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val links = listOf(procedures, opportunities).flatMap { pack ->
            pack.items.flatMap { item ->
                val record = pack.metadataFor(item.id)
                assertTrue(record.sources.isNotEmpty())
                assertTrue(record.verifiedAt <= record.reviewBy)
                record.sources.map { it.url }
            }
        } + application
        links.forEach { url ->
            assertTrue(GuideWebActions.open(app, url))
            val request = requireNotNull(shadowOf(app).nextStartedActivity)
            assertEquals(Intent.ACTION_VIEW, request.action)
            assertEquals(url, request.dataString)
            assertTrue(GuideWebActions.copy(app, "网址", url))
            assertEquals(url, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
            assertNull(shadowOf(app).nextStartedActivity)
        }
    }

    @Test
    fun rejectsNonWebMissingHostAndAmbiguousAuthority() {
        val app = RuntimeEnvironment.getApplication()
        listOf("javascript:alert(1)", "file:///test", "https:///empty", "https://example.com" + "@other.example", "https://a.example\\@b.example")
            .forEach { assertFalse(GuideWebActions.open(app, it)) }
        assertNull(shadowOf(app).nextStartedActivity)
    }
}
