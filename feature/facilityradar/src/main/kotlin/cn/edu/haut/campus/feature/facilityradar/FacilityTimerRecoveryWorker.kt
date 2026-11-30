package cn.edu.haut.campus.feature.facilityradar

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

class FacilityTimerRecoveryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val alarm = readWorkAlarm(inputData) ?: return Result.success()
        val outcome = try {
            withFacilityTimerSession(applicationContext, alarm.owner) { reminders, _ ->
                reminders.fire(alarm, FacilityTimerTrigger.WORK)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            FacilityTimerWakeOutcome.RETRY_WORK
        }
        return when (outcome) {
            FacilityTimerWakeOutcome.RETRY_WORK -> if (runAttemptCount < 3) Result.retry() else Result.failure()
            FacilityTimerWakeOutcome.SCHEDULING_FAILED -> Result.failure()
            else -> Result.success()
        }
    }
}

/** 同一档案代次、同一计时轮次只保留一条未完成的持久工作。 */
internal class FacilityTimerRecoveryWork(
    context: Context,
    private val manager: () -> WorkManager = { WorkManager.getInstance(context.applicationContext) },
) {
    suspend fun enqueue(alarm: FacilityTimerAlarm, delayMillis: Long): Boolean = try {
        val request = OneTimeWorkRequestBuilder<FacilityTimerRecoveryWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 60, TimeUnit.SECONDS)
            .setInputData(workAlarmData(alarm))
            .addTag(scopeTag(alarm.owner))
            .build()
        withTimeoutOrNull(2_000L) {
            manager().enqueueUniqueWork(workName(alarm), ExistingWorkPolicy.KEEP, request).await()
            true
        } ?: false
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        false
    }

    fun cancel(alarm: FacilityTimerAlarm) {
        runCatching { manager().cancelUniqueWork(workName(alarm)) }
    }

    fun cancel(owner: AccountBackgroundScope) {
        runCatching { manager().cancelAllWorkByTag(scopeTag(owner)) }
    }

    companion object {
        internal fun workName(alarm: FacilityTimerAlarm): String =
            scopeTag(alarm.owner) + "/" + Digests.sha256Hex("${alarm.timerId}:${alarm.startedAt}:${alarm.dueAt}")

        private fun scopeTag(owner: AccountBackgroundScope): String =
            "facility-timer-recovery/" + Digests.sha256Hex(owner.profileId) + "/" + owner.epoch
    }
}

internal fun workAlarmData(alarm: FacilityTimerAlarm): Data = workDataOf(
    AccountBackgroundScope.EXTRA_PROFILE_ID to alarm.owner.profileId,
    AccountBackgroundScope.EXTRA_EPOCH to alarm.owner.epoch,
    FacilityTimerAlarm.EXTRA_TIMER to alarm.timerId,
    FacilityTimerAlarm.EXTRA_STARTED to checkNotNull(alarm.startedAt),
    FacilityTimerAlarm.EXTRA_DUE to alarm.dueAt,
)

private fun readWorkAlarm(data: Data): FacilityTimerAlarm? {
    val profileId = data.getString(AccountBackgroundScope.EXTRA_PROFILE_ID)?.takeIf(String::isNotBlank) ?: return null
    val epoch = data.getLong(AccountBackgroundScope.EXTRA_EPOCH, 0L).takeIf { it > 0L } ?: return null
    val timerId = data.getString(FacilityTimerAlarm.EXTRA_TIMER)?.takeIf(String::isNotBlank) ?: return null
    val dueAt = data.getLong(FacilityTimerAlarm.EXTRA_DUE, 0L).takeIf { it > 0L } ?: return null
    val startedAt = data.getLong(FacilityTimerAlarm.EXTRA_STARTED, Long.MIN_VALUE)
        .takeIf { it != Long.MIN_VALUE && it < dueAt } ?: return null
    return FacilityTimerAlarm(AccountBackgroundScope(profileId, epoch), timerId, dueAt, startedAt)
}
