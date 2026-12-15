package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.ParcelLifecycleStatus
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 已取件不能被普通物流刷新回退，其他状态以本次物流结果为准，旧码仅作历史信息。 */
internal fun ParcelItemEntity?.mergeParcelStatus(remote: ParcelLifecycleStatus): String =
    if (this?.isPickedUpUi() == true) ParcelLifecycleStatus.PICKED_UP.wireName else remote.wireName

/** 确认框与提交共用同一份列表，列表刷新不扩充选择范围。 */
class StationPickup private constructor(val station: String, val items: List<ParcelItemEntity>) {
    fun selected(ids: Set<String>): StationPickup = StationPickup(station, items.filter { it.id in ids })

    companion object {
        fun fromVisible(stationName: String?, visible: List<ParcelItemEntity>, limit: Int = Int.MAX_VALUE): StationPickup? {
            val station = stationName.cleanNullableLiteral() ?: return null
            val items = visible.filter { it.isPendingPickup() && it.stationName.cleanNullableLiteral() == station }
                .distinctBy { it.id }.take(limit)
            return if (items.isEmpty()) null else StationPickup(station, items)
        }
    }
}

data class ParcelPickupResult(val updatedCount: Int, val skippedCount: Int)

/** 仅在当前档案仓库内保留最近一次本人操作。撤销按钮持有具体回执，不会误撤后一次操作。 */
class ParcelPickupUndo internal constructor(internal val changes: List<PickupChange>) {
    val count: Int get() = changes.size
}

internal data class PickupChange(val before: ParcelItemEntity, val marked: ParcelItemEntity)

internal class ParcelPickupStore(database: HautDatabase, private val identity: () -> CloudIdentityRepository) {
    private val dao = database.cloudAndParcelDao()
    private val mutex = Mutex()
    private val lastUndo = MutableStateFlow<ParcelPickupUndo?>(null)
    val undo = lastUndo.asStateFlow()

    suspend fun clearUndo() = mutex.withLock { lastUndo.value = null }

    suspend fun markOne(id: String) = mark(mapOf(id to null), null)

    suspend fun markBatch(selection: StationPickup) =
        mark(selection.items.associate { it.id to it.trackingNumber }, selection.station)

    private suspend fun mark(targets: Map<String, String?>, station: String?): ParcelPickupResult = mutex.withLock {
        val changes = identity().parcelTransaction { current ->
            if (current.blocked) return@parcelTransaction emptyList<PickupChange>()
            val now = System.currentTimeMillis()
            val account = current.binding?.cloudUserId
            targets.mapNotNull { (id, tracking) ->
                val row = dao.getParcelById(id) ?: return@mapNotNull null
                if (!row.visibleToParcelAccount(account) || !row.isPendingPickup()) return@mapNotNull null
                if (station != null && (row.stationName.cleanNullableLiteral() != station || row.trackingNumber != tracking)) {
                    return@mapNotNull null
                }
                val marked = row.copy(
                    status = ParcelLifecycleStatus.PICKED_UP.wireName,
                    estimatedDeliveryText = "本人已取件签收",
                    updatedAtEpochMillis = maxOf(now, row.updatedAtEpochMillis + 1)
                )
                dao.upsertParcelItem(marked)
                PickupChange(row, marked)
            }
        }
        if (changes.isNotEmpty()) lastUndo.value = ParcelPickupUndo(changes)
        ParcelPickupResult(changes.size, targets.size - changes.size)
    }

    suspend fun undo(receipt: ParcelPickupUndo): ParcelPickupResult = mutex.withLock {
        if (lastUndo.value !== receipt) return@withLock ParcelPickupResult(0, receipt.count)
        val restored = identity().parcelTransaction { current ->
            if (current.blocked) return@parcelTransaction 0
            val account = current.binding?.cloudUserId
            receipt.changes.count { (before, marked) ->
                // 完整行一致才可恢复，不能覆盖物流同步、更换站点、删除或后续签收。
                if (!marked.visibleToParcelAccount(account) || dao.getParcelById(marked.id) != marked) return@count false
                dao.upsertParcelItem(before.copy(updatedAtEpochMillis = maxOf(System.currentTimeMillis(), marked.updatedAtEpochMillis + 1)))
                true
            }
        }
        lastUndo.value = null
        ParcelPickupResult(restored, receipt.count - restored)
    }
}
