package cn.edu.haut.campus.feature.dorm

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.focus.FocusNotificationFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** 登录往返只在当前进程保留群标识，不带邀请、成员、草稿和授权材料。 */
internal class DormLoginTarget(
    private val session: String,
    private val cloudUser: String?,
    private val host: String,
    private val groupId: String?,
) {
    fun groupFor(currentSession: String, user: String?, api: String): String? =
        groupId?.takeIf { session == currentSession && user != null && user == cloudUser && host == api }
}

/** 沿用宿主账号限定的覆盖页导航。离开登录页后不重放任何写操作。 */
internal object DormLoginReturn {
    private var waiting: Job? = null
    private var target: DormLoginTarget? = null

    fun consume(session: String, cloudUser: String?, host: String): String? {
        waiting?.cancel()
        waiting = null
        val result = target?.groupFor(session, cloudUser, host)
        target = null
        return result
    }

    fun open(
        context: Context,
        owner: LifecycleOwner,
        session: ActiveSession,
        requestedGroup: String?,
        onFailure: () -> Unit,
    ) {
        waiting?.cancel()
        target = null
        val account = AccountBackgroundScope.from(session)
        val identity = session.repository.cloudIdentityRepository
        fun navigate(route: String) {
            check(account.isActive(context))
            val intent = Intent(Intent.ACTION_MAIN).apply {
                component = ComponentName(context.packageName, "cn.edu.haut.campus.MainActivity")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE, route)
            }
            context.startActivity(account.attach(intent))
        }
        waiting = owner.lifecycleScope.launch {
            try {
                val before = identity.snapshotCloudIdentitySession()
                navigate("xpeach_cloud")
                withTimeoutOrNull(600_000L) {
                    identity.cloudIdentityBindingFlow.first {
                        it != null && identity.snapshotCloudIdentitySession()?.let { next -> next != before } == true
                    }
                    owner.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                    val after = identity.snapshotCloudIdentitySession() ?: return@withTimeoutOrNull
                    if (!account.isActive(context) || after == before) return@withTimeoutOrNull
                    if (before != null) {
                        if (before.cloudUserId != after.cloudUserId || before.apiBaseUrl != after.apiBaseUrl) return@withTimeoutOrNull
                        target = DormLoginTarget(
                            dormSessionKey(session.profileId, session.generation), before.cloudUserId,
                            before.apiBaseUrl, requestedGroup,
                        )
                    }
                    navigate("dorm")
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                target = null
                onFailure()
            }
        }
    }
}
