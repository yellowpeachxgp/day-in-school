package cn.edu.haut.campus.feature.importer.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.ImportAudit
import cn.edu.haut.campus.core.model.ImportChangeType
import cn.edu.haut.campus.core.model.ImportCourseCandidate
import cn.edu.haut.campus.core.model.ImportDiffEntry
import cn.edu.haut.campus.core.model.ImportDiffPreview
import cn.edu.haut.campus.feature.importer.ui.ImporterBannerTone
import cn.edu.haut.campus.feature.importer.ui.ImporterScreenContent
import cn.edu.haut.campus.feature.importer.ui.ImporterTab
import cn.edu.haut.campus.feature.importer.ui.ImporterUiActions
import cn.edu.haut.campus.feature.importer.ui.ImporterUiSnapshot
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant

/**
 * 导入器阶段 N 预览夹具：
 * 覆盖全部 10 态矩阵（含可重试/不可重试双错态）、3 个导入 Tab（账号登录/网页登录/文件导入）、
 * 课表差异预览与冲突保护、以及多来源审计记录。所有数据均为无隐私合成样本（严守 D16）。
 */
object ImporterPreviewFixtures {

    const val SAMPLE_TERM_ID: String = "2025-2026-2"
    const val SAMPLE_TERM_DISPLAY: String = "2025-2026 学年 第 2 学期"
    const val SAMPLE_SYNTHETIC_STUDENT_ID: String = "202500000001"

    val fixedAcademicYears: List<String> = listOf("2025", "2024", "2023", "2022")

    val sampleCsvText: String = """
        # 课程名,教师,星期(1-7),开始节,结束节,周次,教室,学分
        编译原理,王志远,3,1,2,1-16周,莲1号教学楼1306,3.5
        数字图像处理,陈静,4,5,6,2-16周(双),莲4号教学楼4402,2.5
    """.trimIndent()

    val sampleDiffPreview: ImportDiffPreview = ImportDiffPreview(
        termId = SAMPLE_TERM_ID,
        source = CourseSource.CSV_ICS,
        entries = listOf(
            ImportDiffEntry(
                changeType = ImportChangeType.ADDED,
                incoming = ImportCourseCandidate(
                    externalId = "demo_compiler_01",
                    courseName = "编译原理",
                    teacher = "王志远",
                    credit = BigDecimal("3.5"),
                    weekday = DayOfWeek.WEDNESDAY,
                    startPeriod = 1,
                    endPeriod = 2,
                    weeks = (1..16).toSet(),
                    rawRoom = "莲1号教学楼1306"
                ),
                existingCourse = null,
                existingRule = null,
                summary = "编译原理 · 周三 1-2 节 · 1-16周 · 莲1号教学楼1306"
            ),
            ImportDiffEntry(
                changeType = ImportChangeType.MODIFIED,
                incoming = ImportCourseCandidate(
                    externalId = "demo_dip_02",
                    courseName = "数字图像处理",
                    teacher = "陈静",
                    credit = BigDecimal("2.5"),
                    weekday = DayOfWeek.THURSDAY,
                    startPeriod = 5,
                    endPeriod = 6,
                    weeks = (2..16 step 2).toSet(),
                    rawRoom = "莲4号教学楼4402"
                ),
                existingCourse = null,
                existingRule = null,
                summary = "数字图像处理 · 教室由 4301 更新为 莲4号教学楼4402"
            ),
            ImportDiffEntry(
                changeType = ImportChangeType.CONFLICT_USER_MODIFIED,
                incoming = null,
                existingCourse = null,
                existingRule = null,
                summary = "操作系统实验 · 本地已手动调整为周五 7-8 节"
            ),
            ImportDiffEntry(
                changeType = ImportChangeType.UNCHANGED,
                incoming = null,
                existingCourse = null,
                existingRule = null,
                summary = "软件工程导论 · 周二 3-4 节 · 无变化"
            )
        ),
        addedCount = 1,
        modifiedCount = 1,
        conflictUserEditCount = 1,
        unchangedCount = 1
    )

    val sampleAudits: List<ImportAudit> = listOf(
        ImportAudit(
            id = "audit_official_01",
            termId = SAMPLE_TERM_ID,
            importSource = CourseSource.OFFICIAL_JW,
            importedAt = Instant.parse("2026-03-10T08:30:00Z"),
            rowCount = 14,
            conflictCount = 0,
            outcome = "SUCCESS"
        ),
        ImportAudit(
            id = "audit_file_02",
            termId = SAMPLE_TERM_ID,
            importSource = CourseSource.CSV_ICS,
            importedAt = Instant.parse("2026-03-08T12:15:00Z"),
            rowCount = 4,
            conflictCount = 1,
            outcome = "SUCCESS"
        ),
        ImportAudit(
            id = "audit_ocr_03",
            termId = SAMPLE_TERM_ID,
            importSource = CourseSource.OCR,
            importedAt = Instant.parse("2026-03-04T09:00:00Z"),
            rowCount = 2,
            conflictCount = 0,
            outcome = "SUCCESS"
        )
    )

    val accountLoginContent: ImporterUiSnapshot = ImporterUiSnapshot(
        termSubtitle = SAMPLE_TERM_DISPLAY,
        selectedTab = ImporterTab.ACCOUNT_LOGIN,
        studentIdInput = SAMPLE_SYNTHETIC_STUDENT_ID,
        passwordInput = "",
        hasSavedCredentials = true,
        savedStudentId = SAMPLE_SYNTHETIC_STUDENT_ID,
        academicReauthenticationRequired = false,
        selectedXnm = "2025",
        selectedXqm = AcademicTermResolver.SPRING_SEMESTER_CODE,
        academicYears = fixedAcademicYears,
        rememberForAutoSync = true,
        isSyncing = false,
        statusBanner = "已同步 2025-2026-2：常规课 12 门，实践课 2 门，考试 4 场。",
        statusBannerTone = ImporterBannerTone.SUCCESS,
        pendingPracticeCourseCount = 2,
        audits = sampleAudits
    )

    val accountLoginSyncing: ImporterUiSnapshot = accountLoginContent.copy(
        isSyncing = true,
        statusBanner = "正在同步 $SAMPLE_TERM_ID…",
        statusBannerTone = ImporterBannerTone.INFO,
        pendingPracticeCourseCount = 0
    )

    val accountLoginReauth: ImporterUiSnapshot = accountLoginContent.copy(
        academicReauthenticationRequired = true,
        statusBanner = null,
        pendingPracticeCourseCount = 0
    )

    val webLoginContent: ImporterUiSnapshot = ImporterUiSnapshot(
        termSubtitle = SAMPLE_TERM_DISPLAY,
        selectedTab = ImporterTab.WEB_LOGIN,
        selectedXnm = "2025",
        selectedXqm = AcademicTermResolver.SPRING_SEMESTER_CODE,
        academicYears = fixedAcademicYears,
        audits = sampleAudits.take(2)
    )

    val fileImportWithDiffPreview: ImporterUiSnapshot = ImporterUiSnapshot(
        termSubtitle = SAMPLE_TERM_DISPLAY,
        selectedTab = ImporterTab.FILE_IMPORT,
        selectedXnm = "2025",
        selectedXqm = AcademicTermResolver.SPRING_SEMESTER_CODE,
        academicYears = fixedAcademicYears,
        timetableInterchangeEnabled = true,
        csvInputText = sampleCsvText,
        statusBanner = "已解析 4 条课程，请确认预览",
        statusBannerTone = ImporterBannerTone.INFO,
        diffPreview = sampleDiffPreview,
        hasCalendarMetadata = true,
        applyInterchangeCalendar = true,
        overwriteUserEdits = false,
        audits = sampleAudits
    )

    val completedImportContent: ImporterUiSnapshot = fileImportWithDiffPreview.copy(
        diffPreview = null,
        hasCalendarMetadata = false,
        statusBanner = "已保存课表。",
        statusBannerTone = ImporterBannerTone.SUCCESS
    )

    val offlineFullState: CampusViewState.Offline = CampusViewState.Offline(
        title = "当前处于离线状态",
        description = "无法连接教务网关且未加载本地文件，联网后可重新同步或改用本地导入",
        primaryAction = CampusStateAction("重试连接", onClick = {}),
        secondaryAction = CampusStateAction("改用本地文件", onClick = {}),
        hasCachedContent = false
    )

    /**
     * 完整 10 态矩阵（含可重试/不可重试双错态，共 11 项），直接消费 N-01 [CampusViewState]。
     */
    val stageNViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在读取教务同步与导入环境…",
            description = "正在核对当前学期配置与本地课表缓存，请稍候",
            progress = 0.64f
        ),
        "empty" to CampusViewState.Empty(
            title = "当前学期尚未导入课表",
            description = "可通过统一认证同步、网页登录或导入本地 JSON/Markdown/CSV 文件快速建立课表",
            primaryAction = CampusStateAction("选择导入方式", onClick = {}),
            secondaryAction = CampusStateAction("导入本地文件", onClick = {})
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "部分实践课尚未排定时间",
            description = "常规课表已同步完成，另有 2 门实践课需在课表页补充节次",
            provenanceKind = ProvenanceBadgeKind.OFFICIAL,
            primaryAction = CampusStateAction("去课表补全", onClick = {})
        ),
        "stale" to CampusViewState.Stale(
            title = "上次教务同步已超过 7 天",
            description = "为避免遗漏临时调停课，建议联网重新同步核对",
            lastUpdatedText = "2026-03-01 09:20",
            primaryAction = CampusStateAction("立即刷新", onClick = {})
        ),
        "error_retryable" to CampusViewState.Error(
            title = "教务连接超时",
            description = "当前网络无法访问学校教务系统，本地已保存的课表未被改动",
            retryable = true,
            errorCode = "TIMEOUT",
            primaryAction = CampusStateAction("重试同步", onClick = {}),
            secondaryAction = CampusStateAction("改用文件导入", onClick = {})
        ),
        "error_terminal" to CampusViewState.Error(
            title = "课表文件格式不受支持",
            description = "请确认文件符合 univ-timetable/v1 JSON、Markdown 表格或标准 CSV 格式后重新选择",
            retryable = false,
            errorCode = "FORMAT_UNSUPPORTED",
            secondaryAction = CampusStateAction("返回修改", onClick = {})
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "需要文件访问权限",
            description = "仅在您主动选取课表文件时读取单次授权内容",
            permissionSummary = "仅本机当前档案使用，不上传任何校园凭据或课表",
            primaryAction = CampusStateAction("前往授权", onClick = {}),
            secondaryAction = CampusStateAction("改用文本粘贴", onClick = {})
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = "请先登录校园教务账号",
            description = "账号凭据仅加密保存于本机当前档案，只读同步课表、考试与成绩",
            primaryAction = CampusStateAction("前往账号登录", onClick = {}),
            secondaryAction = CampusStateAction("使用文件导入", onClick = {})
        ),
        "offline" to CampusViewState.Offline(
            title = "当前处于离线状态",
            description = "离线时暂无法直连教务同步，您仍可使用本地课表文件或文本导入",
            primaryAction = CampusStateAction("重试连接", onClick = {}),
            hasCachedContent = true
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = "当前学校暂未接入直连教务同步",
            description = "该学校当前仅提供公开资料包，暂不支持账号直连；请使用本地 JSON/Markdown/CSV 导入",
            capabilityState = CapabilityState.UNSUPPORTED,
            primaryAction = CampusStateAction("改用文件导入", onClick = {})
        )
    )
}

@Composable
internal fun ImporterPreviewHarness(
    snapshot: ImporterUiSnapshot = ImporterPreviewFixtures.accountLoginContent,
    viewState: CampusViewState = CampusViewState.Content,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
    actions: ImporterUiActions = ImporterUiActions()
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
        uiDesignStyleKey = uiDesignStyleKey,
        themePaletteKey = themePaletteKey
    ) {
        ImporterScreenContent(
            snapshot = snapshot,
            viewState = viewState,
            actions = actions
        )
    }
}

@Preview(name = "Importer Account Light")
@Composable
private fun ImporterAccountLightPreview() {
    ImporterPreviewHarness(snapshot = ImporterPreviewFixtures.accountLoginContent)
}

@Preview(name = "Importer Account Dark")
@Composable
private fun ImporterAccountDarkPreview() {
    ImporterPreviewHarness(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        darkTheme = true
    )
}

@Preview(name = "Importer Account 200%")
@Composable
private fun ImporterAccountFont200Preview() {
    ImporterPreviewHarness(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        fontScale = 2f
    )
}

@Preview(name = "Importer Web Login Light")
@Composable
private fun ImporterWebLoginLightPreview() {
    ImporterPreviewHarness(snapshot = ImporterPreviewFixtures.webLoginContent)
}

@Preview(name = "Importer File Diff Preview Light")
@Composable
private fun ImporterFileDiffPreviewLight() {
    ImporterPreviewHarness(snapshot = ImporterPreviewFixtures.fileImportWithDiffPreview)
}

@Preview(name = "Importer Error Retryable Dark")
@Composable
private fun ImporterErrorDarkPreview() {
    ImporterPreviewHarness(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        viewState = ImporterPreviewFixtures.stageNViewStates.getValue("error_retryable"),
        darkTheme = true
    )
}

@Preview(name = "Importer Unsupported Liquid Glass")
@Composable
private fun ImporterUnsupportedLiquidGlassPreview() {
    ImporterPreviewHarness(
        snapshot = ImporterPreviewFixtures.fileImportWithDiffPreview,
        viewState = ImporterPreviewFixtures.stageNViewStates.getValue("unsupported"),
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )
}
