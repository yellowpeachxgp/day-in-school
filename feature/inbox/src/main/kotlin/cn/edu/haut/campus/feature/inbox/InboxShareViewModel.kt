package cn.edu.haut.campus.feature.inbox

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal sealed interface InboxShareState {
    val message: String

    data class Processing(override val message: String) : InboxShareState
    data class Closed(override val message: String) : InboxShareState
    data class Imported(
        override val message: String,
        val runtime: InboxRuntime,
        val account: AccountBackgroundScope,
        val wipeGeneration: Long
    ) : InboxShareState
}

internal class InboxShareViewModel(application: Application) : AndroidViewModel(application) {
    private val sessions = AccountSessionCoordinator.getInstance(application)
    private val mutableState = MutableStateFlow<InboxShareState>(InboxShareState.Processing("正在恢复当前身份…"))
    val state = mutableState.asStateFlow()
    private var received = false
    private var intake: Job? = null

    fun receive(intent: Intent?, restoredActivity: Boolean) {
        if (received) return
        received = true
        if (restoredActivity) {
            // 配置重建复用此实例。进程重建后旧授权不再绑定到一个已知的会话。
            close("上次导入已中断，请重新分享")
            return
        }
        if (intent == null) {
            close("没有收到分享内容")
            return
        }
        val incoming = Intent(intent)
        val atDelivery = sessions.states.value
        val deliveryWipe = (atDelivery as? AccountSessionState.Ready)?.active?.repository?.profileDataWiper?.wipeState?.value
        if (deliveryWipe?.allowsAccess == false) {
            close(SESSION_CHANGED)
            return
        }
        // 等待首次恢复的分享只持有初始世代；已就绪时则保留 Intent 到达时的世代。
        val generation = deliveryWipe?.generation ?: InboxRuntime.INITIAL_WIPE_GENERATION
        intake = viewModelScope.launch {
            try {
                val waitingForRestore = atDelivery is AccountSessionState.Loading
                val restored = if (waitingForRestore) sessions.awaitInitialRestore() else atDelivery
                when (restored) {
                    is AccountSessionState.Ready -> importInto(restored.active, incoming, generation)
                    is AccountSessionState.Switching -> close(SESSION_CHANGED)
                    is AccountSessionState.Failure -> close("身份恢复失败，请打开应用重试后重新分享")
                    AccountSessionState.Loading -> close("无法确认本次分享的身份")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                close("读取或保存分享内容失败")
            }
        }
    }

    private suspend fun importInto(active: ActiveSession, intent: Intent, generation: Long) {
        if (sessions.currentSnapshot() !== active) {
            close(SESSION_CHANGED)
            return
        }
        val context = getApplication<Application>()
        val runtime = InboxRuntime.current(active) ?: InboxRuntime.bind(context, active)
        if (!runtime.isCurrent(generation)) {
            close(SESSION_CHANGED)
            return
        }
        mutableState.value = InboxShareState.Processing("正在导入…")
        coroutineScope {
            val work = async(start = CoroutineStart.LAZY) {
                // 在同一 Profile 的擦除屏障内检查持久配置；摄取事务会再次复核。
                when (runtime.isConfiguredForShare(generation)) {
                    null -> {
                        close(SESSION_CHANGED)
                        return@async
                    }
                    false -> {
                        close("请先打开应用设置身份，再重新分享")
                        return@async
                    }
                    true -> Unit
                }
                val result = InboxShareImport(context, runtime) {
                    isActive && runtime.isCurrent(generation)
                }.read(intent)
                if (!runtime.isCurrent(generation)) {
                    close(SESSION_CHANGED)
                } else if (result.imported) {
                    mutableState.value = InboxShareState.Imported(result.message, runtime, AccountBackgroundScope.from(active), generation)
                } else {
                    close(result.message)
                }
            }
            val guard = launch(start = CoroutineStart.UNDISPATCHED) {
                runtime.awaitRevocation(generation)
                close(SESSION_CHANGED)
                work.cancel()
            }
            try {
                work.await()
            } finally {
                guard.cancel()
            }
        }
    }

    suspend fun openInbox(state: InboxShareState.Imported, navigate: (AccountBackgroundScope) -> Boolean): Boolean {
        val opened = state.runtime.withCurrentSession(state.wipeGeneration) {
            if (mutableState.value !== state) return@withCurrentSession false
            close(state.message)
            navigate(state.account)
        }
        if (opened == null && mutableState.value === state) close(SESSION_CHANGED)
        return opened == true
    }

    fun cancel() {
        intake?.cancel()
        if (mutableState.value is InboxShareState.Processing || mutableState.value is InboxShareState.Imported) {
            close("本次导入已取消")
        }
    }

    private fun close(message: String) {
        mutableState.value = InboxShareState.Closed(message)
    }

    private companion object {
        const val SESSION_CHANGED = "身份已切换或数据已清除，本次导入已取消"
    }
}
