package cn.edu.haut.campus.feature.grades

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.room.InvalidationTracker
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.GradesRepository
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.degree.DegreeRuntimeFactory
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.plan.AuditReport
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext

internal data class ActiveDegreeProgress(val report: AuditReport? = null, val issue: String? = null)

/** 成绩、激活指针和认定记录任一变更均重算。离开档案后释放观察者，不保留上次报告。 */
@Composable
internal fun activeDegreeProgress(
    profileId: String, generation: Long?, grades: GradesRepository, attempts: List<GradeAttempt>
): ActiveDegreeProgress {
    val context = LocalContext.current
    val pending = ActiveDegreeProgress(issue = "正在读取当前培养方案")
    val result by produceState(pending, profileId, generation, grades, attempts) {
        value = pending
        val sessions = AccountSessionCoordinator.getInstance(context)
        val active = sessions.currentSnapshot()
        if (active == null || active.profileId != profileId || active.generation != generation ||
            active.repository.gradesRepository !== grades) {
            value = ActiveDegreeProgress(issue = "当前档案已变化，请重新打开学业页")
            return@produceState
        }
        val campus = active.repository
        val db = campus.currentAccountDatabase
        val changes = Channel<Unit>(Channel.CONFLATED)
        val observer = object : InvalidationTracker.Observer("blob_store") {
            override fun onInvalidated(tables: Set<String>) { changes.trySend(Unit) }
        }
        val degree = DegreeRuntimeFactory.create(db, campus.currentAccountScope)
        try {
            withContext(Dispatchers.IO) { db.invalidationTracker.addObserver(observer) }
            changes.trySend(Unit)
            for (ignored in changes) {
                value = try {
                    withContext(Dispatchers.IO) {
                        sessions.withActiveSession(profileId, active.generation) { current ->
                            check(current.repository === campus)
                            ActiveDegreeProgress(degree.auditActivePlan(attempts, LocalDate.now(campus.timeZone)))
                        } ?: ActiveDegreeProgress(issue = "当前档案不可用")
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    ActiveDegreeProgress(issue = "培养方案读取失败，请到毕业进度页核对")
                }
            }
        } finally {
            changes.close()
            withContext(NonCancellable + Dispatchers.IO) { db.invalidationTracker.removeObserver(observer) }
            degree.close()
        }
    }
    return result
}
