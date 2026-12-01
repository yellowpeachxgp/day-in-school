package cn.edu.haut.campus

import android.app.Application
import android.content.ComponentName
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h851dp-xhdpi")
class XPeachBottomDockTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun bottomDockExposesTabSemanticsAndHandlesSemanticClick() {
        var currentTab by mutableStateOf(PrimaryBottomTab.TODAY)
        val selectedEvents = mutableListOf<PrimaryBottomTab>()
        launchDock(
            currentTab = { currentTab },
            onSelectTab = { tab ->
                selectedEvents += tab
                currentTab = tab
            }
        ).use {
            compose.onNode(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup) and
                    hasAnyChild(hasTestTag(PrimaryBottomTab.TODAY.dockTestTag))
            ).assertExists()

            PrimaryBottomTab.entries.forEach { tab ->
                val node = compose.onNodeWithTag(tab.dockTestTag)
                node.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                    .assert(hasClickAction())
                    .assert(hasText(tab.label))
                assertNull(node.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
                if (tab == PrimaryBottomTab.TODAY) {
                    node.assertIsSelected()
                } else {
                    node.assertIsNotSelected()
                }
            }

            compose.onNodeWithTag(PrimaryBottomTab.TIMETABLE.dockTestTag)
                .performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertEquals(listOf(PrimaryBottomTab.TIMETABLE), selectedEvents)
            assertEquals(1, selectedEvents.size)
            assertEquals(PrimaryBottomTab.TIMETABLE, currentTab)
            compose.onNodeWithTag(PrimaryBottomTab.TIMETABLE.dockTestTag).assertIsSelected()
            compose.onNodeWithTag(PrimaryBottomTab.TODAY.dockTestTag).assertIsNotSelected()

            compose.onNodeWithTag(PrimaryBottomTab.GRADES.dockTestTag)
                .performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertEquals(listOf(PrimaryBottomTab.TIMETABLE, PrimaryBottomTab.GRADES), selectedEvents)
            assertEquals(2, selectedEvents.size)
            assertEquals(PrimaryBottomTab.GRADES, currentTab)
            compose.onNodeWithTag(PrimaryBottomTab.GRADES.dockTestTag).assertIsSelected()
            compose.onNodeWithTag(PrimaryBottomTab.TIMETABLE.dockTestTag).assertIsNotSelected()
        }
    }

    @Test
    fun bottomDockPreservesTouchTapAndPanScrubbing() {
        var currentTab by mutableStateOf(PrimaryBottomTab.TODAY)
        val selectedEvents = mutableListOf<PrimaryBottomTab>()
        launchDock(
            currentTab = { currentTab },
            onSelectTab = { tab ->
                selectedEvents += tab
                currentTab = tab
            }
        ).use {
            compose.onNodeWithTag(PrimaryBottomTab.TIMETABLE.dockTestTag)
                .performTouchInput { click() }
            compose.waitForIdle()
            assertEquals(listOf(PrimaryBottomTab.TIMETABLE), selectedEvents)
            assertEquals(1, selectedEvents.size)
            assertEquals(PrimaryBottomTab.TIMETABLE, currentTab)
            compose.onNodeWithTag(PrimaryBottomTab.TIMETABLE.dockTestTag).assertIsSelected()

            selectedEvents.clear()
            compose.onNodeWithTag(PrimaryBottomTab.GRADES.dockTestTag)
                .performTouchInput {
                    down(center)
                    cancel()
                }
            compose.waitForIdle()
            assertEquals(emptyList<PrimaryBottomTab>(), selectedEvents)
            assertEquals(PrimaryBottomTab.TIMETABLE, currentTab)

            compose.onNodeWithTag(PrimaryBottomTab.TODAY.dockTestTag)
                .performTouchInput {
                    swipeRight(startX = centerX, endX = centerX + width * 3f, durationMillis = 120)
                }
            compose.waitForIdle()
            assertEquals(PrimaryBottomTab.CAMPUS, currentTab)
            compose.onNodeWithTag(PrimaryBottomTab.CAMPUS.dockTestTag).assertIsSelected()
        }
    }

    private fun launchDock(
        currentTab: () -> PrimaryBottomTab,
        onSelectTab: (PrimaryBottomTab) -> Unit
    ): ActivityScenario<ComposeSemanticsHarnessActivity> {
        val appContext: Application = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(appContext.packageManager).addActivityIfNotPresent(
            ComponentName(appContext, ComposeSemanticsHarnessActivity::class.java)
        )
        return ActivityScenario.launch(ComposeSemanticsHarnessActivity::class.java).also { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    HautCampusTheme {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            XPeachBottomDock(
                                currentTab = currentTab(),
                                onSelectTab = onSelectTab
                            )
                        }
                    }
                }
            }
            compose.waitForIdle()
        }
    }
}
