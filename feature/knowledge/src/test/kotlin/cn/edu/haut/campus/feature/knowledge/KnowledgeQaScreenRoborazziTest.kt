package cn.edu.haut.campus.feature.knowledge

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.knowledge.preview.KnowledgeQaPreviewFixtures
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.ui.ExtractionReviewDialog
import cn.edu.haut.campus.feature.knowledge.ui.KnowledgeQaScreen
import cn.edu.haut.campus.feature.knowledge.ui.QaAnswerBlock
import cn.edu.haut.campus.feature.knowledge.ui.QaPreviewBlock
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.ByteArrayOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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
    fun productionAnswerActionPassesTheOriginalAnchorInsteadOfParsingTheLabel() {
        val answer = requireNotNull(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT).answer)
        val source = answer.evidence.single().copy(pageIndex = 2, lineIndex = 9, revision = 4L)
        var opened: cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaEvidenceUi? = null
        show { QaAnswerBlock(answer.copy(evidence = listOf(source))) { opened = it } }
        composeRule.onNodeWithText("${source.id} · ${source.title} · ${source.locationLabel}").performClick()
        assertEquals(source, opened)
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
        val preview = requireNotNull(state.preview)
        val actions = mutableListOf<KnowledgeQaUiAction>()
        show { QaPreviewBlock(preview, state.previewEvidence, sending = false, onAction = { actions += it }) }

        composeRule.onNodeWithText("完整出站内容").assertIsDisplayed()
        composeRule.onNodeWithText("抽取待确认：不得当作事实原文").assertDoesNotExist()
        val send = composeRule.onNodeWithText("同意并发送一次")
        send.assertHasClickAction()
        composeRule.onRoot().captureRoboImage()
        send.performClick()
        assertEquals(listOf(KnowledgeQaUiAction.SendWithConsentClicked(preview.id)), actions)
    }

    @Test
    fun showsPendingMaterialsForCurrentProfileAndCourse() {
        val state = KnowledgeQaPreviewFixtures.pendingExtractions
        val actions = mutableListOf<KnowledgeQaUiAction>()
        show { KnowledgeQaScreen(state, onAction = { actions += it }, onBack = {}, profileLabel = "个人学习身份") }

        composeRule.onNodeWithText("待确认的资料原文").assertIsDisplayed()
        composeRule.onNodeWithText("个人学习身份", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("线性代数板书照片").assertIsDisplayed()
        composeRule.onNodeWithText("进程同步课件").assertDoesNotExist()
        composeRule.onRoot().captureRoboImage()
        composeRule.onNodeWithText("核对原件").performClick()
        assertEquals(listOf(KnowledgeQaUiAction.OpenExtractionReview("mat-fixture-photo")), actions)
    }

    @Test
    fun displaysLocalOriginalAndRequiresExplicitExtractionConfirmation() {
        val ready = KnowledgeQaPreviewFixtures.extractionReview
        val review = mutableStateOf(ready.copy(originalReady = false))
        val original = mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        val actions = mutableListOf<KnowledgeQaUiAction>()
        show {
            ExtractionReviewDialog(
                review = review.value,
                original = original.value,
                loadingOriginal = false,
                onAction = { actions += it }
            )
        }
        val confirm = composeRule.onNodeWithText("确认并加入检索")
        confirm.assertIsNotEnabled()
        composeRule.onNodeWithText("无法显示本机原件", substring = true).assertIsDisplayed()

        val bitmap = Bitmap.createBitmap(640, 280, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(250, 247, 232))
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 61, 81)
            textSize = 33f
        }
        canvas.drawText("线性代数课堂板书", 40f, 85f, ink)
        canvas.drawText("初等变换不改变矩阵的秩。", 40f, 170f, ink)
        val bytes = ByteArrayOutputStream().apply { bitmap.compress(Bitmap.CompressFormat.PNG, 100, this) }.toByteArray()
        bitmap.recycle()
        original.value = renderCourseMaterialOriginalPage(RuntimeEnvironment.getApplication(), bytes, false, 0).asImageBitmap()
        review.value = ready
        composeRule.waitForIdle()

        composeRule.onNodeWithText("核对进度 0/1 页").assertIsDisplayed()
        composeRule.onNodeWithText("抽取文本").assertIsDisplayed()
        confirm.assertIsNotEnabled()
        composeRule.onNode(isDialog()).captureRoboImage()
        composeRule.onNodeWithText("本页已核对").performClick()
        review.value = ready.copy(checkedPageCount = 1)
        confirm.assertIsEnabled()
        confirm.performClick()
        assertEquals(
            listOf(
                KnowledgeQaUiAction.AcknowledgeReviewPage(ready.id, 0),
                KnowledgeQaUiAction.ConfirmExtraction(ready.id)
            ),
            actions
        )
    }

    @Test
    fun scanOnlyPageShowsItsOriginalAndTheAbsenceOfIndexableText() {
        val first = KnowledgeQaPreviewFixtures.extractionReview
        val second = first.copy(
            material = first.material.copy(title = "合成 PDF 讲义", pdf = true),
            pageCount = 2,
            position = 1,
            checkedPageCount = 1
        )
        val bytes = mixedCoursePdf()
        val original = try {
            renderCourseMaterialOriginalPage(RuntimeEnvironment.getApplication(), bytes, true, 1).asImageBitmap()
        } finally {
            bytes.fill(0)
        }
        show { ExtractionReviewDialog(second, original, false, onAction = {}) }

        composeRule.onNodeWithText("核对进度 1/2 页").assertIsDisplayed()
        composeRule.onNodeWithText("原件第 2 页").assertIsDisplayed()
        composeRule.onNodeWithText("本页未提取到可索引文字。").assertIsDisplayed()
        composeRule.onNodeWithText("确认并加入检索").assertIsNotEnabled()
        composeRule.onNode(isDialog()).captureRoboImage()
    }

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                Box(Modifier.fillMaxWidth().padding(12.dp)) { content() }
            }
        }
    }
}
