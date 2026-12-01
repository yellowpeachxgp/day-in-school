package cn.edu.haut.campus.feature.settings.cloud.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.CloudAccountBookings
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.CloudUnlinkConfirmation
import cn.edu.haut.campus.core.database.CloudUnlinkResult
import cn.edu.haut.campus.core.database.InstalledExtensionPluginEntity
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiState
import cn.edu.haut.campus.feature.settings.cloud.ui.XPeachCloudAccountScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object XPeachCloudPreviewFixtures {
    val loading = XPeachCloudUiState(matrix = SettingsUiMatrix.Loading)
    val empty = XPeachCloudUiState(matrix = SettingsUiMatrix.Empty)
    val content = XPeachCloudUiState(matrix = SettingsUiMatrix.Content)
    val partial = XPeachCloudUiState(matrix = SettingsUiMatrix.Partial)
    val stale = XPeachCloudUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = XPeachCloudUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = XPeachCloudUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = XPeachCloudUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = XPeachCloudUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = XPeachCloudUiState(matrix = SettingsUiMatrix.Offline, cloudUnlinkNeedsVerification = true)
    val unsupported = XPeachCloudUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, XPeachCloudUiState> = linkedMapOf(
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

    // --- 阶段 N 增量富数据夹具（不改动原 W0-06c 符号与 matrixStates） ---
    val sampleBinding = CloudIdentityBindingEntity(
        profileId = "preview-profile-1",
        cloudUserId = "preview-cloud-user-1",
        ssoIssuer = "https://identity.campus.example",
        ssoSubject = "student-demo-01",
        displayName = "示例同学（合成预览）",
        peachBalanceMicropeach = 50_000L,
        linkedAtEpochMillis = 1_760_000_000_000L,
        updatedAtEpochMillis = 1_760_100_000_000L
    )

    val samplePlan = LibraryBookingPlanEntity(
        id = "preview-plan-1",
        schoolId = "haut",
        executionMode = "CLOUD_HOSTED",
        targetLocalDate = "2026-12-03",
        targetLocalTime = "08:00",
        timezoneId = "Asia/Shanghai",
        precheckAtEpochMillis = 1_760_000_000_000L,
        finalCheckAtEpochMillis = 1_760_000_300_000L,
        fireAtEpochMillis = 1_760_000_600_000L,
        precheckStatus = "PRECHECK_OK",
        finalCheckStatus = "FINAL_CHECK_OK",
        fireStatus = "CONFIRMED",
        preferredAreaName = "莲花街图书馆三楼东区",
        preferredSeatLabel = "A-042",
        allowAlternativeSeat = true,
        cloudJobId = "job-preview-01",
        externalBookingId = "bk-preview-01",
        evidenceSha256 = null,
        priceMicropeach = 10_000L,
        paymentState = "PAID",
        status = "CONFIRMED",
        stateVersion = 1,
        generation = 1,
        lastDiagnosticMessage = "学校系统已确认座位预约",
        createdAtEpochMillis = 1_760_000_000_000L,
        updatedAtEpochMillis = 1_760_000_600_000L,
        ownerCloudUserId = "preview-cloud-user-1"
    )

    val richBoundContent = XPeachCloudUiState(
        matrix = SettingsUiMatrix.Content,
        accountBookings = CloudAccountBookings(
            profileId = "preview-profile-1",
            profileGeneration = 1L,
            cloudGeneration = 1L,
            binding = sampleBinding,
            plans = listOf(samplePlan)
        )
    )

    val previewNoOpActions: XPeachCloudUiAction = object : XPeachCloudUiAction {
        override val profileId: String = "preview-profile-1"
        override fun isCurrentProfileSession(): Boolean = true
        override suspend fun ensureDefaultReferencePluginsInstalled() = Unit
        override suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> =
            Result.failure(IllegalStateException("preview"))
        override suspend fun refreshXpeachWalletBalance(): Double? = null
        override suspend fun captureCloudLoginScope(): CloudLoginScope =
            CloudLoginScope(profileId, 1L, 1L)
        override suspend fun saveVerifiedXpeachCloudAccount(
            profile: XpeachCloudAccountProfile,
            expected: CloudLoginScope
        ): CloudIdentityBindingEntity = sampleBinding
        override suspend fun prepareCloudUnlink(expectedCloudUserId: String): CloudUnlinkConfirmation =
            error("preview")
        override suspend fun unlinkXpeachCloudAccountAndRevokeCloudPlans(
            confirmation: CloudUnlinkConfirmation
        ): CloudUnlinkResult = CloudUnlinkResult.COMPLETED
        override suspend fun verifyPendingCloudUnlink(): CloudUnlinkResult = CloudUnlinkResult.COMPLETED
        override suspend fun reconfirmAndRestoreCloudBookingPlans(): Result<CloudSyncSnapshotResult> =
            Result.failure(IllegalStateException("preview"))
        override suspend fun upsertExtensionPlugin(entity: InstalledExtensionPluginEntity) = Unit
        override suspend fun removeExtensionPlugin(pluginId: String) = Unit
    }
}

@Preview(showBackground = true, name = "云账号-已绑定浅色")
@Composable
private fun XPeachCloudBoundLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        XPeachCloudAccountScreenContent(
            state = XPeachCloudPreviewFixtures.richBoundContent,
            actions = XPeachCloudPreviewFixtures.previewNoOpActions,
            profileGeneration = 1L,
            cloudGeneration = 1L,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, name = "云账号-已绑定深色")
@Composable
private fun XPeachCloudBoundDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        XPeachCloudAccountScreenContent(
            state = XPeachCloudPreviewFixtures.richBoundContent,
            actions = XPeachCloudPreviewFixtures.previewNoOpActions,
            profileGeneration = 1L,
            cloudGeneration = 1L,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "云账号-200%字号")
@Composable
private fun XPeachCloudFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        XPeachCloudAccountScreenContent(
            state = XPeachCloudPreviewFixtures.richBoundContent,
            actions = XPeachCloudPreviewFixtures.previewNoOpActions,
            profileGeneration = 1L,
            cloudGeneration = 1L,
            onBack = {}
        )
    }
}
