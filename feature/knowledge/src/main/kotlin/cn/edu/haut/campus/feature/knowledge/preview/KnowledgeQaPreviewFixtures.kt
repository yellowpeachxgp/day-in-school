package cn.edu.haut.campus.feature.knowledge.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaAnswerUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaCourseUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaEvidenceUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPendingMaterialUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPreviewMessageUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPreviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaReviewLineUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaReviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaSegmentUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState
import cn.edu.haut.campus.feature.knowledge.ui.KnowledgeQaScreen

/** 课程问答 11 态 PreviewFixtures；全部文字为合成样例，不包含真实 endpoint、Key 或个人资料。 */
object KnowledgeQaPreviewFixtures {
    private val sampleCourses = listOf(
        KnowledgeQaCourseUi("linear-algebra", "线性代数", "第 7 周"),
        KnowledgeQaCourseUi("operating-system", "操作系统", "第 5 周")
    )
    private val sampleEvidence = listOf(
        KnowledgeQaEvidenceUi(
            id = "E1",
            materialId = "mat-fixture-note",
            title = "线代第七周笔记",
            courseName = "线性代数",
            locationLabel = "第 1 页 第 2 行",
            excerpt = "矩阵的秩是行向量组的极大无关组个数。",
            needsConfirmation = false
        )
    )
    private val samplePreview = KnowledgeQaPreviewUi(
        id = 1L,
        endpointHost = "provider.example",
        model = "fixture-chat",
        textChars = 1280,
        redactionSummary = "学号×1",
        messages = listOf(
            KnowledgeQaPreviewMessageUi("系统约束", "逐字摘录引用一条证据，解释单独显示为模型补充。"),
            KnowledgeQaPreviewMessageUi(
                "用户与资料",
                """
                    用户问题：矩阵的秩是什么
                    [E1] 线代第七周笔记，第 1 页第 2 行
                    可引用原文：${sampleEvidence.first().excerpt}
                """.trimIndent()
            )
        )
    )
    private val sampleAnswer = KnowledgeQaAnswerUi(
        segments = listOf(
            KnowledgeQaSegmentUi(
                text = sampleEvidence.first().excerpt,
                kindLabel = "资料原文",
                isModelSupplement = false,
                citationIds = listOf("E1")
            ),
            KnowledgeQaSegmentUi(
                text = "可以把行阶梯形中的非零行数作为理解入口，但考试作答仍以课件定义为准。",
                kindLabel = "模型补充",
                isModelSupplement = true,
                citationIds = emptyList()
            )
        ),
        evidence = sampleEvidence.take(1),
        insufficientEvidence = false,
        parseDegraded = false,
        modelLabel = "fixture-chat"
    )

    private val base = KnowledgeQaUiState(
        status = KnowledgeQaStatus.CONTENT,
        question = "矩阵的秩是什么",
        courses = sampleCourses,
        selectedCourseId = null,
        byokConfigured = true,
        byokEnabled = true,
        endpointHost = "provider.example",
        answer = sampleAnswer
    )

    val sendPreview = base.copy(preview = samplePreview, previewEvidence = sampleEvidence, answer = null)
    private val classroomPhoto = KnowledgeQaPendingMaterialUi(
        id = "mat-fixture-photo",
        title = "线性代数板书照片",
        courseId = "linear-algebra",
        courseName = "线性代数",
        teachingWeek = 7,
        hasText = true
    )
    val pendingExtractions = base.copy(
        selectedCourseId = classroomPhoto.courseId,
        answer = null,
        pendingExtractions = listOf(
            classroomPhoto,
            KnowledgeQaPendingMaterialUi("mat-fixture-pdf", "进程同步课件", "operating-system", "操作系统", 5, true)
        )
    )
    val extractionReview = KnowledgeQaReviewUi(
        id = 1L,
        material = classroomPhoto,
        pageCount = 1,
        linesByPage = mapOf(0 to listOf(KnowledgeQaReviewLineUi(0, "初等变换不改变矩阵的秩。"))),
        originalReady = true
    )

    val states: Map<KnowledgeQaStatus, KnowledgeQaUiState> = linkedMapOf(
        KnowledgeQaStatus.LOADING to base.copy(status = KnowledgeQaStatus.LOADING, preview = null, answer = null),
        KnowledgeQaStatus.EMPTY to base.copy(status = KnowledgeQaStatus.EMPTY, courses = emptyList(), preview = null, answer = null),
        KnowledgeQaStatus.CONTENT to base.copy(status = KnowledgeQaStatus.CONTENT),
        KnowledgeQaStatus.PARTIAL to base.copy(
            status = KnowledgeQaStatus.PARTIAL,
            answer = sampleAnswer.copy(
                segments = listOf(
                    KnowledgeQaSegmentUi(
                        text = "矩阵的秩可由行阶梯形的非零行数得到。",
                        kindLabel = "模型补充",
                        isModelSupplement = true,
                        citationIds = emptyList()
                    )
                ),
                evidence = emptyList(),
                insufficientEvidence = true,
                parseDegraded = true
            )
        ),
        KnowledgeQaStatus.STALE to base.copy(status = KnowledgeQaStatus.STALE),
        KnowledgeQaStatus.ERROR_RETRYABLE to base.copy(status = KnowledgeQaStatus.ERROR_RETRYABLE, errorMessage = "索引暂时不可用（预览）", preview = null, answer = null),
        KnowledgeQaStatus.ERROR_TERMINAL to base.copy(status = KnowledgeQaStatus.ERROR_TERMINAL, errorMessage = "资料库快照损坏（预览）", preview = null, answer = null),
        KnowledgeQaStatus.NEEDS_PERMISSION to base.copy(status = KnowledgeQaStatus.NEEDS_PERMISSION, preview = null, answer = null),
        KnowledgeQaStatus.NEEDS_LOGIN to base.copy(status = KnowledgeQaStatus.NEEDS_LOGIN, preview = null, answer = null),
        KnowledgeQaStatus.OFFLINE to base.copy(status = KnowledgeQaStatus.OFFLINE, errorMessage = "网络离线（预览）", preview = null),
        KnowledgeQaStatus.UNSUPPORTED to base.copy(status = KnowledgeQaStatus.UNSUPPORTED, preview = null, answer = null)
    )

    fun stateFor(status: KnowledgeQaStatus): KnowledgeQaUiState = states.getValue(status)
}

@Composable
internal fun KnowledgeQaPreviewTheme(content: @Composable () -> Unit) {
    HautCampusTheme(
        darkTheme = false,
        themeMode = "LIGHT",
        uiDesignStyleKey = "FLUTTER_M3",
        dynamicColor = false,
        themePaletteKey = "HAUT_BLUE",
        content = content
    )
}

@Composable
private fun KnowledgeQaPreviewHarness(state: KnowledgeQaUiState) {
    KnowledgeQaPreviewTheme {
        KnowledgeQaScreen(state = state, onAction = {}, onBack = {})
    }
}

@Preview(name = "课程问答 有出处的回答", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun KnowledgeQaContentPreview() {
    KnowledgeQaPreviewHarness(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT))
}

@Preview(name = "课程问答 模型补充", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun KnowledgeQaPartialPreview() {
    KnowledgeQaPreviewHarness(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.PARTIAL))
}

@Preview(name = "课程问答 发送预览", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun KnowledgeQaSendPreview() {
    KnowledgeQaPreviewHarness(KnowledgeQaPreviewFixtures.sendPreview)
}

@Preview(name = "课程问答 无课程资料", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun KnowledgeQaEmptyPreview() {
    KnowledgeQaPreviewHarness(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.EMPTY))
}

@Preview(name = "课程问答 离线", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun KnowledgeQaOfflinePreview() {
    KnowledgeQaPreviewHarness(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.OFFLINE))
}

@Preview(name = "课程问答 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun KnowledgeQaStageNDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        KnowledgeQaScreen(
            state = KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT),
            onAction = {},
            onBack = {}
        )
    }
}

@Preview(name = "课程问答 200%", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun KnowledgeQaStageNLargeFontPreview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        KnowledgeQaScreen(
            state = KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT),
            onAction = {},
            onBack = {}
        )
    }
}

@Preview(name = "课程问答 发送预览 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun KnowledgeQaStageNSendPreviewDark() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        KnowledgeQaScreen(
            state = KnowledgeQaPreviewFixtures.sendPreview,
            onAction = {},
            onBack = {}
        )
    }
}
