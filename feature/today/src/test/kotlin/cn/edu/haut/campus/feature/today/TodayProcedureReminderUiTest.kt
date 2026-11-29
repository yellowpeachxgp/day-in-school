package cn.edu.haut.campus.feature.today

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import cn.edu.haut.campus.core.guide.FlowRunner
import cn.edu.haut.campus.core.guide.GuideTimelineSource
import cn.edu.haut.campus.core.guide.InMemoryGuideProgressStore
import cn.edu.haut.campus.core.guide.android.EmbeddedHautProcedurePack
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.timeline.DefaultTimelineService
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineFilter
import cn.edu.haut.campus.feature.today.preview.TodayPreviewFixtures
import cn.edu.haut.campus.feature.today.preview.TodayPreviewHarness
import cn.edu.haut.campus.feature.today.state.TodayScreenStatus
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TodayProcedureReminderUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun currentDayShowsUpdatesAndRemovesScheduledProcedure() {
        val now = TodayPreviewFixtures.fixedNow
        val start = now.withHour(9).toInstant()
        val pack = EmbeddedHautProcedurePack.load(RuntimeEnvironment.getApplication(), now.toLocalDate())
        val account = SchoolAccountScope(SchoolId("haut"), AccountId("test-account"), ProfileId("test-profile"))
        val store = InMemoryGuideProgressStore()
        val runner = FlowRunner(store)
        val itemId = "medical-expense-reimbursement"
        val stepId = "confirm-scope"
        val service = DefaultTimelineService(GuideTimelineSource(listOf(pack), store, now.zone))
        val events = service.observe(
            scope = account,
            window = TimeWindow(start.minus(Duration.ofDays(1)), start.plus(Duration.ofDays(2))),
            filter = TimelineFilter.ALL
        )
        val fixture = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT)
        compose.setContent {
            val reminders by events.collectAsState(initial = emptyList())
            TodayPreviewHarness(fixture.copy(timelineEvents = fixture.timelineEvents + reminders))
        }

        runBlocking {
            runner.start(account, pack, itemId)
            runner.scheduleStep(account, pack, itemId, stepId, start, Duration.ofMinutes(30))
        }
        waitForText("09:00–09:30")
        compose.onNodeWithText("办事提醒").assertIsDisplayed()
        compose.onNodeWithText("确认报销范围").assertIsDisplayed()

        runBlocking {
            runner.scheduleStep(account, pack, itemId, stepId, start.plus(Duration.ofHours(1)))
        }
        waitForText("10:00 · 转外门诊或急诊医疗费报销")
        compose.onNodeWithText("09:00–09:30", substring = true).assertDoesNotExist()

        runBlocking { runner.unscheduleStep(account, pack, itemId, stepId) }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("办事提醒").fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("确认报销范围").assertDoesNotExist()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
