package cn.edu.haut.campus.core.database

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 夏夏搭配写入的请求快照。
 *
 * 令牌在 UI 请求进入存储层前创建，冻结当前活动会话实例、账号会话世代和擦除世代。
 * 存储层不会用当前值重新生成令牌，因此擦除完成后才抵达的旧请求仍会被拒绝。
 */
class XiaxiaMixWriteToken internal constructor(
    internal val session: ActiveSession,
    internal val wipeGeneration: Long,
    private val sessionMutex: Mutex,
    private val currentSnapshot: () -> ActiveSession?
) {
    // 与协调器共享锁，但不向调用方暴露锁或重新申请令牌的入口。
    internal suspend fun withActiveSession(block: suspend () -> Unit) = sessionMutex.withLock {
        check(currentSnapshot() === session) { "账号会话已变更，请重新打开自由搭配" }
        block()
    }
}
