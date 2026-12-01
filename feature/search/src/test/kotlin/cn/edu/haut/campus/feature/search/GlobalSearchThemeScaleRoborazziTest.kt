package cn.edu.haut.campus.feature.search

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.feature.search.preview.DeletedHistoryStageNPreviewHarness
import cn.edu.haut.campus.feature.search.preview.EntityHistoryDrawerStageNPreviewHarness
import cn.edu.haut.campus.feature.search.preview.GlobalSearchPreviewFixtures
import cn.edu.haut.campus.feature.search.preview.GlobalSearchStageNPreviewHarness
import cn.edu.haut.campus.feature.search.preview.SearchMaterialPreviewFixtures
import cn.edu.haut.campus.feature.search.preview.SearchMaterialStageNPreviewHarness
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 阶段 N 增量 Roborazzi 基线：覆盖全局搜索、变更历史抽屉、最近删除与资料详情的深色及 200% 大字号。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class GlobalSearchThemeScaleRoborazziTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun contentDarkGolden() {
        compose.setContent {
            GlobalSearchStageNPreviewHarness(
                state = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT),
                darkTheme = true,
                fontScale = 1f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun contentFont200Golden() {
        compose.setContent {
            GlobalSearchStageNPreviewHarness(
                state = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.CONTENT),
                darkTheme = false,
                fontScale = 2.0f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun emptyDarkGolden() {
        compose.setContent {
            GlobalSearchStageNPreviewHarness(
                state = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.EMPTY),
                darkTheme = true,
                fontScale = 1f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun emptyFont200Golden() {
        compose.setContent {
            GlobalSearchStageNPreviewHarness(
                state = GlobalSearchPreviewFixtures.stateFor(GlobalSearchStatus.EMPTY),
                darkTheme = false,
                fontScale = 2.0f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun historyDrawerDarkGolden() {
        compose.setContent {
            EntityHistoryDrawerStageNPreviewHarness(
                drawer = GlobalSearchPreviewFixtures.historyDrawer,
                darkTheme = true,
                fontScale = 1f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun historyDrawerFont200Golden() {
        compose.setContent {
            EntityHistoryDrawerStageNPreviewHarness(
                drawer = GlobalSearchPreviewFixtures.historyDrawer,
                darkTheme = false,
                fontScale = 2.0f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun deletedHistoryDarkGolden() {
        compose.setContent {
            DeletedHistoryStageNPreviewHarness(
                history = GlobalSearchPreviewFixtures.deletedHistoryState,
                darkTheme = true,
                fontScale = 1f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun searchMaterialContentDarkGolden() {
        compose.setContent {
            SearchMaterialStageNPreviewHarness(
                preview = SearchMaterialPreviewFixtures.sampleMaterialPreview,
                viewState = SearchMaterialPreviewFixtures.stageNViewStates.getValue("content"),
                darkTheme = true,
                fontScale = 1f,
                reduceMotion = true,
            )
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage()
    }
}
