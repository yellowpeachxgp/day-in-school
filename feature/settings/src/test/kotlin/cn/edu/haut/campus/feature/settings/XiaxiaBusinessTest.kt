package cn.edu.haut.campus.feature.settings

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSampleTheme
import cn.edu.haut.campus.core.model.*
import cn.edu.haut.campus.feature.settings.focus.preview.StudyFocusPreviewFixtures
import cn.edu.haut.campus.feature.settings.focus.state.StudyFocusUiAction
import cn.edu.haut.campus.feature.settings.focus.ui.StudyFocusScreenContent
import cn.edu.haut.campus.feature.settings.root.ui.StudioSample
import cn.edu.haut.campus.feature.settings.moments.preview.CampusMomentsPreviewFixtures
import cn.edu.haut.campus.feature.settings.moments.ui.MomentsPostCard
import cn.edu.haut.campus.feature.settings.moments.ui.MomentsTextbookCard
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class XiaxiaBusinessTest {
    @get:Rule val compose = createComposeRule()

    @Test fun focusEditsOnlyDraftAndStopsAtTheDomainLimits() {
        var state by mutableStateOf(StudyFocusPreviewFixtures.richContent)
        val actions = mutableListOf<StudyFocusUiAction>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.COUNT to "38-count-drag"))) {
                    StudyFocusScreenContent(state, {}) { action ->
                        actions.add(action)
                        if (action is StudyFocusUiAction.UpdateCustomMinutesInput) {
                            state = state.copy(customMinutesInput = action.value)
                        }
                    }
                }
            }
        }
        val handle = compose.onNodeWithTag("xiaxia_count")
        handle.performScrollTo().performTouchInput { swipe(center, percentOffset(.96f,.5f), 240) }
        compose.onNode(hasSetTextAction()).assertTextContains("26")
        compose.runOnIdle { state = state.copy(customMinutesInput = "180") }
        compose.onNodeWithTag("xiaxia_plus").assertIsNotEnabled()
        compose.runOnIdle { state = state.copy(customMinutesInput = "1") }
        compose.onNodeWithTag("xiaxia_minus").assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(listOf(StudyFocusUiAction.UpdateCustomMinutesInput("26")), actions)
            state = state.copy(customMinutesInput = "")
        }
        handle.assertDoesNotExist()
    }

    @Test fun realClocksFollowSessionAcrossMinuteBoundaryWithoutStartingAnotherSession() {
        val running = StudyFocusPreviewFixtures.richRunning
        var state by mutableStateOf(running)
        var id by mutableStateOf("31-clock-bounce")
        val actions = mutableListOf<StudyFocusUiAction>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.CLOCK to id))) {
                    StudyFocusScreenContent(state, {}) { actions.add(it) }
                }
            }
        }
        for (clock in XiaxiaCatalog.all.filter { it.issue == 31 }) {
            compose.runOnIdle { id = clock.id; state = running }
            compose.onNodeWithText("18:00").assertIsDisplayed()
            compose.runOnIdle { state = running.copy(nowMs = running.nowMs + 1000L) }
            compose.onNodeWithText("17:59").assertIsDisplayed()
            compose.mainClock.advanceTimeBy(1100)
            compose.onNodeWithText("17:59").assertIsDisplayed()
        }
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
    }

    @Test fun studioClockCanPauseAndReducedMotionRequiresAnExplicitStep() {
        var reduced by mutableStateOf(false)
        compose.setContent {
            CampusPreviewHarness(reduceMotion = reduced) {
                StudioSample(XiaxiaMix(kit = MotionKit.MACHINE), MotionSlot.CLOCK)
            }
        }
        compose.mainClock.autoAdvance = false
        val play = compose.onNodeWithTag("xiaxia_clock_play")
        play.performClick()
        compose.mainClock.advanceTimeBy(1250)
        compose.onNodeWithText("24:59").assertExists()
        play.performClick()
        compose.mainClock.advanceTimeBy(2100)
        compose.onNodeWithText("24:59").assertExists()
        play.performClick()
        compose.mainClock.advanceTimeBy(250)
        compose.onNodeWithText("暂停").assertExists()
        compose.mainClock.autoAdvance = true
        compose.runOnIdle { reduced = true }
        compose.waitForIdle()
        compose.onNodeWithText("时钟 · 机械腕表 · 已减少动态效果").assertExists()
        play.assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithText("24:59").assertExists()
        compose.onNodeWithTag("xiaxia_clock_step").performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.onNodeWithText("24:58").assertExists()
    }

    @Test fun longHoldRepeatsOnlyInsideTheStudio() {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = false) {
                StudioSample(XiaxiaMix(overrides = mapOf(MotionSlot.LIKE to "35-like-hold")), MotionSlot.LIKE)
            }
        }
        val button = compose.onNodeWithTag("xiaxia_like")
        compose.mainClock.autoAdvance = false
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1350)
        button.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(400)
        val label = button.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text].last().text
        assertTrue(label, label.substringAfterLast(' ').toInt() > 202)
        compose.mainClock.advanceTimeBy(1600)
        button.assertTextContains(label)
        compose.onNodeWithTag("xiaxia_favorite").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("已收藏", substring = true).assertExists()
    }

    @Test fun everyReactionKeepsOneRealActionAndCancelIsSilent() {
        val post = CampusMomentsPreviewFixtures.sampleDetailPost
        val book = CampusMomentsPreviewFixtures.sampleBooks.first()
        var id by mutableStateOf("35-like-jelly")
        var books by mutableStateOf(false)
        var likes by mutableIntStateOf(0)
        var favorites by mutableIntStateOf(0)
        var bookFavorites by mutableIntStateOf(0)
        compose.setContent {
            CampusPreviewHarness(reduceMotion = false) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.LIKE to id))) {
                    if (books) {
                        MomentsTextbookCard(book, bookFavorites%2 == 1, false, { bookFavorites++ }, {}, {}, {})
                    } else {
                        MomentsPostCard(post.copy(likesCount = likes), 0, favorites%2 == 1, false,
                            {}, { likes++ }, { favorites++ }, {})
                    }
                }
            }
        }
        val like = compose.onNodeWithTag("moments_post_like_${post.id}")
        val star = compose.onNodeWithTag("moments_post_favorite_${post.id}")
        val bookStar = compose.onNodeWithTag("moments_book_favorite_${book.id}")
        for ((i, effect) in XiaxiaCatalog.all.filter { it.issue == 35 }.withIndex()) {
            compose.runOnIdle { id = effect.id; books = false }
            like.performTouchInput { down(center); cancel() }
            star.performTouchInput { down(center); cancel() }
            compose.runOnIdle { assertEquals(i, likes); assertEquals(i, favorites) }
            for (button in listOf(like, star)) {
                button.performTouchInput { down(center) }
                compose.mainClock.advanceTimeBy(1500)
                button.performTouchInput { up() }
            }
            compose.runOnIdle {
                assertEquals(effect.id, i+1, likes)
                assertEquals(effect.id, i+1, favorites)
                books = true
            }
            bookStar.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(1500)
            compose.runOnIdle { assertEquals(i, bookFavorites) }
            bookStar.performTouchInput { up() }
            compose.runOnIdle { assertEquals(effect.id, i+1, bookFavorites) }
        }
    }

    @Test fun lightInteractiveSamples() = captureSamples(false, MotionKit.SPRING, "38-count-drag")
    @Test fun darkInteractiveSamples() = captureSamples(true, MotionKit.SPACE, "38-count-glass")

    private fun captureSamples(dark: Boolean, kit: MotionKit, counter: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CampusPreviewHarness(darkTheme = dark, reduceMotion = true) {
                val mix = XiaxiaMix(if (dark) XiaxiaSkin.CYBER else XiaxiaSkin.ICE, kit,
                    mapOf(MotionSlot.COUNT to counter))
                Column(Modifier.padding(16.dp)) {
                    StudioSample(mix, MotionSlot.CLOCK)
                    StudioSample(mix, MotionSlot.COUNT)
                    StudioSample(mix, MotionSlot.LIKE)
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().captureRoboImage()
    }
}
