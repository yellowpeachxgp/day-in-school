package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.community.CommunityEnvelope
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Instant
import java.time.OffsetDateTime

/** CT-04 place-status envelope 的设施雷达边界解析器；未知契约形状 fail-closed，不用默认值冒充事实。 */
object FacilityPlaceStatusContract {

    fun parseStatusViews(envelope: CommunityEnvelope): List<FacilityPlaceStatus> {
        val data = envelope.data?.asArrOrNull ?: throw IllegalArgumentException("PlaceStatusQueryEnvelope data 必须是数组")
        return data.items.map { parseStatusView(it.asObjOrNull ?: throw IllegalArgumentException("PlaceStatusView 必须是对象")) }
    }

    fun parseReports(envelope: CommunityEnvelope): List<FacilityPlaceReport> {
        val data = envelope.data?.asArrOrNull ?: throw IllegalArgumentException("PlaceStatusReportListEnvelope data 必须是数组")
        return data.items.map { parseReport(it.asObjOrNull ?: throw IllegalArgumentException("PlaceStatusReport 必须是对象")) }
    }

    fun parseReport(envelope: CommunityEnvelope): FacilityPlaceReport {
        val data = envelope.data?.asObjOrNull ?: throw IllegalArgumentException("PlaceStatusReportEnvelope data 必须是对象")
        return parseReport(data)
    }

    fun parseSubscriptions(envelope: CommunityEnvelope): List<FacilityStatusSubscription> {
        val data = envelope.data?.asArrOrNull ?: throw IllegalArgumentException("PlaceStatusSubscriptionListEnvelope data 必须是数组")
        return data.items.map { parseSubscription(it.asObjOrNull ?: throw IllegalArgumentException("PlaceStatusSubscription 必须是对象")) }
    }

    fun parseSubscription(envelope: CommunityEnvelope): FacilityStatusSubscription {
        val data = envelope.data?.asObjOrNull ?: throw IllegalArgumentException("PlaceStatusSubscriptionEnvelope data 必须是对象")
        return parseSubscription(data)
    }

    fun nextCursor(envelope: CommunityEnvelope): String? = envelope.meta.str("next_cursor")?.takeIf { it.isNotBlank() }

    private fun parseStatusView(obj: JsonValue.Obj): FacilityPlaceStatus {
        val metric = FacilityStatusMetric.fromWire(obj.requiredString("metric"))
        val provenance = obj.requiredObj("provenance")
        return FacilityPlaceStatus(
            placeRef = obj.requiredString("place_ref"),
            schoolId = obj.requiredString("school_id"),
            campusId = obj.requiredString("campus_id"),
            placeType = obj.requiredString("place_type"),
            metric = metric,
            effectiveState = FacilityEffectiveState.fromWire(obj.requiredString("effective_state")),
            divergentStates = obj.requiredArray("divergent_states").map { item ->
                val divergence = item.asObjOrNull ?: throw IllegalArgumentException("divergent_states 条目必须是对象")
                FacilityStatusDivergence(
                    state = FacilityObservationState.fromWire(divergence.requiredString("state")),
                    reportCount = divergence.requiredInt("report_count"),
                    reporterCount = divergence.requiredInt("reporter_count"),
                    latestObservedAt = parseInstant(divergence.requiredString("latest_observed_at")),
                )
            },
            activeReportCount = obj.requiredInt("active_report_count"),
            reporterCount = obj.requiredInt("reporter_count"),
            latestReportedAt = obj.requiredNullableString("latest_reported_at")?.let(::parseInstant),
            expiresAt = obj.requiredNullableString("expires_at")?.let(::parseInstant),
            ttlSeconds = obj.requiredInt("ttl_seconds"),
            aggregationRevision = obj.requiredLong("aggregation_revision"),
            aggregationAlgorithm = obj.requiredString("aggregation_algorithm"),
            unknownReason = obj.requiredNullableString("unknown_reason")?.let(FacilityUnknownReason::fromWire),
            provenanceKind = FacilityStatusProvenanceKind.fromWire(provenance.requiredString("kind")),
            provenanceFreshness = FacilityStatusFreshness.fromWire(provenance.requiredString("freshness")),
            provenanceSourceCount = provenance.requiredInt("source_count"),
            provenanceLatestReportedAt = provenance.requiredNullableString("latest_reported_at")?.let(::parseInstant),
            officialRealtimeStatus = false,
        )
    }

    private fun parseReport(obj: JsonValue.Obj): FacilityPlaceReport {
        val metric = FacilityStatusMetric.fromWire(obj.requiredString("metric"))
        val state = FacilityObservationState.fromWire(obj.requiredString("state"))
        require(state.metric == metric) { "上报 state 与 metric 不匹配" }
        return FacilityPlaceReport(
            reportId = obj.requiredString("report_id"),
            placeRef = obj.requiredString("place_ref"),
            schoolId = obj.requiredString("school_id"),
            campusId = obj.requiredString("campus_id"),
            placeType = obj.requiredString("place_type"),
            metric = metric,
            state = state,
            observedAt = parseInstant(obj.requiredString("observed_at")),
            reportedAt = parseInstant(obj.requiredString("reported_at")),
            expiresAt = parseInstant(obj.requiredString("expires_at")),
            ttlSeconds = obj.requiredInt("ttl_seconds"),
            reportKind = FacilityReportKind.fromWire(obj.requiredString("report_kind")),
            correctsReportId = obj.requiredNullableString("corrects_report_id"),
            correctedByReportIds = obj.requiredArray("corrected_by_report_ids").map { it.stringOrNull() ?: throw IllegalArgumentException("corrected_by_report_ids 必须是字符串数组") },
            reporterAlias = obj.requiredString("reporter_alias"),
            isOwnReport = obj.requiredBoolean("is_own_report"),
            note = obj.requiredNullableString("note"),
            moderationState = FacilityModerationState.fromWire(obj.requiredString("moderation_state")),
            aggregationEligible = obj.requiredBoolean("aggregation_eligible"),
        )
    }

    private fun parseSubscription(obj: JsonValue.Obj): FacilityStatusSubscription {
        val target = obj.requiredObj("target")
        val targetType = target.requiredString("type")
        require(targetType == "PLACE" || targetType == "AREA") { "未知订阅目标类型: " + targetType }
        if (targetType == "PLACE") {
            target.requiredString("place_ref")
            require(!target.fields.containsKey("bbox")) { "PLACE 订阅目标不允许 bbox" }
        } else {
            target.requiredObj("bbox")
            require(!target.fields.containsKey("place_ref")) { "AREA 订阅目标不允许 place_ref" }
        }
        val metrics = obj.requiredArray("metrics").map { item ->
            FacilityStatusMetric.fromWire(item.stringOrNull() ?: throw IllegalArgumentException("metrics 必须是字符串数组"))
        }.toSet()
        val status = obj.requiredString("status")
        require(status == "ACTIVE" || status == "CANCELLED") { "未知订阅状态: " + status }
        return FacilityStatusSubscription(
            subscriptionId = obj.requiredString("subscription_id"),
            schoolId = obj.requiredString("school_id"),
            placeRef = target.nullableString("place_ref"),
            metrics = metrics,
            deliveryChannel = obj.requiredString("delivery_channel"),
            status = status,
            createdAt = parseInstant(obj.requiredString("created_at")),
            updatedAt = parseInstant(obj.requiredString("updated_at")),
            cancelledAt = obj.requiredNullableString("cancelled_at")?.let(::parseInstant),
        )
    }

    fun parseInstant(raw: String): Instant = runCatching { Instant.parse(raw) }.getOrElse {
        runCatching { OffsetDateTime.parse(raw).toInstant() }.getOrElse { error ->
            throw IllegalArgumentException("ISO date-time 无法解析: " + raw, error)
        }
    }

    private fun JsonValue.Obj.requiredObj(key: String): JsonValue.Obj =
        fields[key]?.asObjOrNull ?: throw IllegalArgumentException("缺少对象字段: " + key)

    private fun JsonValue.Obj.requiredArray(key: String): List<JsonValue> =
        fields[key]?.asArrOrNull?.items ?: throw IllegalArgumentException("缺少数组字段: " + key)

    private fun JsonValue.Obj.requiredString(key: String): String =
        fields[key]?.stringOrNull()?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("缺少字符串字段: " + key)

    private fun JsonValue.Obj.nullableString(key: String): String? =
        fields[key]?.stringOrNull()?.takeIf { it.isNotBlank() }

    private fun JsonValue.Obj.requiredNullableString(key: String): String? {
        val value = fields[key] ?: throw IllegalArgumentException("缺少可空字符串字段: " + key)
        if (value == JsonValue.Null) return null
        return value.stringOrNull()?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("可空字符串字段类型错误: " + key)
    }

    private fun JsonValue.Obj.requiredInt(key: String): Int =
        (fields[key] as? JsonValue.Num)?.literal?.toIntOrNull() ?: throw IllegalArgumentException("缺少整数字段: " + key)

    private fun JsonValue.Obj.requiredLong(key: String): Long =
        (fields[key] as? JsonValue.Num)?.literal?.toLongOrNull() ?: throw IllegalArgumentException("缺少长整数字段: " + key)

    private fun JsonValue.Obj.requiredBoolean(key: String): Boolean =
        (fields[key] as? JsonValue.Bool)?.value ?: throw IllegalArgumentException("缺少布尔字段: " + key)
}
