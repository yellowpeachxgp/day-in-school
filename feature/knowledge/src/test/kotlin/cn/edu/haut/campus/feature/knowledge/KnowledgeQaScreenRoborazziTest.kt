package cn.edu.haut.campus.feature.knowledge

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.feature.knowledge.preview.KnowledgeQaPreviewFixtures
import cn.edu.haut.campus.feature.knowledge.preview.KnowledgeQaPreviewTheme
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.ui.KnowledgeQaScreen
import cn.edu.haut.campus.feature.knowledge.ui.QaAnswerBlock
import cn.edu.haut.campus.feature.knowledge.ui.QaPreviewBlock
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class KnowledgeQaScreenRoborazziTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyProfileOffersCourseMaterialImport() {
        val actions = mutableListOf<KnowledgeQaUiAction>()
        show {
            KnowledgeQaScreen(
                state = KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.EMPTY),
                onAction = { actions += it },
                onBack = {}
            )
        }
        val importButton = composeRule.onNodeWithText("导入课程资料")
        importButton.assertIsDisplayed().assertHasClickAction()
        composeRule.onRoot().captureRoboImage()
        importButton.performClick()
        assertEquals(listOf(KnowledgeQaUiAction.ImportClicked), actions)
    }

    @Test
    fun verifiedQuoteAndModelSupplement() {
        val answer = requireNotNull(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT).answer)
        show { QaAnswerBlock(answer) }

        composeRule.onNodeWithText("资料原文").assertIsDisplayed()
        composeRule.onNodeWithText("模型补充").assertIsDisplayed()
        val source = answer.evidence.single()
        composeRule.onNodeWithText("${source.id} · ${source.title} · ${source.locationLabel}").assertHasClickAction()
        composeRule.onRoot().captureRoboImage()
    }

    @Test
    fun opensLocalSource() {
        val answer = requireNotNull(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT).answer)
        show { QaAnswerBlock(answer) }

        val source = answer.evidence.single()
        composeRule.onNodeWithText("${source.id} · ${source.title} · ${source.locationLabel}").performClick()
        composeRule.onNodeWithText(source.title).assertIsDisplayed()
        composeRule.onNodeWithText(source.locationLabel).assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage()

        composeRule.onNodeWithText("关闭").performClick()
        composeRule.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun unverifiedAnswerHasNoSource() {
        val answer = requireNotNull(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.PARTIAL).answer)
        show { QaAnswerBlock(answer) }

        composeRule.onNodeWithText("模型补充").assertIsDisplayed()
        composeRule.onNodeWithText("资料原文").assertDoesNotExist()
        composeRule.onNodeWithText("部分内容的出处无法核实。").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage()
    }

    @Test
    fun previewShowsOutboundTextAndSingleConsent() {
        val state = KnowledgeQaPreviewFixtures.sendPreview
        show { QaPreviewBlock(requireNotNull(state.preview), state.previewEvidence, sending = false, onAction = {}) }

        composeRule.onNodeWithText("完整出站内容").assertIsDisplayed()
        composeRule.onNodeWithText("抽取待确认：不得当作事实原文").assertIsDisplayed()
        composeRule.onNodeWithText("同意并发送一次").assertHasClickAction()
        composeRule.onRoot().captureRoboImage()
    }

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent {
            KnowledgeQaPreviewTheme {
                Surface {
                    Box(Modifier.fillMaxWidth().padding(12.dp)) { content() }
                }
            }
        }
    }
}
