package cn.edu.haut.campus.core.automation.android

import android.content.Intent
import cn.edu.haut.campus.core.automation.AutomationKeys
import cn.edu.haut.campus.core.automation.AutomationRunLink
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.focus.FocusNotificationFactory
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class AutomationNotificationClicksTest {
    private val account = AccountBackgroundScope("profile-a", 7L)
    private val now = Instant.parse("2026-03-02T00:00:00Z")
    private val target = AutomationRunLink(
        AutomationKeys.sha256Hex("rule"), AutomationKeys.runId("rule", "first"), now.plusSeconds(60)
    )

    private fun launch(action: String = "action-a") =
        AutomationNotificationClicks.launch(RuntimeEnvironment.getApplication(), account, target, action)

    @Test
    fun coldCopyAndWarmIntentUseHostRouteAndConsumeOnlyOnce() {
        val original = launch()
        assertNotEquals(original.data, launch("action-b").data)
        for (intent in listOf(Intent(original), original)) {
            assertEquals(account, AccountBackgroundScope.read(intent))
            assertEquals("automation", intent.getStringExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE))
            intent.data = null
            assertEquals(target, AutomationNotificationClicks.take(intent, account, now))
            assertNull(AutomationNotificationClicks.take(intent, account, now))
        }
    }

    @Test
    fun staleEpochForeignProfileExpiredOrUntrustedAddressCannotOpenDetail() {
        assertNull(AutomationNotificationClicks.take(launch(), account.copy(epoch = 8), now))
        assertNull(AutomationNotificationClicks.take(launch(), account.copy(profileId = "profile-b"), now))
        assertNull(AutomationNotificationClicks.take(launch(), account, target.expiresAt))
        val unexpected = launch().putExtra(AutomationNotificationPoster.EXTRA_AUTOMATION_DEEPLINK, "other/page")
        assertNull(AutomationNotificationClicks.take(unexpected, account, now))
        assertNull(AutomationNotificationClicks.take(launch().apply {
            removeExtra(AccountBackgroundScope.EXTRA_EPOCH)
        }, account, now))
    }
}
