package cn.edu.haut.campus.feature.knowledge

import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.SchoolAccountScope
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal interface KnowledgeQaSession {
    val validity: Flow<Boolean>
    fun isCurrent(): Boolean
    suspend fun <T> whileCurrent(block: suspend () -> T): T?

    // 准入与宿主撤权共用短锁，回调只登记任务或提交内存状态。
    fun submitImportStep(cancel: () -> Unit, admit: () -> Unit): DisposableHandle?
}

internal class AccountKnowledgeQaSession(
    private val coordinator: AccountSessionCoordinator,
    private val scope: SchoolAccountScope,
    private val session: ActiveSession
) : KnowledgeQaSession {
    override val validity: Flow<Boolean> = coordinator.states.map { isCurrent() }

    override fun isCurrent(): Boolean = coordinator.currentSnapshot()?.matches() == true

    override suspend fun <T> whileCurrent(block: suspend () -> T): T? {
        return coordinator.withActiveSession(scope.profileId.value, session.generation) { active ->
            if (active.matches()) block() else null
        }
    }

    override fun submitImportStep(cancel: () -> Unit, admit: () -> Unit): DisposableHandle? {
        if (session.repository.currentAccountScope != scope) return null
        return coordinator.submitWhileCurrent(session, cancel, admit)
    }

    // 切换失败后可能按原世代重开同一 Profile，旧回调仍只属于原会话实例。
    private fun ActiveSession.matches(): Boolean =
        this === session && repository.currentAccountScope == scope
}
