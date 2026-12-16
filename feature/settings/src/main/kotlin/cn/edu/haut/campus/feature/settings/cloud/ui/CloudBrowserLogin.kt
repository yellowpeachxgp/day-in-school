package cn.edu.haut.campus.feature.settings.cloud.ui

import android.content.Context
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.MobileAuthTransactionStart
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CloudBrowserPendingStore
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.CloudLoginSupersededException
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

interface CloudBrowserLoginTransport {
    suspend fun poll(transactionId: String): String?
    suspend fun exchange(transactionId: String, appTicket: String, verifier: String): XpeachCloudAccountProfile
}

private object CampusCloudBrowserTransport : CloudBrowserLoginTransport {
    override suspend fun poll(transactionId: String) = withContext(Dispatchers.IO) {
        CampusCloudOidcHelper.pollMobileAuthTransactionTicket(transactionId)
    }

    override suspend fun exchange(transactionId: String, appTicket: String, verifier: String) = withContext(Dispatchers.IO) {
        CampusCloudOidcHelper.exchangeMobileTicketForAccount(
            loginTxn = transactionId, appTicket = appTicket, codeVerifier = verifier
        )
    }
}

class OwnedBrowserLogin internal constructor(
    internal val persisted: CloudBrowserPendingStore.Pending,
    internal val transport: CloudBrowserLoginTransport
) {
    internal val owner get() = persisted.owner
    internal val consumeLock = Mutex()
    internal var callbackTicket: String? = null
    internal var revoking = false
}

/** 深链可以重新打开云账号页，待办和回跳仍使用同一个发起归属。 */
object CloudBrowserLogin {
    class Callback internal constructor(
        internal val ticket: String,
        internal val transactionId: String,
        internal val login: OwnedBrowserLogin? = null
    )

    private class ProcessState(private val app: Context, val sessions: AccountSessionCoordinator) {
        private var storage: Pair<String, CloudBrowserPendingStore>? = null
        var loadedFor: ActiveSession? = null
        var pending: OwnedBrowserLogin? = null

        fun storeFor(profileId: String): CloudBrowserPendingStore =
            storage?.takeIf { it.first == profileId }?.second
                ?: CloudBrowserPendingStore(app, profileId).also { storage = profileId to it }
    }

    private val lock = Any()
    private var process: ProcessState? = null
    private var resumedTransport: CloudBrowserLoginTransport = CampusCloudBrowserTransport
    private val received = MutableStateFlow<OwnedBrowserLogin?>(null)
    internal val receivedCallbacks = received.asStateFlow()

    fun attach(context: Context) {
        synchronized(lock) {
            if (process == null) {
                process = ProcessState(context.applicationContext, AccountSessionCoordinator.getInstance(context))
            }
        }
    }

    /** 磁盘分区由档案擦除事务清理。这里同时让已发起的轮询和回跳失去本进程的句柄。 */
    fun registerWipe(active: ActiveSession) {
        active.repository.profileDataWiper.registerBeforeWipeHook("cloud_browser_login_memory") {
            synchronized(lock) {
                val state = process ?: return@synchronized
                val login = state.pending ?: return@synchronized
                if (login.owner.profileId != active.profileId) return@synchronized
                login.revoking = true
                login.callbackTicket = null
                state.pending = null
                received.value = null
            }
        }
    }

    suspend fun restorePending() {
        val state = synchronized(lock) { process } ?: return
        val active = (state.sessions.states.first {
            it is AccountSessionState.Ready || it is AccountSessionState.Failure
        } as? AccountSessionState.Ready)?.active ?: return
        withContext(Dispatchers.IO) {
            state.sessions.withActiveSession(active.profileId, active.generation) { current ->
                if (current !== active) return@withActiveSession
                val wiper = current.repository.profileDataWiper
                wiper.withProfileDataAccess(wiper.wipeState.value.generation, requireConfiguration = false) {
                    synchronized(lock) {
                        if (process !== state || state.loadedFor === current) return@synchronized
                        val previous = state.loadedFor
                        // 同一进程切档失败，旧世代号可复用，旧会话的浏览器结果不能交给新实例。
                        if (previous != null && previous.profileId == current.profileId &&
                            previous.generation == current.generation
                        ) {
                            state.pending?.let { discardLocked(it) }
                            state.loadedFor = current
                            return@synchronized
                        }
                        state.pending?.callbackTicket = null
                        received.value = null
                        state.pending = state.storeFor(current.profileId).restore(System.currentTimeMillis())
                            ?.takeIf { it.owner.profileGeneration == current.generation }
                            ?.let { OwnedBrowserLogin(it, resumedTransport) }
                        state.loadedFor = current
                    }
                }
            }
        }
    }

    suspend fun register(
        transaction: MobileAuthTransactionStart,
        owner: CloudLoginScope,
        transport: CloudBrowserLoginTransport = CampusCloudBrowserTransport
    ): OwnedBrowserLogin = withContext(Dispatchers.IO) {
        val state = synchronized(lock) { checkNotNull(process) { "浏览器登录存储尚未就绪" } }
        val persisted = CloudBrowserPendingStore.Pending(
            transaction.loginTxn, transaction.pkce.codeVerifier, transaction.expiresAtEpochMillis, owner
        )
        // 登记凭据与擦除共享世代锁，过期的发起动作不能在擦除结束后写回。
        state.sessions.withActiveSession(owner.profileId, owner.profileGeneration) { session ->
            var login: OwnedBrowserLogin? = null
            session.repository.cloudIdentityRepository.withCurrentCloudLoginScope(owner) {
                synchronized(lock) {
                    if (process !== state) throw CloudLoginSupersededException()
                    check(transaction.expiresAtEpochMillis > System.currentTimeMillis()) { "浏览器登录待办已过期" }
                    // 先持久提交，再允许调用方启动浏览器。
                    state.storeFor(owner.profileId).save(persisted)
                    state.pending?.callbackTicket = null
                    received.value = null
                    state.loadedFor = session
                    login = OwnedBrowserLogin(persisted, transport).also { state.pending = it }
                }
            }
            login
        } ?: throw CloudLoginSupersededException()
    }

    fun parseCallback(uri: String?): Callback? =
        CampusCloudOidcHelper.extractCallbackTicketAndTxn(uri)?.let { (ticket, txn) -> Callback(ticket, txn) }

    suspend fun stageCallback(callback: Callback, publish: (Callback) -> Unit) {
        restorePending()
        synchronized(lock) {
            val state = process ?: return
            val active = state.sessions.currentSnapshot() ?: return
            val login = state.pending?.takeIf {
                it.owner.profileId == active.profileId && it.owner.profileGeneration == active.generation &&
                    it.persisted.transactionId == callback.transactionId && isPendingLocked(it)
            } ?: return
            publish(Callback(callback.ticket, callback.transactionId, login))
        }
    }

    /** 在实际设置页面路由前校验。档案切换、Cloud 绑定提交和取消各自与导航共享边界。 */
    suspend fun navigateCallback(
        callback: Callback,
        sessions: AccountSessionCoordinator,
        active: ActiveSession,
        navigate: () -> Unit
    ): Boolean {
        val login = callback.login ?: return false
        if (login.owner.profileId != active.profileId || login.owner.profileGeneration != active.generation) return false
        return sessions.withActiveSession(active.profileId, active.generation) { session ->
            if (session.repository !== active.repository) return@withActiveSession false
            var applied = false
            session.repository.cloudIdentityRepository.withCurrentCloudLoginScope(login.owner) {
                synchronized(lock) {
                    if (isPendingLocked(login) && (login.callbackTicket == null || login.callbackTicket == callback.ticket)) {
                        login.callbackTicket = callback.ticket
                        navigate()
                        received.value = login
                        applied = true
                    }
                }
            }
            applied
        } == true
    }

    internal fun current(profileId: String, profileGeneration: Long): OwnedBrowserLogin? = synchronized(lock) {
        process?.pending
            ?.takeIf { it.owner.profileId == profileId && it.owner.profileGeneration == profileGeneration && isPendingLocked(it) }
    }

    fun discard(login: OwnedBrowserLogin): Boolean = synchronized(lock) { discardLocked(login) }

    private fun discardLocked(login: OwnedBrowserLogin, claiming: Boolean = false): Boolean {
        val state = process ?: return false
        if (state.pending !== login) return !claiming
        // 清理未确认时保留原句柄用于重试，同时停止本进程的回跳和轮询。
        login.revoking = true
        login.callbackTicket = null
        received.value = null
        val store = state.storeFor(login.owner.profileId)
        val removed = if (claiming) store.claim(login.persisted) else store.discard(login.persisted)
        if (removed) state.pending = null
        return removed
    }

    private fun isPendingLocked(login: OwnedBrowserLogin): Boolean {
        val state = process ?: return false
        if (state.pending !== login || login.revoking || state.loadedFor == null ||
            state.loadedFor !== state.sessions.currentSnapshot()
        ) return false
        if (System.currentTimeMillis() < login.persisted.expiresAtEpochMillis) return true
        discardLocked(login)
        return false
    }

    internal suspend fun consume(login: OwnedBrowserLogin, actions: XPeachCloudUiAction): XpeachCloudAccountProfile? =
        login.consumeLock.withLock {
            if (!synchronized(lock) { isPendingLocked(login) }) return@withLock null
            requireCurrentOwner(login, actions)
            val callbackTicket = synchronized(lock) { login.callbackTicket }
            val polled = if (callbackTicket.isNullOrBlank()) login.transport.poll(login.persisted.transactionId) else callbackTicket
            requireCurrentOwner(login, actions)
            val ticket = withContext(Dispatchers.IO) {
                synchronized(lock) {
                    if (!isPendingLocked(login)) return@synchronized null
                    val accepted = login.callbackTicket ?: polled
                    if (!accepted.isNullOrBlank() && !discardLocked(login, claiming = true)) throw IOException("无法领取浏览器登录待办")
                    accepted
                }
            }
            if (ticket.isNullOrBlank()) return@withLock null
            requireCurrentOwner(login, actions)
            login.transport.exchange(login.persisted.transactionId, ticket, login.persisted.verifier)
        }

    private suspend fun requireCurrentOwner(login: OwnedBrowserLogin, actions: XPeachCloudUiAction) {
        if (actions.captureCloudLoginScope() == login.owner) return
        discard(login)
        throw CloudLoginSupersededException()
    }
}
