package cn.edu.haut.campus.feature.degree.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.degree.TrainingPlanImportRecord
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.plan.AuditOverride
import cn.edu.haut.campus.core.plan.AuditReport
import cn.edu.haut.campus.core.plan.AuditStep
import cn.edu.haut.campus.core.plan.CompletedCourse
import cn.edu.haut.campus.core.plan.CourseAssignment
import cn.edu.haut.campus.core.plan.CourseMatchKind
import cn.edu.haut.campus.core.plan.GroupProgress
import cn.edu.haut.campus.core.plan.PlanRisk
import cn.edu.haut.campus.core.plan.OverrideAction
import cn.edu.haut.campus.core.plan.OverrideApplication
import cn.edu.haut.campus.core.plan.PlanRiskKind
import cn.edu.haut.campus.core.plan.PlanSource
import cn.edu.haut.campus.core.plan.Provenance
import cn.edu.haut.campus.core.plan.RequirementGap
import cn.edu.haut.campus.core.plan.RequirementKind
import cn.edu.haut.campus.feature.degree.state.DegreeStatus
import cn.edu.haut.campus.feature.degree.state.DegreeUiState
import cn.edu.haut.campus.feature.degree.state.OverrideDraft
import cn.edu.haut.campus.feature.degree.ui.DegreeScreen
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/**
 * 毕业进度看板状态矩阵夹具：覆盖加载、空、就绪（推导/估算/风险/未归类）、
 * 依据展开、导入对话框、人工认定对话框与错误态。全部为合成数据（UNVERIFIED）。
 */
object DegreePreviewFixtures {

    private fun group(
        id: String,
        title: String,
        kind: RequirementKind,
        required: String,
        earned: String,
        assigned: List<CourseAssignment> = emptyList()
    ) = GroupProgress(
        groupId = id,
        title = title,
        kind = kind,
        requiredCredits = BigDecimal(required),
        earnedCredits = BigDecimal(earned),
        remainingCredits = (BigDecimal(required) - BigDecimal(earned)).max(BigDecimal.ZERO),
        surplusCredits = (BigDecimal(earned) - BigDecimal(required)).max(BigDecimal.ZERO),
        assignedCourses = assigned,
        pendingCourses = emptyList()
    )

    private fun assignment(key: String, name: String, credits: String, groupId: String) = CourseAssignment(
        course = CompletedCourse(key, name, BigDecimal(credits), representativeAttemptId = "at-" + key),
        groupId = groupId,
        matchedBy = CourseMatchKind.CODE,
        otherCandidateGroupIds = emptyList()
    )

    fun reportDerived(): AuditReport = AuditReport(
        planId = "demo-cs-2023",
        planVersion = "2023.1",
        generatedAt = LocalDate.of(2026, 3, 1),
        groups = listOf(
            group(
                "basic", "学科基础", RequirementKind.REQUIRED, "9", "5",
                assigned = listOf(assignment("MATH1", "高等数学A", "5", "basic"))
            ),
            group("open", "开放选修", RequirementKind.GENERAL, "2", "2",
                assigned = listOf(assignment("ART101", "艺术鉴赏", "2", "open"))
            )
        ),
        gaps = listOf(
            RequirementGap("basic", "学科基础", RequirementKind.REQUIRED, BigDecimal("4"), emptyList(), null)
        ),
        risks = listOf(
            PlanRisk(
                kind = PlanRiskKind.SEASONAL_OFFERING,
                title = "「程序设计基础」仅春季开设",
                detail = "该课是「学科基础」的未修要求且仅春季开设，错过开课学期需等待下一学年",
                courseNames = listOf("程序设计基础")
            )
        ),
        trace = listOf(
            AuditStep(1, "match-code", "MATH1", "高等数学A", BigDecimal("5"), "按课程代码匹配归入「学科基础」", "方案叶子组「学科基础」列有该课程"),
            AuditStep(2, "override-assign", "ART101", "艺术鉴赏", BigDecimal("2"), "人工认定归入「开放选修」，不再参与自动匹配", "认定依据：教务处认定可计入开放选修（USER @ 2026-02-01T00:00:00Z）"),
            AuditStep(3, "group-total", null, null, BigDecimal("7"), "各叶子组独立统计，某组超额不抵扣其他组缺口，总计入学分不重复计算", "规则见任务卡 C11")
        ),
        trust = Provenance.DERIVED,
        unclassified = emptyList(),
        totalRequiredCredits = BigDecimal("11"),
        totalEarnedCredits = BigDecimal("7"),
        totalRemainingCredits = BigDecimal("4"),
        notes = listOf("本报告含 1 项生效人工认定，每项依据可在审计轨迹中展开"),
        basis = "按培养方案「计算机示范方案」2023.1 的 2 个叶子要求组审计 3 条成绩记录与 1 项人工认定",
        representativeAttemptIds = mapOf("MATH1" to "at-math", "ART101" to "at-art"),
        overrideApplications = listOf(
            OverrideApplication(
                override = AuditOverride(
                    id = "ovr-demo",
                    attemptRef = cn.edu.haut.campus.core.model.EntityRef(
                        cn.edu.haut.campus.core.model.EntityType.GRADE_ATTEMPT,
                        "at-art",
                        cn.edu.haut.campus.core.model.SchoolAccountScope(
                            cn.edu.haut.campus.core.model.SchoolId("demo"),
                            cn.edu.haut.campus.core.model.AccountId("acct"),
                            cn.edu.haut.campus.core.model.ProfileId("prof")
                        )
                    ),
                    action = OverrideAction.ASSIGN,
                    mapToGroupId = "open",
                    reason = "教务处认定可计入开放选修",
                    actor = Actor.USER,
                    at = Instant.parse("2026-02-01T00:00:00Z"),
                    planImportId = "tpl-demo",
                    planId = "demo-cs-2023",
                    planVersion = "2023.1"
                ),
                courseKey = "ART101",
                courseName = "艺术鉴赏",
                representativeAttemptId = "at-art",
                targetGroupId = "open"
            )
        )
    )

    fun importRecord(active: Boolean) = TrainingPlanImportRecord(
        importId = "tpl-demo",
        planId = "demo-cs-2023",
        title = "计算机示范方案",
        planVersion = "2023.1",
        format = "univ-training-plan/v1",
        contentDigest = "0".repeat(64),
        warnings = emptyList(),
        skippedRowCount = 0,
        source = PlanSource.USER_CONFIRMED,
        confirmedForStudent = true,
        importedAt = Instant.parse("2026-02-20T00:00:00Z"),
        importedBy = Actor.USER,
        active = active
    )

    fun loading() = DegreeUiState(status = DegreeStatus.LOADING)

    fun empty() = DegreeUiState(status = DegreeStatus.EMPTY)

    fun readyDerived() = DegreeUiState(
        status = DegreeStatus.READY,
        imports = listOf(importRecord(active = true)),
        activeImportId = "tpl-demo",
        report = reportDerived(),
        gradeAttemptCount = 3,
        expandedGroupIds = setOf("basic")
    )

    fun readyEstimatedUnconfirmed() = DegreeUiState(
        status = DegreeStatus.READY,
        imports = listOf(importRecord(active = true).copy(confirmedForStudent = false, source = PlanSource.UNKNOWN)),
        activeImportId = "tpl-demo",
        report = reportDerived().copy(
            trust = Provenance.ESTIMATED,
            notes = listOf("培养方案尚未确认适用于本人（年级/专业），结论为估算")
        ),
        gradeAttemptCount = 3
    )

    fun readyWithUnclassified() = DegreeUiState(
        status = DegreeStatus.READY,
        imports = listOf(importRecord(active = true)),
        activeImportId = "tpl-demo",
        report = reportDerived().copy(
            unclassified = listOf(CompletedCourse("MUSIC1", "音乐欣赏", BigDecimal("1"), representativeAttemptId = "at-music")),
            notes = listOf("有 1 门已修课程（合计 1 学分）未归类，可能是跨专业选课或方案外课程，可用人工认定归组"),
            representativeAttemptIds = mapOf("MUSIC1" to "at-music")
        ),
        gradeAttemptCount = 4
    )

    fun importDialogOpen() = readyDerived().copy(
        showImportDialog = true,
        importText = "{ incomplete",
        importError = "univ-training-plan/v1 顶层必须是 JSON object"
    )

    fun overrideDialogOpen() = readyWithUnclassified().copy(
        overrideDraft = OverrideDraft(
            attemptId = "at-music",
            courseName = "音乐欣赏",
            importId = "tpl-demo",
            targetGroupId = "open",
            exclude = false,
            reason = ""
        )
    )

    fun error() = DegreeUiState(status = DegreeStatus.ERROR, errorMessage = "数据库读取失败（示例）")

    /**
     * 阶段 N 增量 10 态完整矩阵（含可重试 / 不可恢复双错态），通过 UI 可选 stateOverride 注入，
     * 不修改 DegreeUiState / DegreeStatus，且不改动阶段 S 既有工厂方法。
     */
    val stageNViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在核算毕业进度",
            description = "正在读取本机培养方案、成绩与人工认定记录…",
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        ),
        "empty" to CampusViewState.Empty(
            title = "还没有培养方案",
            description = "导入培养方案后，这里会按毕业要求组展示已修学分、缺口与依据。"
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "存在未归类或未确认课程",
            description = "部分已修课程尚未归入要求组，以下毕业进度仅供个人规划参考。",
            provenanceKind = ProvenanceBadgeKind.ESTIMATED
        ),
        "stale" to CampusViewState.Stale(
            title = "培养方案或成绩缓存较旧",
            description = "当前基于本机已有成绩快照推算，刷新成绩后可重新核对。",
            lastUpdatedText = "2026-02-20"
        ),
        "error_retryable" to CampusViewState.Error(
            title = "加载失败",
            description = "本地读取培养方案暂时失败，可点击重试恢复。",
            retryable = true
        ),
        "error_terminal" to CampusViewState.Error(
            title = "培养方案数据损坏",
            description = "当前方案文件结构无法解析，请重新导入有效培养方案。",
            retryable = false
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "需要文件读取权限",
            description = "从本机选择培养方案 JSON / CSV 文件时需授予文件读取权限。",
            permissionSummary = "仅读取用户主动选中的方案文件，不扫描其他目录"
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = "登录后可自动核对最新成绩",
            description = "登录后仅在当前身份本地同步成绩，不会向外部上传个人毕业规划。"
        ),
        "offline" to CampusViewState.Offline(
            title = "当前离线",
            description = "仅展示本机已保存培养方案与成绩缓存推算的毕业进度。",
            hasCachedContent = true
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = "当前学校暂未提供培养方案数据包",
            description = "您仍可手动导入 JSON 或 CSV 培养方案进行本地规划参考。",
            capabilityState = CapabilityState.UNSUPPORTED
        )
    )
}

@Preview(showBackground = true, name = "loading")
@Composable
private fun DegreePreviewLoading() {
    DegreeScreen(state = DegreePreviewFixtures.loading(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "empty")
@Composable
private fun DegreePreviewEmpty() {
    DegreeScreen(state = DegreePreviewFixtures.empty(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "ready-derived-trace-expanded")
@Composable
private fun DegreePreviewReadyDerived() {
    DegreeScreen(state = DegreePreviewFixtures.readyDerived(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "ready-estimated-unconfirmed")
@Composable
private fun DegreePreviewEstimated() {
    DegreeScreen(state = DegreePreviewFixtures.readyEstimatedUnconfirmed(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "ready-unclassified")
@Composable
private fun DegreePreviewUnclassified() {
    DegreeScreen(state = DegreePreviewFixtures.readyWithUnclassified(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "import-dialog")
@Composable
private fun DegreePreviewImportDialog() {
    DegreeScreen(state = DegreePreviewFixtures.importDialogOpen(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "override-dialog")
@Composable
private fun DegreePreviewOverrideDialog() {
    DegreeScreen(state = DegreePreviewFixtures.overrideDialogOpen(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "error")
@Composable
private fun DegreePreviewError() {
    DegreeScreen(state = DegreePreviewFixtures.error(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "stage-n-ready-dark", widthDp = 393, heightDp = 852)
@Composable
private fun DegreeStageNReadyDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        DegreeScreen(state = DegreePreviewFixtures.readyDerived(), onAction = {}, onBack = {})
    }
}

@Preview(showBackground = true, name = "stage-n-ready-200pct", widthDp = 393, heightDp = 852)
@Composable
private fun DegreeStageNReadyLargeFontPreview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        DegreeScreen(state = DegreePreviewFixtures.readyDerived(), onAction = {}, onBack = {})
    }
}

@Preview(showBackground = true, name = "stage-n-partial-banner", widthDp = 393, heightDp = 852)
@Composable
private fun DegreeStageNPartialPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        DegreeScreen(
            state = DegreePreviewFixtures.readyWithUnclassified(),
            onAction = {},
            onBack = {},
            stateOverride = DegreePreviewFixtures.stageNViewStates.getValue("partial")
        )
    }
}

@Preview(showBackground = true, name = "stage-n-unsupported", widthDp = 393, heightDp = 852)
@Composable
private fun DegreeStageNUnsupportedPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        DegreeScreen(
            state = DegreePreviewFixtures.readyDerived(),
            onAction = {},
            onBack = {},
            stateOverride = DegreePreviewFixtures.stageNViewStates.getValue("unsupported")
        )
    }
}
