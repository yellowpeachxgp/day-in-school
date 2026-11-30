package cn.edu.haut.campus.feature.facilityradar

import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** 注册模块钩子，保证未进入雷达页面时也能处理启动和档案切换。 */
class FacilityTimerStartup : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = context ?: return false
        FacilityTimerReminders.get(app)
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}

class FacilityTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarm = FacilityTimerAlarm.read(intent)
        val dismissed = intent.action == FacilityTimerAlarm.ACTION_DISMISSED
        val trigger = if (intent.getBooleanExtra(FacilityTimerAlarm.EXTRA_RETRY, false)) {
            FacilityTimerTrigger.ALARM_RETRY
        } else {
            FacilityTimerTrigger.ALARM
        }
        if (alarm == null && intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val pending = goAsync()
        val app = context.applicationContext
        receiverScope.launch {
            try {
                runFacilityReminderWork {
                    withFacilityTimerSession(app, alarm?.owner) { reminders, owner ->
                        when {
                            alarm == null -> reminders.sync(owner)
                            dismissed -> reminders.dismissed(alarm)
                            else -> reminders.fire(alarm, trigger)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
}

private val timerCallbacks = Mutex()

/** 冷启动可能重排闹钟，先到达的清除回执须先于随后到达的重试。 */
internal suspend fun <T> withFacilityTimerSession(
    context: Context,
    owner: AccountBackgroundScope?,
    action: suspend (FacilityTimerReminders, AccountBackgroundScope) -> T,
): T? = timerCallbacks.withLock {
    withContext(Dispatchers.IO) {
        val reminders = FacilityTimerReminders.get(context)
        val sessions = AccountSessionCoordinator.getInstance(context)
        val active = sessions.initialize()
        val scope = owner ?: AccountBackgroundScope.from(active)
        sessions.withActiveSession(scope.profileId, scope.epoch) { action(reminders, scope) }
    }
}
