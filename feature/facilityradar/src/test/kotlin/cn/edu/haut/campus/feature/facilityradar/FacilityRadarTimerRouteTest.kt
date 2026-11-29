package cn.edu.haut.campus.feature.facilityradar

import android.Manifest
import android.app.AlarmManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.semantics.SemanticsActions
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunityHttpRequest
import cn.edu.haut.campus.core.community.CommunityHttpResponse
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.community.CommunityTransport
import cn.edu.haut.campus.core.facility.FacilityCatalogProjector
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityTimerStatus
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FacilityRadarTimerRouteTest {
    @get:Rule val compose = createComposeRule()

    private val app get() = RuntimeEnvironment.getApplication()
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("facility-route-test"), ProfileId("facility-route"), CampusId("lianhuajie"))
    private val owner = AccountBackgroundScope(scope.profileId.value, 3L)
    private val clock = FacilityFixtureClock(Instant.parse("2026-11-30T01:00:00Z"))
    private val stores get() = FacilityLocalStores.fileBacked(app.filesDir, owner.profileId)

    @Test
    fun routeSavesEditsAndCompletesARealLocalAlarmWithoutCloudLogin() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        showRoute()
        click("手动计时")
        setMinutesAndSave("3")
        waitForText("已设置手动计时")
        assertEquals(3, runBlocking { stores.timers.read() }.single().durationMinutes)
        val first = alarms().single()
        assertEquals(clock.millis() + 180_000L, first.dueAt)

        click("修改")
        setMinutesAndSave("8")
        waitForText("计时已从现在重新开始")
        assertEquals(clock.millis() + 480_000L, alarms().single().dueAt)
        assertEquals(first.timerId, alarms().single().timerId)
        assertNotEquals(first.dueAt, alarms().single().dueAt)

        click("完成")
        waitForText("计时已完成")
        assertEquals(FacilityTimerStatus.COMPLETED, runBlocking { stores.timers.read() }.single().status)
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun routeKeepsTimerWhenPermissionIsDeniedAndOpensNotificationSettings() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        var settingsOpened = false
        showRoute { settingsOpened = true }
        click("手动计时")
        compose.onNodeWithText("保存计时").performClick()
        waitForText("通知未开启，计时仍保存在本机。")
        click("通知设置")
        compose.runOnIdle { assertTrue(settingsOpened) }
        assertEquals(FacilityTimerStatus.ACTIVE, runBlocking { stores.timers.read() }.single().status)
        assertTrue(alarms().isEmpty())
    }

    private fun setMinutesAndSave(value: String) {
        val field = compose.onNodeWithTag("facility-timer-minutes")
        field.performTextReplacement(value)
        field.assertTextContains(value)
        compose.onNodeWithText("保存计时").assertIsEnabled().performClick()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(10_000L) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(text: String) {
        waitForText(text)
        compose.onNodeWithText(text).assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick) { it() }
    }

    private fun showRoute(onOpenSettings: () -> Unit = {}) {
        val reminders = FacilityTimerReminders(app, clock)
        val repositoryFactory: suspend () -> FacilityRadarRepository = {
            val entry = FacilityCatalogProjector().project(LegacyCampusGraphMigration.migrateHautLegacySnapshot()).first()
                .copy(name = "合成设施", typeLabel = "洗衣机")
            CommunityFacilityRadarRepository(
                client = CommunityClient(
                    baseUrl = "https://cloud.example.test",
                    scope = scope,
                    sessionSnapshotProvider = { CommunitySessionSnapshot(null, null) },
                    featureGate = CommunityFeatureGate.ENABLED,
                    transport = object : CommunityTransport {
                        override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse =
                            error("未登录的本地计时不得调用网络")
                    },
                ),
                catalog = listOf(entry),
                localStores = stores,
                scope = scope,
                zone = ZoneOffset.UTC,
                timerSync = { edit -> reminders.sync(owner, edit) },
            )
        }
        compose.setContent {
            MaterialTheme {
                FacilityRadarRoute(
                    sessionKey = facilityRadarSessionKey(owner.profileId, owner.epoch),
                    repositoryFactory = repositoryFactory,
                    onBack = {},
                    onNavigateToCloudLogin = {},
                    onOpenNotificationSettings = onOpenSettings,
                    clock = clock,
                )
            }
        }
    }

    private fun alarms(): List<FacilityTimerAlarm> {
        val service = checkNotNull(app.getSystemService(AlarmManager::class.java))
        return shadowOf(service).scheduledAlarms.mapNotNull { FacilityTimerAlarm.read(shadowOf(it.operation).savedIntent) }
    }
}
