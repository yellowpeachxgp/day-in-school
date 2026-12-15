package cn.edu.haut.campus.feature.settings.schoolcenter

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import cn.edu.haut.campus.core.database.AccountProfile
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 只有发起切换的页面知道旧档案。进程重建后不猜测哪个档案是旧档案。 */
internal object ProfileSwitchOrigin {
    @Volatile private var previousId: String? = null

    fun request(
        coordinator: AccountSessionCoordinator,
        owner: ActiveSession,
        target: String,
        switch: (String) -> Unit
    ) {
        if (coordinator.currentSnapshot() !== owner || target == owner.profileId) return
        previousId = owner.profileId
        switch(target)
    }

    fun previous(): String? = previousId
    fun clear() { previousId = null }
}

/** 初始化只能打开登记档案。后续显式选择须再次检查会话实例，不能凭旧世代继续操作。 */
internal suspend fun recoverSelectedProfile(
    sessions: AccountSessionCoordinator,
    failure: AccountSessionState.Failure,
    target: String
): Boolean {
    if (sessions.states.value !== failure) return false
    if (sessions.profiles.first().none { it.id == target } || sessions.states.value !== failure) return false
    val restored = sessions.initialize()
    if (sessions.currentSnapshot() !== restored) return false
    val selected = if (restored.profileId == target) restored else sessions.switchProfile(target)
    if (sessions.currentSnapshot() !== selected || selected.profileId != target) return false
    ProfileSwitchOrigin.clear()
    return true
}

private class RecoverySnapshot(val state: AccountSessionState)

private tailrec fun Context.hostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.hostActivity()
    else -> null
}

/** 由已有会话失败页调用。选择动作绑定活动生命周期，登记档案就绪后仍能完成用户明确选择的第二步。 */
@Composable
fun AccountRecoveryContent(message: String, retry: () -> Unit) {
    val context = LocalContext.current
    val activity = context.hostActivity()
    val owner = LocalLifecycleOwner.current
    val sessions = remember(context) { AccountSessionCoordinator.getInstance(context) }
    val snapshots = remember(sessions) { sessions.states.map(::RecoverySnapshot) }
    val current by snapshots.collectAsStateWithLifecycle(initialValue = RecoverySnapshot(sessions.states.value))
    val state = current.state
    val failure = state as? AccountSessionState.Failure
    val profiles = remember(sessions, failure) { sessions.profiles.catch { emit(emptyList()) } }
    val rows by profiles.collectAsStateWithLifecycle(initialValue = emptyList())
    var busy by remember(failure) { mutableStateOf(false) }
    var warning by remember(failure) { mutableStateOf<String?>(null) }
    fun choose(profile: AccountProfile) {
        if (busy || failure == null || sessions.states.value !== failure) return
        busy = true
        warning = null
        owner.lifecycleScope.launch {
            try {
                if (!recoverSelectedProfile(sessions, failure, profile.id)) {
                    warning = "档案状态已改变，请重新选择。"
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                warning = "未能打开所选档案。请重试登记档案，或退出后重新打开。"
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        Text(message, style = MaterialTheme.typography.titleLarge)
        if (failure != null) {
            Text("当前没有可用身份。选择后会先重新打开本机登记的档案，再切换到所选身份。")
            val previous = ProfileSwitchOrigin.previous()
            rows.sortedByDescending { it.id == previous }.forEachIndexed { index, profile ->
                val label = if (profile.id == previous) "恢复切换前的档案" else "选择档案"
                CampusOutlinedButton(
                    label = "$label · ${profile.label} · ${profile.school.displayName}",
                    modifier = Modifier.fillMaxWidth().testTag("account-recovery-choice-$index"),
                    enabled = !busy,
                    onClick = { choose(profile) }
                )
            }
        }
        warning?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        CampusOutlinedButton(label = "重试", enabled = !busy, onClick = {
            if (!busy && sessions.states.value === state) {
                ProfileSwitchOrigin.clear()
                retry()
            }
        })
        if (activity != null) {
            CampusTextButton(label = "退出应用", enabled = !busy, onClick = {
                if (!busy && sessions.states.value === state) activity.finish()
            })
        }
    }
}
