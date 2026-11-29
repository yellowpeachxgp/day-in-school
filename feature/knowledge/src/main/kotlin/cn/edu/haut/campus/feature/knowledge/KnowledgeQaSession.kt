package cn.edu.haut.campus.feature.knowledge

import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.SchoolAccountScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal interface KnowledgeQaSession {
    val validity: Flow<Boolean>
    fun isCurrent(): Boolean
    suspend fun <T> whileCurrent(block: suspend () -> T): T?
}

internal class AccountKnowledgeQaSession(
    private val coordinator: AccountSessionCoordinator,
    private val scope: SchoolAccountScope,
    private val generation: Long?
) : KnowledgeQaSession {
    override val validity: Flow<Boolean> = coordinator.states.map { isCurrent() }

    override fun isCurrent(): Boolean = coordinator.currentSnapshot()?.matches() == true

    override suspend fun <T> whileCurrent(block: suspend () -> T): T? {
        val expectedGeneration = generation ?: return null
        return coordinator.withActiveSession(scope.profileId.value, expectedGeneration) { active ->
            if (active.matches()) block() else null
        }
    }

    private fun ActiveSession.matches(): Boolean =
        generation == this@AccountKnowledgeQaSession.generation && repository.currentAccountScope == scope
}
