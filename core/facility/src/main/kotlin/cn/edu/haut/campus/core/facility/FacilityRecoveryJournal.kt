package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.JsonValue
import java.io.File
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 仅处理已在线复核的订阅与原始聚合。按档案、云身份和订阅分区，文件随协作缓存一起擦除。 */
class FacilityRecoveryJournal(
    filesDir: File,
    private val scope: SchoolAccountScope,
    authority: String
) {
    private val file = File(
        FacilityRadarLocalDirectories.rootForProfile(filesDir, scope.profileId.value),
        "recovery-" + Digests.sha256Hex(scope.schoolId.value, scope.accountId.value, authority) + ".json"
    )

    /** 同一设备同时有多项订阅也只显示一个应用内提醒。只保留活跃订阅的最近版本。 */
    suspend fun reconcile(
        subscriptions: List<FacilityStatusSubscription>,
        snapshots: List<FacilityPlaceStatus>,
        now: Instant
    ): Set<String> = withContext(Dispatchers.IO) {
        synchronized(FacilityLocalIo.lockFor(file)) {
            val prior = FacilityLocalIo.readObject(file)?.fields.orEmpty()
            val next = linkedMapOf<String, JsonValue>()
            val notices = linkedSetOf<String>()
            val operations = snapshots.filter {
                it.metric == FacilityStatusMetric.OPERATION && it.schoolId == scope.schoolId.value &&
                    it.placeRef.startsWith("${it.schoolId}/${it.campusId}/${it.placeType}/")
            }.groupBy { it.placeRef }
            for (subscription in subscriptions) {
                val ref = subscription.placeRef ?: continue
                if (!subscription.active || subscription.cancelledAt != null || subscription.schoolId != scope.schoolId.value ||
                    FacilityStatusMetric.OPERATION !in subscription.metrics || subscription.createdAt > now) continue
                val key = Digests.sha256Hex(subscription.subscriptionId, ref, subscription.createdAt.toString())
                val previous = prior[key]?.asObjOrNull
                val sample = operations[ref]?.singleOrNull()
                val lastRevision = previous?.obj("revision")?.longValue() ?: -1L
                if (sample == null || sample.aggregationRevision <= lastRevision) {
                    if (previous != null) next[key] = previous
                    continue
                }
                val reported = sample.latestReportedAt
                val expires = sample.expiresAt
                // 分歧中一方自然到期不能推导修复，过期、未知、缺失时间也不构成故障或修复证据。
                val current = sample.takeIf {
                    reported != null && reported <= now && expires != null && expires > now &&
                        it.projectedAt(now).effectiveState == it.effectiveState &&
                        it.effectiveState !in setOf(FacilityEffectiveState.CONTESTED, FacilityEffectiveState.UNKNOWN)
                }
                val wasFault = previous?.obj("fault")?.boolOrNull() == true
                if (wasFault && current?.effectiveState == FacilityEffectiveState.WORKING && reported != null &&
                    reported >= subscription.createdAt &&
                    reported.toEpochMilli() > (previous?.obj("reported")?.longValue() ?: Long.MAX_VALUE) &&
                    reported.toEpochMilli() < (previous?.obj("expires")?.longValue() ?: Long.MIN_VALUE)
                ) notices += ref
                next[key] = JsonValue.Obj(mapOf(
                    "revision" to JsonValue.Num(sample.aggregationRevision.toString()),
                    "reported" to JsonValue.Num((reported?.toEpochMilli() ?: 0L).toString()),
                    "expires" to JsonValue.Num((expires?.toEpochMilli() ?: 0L).toString()),
                    "fault" to JsonValue.Bool(current?.effectiveState == FacilityEffectiveState.OUT_OF_SERVICE ||
                        current?.effectiveState == FacilityEffectiveState.DEGRADED)
                ))
            }
            if (next != prior) FacilityLocalIo.writeAtomic(file, JsonValue.Obj(next))
            notices
        }
    }

    private fun JsonValue.longValue(): Long? = (this as? JsonValue.Num)?.literal?.toLongOrNull()
}
