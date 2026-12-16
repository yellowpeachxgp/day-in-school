package cn.edu.haut.campus.core.automation.android

import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.OnNewIntentProvider
import androidx.core.util.Consumer
import cn.edu.haut.campus.core.automation.AutomationKeys
import cn.edu.haut.campus.core.automation.AutomationRunLink
import cn.edu.haut.campus.core.automation.LocalNotificationActionPort
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.focus.FocusNotificationFactory
import java.time.Clock
import java.time.Instant

/** 自动化本地通知实现；通知 ID 只由 actionExecutionKey 派生，重试是对同一条通知的幂等更新。 */
class AutomationNotificationPoster(
    private val context: Context,
    private val account: AccountBackgroundScope,
    private val clock: Clock = Clock.systemUTC()
) : LocalNotificationActionPort {
    // areNotificationsEnabled/channelEnabled 是先决门禁；lint 无法识别 NotificationManagerCompat 的运行时检查。
    @SuppressLint("MissingPermission")
    override suspend fun post(
        scope: SchoolAccountScope,
        actionExecutionKey: String,
        title: String,
        body: String,
        channel: String?,
        deeplink: String?
    ): Boolean {
        if (scope.profileId.value != account.profileId || !account.isActive(context)) return false
        val target = AutomationRunLink.parse(deeplink, clock.instant()) ?: return false
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        ensureDefaultChannel()
        val channelId = channel?.takeIf { it.isNotBlank() }?.let { customChannelId(it) } ?: DEFAULT_CHANNEL_ID
        if (channelId != DEFAULT_CHANNEL_ID) ensureCustomChannel(channelId)
        if (!channelEnabled(channelId)) return false

        val notificationId = stableNotificationId(scope.profileId.value + ":" + actionExecutionKey)
        val launch = AutomationNotificationClicks.launch(context, account, target, actionExecutionKey)
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val remaining = target.expiresAt.toEpochMilli() - clock.millis()
        if (remaining <= 0) return false
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(remaining)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return runCatching {
            if (!account.isActive(context) || !clock.instant().isBefore(target.expiresAt)) return false
            val tag = tagPrefix(account, target.ruleDigest) + actionExecutionKey
            manager.notify(tag, notificationId, notification)
            true
        }.getOrDefault(false)
    }

    private fun ensureDefaultChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(DEFAULT_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(DEFAULT_CHANNEL_ID, "自动化提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "本地自动化规则创建的提醒"
                }
            )
        }
    }

    private fun ensureCustomChannel(channelId: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "自定义自动化提醒", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    private fun channelEnabled(channelId: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        val channel = runCatching { manager.getNotificationChannel(channelId) }.getOrNull() ?: return false
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun stableNotificationId(actionExecutionKey: String): Int =
        (actionExecutionKey.hashCode() and 0x7FFFFFFF).coerceAtLeast(1)

    private fun customChannelId(raw: String): String =
        "automation_custom_" + raw.lowercase().map { if (it.isLetterOrDigit() || it in "_-") it else '_' }.joinToString("").take(48)

    companion object {
        const val DEFAULT_CHANNEL_ID: String = "automation_rules"
        const val EXTRA_AUTOMATION_DEEPLINK: String = "extra_automation_deeplink"
        private fun tagPrefix(account: AccountBackgroundScope, digest: String?) =
            "automation/" + AutomationKeys.sha256Hex(account.profileId) + "/" + account.epoch + "/" +
                (digest?.let { "$it/" } ?: "")

        internal fun cancel(context: Context, account: AccountBackgroundScope, ruleId: String? = null) {
            val prefix = tagPrefix(account, ruleId?.let(AutomationKeys::sha256Hex))
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            // 系统服务异常不能改变已经提交的暂停结果。通知本身还有到期时间，点击也会重新校验。
            runCatching {
                manager.activeNotifications.filter { it.tag?.startsWith(prefix) == true }.forEach {
                    manager.cancel(it.tag, it.id)
                }
            }
        }
    }
}

/** 主界面已消费受账号保护的覆盖页参数。进入页面时读取冷启动参数，页面可见时直接接收新意图。 */
object AutomationNotificationClicks {
    private const val ROUTE = "automation"
    private const val TARGET = AutomationNotificationPoster.EXTRA_AUTOMATION_DEEPLINK

    internal fun launch(
        context: Context,
        account: AccountBackgroundScope,
        target: AutomationRunLink,
        actionKey: String
    ): Intent = account.attach(Intent(Intent.ACTION_MAIN).apply {
        component = ComponentName(context.packageName, "cn.edu.haut.campus.MainActivity")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        data = Uri.parse("dayinschool://background/automation").buildUpon().appendPath(actionKey).build()
        putExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE, ROUTE)
        putExtra(TARGET, target.encode())
    })

    internal fun take(intent: Intent, expected: AccountBackgroundScope, now: Instant): AutomationRunLink? {
        val raw = intent.getStringExtra(TARGET) ?: return null
        intent.removeExtra(TARGET)
        if (intent.getStringExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE) != ROUTE) return null
        if (AccountBackgroundScope.read(intent) != expected) return null
        return AutomationRunLink.parse(raw, now)
    }

    fun observe(context: Context, session: ActiveSession, open: (AutomationRunLink) -> Unit): () -> Unit {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull() ?: return {}
        val expected = AccountBackgroundScope.from(session)
        val listener = Consumer<Intent> { intent ->
            take(intent, expected, Instant.now())?.let(open)
        }
        val provider = activity as? OnNewIntentProvider
        provider?.addOnNewIntentListener(listener)
        activity.intent?.let(listener::accept)
        return { provider?.removeOnNewIntentListener(listener) }
    }
}
