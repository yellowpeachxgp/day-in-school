package cn.edu.haut.campus.feature.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.feature.search.preview.DeletedHistoryStageNPreviewHarness
import cn.edu.haut.campus.feature.search.preview.EntityHistoryDrawerStageNPreviewHarness
import cn.edu.haut.campus.feature.search.preview.GlobalSearchPreviewFixtures
import cn.edu.haut.campus.feature.search.preview.GlobalSearchStageNPreviewHarness
import cn.edu.haut.campus.feature.search.preview.SearchMaterialPreviewFixtures
import cn.edu.haut.campus.feature.search.preview.SearchMaterialStageNPreviewHarness
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.RevertConfirmation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 阶段 N 全局搜索无障碍与语义测试：覆盖 >=48dp 热区、200% 字号、变更历史撤销语义、10 态及资料详情页。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w393dp-h851dp-xhdpi")
class GlobalSearchSemanticsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun topBarButtonsAndHitActionsMeetMinimum48dpTouchTargets() {
        val state = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT).copy(
            canBrowseDeleted = true,
        )
        compose.setContent {
            GlobalSearchStageNPreviewHarness(state = state, fontScale = 1f, reduceMotion = true)
        }
        compose.waitForIdle()

        compose.onNodeWithTag("search-back-button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("search-deleted-history-button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        val courseHit = GlobalSearchPreviewFixtures.courseHit
        compose.onNode(hasScrollToIndexAction()).performScrollToKey(courseHit.key)
        compose.onNodeWithText(courseHit.destination.label)
            .assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("查看 ${courseHit.title} 的变更历史")
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun entityHistoryDrawerRevertActionHas48dpTargetAndDispatchesRevert() {
        val actions = mutableListOf<GlobalSearchUiAction>()
        compose.setContent {
            EntityHistoryDrawerStageNPreviewHarness(
                drawer = GlobalSearchPreviewFixtures.historyDrawer,
                fontScale = 2.0f,
                reduceMotion = true,
                onAction = { actions += it },
            )
        }
        compose.waitForIdle()

        val revertButton = compose.onNodeWithTag("search-history-revert-42")
        revertButton.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(listOf(GlobalSearchUiAction.RevertRequested(42L, 0L)), actions)
    }

    @Test
    fun revertConfirmationDialogDispatchesConfirmAt200PercentScale() {
        val confirmation = RevertConfirmation(changeId = 42L, drawerGeneration = 1L)
        val state = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT).copy(
            history = GlobalSearchPreviewFixtures.historyDrawer.copy(
                generation = 1L,
                pendingRevert = confirmation,
            ),
        )
        val actions = mutableListOf<GlobalSearchUiAction>()
        compose.setContent {
            GlobalSearchStageNPreviewHarness(
                state = state,
                fontScale = 2.0f,
                reduceMotion = true,
                onAction = { actions += it },
            )
        }
        compose.waitForIdle()

        compose.onNodeWithTag("search-revert-confirm")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(listOf(GlobalSearchUiAction.RevertConfirmed(confirmation)), actions)
    }

    @Test
    fun deletedHistoryItemsMeet48dpTargetAndDispatchClick() {
        val actions = mutableListOf<GlobalSearchUiAction>()
        val firstDeleted = GlobalSearchPreviewFixtures.deletedHistoryState.entries.first()
        compose.setContent {
            DeletedHistoryStageNPreviewHarness(
                history = GlobalSearchPreviewFixtures.deletedHistoryState,
                fontScale = 2.0f,
                reduceMotion = true,
                onAction = { actions += it },
            )
        }
        compose.waitForIdle()

        compose.onNodeWithTag("search-deleted-entry-${firstDeleted.key}")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(listOf(GlobalSearchUiAction.DeletedHistoryClicked(firstDeleted.ref)), actions)
    }

    @Test
    fun allElevenGlobalSearchStatesRenderDedicatedCampusStateViews() {
        var current by mutableStateOf(GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.LOADING))
        compose.setContent {
            GlobalSearchStageNPreviewHarness(state = current, reduceMotion = true)
        }

        val expectedTags = mapOf(
            GlobalSearchStatus.LOADING to "campus_state_loading",
            GlobalSearchStatus.EMPTY to "campus_state_empty",
            GlobalSearchStatus.PARTIAL to "campus_state_partial",
            GlobalSearchStatus.STALE to "campus_state_stale",
            GlobalSearchStatus.ERROR_RETRYABLE to "campus_state_error",
            GlobalSearchStatus.ERROR_TERMINAL to "campus_state_error",
            GlobalSearchStatus.NEEDS_PERMISSION to "campus_state_needs_permission",
            GlobalSearchStatus.NEEDS_LOGIN to "campus_state_needs_login",
            GlobalSearchStatus.OFFLINE to "campus_state_offline",
            GlobalSearchStatus.UNSUPPORTED to "campus_state_unsupported",
        )

        expectedTags.forEach { (status, expectedTag) ->
            compose.runOnUiThread { current = GlobalSearchPreviewFixtures.stateFor(status) }
            compose.waitForIdle()
            val list = compose.onNode(hasScrollToIndexAction())
            val stateKey = when (status) {
                GlobalSearchStatus.LOADING -> "state-loading"
                GlobalSearchStatus.EMPTY -> "state-empty"
                GlobalSearchStatus.PARTIAL -> "state-banner-partial"
                GlobalSearchStatus.STALE -> "state-banner-stale"
                GlobalSearchStatus.ERROR_RETRYABLE -> "state-error-retryable"
                GlobalSearchStatus.ERROR_TERMINAL -> "state-error-terminal"
                GlobalSearchStatus.NEEDS_PERMISSION -> "state-needs-permission"
                GlobalSearchStatus.NEEDS_LOGIN -> "state-needs-login"
                GlobalSearchStatus.OFFLINE -> "state-banner-offline"
                GlobalSearchStatus.UNSUPPORTED -> "state-unsupported"
                GlobalSearchStatus.CONTENT -> "result-count"
            }
            list.performScrollToKey(stateKey)
            assertTrue(
                "状态 $status 应渲染统一组件 tag=$expectedTag",
                compose.onAllNodesWithTag(expectedTag).fetchSemanticsNodes().isNotEmpty(),
            )
        }
    }

    @Test
    fun searchMaterialScreenSupportsStaticLoadingAndAllStageNStates() {
        var currentKey by mutableStateOf("loading")
        compose.setContent {
            SearchMaterialStageNPreviewHarness(
                preview = SearchMaterialPreviewFixtures.sampleMaterialPreview,
                viewState = SearchMaterialPreviewFixtures.stageNViewStates.getValue(currentKey),
                reduceMotion = true,
            )
        }
        compose.waitForIdle()

        compose.onNodeWithTag("search-material-back-button")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        assertTrue(
            "ReducedMotion 下的 Loading 态必须走静态进度而非无限循环动画",
            compose.onAllNodesWithTag("campus_state_loading_reduced_motion").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "ReducedMotion 下不应渲染无限旋转加载指示器",
            compose.onAllNodesWithTag("campus_state_loading_indeterminate").fetchSemanticsNodes().isEmpty(),
        )

        compose.runOnUiThread { currentKey = "content" }
        compose.waitForIdle()
        assertTrue(
            compose.onAllNodesWithText(SearchMaterialPreviewFixtures.sampleMaterialPreview.material.title)
                .fetchSemanticsNodes().isNotEmpty(),
        )

        compose.runOnUiThread { currentKey = "unsupported" }
        compose.waitForIdle()
        assertTrue(
            compose.onAllNodesWithTag("campus_state_unsupported").fetchSemanticsNodes().isNotEmpty(),
        )
    }

    @Test
    fun resultCountHeaderUsesStaticLoadingIndicatorUnderReducedMotion() {
        val searchingState = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT).copy(
            searching = true,
        )
        compose.setContent {
            GlobalSearchStageNPreviewHarness(
                state = searchingState,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()

        compose.onNode(hasScrollToIndexAction()).performScrollToKey("result-count")
        assertTrue(
            "ReducedMotion 下行内搜索指示器应走静态进度避免挂死",
            compose.onAllNodesWithTag("search-inline-loading-reduced-motion").fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            compose.onAllNodesWithTag("search-inline-loading-indeterminate").fetchSemanticsNodes().isEmpty(),
        )
    }
}
