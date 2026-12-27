package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.model.XiaxiaMix
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 原会话或擦除世代已失效，必须丢弃原草稿并重新打开。 */
class XiaxiaEditExpiredException(message: String = "档案已变更，请重新打开自由搭配") : IllegalStateException(message)

/**
 * 自由搭配的编辑快照。初值和令牌来自同一次受保护的读取。
 *
 * 存储层不会用当前值重新生成令牌，因此擦除完成后才抵达的旧请求仍会被拒绝。
 */
class XiaxiaMixWriteToken internal constructor(
    val saved: XiaxiaMix,
    internal val session: ActiveSession,
    internal val wipeGeneration: Long,
    private val sessionMutex: Mutex,
    private val currentSnapshot: () -> ActiveSession?
) {
    // 与协调器共享锁，但不向调用方暴露锁或重新申请令牌的入口。
    internal suspend fun withActiveSession(block: suspend () -> Unit) = sessionMutex.withLock {
        if (currentSnapshot() !== session) throw XiaxiaEditExpiredException("账号会话已变更，请重新打开自由搭配")
        block()
    }
}
