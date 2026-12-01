package cn.edu.haut.campus.feature.settings.root.home.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.database.InstalledExtensionPluginEntity
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseCategory
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.ExamScheduleItem
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.ImportAudit
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.StudentProfile
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.model.UtilityMeterDomain
import cn.edu.haut.campus.core.model.UtilityReadingDomain
import cn.edu.haut.campus.feature.settings.SettingsRootScaffold
import cn.edu.haut.campus.feature.settings.root.home.state.SettingsHomeUiState
import cn.edu.haut.campus.feature.settings.root.home.ui.SettingsHomeSectionContent
import cn.edu.haut.campus.feature.settings.root.ui.SyncHistoryDialog
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object SettingsHomePreviewFixtures {
    val loading = SettingsHomeUiState(matrix = SettingsUiMatrix.Loading)
    val empty = SettingsHomeUiState(matrix = SettingsUiMatrix.Empty)
    val content = SettingsHomeUiState(matrix = SettingsUiMatrix.Content)
    val partial = SettingsHomeUiState(matrix = SettingsUiMatrix.Partial)
    val stale = SettingsHomeUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = SettingsHomeUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = SettingsHomeUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = SettingsHomeUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = SettingsHomeUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = SettingsHomeUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = SettingsHomeUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, SettingsHomeUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to content,
        "partial" to partial,
        "stale" to stale,
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to offline,
        "unsupported" to unsupported
    )

    // --- 阶段 N 增量富数据与根壳/弹窗预览夹具（只增不删） ---

    val fixedReferenceDate: LocalDate = LocalDate.of(2026, 3, 25)
    val fixedAuditInstant: Instant = Instant.parse("2026-03-24T12:30:00Z")

    private val currentTermFixture = Term(
        id = "2025-2026-2",
        academicYear = "2025-2026",
        termNumber = 2,
        startDate = LocalDate.of(2026, 2, 23),
        weekCount = 20,
        current = true
    )

    private val previousTermFixture = Term(
        id = "2025-2026-1",
        academicYear = "2025-2026",
        termNumber = 1,
        startDate = LocalDate.of(2025, 9, 1),
        weekCount = 20,
        current = false
    )

    val sampleSyncAudits: List<ImportAudit> = listOf(
        ImportAudit(
            id = "audit_official_1",
            termId = "2025-2026-2",
            importSource = CourseSource.OFFICIAL_JW,
            importedAt = fixedAuditInstant,
            rowCount = 14,
            conflictCount = 0,
            outcome = "教务课表与成绩已同步，无冲突覆盖"
        ),
        ImportAudit(
            id = "audit_csv_2",
            termId = "2025-2026-2",
            importSource = CourseSource.CSV_ICS,
            importedAt = fixedAuditInstant.minusSeconds(86_400L),
            rowCount = 3,
            conflictCount = 1,
            outcome = "本地 ICS 课表导入完成，已保留 1 条用户手工修改"
        ),
        ImportAudit(
            id = "audit_ocr_3",
            termId = "2025-2026-1",
            importSource = CourseSource.OCR,
            importedAt = fixedAuditInstant.minusSeconds(172_800L),
            rowCount = 2,
            conflictCount = 0,
            outcome = "截图识别补充实验课安排，建议对照教务系统复核"
        )
    )

    val richContent: SettingsHomeUiState = SettingsHomeUiState(
        matrix = SettingsUiMatrix.Content,
        studentProfile = StudentProfile(
            id = "stu_preview",
            schoolId = "202300010001",
            displayName = "示例同学",
            major = "计算机科学与技术",
            enrollmentYear = 2023
        ),
        terms = listOf(currentTermFixture, previousTermFixture),
        currentTerm = currentTermFixture,
        courses = listOf(
            Course(
                id = "c_os",
                name = "操作系统原理",
                teacher = "张示例",
                colorArgb = ColorTokens.CourseSwatchesArgb[0],
                credit = BigDecimal("4.0"),
                source = CourseSource.OFFICIAL_JW,
                lastSyncAt = fixedAuditInstant
            ),
            Course(
                id = "c_net",
                name = "计算机网络",
                teacher = "李示例",
                colorArgb = ColorTokens.CourseSwatchesArgb[1],
                credit = BigDecimal("3.5"),
                source = CourseSource.OFFICIAL_JW,
                lastSyncAt = fixedAuditInstant
            )
        ),
        rules = listOf(
            CourseScheduleRule(
                id = "r_os_mon",
                courseId = "c_os",
                termId = currentTermFixture.id,
                weekday = DayOfWeek.MONDAY,
                startPeriod = 1,
                endPeriod = 2,
                weeks = (1..16).toSet(),
                rawRoom = "3201 教室"
            ),
            CourseScheduleRule(
                id = "r_net_wed",
                courseId = "c_net",
                termId = currentTermFixture.id,
                weekday = DayOfWeek.WEDNESDAY,
                startPeriod = 3,
                endPeriod = 4,
                weeks = (1..16).toSet(),
                rawRoom = "4305 教室"
            )
        ),
        attempts = listOf(
            GradeAttempt(
                id = "g_1",
                termId = previousTermFixture.id,
                academicYear = "2025-2026",
                termNumber = 1,
                courseKey = "CS201",
                name = "数据结构",
                category = CourseCategory.COMPULSORY,
                credits = BigDecimal("4.0"),
                rawGrade = "92",
                numericScore = BigDecimal("92"),
                gradePoint = BigDecimal("4.2"),
                syncedAt = fixedAuditInstant
            ),
            GradeAttempt(
                id = "g_2",
                termId = previousTermFixture.id,
                academicYear = "2025-2026",
                termNumber = 1,
                courseKey = "CS218",
                name = "移动应用开发",
                category = CourseCategory.ELECTIVE,
                credits = BigDecimal("2.5"),
                rawGrade = "88",
                numericScore = BigDecimal("88"),
                gradePoint = BigDecimal("3.8"),
                syncedAt = fixedAuditInstant
            ),
            GradeAttempt(
                id = "g_3",
                termId = previousTermFixture.id,
                academicYear = "2025-2026",
                termNumber = 1,
                courseKey = "GE105",
                name = "科学哲学导论",
                category = CourseCategory.PUBLIC_ELECTIVE,
                credits = BigDecimal("2.0"),
                rawGrade = "85",
                numericScore = BigDecimal("85"),
                gradePoint = BigDecimal("3.5"),
                syncedAt = fixedAuditInstant
            ),
            GradeAttempt(
                id = "g_4",
                termId = previousTermFixture.id,
                academicYear = "2025-2026",
                termNumber = 1,
                courseKey = "PR202",
                name = "软件工程课程设计",
                category = CourseCategory.PRACTICE,
                credits = BigDecimal("2.0"),
                rawGrade = "90",
                numericScore = BigDecimal("90"),
                gradePoint = BigDecimal("4.0"),
                syncedAt = fixedAuditInstant
            )
        ),
        periodTimes = listOf(
            PeriodTime("p1", "haut_lianhuajie_default", 1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
            PeriodTime("p2", "haut_lianhuajie_default", 2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
            PeriodTime("p3", "haut_lianhuajie_default", 3, LocalTime.of(10, 0), LocalTime.of(10, 45)),
            PeriodTime("p4", "haut_lianhuajie_default", 4, LocalTime.of(10, 55), LocalTime.of(11, 40))
        ),
        importAudits = sampleSyncAudits,
        examSchedules = listOf(
            ExamScheduleItem(
                id = "ex_1",
                termId = currentTermFixture.id,
                courseCode = "CS301",
                courseName = "操作系统原理",
                examBatchName = "2025-2026-2 期末考试",
                examStageLabel = "期末",
                examFormat = "闭卷笔试",
                rawTimeText = "2026-06-29 09:00-11:00",
                examDate = LocalDate.of(2026, 6, 29),
                startTime = LocalTime.of(9, 0),
                endTime = LocalTime.of(11, 0),
                rawRoom = "3201 教室",
                syncedAt = fixedAuditInstant
            )
        ),
        prefs = AppPreferencesState(
            officialGpaValuePlain = "3.92",
            officialGpaNote = "教务官方累计平均绩点",
            hasSavedCredentials = true
        ),
        utilityMeters = listOf(
            UtilityMeterDomain(
                id = "m_preview_1",
                name = "空调电表",
                campusName = "莲花街校区",
                roomName = "12号楼 308",
                unit = "度",
                lowThreshold = 15.0,
                createdAtEpochMs = fixedAuditInstant.toEpochMilli()
            )
        ),
        utilityReadings = listOf(
            UtilityReadingDomain(
                id = "r_preview_1",
                meterId = "m_preview_1",
                value = 42.5,
                topUpValue = 0.0,
                recordedAtEpochMs = fixedAuditInstant.toEpochMilli(),
                note = "示例抄表"
            )
        ),
        libraryBookingPlans = listOf(
            LibraryBookingPlanEntity(
                id = "plan_preview_1",
                schoolId = SchoolDirectory.HAUT_SCHOOL_ID.value,
                executionMode = "LOCAL_DEVICE",
                targetLocalDate = "2026-03-26",
                targetLocalTime = "07:05:00",
                timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = fixedAuditInstant.toEpochMilli(),
                finalCheckAtEpochMillis = fixedAuditInstant.toEpochMilli(),
                fireAtEpochMillis = fixedAuditInstant.toEpochMilli(),
                precheckStatus = "PENDING",
                finalCheckStatus = "PENDING",
                fireStatus = "PENDING",
                preferredAreaName = "三楼东阅览室",
                preferredSeatLabel = "A-108",
                allowAlternativeSeat = true,
                cloudJobId = null,
                externalBookingId = null,
                evidenceSha256 = null,
                priceMicropeach = 0L,
                paymentState = "NOT_REQUIRED",
                status = "ARMED",
                stateVersion = 1,
                generation = 1,
                lastDiagnosticMessage = null,
                createdAtEpochMillis = fixedAuditInstant.toEpochMilli(),
                updatedAtEpochMillis = fixedAuditInstant.toEpochMilli()
            )
        ),
        cloudBinding = CloudIdentityBindingEntity(
            profileId = "profile_preview",
            cloudUserId = "usr_preview_001",
            ssoIssuer = "https://sso.campus.example",
            ssoSubject = "sub_preview_001",
            displayName = "示例云账号",
            peachBalanceMicropeach = 35_000L,
            linkedAtEpochMillis = fixedAuditInstant.toEpochMilli(),
            updatedAtEpochMillis = fixedAuditInstant.toEpochMilli()
        ),
        parcelItems = listOf(
            ParcelItemEntity(
                id = "parcel_preview_1",
                trackingNumber = "EX202603180001",
                carrierCode = "SAMPLE",
                carrierName = "示例快递",
                status = "READY_FOR_PICKUP",
                pickupCode = "12-3-405",
                stationName = "莲花街北门菜鸟驿站",
                itemTitle = "数据结构实验教材",
                estimatedDeliveryText = "已到驿站待取件",
                sourcesJson = "[]",
                fieldProvenanceJson = "{}",
                checkpointsJson = "[]",
                createdAtEpochMillis = fixedAuditInstant.toEpochMilli(),
                updatedAtEpochMillis = fixedAuditInstant.toEpochMilli()
            )
        ),
        extensionPlugins = listOf(
            InstalledExtensionPluginEntity(
                pluginId = "ext.preview.sample",
                name = "示例课表小组件扩展",
                activeVersion = "1.0.0",
                previousVersion = null,
                schemaFormat = "dis-extension/v2",
                status = "ENABLED",
                grantedPermissionsJson = "[]",
                uiSlotsJson = "[]",
                updatedAtEpochMillis = fixedAuditInstant.toEpochMilli()
            )
        )
    )

    val richLoading: SettingsHomeUiState = richContent.copy(matrix = SettingsUiMatrix.Loading)
    val richEmpty: SettingsHomeUiState = SettingsHomeUiState(matrix = SettingsUiMatrix.Empty)
    val richPartial: SettingsHomeUiState = richContent.copy(matrix = SettingsUiMatrix.Partial)
    val richStale: SettingsHomeUiState = richContent.copy(matrix = SettingsUiMatrix.Stale)
    val richErrorRetryable: SettingsHomeUiState = richContent.copy(
        matrix = SettingsUiMatrix.error(retryable = true, message = "教务连接暂时超时，本机缓存未受影响")
    )
    val richErrorTerminal: SettingsHomeUiState = richContent.copy(
        matrix = SettingsUiMatrix.error(retryable = false, message = "当前账号配置异常，请前往学校中心核对")
    )
    val richNeedsPermission: SettingsHomeUiState = richContent.copy(matrix = SettingsUiMatrix.NeedsPermission)
    val richNeedsLogin: SettingsHomeUiState = SettingsHomeUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val richOfflineCached: SettingsHomeUiState = richContent.copy(matrix = SettingsUiMatrix.Offline)
    val richOfflineEmpty: SettingsHomeUiState = SettingsHomeUiState(matrix = SettingsUiMatrix.Offline)
    val richUnsupported: SettingsHomeUiState = richContent.copy(matrix = SettingsUiMatrix.Unsupported)
    val editProfileDialogState: SettingsHomeUiState = richContent.copy(showEditProfileDialog = true)

    val stageNMatrixStates: Map<String, SettingsHomeUiState> = linkedMapOf(
        "loading" to richLoading,
        "empty" to richEmpty,
        "content" to richContent,
        "partial" to richPartial,
        "stale" to richStale,
        "error_retryable" to richErrorRetryable,
        "error_terminal" to richErrorTerminal,
        "needs_permission" to richNeedsPermission,
        "needs_login" to richNeedsLogin,
        "offline" to richOfflineCached,
        "unsupported" to richUnsupported
    )
}

@Composable
internal fun SettingsRootHomePreviewHost(
    state: SettingsHomeUiState,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    feedbackText: String? = null,
    showSystemSettingsMenu: Boolean = false
) {
    val school = SchoolDirectory.hautProfile()
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion
    ) {
        SettingsRootScaffold(
            showSystemSettingsMenu = showSystemSettingsMenu,
            hasExternalBack = false,
            activeSchoolName = school.displayName,
            activeProfileLabel = "示例档案",
            versionText = "0.21.0",
            teachingWeek = 5,
            feedbackText = feedbackText,
            onNavigateBack = {},
            onOpenSystemSettings = {},
            onNavigateToImporter = {},
            onShowImportHistory = {},
            onDismissFeedback = {},
            profileHomeContent = {
                SettingsHomeSectionContent(
                    state = state,
                    activeSchool = school,
                    onAction = {},
                    onNavigateToImporter = {},
                    onNavigateToElectricity = {},
                    onNavigateToLibraryCatalog = {},
                    onNavigateToLibrarySeats = {},
                    onNavigateToCloudSeatBooking = {},
                    onNavigateToFocus = {},
                    onNavigateToEmptyClassrooms = {},
                    onNavigateToCommunity = {},
                    onNavigateToCompetitions = {},
                    onNavigateToFeedbackChannels = {},
                    onNavigateToMoments = {},
                    onNavigateToSchoolCenter = {},
                    onNavigateToParcelHub = {},
                    onNavigateToXpeachCloud = {},
                    onNavigateToAutomation = {},
                    onNavigateToAiService = {},
                    onNavigateToKnowledgeQa = {},
                    onNavigateToInbox = {},
                    onNavigateToGlobalSearch = {},
                    onNavigateToDorm = {},
                    onNavigateToTeamTime = {},
                    onNavigateToOpportunities = {},
                    onNavigateToProcedures = {},
                    onNavigateToFacilityRadar = {},
                    onShowImportHistory = {},
                    referenceDate = SettingsHomePreviewFixtures.fixedReferenceDate
                )
            },
            systemSettingsContent = {}
        )
    }
}

@Preview(name = "SettingsHome Content Light")
@Composable
private fun SettingsHomeContentLightPreview() {
    SettingsRootHomePreviewHost(state = SettingsHomePreviewFixtures.richContent)
}

@Preview(name = "SettingsHome Content Dark")
@Composable
private fun SettingsHomeContentDarkPreview() {
    SettingsRootHomePreviewHost(state = SettingsHomePreviewFixtures.richContent, darkTheme = true)
}

@Preview(name = "SettingsHome Content Font200")
@Composable
private fun SettingsHomeContentFont200Preview() {
    SettingsRootHomePreviewHost(state = SettingsHomePreviewFixtures.richContent, fontScale = 2f)
}

@Preview(name = "SettingsHome Stale Light")
@Composable
private fun SettingsHomeStaleLightPreview() {
    SettingsRootHomePreviewHost(state = SettingsHomePreviewFixtures.richStale)
}

@Preview(name = "SettingsHome NeedsLogin Dark")
@Composable
private fun SettingsHomeNeedsLoginDarkPreview() {
    SettingsRootHomePreviewHost(state = SettingsHomePreviewFixtures.richNeedsLogin, darkTheme = true)
}

@Preview(name = "SyncHistoryDialog Light")
@Composable
private fun SyncHistoryDialogLightPreview() {
    CampusPreviewHarness(reduceMotion = true) {
        SyncHistoryDialog(
            importAudits = SettingsHomePreviewFixtures.sampleSyncAudits,
            onDismiss = {}
        )
    }
}

