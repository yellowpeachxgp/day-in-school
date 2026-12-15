package cn.edu.haut.campus.feature.settings.dorm.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.campusservices.OnlineUtilityRoomSnapshot
import cn.edu.haut.campus.core.campusservices.UtilityAccountReadResult
import cn.edu.haut.campus.core.campusservices.UtilityDailySample
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.UtilityMeterDomain
import cn.edu.haut.campus.core.model.UtilityOnlineRoomDomain
import cn.edu.haut.campus.core.model.UtilityReadingDomain
import cn.edu.haut.campus.feature.settings.dorm.state.DormElectricityUiAction
import cn.edu.haut.campus.feature.settings.dorm.state.DormElectricityUiState
import cn.edu.haut.campus.feature.settings.dorm.ui.DormElectricityScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object DormElectricityPreviewFixtures {
    val loading = DormElectricityUiState(matrix = SettingsUiMatrix.Loading)
    val empty = DormElectricityUiState(matrix = SettingsUiMatrix.Empty)
    val content = DormElectricityUiState(matrix = SettingsUiMatrix.Content)
    val partial = DormElectricityUiState(matrix = SettingsUiMatrix.Partial)
    val stale = DormElectricityUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = DormElectricityUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = DormElectricityUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = DormElectricityUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = DormElectricityUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = DormElectricityUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = DormElectricityUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, DormElectricityUiState> = linkedMapOf(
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

    private const val SAMPLE_UPDATED_MS = 1_773_811_200_000L

    private const val SAMPLE_DEVICES_JSON = """[
        {"name":"空调照明电表","category":"0","balanceRaw":"42.60度","todayUseRaw":"4.80度","totalBoughtRaw":"320.00度","statusRaw":"正常供电"},
        {"name":"宿舍冷水表","category":"1","balanceRaw":"18.50吨","todayUseRaw":"0.35吨","totalBoughtRaw":"60.00吨","statusRaw":"正常供水"}
    ]"""

    private val sampleRoom = UtilityOnlineRoomDomain(
        roomId = "preview-room-lh-402",
        roomName = "莲花街示例园 3号楼 402",
        campusCode = "LIANHUA",
        devicesJson = SAMPLE_DEVICES_JSON,
        updatedAtEpochMs = SAMPLE_UPDATED_MS,
        failed = false
    )

    private val sampleDailySamples = listOf(
        UtilityDailySample("s1", sampleRoom.roomId, sampleRoom.roomName, "空调照明电表", "2026-03-14", 4.2, "度", SAMPLE_UPDATED_MS - 4 * 86_400_000L),
        UtilityDailySample("s2", sampleRoom.roomId, sampleRoom.roomName, "空调照明电表", "2026-03-15", 5.1, "度", SAMPLE_UPDATED_MS - 3 * 86_400_000L),
        UtilityDailySample("s3", sampleRoom.roomId, sampleRoom.roomName, "空调照明电表", "2026-03-16", 4.6, "度", SAMPLE_UPDATED_MS - 2 * 86_400_000L),
        UtilityDailySample("s4", sampleRoom.roomId, sampleRoom.roomName, "空调照明电表", "2026-03-17", 4.9, "度", SAMPLE_UPDATED_MS - 86_400_000L),
        UtilityDailySample("s5", sampleRoom.roomId, sampleRoom.roomName, "空调照明电表", "2026-03-18", 4.8, "度", SAMPLE_UPDATED_MS)
    )

    private val sampleManualMeter = UtilityMeterDomain(
        id = "preview-meter-1",
        name = "手工空调电表",
        campusName = "莲花街校区",
        roomName = "示例园 3号楼 402",
        unit = "度",
        lowThreshold = 15.0,
        createdAtEpochMs = SAMPLE_UPDATED_MS - 5 * 86_400_000L
    )

    private val sampleManualReadings = listOf(
        UtilityReadingDomain("r1", sampleManualMeter.id, 52.0, 0.0, SAMPLE_UPDATED_MS - 3 * 86_400_000L, "周初抄表"),
        UtilityReadingDomain("r2", sampleManualMeter.id, 46.5, 0.0, SAMPLE_UPDATED_MS - 2 * 86_400_000L, ""),
        UtilityReadingDomain("r3", sampleManualMeter.id, 41.2, 0.0, SAMPLE_UPDATED_MS - 86_400_000L, "")
    )

    val previewActions: DormElectricityUiAction = object : DormElectricityUiAction {
        override fun readUtilityAccountResult(): UtilityAccountReadResult =
            UtilityAccountReadResult.Active(
                plainAccount = "DEMO0001",
                maskedAccount = "DEMO****01",
                accountFingerprint = "preview-fingerprint"
            )
        override suspend fun updateUtilityNotificationConfig(enabled: Boolean?, dailyHour: Int?, lowBalanceThreshold: Float?) = Unit
        override suspend fun sendTestUtilityNotification(nowEpochMs: Long): Boolean = true
        override suspend fun clearUtilityAccountAndOnlineCache() = Unit
        override suspend fun queryOnce(input: String?) = Result.success(emptyList<OnlineUtilityRoomSnapshot>())
        override suspend fun saveAndRefreshOnlineUtilities(rawAccount: String?, allowUnverified: Boolean): Result<List<OnlineUtilityRoomSnapshot>> =
            Result.success(emptyList())
        override suspend fun updateOnlineRoomCampus(roomId: String, campusCode: String?) = Unit
        override suspend fun deleteUtilityMeter(meterId: String) = Unit
        override suspend fun deleteUtilityReading(readingId: String) = Unit
        override suspend fun saveUtilityMeter(name: String, campusName: String, roomName: String, unit: String, lowThreshold: Double) = Unit
        override suspend fun addUtilityReading(meterId: String, value: Double, topUpValue: Double, note: String) = Unit
    }

    val richContent: DormElectricityUiState = DormElectricityUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(
            utilityDailyNotifyEnabled = true,
            utilityDailyNotifyHour = 20,
            utilityLowBalanceThreshold = 15f,
            lastUtilityDailyNotifyDate = "2026-03-18"
        ),
        onlineRooms = listOf(sampleRoom),
        dailySamples = sampleDailySamples,
        meters = listOf(sampleManualMeter),
        readings = sampleManualReadings
    )

    val staleCachedContent: DormElectricityUiState = richContent.copy(
        matrix = SettingsUiMatrix.Stale,
        onlineRooms = listOf(sampleRoom.copy(failed = true))
    )

    val stageNMatrix: Map<String, DormElectricityUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to richContent,
        "partial" to richContent.copy(matrix = SettingsUiMatrix.Partial),
        "stale" to staleCachedContent,
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to richContent.copy(matrix = SettingsUiMatrix.Offline),
        "unsupported" to unsupported
    )
}

@Preview(name = "DormElectricity Content Light", showBackground = true)
@Composable
private fun DormElectricityContentLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        DormElectricityScreenContent(
            state = DormElectricityPreviewFixtures.richContent,
            actions = DormElectricityPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}

@Preview(name = "DormElectricity Content Dark", showBackground = true)
@Composable
private fun DormElectricityContentDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        DormElectricityScreenContent(
            state = DormElectricityPreviewFixtures.richContent,
            actions = DormElectricityPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}

@Preview(name = "DormElectricity Content 200%", showBackground = true)
@Composable
private fun DormElectricityContentFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        DormElectricityScreenContent(
            state = DormElectricityPreviewFixtures.richContent,
            actions = DormElectricityPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}
