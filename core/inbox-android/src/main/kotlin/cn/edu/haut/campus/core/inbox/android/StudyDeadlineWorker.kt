package cn.edu.haut.campus.core.inbox.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.inbox.StudyTextSource
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.focus.FocusNotificationFactory
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun AccountBackgroundScope.workTag(): String =
    StudyTextSource.ID + "." + Digests.sha256Hex(profileId, epoch.toString())

/** 仅有本地计时，不读取学校、学习通或教务网络。队列中只含不透明版本和提前量。 */
class StudyDeadlineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val session = AccountSessionCoordinator.getInstance(applicationContext).initialize()
            if (AccountBackgroundScope.from(session).workTag() !in tags) return Result.success()
            val runtime = InboxRuntime.current(session) ?: return if (runAttemptCount < 3) Result.retry() else Result.failure()
            val generation = runtime.wipeState.value.generation
            if (!runtime.isCurrent(generation) || runtime.isConfiguredForShare(generation) != true) {
                return Result.success()
            }
            if (runtime.study.deliver(generation, id)) Result.success() else Result.retry()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}

internal class AndroidStudyReminders(
    private val context: Context,
    private val account: AccountBackgroundScope
) : StudyReminderPort {
    private val tag = account.workTag()
    private val channel = "inbox_study_deadlines"
    private val notifications get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val manager get() = WorkManager.getInstance(context)

    override fun allowed(): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE

    override fun pending(): List<StudyAlarm> = manager.getWorkInfosByTag(tag).get(5, TimeUnit.SECONDS)
        .filterNot { it.state.isFinished }
        .map { info ->
            val revision = info.tags.single { it.startsWith("study-row:") }.substringAfter(':')
            val minutes = info.tags.single { it.startsWith("study-minutes:") }.substringAfter(':').toInt()
            StudyAlarm(info.id, UUID.fromString(revision), minutes)
        }

    override fun enqueue(revision: UUID, minutes: Int, delayMs: Long) {
        notifications.createNotificationChannel(
            NotificationChannel(channel, context.getString(R.string.study_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        check(allowed())
        val request = OneTimeWorkRequestBuilder<StudyDeadlineWorker>()
            .addTag(tag)
            .addTag("study-row:$revision")
            .addTag("study-minutes:$minutes")
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()
        manager.enqueueUniqueWork("$tag.$revision", ExistingWorkPolicy.REPLACE, request)
            .result.get(5, TimeUnit.SECONDS)
    }

    override fun cancel(revision: UUID) {
        manager.cancelUniqueWork("$tag.$revision").result.get(5, TimeUnit.SECONDS)
    }

    override suspend fun clear() = withContext(Dispatchers.IO) {
        notifications.cancel(tag, NOTIFICATION_ID)
        // 必须等到队列取消落地，初始化、超时和取消失败原样交回擦除或切档流程。
        manager.cancelAllWorkByTag(tag).result.get(5, TimeUnit.SECONDS)
        check(pending().isEmpty()) { "学习通提醒仍在队列中，请重试清理" }
    }

    override fun post(revision: UUID) {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(context.packageName, "cn.edu.haut.campus.MainActivity")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            data = Uri.parse("dayinschool://inbox/study/$revision")
            putExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE, "inbox")
        }
        val pending = PendingIntent.getActivity(
            context, NOTIFICATION_ID, account.attach(intent), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(context.getString(R.string.study_notification_title))
            .setContentText(context.getString(R.string.study_notification_body))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        if (allowed()) notifications.notify(tag, NOTIFICATION_ID, notification)
    }

    private companion object {
        const val NOTIFICATION_ID = 289
    }
}
