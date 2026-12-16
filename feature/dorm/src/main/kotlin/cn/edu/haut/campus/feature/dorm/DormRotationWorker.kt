package cn.edu.haut.campus.feature.dorm

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 只对管理员显式选择的宿舍续排。不保存账号、群号、成员或任务，切号或重新登录后须重新开启。 */
class DormRotationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val scope = inputData.getString("scope") ?: return Result.failure()
        val target = inputData.getString("target") ?: return Result.failure()
        return try {
            val session = AccountSessionCoordinator.getInstance(applicationContext).initialize()
            val runtime = DormCollaborationAssembly.create(
                session.repository, applicationContext.filesDir, background = true,
            )
            if (runtime.rotationScope != scope) return stopSchedule()
            val port = checkNotNull(runtime.rotations)
            val report = port.renew(session.school.id.value, target, Instant.now(), null, RotaChange.EXTEND)
            if (report.failed > 0) Result.retry() else Result.success()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (error is DormCollaborationException && error.kind in setOf(
                    DormErrorKind.PERMISSION_DENIED, DormErrorKind.AUTHENTICATION_REQUIRED, DormErrorKind.UNSUPPORTED,
                )
            ) stopSchedule() else Result.retry()
        }
    }

    private fun stopSchedule(): Result {
        WorkManager.getInstance(applicationContext).cancelWorkById(id)
        return Result.success()
    }
}

internal class DormRotationSchedule(context: Context, private val scope: String, private val target: String) {
    private val name = "dorm-rotation-$scope-$target"
    private val manager get() = WorkManager.getInstance(appContext)
    private val appContext = context.applicationContext

    suspend fun enabled(): Boolean = withContext(Dispatchers.IO) {
        manager.getWorkInfosForUniqueWork(name).get(5, TimeUnit.SECONDS).any { !it.state.isFinished }
    }

    suspend fun setEnabled(enable: Boolean) = withContext(Dispatchers.IO) {
        val operation = if (enable) {
            val request = PeriodicWorkRequestBuilder<DormRotationWorker>(12, TimeUnit.HOURS)
                .setInputData(workDataOf("scope" to scope, "target" to target))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.KEEP, request)
        } else manager.cancelUniqueWork(name)
        operation.result.get(5, TimeUnit.SECONDS)
        check(enabled() == enable)
    }
}
