package cn.edu.haut.campus.feature.settings.library.seat.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.LibraryRegionSeatsSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionOutcome
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionType
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingRecord
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingStatus
import cn.edu.haut.campus.core.campusservices.LibrarySeatItem
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatRefreshSource
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.LibrarySeatUserInfo
import cn.edu.haut.campus.core.campusservices.LibraryStudyRegionItem
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.LibraryDelegationResult
import cn.edu.haut.campus.core.database.LibraryDelegationState
import cn.edu.haut.campus.core.database.LibrarySeatCloudScope
import cn.edu.haut.campus.core.database.LibrarySeatPagePlans
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.library.seat.state.BookingSubmissionIdentity
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanScope
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanSnapshot
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiAction
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiState
import cn.edu.haut.campus.feature.settings.library.seat.ui.LibrarySeatBookingScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object LibrarySeatPreviewFixtures {
    val loading = LibrarySeatUiState(matrix = SettingsUiMatrix.Loading)
    val empty = LibrarySeatUiState(matrix = SettingsUiMatrix.Empty)
    val content = LibrarySeatUiState(matrix = SettingsUiMatrix.Content)
    val partial = LibrarySeatUiState(matrix = SettingsUiMatrix.Partial)
    val stale = LibrarySeatUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = LibrarySeatUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = LibrarySeatUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = LibrarySeatUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = LibrarySeatUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = LibrarySeatUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = LibrarySeatUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, LibrarySeatUiState> = linkedMapOf(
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

    val fixedClock: Clock = Clock.fixed(
        Instant.parse("2026-03-18T00:00:00Z"),
        ZoneId.of("Asia/Shanghai")
    )

    private val sampleOwner = LibrarySeatSessionOwner(
        profileId = "preview-profile",
        schoolId = "haut",
        credentialAccountId = "preview-cred",
        studentNo = "DEMO0001",
        sessionGeneration = 1L
    )

    private val sampleCloud = LibrarySeatCloudScope(
        profileId = sampleOwner.profileId,
        generation = 1L,
        session = null
    )

    private val sampleScope = LibrarySeatPlanScope(
        schoolOwner = sampleOwner,
        cloud = sampleCloud
    )

    private val samplePlan = LibraryBookingPlanEntity(
        id = "preview-plan-0830",
        schoolId = sampleOwner.schoolId,
        executionMode = BookingExecutionMode.MANUAL_REMINDER.wireName,
        targetLocalDate = "2026-03-19",
        targetLocalTime = "08:30",
        timezoneId = "Asia/Shanghai",
        precheckAtEpochMillis = 1_773_878_400_000L,
        finalCheckAtEpochMillis = 1_773_879_900_000L,
        fireAtEpochMillis = 1_773_880_200_000L,
        precheckStatus = "PRECHECK_OK",
        finalCheckStatus = "ARMED",
        fireStatus = "ARMED",
        preferredAreaName = "莲花街馆 · 三层西阅览室",
        preferredSeatLabel = "A08, A09, B12",
        allowAlternativeSeat = true,
        cloudJobId = null,
        externalBookingId = null,
        evidenceSha256 = null,
        priceMicropeach = 0L,
        paymentState = "NOT_REQUIRED",
        status = "PRECHECK_OK",
        stateVersion = 1,
        generation = 1,
        lastDiagnosticMessage = "T−30 初检已通过，等待 08:25 执行 T−5 复检",
        createdAtEpochMillis = 1_773_811_200_000L,
        updatedAtEpochMillis = 1_773_811_200_000L,
        ownerStudentId = sampleOwner.studentNo
    )

    private val sampleRegions = listOf(
        LibraryStudyRegionItem(
            id = 101L,
            regionName = "莲花街馆 · 三层西阅览室",
            layerName = "三层",
            openTime = "07:00",
            closeTime = "22:00",
            totalSeats = 120,
            availableSeats = 48
        ),
        LibraryStudyRegionItem(
            id = 102L,
            regionName = "莲花街馆 · 四层静音自习区",
            layerName = "四层",
            openTime = "07:00",
            closeTime = "22:00",
            totalSeats = 96,
            availableSeats = 32
        )
    )

    private val sampleSeats = listOf(
        LibrarySeatItem(1L, "A08", 1),
        LibrarySeatItem(2L, "A09", 1),
        LibrarySeatItem(3L, "B12", 1),
        LibrarySeatItem(4L, "B15", 1)
    )

    val previewActions: LibrarySeatUiAction = object : LibrarySeatUiAction {
        private val authState = LibrarySeatSessionState.Authenticated(
            LibrarySeatSessionSnapshot(
                rawToken = "",
                casTgcCookie = null,
                casJsessionId = null,
                userInfo = LibrarySeatUserInfo(sampleOwner.studentNo, "示例读者", "", "", ""),
                updatedAtEpochMs = 1_773_811_200_000L,
                refreshSource = LibrarySeatRefreshSource.BACKGROUND_PASSWORD_LOGIN,
                owner = sampleOwner
            )
        )

        override suspend fun saveLibrarySeatCredentialsAndLogin(studentId: String, passwordPlain: String) = authState
        override suspend fun ensureLibrarySeatSession(forceRefresh: Boolean) = authState
        override suspend fun clearLibrarySeatSession() = Unit
        override suspend fun fetchLibrarySeatOverview(owner: LibrarySeatSessionOwner): Result<LibrarySeatOverviewSnapshot> =
            Result.success(
                LibrarySeatOverviewSnapshot(
                    currentBooking = null,
                    inProgressBookings = emptyList(),
                    recentHistory = listOf(
                        LibrarySeatBookingRecord(
                            bookingId = 1L,
                            seatId = 1L,
                            seatName = "A08",
                            regionName = "莲花街馆 · 三层西阅览室",
                            buildingLayerRegionId = 101L,
                            startDate = "2026-03-17 08:30",
                            endDate = "2026-03-17 11:30",
                            status = LibrarySeatBookingStatus.SIGNED_OUT
                        )
                    ),
                    fetchedAtEpochMs = 1_773_811_200_000L
                )
            )
        override suspend fun executeLibrarySeatAction(action: LibrarySeatActionType, bookingId: Long?): Result<LibrarySeatActionOutcome> =
            Result.failure(UnsupportedOperationException("preview"))
        override suspend fun snapshotBookingSubmissionIdentity(): BookingSubmissionIdentity =
            BookingSubmissionIdentity(sampleOwner.profileId, "", sampleOwner.sessionGeneration, "", sampleOwner.studentNo)
        override suspend fun createDualEngineBookingPlan(
            executionMode: BookingExecutionMode,
            targetDate: LocalDate,
            targetTimeText: String,
            preferredAreaName: String,
            preferredSeatLabel: String,
            allowAlternativeSeat: Boolean,
            repeatDays: Int,
            acceptedPriceMicropeach: Long?,
            nowEpochMillis: Long,
            expectedIdentity: BookingSubmissionIdentity?
        ): Result<LibraryBookingPlanEntity> = Result.success(samplePlan)
        override suspend fun loadLibraryPlanningRegions(date: String, refresh: Boolean): Result<List<LibraryStudyRegionItem>> =
            Result.success(sampleRegions)
        override suspend fun loadLibraryPlanningSeats(region: LibraryStudyRegionItem, date: String, refresh: Boolean): Result<LibraryRegionSeatsSnapshot> =
            Result.success(
                LibraryRegionSeatsSnapshot(
                    regionId = region.id,
                    regionName = region.regionName,
                    bookingDate = date,
                    startTime = "08:30",
                    endTime = "22:00",
                    canSetTime = true,
                    seats = sampleSeats,
                    isCachedLayout = true
                )
            )
        override suspend fun advanceBookingPlanStage(
            planId: String,
            stage: TripleScheduleStage,
            nowEpochMillis: Long,
            expectedCloud: LibrarySeatCloudScope?,
            expectedPlanGeneration: Int?
        ): Result<LibraryBookingPlanEntity> = Result.success(samplePlan)
        override suspend fun executeCloudBookingPlanNow(planId: String, nowEpochMillis: Long): Result<LibraryBookingPlanEntity> =
            Result.success(samplePlan)
        override suspend fun stopBookingDelegation(plan: LibraryBookingPlanEntity, scope: LibrarySeatPlanScope) =
            LibraryDelegationResult(LibraryDelegationState.NOT_SENT)
        override suspend fun verifyBookingDelegation(plan: LibraryBookingPlanEntity, scope: LibrarySeatPlanScope) =
            LibraryDelegationResult(LibraryDelegationState.RESULT_UNKNOWN, plan)
        override suspend fun cancelActiveLibrarySeatBooking(planId: String?, bookingId: String?): Result<String> =
            Result.success("已取消")
        override suspend fun rescheduleActiveLocalBookingPlans() = Unit
        override suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> =
            Result.failure(IllegalStateException("预览环境离线"))
        override suspend fun reconfirmAndRestoreCloudBookingPlans(): Result<CloudSyncSnapshotResult> =
            Result.failure(IllegalStateException("预览环境离线"))
        override suspend fun refreshXpeachWalletBalance(): Double? = null
    }

    val richContent: LibrarySeatUiState = LibrarySeatUiState(
        matrix = SettingsUiMatrix.Content,
        planScope = sampleScope,
        planSnapshot = LibrarySeatPlanSnapshot(
            scope = sampleScope,
            data = LibrarySeatPagePlans(plans = listOf(samplePlan), cloudBinding = null)
        )
    )

    val stageNMatrix: Map<String, LibrarySeatUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to richContent,
        "partial" to richContent.copy(matrix = SettingsUiMatrix.Partial),
        "stale" to richContent.copy(matrix = SettingsUiMatrix.Stale),
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to richContent.copy(matrix = SettingsUiMatrix.Offline),
        "unsupported" to unsupported
    )
}

@Preview(name = "LibrarySeat Workbench Light", showBackground = true)
@Composable
private fun LibrarySeatWorkbenchLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        LibrarySeatBookingScreenContent(
            state = LibrarySeatPreviewFixtures.richContent,
            actions = LibrarySeatPreviewFixtures.previewActions,
            onBack = {},
            clock = LibrarySeatPreviewFixtures.fixedClock,
            initialTargetHour = 8,
            initialTargetMinute = 30,
            initialMockDrillStep = 2
        )
    }
}

@Preview(name = "LibrarySeat Workbench Dark", showBackground = true)
@Composable
private fun LibrarySeatWorkbenchDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        LibrarySeatBookingScreenContent(
            state = LibrarySeatPreviewFixtures.richContent,
            actions = LibrarySeatPreviewFixtures.previewActions,
            onBack = {},
            clock = LibrarySeatPreviewFixtures.fixedClock,
            initialTargetHour = 8,
            initialTargetMinute = 30,
            initialMockDrillStep = 2
        )
    }
}

@Preview(name = "LibrarySeat Workbench 200%", showBackground = true)
@Composable
private fun LibrarySeatWorkbenchFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        LibrarySeatBookingScreenContent(
            state = LibrarySeatPreviewFixtures.richContent,
            actions = LibrarySeatPreviewFixtures.previewActions,
            onBack = {},
            clock = LibrarySeatPreviewFixtures.fixedClock,
            initialTargetHour = 8,
            initialTargetMinute = 30,
            initialMockDrillStep = 1
        )
    }
}
