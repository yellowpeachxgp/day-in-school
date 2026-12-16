package cn.edu.haut.campus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.degree.DegreeRepository
import cn.edu.haut.campus.core.degree.DegreeRuntimeFactory
import cn.edu.haut.campus.core.degree.OverrideInput
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.plan.AuditContext
import cn.edu.haut.campus.core.plan.ImportInput
import cn.edu.haut.campus.feature.degree.DegreeRoute
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

@Composable
internal fun AccountDegreeRoute(
    activeSession: ActiveSession,
    sessions: AccountSessionCoordinator,
    onBack: () -> Unit,
    onNavigateToSandbox: () -> Unit
) {
    val owner = remember(DegreeSessionIdentity(activeSession)) {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) {
        onDispose { owner.viewModelStore.clear() }
    }

    val campus = activeSession.repository
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        DegreeRoute(
            repositoryFactory = {
                SessionDegreeRepository(
                    sessions,
                    activeSession,
                    DegreeRuntimeFactory.create(campus.currentAccountDatabase, campus.currentAccountScope)
                )
            },
            gradeAttemptsProvider = {
                sessions.withDegreeSession(activeSession) { campus.gradesRepository.gradeAttemptsFlow.first() }
            },
            sessionKey = activeSession.profileId + ":" + activeSession.generation,
            onBack = onBack,
            onNavigateToSandbox = onNavigateToSandbox,
            nowProvider = { LocalDate.now(campus.timeZone) }
        )
    }
}

private class DegreeSessionIdentity(private val session: ActiveSession) {
    override fun equals(other: Any?): Boolean = other is DegreeSessionIdentity && other.session === session

    override fun hashCode(): Int = System.identityHashCode(session)
}

/** 与账号切换共用会话锁，旧界面的操作只能在仍持有同一个会话时落库。 */
private class SessionDegreeRepository(
    private val sessions: AccountSessionCoordinator,
    private val session: ActiveSession,
    private val repository: DegreeRepository
) : DegreeRepository {
    override suspend fun importPlan(input: ImportInput, actor: Actor) =
        sessions.withDegreeSession(session) { repository.importPlan(input, actor) }

    override suspend fun listImports() =
        sessions.withDegreeSession(session) { repository.listImports() }

    override suspend fun loadPlan(importId: String) =
        sessions.withDegreeSession(session) { repository.loadPlan(importId) }

    override suspend fun setConfirmedForStudent(importId: String, confirmed: Boolean, actor: Actor) =
        sessions.withDegreeSession(session) { repository.setConfirmedForStudent(importId, confirmed, actor) }

    override suspend fun setActiveImport(importId: String?, actor: Actor) =
        sessions.withDegreeSession(session) { repository.setActiveImport(importId, actor) }

    override suspend fun activeImport() =
        sessions.withDegreeSession(session) { repository.activeImport() }

    override suspend fun recordOverride(input: OverrideInput, actor: Actor) =
        sessions.withDegreeSession(session) { repository.recordOverride(input, actor) }

    override suspend fun listOverrides() =
        sessions.withDegreeSession(session) { repository.listOverrides() }

    override suspend fun auditActivePlan(attempts: List<GradeAttempt>, now: LocalDate, context: AuditContext) =
        sessions.withDegreeSession(session) { repository.auditActivePlan(attempts, now, context) }

    override fun close() = repository.close()
}

private suspend fun <T> AccountSessionCoordinator.withDegreeSession(session: ActiveSession, block: suspend () -> T): T {
    val outcome = withActiveSession(session.profileId, session.generation) { current ->
        if (current !== session) throw CancellationException("毕业进度会话已结束")
        Result.success(block())
    } ?: throw CancellationException("毕业进度会话已结束")
    return outcome.getOrThrow()
}
