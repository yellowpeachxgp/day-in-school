package cn.edu.haut.campus.feature.settings.cloud.ui

import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.MobileAuthTransactionStart
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.CloudLoginSupersededException
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

internal class OwnedBrowserLogin(val transaction: MobileAuthTransactionStart, val owner: CloudLoginScope) {
    val reading = AtomicBoolean()
}

/** 深链可能重新打开云账号页。只交接仍由同一 Profile 会话持有的授权。 */
internal object CloudBrowserLogin {
    private val pending = AtomicReference<OwnedBrowserLogin?>()

    fun register(transaction: MobileAuthTransactionStart, owner: CloudLoginScope): OwnedBrowserLogin =
        OwnedBrowserLogin(transaction, owner).also { pending.set(it) }

    fun current(profileId: String, profileGeneration: Long): OwnedBrowserLogin? = pending.get()?.takeIf {
        it.owner.profileId == profileId && it.owner.profileGeneration == profileGeneration
    }

    fun discard(login: OwnedBrowserLogin): Boolean = pending.compareAndSet(login, null)

    suspend fun consume(login: OwnedBrowserLogin, actions: XPeachCloudUiAction): XpeachCloudAccountProfile? {
        if (pending.get() !== login || !login.reading.compareAndSet(false, true)) return null
        try {
            val txn = login.transaction
            if (System.currentTimeMillis() >= txn.expiresAtEpochMillis || actions.captureCloudLoginScope() != login.owner) {
                discard(login)
                throw CloudLoginSupersededException()
            }
            val ticket = CampusCloudOidcHelper.consumeDeepLinkCallback(txn.loginTxn)?.first
                ?: withContext(Dispatchers.IO) { CampusCloudOidcHelper.pollMobileAuthTransactionTicket(txn.loginTxn) }
            if (ticket.isNullOrBlank() || !discard(login)) return null
            return withContext(Dispatchers.IO) {
                CampusCloudOidcHelper.exchangeMobileTicketForAccount(
                    loginTxn = txn.loginTxn, appTicket = ticket, codeVerifier = txn.pkce.codeVerifier
                )
            }
        } finally {
            login.reading.set(false)
        }
    }
}
