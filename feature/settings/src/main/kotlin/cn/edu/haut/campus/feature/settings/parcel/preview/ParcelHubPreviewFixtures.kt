package cn.edu.haut.campus.feature.settings.parcel.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.campusservices.XiaomiApiSimpleResult
import cn.edu.haut.campus.core.campusservices.XiaomiTrackPoint
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.ParcelPickupResult
import cn.edu.haut.campus.core.database.ParcelPickupUndo
import cn.edu.haut.campus.core.database.ParcelSyncResult
import cn.edu.haut.campus.core.database.ParcelSyncSource
import cn.edu.haut.campus.core.database.ParcelSyncStatus
import cn.edu.haut.campus.core.database.StationPickup
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.parcel.state.ParcelHubUiAction
import cn.edu.haut.campus.feature.settings.parcel.state.ParcelHubUiState
import cn.edu.haut.campus.feature.settings.parcel.ui.ParcelHubScreenContent
import cn.edu.haut.campus.feature.settings.parcel.ui.StationPickupDialog
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object ParcelHubPreviewFixtures {
    val loading = ParcelHubUiState(matrix = SettingsUiMatrix.Loading)
    val empty = ParcelHubUiState(matrix = SettingsUiMatrix.Empty)
    val content = ParcelHubUiState(matrix = SettingsUiMatrix.Content)
    val partial = ParcelHubUiState(matrix = SettingsUiMatrix.Partial)
    val stale = ParcelHubUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = ParcelHubUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = ParcelHubUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = ParcelHubUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = ParcelHubUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = ParcelHubUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = ParcelHubUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, ParcelHubUiState> = linkedMapOf(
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
    val sampleReadyParcel = ParcelItemEntity(
        id = "preview-parcel-1",
        trackingNumber = "SF00000000101",
        carrierCode = "SF",
        carrierName = "顺丰速运",
        status = "READY_FOR_PICKUP",
        pickupCode = "12-3-4567",
        stationName = "北苑菜鸟驿站",
        itemTitle = "专业教材与参考书",
        estimatedDeliveryText = "已入库北苑菜鸟驿站，请凭取件码自提",
        sourcesJson = "[]",
        fieldProvenanceJson = "{}",
        checkpointsJson = "[]",
        createdAtEpochMillis = 1_760_000_000_000L,
        updatedAtEpochMillis = 1_760_010_000_000L
    )

    val sampleTransitParcel = ParcelItemEntity(
        id = "preview-parcel-2",
        trackingNumber = "JD00000000202",
        carrierCode = "JD",
        carrierName = "京东物流",
        status = "IN_TRANSIT",
        pickupCode = null,
        stationName = null,
        itemTitle = "实验耗材配件",
        estimatedDeliveryText = "快件已到达郑州高新分拣中心",
        sourcesJson = "[]",
        fieldProvenanceJson = "{}",
        checkpointsJson = "[]",
        createdAtEpochMillis = 1_760_000_000_000L,
        updatedAtEpochMillis = 1_760_020_000_000L
    )

    val richContent = ParcelHubUiState(
        matrix = SettingsUiMatrix.Content,
        parcels = listOf(sampleReadyParcel, sampleTransitParcel),
        syncHistory = listOf(
            ParcelSyncResult(ParcelSyncSource.XIAOMI, ParcelSyncStatus.SUCCESS, 1, 1_760_010_000_000L),
            ParcelSyncResult(ParcelSyncSource.CLOUD, ParcelSyncStatus.FAILED, null, null)
        )
    )

    val previewNoOpActions: ParcelHubUiAction = object : ParcelHubUiAction {
        override suspend fun ensureDefaultReferencePluginsInstalled() = Unit
        override fun getXiaomiAccounts(): List<XiaomiAccountCredential> = emptyList()
        override suspend fun markParcelPickedUp(parcelId: String) = ParcelPickupResult(1, 0)
        override suspend fun deleteParcelById(parcelId: String) = Unit
        override fun takePickupConfirmation(): StationPickup? = null
        override suspend fun markAllStationParcelsPickedUp(selection: StationPickup) = ParcelPickupResult(selection.items.size, 0)
        override suspend fun undoParcelPickup(receipt: ParcelPickupUndo) = ParcelPickupResult(receipt.count, 0)
        override suspend fun upsertParcelItemFromInput(
            trackingNumberRaw: String,
            carrierName: String,
            providerId: String,
            pickupCodeInput: String?,
            stationNameInput: String?,
            itemTitleInput: String?,
            rawNotificationText: String?
        ): Result<ParcelItemEntity> = Result.success(sampleReadyParcel)

        override suspend fun saveXiaomiAccountFromWebLogin(
            token: String,
            cUserId: String,
            accountId: String,
            detectedPhones: List<String>
        ): Result<XiaomiAccountCredential> = Result.failure(IllegalStateException("preview"))

        override suspend fun removeXiaomiAccount(accountIdOrId: String) = Unit
        override suspend fun refreshParcelSource(source: ParcelSyncSource) =
            ParcelSyncResult(source, ParcelSyncStatus.SUCCESS, 2, 1_760_010_000_000L)
        override suspend fun sendXiaomiPhoneVerificationCode(
            accountIdOrId: String,
            phone: String
        ): Result<XiaomiApiSimpleResult> = Result.success(XiaomiApiSimpleResult(true, 0, "ok", "{}"))
        override suspend fun verifyAndBindXiaomiPhone(
            accountIdOrId: String,
            phone: String,
            verificationCode: String
        ): Result<XiaomiAccountCredential> = Result.failure(IllegalStateException("preview"))
        override suspend fun addXiaomiPhoneDirectly(
            accountIdOrId: String,
            phone: String
        ): Result<XiaomiAccountCredential> = Result.failure(IllegalStateException("preview"))
        override suspend fun unbindXiaomiPhone(
            accountIdOrId: String,
            phone: String
        ): Result<XiaomiAccountCredential> = Result.failure(IllegalStateException("preview"))
        override suspend fun fetchXiaomiParcelDetail(parcelId: String): Result<List<XiaomiTrackPoint>> =
            Result.success(emptyList())
    }
}

@Preview(showBackground = true, name = "快递聚合-浅色")
@Composable
private fun ParcelHubLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        ParcelHubScreenContent(
            state = ParcelHubPreviewFixtures.richContent,
            actions = ParcelHubPreviewFixtures.previewNoOpActions,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, name = "快递聚合-深色")
@Composable
private fun ParcelHubDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        ParcelHubScreenContent(
            state = ParcelHubPreviewFixtures.richContent,
            actions = ParcelHubPreviewFixtures.previewNoOpActions,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "快递聚合-200%字号")
@Composable
private fun ParcelHubFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        ParcelHubScreenContent(
            state = ParcelHubPreviewFixtures.richContent,
            actions = ParcelHubPreviewFixtures.previewNoOpActions,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, name = "同站取件确认")
@Composable
private fun ParcelStationConfirmationPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        val ready = ParcelHubPreviewFixtures.sampleReadyParcel
        val selection = requireNotNull(StationPickup.fromVisible(ready.stationName, listOf(ready)))
        StationPickupDialog(selection, onDismiss = {}, onConfirm = {})
    }
}
