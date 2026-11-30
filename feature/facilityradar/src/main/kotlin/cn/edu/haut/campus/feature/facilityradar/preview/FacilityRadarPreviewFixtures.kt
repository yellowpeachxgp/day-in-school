package cn.edu.haut.campus.feature.facilityradar.preview

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.feature.facilityradar.FacilityReminderAvailability
import cn.edu.haut.campus.feature.facilityradar.state.FacilityMetricStatusUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarDetailUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarItemUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiState
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarViewMode
import cn.edu.haut.campus.feature.facilityradar.state.FacilityReportUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityTimerUi
import cn.edu.haut.campus.feature.facilityradar.ui.FacilityRadarScreen

/** W4-10 设施雷达骨架 UI 状态夹具；覆盖阶段 S 完整 11 态矩阵。 */
object FacilityRadarPreviewFixtures {
    private val operationStatus = FacilityMetricStatusUi(
        metric = "OPERATION",
        metricLabel = "设备运行",
        stateLabel = "可用",
        freshnessLabel = "TTL 内",
        reportCountLabel = "2 条 / 2 人",
        expiryLabel = "有效至 11-29 18:00",
        divergenceLabel = null,
        unknownReasonLabel = null,
        provenanceLabel = "用户上报 · 非官方实时",
        contested = false,
        unknown = false,
    )
    private val occupancyContested = FacilityMetricStatusUi(
        metric = "OCCUPANCY",
        metricLabel = "占用/拥挤",
        stateLabel = "有分歧",
        freshnessLabel = "TTL 内",
        reportCountLabel = "3 条 / 3 人",
        expiryLabel = "有效至 11-28 19:00",
        divergenceLabel = "空闲 1 条/1 人；拥挤 2 条/2 人",
        unknownReasonLabel = null,
        provenanceLabel = "用户上报 · 非官方实时",
        contested = true,
        unknown = false,
    )
    private val unknownStatus = FacilityMetricStatusUi(
        metric = "ACCESS",
        metricLabel = "开放/通行",
        stateLabel = "未知",
        freshnessLabel = "未知",
        reportCountLabel = "0 条 / 0 人",
        expiryLabel = "无未过期上报",
        divergenceLabel = null,
        unknownReasonLabel = "上报已过期",
        provenanceLabel = "无近期数据 · 非官方实时",
        contested = false,
        unknown = true,
    )
    private val washer = FacilityRadarItemUi(
        placeRef = "haut/lianhuajie/facility/washer-preview",
        name = "洗衣房 1 号机",
        typeLabel = "洗衣机",
        locationLabel = "莲花街校区 · 学生公寓 1 层",
        capabilityLabels = listOf("洗衣"),
        openingHours = "06:00–23:00",
        priceLabel = "价格待核验",
        paymentLabel = "支付方式待核验",
        instructions = "使用后请及时取衣",
        provenanceLabel = "DATA_PACKAGE · 未经官方实时核验",
        favorite = true,
        subscribed = true,
        statuses = listOf(operationStatus, unknownStatus),
        primaryStatusLabel = "设备运行：可用",
        primaryContested = false,
        primaryUnknown = false,
        cloudUnverifiable = false,
        activeTimer = FacilityTimerUi("timer-preview", "洗衣房 1 号机 · 洗衣（手动计时）", "11-28 19:05 到时", true),
        mapX = 0.32f,
        mapY = 0.42f,
    )
    private val studyRoom = washer.copy(
        placeRef = "haut/lianhuajie/facility/study-preview",
        name = "自习空间 3101",
        typeLabel = "学习空间",
        capabilityLabels = listOf("无障碍"),
        favorite = false,
        subscribed = false,
        statuses = listOf(occupancyContested),
        primaryStatusLabel = "占用/拥挤：有分歧",
        primaryContested = true,
        primaryUnknown = false,
        activeTimer = null,
        mapX = 0.62f,
        mapY = 0.35f,
    )
    private val sampleReports = listOf(
        FacilityReportUi(
            reportId = "3fa85f64-5717-4562-b3fc-2c963f66afa6",
            stateLabel = "设备运行：停用",
            timeLabel = "观测 11-28 18:00 · 上报 11-28 18:02",
            kindLabel = "观测上报",
            moderationLabel = "可见",
            reporterLabel = "校园同学A",
            correctionLabel = "被 1 条纠错引用",
            note = "屏幕显示故障",
            canCorrect = true,
            canFlag = true,
        ),
        FacilityReportUi(
            reportId = "7fa85f64-5717-4562-b3fc-2c963f66afa6",
            stateLabel = "设备运行：可用",
            timeLabel = "观测 11-28 18:20 · 上报 11-28 18:21",
            kindLabel = "追加纠错",
            moderationLabel = "可见",
            reporterLabel = "我（校园同学B）",
            correctionLabel = "纠正 3fa85f64",
            note = "已恢复",
            canCorrect = true,
            canFlag = false,
        ),
    )
    private val content = FacilityRadarUiState(
        status = FacilityRadarStatus.CONTENT,
        viewMode = FacilityRadarViewMode.LIST,
        entries = listOf(washer, studyRoom),
        selectedPlaceRef = washer.placeRef,
        detail = FacilityRadarDetailUi(
            placeRef = washer.placeRef,
            subscriptionId = "subscription-preview",
            subscriptionLabel = "已订阅 4 类状态",
            reports = sampleReports,
        ),
        availableTypes = listOf("washer" to "洗衣机", "study" to "学习空间"),
        availableCapabilities = listOf("laundry" to "洗衣", "accessible" to "无障碍"),
        timers = listOfNotNull(washer.activeTimer),
    )

    val states: Map<FacilityRadarStatus, FacilityRadarUiState> = linkedMapOf(
        FacilityRadarStatus.LOADING to content.copy(status = FacilityRadarStatus.LOADING, entries = emptyList(), detail = null),
        FacilityRadarStatus.EMPTY to content.copy(status = FacilityRadarStatus.EMPTY, entries = emptyList(), selectedPlaceRef = null, detail = null),
        FacilityRadarStatus.CONTENT to content,
        FacilityRadarStatus.PARTIAL to content.copy(status = FacilityRadarStatus.PARTIAL, errorMessage = "订阅状态不可用（预览）"),
        FacilityRadarStatus.STALE to content.copy(status = FacilityRadarStatus.STALE, notice = "状态快照可能陈旧；TTL 过期仍显示未知（预览）"),
        FacilityRadarStatus.ERROR_RETRYABLE to content.copy(status = FacilityRadarStatus.ERROR_RETRYABLE, errorMessage = "校园云暂时不可用（预览）"),
        FacilityRadarStatus.ERROR_TERMINAL to content.copy(status = FacilityRadarStatus.ERROR_TERMINAL, errorMessage = "云端响应不符合设施雷达契约（预览）"),
        FacilityRadarStatus.NEEDS_PERMISSION to content.copy(
            status = FacilityRadarStatus.NEEDS_PERMISSION,
            errorMessage = "当前账号没有设施状态权限（预览）",
            reminderAvailability = FacilityReminderAvailability.NOTIFICATIONS_DISABLED,
        ),
        FacilityRadarStatus.NEEDS_LOGIN to content.copy(status = FacilityRadarStatus.NEEDS_LOGIN, errorMessage = "需要登录校园云账号（预览）"),
        FacilityRadarStatus.OFFLINE to content.copy(status = FacilityRadarStatus.OFFLINE, errorMessage = "网络不可用（预览）"),
        FacilityRadarStatus.UNSUPPORTED to content.copy(status = FacilityRadarStatus.UNSUPPORTED, errorMessage = "当前学校暂无 Campus Graph 设施目录（预览）"),
    )

    fun stateFor(status: FacilityRadarStatus): FacilityRadarUiState = states.getValue(status)
}

@Composable
internal fun FacilityRadarPreviewHarness(state: FacilityRadarUiState) {
    HautCampusTheme(
        darkTheme = false,
        themeMode = "LIGHT",
        uiDesignStyleKey = "FLUTTER_M3",
        dynamicColor = false,
        themePaletteKey = "HAUT_BLUE",
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            FacilityRadarScreen(state = state, onAction = {})
        }
    }
}

@Preview(name = "设施雷达 Content", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun FacilityRadarContentPreview() {
    FacilityRadarPreviewHarness(FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.CONTENT))
}

@Preview(name = "设施雷达 Empty", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun FacilityRadarEmptyPreview() {
    FacilityRadarPreviewHarness(FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.EMPTY))
}

@Preview(name = "设施雷达 NeedsLogin", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun FacilityRadarNeedsLoginPreview() {
    FacilityRadarPreviewHarness(FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.NEEDS_LOGIN))
}
