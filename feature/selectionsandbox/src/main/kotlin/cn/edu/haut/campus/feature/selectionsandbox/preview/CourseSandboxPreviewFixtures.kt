package cn.edu.haut.campus.feature.selectionsandbox.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState
import cn.edu.haut.campus.feature.selectionsandbox.state.GeneratedPlanUi
import cn.edu.haut.campus.feature.selectionsandbox.state.LocalCandidatesUi
import cn.edu.haut.campus.feature.selectionsandbox.state.SavedScenarioUi
import cn.edu.haut.campus.feature.selectionsandbox.ui.CourseSandboxScreen

/** W3-03 选课沙盘骨架 UI 状态夹具；覆盖阶段 S 完整 11 态矩阵，全部为合成数据。 */
object CourseSandboxPreviewFixtures {
    private val generated = GeneratedPlanUi(
        index = 0,
        title = "求解方案 1",
        selectionCount = 2,
        creditsLabel = "4 学分",
        early8Label = "早八 2 次",
        gapLabel = "空档 40 分钟",
        travelLabel = "通勤 16 分钟",
        dailyLoadLabel = "最高每日 4 节",
        requirementLabel = "覆盖 2 个缺口 / 估算 4 学分",
        costLabel = "偏好成本 12.0",
        warnings = listOf("容量未知，未被改写成有余量"),
        coverages = listOf("程序设计基础 → 学科基础（3 学分）", "音乐欣赏 → 通识选修（1 学分）"),
        selections = listOf("程序设计基础 / cs101-a / 周一 第1-2节 1-16周", "音乐欣赏 / mus101-a / 周一 第3-4节 1-16周")
    )
    private val savedOne = SavedScenarioUi(
        id = "scs-a", title = "候选方案 1", statusLabel = "可行", selectionCount = 2,
        creditsLabel = "4 学分", early8Label = "早八 2 次", gapLabel = "空档 40 分钟",
        travelLabel = "通勤 16 分钟", dailyLoadLabel = "最高每日 4 节",
        requirementLabel = "覆盖 2 个缺口 / 估算 4 学分", updatedLabel = "2026-03-01 08:00",
        unknownLabel = "未知证据：学分未知 0 门 / 容量未知 1 门 / 周次未知 0 门", selectedForCompare = true
    )
    private val savedTwo = savedOne.copy(
        id = "scs-b", title = "候选方案 2", early8Label = "早八 0 次", gapLabel = "空档 90 分钟",
        travelLabel = "通勤 8 分钟", selectedForCompare = true
    )
    private val base = CourseSandboxUiState(
        status = CourseSandboxStatus.CONTENT,
        termLabel = "2026 春（合成）",
        catalogAvailable = true,
        canSolve = true,
        draftEntryCount = 2,
        degreeGapCount = 2,
        requirementMatchCount = 2,
        generatedPlans = listOf(generated),
        savedScenarios = listOf(savedOne, savedTwo),
        compareScenarioIds = setOf("scs-a", "scs-b")
    )

    val states: Map<CourseSandboxStatus, CourseSandboxUiState> = linkedMapOf(
        CourseSandboxStatus.LOADING to base.copy(
            status = CourseSandboxStatus.LOADING, generatedPlans = emptyList(), catalogAvailable = false, canSolve = false
        ),
        CourseSandboxStatus.EMPTY to base.copy(status = CourseSandboxStatus.EMPTY, generatedPlans = emptyList(), savedScenarios = emptyList(), compareScenarioIds = emptySet(), canSolve = false),
        CourseSandboxStatus.CONTENT to base.copy(status = CourseSandboxStatus.CONTENT),
        CourseSandboxStatus.PARTIAL to base.copy(status = CourseSandboxStatus.PARTIAL, unresolvedDraftMessages = listOf("草稿课程《大学物理》的教学班不在当前目录")),
        CourseSandboxStatus.STALE to base.copy(status = CourseSandboxStatus.STALE, notice = "课程目录快照已超过 24 小时（预览）"),
        CourseSandboxStatus.ERROR_RETRYABLE to base.copy(status = CourseSandboxStatus.ERROR_RETRYABLE, errorMessage = "求解器暂时不可用（预览）"),
        CourseSandboxStatus.ERROR_TERMINAL to base.copy(status = CourseSandboxStatus.ERROR_TERMINAL, errorMessage = "本地方案快照损坏（预览）"),
        CourseSandboxStatus.NEEDS_PERMISSION to base.copy(status = CourseSandboxStatus.NEEDS_PERMISSION, errorMessage = "缺少读取课程目录的权限（预览）"),
        CourseSandboxStatus.NEEDS_LOGIN to base.copy(status = CourseSandboxStatus.NEEDS_LOGIN, errorMessage = "需要登录学校账号读取目录（预览）"),
        CourseSandboxStatus.OFFLINE to base.copy(status = CourseSandboxStatus.OFFLINE, errorMessage = "离线，目录不可刷新（预览）"),
        CourseSandboxStatus.UNSUPPORTED to base.copy(status = CourseSandboxStatus.UNSUPPORTED, errorMessage = "当前学校目录结构暂不支持（预览）")
    )

    fun stateFor(status: CourseSandboxStatus): CourseSandboxUiState = states.getValue(status)

    fun infeasible(): CourseSandboxUiState = base.copy(
        infeasibleStatusLabel = "已验证最小冲突集",
        conflictCoreLabels = listOf("必选课程《程序设计基础》", "必选课程《音乐欣赏》"),
        relaxationHints = listOf("移除其中一个必选课程约束，或改选不冲突教学班"),
        draftConflictMessages = listOf("与选课草稿《音乐欣赏》周一第1-2节冲突（共同周次 1-16周）"),
        generatedPlans = emptyList()
    )

    /** 阶段 N 增量夹具：本地候选教学班录入 + 已有课表冲突展示（不影响既有 states 11 键）。 */
    val localCandidatesPreview: CourseSandboxUiState = base.copy(
        status = CourseSandboxStatus.CONTENT,
        draftEntryCount = 0,
        requirementMatchCount = 1,
        generatedPlans = emptyList(),
        savedScenarios = emptyList(),
        compareScenarioIds = emptySet(),
        canSolve = true,
        localCandidates = LocalCandidatesUi(
            text = "算法导论|01班|3|2|1|2|1-16|CS201|教学楼A-201\n算法导论|02班|3|4|3|4|1-16|CS201|教学楼B-305",
            appliedText = "算法导论|01班|3|2|1|2|1-16|CS201|教学楼A-201\n算法导论|02班|3|4|3|4|1-16|CS201|教学楼B-305",
            teachingClassCount = 2
        ),
        candidateConflictMessages = listOf("01班：与已有课表《高等数学》周二第1-2节冲突（第 1-16 周）")
    )
}

@Composable
internal fun CourseSandboxPreviewHarness(state: CourseSandboxUiState) {
    HautCampusTheme(
        darkTheme = false,
        themeMode = "LIGHT",
        uiDesignStyleKey = "FLUTTER_M3",
        dynamicColor = false,
        themePaletteKey = "HAUT_BLUE"
    ) {
        CourseSandboxScreen(state = state, onAction = {})
    }
}

@Preview(name = "选课沙盘 Content", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun CourseSandboxContentPreview() {
    CourseSandboxPreviewHarness(CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT))
}

@Preview(name = "选课沙盘 Empty", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun CourseSandboxEmptyPreview() {
    CourseSandboxPreviewHarness(CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.EMPTY))
}

@Preview(name = "选课沙盘 Infeasible", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun CourseSandboxInfeasiblePreview() {
    CourseSandboxPreviewHarness(CourseSandboxPreviewFixtures.infeasible())
}

@Preview(name = "选课沙盘 Error", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun CourseSandboxErrorPreview() {
    CourseSandboxPreviewHarness(CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.ERROR_RETRYABLE))
}

@Preview(name = "选课沙盘 Content 深色", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun CourseSandboxStageNDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        CourseSandboxScreen(
            state = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT),
            onAction = {}
        )
    }
}

@Preview(name = "选课沙盘 Content 200%", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun CourseSandboxStageNLargeFontPreview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        CourseSandboxScreen(
            state = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT),
            onAction = {}
        )
    }
}

@Preview(name = "选课沙盘 Infeasible 200%", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun CourseSandboxStageNInfeasibleLargeFontPreview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        CourseSandboxScreen(
            state = CourseSandboxPreviewFixtures.infeasible(),
            onAction = {}
        )
    }
}
