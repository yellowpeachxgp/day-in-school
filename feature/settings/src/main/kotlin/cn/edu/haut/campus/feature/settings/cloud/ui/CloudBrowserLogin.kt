package cn.edu.haut.campus.feature.settings.cloud.ui

import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.MobileAuthTransactionStart
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.CloudLoginSupersededException
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface CloudBrowserLoginTransport {
    suspend fun poll(transaction: MobileAuthTransactionStart): String?
    suspend fun exchange(transaction: MobileAuthTransactionStart, appTicket: String): XpeachCloudAccountProfile
}

private object CampusCloudBrowserTransport : CloudBrowserLoginTransport {
    override suspend fun poll(transaction: MobileAuthTransactionStart) = withContext(Dispatchers.IO) {
        CampusCloudOidcHelper.pollMobileAuthTransactionTicket(transaction.loginTxn)
    }

    override suspend fun exchange(transaction: MobileAuthTransactionStart, appTicket: String) = withContext(Dispatchers.IO) {
        CampusCloudOidcHelper.exchangeMobileTicketForAccount(
            loginTxn = transaction.loginTxn, appTicket = appTicket, codeVerifier = transaction.pkce.codeVerifier
        )
    }
}

class OwnedBrowserLogin internal constructor(
    internal val transaction: MobileAuthTransactionStart,
    internal val owner: CloudLoginScope,
    internal val transport: CloudBrowserLoginTransport
) {
    internal val consumeLock = Mutex()
    internal var callbackTicket: String? = null
}

/** 深链可以重新打开云账号页，待处理事务和票据始终使用同一份发起归属。 */
object CloudBrowserLogin {
    class Callback internal constructor(internal val ticket: String, internal val login: OwnedBrowserLogin?) {
        val isForPendingLogin: Boolean get() = login != null
    }

    private val lock = Any()
    private var pending: OwnedBrowserLogin? = null
    private val received = MutableStateFlow<OwnedBrowserLogin?>(null)
    internal val receivedCallbacks = received.asStateFlow()

    fun register(
        transaction: MobileAuthTransactionStart,
        owner: CloudLoginScope,
        transport: CloudBrowserLoginTransport = CampusCloudBrowserTransport
    ): OwnedBrowserLogin = synchronized(lock) {
        pending?.let { discardLocked(it) }
        OwnedBrowserLogin(transaction, owner, transport).also { pending = it }
    }

    fun parseCallback(uri: String?): Callback? {
        val (ticket, transactionId) = CampusCloudOidcHelper.extractCallbackTicketAndTxn(uri) ?: return null
        val login = synchronized(lock) {
            pending?.takeIf { it.transaction.loginTxn == transactionId && isPendingLocked(it) }
        }
        return Callback(ticket, login)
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
        pending?.takeIf { isPendingLocked(it) && it.owner.profileId == profileId && it.owner.profileGeneration == profileGeneration }
    }

    fun discard(login: OwnedBrowserLogin): Boolean = synchronized(lock) { discardLocked(login) }

    private fun discardLocked(login: OwnedBrowserLogin): Boolean {
        if (pending !== login) return false
        pending = null
        login.callbackTicket = null
        received.value = null
        return true
    }

    private fun isPendingLocked(login: OwnedBrowserLogin): Boolean {
        if (pending !== login) return false
        if (System.currentTimeMillis() < login.transaction.expiresAtEpochMillis) return true
        discardLocked(login)
        return false
    }

    internal suspend fun consume(login: OwnedBrowserLogin, actions: XPeachCloudUiAction): XpeachCloudAccountProfile? =
        login.consumeLock.withLock {
            if (!synchronized(lock) { isPendingLocked(login) }) return@withLock null
            requireCurrentOwner(login, actions)
            val callbackTicket = synchronized(lock) { login.callbackTicket }
            val polled = if (callbackTicket.isNullOrBlank()) login.transport.poll(login.transaction) else callbackTicket
            requireCurrentOwner(login, actions)
            val ticket = synchronized(lock) {
                if (!isPendingLocked(login)) return@synchronized null
                val accepted = login.callbackTicket ?: polled
                if (!accepted.isNullOrBlank()) discardLocked(login)
                accepted
            }
            if (ticket.isNullOrBlank()) return@withLock null
            login.transport.exchange(login.transaction, ticket)
        }

    private suspend fun requireCurrentOwner(login: OwnedBrowserLogin, actions: XPeachCloudUiAction) {
        if (actions.captureCloudLoginScope() == login.owner) return
        discard(login)
        throw CloudLoginSupersededException()
    }
}
