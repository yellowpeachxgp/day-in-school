package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.campusgraph.CampusGraphProvenance
import cn.edu.haut.campus.core.model.GeoPoint
import java.time.Instant

/** 设施状态的契约 metric。TTL 与 CT-04/OpenAPI v1 固定值保持一致，客户端不得自行发明时长。 */
enum class FacilityStatusMetric(
    val wireName: String,
    val ttlSeconds: Int,
    val label: String,
) {
    ACCESS("ACCESS", 7200, "开放/通行"),
    OPERATION("OPERATION", 86400, "设备运行"),
    OCCUPANCY("OCCUPANCY", 1800, "占用/拥挤"),
    SAFETY("SAFETY", 3600, "安全");

    companion object {
        fun fromWire(value: String): FacilityStatusMetric =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知设施状态 metric: " + value)
    }
}

enum class FacilityObservationState(val wireName: String, val metric: FacilityStatusMetric, val label: String) {
    OPEN("OPEN", FacilityStatusMetric.ACCESS, "开放"),
    CLOSED("CLOSED", FacilityStatusMetric.ACCESS, "关闭"),
    RESTRICTED("RESTRICTED", FacilityStatusMetric.ACCESS, "受限"),
    WORKING("WORKING", FacilityStatusMetric.OPERATION, "可用"),
    DEGRADED("DEGRADED", FacilityStatusMetric.OPERATION, "降级"),
    OUT_OF_SERVICE("OUT_OF_SERVICE", FacilityStatusMetric.OPERATION, "停用"),
    QUIET("QUIET", FacilityStatusMetric.OCCUPANCY, "空闲"),
    MODERATE("MODERATE", FacilityStatusMetric.OCCUPANCY, "适中"),
    CROWDED("CROWDED", FacilityStatusMetric.OCCUPANCY, "拥挤"),
    FULL("FULL", FacilityStatusMetric.OCCUPANCY, "已满"),
    SAFE("SAFE", FacilityStatusMetric.SAFETY, "安全"),
    HAZARD("HAZARD", FacilityStatusMetric.SAFETY, "危险");

    companion object {
        fun fromWire(value: String): FacilityObservationState =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知设施观测状态: " + value)
    }
}

enum class FacilityEffectiveState(val wireName: String, val label: String) {
    OPEN("OPEN", "开放"),
    CLOSED("CLOSED", "关闭"),
    RESTRICTED("RESTRICTED", "受限"),
    WORKING("WORKING", "可用"),
    DEGRADED("DEGRADED", "降级"),
    OUT_OF_SERVICE("OUT_OF_SERVICE", "停用"),
    QUIET("QUIET", "空闲"),
    MODERATE("MODERATE", "适中"),
    CROWDED("CROWDED", "拥挤"),
    FULL("FULL", "已满"),
    SAFE("SAFE", "安全"),
    HAZARD("HAZARD", "危险"),
    CONTESTED("CONTESTED", "有分歧"),
    UNKNOWN("UNKNOWN", "未知");

    companion object {
        fun fromWire(value: String): FacilityEffectiveState =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知设施聚合状态: " + value)
    }
}

enum class FacilityUnknownReason(val wireName: String, val label: String) {
    NO_REPORTS("NO_REPORTS", "暂无上报"),
    ALL_EXPIRED("ALL_EXPIRED", "上报已过期"),
    ALL_EXCLUDED("ALL_EXCLUDED", "上报被审核排除");

    companion object {
        fun fromWire(value: String): FacilityUnknownReason =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知 UNKNOWN 原因: " + value)
    }
}

enum class FacilityStatusProvenanceKind(val wireName: String, val label: String) {
    USER_REPORTED("USER_REPORTED", "用户上报"),
    NO_DATA("NO_DATA", "无近期数据");

    companion object {
        fun fromWire(value: String): FacilityStatusProvenanceKind =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知设施状态来源: " + value)
    }
}

enum class FacilityStatusFreshness(val wireName: String) {
    FRESH("FRESH"),
    STALE("STALE"),
    UNKNOWN("UNKNOWN");

    companion object {
        fun fromWire(value: String): FacilityStatusFreshness =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知设施状态新鲜度: " + value)
    }
}

data class FacilityStatusDivergence(
    val state: FacilityObservationState,
    val reportCount: Int,
    val reporterCount: Int,
    val latestObservedAt: Instant,
) {
    init {
        require(reportCount > 0) { "分歧状态 reportCount 必须为正" }
        require(reporterCount > 0) { "分歧状态 reporterCount 必须为正" }
    }

    /** 该分歧状态自身最晚仍可支持当前真相的时刻；不得使用聚合一刀切的最晚 expires_at。 */
    fun expiresAt(metric: FacilityStatusMetric): Instant = latestObservedAt.plusSeconds(metric.ttlSeconds.toLong())
}

/**
 * 单个地点+metric 的聚合视图。officialRealtimeStatus 是诚实边界哨兵：
 * v1 永远没有官方实时数据，UI 不得把它渲染成设备直连、实时占用或校方确认。
 */
data class FacilityPlaceStatus(
    val placeRef: String,
    val schoolId: String,
    val campusId: String,
    val placeType: String,
    val metric: FacilityStatusMetric,
    val effectiveState: FacilityEffectiveState,
    val divergentStates: List<FacilityStatusDivergence>,
    val activeReportCount: Int,
    val reporterCount: Int,
    val latestReportedAt: Instant?,
    val expiresAt: Instant?,
    val ttlSeconds: Int,
    val aggregationRevision: Long,
    val aggregationAlgorithm: String,
    val unknownReason: FacilityUnknownReason?,
    val provenanceKind: FacilityStatusProvenanceKind,
    val provenanceFreshness: FacilityStatusFreshness,
    val provenanceSourceCount: Int,
    val provenanceLatestReportedAt: Instant?,
    val officialRealtimeStatus: Boolean = false,
) {
    init {
        require(!officialRealtimeStatus) { "设施雷达 v1 不允许声称官方实时状态" }
        require(activeReportCount >= 0 && reporterCount >= 0 && provenanceSourceCount >= 0) { "聚合计数不能为负" }
        require(ttlSeconds == metric.ttlSeconds) { "TTL 必须等于契约固定值" }
        require(aggregationAlgorithm == "LATEST_PER_REPORTER_ANY_DIVERGENCE_CONTESTED_V1") { "未知设施聚合算法" }
        require(placeType in setOf("campus", "building", "floor", "room", "facility", "entrance", "indoor_node")) { "未知契约地点类型" }
        require(aggregationRevision >= 0L) { "聚合版本无效" }
        require(divergentStates.all { it.state.metric == metric }) { "分歧状态与指标不匹配" }
        require(divergentStates.distinctBy { it.state }.size == divergentStates.size) { "分歧状态重复" }
        if (effectiveState != FacilityEffectiveState.CONTESTED && effectiveState != FacilityEffectiveState.UNKNOWN) {
            require(FacilityObservationState.fromWire(effectiveState.wireName).metric == metric) { "状态与指标不匹配" }
        }
        if (effectiveState == FacilityEffectiveState.CONTESTED) {
            require(divergentStates.size >= 2) { "CONTESTED 必须保留至少两个分歧状态" }
        }
        if (effectiveState == FacilityEffectiveState.UNKNOWN) {
            require(unknownReason != null) { "UNKNOWN 必须显式携带 unknownReason，禁止静默未知" }
        } else {
            require(unknownReason == null) { "非 UNKNOWN 不得携带 unknownReason" }
        }
    }

    /**
     * 缓存或页面停留期间跨过 expires_at 后，旧证据立即失去当前性。
     * 本地投影只把当前真相降为 UNKNOWN，不改写历史观测，也不伪造服务端新聚合 revision。
     * 部分分歧过期时，状态可以按各状态自身 TTL 剪枝；但 reportCount/reporterCount 仍是云端快照峰值，
     * 不得被客户端伪装成剪枝后的实时精确计数。
     */
    fun projectedAt(now: Instant): FacilityPlaceStatus {
        if (effectiveState == FacilityEffectiveState.UNKNOWN) return this
        if (expiresAt == null || !expiresAt.isAfter(now) || latestReportedAt == null ||
            provenanceKind != FacilityStatusProvenanceKind.USER_REPORTED ||
            provenanceFreshness != FacilityStatusFreshness.FRESH || activeReportCount == 0 || reporterCount == 0
        ) return expiredProjection()
        if (effectiveState == FacilityEffectiveState.CONTESTED) {
            val active = divergentStates.filter { it.expiresAt(metric).isAfter(now) }
            if (active.size == divergentStates.size) return this
            if (active.size >= 2) {
                // 只剪枝状态；计数保持云端聚合快照，因为契约没有每个底层报告的逐一过期时间，
                // 客户端无法把旧 report_count/reporter_count 重算成当前精确值。
                return copy(divergentStates = active)
            }
            if (active.size == 1) {
                val sole = active.single()
                return copy(
                    effectiveState = FacilityEffectiveState.fromWire(sole.state.wireName),
                    divergentStates = emptyList(),
                    expiresAt = sole.expiresAt(metric),
                    unknownReason = null,
                    provenanceFreshness = FacilityStatusFreshness.FRESH,
                )
            }
            return expiredProjection()
        }
        return this
    }

    private fun expiredProjection(): FacilityPlaceStatus = copy(
        effectiveState = FacilityEffectiveState.UNKNOWN,
        divergentStates = emptyList(),
        activeReportCount = 0,
        reporterCount = 0,
        unknownReason = FacilityUnknownReason.ALL_EXPIRED,
        provenanceFreshness = FacilityStatusFreshness.UNKNOWN,
    )
}

enum class FacilityReportKind(val wireName: String) {
    OBSERVATION("OBSERVATION"),
    CORRECTION("CORRECTION");

    companion object {
        fun fromWire(value: String): FacilityReportKind =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知上报类型: " + value)
    }
}

enum class FacilityModerationState(val wireName: String, val label: String) {
    VISIBLE("VISIBLE", "可见"),
    UNDER_REVIEW("UNDER_REVIEW", "审核中"),
    EXCLUDED_INCORRECT("EXCLUDED_INCORRECT", "已排除：不准确"),
    EXCLUDED_ABUSE("EXCLUDED_ABUSE", "已排除：滥用");

    companion object {
        fun fromWire(value: String): FacilityModerationState =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知审核状态: " + value)
    }
}

/** 追加式上报历史。更正只通过 correctsReportId 链接，绝不改写原观测。 */
data class FacilityPlaceReport(
    val reportId: String,
    val placeRef: String,
    val schoolId: String,
    val campusId: String,
    val placeType: String,
    val metric: FacilityStatusMetric,
    val state: FacilityObservationState,
    val observedAt: Instant,
    val reportedAt: Instant,
    val expiresAt: Instant,
    val ttlSeconds: Int,
    val reportKind: FacilityReportKind,
    val correctsReportId: String?,
    val correctedByReportIds: List<String>,
    val reporterAlias: String,
    val isOwnReport: Boolean,
    val note: String?,
    val moderationState: FacilityModerationState,
    val aggregationEligible: Boolean,
) {
    init {
        require(reportId.isNotBlank()) { "reportId 不能为空" }
        require(placeType in setOf("campus", "building", "floor", "room", "facility", "entrance", "indoor_node")) { "未知契约地点类型" }
        require(ttlSeconds == metric.ttlSeconds) { "上报 TTL 与 metric 不一致" }
        if (reportKind == FacilityReportKind.CORRECTION) {
            require(!correctsReportId.isNullOrBlank()) { "CORRECTION 必须链接被纠正上报" }
        } else {
            require(correctsReportId == null) { "OBSERVATION 不允许 correctsReportId" }
        }
    }

    fun isExpiredAt(now: Instant): Boolean =
        !expiresAt.isAfter(now) || !observedAt.plusSeconds(metric.ttlSeconds.toLong()).isAfter(now)
}

data class FacilityStatusSubscription(
    val subscriptionId: String,
    val schoolId: String,
    val placeRef: String?,
    val metrics: Set<FacilityStatusMetric>,
    val deliveryChannel: String,
    val status: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val cancelledAt: Instant?,
) {
    val active: Boolean get() = status == "ACTIVE" && cancelledAt == null

    init {
        require(deliveryChannel == "IN_APP_NOTIFICATION") { "未知设施订阅投递通道" }
    }
}

/** 从 Campus Graph/数据包投影出的设施目录卡片。 */
data class FacilityCatalogEntry(
    val placeRef: String,
    val name: String,
    val typeKey: String,
    val typeLabel: String,
    val campusId: String,
    val campusName: String?,
    val buildingName: String?,
    val floorLabel: String?,
    val roomName: String?,
    val locationLabel: String,
    val location: GeoPoint?,
    val openingHours: String?,
    val capabilities: Set<String>,
    val priceLabel: String?,
    val paymentLabel: String?,
    val instructions: String?,
    val catalogItemCount: Int,
    val provenance: CampusGraphProvenance,
    val previousPlaceRefs: Set<String> = emptySet(),
    val catalogVersion: String? = null,
    val catalogWarning: String? = null,
    val buildingRef: String? = null,
    val bootstrap: Boolean = false,
) {
    val placeType: String get() = placeRef.split('/').getOrNull(2).orEmpty()

    fun matches(school: String, campus: String, type: String): Boolean =
        provenance.provenance.schoolId.value == school && campusId == campus && placeType == type &&
            placeRef.startsWith("$school/$campus/$type/")

    fun canQuery(school: String): Boolean = catalogWarning == null && matches(school, campusId, placeType) &&
        placeRef.length <= 256 && wireRef.matches(placeRef)

    companion object {
        private val wireRef = Regex(
            "[A-Za-z0-9_-]{1,128}/[A-Za-z0-9_-]{1,128}/(campus|building|floor|room|facility|entrance|indoor_node)/[A-Za-z0-9][A-Za-z0-9._:-]{0,127}"
        )
    }
}

enum class FacilityTimerKind(val wireName: String, val label: String, val defaultMinutes: Int) {
    WASHING("WASHING", "洗衣", 35),
    DRYING("DRYING", "烘干", 60),
    CHARGING("CHARGING", "充电", 120),
    CUSTOM("CUSTOM", "自定义", 30);

    companion object {
        fun fromWire(value: String): FacilityTimerKind =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知设施计时类型: " + value)
    }
}

enum class FacilityTimerStatus(val wireName: String) {
    ACTIVE("ACTIVE"),
    COMPLETED("COMPLETED"),
    CANCELLED("CANCELLED");

    companion object {
        fun fromWire(value: String): FacilityTimerStatus =
            entries.firstOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("未知设施计时状态: " + value)
    }
}

/** 投递前记为 PUBLISHING，系统接受或有系统回执后才记为 PUBLISHED。 */
enum class FacilityTimerReminder { NONE, PENDING, PUBLISHING, PUBLISHED }

/** 用户手动启动的设施使用计时；它绝不是设备剩余运行时间或排队预测。 */
data class FacilityTimer(
    val timerId: String,
    val placeRef: String,
    val facilityName: String,
    val kind: FacilityTimerKind,
    val durationMinutes: Int,
    val startedAtEpochMs: Long,
    val dueAtEpochMs: Long,
    val status: FacilityTimerStatus,
    val completedAtEpochMs: Long? = null,
    val cancelledAtEpochMs: Long? = null,
    val reminder: FacilityTimerReminder = FacilityTimerReminder.NONE,
) {
    init {
        require(timerId.isNotBlank()) { "timerId 不能为空" }
        require(placeRef.isNotBlank()) { "计时必须绑定设施 placeRef" }
        require(durationMinutes in 1..720) { "设施计时时长必须在 1..720 分钟" }
        require(dueAtEpochMs > startedAtEpochMs) { "计时结束时间必须晚于开始时间" }
    }

    fun isDue(nowEpochMs: Long): Boolean = status == FacilityTimerStatus.ACTIVE && dueAtEpochMs <= nowEpochMs
}
