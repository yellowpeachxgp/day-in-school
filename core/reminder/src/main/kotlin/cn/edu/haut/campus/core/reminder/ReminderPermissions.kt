package cn.edu.haut.campus.core.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cn.edu.haut.campus.core.model.ReminderEventType

internal enum class ReminderPostBlock(val message: String) {
    NOTIFICATION_PERMISSION_DENIED("未授予通知权限"),
    SYSTEM_NOTIFICATIONS_DISABLED("系统通知总开关已关闭"),
    CLASS_CHANNEL_DISABLED("上课提醒渠道已关闭"),
    EXAM_CHANNEL_DISABLED("考试提醒渠道已关闭")
}

data class ReminderPermissionSnapshot(
    val notificationPermissionGranted: Boolean,
    val systemNotificationsEnabled: Boolean,
    val exactAlarmAllowed: Boolean,
    val classChannelEnabled: Boolean,
    val examChannelEnabled: Boolean
) {
    /** 引导和设置页使用的应用级通知权限。精确闹钟只影响调度方式。 */
    val canPostNotifications: Boolean
        get() = notificationPermissionGranted && systemNotificationsEnabled

    fun canPostNotifications(type: ReminderEventType): Boolean = blockedReason(type) == null

    internal fun blockedReason(type: ReminderEventType): ReminderPostBlock? = when {
        !notificationPermissionGranted -> ReminderPostBlock.NOTIFICATION_PERMISSION_DENIED
        !systemNotificationsEnabled -> ReminderPostBlock.SYSTEM_NOTIFICATIONS_DISABLED
        else -> when (type) {
            ReminderEventType.CLASS -> if (classChannelEnabled) null else ReminderPostBlock.CLASS_CHANNEL_DISABLED
            ReminderEventType.EXAM -> if (examChannelEnabled) null else ReminderPostBlock.EXAM_CHANNEL_DISABLED
        }
    }
}

object ReminderPermissions {

    fun inspect(context: Context): ReminderPermissionSnapshot {
        val notificationPermissionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val notificationManagerCompat = NotificationManagerCompat.from(context)
        val systemNotificationsEnabled = notificationManagerCompat.areNotificationsEnabled()

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val exactAlarmAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager?.canScheduleExactAlarms() ?: false }.getOrDefault(false)
        } else {
            true
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val classChannel = notificationManager?.getNotificationChannel(ReminderNotificationFactory.CHANNEL_CLASS_REMINDERS)
        val examChannel = notificationManager?.getNotificationChannel(ReminderNotificationFactory.CHANNEL_EXAM_REMINDERS)

        val classChannelEnabled = classChannel == null || classChannel.importance != NotificationManager.IMPORTANCE_NONE
        val examChannelEnabled = examChannel == null || examChannel.importance != NotificationManager.IMPORTANCE_NONE

        return ReminderPermissionSnapshot(
            notificationPermissionGranted = notificationPermissionGranted,
            systemNotificationsEnabled = systemNotificationsEnabled,
            exactAlarmAllowed = exactAlarmAllowed,
            classChannelEnabled = classChannelEnabled,
            examChannelEnabled = examChannelEnabled
        )
    }

    fun buildNotificationSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildExactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            buildAppDetailsSettingsIntent(context)
        }
    }

    fun buildAppDetailsSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
