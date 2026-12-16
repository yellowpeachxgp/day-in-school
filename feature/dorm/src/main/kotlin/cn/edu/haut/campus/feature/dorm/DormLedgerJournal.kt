package cn.edu.haut.campus.feature.dorm

import java.util.UUID

/** 每个云端用户、群组最多一笔待核对的手工记账。空到空只读，其余操作必须原子核对旧编号。 */
class DormLedgerJournal internal constructor(
    private val exchange: suspend (UUID?, UUID?) -> UUID?,
) {
    // 页面重建时，另一页面可能仍在等待同一请求。禁止此时人工清除或再次发送。
    private companion object {
        val active = java.util.concurrent.ConcurrentHashMap.newKeySet<UUID>()
    }

    internal suspend fun <T> exclusive(id: UUID, block: suspend () -> T): T {
        check(active.add(id)) { "原记账仍在处理中" }
        try {
            return block()
        } finally {
            active.remove(id)
        }
    }

    internal suspend fun pending() = exchange(null, null)
    internal suspend fun begin(id: UUID) { exchange(null, id) }
    internal suspend fun finish(id: UUID) { exchange(id, null) }
}

internal fun inMemoryLedgerJournals(): (String?, String) -> DormLedgerJournal {
    val entries = mutableMapOf<Pair<String?, String>, UUID>()
    return { user, group ->
        val scope = user to group
        DormLedgerJournal { expected, next ->
            synchronized(entries) {
                val current = entries[scope]
                if (expected != next) {
                    check(current == expected)
                    if (next == null) entries.remove(scope) else entries[scope] = next
                }
                current
            }
        }
    }
}
