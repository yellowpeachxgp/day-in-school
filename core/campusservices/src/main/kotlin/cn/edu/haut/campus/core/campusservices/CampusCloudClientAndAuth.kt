package cn.edu.haut.campus.core.campusservices

import android.net.Uri
import cn.edu.haut.campus.core.model.AntiLostTagItem
import cn.edu.haut.campus.core.model.AntiLostTagReport
import cn.edu.haut.campus.core.model.CampusClubCategory
import cn.edu.haut.campus.core.model.CampusClubItem
import cn.edu.haut.campus.core.model.CampusCommunityBulletin
import cn.edu.haut.campus.core.model.CampusCommunityCloudCatalog
import cn.edu.haut.campus.core.model.CampusCompetitionCategory
import cn.edu.haut.campus.core.model.CampusCompetitionItem
import cn.edu.haut.campus.core.model.CampusMajorTrack
import cn.edu.haut.campus.core.model.CampusMomentsSnapshot
import cn.edu.haut.campus.core.model.MomentsIsbnCatalogEntry
import cn.edu.haut.campus.core.model.MomentsMatchedClue
import cn.edu.haut.campus.core.model.MomentsPostComment
import cn.edu.haut.campus.core.model.MomentsPostItem
import cn.edu.haut.campus.core.model.MomentsPostType
import cn.edu.haut.campus.core.model.MomentsTextbookListing
import cn.edu.haut.campus.core.model.PresetCampusCommunityCatalog
import cn.edu.haut.campus.core.model.PresetCampusMomentsCatalog
import cn.edu.haut.campus.core.model.PresetQqChannelItem
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

fun String?.cleanNullLiteral(fallback: String = ""): String {
    if (this == null) return fallback
    val trimmed = this.trim()
    if (trimmed.isEmpty()) return fallback
    val lower = trimmed.lowercase()
    if (lower == "null" || lower == "undefined" || lower == "none" || lower == "nil") {
        return fallback
    }
    val cleaned = trimmed
        .replace(Regex("\\s*·\\s*null\\b", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\bnull\\s*·\\s*", RegexOption.IGNORE_CASE), "")
        .trim()
    return cleaned.ifEmpty { fallback }
}

fun String?.cleanNullableLiteral(): String? =
    this.cleanNullLiteral("").takeIf { it.isNotEmpty() }

fun JSONObject.optCleanString(key: String, fallback: String = ""): String {
    if (!has(key) || isNull(key)) return fallback
    return optString(key, fallback).cleanNullLiteral(fallback)
}

fun JSONObject.optNullableCleanString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key, "").cleanNullableLiteral()
}

data class XpeachCloudAccountProfile(
    val cloudUserId: String,
    val ssoIssuer: String,
    val ssoSubject: String,
    val displayName: String,
    val peachBalanceMicropeach: Long,
    val holdSupported: Boolean = false,
    val linkedAtEpochMillis: Long,
    val accessToken: String = "",
    val refreshToken: String = "",
    val group: String = "默认分组",
    val affCode: String = ""
) {
    val peachBalance: Double
        get() = peachBalanceMicropeach.toDouble() / 10_000.0

    val formattedPeachBalance: String
        get() = "%.2f 🍑".format(peachBalance)
}

sealed interface NativeOidcLoginResult {
    data class Success(val profile: XpeachCloudAccountProfile) : NativeOidcLoginResult
    data class TotpRequired(val message: String) : NativeOidcLoginResult
    data class Failure(val message: String) : NativeOidcLoginResult
}

data class CloudSyncedParcelDto(
    val id: String,
    val trackingNumber: String,
    val carrierCode: String,
    val carrierName: String,
    val status: String,
    val pickupCode: String?,
    val stationName: String?,
    val itemTitle: String?,
    val rawNotificationText: String?
)

data class CloudSyncedReservationJobDto(
    val jobId: String,
    val planId: String,
    val areaCode: String,
    val areaName: String,
    val candidateSeats: List<String>,
    val slotWindow: String,
    val targetLocalDate: String,
    val targetLocalTime: String,
    val state: String,
    val externalBookingId: String?,
    val evidenceSha256: String?,
    val bookedSeatAlias: String? = null,
    val bookedRegionAlias: String? = null,
    val repeatDays: Int = 1,
    val remainingDays: Int = 1,
    val endLocalDate: String = targetLocalDate,
    val userIntentState: String = "ACTIVE",
    val externalExecutionState: String = "NOT_DISPATCHED",
    val schoolCancellationState: String = "NOT_REQUESTED",
    val displayStatus: String = state,
    val statusLabel: String = "",
    val billingState: String = "NOT_BILLED",
    val schoolBindingId: String? = null,
    val studentNo: String? = null
)

data class CloudSyncedOrderDto(
    val orderId: String,
    val jobId: String,
    val pricePeach: Double,
    val paymentState: String,
    val paidAtIso: String?,
    val createdAtIso: String
)

data class CloudUnsyncedPlanUpsertDto(
    val planId: String,
    val targetLocalDate: String,
    val targetLocalTime: String,
    val areaName: String,
    val candidateSeats: List<String>,
    val repeatDays: Int = 1,
    val remainingDays: Int = 1,
    val allowAlternativeSeat: Boolean = true,
    val studentNo: String? = null,
    val boundBindingId: String? = null,
    val boundConsentId: String? = null,
    val createdAuthVersion: Int = 0
)

/**
 * 云端预约报价单（cloud 338d501+ `GET /api/v1/reservation-quote`，PRICE_QUOTE 语义）。
 * 真实契约 envelope：{quote_id, cloud_user_id, amount_micropeach, price_version, unit,
 * issued_at, expires_at, quote_hash}——以 Cloud 真实响应为契约源头
 * （unit=PER_CONFIRMED_RESERVATION 按次计价，price_version 为不透明字符串版本标记）。
 *
 * - [amountMicropeach] 为严格整数微桃金额：解析期已拒绝字符串/浮点/负值/null/超界值，
 *   以及未知 unit / 畸形 price_version / 多字段不一致的报价（保守失败，绝不暗选金额）；
 * - [priceVersion] 为不透明版本标记 token：Cloud 真实契约下发非空字符串，
 *   已发布旧契约的整数版本在解析期归一化为十进制字符串；
 * - [quoteId] 可空：报价只用于漂移检测而无 quote_id 时，创建路径只走 expected_price 钉价；
 * - [expiresAtEpochMillis] 为已验证未过期的截止时间（缺省为服务端未提供）。
 */
data class CloudReservationQuote(
    val quoteId: String?,
    val amountMicropeach: Long,
    val priceVersion: String?,
    val unit: String?,
    val cloudUserId: String?,
    val expiresAtEpochMillis: Long?
) {
    /** 兼容旧视图：钉价金额即 amount_micropeach */
    val priceMicropeach: Long get() = amountMicropeach
}

data class CloudSyncItemOutcome(
    val itemType: String,
    val itemId: String,
    val status: String,
    val reason: String? = null
)

data class CloudSyncSnapshotResult(
    val cloudUserId: String,
    val ssoSubject: String,
    val displayName: String,
    val peachBalance: Double,
    val peachUsed: Double,
    val group: String,
    val affCode: String,
    val boundStudentNo: String?,
    val jobs: List<CloudSyncedReservationJobDto>,
    val orders: List<CloudSyncedOrderDto>,
    val parcels: List<CloudSyncedParcelDto>,
    val campusContent: CampusCommunityCloudCatalog? = null,
    val campusContentRawJson: String? = null,
    val authVersion: Int = 1,
    val syncStatus: String = "FULLY_SYNCED",
    val syncSummaryMessage: String = "云端数据已完整同步",
    val needsReconfirmationBindingStudentNos: List<String> = emptyList(),
    val needsReconfirmationPlanIds: List<String> = emptyList(),
    val itemOutcomes: List<CloudSyncItemOutcome> = emptyList(),
    val parcelSnapshotComplete: Boolean = true,
    val addedParcelCount: Int = 0,
    val bookingSnapshotComplete: Boolean = true
)

data class PkcePair(
    val codeVerifier: String,
    val codeChallenge: String,
    val codeChallengeMethod: String = "S256"
)

data class MobileAuthTransactionStart(
    val loginTxn: String,
    val authorizeUrl: String,
    val pkce: PkcePair,
    val expiresAtEpochMillis: Long
)

object CampusCloudOidcHelper {
    const val DEFAULT_CLOUD_BASE_URL = "https://campus.yellowpeachxgp.com"
    const val DEFAULT_SSO_ISSUER = "https://sso.xpeach.codes/t/acme"
    const val APP_LINK_CALLBACK_PREFIX = "https://campus.yellowpeachxgp.com/app-link/auth/callback"

    private val secureRandom = SecureRandom()

    fun generatePkcePair(): PkcePair {
        val raw = ByteArray(32)
        secureRandom.nextBytes(raw)
        val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        return PkcePair(
            codeVerifier = verifier,
            codeChallenge = computeS256Challenge(verifier),
            codeChallengeMethod = "S256"
        )
    }

    fun computeS256Challenge(codeVerifier: String): String {
        require(codeVerifier.length in 43..128) {
            "PKCE code_verifier 长度必须在 43..128 之间"
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(codeVerifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildLocalOrRemoteTransaction(
        installEphemeralId: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): MobileAuthTransactionStart {
        require(installEphemeralId.length >= 8) { "install_ephemeral_id 长度不足" }
        val pkce = generatePkcePair()
        val txnBytes = ByteArray(16)
        secureRandom.nextBytes(txnBytes)
        val loginTxn = "txn_" + Base64.getUrlEncoder().withoutPadding().encodeToString(txnBytes)
        val cleanBase = cloudBaseUrl.trimEnd('/')
        return MobileAuthTransactionStart(
            loginTxn = loginTxn,
            authorizeUrl = "$cleanBase/api/v1/auth/oidc/start?txn=$loginTxn&code_challenge=${pkce.codeChallenge}&code_challenge_method=S256",
            pkce = pkce,
            expiresAtEpochMillis = nowEpochMillis + 5 * 60 * 1000L
        )
    }

    /**
     * 向 https://campus.yellowpeachxgp.com/api/v1/auth/mobile/start 发起真实 OIDC PKCE 登录事务，
     * 返回服务端签发的 loginTxn 与跳转到 sso.xpeach.codes 的 authorizeUrl。
     */
    fun startRemoteMobileAuthTransaction(
        installEphemeralId: String,
        deviceLabel: String = "DayInSchool Android",
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): MobileAuthTransactionStart {
        val safeEphId = if (installEphemeralId.length >= 8) installEphemeralId else "eph_${installEphemeralId}_android"
        val pkce = generatePkcePair()
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val reqJson = JSONObject()
            .put("install_ephemeral_id", safeEphId)
            .put("code_challenge", pkce.codeChallenge)
            .put("code_challenge_method", "S256")
            .put("device_label", deviceLabel)
            .toString()

        val respText = httpJsonRequest(
            method = "POST",
            url = "$cleanBase/api/v1/auth/mobile/start",
            bodyJson = reqJson,
            bearerToken = null
        )
        val root = JSONObject(respText)
        if (!root.optBoolean("ok", false)) {
            val errMsg = root.optJSONObject("error")?.optString("message") ?: "启动 SSO 登录事务失败"
            throw IllegalStateException(errMsg)
        }
        val data = root.getJSONObject("data")
        val loginTxn = data.getString("login_txn")
        val authorizeUrl = validateAllowedCloudUrl(data.getString("authorize_url")).toString()
        return MobileAuthTransactionStart(
            loginTxn = loginTxn,
            authorizeUrl = authorizeUrl,
            pkce = pkce,
            expiresAtEpochMillis = System.currentTimeMillis() + 15 * 60 * 1000L
        )
    }

    /**
     * 原生 OIDC 直连登录：在 App 原生表单中输入 XPeach 用户名/邮箱、密码（及可选 6 位 2FA TOTP 验证码），
     * 由 Campus Cloud BFF 与 XPeach SSO 主站直接完成认证、签发长期会话并同步最新 🍑 余额。
     */
    fun loginWithNativeOidcCredentials(
        identifier: String,
        password: String,
        totpCode: String? = null,
        installEphemeralId: String,
        deviceLabel: String = "HautCampus Android Native OIDC",
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): NativeOidcLoginResult {
        val cleanId = identifier.trim()
        if (cleanId.isEmpty() || password.isEmpty()) {
            return NativeOidcLoginResult.Failure("请输入 XPeach 用户名（或邮箱）与登录密码")
        }
        val safeEphId = if (installEphemeralId.length >= 8) installEphemeralId else "eph_${installEphemeralId}_android"
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val reqObj = JSONObject()
            .put("identifier", cleanId)
            .put("password", password)
            .put("install_ephemeral_id", safeEphId)
            .put("device_label", deviceLabel)
        if (!totpCode.isNullOrBlank()) {
            reqObj.put("totp_code", totpCode.trim())
        }

        val respRaw = runCatching {
            httpJsonRequest(
                method = "POST",
                url = "$cleanBase/api/v1/auth/oidc/native-login",
                bodyJson = reqObj.toString(),
                bearerToken = null
            )
        }.getOrElse { err ->
            return NativeOidcLoginResult.Failure(err.message ?: "连接 XPeach 认证中心失败")
        }
        val root = runCatching { JSONObject(respRaw) }.getOrElse {
            return NativeOidcLoginResult.Failure("认证响应格式异常")
        }
        if (!root.optBoolean("ok", false)) {
            val errMsg = root.optJSONObject("error")?.optString("message") ?: "XPeach 用户名/邮箱或密码不正确"
            return NativeOidcLoginResult.Failure(errMsg)
        }
        val code = root.optString("code")
        val data = root.optJSONObject("data") ?: JSONObject()
        if (code == "TOTP_REQUIRED" || (data.optBoolean("totp_required", false) && !data.has("access_token"))) {
            val msg = data.optString("message").ifBlank { "该账号已开启两步验证 (2FA)，请输入 6 位动态验证码。" }
            return NativeOidcLoginResult.TotpRequired(msg)
        }

        val accessToken = data.getString("access_token")
        val refreshToken = data.optCleanString("refresh_token")
        val cloudUserId = data.getString("cloud_user_id")
        val ssoIssuer = data.optCleanString("sso_issuer", DEFAULT_SSO_ISSUER)
        val ssoSubject = data.getString("sso_subject")
        val displayName = data.optCleanString("username").ifBlank {
            data.optCleanString("display_name").ifBlank { ssoSubject }
        }

        var peachBalance = data.optDouble("peach_balance", 0.0)
        if (peachBalance.isNaN()) peachBalance = 0.0
        var holdSupported = false
        runCatching {
            val walletRaw = httpJsonRequest(
                method = "GET",
                url = "$cleanBase/api/v1/me/wallet",
                bodyJson = null,
                bearerToken = accessToken
            )
            val walletRoot = JSONObject(walletRaw)
            if (walletRoot.optBoolean("ok", false)) {
                val wData = walletRoot.getJSONObject("data")
                if (wData.has("peach_balance")) {
                    val livePeach = wData.optDouble("peach_balance", peachBalance)
                    if (!livePeach.isNaN()) peachBalance = livePeach
                }
                holdSupported = wData.optBoolean("hold_supported", false)
            }
        }
        val storedBalanceUnits = kotlin.math.round(peachBalance * 10_000.0).toLong()

        return NativeOidcLoginResult.Success(
            XpeachCloudAccountProfile(
                cloudUserId = cloudUserId,
                ssoIssuer = ssoIssuer,
                ssoSubject = ssoSubject,
                displayName = displayName,
                peachBalanceMicropeach = storedBalanceUnits,
                holdSupported = holdSupported,
                linkedAtEpochMillis = System.currentTimeMillis(),
                accessToken = accessToken,
                refreshToken = refreshToken
            )
        )
    }

    /**
     * 查询移动端 OIDC 授权事务状态：当用户在系统浏览器完成一键授权切回 App 时，
     * 自动读取已验证的 app_ticket 并使用本地 PKCE code_verifier 完成会话绑定，无需手动粘贴凭据。
     */
    fun pollMobileAuthTransactionTicket(
        loginTxn: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): String? {
        if (loginTxn.isBlank()) return null
        return runCatching {
            val cleanBase = cloudBaseUrl.trimEnd('/')
            val raw = httpJsonRequest(
                method = "GET",
                url = "$cleanBase/api/v1/auth/mobile/status?txn=${Uri.encode(loginTxn.trim())}",
                bodyJson = null,
                bearerToken = null
            )
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val data = root.optJSONObject("data") ?: return null
            val ticket = data.optCleanString("app_ticket")
            if (ticket.startsWith("tkt_")) ticket else null
        }.getOrNull()
    }

    /**
     * 当 WebView / App Link 捕获到 /app-link/auth/callback?ticket=tkt_...&txn=txn_... 后，
     * 使用单次 app_ticket 与 PKCE code_verifier 向 Campus Cloud 兑换会话并拉取真实用户信息与 🍑 钱包余额。
     */
    fun exchangeMobileTicketForAccount(
        loginTxn: String,
        appTicket: String,
        codeVerifier: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): XpeachCloudAccountProfile {
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val reqJson = JSONObject()
            .put("login_txn", loginTxn)
            .put("app_ticket", appTicket)
            .put("code_verifier", codeVerifier)
            .toString()

        val exchangeRaw = httpJsonRequest(
            method = "POST",
            url = "$cleanBase/api/v1/auth/mobile/exchange",
            bodyJson = reqJson,
            bearerToken = null
        )
        val exchangeRoot = JSONObject(exchangeRaw)
        if (!exchangeRoot.optBoolean("ok", false)) {
            val errMsg = exchangeRoot.optJSONObject("error")?.optCleanString("message")?.ifBlank { null } ?: "兑换 XPEACH SSO 凭据失败"
            throw IllegalStateException(errMsg)
        }
        val sessionData = exchangeRoot.getJSONObject("data")
        val accessToken = sessionData.getString("access_token")
        val refreshToken = sessionData.optCleanString("refresh_token")
        val cloudUserId = sessionData.getString("cloud_user_id")
        val ssoIssuer = sessionData.optCleanString("sso_issuer", DEFAULT_SSO_ISSUER)
        val ssoSubject = sessionData.getString("sso_subject")
        val displayName = sessionData.optCleanString("username").ifBlank {
            sessionData.optCleanString("display_name").ifBlank { ssoSubject }
        }

        var peachBalance = sessionData.optDouble("peach_balance", 0.0)
        if (peachBalance.isNaN()) peachBalance = 0.0
        var holdSupported = false
        runCatching {
            val walletRaw = httpJsonRequest(
                method = "GET",
                url = "$cleanBase/api/v1/me/wallet",
                bodyJson = null,
                bearerToken = accessToken
            )
            val walletRoot = JSONObject(walletRaw)
            if (walletRoot.optBoolean("ok", false)) {
                val wData = walletRoot.getJSONObject("data")
                if (wData.has("peach_balance")) {
                    val livePeach = wData.optDouble("peach_balance", peachBalance)
                    if (!livePeach.isNaN()) peachBalance = livePeach
                }
                holdSupported = wData.optBoolean("hold_supported", false)
            }
        }
        val storedBalanceUnits = kotlin.math.round(peachBalance * 10_000.0).toLong()

        return XpeachCloudAccountProfile(
            cloudUserId = cloudUserId,
            ssoIssuer = ssoIssuer,
            ssoSubject = ssoSubject,
            displayName = displayName,
            peachBalanceMicropeach = storedBalanceUnits,
            holdSupported = holdSupported,
            linkedAtEpochMillis = System.currentTimeMillis(),
            accessToken = accessToken,
            refreshToken = refreshToken
        )
    }

    /**
     * 从 Campus Cloud 实时拉取 XPeach 主站最新 🍑 余额
     */
    fun fetchLivePeachBalance(
        accessToken: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): Double? {
        if (accessToken.isBlank()) return null
        val transport = httpTransport ?: ::httpJsonRequest
        return runCatching {
            val cleanBase = cloudBaseUrl.trimEnd('/')
            val walletRaw = transport(
                "GET",
                "$cleanBase/api/v1/me/wallet",
                null,
                accessToken,
                emptyMap()
            )
            val walletRoot = JSONObject(walletRaw)
            if (!walletRoot.optBoolean("ok", false)) return null
            val wData = walletRoot.getJSONObject("data")
            val v = wData.optDouble("peach_balance", Double.NaN)
            if (v.isNaN()) null else v
        }.getOrNull()
    }

    internal data class ScopedCloudAuthMetadata(
        val authVersion: Int,
        val bindingId: String?,
        val consentId: String?,
        val confirmedByClientAction: Boolean = false
    )

    internal data class ScopedCloudPlanProvenance(
        val planId: String,
        val studentNo: String,
        val authVersion: Int,
        val bindingId: String,
        val consentId: String
    )

    private val scopedAuthMetadataCache =
        java.util.concurrent.ConcurrentHashMap<String, ScopedCloudAuthMetadata>()

    private val confirmedAuthMetadataStore =
        java.util.concurrent.ConcurrentHashMap<String, ScopedCloudAuthMetadata>()

    private val confirmedPlanProvenanceStore =
        java.util.concurrent.ConcurrentHashMap<String, ScopedCloudPlanProvenance>()

    @Volatile
    private var persistentAuthStoreFile: java.io.File =
        java.io.File(
            java.io.File(System.getProperty("user.dir", "."), ".haut_cloud_auth_store"),
            "haut_campus_cloud_auth_confirmations_v1.json"
        )

    @Volatile
    private var persistentStoreLoaded = false

    private val persistenceLock = Any()

    fun configurePersistentAuthStorageDir(storageDir: java.io.File) {
        synchronized(persistenceLock) {
            val targetFile = java.io.File(storageDir, "haut_campus_cloud_auth_confirmations_v1.json")
            if (persistentAuthStoreFile.absolutePath != targetFile.absolutePath) {
                persistentAuthStoreFile = targetFile
                persistentStoreLoaded = false
                reloadPersistedAuthStoreLocked()
                persistentStoreLoaded = true
            }
        }
    }

    internal fun configurePersistentAuthStoreFileForTest(targetFile: java.io.File) {
        synchronized(persistenceLock) {
            persistentAuthStoreFile = targetFile
            persistentStoreLoaded = false
        }
    }

    private fun computeStorePayloadSha256(confirmedJson: String, plansJson: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$confirmedJson|$plansJson".toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    internal fun ensurePersistentAuthStoreLoaded() {
        if (persistentStoreLoaded) return
        synchronized(persistenceLock) {
            if (persistentStoreLoaded) return
            reloadPersistedAuthStoreLocked()
            persistentStoreLoaded = true
        }
    }

    private fun reloadPersistedAuthStoreLocked() {
        try {
            val file = persistentAuthStoreFile
            if (!file.exists()) return
            val raw = file.readText(StandardCharsets.UTF_8)
            if (raw.isBlank()) return
            val root = JSONObject(raw)
            val confirmedObj = root.optJSONObject("confirmed_auth") ?: JSONObject()
            val plansObj = root.optJSONObject("confirmed_plans") ?: JSONObject()
            val recordedSha = root.optCleanString("sha256")
            if (recordedSha.isNotEmpty()) {
                val expectedSha = computeStorePayloadSha256(confirmedObj.toString(), plansObj.toString())
                if (recordedSha != expectedSha) {
                    // Corrupted or tampered persistence file -> fail-closed!
                    confirmedAuthMetadataStore.clear()
                    confirmedPlanProvenanceStore.clear()
                    return
                }
            }
            val keys = confirmedObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = confirmedObj.optJSONObject(k) ?: continue
                val meta = ScopedCloudAuthMetadata(
                    authVersion = v.optInt("authVersion", 0),
                    bindingId = v.optCleanString("bindingId").ifBlank { null },
                    consentId = v.optCleanString("consentId").ifBlank { null },
                    confirmedByClientAction = v.optBoolean("confirmedByClientAction", true)
                )
                confirmedAuthMetadataStore[k] = meta
                if (!scopedAuthMetadataCache.containsKey(k)) {
                    scopedAuthMetadataCache[k] = meta
                }
            }
            val pKeys = plansObj.keys()
            while (pKeys.hasNext()) {
                val k = pKeys.next()
                val v = plansObj.optJSONObject(k) ?: continue
                val prov = ScopedCloudPlanProvenance(
                    planId = v.optCleanString("planId"),
                    studentNo = v.optCleanString("studentNo"),
                    authVersion = v.optInt("authVersion", 0),
                    bindingId = v.optCleanString("bindingId"),
                    consentId = v.optCleanString("consentId")
                )
                if (prov.planId.isNotEmpty()) {
                    confirmedPlanProvenanceStore[k] = prov
                }
            }
        } catch (_: Exception) {
            // Corrupted JSON -> fail-closed: clear unverified confirmations
            confirmedAuthMetadataStore.clear()
            confirmedPlanProvenanceStore.clear()
        }
    }

    /** 清除本机缓存。授权凭据文件跨档案共享，只能按已绑定的服务地址与云用户精确移除。 */
    fun wipeLocalAuthForAccount(storageDir: java.io.File, cloudBaseUrl: String, cloudUserId: String) {
        require(cloudUserId.isNotBlank() && '|' !in cloudUserId)
        val prefix = "${cloudBaseUrl.trim().trimEnd('/').lowercase()}|sub:${cloudUserId.trim()}|"
        synchronized(persistenceLock) {
            configurePersistentAuthStorageDir(storageDir)
            ensurePersistentAuthStoreLoaded()
            // 直接从磁盘过滤，不能用可能缺行的进程内快照覆盖其他档案。损坏或不可读时保留原件。
            if (persistentAuthStoreFile.exists()) {
                val root = JSONObject(persistentAuthStoreFile.readText(StandardCharsets.UTF_8))
                val auth = root.getJSONObject("confirmed_auth")
                val plans = root.getJSONObject("confirmed_plans")
                val digest = root.optCleanString("sha256")
                check(digest.isEmpty() || digest == computeStorePayloadSha256(auth.toString(), plans.toString())) {
                    "共享授权缓存校验失败，请重试清除"
                }
                var changed = false
                for (entries in listOf(auth, plans)) {
                    val owned = entries.keys().asSequence().filter { it.startsWith(prefix) }.toList()
                    for (key in owned) {
                        entries.remove(key)
                        changed = true
                    }
                }
                if (changed) {
                    root.put("sha256", computeStorePayloadSha256(auth.toString(), plans.toString()))
                    writeCampusAuthStoreLocked(persistentAuthStoreFile, root)
                }
            }
            scopedAuthMetadataCache.keys.removeAll { it.startsWith(prefix) }
            confirmedAuthMetadataStore.keys.removeAll { it.startsWith(prefix) }
            confirmedPlanProvenanceStore.keys.removeAll { it.startsWith(prefix) }
        }
    }

    private fun flushPersistedAuthStoreStrict() {
        synchronized(persistenceLock) {
            try {
                val confirmedObj = JSONObject()
                for ((k, v) in confirmedAuthMetadataStore.entries.sortedBy { it.key }) {
                    confirmedObj.put(
                        k,
                        JSONObject()
                            .put("authVersion", v.authVersion)
                            .put("bindingId", v.bindingId.orEmpty())
                            .put("consentId", v.consentId.orEmpty())
                            .put("confirmedByClientAction", v.confirmedByClientAction)
                    )
                }
                val plansObj = JSONObject()
                for ((k, v) in confirmedPlanProvenanceStore.entries.sortedBy { it.key }) {
                    plansObj.put(
                        k,
                        JSONObject()
                            .put("planId", v.planId)
                            .put("studentNo", v.studentNo)
                            .put("authVersion", v.authVersion)
                            .put("bindingId", v.bindingId)
                            .put("consentId", v.consentId)
                    )
                }
                val sha256 = computeStorePayloadSha256(confirmedObj.toString(), plansObj.toString())
                val root = JSONObject()
                    .put("confirmed_auth", confirmedObj)
                    .put("confirmed_plans", plansObj)
                    .put("sha256", sha256)
                writeCampusAuthStoreLocked(persistentAuthStoreFile, root)
            } catch (e: Exception) {
                throw IllegalStateException("授权确认信息持久化落盘失败，已拒绝生效", e)
            }
        }
    }

    internal fun extractTokenAccountScope(accessToken: String): String {
        val clean = accessToken.trim()
        if (clean.isEmpty()) return "anon"
        val parts = clean.split('.')
        if (parts.size >= 2) {
            val payloadJson = runCatching {
                String(java.util.Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
            }.getOrNull()
            val sub = payloadJson?.let { runCatching { JSONObject(it).optCleanString("sub") }.getOrNull() }
            if (!sub.isNullOrBlank()) return "sub:$sub"
        }
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(clean.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return "tok:$digest"
    }

    internal fun buildAuthScopeKey(
        cloudBaseUrl: String,
        accessToken: String,
        schoolId: String = "haut",
        studentNo: String? = null
    ): String {
        val cleanBase = cloudBaseUrl.trim().trimEnd('/').lowercase()
        val accountScope = extractTokenAccountScope(accessToken)
        val cleanSchool = schoolId.trim().lowercase().ifEmpty { "haut" }
        val cleanSno = studentNo?.trim().orEmpty().ifEmpty { "*" }
        return "$cleanBase|$accountScope|$cleanSchool|$cleanSno"
    }

    internal fun buildPlanProvenanceKey(
        cloudBaseUrl: String,
        accessToken: String,
        planId: String
    ): String {
        val cleanBase = cloudBaseUrl.trim().trimEnd('/').lowercase()
        val accountScope = extractTokenAccountScope(accessToken)
        return "$cleanBase|$accountScope|plan:${planId.trim()}"
    }

    internal fun recordScopedPlanProvenance(
        cloudBaseUrl: String,
        accessToken: String,
        planId: String,
        studentNo: String,
        authVersion: Int,
        bindingId: String?,
        consentId: String?
    ) {
        if (accessToken.isBlank() || planId.isBlank()) return
        ensurePersistentAuthStoreLoaded()
        val cleanBind = bindingId?.trim().orEmpty()
        val cleanConsent = consentId?.trim().orEmpty()
        if (cleanBind.isEmpty() || cleanConsent.isEmpty() || authVersion <= 0) return
        val key = buildPlanProvenanceKey(cloudBaseUrl, accessToken, planId)
        val prev = confirmedPlanProvenanceStore[key]
        confirmedPlanProvenanceStore[key] = ScopedCloudPlanProvenance(
            planId = planId.trim(),
            studentNo = studentNo.trim(),
            authVersion = authVersion,
            bindingId = cleanBind,
            consentId = cleanConsent
        )
        try {
            flushPersistedAuthStoreStrict()
        } catch (e: Exception) {
            if (prev != null) {
                confirmedPlanProvenanceStore[key] = prev
            } else {
                confirmedPlanProvenanceStore.remove(key)
            }
            throw e
        }
    }

    internal fun resolveScopedPlanProvenance(
        cloudBaseUrl: String,
        accessToken: String,
        planId: String
    ): ScopedCloudPlanProvenance? {
        if (accessToken.isBlank() || planId.isBlank()) return null
        ensurePersistentAuthStoreLoaded()
        return confirmedPlanProvenanceStore[buildPlanProvenanceKey(cloudBaseUrl, accessToken, planId)]
    }

    fun resolveScopedPlanProvenanceStudentNo(
        cloudBaseUrl: String,
        accessToken: String,
        planId: String,
        expectedBindingId: String? = null
    ): String? {
        val prov = resolveScopedPlanProvenance(cloudBaseUrl, accessToken, planId) ?: return null
        if (!expectedBindingId.isNullOrBlank() && prov.bindingId != expectedBindingId.trim()) {
            return null
        }
        return prov.studentNo.trim().takeIf { it.isNotEmpty() && !it.contains("***") }
    }

    internal fun recordScopedAuthMetadata(
        cloudBaseUrl: String,
        accessToken: String,
        schoolId: String = "haut",
        studentNo: String?,
        authVersion: Int,
        bindingId: String?,
        consentId: String?,
        confirmedByClientAction: Boolean = true
    ) {
        if (accessToken.isBlank()) return
        ensurePersistentAuthStoreLoaded()
        val cleanSno = studentNo?.trim().orEmpty()
        val meta = ScopedCloudAuthMetadata(
            authVersion = authVersion.coerceAtLeast(0),
            bindingId = bindingId?.trim()?.takeIf { it.isNotEmpty() },
            consentId = consentId?.trim()?.takeIf { it.isNotEmpty() },
            confirmedByClientAction = confirmedByClientAction
        )
        val snoKey = if (cleanSno.isNotEmpty() && !cleanSno.contains("***")) {
            buildAuthScopeKey(cloudBaseUrl, accessToken, schoolId, cleanSno)
        } else {
            null
        }
        val wildcardKey = buildAuthScopeKey(cloudBaseUrl, accessToken, schoolId, null)
        val prevSnoCache = snoKey?.let { scopedAuthMetadataCache[it] }
        val prevSnoConfirmed = snoKey?.let { confirmedAuthMetadataStore[it] }
        val prevWildcardCache = scopedAuthMetadataCache[wildcardKey]
        val prevWildcardConfirmed = confirmedAuthMetadataStore[wildcardKey]

        if (snoKey != null) {
            scopedAuthMetadataCache[snoKey] = meta
            if (confirmedByClientAction && meta.authVersion > 0 && meta.bindingId != null && meta.consentId != null) {
                confirmedAuthMetadataStore[snoKey] = meta
            }
        }
        val existingWildcard = prevWildcardCache
        if (existingWildcard == null || cleanSno.isEmpty()) {
            scopedAuthMetadataCache[wildcardKey] = meta
            if (confirmedByClientAction && meta.authVersion > 0 && meta.bindingId != null && meta.consentId != null) {
                confirmedAuthMetadataStore[wildcardKey] = meta
            }
        } else if (existingWildcard.bindingId != null && existingWildcard.bindingId != meta.bindingId) {
            // Multiple bindings under the same account+school: do not guess bindingId in wildcard entry
            val multiWildcard = ScopedCloudAuthMetadata(
                authVersion = maxOf(existingWildcard.authVersion, meta.authVersion),
                bindingId = null,
                consentId = meta.consentId ?: existingWildcard.consentId,
                confirmedByClientAction = false
            )
            scopedAuthMetadataCache[wildcardKey] = multiWildcard
            confirmedAuthMetadataStore.remove(wildcardKey)
        } else {
            scopedAuthMetadataCache[wildcardKey] = meta
            if (confirmedByClientAction && meta.authVersion > 0 && meta.bindingId != null && meta.consentId != null) {
                confirmedAuthMetadataStore[wildcardKey] = meta
            }
        }
        if (confirmedByClientAction) {
            try {
                flushPersistedAuthStoreStrict()
            } catch (e: Exception) {
                // Fail-closed: rollback in-memory confirmed state if disk write fails!
                if (snoKey != null) {
                    if (prevSnoCache != null) scopedAuthMetadataCache[snoKey] = prevSnoCache else scopedAuthMetadataCache.remove(snoKey)
                    if (prevSnoConfirmed != null) confirmedAuthMetadataStore[snoKey] = prevSnoConfirmed else confirmedAuthMetadataStore.remove(snoKey)
                }
                if (prevWildcardCache != null) scopedAuthMetadataCache[wildcardKey] = prevWildcardCache else scopedAuthMetadataCache.remove(wildcardKey)
                if (prevWildcardConfirmed != null) confirmedAuthMetadataStore[wildcardKey] = prevWildcardConfirmed else confirmedAuthMetadataStore.remove(wildcardKey)
                throw e
            }
        }
    }

    internal fun resolveScopedAuthMetadata(
        cloudBaseUrl: String,
        accessToken: String,
        schoolId: String = "haut",
        studentNo: String? = null
    ): ScopedCloudAuthMetadata? {
        if (accessToken.isBlank()) return null
        ensurePersistentAuthStoreLoaded()
        val cleanSno = studentNo?.trim().orEmpty()
        if (cleanSno.isNotEmpty() && !cleanSno.contains("***")) {
            val key = buildAuthScopeKey(cloudBaseUrl, accessToken, schoolId, cleanSno)
            return scopedAuthMetadataCache[key] ?: confirmedAuthMetadataStore[key]
        }
        val wildcardKey = buildAuthScopeKey(cloudBaseUrl, accessToken, schoolId, null)
        return scopedAuthMetadataCache[wildcardKey] ?: confirmedAuthMetadataStore[wildcardKey]
    }

    internal fun simulateAppRestartKeepPersistedAuthForTest() {
        synchronized(persistenceLock) {
            scopedAuthMetadataCache.clear()
            confirmedAuthMetadataStore.clear()
            confirmedPlanProvenanceStore.clear()
            persistentStoreLoaded = false
            reloadPersistedAuthStoreLocked()
            persistentStoreLoaded = true
        }
    }

    internal fun clearScopedAuthMetadataForTest() {
        synchronized(persistenceLock) {
            scopedAuthMetadataCache.clear()
            confirmedAuthMetadataStore.clear()
            confirmedPlanProvenanceStore.clear()
            runCatching { if (persistentAuthStoreFile.exists()) persistentAuthStoreFile.delete() }
            persistentStoreLoaded = true
        }
    }

    /** 仅持有当前请求的待提交条目，不把学号键、原始响应或令牌附到同步结果。 */
    class SnapshotAuthUpdate {
        internal var entries: Map<String, ScopedCloudAuthMetadata> = emptyMap()
        fun publish() = synchronized(persistenceLock) {
            scopedAuthMetadataCache.putAll(entries)
            entries = emptyMap()
        }
    }

    private fun snapshotAuthMetadata(
        cloudBaseUrl: String, accessToken: String, data: JSONObject
    ): Map<String, ScopedCloudAuthMetadata> = buildMap {
        val owner = data.optJSONObject("user")?.optCleanString("cloud_user_id").orEmpty()
        val serverAuthVer = data.optInt("auth_version", 0)
        val consentsArr = data.optJSONArray("consents") ?: JSONArray()
        val latestConsentBySchool = mutableMapOf<String, String>()
        for (i in 0 until consentsArr.length()) {
            val c = consentsArr.optJSONObject(i) ?: continue
            if (c.optCleanString("withdrawn_at").isNotEmpty() || (c.has("cloud_user_id") && c.opt("cloud_user_id") != owner)) continue
            val sId = c.optCleanString("school_id", "haut").lowercase()
            val cId = c.optCleanString("id")
            if (cId.isNotEmpty()) {
                latestConsentBySchool[sId] = cId
            }
        }
        val bindingsArr = data.optJSONArray("school_bindings") ?: JSONArray()
        val activeBindingsBySchool = mutableMapOf<String, MutableList<Pair<String, ScopedCloudAuthMetadata>>>()
        for (i in 0 until bindingsArr.length()) {
            val b = bindingsArr.optJSONObject(i) ?: continue
            if (b.has("cloud_user_id") && b.opt("cloud_user_id") != owner) continue
            val sId = b.optCleanString("school_id", "haut").lowercase()
            val bId = b.optCleanString("id")
            val sno = b.optCleanString("student_no")
            val cId = b.optCleanString("consent_id").ifEmpty { latestConsentBySchool[sId].orEmpty() }
            val bVer = b.optInt("auth_version", serverAuthVer).coerceAtLeast(serverAuthVer)
            val bindKey = if (sno.isNotEmpty() && !sno.contains("***")) {
                buildAuthScopeKey(cloudBaseUrl, accessToken, sId, sno)
            } else {
                null
            }
            val prevMeta = bindKey?.let { confirmedAuthMetadataStore[it] ?: scopedAuthMetadataCache[it] }
            val keepConfirmed = prevMeta != null &&
                prevMeta.confirmedByClientAction &&
                prevMeta.authVersion == bVer &&
                prevMeta.bindingId == bId.takeIf { it.isNotEmpty() } &&
                prevMeta.consentId == cId.takeIf { it.isNotEmpty() }
            val meta = ScopedCloudAuthMetadata(
                authVersion = bVer,
                bindingId = bId.takeIf { it.isNotEmpty() },
                consentId = cId.takeIf { it.isNotEmpty() },
                confirmedByClientAction = keepConfirmed
            )
            if (bindKey != null) put(bindKey, meta)
            activeBindingsBySchool.getOrPut(sId) { mutableListOf() }.add(sno to meta)
        }
        for ((sId, list) in activeBindingsBySchool) {
            val distinctBindIds = list.mapNotNull { it.second.bindingId }.distinct()
            val distinctStudentNos = list.map { it.first }.filter { it.isNotEmpty() && !it.contains("***") }.distinct()
            val isSingleStudentScope =
                distinctBindIds.size == 1 || (distinctStudentNos.size == 1 && list.all { it.first == distinctStudentNos.first() })
            val wildcardMeta = if (isSingleStudentScope) list.last().second
                else ScopedCloudAuthMetadata(serverAuthVer, null, latestConsentBySchool[sId])
            put(buildAuthScopeKey(cloudBaseUrl, accessToken, sId, null), wildcardMeta)
        }
        if (activeBindingsBySchool.isEmpty() && serverAuthVer > 0) {
            val wildcardKey = buildAuthScopeKey(cloudBaseUrl, accessToken, "haut", null)
            put(wildcardKey, ScopedCloudAuthMetadata(serverAuthVer, null, latestConsentBySchool["haut"]))
        }
    }

    fun extractCallbackTicketAndTxn(url: String?): Pair<String, String>? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val uri = java.net.URI(url.trim())
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            val path = uri.rawPath.orEmpty()
            val isCustomScheme = scheme == "dayinschool" && host == "auth" && path.startsWith("/callback")
            val isHttpsAppLink = scheme == "https" &&
                host == "campus.yellowpeachxgp.com" &&
                path.startsWith("/app-link/auth/callback")
            if (!isCustomScheme && !isHttpsAppLink) return null
            val query = uri.rawQuery.orEmpty()
            var ticket = ""
            var txn = ""
            for (pair in query.split("&")) {
                val idx = pair.indexOf('=')
                if (idx <= 0) continue
                val k = java.net.URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8.name()).trim()
                val v = java.net.URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8.name()).trim()
                if (k == "ticket") ticket = v
                if (k == "txn") txn = v
            }
            if (ticket.startsWith("tkt_") && txn.startsWith("txn_")) ticket to txn else null
        }.getOrNull()
    }

    enum class BookingPlanPrimaryAction {
        EXECUTE_NOW,
        STOP_IN_FLIGHT_DELEGATION,
        CANCEL_QUEUED_DELEGATION,
        CANCEL_SCHOOL_SEAT,
        RETRY_OR_VERIFY_SEAT_CANCEL,
        VERIFY_UNKNOWN_STATUS,
        RECONFIRM_CLOUD_AUTH
    }

    data class BookingPlanActionPresentation(
        val actions: List<BookingPlanPrimaryAction>,
        val primaryButtonLabel: String,
        val secondaryButtonLabel: String? = null,
        val cautionCaption: String? = null
    )

    fun resolveBookingPlanActions(
        status: String,
        fireStatus: String = status,
        hasExternalBookingId: Boolean = false
    ): BookingPlanActionPresentation {
        return when {
            status in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") -> BookingPlanActionPresentation(
                actions = listOf(BookingPlanPrimaryAction.CANCEL_SCHOOL_SEAT),
                primaryButtonLabel = "学校退座",
                cautionCaption = if (status == "DELEGATION_STOPPED_SCHOOL_CONFIRMED") {
                    "后续委托与自动续期已停止；此处操作为向学校图书馆发起退座释放"
                } else null
            )
            status == "CANCEL_RESULT_UNKNOWN" -> BookingPlanActionPresentation(
                actions = listOf(BookingPlanPrimaryAction.RETRY_OR_VERIFY_SEAT_CANCEL),
                primaryButtonLabel = "重新核实/退座",
                cautionCaption = "学校退座结果尚未经权威回查确认，未确认前座位可能仍处于占用状态"
            )
            status == "EXECUTING" || fireStatus.startsWith("DISPATCH_INTENT") -> BookingPlanActionPresentation(
                actions = listOf(BookingPlanPrimaryAction.STOP_IN_FLIGHT_DELEGATION),
                primaryButtonLabel = "停止委托",
                cautionCaption = "仅停止后续重试与多日续期；若单次选座请求已发出将转入待核对，不代表学校已退座"
            )
            status == "NEEDS_RECONFIRMATION" -> BookingPlanActionPresentation(
                actions = listOf(
                    BookingPlanPrimaryAction.RECONFIRM_CLOUD_AUTH,
                    BookingPlanPrimaryAction.CANCEL_QUEUED_DELEGATION
                ),
                primaryButtonLabel = "重新确认授权",
                secondaryButtonLabel = "取消排队委托"
            )
            status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK") -> BookingPlanActionPresentation(
                actions = listOf(
                    BookingPlanPrimaryAction.EXECUTE_NOW,
                    BookingPlanPrimaryAction.CANCEL_QUEUED_DELEGATION
                ),
                primaryButtonLabel = "立即执行",
                secondaryButtonLabel = "取消排队委托"
            )
            status in setOf("RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN") -> BookingPlanActionPresentation(
                actions = listOf(BookingPlanPrimaryAction.VERIFY_UNKNOWN_STATUS),
                primaryButtonLabel = "刷新核实状态",
                cautionCaption = if (hasExternalBookingId) {
                    "委托已停止，请核实学校端当前有效预约"
                } else {
                    "此前请求结果待核对，核实前禁止盲目重试，且不代表学校已退座"
                }
            )
            else -> BookingPlanActionPresentation(
                actions = emptyList(),
                primaryButtonLabel = ""
            )
        }
    }

    sealed class CloudPlanSubmissionOutcome {
        data class Accepted(val remoteJobOrPlanId: String) : CloudPlanSubmissionOutcome()
        data class RejectedPrePersist(val reason: String, val isAuthExpired: Boolean = false) : CloudPlanSubmissionOutcome()

        /**
         * 云端按 expected_price_micropeach 校验报价漂移后返回 409：
         * 属诚实"再确认"信号——客户端必须把最新价格如实告知用户并等其重新发起，
         * 绝不自动按新价静默重试（静默改价会在用户不知情时改签合同价格）。
         */
        data class PriceDriftConflict(
            val reason: String,
            val expectedPriceMicropeach: Long?,
            val currentPriceMicropeach: Long?,
            /**
             * 预取报价单漂移时带回的完整报价（含 quote_id/过期时间），供 UI 如实展示并再确认；
             * 由 409 错误 detail 映射的漂移没有该报价（为 null）。
             */
            val quote: CloudReservationQuote? = null
        ) : CloudPlanSubmissionOutcome()

        /**
         * 报价端点存在但返回坏数据/未知错误（非"明确 404 不支持"）：
         * 属"提示重取"语义——绝不静默降级为仅 expected_price 的 legacy 路径，
         * 也绝不附带金额不明的 quote_id 继续创建。
         */
        data class QuoteUnusable(val reason: String) : CloudPlanSubmissionOutcome()

        data class ResponseAmbiguous(val reason: String) : CloudPlanSubmissionOutcome()
    }

    /**
     * 云端报价漂移 409 错误码集合（PRICE 前缀家族 + 契约描述文案），
     * 命中任一即映射为 [CloudPlanSubmissionOutcome.PriceDriftConflict] 走诚实再确认。
     */
    private val PRICE_DRIFT_CONFLICT_CODES = setOf(
        "PRICE_DRIFT",
        "PRICE_CONFLICT",
        "PRICE_CHANGED",
        "PRICE_MISMATCH",
        "EXPECTED_PRICE_MISMATCH",
        "EXPECTED_PRICE_DRIFT",
        // 报价单失效家族：服务重启丢 quote / quote 过期 / quote 与钉价不符——
        // 一律走诚实再确认（确认时重新 GET 报价），绝不按旧 quote 静默重试
        "QUOTE_EXPIRED",
        "QUOTE_NOT_FOUND",
        "QUOTE_MISMATCH",
        "QUOTE_STALE",
        "QUOTE_INVALID"
    )

    private fun isPriceDriftConflict(errCode: String, errObj: JSONObject?): Boolean {
        if (errCode in PRICE_DRIFT_CONFLICT_CODES) return true
        val detail = errObj?.optJSONObject("detail") ?: return false
        return detail.has("expected_price_micropeach") || detail.has("current_price_micropeach")
    }

    /**
     * 报价端点应答的三分支语义（R5-D2）：
     * - [Available]：报价通过严格校验，可用于漂移检测与 quote_id 钉价；
     * - [EndpointUnsupported]：端点明确 404/未实现 → 调用方走仅 expected_price 的 legacy 路径；
     * - [Unusable]：端点存在但返回坏数据/未知错误 → 提示用户重新获取报价，
     *   绝不静默降级到 legacy、绝不附金额不明的 quote_id。
     */
    private sealed interface ReservationQuoteFetch {
        data class Available(val quote: CloudReservationQuote) : ReservationQuoteFetch
        data object EndpointUnsupported : ReservationQuoteFetch
        data class Unusable(val reason: String) : ReservationQuoteFetch
    }

    /** 真实契约金额主字段 + 旧字段（仅一致性交叉校验，字段间不一致即拒绝） */
    private val QUOTE_MICROPEACH_KEYS = listOf(
        "amount_micropeach",
        "price_micropeach",
        "current_price_micropeach"
    )

    /** 报价金额合理上限：1000万 🍑（1e11 微桃），超出即异常报价 */
    private const val MAX_QUOTE_AMOUNT_MICROPEACH = 100_000_000_000L

    /**
     * 已知计价单位（以 Cloud 真实响应为契约源头）：
     * PER_CONFIRMED_RESERVATION = 按次计价单位（真实下发值）；
     * MICROPEACH = 已发布旧契约的兼容别名。其余一律保守拒绝。
     */
    private val SUPPORTED_QUOTE_UNITS = setOf("PER_CONFIRMED_RESERVATION", "MICROPEACH")

    /**
     * price_version 为不透明版本标记 token：非空、有界即接受，绝不按整数白名单解释；
     * 已发布旧契约的整数版本兼容接受并归一化为十进制字符串。
     */
    private const val MAX_QUOTE_PRICE_VERSION_TOKEN_LENGTH = 128

    /** 端点"明确不支持"错误码 → legacy 路径；其余错误码一律按 Unusable 处理 */
    private val QUOTE_UNSUPPORTED_ENDPOINT_CODES = setOf(
        "NOT_FOUND",
        "ROUTE_NOT_FOUND",
        "ENDPOINT_NOT_FOUND",
        "UNKNOWN_ROUTE",
        "NO_SUCH_ROUTE",
        "NOT_IMPLEMENTED",
        "UNSUPPORTED"
    )

    /**
     * 严格 JSON 整数值：只接受无精度损失的整数（Int/Long/BigInteger 在界内），
     * 字符串、浮点、null、对象、数组一律返回 null（保守失败）。
     */
    private fun strictJsonIntegralLong(v: Any?): Long? = when (v) {
        null, JSONObject.NULL -> null
        is Int -> v.toLong()
        is Long -> v
        is java.math.BigInteger -> runCatching { v.longValueExact() }.getOrNull()
        else -> null
    }

    /** 浮点"桃"字段换算微桃：仅当可无损折算才返回值，否则 null（绝不四舍五入暗改金额） */
    private fun exactPeachToMicropeach(v: Any?): Long? = when (v) {
        null, JSONObject.NULL -> null
        is Number -> runCatching {
            java.math.BigDecimal(v.toString())
                .movePointRight(4)
                .longValueExact()
        }.getOrNull()
        else -> null
    }

    /** expires_at / issued_at：接受 ISO-8601 文本或 epoch 秒/毫秒数字，其余返回 null */
    private fun parseQuoteTimestampMillis(v: Any?): Long? = when (v) {
        null, JSONObject.NULL -> null
        is Number -> {
            val l = v.toLong()
            when {
                l in 1L..99_999_999_999L -> l * 1_000L
                l >= 100_000_000_000L -> l
                else -> null
            }
        }
        is String -> {
            val s = v.trim()
            runCatching { java.time.Instant.parse(s).toEpochMilli() }.getOrNull()
                ?: runCatching { java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
                ?: runCatching {
                    val l = s.toLong()
                    if (l in 1L..99_999_999_999L) l * 1_000L else l
                }.getOrNull()
        }
        else -> null
    }

    /**
     * 严格解析报价 data：金额必须无损、单一、界内；unit 存在时必须在已知计价单位内；
     * price_version 为不透明 token（字符串非空有界，旧整数版本兼容归一化）；
     * cloud_user_id 与期望身份不一致即拒绝；expires_at 已过期或不可解析即拒绝。
     */
    private fun parseReservationQuoteData(
        data: JSONObject,
        expectedCloudUserId: String?,
        nowEpochMillis: Long
    ): ReservationQuoteFetch {
        var sawMalformedAmountField = false
        val amountCandidates = mutableListOf<Long>()
        for (key in QUOTE_MICROPEACH_KEYS) {
            if (data.has(key) && !data.isNull(key)) {
                val v = strictJsonIntegralLong(data.opt(key))
                if (v == null) {
                    sawMalformedAmountField = true
                } else {
                    amountCandidates += v
                }
            }
        }
        // 浮点桃字段只参与一致性交叉校验，绝不单独作为金额来源（浮点精度有损）
        if (data.has("price_peach") && !data.isNull("price_peach")) {
            val micro = exactPeachToMicropeach(data.opt("price_peach"))
            if (micro == null) {
                sawMalformedAmountField = true
            } else {
                amountCandidates += micro
            }
        }
        if (sawMalformedAmountField) {
            return ReservationQuoteFetch.Unusable("云端报价金额字段格式异常（已拒绝字符串/浮点/超界值），请重新获取报价")
        }
        if (amountCandidates.isEmpty()) {
            return ReservationQuoteFetch.Unusable("云端报价未含精确微桃金额，请重新获取报价")
        }
        val distinctAmounts = amountCandidates.distinct()
        if (distinctAmounts.size > 1) {
            return ReservationQuoteFetch.Unusable("云端报价各金额字段不一致，已拒绝暗选，请重新获取报价")
        }
        val amountMicropeach = distinctAmounts.single()
        if (amountMicropeach < 0 || amountMicropeach > MAX_QUOTE_AMOUNT_MICROPEACH) {
            return ReservationQuoteFetch.Unusable("云端报价金额超出合理范围，请重新获取报价")
        }

        val unit = data.optCleanString("unit").ifBlank { null }
        if (unit != null && unit.uppercase() !in SUPPORTED_QUOTE_UNITS) {
            return ReservationQuoteFetch.Unusable("云端报价使用未知计价单位，请重新获取报价")
        }

        var priceVersion: String? = null
        if (data.has("price_version") && !data.isNull("price_version")) {
            val rawVersion = data.opt("price_version")
            if (rawVersion is String) {
                // 真实契约为不透明 STRING token：非空、有界即接受，不解释其内容
                val token = rawVersion.trim()
                if (token.isEmpty() || token.length > MAX_QUOTE_PRICE_VERSION_TOKEN_LENGTH) {
                    return ReservationQuoteFetch.Unusable("云端报价版本标记格式异常，请重新获取报价")
                }
                priceVersion = token
            } else {
                // 已发布旧契约的整数版本：兼容接受并归一化为十进制字符串 token
                val legacyVersion = strictJsonIntegralLong(rawVersion)
                if (legacyVersion == null ||
                    legacyVersion < Int.MIN_VALUE ||
                    legacyVersion > Int.MAX_VALUE
                ) {
                    return ReservationQuoteFetch.Unusable("云端报价版本标记格式异常，请重新获取报价")
                }
                priceVersion = legacyVersion.toString()
            }
        }

        val quoteCloudUserId = data.optCleanString("cloud_user_id").ifBlank { null }
        if (!expectedCloudUserId.isNullOrBlank() &&
            quoteCloudUserId != null &&
            quoteCloudUserId != expectedCloudUserId.trim()
        ) {
            return ReservationQuoteFetch.Unusable("云端报价归属账号与当前登录账号不一致，已拒绝，请重新获取报价")
        }

        var expiresAtEpochMillis: Long? = null
        if (data.has("expires_at") && !data.isNull("expires_at")) {
            val parsed = parseQuoteTimestampMillis(data.opt("expires_at"))
                ?: return ReservationQuoteFetch.Unusable("云端报价截止时间格式异常，请重新获取报价")
            if (parsed <= nowEpochMillis) {
                return ReservationQuoteFetch.Unusable("云端报价已过期，请重新获取报价")
            }
            expiresAtEpochMillis = parsed
        }

        val quoteId = data.optCleanString("quote_id")
            .ifBlank { data.optCleanString("id") }
            .ifBlank { null }
        return ReservationQuoteFetch.Available(
            CloudReservationQuote(
                quoteId = quoteId,
                amountMicropeach = amountMicropeach,
                priceVersion = priceVersion,
                unit = unit,
                cloudUserId = quoteCloudUserId,
                expiresAtEpochMillis = expiresAtEpochMillis
            )
        )
    }

    /**
     * 获取云端预约报价单（cloud 338d501+ `GET /api/v1/reservation-quote`）。
     * 明确 404/未实现 → [ReservationQuoteFetch.EndpointUnsupported]（调用方走 legacy 路径，
     * 仍必须携带用户批准价）；坏数据/未知错误 → [ReservationQuoteFetch.Unusable]（提示重取）。
     */
    private fun fetchReservationQuote(
        transport: (String, String, String?, String?, Map<String, String>) -> String,
        cleanBase: String,
        accessToken: String,
        expectedCloudUserId: String?,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): ReservationQuoteFetch {
        val raw = try {
            transport(
                "GET",
                "$cleanBase/api/v1/reservation-quote",
                null,
                accessToken,
                emptyMap()
            )
        } catch (t: Throwable) {
            return ReservationQuoteFetch.Unusable("云端报价请求失败，请检查网络后重新获取报价")
        }
        val root = runCatching { JSONObject(raw) }.getOrNull()
        if (root == null) {
            // 网关层 404 纯文本/HTML（无该路由的 legacy 云端）→ 明确不支持；其余按坏数据处理
            val looksLike404 = Regex("(?i)\\b404\\b|not\\s*found").containsMatchIn(raw)
            return if (looksLike404) {
                ReservationQuoteFetch.EndpointUnsupported
            } else {
                ReservationQuoteFetch.Unusable("云端报价响应格式异常，请重新获取报价")
            }
        }
        if (!root.optBoolean("ok", false)) {
            val errObj = root.optJSONObject("error")
            val errCode = errObj?.optCleanString("code").orEmpty().uppercase()
            if (errCode in QUOTE_UNSUPPORTED_ENDPOINT_CODES) {
                return ReservationQuoteFetch.EndpointUnsupported
            }
            return ReservationQuoteFetch.Unusable(
                errObj?.optCleanString("message")?.ifBlank { null }
                    ?: "云端报价暂不可用，请重新获取报价"
            )
        }
        val data = root.optJSONObject("data")
            ?: return ReservationQuoteFetch.Unusable("云端报价缺少数据体，请重新获取报价")
        return parseReservationQuoteData(data, expectedCloudUserId, nowEpochMillis)
    }

    fun submitCloudHostedReservationPlanDetailed(
        accessToken: String,
        studentNo: String,
        delegatedSecret: String,
        targetDate: String,
        targetExecuteAtIso: String,
        preferredAreaName: String,
        preferredSeatLabel: String,
        planIdempotencyKey: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        repeatDays: Int = 1,
        expectedPriceMicropeach: Long? = null,
        expectedCloudUserId: String? = null,
        /** 报价过期判定时钟：测试可注入以确定性消费固定契约 fixture */
        nowEpochMillis: Long = System.currentTimeMillis(),
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): CloudPlanSubmissionOutcome {
        if (accessToken.isBlank()) {
            return CloudPlanSubmissionOutcome.RejectedPrePersist("云端会话令牌为空", isAuthExpired = true)
        }
        if (httpTransport == null) {
            if (studentNo.isBlank()) {
                return CloudPlanSubmissionOutcome.RejectedPrePersist("缺少校园学号，请先绑定学号与统一认证密码")
            }
            if (delegatedSecret.isBlank() || delegatedSecret == "delegated_android_session") {
                return CloudPlanSubmissionOutcome.RejectedPrePersist("缺少校园统一认证密码，请先保存学号与密码后再开启云端抢座")
            }
        }
        val transport = httpTransport ?: ::httpJsonRequest
        val cleanBase = cloudBaseUrl.trimEnd('/')
        var planRequestSent = false
        var quoteIdToAttach: String? = null
        // 报价单钉价（cloud 338d501+，可选）：在任何写操作之前先做只读报价检查——
        // 若报价明示价格与本次钉入价不符，等价于计划前的 409，立即 PriceDriftConflict
        // 走诚实再确认（此时连同意/绑定写都未发生，可证明真正的零写 pre-persist）；
        // 端点明确 404 → legacy expected-price 路径（仍钉入用户批准价）；
        // 坏数据/未知错误 → QuoteUnusable 提示重取，绝不静默降级、不附未知金额 quote_id。
        if (expectedPriceMicropeach != null) {
            when (val quoteFetch = fetchReservationQuote(
                transport, cleanBase, accessToken, expectedCloudUserId, nowEpochMillis
            )) {
                is ReservationQuoteFetch.EndpointUnsupported -> Unit
                is ReservationQuoteFetch.Unusable ->
                    return CloudPlanSubmissionOutcome.QuoteUnusable(quoteFetch.reason)
                is ReservationQuoteFetch.Available -> {
                    val quote = quoteFetch.quote
                    if (quote.amountMicropeach != expectedPriceMicropeach) {
                        return CloudPlanSubmissionOutcome.PriceDriftConflict(
                            reason = "云端预约报价已更新",
                            expectedPriceMicropeach = expectedPriceMicropeach,
                            currentPriceMicropeach = quote.amountMicropeach,
                            quote = quote
                        )
                    }
                    quoteIdToAttach = quote.quoteId?.trim()?.takeIf { it.isNotEmpty() }
                }
            }
        }
        return try {
            val consentRaw = transport(
                "POST",
                "$cleanBase/api/v1/me/consents",
                JSONObject().put("school_id", "haut").toString(),
                accessToken,
                emptyMap()
            )
            val consentRoot = JSONObject(consentRaw)
            if (!consentRoot.optBoolean("ok", false)) {
                val code = consentRoot.optJSONObject("error")?.optCleanString("code").orEmpty()
                return CloudPlanSubmissionOutcome.RejectedPrePersist(
                    reason = consentRoot.optJSONObject("error")?.optCleanString("message") ?: "创建云端同意记录失败",
                    isAuthExpired = code in setOf("UNAUTHORIZED", "CLOUD_AUTH_REQUIRED", "INVALID_TOKEN")
                )
            }
            val consentData = consentRoot.optJSONObject("data")
            val consentId = consentData?.optString("id").orEmpty()
            val consentAuthVer = consentData?.optInt("auth_version", 0) ?: 0
            if (consentId.isBlank()) {
                return CloudPlanSubmissionOutcome.RejectedPrePersist("云端未返回有效授权同意编号")
            }

            val bindInitRaw = transport(
                "POST",
                "$cleanBase/api/v1/school-bindings",
                JSONObject()
                    .put("school_id", "haut")
                    .put("student_no", studentNo.trim())
                    .put("consent_id", consentId)
                    .toString(),
                accessToken,
                emptyMap()
            )
            val bindRoot = JSONObject(bindInitRaw)
            if (!bindRoot.optBoolean("ok", false)) {
                return CloudPlanSubmissionOutcome.RejectedPrePersist(
                    bindRoot.optJSONObject("error")?.optCleanString("message") ?: "创建学校绑定失败"
                )
            }
            val bindId = bindRoot.optJSONObject("data")?.optString("id").orEmpty()
            if (bindId.isBlank()) {
                return CloudPlanSubmissionOutcome.RejectedPrePersist("云端未返回有效学校绑定编号")
            }

            val completeRaw = transport(
                "POST",
                "$cleanBase/api/v1/school-bindings/$bindId/complete",
                JSONObject()
                    .put("credential_kind", "DELEGATED_SESSION_BUNDLE")
                    .put("consent_id", consentId)
                    .put("delegated_secret", delegatedSecret.ifBlank { "delegated_android_session" })
                    .toString(),
                accessToken,
                emptyMap()
            )
            val completeRoot = JSONObject(completeRaw)
            if (!completeRoot.optBoolean("ok", false)) {
                return CloudPlanSubmissionOutcome.RejectedPrePersist(
                    completeRoot.optJSONObject("error")?.optCleanString("message") ?: "同步学校托管会话凭据失败"
                )
            }

            val localTime = targetExecuteAtIso.trim().let { raw ->
                when {
                    raw.matches(Regex("^\\d{2}:\\d{2}:\\d{2}$")) -> raw
                    raw.matches(Regex("^\\d{2}:\\d{2}$")) -> "$raw:00"
                    raw.endsWith("Z") -> runCatching {
                        java.time.Instant.parse(raw)
                            .atZone(java.time.ZoneId.of("Asia/Shanghai"))
                            .toLocalTime()
                            .let { "%02d:%02d:%02d".format(it.hour, it.minute, it.second) }
                    }.getOrDefault("07:00:00")
                    else -> raw.substringAfter('T', "07:00:00").take(8).let {
                        if (it.length == 5) "$it:00" else if (it.length == 8) it else "07:00:00"
                    }
                }
            }
            val candidateSeatsArr = JSONArray()
            preferredSeatLabel
                .split(",", "，", "、", "/", "|", ";", "；")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf(preferredSeatLabel.trim()) }
                .forEach { candidateSeatsArr.put(it) }

            val normalizedRepeatDays = repeatDays.coerceIn(1, 30)
            // 报价钉死：把创建时向用户展示/用户已重新确认的价格写入 expected_price_micropeach，
            // 云端一旦调价即 409 拒绝并走诚实再确认——绝不静默按新价改签
            val planBody = JSONObject()
                .put("school_binding_id", bindId)
                .put("consent_id", consentId)
                .put("area_code", preferredAreaName)
                .put("area_name", preferredAreaName)
                .put("candidate_seats", candidateSeatsArr)
                .put("preferred_area_ids", JSONArray().put(preferredAreaName))
                .put("preferred_seat_ids", candidateSeatsArr)
                .put("target_local_date", targetDate)
                .put("target_local_time", localTime)
                .put("repeat_days", normalizedRepeatDays)
                .put("remaining_days", normalizedRepeatDays)
                .put("replace_existing", true)
                .apply {
                    expectedPriceMicropeach?.let { put("expected_price_micropeach", it) }
                    quoteIdToAttach?.let { put("quote_id", it) }
                }
                .toString()

            // Mark external plan-creation write intent BEFORE invoking POST /api/v1/reservation-plans!
            planRequestSent = true
            val planRaw = transport(
                "POST",
                "$cleanBase/api/v1/reservation-plans",
                planBody,
                accessToken,
                mapOf("Idempotency-Key" to planIdempotencyKey)
            )
            val planRoot = runCatching { JSONObject(planRaw) }.getOrNull()
                ?: return CloudPlanSubmissionOutcome.ResponseAmbiguous("云端创建计划响应格式异常，结果待核实")

            if (!planRoot.optBoolean("ok", false)) {
                val errObj = planRoot.optJSONObject("error")
                val errCode = errObj?.optCleanString("code").orEmpty()
                val errMsg = errObj?.optCleanString("message")?.ifBlank { "云端拒绝受理该代抢计划" } ?: "云端拒绝受理该代抢计划"
                // 报价漂移 409：诚实再确认路径（错误 detail 中的现行价如实透出，绝不自动改价重试）
                if (isPriceDriftConflict(errCode, errObj)) {
                    val errDetail = errObj?.optJSONObject("detail")
                    return CloudPlanSubmissionOutcome.PriceDriftConflict(
                        reason = errMsg,
                        expectedPriceMicropeach = errDetail
                            ?.takeIf { it.has("expected_price_micropeach") }
                            ?.optLong("expected_price_micropeach")
                            ?: expectedPriceMicropeach,
                        currentPriceMicropeach = errDetail
                            ?.takeIf { it.has("current_price_micropeach") }
                            ?.optLong("current_price_micropeach")
                    )
                }
                val explicitClientRejectCodes = setOf(
                    "BAD_REQUEST",
                    "UNAUTHORIZED",
                    "CLOUD_AUTH_REQUIRED",
                    "INVALID_TOKEN",
                    "FORBIDDEN",
                    "NOT_FOUND",
                    "CONFLICT",
                    "UNPROCESSABLE_ENTITY",
                    "CAMPUS_BINDING_REQUIRED",
                    "CONSENT_REQUIRED",
                    "BOOKING_WINDOW_CLOSED",
                    // Cloud 在发布快照前失败，已回滚新计划；不能撤回同日原计划。
                    "STORAGE_PERSISTENCE_FAILED"
                )
                return if (errCode in explicitClientRejectCodes) {
                    CloudPlanSubmissionOutcome.RejectedPrePersist(
                        reason = errMsg,
                        isAuthExpired = errCode in setOf("UNAUTHORIZED", "CLOUD_AUTH_REQUIRED", "INVALID_TOKEN")
                    )
                } else {
                    CloudPlanSubmissionOutcome.ResponseAmbiguous(errMsg)
                }
            }
            val planData = planRoot.optJSONObject("data")
                ?: return CloudPlanSubmissionOutcome.ResponseAmbiguous("云端创建计划返回缺少 data 字段，结果待核实")
            val resolvedRemoteId = planData.optString("job_id").takeIf { it.isNotBlank() }
                ?: planData.optString("plan_id").takeIf { it.isNotBlank() }
                ?: return CloudPlanSubmissionOutcome.ResponseAmbiguous("云端创建计划未返回任务或计划编号，结果待核实")

            recordScopedAuthMetadata(
                cloudBaseUrl = cleanBase,
                accessToken = accessToken,
                schoolId = "haut",
                studentNo = studentNo,
                authVersion = consentAuthVer,
                bindingId = bindId,
                consentId = consentId,
                confirmedByClientAction = true
            )
            recordScopedPlanProvenance(
                cloudBaseUrl = cleanBase,
                accessToken = accessToken,
                planId = planIdempotencyKey,
                studentNo = studentNo,
                authVersion = consentAuthVer.coerceAtLeast(1),
                bindingId = bindId,
                consentId = consentId
            )
            CloudPlanSubmissionOutcome.Accepted(resolvedRemoteId)
        } catch (e: Exception) {
            if (planRequestSent) {
                CloudPlanSubmissionOutcome.ResponseAmbiguous(
                    e.message ?: "向云端提交代抢计划后连接中断或超时，结果待核实"
                )
            } else {
                CloudPlanSubmissionOutcome.RejectedPrePersist(
                    e.message ?: "连接云端准备授权绑定失败"
                )
            }
        }
    }

    fun syncCloudHostedReservationPlan(
        accessToken: String,
        studentNo: String,
        delegatedSecret: String,
        targetDate: String,
        targetExecuteAtIso: String,
        preferredAreaName: String,
        preferredSeatLabel: String,
        planIdempotencyKey: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        repeatDays: Int = 1,
        expectedPriceMicropeach: Long? = null
    ): String? {
        val outcome = submitCloudHostedReservationPlanDetailed(
            accessToken = accessToken,
            studentNo = studentNo,
            delegatedSecret = delegatedSecret,
            targetDate = targetDate,
            targetExecuteAtIso = targetExecuteAtIso,
            preferredAreaName = preferredAreaName,
            preferredSeatLabel = preferredSeatLabel,
            planIdempotencyKey = planIdempotencyKey,
            cloudBaseUrl = cloudBaseUrl,
            repeatDays = repeatDays,
            expectedPriceMicropeach = expectedPriceMicropeach
        )
        return (outcome as? CloudPlanSubmissionOutcome.Accepted)?.remoteJobOrPlanId
    }

    /**
     * 显式重新确认学校绑定与待恢复的云端预约计划，生成新授权世代确认记录并恢复同步（保留旧记录审计，不自动篡改旧快照）
     */
    fun reconfirmSchoolBindingAndPlans(
        accessToken: String,
        studentNo: String,
        delegatedSecret: String,
        plansToReconfirm: List<CloudUnsyncedPlanUpsertDto> = emptyList(),
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): Boolean {
        if (accessToken.isBlank() || studentNo.isBlank()) return false
        if (httpTransport == null && (delegatedSecret.isBlank() || delegatedSecret == "delegated_android_session")) {
            return false
        }
        val transport = httpTransport ?: ::httpJsonRequest
        return runCatching {
            val cleanBase = cloudBaseUrl.trimEnd('/')
            val consentRaw = transport(
                "POST",
                "$cleanBase/api/v1/me/consents",
                JSONObject().put("school_id", "haut").toString(),
                accessToken,
                emptyMap()
            )
            val consentData = JSONObject(consentRaw).optJSONObject("data") ?: return false
            val consentId = consentData.optString("id").trim()
            val consentAuthVer = consentData.optInt("auth_version", 1).coerceAtLeast(1)
            if (consentId.isEmpty()) return false

            val bindInitRaw = transport(
                "POST",
                "$cleanBase/api/v1/school-bindings",
                JSONObject()
                    .put("school_id", "haut")
                    .put("student_no", studentNo.trim())
                    .put("consent_id", consentId)
                    .toString(),
                accessToken,
                emptyMap()
            )
            val bindId = JSONObject(bindInitRaw).optJSONObject("data")?.optString("id")?.trim().orEmpty()
            if (bindId.isEmpty()) return false

            val completeRaw = transport(
                "POST",
                "$cleanBase/api/v1/school-bindings/$bindId/complete",
                JSONObject()
                    .put("credential_kind", "DELEGATED_SESSION_BUNDLE")
                    .put("consent_id", consentId)
                    .put("delegated_secret", delegatedSecret.ifBlank { "delegated_android_session" })
                    .toString(),
                accessToken,
                emptyMap()
            )
            if (!JSONObject(completeRaw).optBoolean("ok", false)) return false

            recordScopedAuthMetadata(
                cloudBaseUrl = cleanBase,
                accessToken = accessToken,
                schoolId = "haut",
                studentNo = studentNo.trim(),
                authVersion = consentAuthVer,
                bindingId = bindId,
                consentId = consentId,
                confirmedByClientAction = true
            )

            for (p in plansToReconfirm) {
                recordScopedPlanProvenance(
                    cloudBaseUrl = cleanBase,
                    accessToken = accessToken,
                    planId = p.planId,
                    studentNo = (p.studentNo ?: studentNo).trim(),
                    authVersion = consentAuthVer,
                    bindingId = bindId,
                    consentId = consentId
                )
            }
            true
        }.getOrDefault(false)
    }

    /**
     * 立即在云端执行指定预约任务 (`/api/v1/reservation-jobs/{jobId}/execute-now`)
     */
    fun executeCloudHostedReservationJobNow(
        accessToken: String,
        jobId: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): AutomatedSeatBookingResult {
        if (accessToken.isBlank() || jobId.isBlank()) {
            return AutomatedSeatBookingResult(
                confirmed = false,
                bookingId = "",
                seatTitle = "",
                evidenceSha256 = "",
                diagnosticMessage = "云端抢座凭证或任务号缺失，状态未知，已停止执行",
                outcomeState = "RESULT_UNKNOWN",
                externalExecutionState = "RESULT_UNKNOWN"
            )
        }
        return runCatching {
            val transport = httpTransport ?: ::httpJsonRequest
            val cleanBase = cloudBaseUrl.trimEnd('/')
            val raw = transport(
                "POST",
                "$cleanBase/api/v1/reservation-jobs/$jobId/execute-now",
                "{}",
                accessToken,
                emptyMap()
            )
            parseExecuteNowBookingResult(jobId = jobId, raw = raw)
        }.getOrElse {
            AutomatedSeatBookingResult(
                confirmed = false,
                bookingId = "",
                seatTitle = "",
                evidenceSha256 = "",
                diagnosticMessage = "云端抢座执行状态未知，已停止本地重复提交，请稍后刷新查看核验结果",
                outcomeState = "RESULT_UNKNOWN",
                externalExecutionState = "RESULT_UNKNOWN"
            )
        }
    }

    internal data class NormalizedCloudJobConfirmation(
        val state: String,
        val displayStatus: String,
        val userIntentState: String,
        val externalExecutionState: String,
        val schoolCancellationState: String,
        val billingState: String,
        val hasCompleteConfirmedData: Boolean,
        val isDelegationStopped: Boolean,
        val verifiedBookingId: String,
        val seatAlias: String,
        val regionAlias: String,
        val evidenceSha256: String
    )

    internal fun normalizeCloudJobConfirmation(
        jobId: String,
        job: JSONObject,
        sr: JSONObject?,
        orderObj: JSONObject? = null,
        defaultStateWhenMissing: String = "RESULT_UNKNOWN"
    ): NormalizedCloudJobConfirmation {
        val rawState = job.optCleanString("state", defaultStateWhenMissing)
        val rawDisplay = job.optCleanString("display_status", rawState)
        val userIntentState = job.optCleanString(
            "user_intent_state",
            if (rawState == "DELEGATION_STOPPED_SCHOOL_CONFIRMED" || rawDisplay == "DELEGATION_STOPPED_SCHOOL_CONFIRMED") {
                "REVOKED"
            } else {
                "ACTIVE"
            }
        )
        val rawExternalExecState = job.optCleanString(
            "external_execution_state",
            when {
                rawState in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") -> "SCHOOL_CONFIRMED"
                rawState in setOf("FAILED", "EXPIRED") -> "SCHOOL_REJECTED"
                rawState in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK", "CANCELLED", "NEEDS_RECONFIRMATION") -> "NOT_DISPATCHED"
                else -> "RESULT_UNKNOWN"
            }
        )
        val schoolCancelState = job.optCleanString(
            "school_cancellation_state",
            if (rawState == "DELEGATION_STOPPED_SCHOOL_CONFIRMED") "MANUAL_ACTION_REQUIRED" else "NOT_REQUESTED"
        )
        val confirmedEvidenceObj = sr?.optJSONObject("confirmed_booking_evidence")
        val rawBookingId = sr?.optCleanString("external_booking_id")
            ?.ifBlank { confirmedEvidenceObj?.optCleanString("external_booking_id").orEmpty() }
            ?.ifBlank { job.optCleanString("external_booking_id") }
            .orEmpty()
        val seatAlias = sr?.optCleanString("seat_alias")
            ?.ifBlank { confirmedEvidenceObj?.optCleanString("seat_alias").orEmpty() }
            ?.ifBlank { job.optCleanString("confirmed_seat_name") }
            .orEmpty()
        val regionAlias = sr?.optCleanString("region_alias")
            ?.ifBlank { confirmedEvidenceObj?.optCleanString("region_alias").orEmpty() }
            ?.ifBlank { job.optCleanString("confirmed_region_name") }
            .orEmpty()
        val evidenceHash = sr?.optCleanString("evidence_sha256")
            ?.ifBlank { confirmedEvidenceObj?.optCleanString("evidence_sha256").orEmpty() }
            .orEmpty()

        val isRealBookingId = rawBookingId.isNotBlank() &&
            rawBookingId != jobId &&
            !rawBookingId.startsWith("cjob_") &&
            !rawBookingId.startsWith("plan_") &&
            !Regex("""^haut_\d{4}-\d{2}-\d{2}_""").containsMatchIn(rawBookingId)

        val isCancelConfirmed =
            schoolCancelState == "SCHOOL_CANCELLED" ||
                rawState == "SCHOOL_CANCELLED" ||
                rawDisplay == "SCHOOL_CANCELLED"
        val isCancelResultUnknown =
            !isCancelConfirmed && (
                schoolCancelState in setOf("CANCEL_RESULT_UNKNOWN", "CANCEL_IN_PROGRESS") ||
                    rawState == "CANCEL_RESULT_UNKNOWN" ||
                    rawDisplay == "CANCEL_RESULT_UNKNOWN"
                )

        val claimsConfirmed =
            !isCancelConfirmed && !isCancelResultUnknown && (
                rawState in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") ||
                    rawDisplay in setOf("CONFIRMED", "SCHOOL_CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") ||
                    rawExternalExecState == "SCHOOL_CONFIRMED"
                )

        val isDelegationStopped =
            userIntentState in setOf("REVOKED", "STOP_REQUESTED") ||
                rawState == "DELEGATION_STOPPED_SCHOOL_CONFIRMED" ||
                rawDisplay in setOf("DELEGATION_STOPPED_SCHOOL_CONFIRMED", "DELEGATION_STOPPED_RESULT_UNKNOWN")

        val hasCompleteConfirmedData =
            claimsConfirmed &&
                sr != null &&
                isRealBookingId &&
                seatAlias.isNotBlank() &&
                regionAlias.isNotBlank() &&
                evidenceHash.isNotBlank()

        val safeState = when {
            isCancelConfirmed -> "SCHOOL_CANCELLED"
            isCancelResultUnknown -> "CANCEL_RESULT_UNKNOWN"
            claimsConfirmed && !hasCompleteConfirmedData ->
                if (isDelegationStopped) "DELEGATION_STOPPED_RESULT_UNKNOWN" else "RESULT_UNKNOWN"
            hasCompleteConfirmedData && isDelegationStopped -> "DELEGATION_STOPPED_SCHOOL_CONFIRMED"
            hasCompleteConfirmedData -> "CONFIRMED"
            else -> rawState
        }
        val safeDisplayStatus = when {
            isCancelConfirmed -> "SCHOOL_CANCELLED"
            isCancelResultUnknown -> "CANCEL_RESULT_UNKNOWN"
            claimsConfirmed && !hasCompleteConfirmedData -> safeState
            else -> rawDisplay
        }
        val safeExecState = when {
            hasCompleteConfirmedData -> "SCHOOL_CONFIRMED"
            claimsConfirmed && !hasCompleteConfirmedData -> "RESULT_UNKNOWN"
            else -> rawExternalExecState
        }
        val safeBillingState = when {
            claimsConfirmed && !hasCompleteConfirmedData -> "HELD_PENDING_REVIEW"
            orderObj?.optCleanString("payment_state")?.isNotBlank() == true ->
                orderObj.optCleanString("payment_state")
            else -> job.optCleanString(
                "billing_state",
                when {
                    hasCompleteConfirmedData && isDelegationStopped -> "HELD_PENDING_REVIEW"
                    hasCompleteConfirmedData -> "PAID"
                    else -> "NOT_BILLED"
                }
            )
        }
        return NormalizedCloudJobConfirmation(
            state = safeState,
            displayStatus = safeDisplayStatus,
            userIntentState = userIntentState,
            externalExecutionState = safeExecState,
            schoolCancellationState = schoolCancelState,
            billingState = safeBillingState,
            hasCompleteConfirmedData = hasCompleteConfirmedData,
            isDelegationStopped = isDelegationStopped,
            verifiedBookingId = if (hasCompleteConfirmedData) rawBookingId else "",
            seatAlias = if (hasCompleteConfirmedData) seatAlias else "",
            regionAlias = if (hasCompleteConfirmedData) regionAlias else "",
            evidenceSha256 = if (hasCompleteConfirmedData) evidenceHash else ""
        )
    }

    internal fun parseExecuteNowBookingResult(
        jobId: String,
        raw: String
    ): AutomatedSeatBookingResult {
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) {
            val errObj = root.optJSONObject("error")
            val errCode = errObj?.optCleanString("code").orEmpty()
            val msg = errObj?.optCleanString("message")?.ifBlank { "云端抢座请求失败" } ?: "云端抢座请求失败"
            val isExplicitPreDispatchReject = errCode in setOf(
                "BAD_REQUEST",
                "UNPROCESSABLE_ENTITY",
                "CAMPUS_BINDING_REQUIRED",
                "CONSENT_REQUIRED",
                "FORBIDDEN",
                "NOT_FOUND"
            )
            return AutomatedSeatBookingResult(
                confirmed = false,
                bookingId = "",
                seatTitle = "",
                evidenceSha256 = "",
                diagnosticMessage = msg,
                outcomeState = if (isExplicitPreDispatchReject) "FAILED" else "RESULT_UNKNOWN",
                externalExecutionState = if (isExplicitPreDispatchReject) "SCHOOL_REJECTED" else "RESULT_UNKNOWN"
            )
        }
        val data = root.optJSONObject("data")
        val job = data?.optJSONObject("job")
        if (data == null || job == null) {
            return AutomatedSeatBookingResult(
                confirmed = false,
                bookingId = "",
                seatTitle = "",
                evidenceSha256 = "",
                diagnosticMessage = "云端抢座响应数据缺失，状态未知，已停止重试",
                outcomeState = "RESULT_UNKNOWN",
                externalExecutionState = "RESULT_UNKNOWN"
            )
        }
        val sr = data.optJSONObject("schoolReservation") ?: data.optJSONObject("school_reservation")
        val orderObj = data.optJSONObject("order")
        val norm = normalizeCloudJobConfirmation(
            jobId = jobId,
            job = job,
            sr = sr,
            orderObj = orderObj,
            defaultStateWhenMissing = "RESULT_UNKNOWN"
        )
        val outcomeState = when {
            norm.hasCompleteConfirmedData && norm.isDelegationStopped -> "DELEGATION_STOPPED_SCHOOL_CONFIRMED"
            norm.hasCompleteConfirmedData -> "CONFIRMED"
            norm.state == "DELEGATION_STOPPED_RESULT_UNKNOWN" || norm.displayStatus == "DELEGATION_STOPPED_RESULT_UNKNOWN" ->
                "DELEGATION_STOPPED_RESULT_UNKNOWN"
            norm.state == "RESULT_UNKNOWN" -> "RESULT_UNKNOWN"
            norm.state in setOf("FAILED", "CANCELLED", "EXPIRED", "SCHOOL_CANCELLED") -> "FAILED"
            else -> "RESULT_UNKNOWN"
        }
        return AutomatedSeatBookingResult(
            confirmed = norm.hasCompleteConfirmedData && !norm.isDelegationStopped && norm.userIntentState == "ACTIVE",
            bookingId = norm.verifiedBookingId,
            seatTitle = norm.seatAlias,
            evidenceSha256 = norm.evidenceSha256,
            diagnosticMessage = when {
                norm.hasCompleteConfirmedData && norm.isDelegationStopped ->
                    "委托已停止，但学校预约已成功（座位：${norm.regionAlias} ${norm.seatAlias}，预约号：${norm.verifiedBookingId}）。系统未自动扣费且已停止后续计划，请核对或按需退座"
                norm.hasCompleteConfirmedData ->
                    "云端抢座成功！已锁定 ${norm.seatAlias}（预约号 ${norm.verifiedBookingId}），已结算 1 🍑"
                outcomeState == "DELEGATION_STOPPED_RESULT_UNKNOWN" ->
                    "委托已停止，但此前已发出的请求或确认凭据不完整，结果待核对（禁止盲目重试）"
                outcomeState == "RESULT_UNKNOWN" ->
                    "云端返回结果待核对或缺少完整学校预约核验凭据，状态未知，已停止重试"
                else ->
                    "云端抢座未锁定座位（状态：${norm.state}），本次未扣费"
            },
            outcomeState = outcomeState,
            userIntentState = norm.userIntentState,
            externalExecutionState = norm.externalExecutionState,
            schoolCancellationState = norm.schoolCancellationState,
            billingState = norm.billingState
        )
    }

    enum class EngineSwitchCloudCheckOutcome {
        SAFE_TO_SWITCH_STOPPED,
        BLOCKED_ALREADY_DISPATCHED_OR_UNKNOWN,
        BLOCKED_ALREADY_CONFIRMED,
        BLOCKED_OFFLINE_UNCOORDINATED
    }

    data class EngineSwitchCloudCheckResult(
        val outcome: EngineSwitchCloudCheckOutcome,
        val reason: String,
        val resolvedStatus: String = "CANCELLED",
        val externalBookingId: String? = null,
        val evidenceSha256: String? = null,
        val bookedSeatAlias: String? = null,
        val bookedRegionAlias: String? = null
    )

    fun logoutClient(
        cloudBaseUrl: String,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): CloudLogoutClient = CloudLogoutClient(cloudBaseUrl) { method, url, body, bearer, headers ->
        if (httpTransport == null) httpJsonResponse(method, url, body, bearer, headers, guardedLogout = true)
        else CloudLogoutHttpResponse(null, httpTransport(method, url, body, bearer, headers))
    }

    fun stopCloudDelegationWithoutLiveSeatCancel(
        accessToken: String,
        cloudJobId: String?,
        planId: String?,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): Boolean {
        if (accessToken.isBlank()) return false
        val transport = httpTransport ?: ::httpJsonRequest
        val cleanBase = cloudBaseUrl.trimEnd('/')
        var anyAccepted = false
        val cleanJobId = cloudJobId?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("cjob_") }
        if (cleanJobId != null) {
            runCatching {
                val raw = transport(
                    "POST",
                    "$cleanBase/api/v1/reservation-jobs/$cleanJobId/cancel",
                    "{}",
                    accessToken,
                    emptyMap()
                )
                if (JSONObject(raw).optBoolean("ok", false)) anyAccepted = true
            }
        }
        val cleanPlanId = planId?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanPlanId != null) {
            runCatching {
                val raw = transport(
                    "DELETE",
                    "$cleanBase/api/v1/reservation-plans/$cleanPlanId",
                    null,
                    accessToken,
                    emptyMap()
                )
                if (JSONObject(raw).optBoolean("ok", false)) anyAccepted = true
            }
        }
        return anyAccepted
    }

    /**
     * 在从云端抢座切换为本机抢座前，先向云端查询父计划及所有当前子任务（含多日续期生成的新子任务）、
     * 执行父计划与活动子任务撤回，并复核父计划已禁用且所有子任务均无在途或已确认冲突，绝不只依据旧 FAILED/EXPIRED job 终态放行！
     */
    fun coordinateStopCloudJobBeforeEngineSwitchDetailed(
        accessToken: String,
        cloudJobId: String?,
        planId: String,
        targetLocalDate: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): EngineSwitchCloudCheckResult {
        if (accessToken.isBlank()) {
            return EngineSwitchCloudCheckResult(
                outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                reason = "当前未连接云端会话，无法核实并停止已排队的云端任务；为避免本机与云端重复预约，已阻止自动切换，请联网核实后再操作"
            )
        }
        val transport = httpTransport ?: ::httpJsonRequest
        return try {
            val cleanBase = cloudBaseUrl.trimEnd('/')
            val cleanJobId = cloudJobId?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("cjob_") }
            if (cleanJobId != null) {
                runCatching {
                    transport(
                        "POST",
                        "$cleanBase/api/v1/reservation-jobs/$cleanJobId/cancel",
                        "{}",
                        accessToken,
                        emptyMap()
                    )
                }
            }
            fun isAuthoritativeNotFoundResponse(raw: String?): Boolean {
                if (raw.isNullOrBlank()) return false
                val root = runCatching { JSONObject(raw) }.getOrNull() ?: return false
                if (!root.has("ok") || root.get("ok") !is Boolean || root.getBoolean("ok")) return false
                val errObj = root.optJSONObject("error") ?: return false
                return errObj.optCleanString("code") == "NOT_FOUND"
            }

            fun parseStrictSyncSnapshotArrays(raw: String?): Pair<JSONArray, JSONArray>? {
                if (raw.isNullOrBlank()) return null
                val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
                if (!root.has("ok") || root.get("ok") !is Boolean || !root.getBoolean("ok")) return null
                if (!root.has("data") || root.isNull("data") || root.get("data") !is JSONObject) return null
                val data = root.getJSONObject("data")
                if (!data.has("reservation_plans") || data.isNull("reservation_plans") || data.get("reservation_plans") !is JSONArray) {
                    return null
                }
                if (!data.has("reservation_jobs") || data.isNull("reservation_jobs") || data.get("reservation_jobs") !is JSONArray) {
                    return null
                }
                val plans = data.getJSONArray("reservation_plans")
                val jobs = data.getJSONArray("reservation_jobs")
                for (i in 0 until plans.length()) {
                    val item = plans.opt(i) as? JSONObject ?: return null
                    if (item.optCleanString("id").isBlank()) return null
                    if (!item.has("enabled") || item.get("enabled") !is Boolean) return null
                }
                for (i in 0 until jobs.length()) {
                    val item = jobs.opt(i) as? JSONObject ?: return null
                    if (item.optCleanString("id").isBlank()) return null
                    if (!item.has("state") || item.optCleanString("state").isBlank()) return null
                }
                return plans to jobs
            }

            val firstSnapRaw = transport(
                "GET",
                "$cleanBase/api/v1/sync/snapshot",
                null,
                accessToken,
                emptyMap()
            )
            val (firstPlans, firstJobs) = parseStrictSyncSnapshotArrays(firstSnapRaw)
                ?: return EngineSwitchCloudCheckResult(
                    outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                    reason = "云端同步快照响应结构缺失或异常，无法确认父计划与子任务状态，已失败闭合阻止切换本机抢座"
                )

            val firstPlanIds = linkedSetOf<String>()
            // Collect ALL parent plan IDs associated with cleanJobId (even if FAILED/EXPIRED!), planId, or targetLocalDate
            val matchedRemotePlanIds = linkedSetOf<String>()
            val authoritativelyAbsentPlanIds = linkedSetOf<String>()
            val authoritativelyAbsentJobIds = linkedSetOf<String>()

            for (i in 0 until firstPlans.length()) {
                val p = firstPlans.getJSONObject(i)
                val pId = p.optCleanString("id")
                firstPlanIds += pId
                val cPlanId = p.optCleanString("client_plan_id")
                val pDate = p.optCleanString("target_local_date")
                if (planId.isNotBlank() && (pId == planId || cPlanId == planId)) {
                    matchedRemotePlanIds += pId
                } else if (pDate == targetLocalDate) {
                    matchedRemotePlanIds += pId
                }
            }
            for (i in 0 until firstJobs.length()) {
                val j = firstJobs.getJSONObject(i)
                val jId = j.optCleanString("id")
                val remotePlanId = j.optCleanString("plan_id")
                val jDate = j.optCleanString("booking_local_date")
                if ((cleanJobId != null && jId == cleanJobId) || jDate == targetLocalDate || (planId.isNotBlank() && remotePlanId == planId)) {
                    if (remotePlanId.isNotBlank()) {
                        matchedRemotePlanIds += remotePlanId
                    }
                }
            }

            // If cleanJobId was not found in snapshot at all, probe GET /api/v1/reservation-jobs/{cleanJobId} directly (fail closed unless authoritative 404 NOT_FOUND)
            var probedCleanJobObj: JSONObject? = null
            val cleanJobPresentInFirstSnap = cleanJobId != null &&
                (0 until firstJobs.length()).any { firstJobs.getJSONObject(it).optCleanString("id") == cleanJobId }
            if (cleanJobId != null && !cleanJobPresentInFirstSnap) {
                val jobProbeRaw = runCatching {
                    transport("GET", "$cleanBase/api/v1/reservation-jobs/$cleanJobId", null, accessToken, emptyMap())
                }.getOrNull()
                val probeRoot = jobProbeRaw?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (probeRoot == null || !probeRoot.has("ok") || probeRoot.get("ok") !is Boolean) {
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "无法向云端核实旧任务与父计划状态，已阻止切换以避免双引擎重复预约"
                    )
                }
                if (probeRoot.getBoolean("ok")) {
                    val probeData = probeRoot.optJSONObject("data")
                    if (probeData == null ||
                        probeData.optCleanString("id") != cleanJobId ||
                        !probeData.has("state") ||
                        probeData.optCleanString("state").isBlank()
                    ) {
                        return EngineSwitchCloudCheckResult(
                            outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                            reason = "云端任务详情缺少关键状态字段，未核实前已阻止切换"
                        )
                    }
                    probedCleanJobObj = probeData
                    val probePlanId = probeData.optCleanString("plan_id")
                    if (probePlanId.isNotBlank()) matchedRemotePlanIds += probePlanId
                } else if (isAuthoritativeNotFoundResponse(jobProbeRaw)) {
                    authoritativelyAbsentJobIds += cleanJobId
                } else {
                    val code = probeRoot.optJSONObject("error")?.optCleanString("code").orEmpty()
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "查询云端任务返回异常（$code），未核实前已阻止切换"
                    )
                }
            }

            var needsFollowUpSnapshot = false
            // If caller specified a planId that was absent from firstPlans/firstJobs, require authoritative stop or NOT_FOUND!
            if (planId.isNotBlank() &&
                matchedRemotePlanIds.isEmpty() &&
                (cleanJobId == null || cleanJobId in authoritativelyAbsentJobIds) &&
                (0 until firstJobs.length()).none {
                    val j = firstJobs.getJSONObject(it)
                    j.optCleanString("booking_local_date") == targetLocalDate || j.optCleanString("plan_id") == planId
                }
            ) {
                val delProbeRaw = runCatching {
                    transport("DELETE", "$cleanBase/api/v1/reservation-plans/$planId", null, accessToken, emptyMap())
                }.getOrNull()
                val delProbeRoot = delProbeRaw?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (delProbeRoot != null &&
                    delProbeRoot.has("ok") &&
                    delProbeRoot.get("ok") is Boolean &&
                    delProbeRoot.getBoolean("ok")
                ) {
                    val delData = delProbeRoot.optJSONObject("data")
                    if (delData == null || !delData.has("enabled") || delData.get("enabled") !is Boolean || delData.getBoolean("enabled")) {
                        return EngineSwitchCloudCheckResult(
                            outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                            reason = "云端停止计划响应缺少明确的禁用确认字段，已阻止切换以避免双引擎并跑"
                        )
                    }
                    matchedRemotePlanIds += delData.optCleanString("plan_id").ifBlank { planId }
                    needsFollowUpSnapshot = true
                } else if (isAuthoritativeNotFoundResponse(delProbeRaw)) {
                    authoritativelyAbsentPlanIds += planId
                } else {
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "无法确认云端目标计划不存在或已停止，已失败闭合阻止恢复本机自动执行"
                    )
                }
            }

            for (remotePlanId in matchedRemotePlanIds.toList()) {
                val delRaw = runCatching {
                    transport(
                        "DELETE",
                        "$cleanBase/api/v1/reservation-plans/$remotePlanId",
                        null,
                        accessToken,
                        emptyMap()
                    )
                }.getOrNull()
                val delRoot = delRaw?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (delRoot != null &&
                    delRoot.has("ok") &&
                    delRoot.get("ok") is Boolean &&
                    delRoot.getBoolean("ok")
                ) {
                    val delData = delRoot.optJSONObject("data")
                    if (delData == null || !delData.has("enabled") || delData.get("enabled") !is Boolean || delData.getBoolean("enabled")) {
                        return EngineSwitchCloudCheckResult(
                            outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                            reason = "云端父计划（$remotePlanId）停止响应缺少显式禁用确认，已阻止切换"
                        )
                    }
                } else if (isAuthoritativeNotFoundResponse(delRaw) && remotePlanId !in firstPlanIds) {
                    authoritativelyAbsentPlanIds += remotePlanId
                } else {
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "停止云端父计划（$remotePlanId）失败或未返回明确确认，已阻止切换以避免重复预约"
                    )
                }
                needsFollowUpSnapshot = true
            }

            val expectedScopedJobIds = linkedSetOf<String>()
            if (cleanJobId != null && (cleanJobPresentInFirstSnap || probedCleanJobObj != null)) {
                expectedScopedJobIds += cleanJobId
            }
            if (cleanJobId != null && probedCleanJobObj != null) {
                val probeSt = probedCleanJobObj!!.optCleanString("state")
                if (probeSt !in setOf("CANCELLED", "FAILED", "EXPIRED", "SCHOOL_CANCELLED", "CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED")) {
                    runCatching {
                        transport(
                            "POST",
                            "$cleanBase/api/v1/reservation-jobs/$cleanJobId/cancel",
                            "{}",
                            accessToken,
                            emptyMap()
                        )
                    }
                    needsFollowUpSnapshot = true
                }
            }
            for (i in 0 until firstJobs.length()) {
                val j = firstJobs.getJSONObject(i)
                val jId = j.optCleanString("id")
                val remotePlanId = j.optCleanString("plan_id")
                val jDate = j.optCleanString("booking_local_date")
                val st = j.optCleanString("state")
                val belongsToScope = (cleanJobId != null && jId == cleanJobId) ||
                    jDate == targetLocalDate ||
                    (remotePlanId.isNotBlank() && remotePlanId in matchedRemotePlanIds)
                if (belongsToScope) {
                    expectedScopedJobIds += jId
                }
                if (belongsToScope &&
                    st !in setOf("CANCELLED", "FAILED", "EXPIRED", "SCHOOL_CANCELLED", "CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED")
                ) {
                    if (jId.isNotBlank()) {
                        runCatching {
                            transport(
                                "POST",
                                "$cleanBase/api/v1/reservation-jobs/$jId/cancel",
                                "{}",
                                accessToken,
                                emptyMap()
                            )
                        }
                        needsFollowUpSnapshot = true
                    }
                }
            }

            val (finalPlans, finalJobs) = if (needsFollowUpSnapshot) {
                val secondSnapRaw = transport(
                    "GET",
                    "$cleanBase/api/v1/sync/snapshot",
                    null,
                    accessToken,
                    emptyMap()
                )
                parseStrictSyncSnapshotArrays(secondSnapRaw)
                    ?: return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "云端停止指令发出后复核快照结构异常或字段缺失，已失败闭合阻止切换以避免重复预约"
                    )
            } else {
                firstPlans to firstJobs
            }

            // 1) Verify EVERY matched parent plan is present in finalPlans with explicit boolean enabled == false (or proven authoritative NOT_FOUND)!
            val finalPlanById = LinkedHashMap<String, JSONObject>()
            for (i in 0 until finalPlans.length()) {
                val p = finalPlans.getJSONObject(i)
                finalPlanById[p.optCleanString("id")] = p
            }
            for (requiredPlanId in matchedRemotePlanIds) {
                val p = finalPlanById[requiredPlanId]
                if (p == null) {
                    if (requiredPlanId !in authoritativelyAbsentPlanIds) {
                        return EngineSwitchCloudCheckResult(
                            outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                            reason = "云端最终快照遗漏了已关联的父计划（$requiredPlanId），缺少权威不存在证据，已失败闭合阻止切换"
                        )
                    }
                    continue
                }
                if (!p.has("enabled") || p.get("enabled") !is Boolean || p.getBoolean("enabled")) {
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "云端父计划（$requiredPlanId）仍处于启用续期状态或缺少明确禁用标记，已阻止切换本机抢座"
                    )
                }
                if (p.has("user_intent_state") && p.optCleanString("user_intent_state") == "ACTIVE") {
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "云端父计划（$requiredPlanId）意图状态仍为 ACTIVE，尚未确认停止，已阻止切换本机抢座"
                    )
                }
            }

            // 2) Verify ALL expected child jobs (including detail-probed jobs omitted from snapshots!) are covered and have safe states!
            val finalJobById = LinkedHashMap<String, JSONObject>()
            for (i in 0 until finalJobs.length()) {
                val j = finalJobs.getJSONObject(i)
                finalJobById[j.optCleanString("id")] = j
            }
            if (cleanJobId != null && probedCleanJobObj != null && cleanJobId !in finalJobById) {
                val initialProbeObj = probedCleanJobObj!!
                val initialProbeSr = initialProbeObj.optJSONObject("school_reservation")
                    ?: initialProbeObj.optJSONObject("schoolReservation")
                val initialProbeNorm = normalizeCloudJobConfirmation(
                    jobId = cleanJobId,
                    job = initialProbeObj,
                    sr = initialProbeSr,
                    orderObj = null,
                    defaultStateWhenMissing = "RESULT_UNKNOWN"
                )
                val reprobeRaw = runCatching {
                    transport("GET", "$cleanBase/api/v1/reservation-jobs/$cleanJobId", null, accessToken, emptyMap())
                }.getOrNull()
                val reprobeRoot = reprobeRaw?.let { runCatching { JSONObject(it) }.getOrNull() }
                val reprobeData = if (reprobeRoot != null &&
                    reprobeRoot.has("ok") &&
                    reprobeRoot.get("ok") is Boolean &&
                    reprobeRoot.getBoolean("ok")
                ) {
                    reprobeRoot.optJSONObject("data")?.takeIf {
                        it.optCleanString("id") == cleanJobId &&
                            it.has("state") &&
                            it.optCleanString("state").isNotBlank()
                    }
                } else {
                    null
                }
                if (reprobeData != null) {
                    finalJobById[cleanJobId] = reprobeData
                } else {
                    // Initial probe ALREADY proved this job existed on Cloud; missing/error/vanishing on follow-up MUST NOT pass!
                    val initialDate = initialProbeObj.optCleanString("booking_local_date")
                    if (initialProbeNorm.hasCompleteConfirmedData &&
                        (initialDate.isBlank() || initialDate == targetLocalDate)
                    ) {
                        val resolvedSt = if (initialProbeNorm.isDelegationStopped) {
                            "DELEGATION_STOPPED_SCHOOL_CONFIRMED"
                        } else {
                            "CONFIRMED"
                        }
                        return EngineSwitchCloudCheckResult(
                            outcome = EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_CONFIRMED,
                            reason = "云端任务详情已确认锁定学校座位（预约号：${initialProbeNorm.verifiedBookingId}），禁止切换重复预约",
                            resolvedStatus = resolvedSt,
                            externalBookingId = initialProbeNorm.verifiedBookingId,
                            evidenceSha256 = initialProbeNorm.evidenceSha256,
                            bookedSeatAlias = initialProbeNorm.seatAlias,
                            bookedRegionAlias = initialProbeNorm.regionAlias
                        )
                    }
                    if (initialProbeNorm.externalExecutionState in setOf("DISPATCH_INTENT", "RESULT_UNKNOWN") ||
                        initialProbeNorm.state in setOf("EXECUTING", "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN")
                    ) {
                        val resolvedSt = when {
                            initialProbeNorm.state == "CANCEL_RESULT_UNKNOWN" ||
                                initialProbeNorm.schoolCancellationState == "CANCEL_RESULT_UNKNOWN" -> "CANCEL_RESULT_UNKNOWN"
                            initialProbeNorm.isDelegationStopped -> "DELEGATION_STOPPED_RESULT_UNKNOWN"
                            else -> "RESULT_UNKNOWN"
                        }
                        return EngineSwitchCloudCheckResult(
                            outcome = EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_DISPATCHED_OR_UNKNOWN,
                            reason = "云端详情探测发现任务处于执行中或待核对（状态：$resolvedSt），末次快照未覆盖且复查未消解，已阻止切换本机抢座",
                            resolvedStatus = resolvedSt
                        )
                    }
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "云端最终快照遗漏了详情已探测到的任务（$cleanJobId）且无法复核终态，已失败闭合阻止切换"
                    )
                }
            }
            for (expectedJobId in expectedScopedJobIds) {
                if (expectedJobId !in finalJobById && expectedJobId !in authoritativelyAbsentJobIds) {
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "云端最终快照遗漏了需核实的关联子任务（$expectedJobId），已失败闭合阻止切换"
                    )
                }
            }

            for (j in finalJobById.values) {
                val jId = j.optCleanString("id")
                val jPlanId = j.optCleanString("plan_id")
                val jDate = j.optCleanString("booking_local_date")
                val inParentScope = jPlanId.isNotBlank() && jPlanId in matchedRemotePlanIds
                val inTargetScope = (cleanJobId != null && jId == cleanJobId) || jDate == targetLocalDate || inParentScope
                if (!inTargetScope) continue

                if (j.has("parent_plan_enabled") &&
                    (j.get("parent_plan_enabled") !is Boolean || j.getBoolean("parent_plan_enabled"))
                ) {
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "云端父计划仍未停用，可能继续自动生成新任务，已阻止切换本机抢座"
                    )
                }

                val sr = j.optJSONObject("school_reservation") ?: j.optJSONObject("schoolReservation")
                val norm = normalizeCloudJobConfirmation(
                    jobId = jId,
                    job = j,
                    sr = sr,
                    orderObj = null,
                    defaultStateWhenMissing = "RESULT_UNKNOWN"
                )
                val isSameOrUnspecifiedTargetDate =
                    jDate == targetLocalDate || (cleanJobId != null && jId == cleanJobId && jDate.isBlank())
                if (norm.hasCompleteConfirmedData && isSameOrUnspecifiedTargetDate) {
                    val resolvedSt = if (norm.isDelegationStopped) "DELEGATION_STOPPED_SCHOOL_CONFIRMED" else "CONFIRMED"
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_CONFIRMED,
                        reason = "云端或另一台设备已完成该日期的学校座位预约（预约号：${norm.verifiedBookingId}），无需再切换为本机重复预约",
                        resolvedStatus = resolvedSt,
                        externalBookingId = norm.verifiedBookingId,
                        evidenceSha256 = norm.evidenceSha256,
                        bookedSeatAlias = norm.seatAlias,
                        bookedRegionAlias = norm.regionAlias
                    )
                }
                if (norm.externalExecutionState in setOf("DISPATCH_INTENT", "RESULT_UNKNOWN") ||
                    norm.state in setOf("EXECUTING", "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN")
                ) {
                    val resolvedSt = when {
                        norm.state == "CANCEL_RESULT_UNKNOWN" || norm.schoolCancellationState == "CANCEL_RESULT_UNKNOWN" ->
                            "CANCEL_RESULT_UNKNOWN"
                        norm.isDelegationStopped -> "DELEGATION_STOPPED_RESULT_UNKNOWN"
                        else -> "RESULT_UNKNOWN"
                    }
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_DISPATCHED_OR_UNKNOWN,
                        reason = "云端关联计划存在在途或结果待核对的子任务（日期：$jDate · 状态：$resolvedSt），为避免重复预约已阻止切换",
                        resolvedStatus = resolvedSt
                    )
                }
                if (norm.state !in setOf("CANCELLED", "FAILED", "EXPIRED", "SCHOOL_CANCELLED") &&
                    !(norm.hasCompleteConfirmedData && jDate != targetLocalDate)
                ) {
                    return EngineSwitchCloudCheckResult(
                        outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                        reason = "云端父计划下仍有未停止的子任务（日期：$jDate · 状态：${norm.state}），已阻止切换以避免重复预约"
                    )
                }
            }
            EngineSwitchCloudCheckResult(
                outcome = EngineSwitchCloudCheckOutcome.SAFE_TO_SWITCH_STOPPED,
                reason = "已停止云端父计划及全部待执行子任务，并核实无在途请求"
            )
        } catch (_: Exception) {
            EngineSwitchCloudCheckResult(
                outcome = EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED,
                reason = "当前网络离线或无法与云端协调停止旧任务，不能承诺避免重复预约，已阻止自动切换；请联网核实后再操作"
            )
        }
    }

    fun coordinateStopCloudJobBeforeEngineSwitch(
        accessToken: String,
        cloudJobId: String?,
        planId: String,
        targetLocalDate: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): Pair<EngineSwitchCloudCheckOutcome, String> {
        val res = coordinateStopCloudJobBeforeEngineSwitchDetailed(
            accessToken = accessToken,
            cloudJobId = cloudJobId,
            planId = planId,
            targetLocalDate = targetLocalDate,
            cloudBaseUrl = cloudBaseUrl
        )
        return res.outcome to res.reason
    }

    internal fun isCloudSeatCancelConfirmed(raw: String): Boolean {
        return runCatching {
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return false
            val data = root.optJSONObject("data") ?: return false
            val liveCancel = data.optJSONObject("live_cancel")
            val jobObj = data.optJSONObject("job")
            if (liveCancel == null && jobObj == null) return false

            val liveConfirmed = liveCancel != null &&
                liveCancel.optBoolean("cancelled", false) &&
                liveCancel.optCleanString("outcome", "SCHOOL_CANCELLED") == "SCHOOL_CANCELLED" &&
                liveCancel.optCleanString("school_cancellation_state", "SCHOOL_CANCELLED") == "SCHOOL_CANCELLED"

            // 严禁把 job.state == "CANCELLED"（仅代表停止云端委托、未曾发起预约）当作学校端退座成功！
            val jobConfirmed = jobObj != null &&
                jobObj.optCleanString("school_cancellation_state") == "SCHOOL_CANCELLED"

            if (liveCancel != null && jobObj != null) {
                liveConfirmed && jobConfirmed
            } else {
                liveConfirmed || jobConfirmed
            }
        }.getOrDefault(false)
    }

    /** 通过显式合成传输核对旧退座回执。 */
    fun cancelCloudHostedReservationSeat(
        accessToken: String,
        jobId: String,
        cloudBaseUrl: String,
        httpTransport: (String, String, String?, String?, Map<String, String>) -> String
    ): Boolean {
        if (accessToken.isBlank() || jobId.isBlank()) return false
        return runCatching {
            val url = "${cloudBaseUrl.trimEnd('/')}/api/v1/reservation-jobs/$jobId/cancel-seat"
            isCloudSeatCancelConfirmed(httpTransport("POST", url, "{}", accessToken, emptyMap()))
        }.getOrDefault(false)
    }

    /**
     * 使用 refresh_token 自动续期云端会话，返回 (newAccessToken, newRefreshToken)
     */
    fun refreshCloudSession(
        refreshToken: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): Pair<String, String>? {
        if (refreshToken.isBlank()) return null
        return runCatching {
            val transport = httpTransport ?: ::httpJsonRequest
            val cleanBase = cloudBaseUrl.trimEnd('/')
            val raw = transport(
                "POST",
                "$cleanBase/api/v1/auth/refresh",
                JSONObject().put("refresh_token", refreshToken.trim()).toString(),
                null,
                emptyMap()
            )
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val data = root.getJSONObject("data")
            val nextAt = data.optString("access_token").trim()
            val nextRt = data.optString("refresh_token").trim()
            if (nextAt.isNotEmpty() && nextRt.isNotEmpty()) nextAt to nextRt else null
        }.getOrNull()
    }

    /** 普通同步和手动核实共用。嵌套的原预约凭据只能佐证归属，不能替代本次学校退座回执。 */
    fun hasConsistentSchoolReceipt(job: JSONObject, owner: String?, school: String?, student: String?): Boolean {
        fun JSONObject.text(key: String) = (opt(key) as? String)?.trim()?.takeIf { it.cleanNullableLiteral() == it }
        fun JSONObject.matches(key: String, value: String?) = isNull(key) || (value != null && text(key) == value)
        val snake = !job.isNull("school_reservation")
        val camel = !job.isNull("schoolReservation")
        val receipt = job.optJSONObject("school_reservation") ?: job.optJSONObject("schoolReservation")
        if ((snake && camel) || ((snake || camel) && receipt == null)) return false
        val evidence = receipt?.optJSONObject("confirmed_booking_evidence")
        if (receipt != null && !receipt.isNull("confirmed_booking_evidence") && evidence == null) return false
        for (row in listOfNotNull(receipt, evidence)) {
            if ((row.has("_stopPersistencePending") && row.opt("_stopPersistencePending") != false) ||
                (row.has("cloud_user_id") && row.opt("cloud_user_id") != owner) ||
                !row.matches("school_id", school) || !row.matches("student_no", student) ||
                !row.matches("job_id", job.text("id")) || !row.matches("plan_id", job.text("plan_id"))
            ) return false
        }
        val booking = receipt?.text("external_booking_id")
        if (receipt != null && !receipt.isNull("external_booking_id") && booking == null) return false
        val original = evidence?.text("external_booking_id")
        if (evidence != null && !evidence.isNull("external_booking_id") && original == null) return false
        if (booking != null && original != null && booking != original) return false
        if ((booking != null || original != null) && !job.matches("external_booking_id", booking ?: original)) return false
        val cancelled = "SCHOOL_CANCELLED"
        val state = job.text("state")
        val cancellation = job.text("school_cancellation_state")
        val official = receipt?.text("official_status")
        val result = receipt?.text("school_cancellation_state")
        val pending = setOf("CANCEL_RESULT_UNKNOWN", "CANCEL_IN_PROGRESS")
        if ((official in pending || result in pending) && state !in pending && cancellation !in pending) return false
        if (receipt != null && state == "CANCELLED") return false
        if (official == "CANCELLED" || (official == "CONFIRMED" && state in setOf("ARMED", "FAILED", "EXPIRED"))) return false
        if (cancelled !in listOf(state, job.text("display_status"), cancellation, official, result)) return true
        return receipt != null && booking != null && state == cancelled && cancellation == cancelled &&
            (!job.has("display_status") || job.text("display_status") == cancelled) &&
            job.text("external_execution_state") !in setOf("DISPATCH_INTENT", "RESULT_UNKNOWN") &&
            official == cancelled && receipt.matches("school_cancellation_state", cancelled)
    }

    /** 双向快照只接收已确认的计划组。普通同步不代替显式停止或退座后的专用回读。 */
    fun syncCloudSnapshot(
        accessToken: String,
        studentNo: String?,
        delegatedSecret: String?,
        localParcels: List<CloudSyncedParcelDto>,
        cancelledJobOrPlanIds: List<String>,
        localActiveCloudPlans: List<CloudUnsyncedPlanUpsertDto> = emptyList(),
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        expectedCloudUserId: String? = null,
        expectedSchoolId: String? = null,
        authUpdate: SnapshotAuthUpdate? = null,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): CloudSyncSnapshotResult? {
        authUpdate?.entries = emptyMap()
        if (accessToken.isBlank()) return null
        val transport = httpTransport ?: ::httpJsonRequest
        return runCatching {
            ensurePersistentAuthStoreLoaded()
            val cleanBase = cloudBaseUrl.trimEnd('/')
            val cleanExpectedUser = expectedCloudUserId?.trim().orEmpty()
            val cleanStudentNo = studentNo?.trim().orEmpty()
            val hasBindingOrPlanPush = cleanStudentNo.isNotEmpty() || localActiveCloudPlans.isNotEmpty()
            val priorLocalMeta = resolveScopedAuthMetadata(cleanBase, accessToken, "haut", cleanStudentNo.ifEmpty { null })
            // 预取只供本次上推判断，不向共享缓存发布任何内容。
            val prefetched = if (hasBindingOrPlanPush && (priorLocalMeta == null || priorLocalMeta.authVersion <= 0 ||
                    priorLocalMeta.bindingId.isNullOrBlank() || priorLocalMeta.consentId.isNullOrBlank())) {
                runCatching {
                    val root = JSONObject(transport("GET", "$cleanBase/api/v1/sync/snapshot", null, accessToken, emptyMap()))
                    val data = root.getJSONObject("data")
                    if (!root.optBoolean("ok") || (cleanExpectedUser.isNotEmpty() &&
                            data.optJSONObject("user")?.optCleanString("cloud_user_id") != cleanExpectedUser)) emptyMap()
                    else snapshotAuthMetadata(cleanBase, accessToken, data)
                }.getOrNull().orEmpty()
            } else emptyMap()
            fun metadata(student: String) = prefetched[buildAuthScopeKey(cleanBase, accessToken, "haut", student)]
                ?: resolveScopedAuthMetadata(cleanBase, accessToken, "haut", student)
            val currentMeta = metadata(cleanStudentNo)
            val knownAuthVer = currentMeta?.authVersion ?: 0
            val knownBindId = currentMeta?.bindingId
            val knownConsentId = currentMeta?.consentId

            val itemOutcomes = mutableListOf<CloudSyncItemOutcome>()
            val needsReconfirmationBindings = mutableListOf<String>()
            val needsReconfirmationPlans = mutableListOf<String>()

            // 1. 判定当前学号绑定是否具备当前授权世代的显式确认
            val canPushBinding = when {
                cleanStudentNo.isEmpty() -> false
                knownAuthVer <= 1 -> true
                else -> currentMeta?.confirmedByClientAction == true &&
                    !knownBindId.isNullOrBlank() &&
                    !knownConsentId.isNullOrBlank()
            }
            if (cleanStudentNo.isNotEmpty()) {
                if (canPushBinding) {
                    itemOutcomes.add(CloudSyncItemOutcome("BINDING", cleanStudentNo, "SYNCED"))
                } else {
                    needsReconfirmationBindings.add(cleanStudentNo)
                    itemOutcomes.add(CloudSyncItemOutcome("BINDING", cleanStudentNo, "NEEDS_RECONFIRMATION",
                        "学校账号授权世代已更新（当前 v$knownAuthVer），需重新确认授权后方可同步凭据"))
                }
            }

            // 2. 逐笔校验本地待上推预约计划的授权版本、binding_id 与 consent_id 对应关系（严禁无来源旧计划借绑定级确认通过！）
            val eligiblePlanUpserts = mutableListOf<Pair<CloudUnsyncedPlanUpsertDto, ScopedCloudAuthMetadata>>()
            for (lp in localActiveCloudPlans) {
                val planSno = lp.studentNo?.trim()?.takeIf { it.isNotEmpty() } ?: cleanStudentNo
                val planScopeMeta = metadata(planSno) ?: currentMeta
                val serverVer = planScopeMeta?.authVersion ?: knownAuthVer
                val serverBindId = planScopeMeta?.bindingId
                val serverConsentId = planScopeMeta?.consentId

                val persistedProv = resolveScopedPlanProvenance(cleanBase, accessToken, lp.planId)
                val recordedAuthVer = if (lp.createdAuthVersion > 0) lp.createdAuthVersion else (persistedProv?.authVersion ?: 0)
                val recordedBindId = lp.boundBindingId?.trim()?.takeIf { it.isNotEmpty() } ?: persistedProv?.bindingId
                val recordedConsentId = lp.boundConsentId?.trim()?.takeIf { it.isNotEmpty() } ?: persistedProv?.consentId
                val recordedStudentNo = persistedProv?.studentNo?.trim().orEmpty()

                val isEligible = when {
                    // 无可验证授权来源（recordedAuthVer <= 0 或缺少明确 binding/consent 归属）的计划：
                    // 一律暂停并要求显式重新确认，绝不通过当前绑定或默认版本猜测授权！
                    recordedAuthVer <= 0 || recordedBindId.isNullOrBlank() || recordedConsentId.isNullOrBlank() -> false
                    recordedStudentNo.isNotEmpty() && (planSno.isEmpty() || recordedStudentNo != planSno) -> false
                    recordedAuthVer != serverVer.coerceAtLeast(1) -> false
                    !serverBindId.isNullOrBlank() && recordedBindId != serverBindId -> false
                    !serverConsentId.isNullOrBlank() && recordedConsentId != serverConsentId -> false
                    serverVer <= 1 -> true
                    planScopeMeta?.confirmedByClientAction == true -> true
                    else -> false
                }

                if (isEligible) {
                    val effectiveMeta = ScopedCloudAuthMetadata(
                        authVersion = serverVer.coerceAtLeast(1),
                        bindingId = serverBindId ?: recordedBindId,
                        consentId = serverConsentId ?: recordedConsentId,
                        confirmedByClientAction = true
                    )
                    eligiblePlanUpserts.add(lp to effectiveMeta)
                    itemOutcomes.add(CloudSyncItemOutcome("PLAN", lp.planId, "SYNCED"))
                } else {
                    needsReconfirmationPlans.add(lp.planId)
                    itemOutcomes.add(CloudSyncItemOutcome("PLAN", lp.planId, "NEEDS_RECONFIRMATION",
                        "预约计划缺少可验证的授权版本来源或未经当前授权世代（v${serverVer.coerceAtLeast(1)}）确认，需重新确认后恢复同步"))
                }
            }

            val bodyObj = JSONObject()
            val effectiveTopAuthVer = when {
                canPushBinding && knownAuthVer > 0 -> knownAuthVer
                eligiblePlanUpserts.isNotEmpty() -> eligiblePlanUpserts.first().second.authVersion
                else -> 0
            }
            if (effectiveTopAuthVer > 0) bodyObj.put("auth_version", effectiveTopAuthVer)
            if (canPushBinding && cleanStudentNo.isNotEmpty()) {
                val bindingObj = JSONObject()
                    .put("school_id", "haut")
                    .put("student_no", cleanStudentNo)
                if (!knownBindId.isNullOrBlank()) bindingObj.put("binding_id", knownBindId)
                if (!knownConsentId.isNullOrBlank()) bindingObj.put("consent_id", knownConsentId)
                if (knownAuthVer > 0) bindingObj.put("auth_version", knownAuthVer)
                if (!delegatedSecret.isNullOrBlank()) bindingObj.put("delegated_secret", delegatedSecret)
                bodyObj.put("school_binding_upserts", JSONArray().put(bindingObj))
            }
            val parcelUpserts = JSONArray()
            val parcelStatusUpdates = JSONArray()
            for (p in localParcels) {
                val cleanTracking = p.trackingNumber.cleanNullLiteral()
                // 无运单号的本机记录不能充当真实运单，也不随取件状态上传。
                if (cleanTracking.isBlank() || ParcelHubEngine.isLocalNumber(cleanTracking)) continue
                parcelUpserts.put(
                    JSONObject()
                        .put("tracking_number", cleanTracking)
                        .put("carrier_code", p.carrierCode.cleanNullLiteral("cainiao"))
                        .put("carrier_name", p.carrierName.cleanNullLiteral("校园快递"))
                        .put("status", p.status.cleanNullLiteral("IN_TRANSIT"))
                        .put("pickup_code", p.pickupCode.cleanNullLiteral(""))
                        .put("station_name", p.stationName.cleanNullLiteral(""))
                        .put("item_title", p.itemTitle.cleanNullLiteral(""))
                        .put("raw_notification_text", p.rawNotificationText.cleanNullLiteral(""))
                )
                if (p.status == "PICKED_UP") {
                    parcelStatusUpdates.put(
                        JSONObject()
                            .put("tracking_number", cleanTracking)
                            .put("status", "PICKED_UP")
                    )
                }
            }
            bodyObj.put("parcel_upserts", parcelUpserts)
            bodyObj.put("parcel_status_updates", parcelStatusUpdates)
            if (cancelledJobOrPlanIds.isNotEmpty()) {
                val cancelArr = JSONArray()
                cancelledJobOrPlanIds.forEach { cancelArr.put(it) }
                bodyObj.put("reservation_cancellations", cancelArr)
            }
            if (eligiblePlanUpserts.isNotEmpty()) {
                val planUpsertsArr = JSONArray()
                for ((lp, pMeta) in eligiblePlanUpserts) {
                    val seatsArr = JSONArray()
                    lp.candidateSeats.forEach { seatsArr.put(it) }
                    val planItemObj = JSONObject()
                        .put("plan_id", lp.planId)
                        .put("target_local_date", lp.targetLocalDate)
                        .put("target_local_time", lp.targetLocalTime)
                        .put("area_code", lp.areaName)
                        .put("area_name", lp.areaName)
                        .put("candidate_seats", seatsArr)
                        .put("repeat_days", lp.repeatDays.coerceIn(1, 30))
                        .put("remaining_days", lp.remainingDays.coerceIn(1, 30))
                        .put("allow_alternative_seat", lp.allowAlternativeSeat)
                    if (!pMeta.bindingId.isNullOrBlank()) {
                        planItemObj.put("school_binding_id", pMeta.bindingId)
                    }
                    if (!pMeta.consentId.isNullOrBlank()) {
                        planItemObj.put("consent_id", pMeta.consentId)
                    }
                    if (pMeta.authVersion > 0) {
                        planItemObj.put("auth_version", pMeta.authVersion)
                    }
                    planUpsertsArr.put(planItemObj)
                }
                bodyObj.put("reservation_plan_upserts", planUpsertsArr)
            }

            val raw = transport("POST", "$cleanBase/api/v1/sync/snapshot", bodyObj.toString(), accessToken, emptyMap())
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val data = root.getJSONObject("data")
            val userObj = data.optJSONObject("user") ?: JSONObject()
            val responseCloudUserId = userObj.optCleanString("cloud_user_id")
            if (cleanExpectedUser.isNotEmpty() && responseCloudUserId != cleanExpectedUser) return null
            val walletObj = data.optJSONObject("wallet") ?: JSONObject()
            val parcelsArr = data.optJSONArray("parcels") ?: JSONArray()
            val syncReportObj = data.optJSONObject("sync_report")
            fun rows(key: String) = data.optJSONArray(key)?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            }.orEmpty()
            fun JSONObject.foreignOwner() = has("cloud_user_id") && opt("cloud_user_id") != responseCloudUserId
            fun JSONObject.student() = (opt("student_no") as? String).cleanNullableLiteral()?.takeUnless { "***" in it }
            val bindings = rows("school_bindings").filterNot { it.foreignOwner() }
            val bindingStudentById = bindings.mapNotNull { binding ->
                val id = binding.optNullableCleanString("id") ?: return@mapNotNull null
                binding.student()?.let { id to it }
            }.toMap()
            val boundStudentNo = bindings.firstOrNull()?.student()

            // 先扫父计划及全部子任务，后出现的未落盘标记同样阻断整组。仅缺省或布尔 false 可放行。
            fun JSONObject.deferBooking() = foreignOwner() ||
                (has("_stopPersistencePending") && opt("_stopPersistencePending") != false)
            fun JSONObject.text(key: String) = (opt(key) as? String).cleanNullableLiteral()
            val jobRows = rows("reservation_jobs")
            val parents = rows("reservation_plans")
            val groups = jobRows.groupBy { it.text("plan_id") }
            val byId = jobRows.groupBy { it.text("id") }
            val byPlan = parents.groupBy { it.text("id") }
            val deferredPlans = parents.filter { it.deferBooking() }.mapTo(mutableSetOf()) { it.text("id") }
            // 已核实退座的任务还必须属于唯一、确已停用且无在途任务的计划。
            fun JSONObject.hasInactiveGroup(): Boolean {
                val id = text("id") ?: return false
                val plan = text("plan_id") ?: return false
                val parent = byPlan[plan]?.singleOrNull() ?: return false
                val intent = parent.opt("user_intent_state") as? String ?: return false
                if (byId[id]?.size != 1 || parent.opt("enabled") != false || intent !in setOf("REVOKED", "STOP_REQUESTED")) return false
                val children = groups.getValue(plan)
                val scope = children + parent
                if (scope.mapNotNull { it.student() }.distinct().size > 1 ||
                    (scope.mapNotNull { it.text("school_id") } + listOfNotNull(expectedSchoolId)).distinct().size > 1) return false
                return children.all {
                    it.text("id")?.let { key -> byId[key]?.size } == 1 && it.opt("user_intent_state") == intent &&
                        (!it.has("parent_plan_enabled") || it.opt("parent_plan_enabled") == false) &&
                        (!it.has("parent_plan_user_intent_state") || it.opt("parent_plan_user_intent_state") == intent) &&
                        it.text("state") in setOf("CANCELLED", "EXPIRED", "FAILED", "SCHOOL_CANCELLED", "CONFIRMED") &&
                        it.text("external_execution_state") !in setOf("DISPATCH_INTENT", "RESULT_UNKNOWN")
                }
            }
            for (job in jobRows) {
                val binding = job.text("school_binding_id") ?: job.text("binding_id")
                val student = job.student() ?: binding?.let { bindingStudentById[it] }
                val school = expectedSchoolId ?: job.text("school_id")
                if (job.deferBooking() || !hasConsistentSchoolReceipt(job, responseCloudUserId, school, student) ||
                    (job.optCleanString("state") == "SCHOOL_CANCELLED" && !job.hasInactiveGroup())
                ) deferredPlans += job.text("plan_id")
            }
            // 未能辨认待核计划时只暂停预约部分。隔离集合仅在本次响应内使用，不传给界面或日志。
            val partialBookings = deferredPlans.isNotEmpty()
            val unscoped = null in deferredPlans
            fun JSONObject.deferred(): Boolean {
                if (!partialBookings) return false
                val planId = text("plan_id")
                return unscoped || planId == null || planId in deferredPlans
            }
            val deferredJobs = jobRows.filter { it.deferred() }.mapTo(mutableSetOf()) { it.optCleanString("id") }
            val jobs = buildList {
                for (j in jobRows) {
                    val jId = j.optCleanString("id")
                    val jPlanId = j.optCleanString("plan_id")
                    if (j.deferred() || jId in deferredJobs) continue
                    val seats = j.optJSONArray("candidate_seats")?.let { array ->
                        (0 until array.length()).mapNotNull { array.optString(it).cleanNullableLiteral() }
                    }.orEmpty()
                    val jobBindId = j.optNullableCleanString("school_binding_id")
                        ?: j.optNullableCleanString("binding_id")
                    val provForJobPlan = jPlanId.takeIf { it.isNotBlank() }?.let {
                        resolveScopedPlanProvenance(cleanBase, accessToken, it)
                    }
                    val verifiedJobStudentNo = j.student()
                        ?: jobBindId?.let { bindingStudentById[it] }
                        ?: provForJobPlan?.takeIf { jobBindId.isNullOrBlank() || it.bindingId == jobBindId }
                            ?.studentNo?.takeIf { it.isNotBlank() && !it.contains("***") }
                    val sr = j.optJSONObject("school_reservation") ?: j.optJSONObject("schoolReservation")
                    val bookingDate = j.optCleanString("booking_local_date")
                    val repDays = j.optInt("repeat_days", 1).coerceIn(1, 30)
                    val remDays = j.optInt("remaining_days", repDays).coerceIn(0, 30)
                    val norm = normalizeCloudJobConfirmation(jId, j, sr, defaultStateWhenMissing = "ARMED")
                    val cancellationBookingId = when {
                        norm.state == "SCHOOL_CANCELLED" -> sr?.text("external_booking_id")
                        norm.state == "CANCEL_RESULT_UNKNOWN" || norm.schoolCancellationState == "MANUAL_ACTION_REQUIRED" ->
                            sr?.optNullableCleanString("external_booking_id") ?: j.optNullableCleanString("external_booking_id")
                        else -> null
                    }
                    add(
                        CloudSyncedReservationJobDto(
                            jobId = jId,
                            planId = jPlanId,
                            areaCode = j.optCleanString("area_code", "4F_NORTH"),
                            areaName = j.optCleanString("area_name", "4楼北自习区"),
                            candidateSeats = seats,
                            slotWindow = j.optCleanString("slot_window", "08:00-22:00"),
                            targetLocalDate = bookingDate,
                            targetLocalTime = j.optCleanString("target_local_time", "07:00:00"),
                            state = norm.state,
                            externalBookingId = norm.verifiedBookingId.takeIf { it.isNotBlank() } ?: cancellationBookingId,
                            evidenceSha256 = norm.evidenceSha256.takeIf { it.isNotBlank() },
                            bookedSeatAlias = norm.seatAlias.takeIf { it.isNotBlank() },
                            bookedRegionAlias = norm.regionAlias.takeIf { it.isNotBlank() },
                            repeatDays = repDays,
                            remainingDays = remDays,
                            endLocalDate = j.optCleanString("end_local_date", bookingDate).ifBlank { bookingDate },
                            userIntentState = norm.userIntentState,
                            externalExecutionState = norm.externalExecutionState,
                            schoolCancellationState = norm.schoolCancellationState,
                            displayStatus = norm.displayStatus,
                            statusLabel = j.optCleanString("status_label", ""),
                            billingState = norm.billingState,
                            schoolBindingId = jobBindId,
                            studentNo = verifiedJobStudentNo
                        )
                    )
                }
            }

            val orders = rows("orders").mapNotNull { order ->
                val jobId = order.optCleanString("job_id")
                if (unscoped || jobId in deferredJobs || order.optCleanString("plan_id") in deferredPlans ||
                    order.foreignOwner()) return@mapNotNull null
                CloudSyncedOrderDto(
                    orderId = order.optCleanString("id"),
                    jobId = jobId,
                    pricePeach = order.optDouble("price_peach", 0.1),
                    paymentState = order.optCleanString("payment_state", "PAID"),
                    paidAtIso = order.optNullableCleanString("paid_at"),
                    createdAtIso = order.optCleanString("created_at")
                )
            }

            val parcels = parseCloudParcels(parcelsArr)
            val campusContentObj = data.optJSONObject("campus_content")
            val parsedCampusContent = campusContentObj?.let { parseCampusContentJson(it) }
            val serverReconfirmCount = syncReportObj?.optInt("plans_needing_reconfirmation_count", 0) ?: 0
            val totalReconfirmCount = needsReconfirmationPlans.size + needsReconfirmationBindings.size + serverReconfirmCount
            val syncStatus = when {
                totalReconfirmCount > 0 -> "PARTIAL_NEEDS_RECONFIRMATION"
                partialBookings -> "PARTIAL_BOOKINGS"
                else -> "FULLY_SYNCED"
            }
            val syncSummaryMessage = when {
                partialBookings && totalReconfirmCount > 0 -> "部分预约状态待核实，另有授权需要重新确认"
                partialBookings -> "部分预约状态待核实，请稍后重新同步"
                needsReconfirmationPlans.isNotEmpty() ->
                    "余额已更新，${needsReconfirmationPlans.size} 个预约计划需要重新确认授权"
                needsReconfirmationBindings.isNotEmpty() ->
                    "余额已更新，学校绑定（${needsReconfirmationBindings.joinToString(", ")}）需要重新确认授权"
                serverReconfirmCount > 0 ->
                    syncReportObj?.optCleanString("summary_message")?.ifBlank { null }
                        ?: "余额已更新，${serverReconfirmCount} 个预约计划需要重新确认授权"
                else -> "云端数据已完整同步"
            }

            CloudSyncSnapshotResult(
                cloudUserId = userObj.optCleanString("cloud_user_id"),
                ssoSubject = userObj.optCleanString("sso_subject"),
                displayName = userObj.optCleanString("username").ifBlank { userObj.optCleanString("display_name") },
                peachBalance = walletObj.optDouble("peach_balance", 0.0).let { if (it.isNaN()) 0.0 else it },
                peachUsed = walletObj.optDouble("peach_used", 0.0).let { if (it.isNaN()) 0.0 else it },
                group = walletObj.optCleanString("group", "默认分组"),
                affCode = walletObj.optCleanString("aff_code", ""),
                boundStudentNo = boundStudentNo,
                jobs = jobs,
                bookingSnapshotComplete = !partialBookings,
                orders = orders,
                parcels = parcels,
                parcelSnapshotComplete = data.optJSONArray("parcels")?.length() == parcels.size,
                campusContent = parsedCampusContent,
                campusContentRawJson = campusContentObj?.toString(),
                authVersion = data.optInt("auth_version", 1).coerceAtLeast(1),
                syncStatus = syncStatus,
                syncSummaryMessage = syncSummaryMessage,
                needsReconfirmationBindingStudentNos = needsReconfirmationBindings.distinct(),
                needsReconfirmationPlanIds = needsReconfirmationPlans.distinct(),
                itemOutcomes = itemOutcomes
            ).also { authUpdate?.entries = snapshotAuthMetadata(cleanBase, accessToken, data) }
        }.getOrNull()
    }

    /**
     * 拉取服务器云控下发的校园频道与学生社团配置 (`GET /api/v1/campus-content?school_id=haut`)。
     * 支持免登录公共访问，确保所有学生在打开 App 时第一时间看到云端最新下发的社团与频道内容。
     */
    fun fetchPublicCampusContent(
        schoolId: String = "haut",
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): Pair<CampusCommunityCloudCatalog, String>? {
        return runCatching {
            val cleanBase = cloudBaseUrl.trimEnd('/')
            val raw = httpJsonRequest(
                method = "GET",
                url = "$cleanBase/api/v1/campus-content?school_id=$schoolId",
                bodyJson = null,
                bearerToken = null
            )
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val data = root.optJSONObject("data") ?: return null
            val catalog = parseCampusContentJson(data) ?: return null
            catalog to data.toString()
        }.getOrNull()
    }

    fun parseCampusContentJsonString(rawJson: String?): CampusCommunityCloudCatalog? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching {
            parseCampusContentJson(JSONObject(rawJson))
        }.getOrNull()
    }

    fun parseCampusContentJson(data: JSONObject): CampusCommunityCloudCatalog? {
        return runCatching {
            val schoolId = data.optCleanString("school_id", "haut").ifBlank { "haut" }
            val version = data.optLong("version", 1L).coerceAtLeast(1L)
            if (version < 2L) return@runCatching null
            val updatedAt = data.optCleanString("updated_at", "")
            val bObj = data.optJSONObject("bulletin")
            val bulletin = if (bObj != null) {
                CampusCommunityBulletin(
                    enabled = bObj.optBoolean("enabled", true),
                    title = bObj.optCleanString("title", "河工大合作社团与交流群云端直通车"),
                    content = bObj.optCleanString("content", ""),
                    tag = bObj.optCleanString("tag", "云端实时同步").ifBlank { "云端实时同步" },
                    actionUrl = bObj.optCleanString("action_url", "")
                )
            } else {
                CampusCommunityBulletin()
            }

            val chArr = data.optJSONArray("channels")
            val parsedChannels = buildList {
                if (chArr != null) {
                    for (i in 0 until chArr.length()) {
                        val ch = chArr.optJSONObject(i) ?: continue
                        if (!ch.optBoolean("enabled", true)) continue
                        val id = ch.optCleanString("id")
                        val title = ch.optCleanString("title")
                        if (id.isEmpty() || title.isEmpty()) continue
                        add(
                            PresetQqChannelItem(
                                id = id,
                                title = title,
                                subtitle = ch.optCleanString("subtitle", ""),
                                tagLabel = ch.optCleanString("tag_label", ch.optCleanString("tagLabel", "频道")).ifBlank { "频道" },
                                defaultInviteUrl = ch.optCleanString("invite_url", ch.optCleanString("defaultInviteUrl", "https://pd.qq.com/s/hautcampus")),
                                channelNumberHint = ch.optCleanString("channel_number_hint", "点击加入").ifBlank { "点击加入" },
                                enabled = true,
                                pinned = ch.optBoolean("pinned", false),
                                sortOrder = ch.optInt("sort_order", (i + 1) * 10)
                            )
                        )
                    }
                }
            }.sortedWith(compareByDescending<PresetQqChannelItem> { it.pinned }.thenBy { it.sortOrder })

            val clArr = data.optJSONArray("clubs")
            val parsedClubs = buildList {
                if (clArr != null) {
                    for (i in 0 until clArr.length()) {
                        val cl = clArr.optJSONObject(i) ?: continue
                        if (!cl.optBoolean("enabled", true)) continue
                        val id = cl.optCleanString("id")
                        val name = cl.optCleanString("name")
                        if (id.isEmpty() || name.isEmpty()) continue
                        val hlArr = cl.optJSONArray("highlights")
                        val highlights = buildList {
                            if (hlArr != null) {
                                for (k in 0 until hlArr.length()) {
                                    val h = hlArr.optString(k).cleanNullLiteral()
                                    if (h.isNotEmpty()) add(h)
                                }
                            }
                        }
                        val presetClub = PresetCampusCommunityCatalog.defaultCampusClubs.firstOrNull { it.id == id }
                        val rawVenue = cl.optCleanString(
                            "activity_venue",
                            cl.optCleanString("activityVenue", presetClub?.activityVenue ?: "大学生活动中心")
                        ).ifBlank { "大学生活动中心" }
                        val isLegacyComputerServiceVenue = id == "club_partner_computer_service" &&
                            (rawVenue.contains("8号") || rawVenue.contains("活动中心"))
                        val normalizedVenue = if (isLegacyComputerServiceVenue) {
                            "莲花街校区 学生宿舍F01 W111"
                        } else {
                            rawVenue
                        }
                        val normalizedCampusName = if (isLegacyComputerServiceVenue) {
                            "莲花街校区"
                        } else {
                            cl.optCleanString("campus_name", cl.optCleanString("campusName", presetClub?.campusName.orEmpty()))
                        }
                        val normalizedBuildingName = if (isLegacyComputerServiceVenue) {
                            "学生宿舍F01"
                        } else {
                            cl.optCleanString("building_name", cl.optCleanString("buildingName", presetClub?.buildingName.orEmpty()))
                        }
                        val normalizedRoomNumber = if (isLegacyComputerServiceVenue) {
                            "W111"
                        } else {
                            cl.optCleanString("room_number", cl.optCleanString("roomNumber", presetClub?.roomNumber.orEmpty()))
                        }
                        add(
                            CampusClubItem(
                                id = id,
                                name = name,
                                category = CampusClubCategory.fromWireName(cl.optCleanString("category")),
                                affiliatedUnit = cl.optCleanString("affiliated_unit", cl.optCleanString("affiliatedUnit", "校团委")).ifBlank { "校团委" },
                                activityVenue = normalizedVenue,
                                campusName = normalizedCampusName,
                                buildingName = normalizedBuildingName,
                                roomNumber = normalizedRoomNumber,
                                summary = cl.optCleanString("summary", ""),
                                qqGroupNumber = cl.optCleanString("qq_group_number", cl.optCleanString("qqGroupNumber", "")),
                                highlights = highlights,
                                enabled = true,
                                pinned = cl.optBoolean("pinned", false),
                                sortOrder = cl.optInt("sort_order", (i + 1) * 10)
                            )
                        )
                    }
                }
            }.sortedWith(compareByDescending<CampusClubItem> { it.pinned }.thenBy { it.sortOrder })

            val compArr = data.optJSONArray("competitions")
            val parsedCompetitions = buildList {
                if (compArr != null) {
                    for (i in 0 until compArr.length()) {
                        val cp = compArr.optJSONObject(i) ?: continue
                        if (!cp.optBoolean("enabled", true)) continue
                        val id = cp.optCleanString("id")
                        val title = cp.optCleanString("title", cp.optCleanString("name"))
                        if (id.isEmpty() || title.isEmpty()) continue
                        val presetFallback = PresetCampusCommunityCatalog.defaultCompetitions.firstOrNull { it.id == id }
                        val majorArr = cp.optJSONArray("recommended_major_tracks")
                            ?: cp.optJSONArray("recommendedMajorTracks")
                        val majorTracks = buildList {
                            if (majorArr != null) {
                                for (k in 0 until majorArr.length()) {
                                    val m = majorArr.optString(k).cleanNullLiteral()
                                    if (m.isNotEmpty()) add(CampusMajorTrack.fromWireName(m))
                                }
                            }
                        }.distinct().ifEmpty {
                            presetFallback?.recommendedMajorTracks ?: listOf(CampusMajorTrack.ALL_MAJORS)
                        }
                        val tagsArr = cp.optJSONArray("interest_tags")
                            ?: cp.optJSONArray("interestTags")
                        val interestTags = buildList {
                            if (tagsArr != null) {
                                for (k in 0 until tagsArr.length()) {
                                    val t = tagsArr.optString(k).cleanNullLiteral()
                                    if (t.isNotEmpty()) add(t)
                                }
                            }
                        }.ifEmpty { presetFallback?.interestTags.orEmpty() }
                        val rawUrl = cp.optCleanString(
                            "official_website_url",
                            cp.optCleanString("officialWebsiteUrl", presetFallback?.officialWebsiteUrl.orEmpty())
                        )
                        val safeWebsiteUrl = if (rawUrl.startsWith("https://", ignoreCase = true)) {
                            rawUrl
                        } else {
                            presetFallback?.officialWebsiteUrl.orEmpty()
                        }
                        add(
                            CampusCompetitionItem(
                                id = id,
                                title = title,
                                shortTitle = cp.optCleanString(
                                    "short_title",
                                    cp.optCleanString("shortTitle", presetFallback?.shortTitle ?: title)
                                ).ifBlank { title },
                                tierBadge = cp.optCleanString(
                                    "tier_badge",
                                    cp.optCleanString("tierBadge", presetFallback?.tierBadge ?: "教育部白名单 A 类赛事")
                                ).ifBlank { "教育部白名单 A 类赛事" },
                                category = CampusCompetitionCategory.fromWireName(
                                    cp.optCleanString("category", presetFallback?.category?.name.orEmpty())
                                ),
                                recommendedMajorTracks = majorTracks,
                                interestTags = interestTags,
                                organizer = cp.optCleanString("organizer", presetFallback?.organizer.orEmpty()),
                                hautHostCollege = cp.optCleanString(
                                    "haut_host_college",
                                    cp.optCleanString("hautHostCollege", presetFallback?.hautHostCollege ?: "创新创业学院")
                                ),
                                registrationWindow = cp.optCleanString(
                                    "registration_window",
                                    cp.optCleanString("registrationWindow", presetFallback?.registrationWindow ?: "关注赛事官网通知")
                                ),
                                teamMode = cp.optCleanString(
                                    "team_mode",
                                    cp.optCleanString("teamMode", presetFallback?.teamMode ?: "1–5人组队")
                                ),
                                difficultyLabel = cp.optCleanString(
                                    "difficulty_label",
                                    cp.optCleanString("difficultyLabel", presetFallback?.difficultyLabel ?: "大一友好")
                                ),
                                beginnerFriendly = cp.optBoolean(
                                    "beginner_friendly",
                                    cp.optBoolean("beginnerFriendly", presetFallback?.beginnerFriendly ?: true)
                                ),
                                summary = cp.optCleanString("summary", presetFallback?.summary.orEmpty()),
                                skillRoadmap = cp.optCleanString(
                                    "skill_roadmap",
                                    cp.optCleanString("skillRoadmap", presetFallback?.skillRoadmap.orEmpty())
                                ),
                                officialWebsiteUrl = safeWebsiteUrl,
                                partnerClubId = cp.optCleanString(
                                    "partner_club_id",
                                    cp.optCleanString("partnerClubId", presetFallback?.partnerClubId.orEmpty())
                                ),
                                partnerClubName = cp.optCleanString(
                                    "partner_club_name",
                                    cp.optCleanString("partnerClubName", presetFallback?.partnerClubName.orEmpty())
                                ),
                                partnerClubQq = cp.optCleanString(
                                    "partner_club_qq",
                                    cp.optCleanString("partnerClubQq", presetFallback?.partnerClubQq.orEmpty())
                                ),
                                enabled = true,
                                pinned = cp.optBoolean("pinned", presetFallback?.pinned ?: false),
                                sortOrder = cp.optInt("sort_order", cp.optInt("sortOrder", (i + 1) * 10))
                            )
                        )
                    }
                }
            }.sortedWith(compareByDescending<CampusCompetitionItem> { it.pinned }.thenBy { it.sortOrder })

            val effectiveCompetitions = if (compArr != null && (parsedCompetitions.isNotEmpty() || version >= 3L)) {
                parsedCompetitions.ifEmpty { PresetCampusCommunityCatalog.defaultCompetitions }
            } else {
                PresetCampusCommunityCatalog.defaultCompetitions
            }

            val offObj = data.optJSONObject("official_channels") ?: data.optJSONObject("officialChannels")
            val officialChannels = if (offObj != null) {
                val rawChUrl = offObj.optCleanString(
                    "user_feedback_channel_url",
                    offObj.optCleanString("userFeedbackChannelUrl", "https://github.com/yellowpeachxgp/day-in-school/issues")
                )
                val safeChUrl = if (rawChUrl.startsWith("https://", ignoreCase = true)) {
                    rawChUrl
                } else {
                    "https://github.com/yellowpeachxgp/day-in-school/issues"
                }
                cn.edu.haut.campus.core.model.CampusOfficialChannelsConfig(
                    userFeedbackQqGroup = offObj.optCleanString(
                        "user_feedback_qq_group",
                        offObj.optCleanString("userFeedbackQqGroup", "")
                    ),
                    userFeedbackChannelUrl = safeChUrl,
                    wechatOfficialAccountName = offObj.optCleanString(
                        "wechat_official_account_name",
                        offObj.optCleanString("wechatOfficialAccountName", "")
                    ),
                    wechatOfficialAccountStatus = offObj.optCleanString(
                        "wechat_official_account_status",
                        offObj.optCleanString("wechatOfficialAccountStatus", "PENDING")
                    ).ifBlank { "PENDING" }
                )
            } else {
                cn.edu.haut.campus.core.model.CampusOfficialChannelsConfig()
            }

            CampusCommunityCloudCatalog(
                schoolId = schoolId,
                version = version,
                updatedAtIso = updatedAt,
                bulletin = bulletin,
                officialChannels = officialChannels,
                channels = if (chArr != null) parsedChannels else PresetCampusCommunityCatalog.defaultQqChannels,
                clubs = if (clArr != null) parsedClubs else PresetCampusCommunityCatalog.defaultCampusClubs,
                competitions = effectiveCompetitions,
                isFromCloud = chArr != null || clArr != null || compArr != null || offObj != null
            )
        }.getOrNull()
    }

    internal fun validateAllowedCloudUrl(rawUrl: String): URL {
        val endpoint = OfficialServiceRoutePolicy.parseHttpsEndpoint(rawUrl)
            ?: throw SecurityException("拒绝非 HTTPS 或含非法端口的云服务地址")
        val host = endpoint.host
        val allowed = host == "campus.yellowpeachxgp.com" ||
            host.endsWith(".yellowpeachxgp.com") ||
            host == "xpeach.codes" ||
            host.endsWith(".xpeach.codes") ||
            host == "cloud.dayinschool.haut.edu.cn"
        if (!allowed) {
            throw SecurityException("拒绝向未授权的云端域名发送请求: $host")
        }
        return URL(endpoint.urlText)
    }

    private fun httpJsonRequest(
        method: String,
        url: String,
        bodyJson: String?,
        bearerToken: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): String = httpJsonResponse(method, url, bodyJson, bearerToken, extraHeaders).body

    private fun httpJsonResponse(
        method: String,
        url: String,
        bodyJson: String?,
        bearerToken: String?,
        extraHeaders: Map<String, String>,
        guardedLogout: Boolean = false
    ): CloudLogoutHttpResponse {
        val validatedUrl = validateAllowedCloudUrl(url)
        val bodyBytes = bodyJson?.toByteArray(StandardCharsets.UTF_8)
        val conn = (validatedUrl.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            for ((k, v) in extraHeaders) {
                setRequestProperty(k, v)
            }
            if (bodyBytes != null) {
                doOutput = true
                if (guardedLogout) setFixedLengthStreamingMode(bodyBytes.size)
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (bodyBytes != null) {
                conn.outputStream.use { out ->
                    out.write(bodyBytes)
                }
            }
            val code = conn.responseCode
            if (guardedLogout && (code == 401 || code == 409)) return CloudLogoutHttpResponse(code, "")
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val text = stream?.use { input ->
                val maxBytes = 2 * 1024 * 1024
                val buffer = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) {
                        throw IllegalStateException("云端响应体积超出 2MB 安全上限")
                    }
                    out.write(buffer, 0, n)
                }
                out.toString(StandardCharsets.UTF_8.name())
            }.orEmpty()
            return CloudLogoutHttpResponse(code, text)
        } finally {
            conn.disconnect()
        }
    }

    fun buildDebitIdempotencyKey(orderId: String): String =
        "dis:reservation:$orderId:debit:v1"

    fun buildRefundIdempotencyKey(orderId: String): String =
        "dis:reservation:$orderId:refund:v1"

    // --- Campus Moments (Lost & Found Plaza, Second-Hand Textbooks, Anti-Lost QR Tags) ---
    fun fetchMomentsSnapshot(
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        bearerToken: String? = null,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): Pair<CampusMomentsSnapshot, String>? = runCatching {
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val transport = httpTransport ?: ::httpJsonRequest
        val raw = transport(
            "GET",
            "$cleanBase/api/v1/moments/snapshot",
            null,
            bearerToken?.takeIf { it.isNotBlank() },
            emptyMap()
        )
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) return null
        val data = root.optJSONObject("data") ?: return null
        // 缺少帖子集合不能当作「已清空」。空数组则是另一台设备删除最后一帖后的有效结果。
        if (data.optJSONArray("posts") == null) return null
        val snap = parseMomentsSnapshotJson(data) ?: return null
        snap to data.toString()
    }.getOrNull()

    fun publishMomentsPostToCloud(
        post: MomentsPostItem,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        bearerToken: String? = null,
        contactVisibility: String = "PUBLIC"
    ): MomentsPostItem? = runCatching {
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val body = JSONObject()
            .put("id", post.id)
            .put("type", post.type.wireName)
            .put("title", post.title)
            .put("category", post.category)
            .put("campus", post.campus)
            .put("location", post.location)
            .put("description", post.description)
            .put("contact", post.contact)
            .put("reward_note", post.rewardNote)
            .put("author_name", post.authorName)
            .put("author_student_no_masked", post.authorStudentNoMasked)
            .put("contact_visibility", contactVisibility)
            .toString()
        val raw = httpJsonRequest(
            method = "POST",
            url = "$cleanBase/api/v1/moments/posts",
            bodyJson = body,
            bearerToken = bearerToken?.takeIf { it.isNotBlank() }
        )
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) return null
        parseMomentsPostJson(root.optJSONObject("data") ?: return null)
    }.getOrNull()

    fun addMomentsCommentToCloud(
        postId: String,
        authorName: String,
        content: String,
        contactHint: String = "",
        clientMessageId: String? = null,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        bearerToken: String? = null,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): MomentsPostItem? = runCatching {
        val transport = httpTransport ?: ::httpJsonRequest
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val body = JSONObject()
            .put("author_name", authorName)
            .put("content", content)
            .put("contact_hint", contactHint)
            .apply {
                // Per-send idempotency key; servers that don't support it yet
                // safely ignore the unknown field.
                if (!clientMessageId.isNullOrBlank()) put("client_message_id", clientMessageId)
            }
            .toString()
        val raw = transport(
            "POST",
            "$cleanBase/api/v1/moments/posts/${Uri.encode(postId)}/comments",
            body,
            bearerToken?.takeIf { it.isNotBlank() },
            emptyMap()
        )
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) return null
        parseMomentsPostJson(root.optJSONObject("data") ?: return null)
    }.getOrNull()

    fun mutateMomentsPostOnCloud(
        postId: String,
        action: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        bearerToken: String? = null,
        reason: String? = null,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): Boolean = runCatching {
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val bodyObj = JSONObject().put("action", action)
        if (!reason.isNullOrBlank()) {
            bodyObj.put("reason", reason.trim())
        }
        val transport = httpTransport ?: ::httpJsonRequest
        val raw = transport(
            "POST",
            "$cleanBase/api/v1/moments/posts/${Uri.encode(postId)}/action",
            bodyObj.toString(),
            bearerToken?.takeIf { it.isNotBlank() },
            emptyMap()
        )
        matchesMomentsReceipt(JSONObject(raw), postId, action)
    }.getOrDefault(false)

    internal fun matchesMomentsReceipt(root: JSONObject, postId: String, action: String): Boolean {
        if (!root.optBoolean("ok") || postId.isBlank()) return false
        val data = root.optJSONObject("data") ?: return false
        if (action == "DELETE") return data.optCleanString("deleted_id") == postId
        if (data.optCleanString("id") != postId) return false
        return when (action) {
            "RESOLVE" -> data.optCleanString("status") == "RESOLVED"
            "REOPEN" -> data.optCleanString("status") == "OPEN"
            else -> true
        }
    }

    data class MomentsContactRequestDto(
        val id: String,
        val postId: String,
        val senderUserId: String,
        val senderName: String,
        val message: String,
        val contactInfo: String,
        val status: String,
        val replyMessage: String?,
        val initiatorContact: String?,
        val createdAt: String,
        val messages: List<cn.edu.haut.campus.core.model.MomentsContactMessage> = emptyList()
    )

    internal fun parseMomentsContactRequestDto(
        d: JSONObject,
        fallbackPostId: String,
        fallbackSenderName: String = "河工大同学",
        fallbackMessage: String = "",
        fallbackContactInfo: String = "",
        fallbackStatus: String = "PENDING",
        fallbackId: String = ""
    ): MomentsContactRequestDto {
        val reqId = d.optCleanString("id", fallbackId)
        val senderName = d.optCleanString("sender_name", fallbackSenderName).ifBlank { "河工大同学" }
        val message = d.optCleanString("message", fallbackMessage)
        val replyMessage = d.optNullableCleanString("reply_message")
        val createdAt = d.optCleanString("created_at").substringBefore("T").ifBlank { "刚刚" }
        val rawMsgs = d.optJSONArray("messages")
        val parsedMsgs = buildList {
            if (rawMsgs != null && rawMsgs.length() > 0) {
                for (i in 0 until rawMsgs.length()) {
                    val m = rawMsgs.optJSONObject(i) ?: continue
                    val content = m.optCleanString("content")
                    if (content.isBlank()) continue
                    val role = m.optCleanString("sender_role", "REQUESTER").uppercase()
                    add(
                        cn.edu.haut.campus.core.model.MomentsContactMessage(
                            id = m.optCleanString("id", "${reqId}_m_$i"),
                            senderRole = role,
                            senderName = m.optCleanString(
                                "sender_name",
                                if (role == "OWNER") "发起人" else senderName
                            ),
                            content = content,
                            createdAt = m.optCleanString("created_at").substringBefore("T").ifBlank { createdAt }
                        )
                    )
                }
            }
            if (isEmpty()) {
                if (message.isNotBlank()) {
                    add(
                        cn.edu.haut.campus.core.model.MomentsContactMessage(
                            id = "${reqId}_init",
                            senderRole = "REQUESTER",
                            senderName = senderName,
                            content = message,
                            createdAt = createdAt
                        )
                    )
                }
                if (!replyMessage.isNullOrBlank()) {
                    add(
                        cn.edu.haut.campus.core.model.MomentsContactMessage(
                            id = "${reqId}_reply",
                            senderRole = "OWNER",
                            senderName = "发起人",
                            content = replyMessage,
                            createdAt = d.optCleanString("updated_at").substringBefore("T").ifBlank { createdAt }
                        )
                    )
                }
            }
        }
        return MomentsContactRequestDto(
            id = reqId,
            postId = d.optCleanString("post_id", fallbackPostId),
            senderUserId = d.optCleanString("sender_user_id"),
            senderName = senderName,
            message = message,
            contactInfo = d.optCleanString("contact_info", fallbackContactInfo),
            status = d.optCleanString("status", fallbackStatus),
            replyMessage = replyMessage,
            initiatorContact = d.optNullableCleanString("initiator_contact"),
            createdAt = createdAt,
            messages = parsedMsgs
        )
    }

    fun submitMomentsContactRequestToCloud(
        postId: String,
        senderName: String,
        message: String,
        contactInfo: String,
        idempotencyKey: String,
        bearerToken: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): MomentsContactRequestDto? = runCatching {
        if (bearerToken.isBlank()) return null
        val transport = httpTransport ?: ::httpJsonRequest
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val body = JSONObject()
            .put("sender_name", senderName)
            .put("message", message)
            .put("contact_info", contactInfo)
            .put("client_request_id", idempotencyKey)
            .toString()
        val raw = transport(
            "POST",
            "$cleanBase/api/v1/moments/posts/${Uri.encode(postId)}/contact-requests",
            body,
            bearerToken,
            emptyMap()
        )
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) return null
        val d = root.optJSONObject("data") ?: return null
        parseMomentsContactRequestDto(
            d = d,
            fallbackPostId = postId,
            fallbackSenderName = senderName,
            fallbackMessage = message,
            fallbackContactInfo = contactInfo,
            fallbackStatus = "PENDING"
        )
    }.getOrNull()

    data class MomentsContactRequestsListResult(
        val isOwner: Boolean = false,
        val canManage: Boolean = false,
        val isLegacyUnowned: Boolean = false,
        val requests: List<MomentsContactRequestDto> = emptyList(),
        val loaded: Boolean = false
    )

    fun claimLegacyMomentsPostOnCloud(
        postId: String,
        claimToken: String,
        bearerToken: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): MomentsPostItem? = runCatching {
        val cleanToken = claimToken.trim()
        if (bearerToken.isBlank() || (cleanToken.isNotEmpty() && cleanToken.length < 32)) return null
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val bodyObj = JSONObject().put("action", "CLAIM_OWNERSHIP")
        // 无认领码时只由服务端核验可信的唯一登录绑定。
        if (cleanToken.isNotEmpty()) bodyObj.put("claim_token", cleanToken)
        val raw = httpJsonRequest(
            method = "POST",
            url = "$cleanBase/api/v1/moments/posts/${Uri.encode(postId)}/action",
            bodyJson = bodyObj.toString(),
            bearerToken = bearerToken
        )
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) return null
        parseMomentsPostJson(root.optJSONObject("data") ?: return null)
            ?.takeIf { it.id == postId && it.isOwner }
    }.getOrNull()

    fun fetchMomentsContactRequestsResultFromCloud(
        postId: String,
        bearerToken: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): MomentsContactRequestsListResult = runCatching {
        if (bearerToken.isBlank()) return MomentsContactRequestsListResult()
        val transport = httpTransport ?: ::httpJsonRequest
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val raw = transport(
            "GET",
            "$cleanBase/api/v1/moments/posts/${Uri.encode(postId)}/contact-requests",
            null,
            bearerToken,
            emptyMap()
        )
        parseContactRequests(postId, JSONObject(raw))
    }.getOrDefault(MomentsContactRequestsListResult())

    internal fun parseContactRequests(postId: String, root: JSONObject): MomentsContactRequestsListResult {
        val unavailable = MomentsContactRequestsListResult()
        if (!root.optBoolean("ok", false)) return unavailable
        val dataObj = root.optJSONObject("data") ?: return unavailable
        if (postId.isBlank() || dataObj.optCleanString("post_id") != postId) return unavailable
        val isOwner = dataObj.optBoolean("is_owner", false)
        val canManage = dataObj.optBoolean("can_manage", isOwner)
        val isLegacyUnowned = dataObj.optBoolean("is_legacy_unowned", false)
        val arr = dataObj.optJSONArray("requests") ?: return unavailable
        val requests = buildList {
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: return unavailable
                if (d.optCleanString("post_id") != postId || d.optCleanString("id").isBlank()) return unavailable
                if (d.optCleanString("status") !in setOf("PENDING", "APPROVED", "REJECTED", "BLOCKED")) return unavailable
                add(
                    parseMomentsContactRequestDto(
                        d = d,
                        fallbackPostId = postId,
                        fallbackSenderName = "河工大同学",
                        fallbackStatus = "PENDING"
                    )
                )
            }
        }
        return MomentsContactRequestsListResult(
            isOwner = isOwner,
            canManage = canManage && (isOwner || isLegacyUnowned),
            isLegacyUnowned = isLegacyUnowned,
            requests = requests,
            loaded = true
        )
    }

    fun fetchMomentsContactRequestsFromCloud(
        postId: String,
        bearerToken: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): List<MomentsContactRequestDto> =
        fetchMomentsContactRequestsResultFromCloud(postId, bearerToken, cloudBaseUrl).requests

    fun handleMomentsContactRequestActionOnCloud(
        postId: String,
        requestId: String,
        action: String,
        replyMessage: String? = null,
        reason: String? = null,
        clientMessageId: String? = null,
        bearerToken: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        httpTransport: ((String, String, String?, String?, Map<String, String>) -> String)? = null
    ): MomentsContactRequestDto? = runCatching {
        if (bearerToken.isBlank()) return null
        val transport = httpTransport ?: ::httpJsonRequest
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val bodyObj = JSONObject().put("action", action)
        if (!replyMessage.isNullOrBlank()) bodyObj.put("reply_message", replyMessage.trim())
        if (!reason.isNullOrBlank()) bodyObj.put("reason", reason.trim())
        // 客户端幂等键：REPLY 等用户主动发送动作去重；旧服务端忽略未知字段保持兼容
        if (!clientMessageId.isNullOrBlank()) bodyObj.put("client_message_id", clientMessageId.trim().take(80))
        val raw = transport(
            "POST",
            "$cleanBase/api/v1/moments/posts/${Uri.encode(postId)}/contact-requests/${Uri.encode(requestId)}/action",
            bodyObj.toString(),
            bearerToken,
            emptyMap()
        )
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) return null
        val d = root.optJSONObject("data") ?: return null
        parseMomentsContactRequestDto(
            d = d,
            fallbackPostId = postId,
            fallbackSenderName = "河工大同学",
            fallbackStatus = action,
            fallbackId = requestId
        ).takeIf { d.optCleanString("post_id") == postId && d.optCleanString("id") == requestId }
    }.getOrNull()

    fun publishMomentsBookToCloud(
        book: MomentsTextbookListing,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        bearerToken: String? = null
    ): MomentsTextbookListing? = runCatching {
        if (bearerToken.isNullOrBlank()) return null
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val body = JSONObject()
            .put("id", book.id)
            .put("title", book.title)
            .put("isbn", book.isbn)
            .put("author_publisher", book.authorPublisher)
            .put("course_name", book.courseName)
            .put("major_track", book.majorTrack.name)
            .put("campus", book.campus)
            .put("condition_label", book.conditionLabel)
            .put("price_yuan", book.priceYuan)
            .put("original_price_yuan", book.originalPriceYuan)
            .put("delivery_mode", book.deliveryMode)
            .put("contact", book.contact)
            .put("seller_name", book.sellerName)
            .toString()
        val raw = httpJsonRequest(
            method = "POST",
            url = "$cleanBase/api/v1/moments/books",
            bodyJson = body,
            bearerToken = bearerToken
        )
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) return null
        parseMomentsBookJson(root.optJSONObject("data") ?: return null)
    }.getOrNull()

    fun mutateMomentsBookOnCloud(
        bookId: String,
        action: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        bearerToken: String? = null
    ): Boolean = runCatching {
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val raw = httpJsonRequest(
            method = "POST",
            url = "$cleanBase/api/v1/moments/books/${Uri.encode(bookId)}/action",
            bodyJson = JSONObject().put("action", action).toString(),
            bearerToken = bearerToken?.takeIf { it.isNotBlank() }
        )
        JSONObject(raw).optBoolean("ok", false)
    }.getOrDefault(false)

    fun upsertAntiLostTagOnCloud(
        tag: AntiLostTagItem,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL,
        bearerToken: String? = null
    ): AntiLostTagItem? = runCatching {
        if (bearerToken.isNullOrBlank()) return null
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val body = JSONObject()
            .put("tag_code", tag.tagCode)
            .put("item_name", tag.itemName)
            .put("category", tag.category)
            .put("campus", tag.campus)
            .put("owner_name", tag.ownerName)
            .put("owner_contact", tag.ownerContact)
            .put("return_note", tag.returnNote)
            .put("status", tag.status)
            .toString()
        val raw = httpJsonRequest(
            method = "POST",
            url = "$cleanBase/api/v1/moments/anti-lost-tags",
            bodyJson = body,
            bearerToken = bearerToken
        )
        val root = JSONObject(raw)
        if (!root.optBoolean("ok", false)) return null
        parseAntiLostTagJson(root.optJSONObject("data") ?: return null)
    }.getOrNull()

    fun reportAntiLostTagFoundOnCloud(
        tagCode: String,
        finderName: String,
        foundLocation: String,
        finderContact: String,
        message: String,
        cloudBaseUrl: String = DEFAULT_CLOUD_BASE_URL
    ): Boolean = runCatching {
        val cleanBase = cloudBaseUrl.trimEnd('/')
        val body = JSONObject()
            .put("finder_name", finderName)
            .put("found_location", foundLocation)
            .put("finder_contact", finderContact)
            .put("message", message)
            .toString()
        val raw = httpJsonRequest(
            method = "POST",
            url = "$cleanBase/api/v1/moments/anti-lost-tags/${Uri.encode(tagCode.trim().uppercase())}/report-found",
            bodyJson = body,
            bearerToken = null
        )
        val root = JSONObject(raw)
        root.optBoolean("ok", false)
    }.getOrDefault(false)

    fun parseMomentsSnapshotJsonString(rawJson: String?): CampusMomentsSnapshot? {
        if (rawJson.isNullOrBlank()) return null
        return runCatching { parseMomentsSnapshotJson(JSONObject(rawJson)) }.getOrNull()
    }

    internal fun isLegacyPrivateMomentsCommentContent(rawContent: String): Boolean =
        rawContent.trim().startsWith("【私密联系发起人】")

    /**
     * 在账号退出、切换云端账号或处于未登录游客态读取缓存时，强制脱敏并清除一切与上一登录身份绑定的受限字段：
     * 1. 所有 `contact_visibility == "ON_REQUEST"` 或标记受保护的帖子重新遮罩 `contact = "需发起联系/认领申请后查看"`、`hasProtectedContact = true`；
     * 2. 清除私密前缀留言及身份权限位 (`isOwner = false`, `canManage = false`, `canClaimLegacy = false`, `viewerRole = "GUEST"`)；
     * 3. 清空本机关联的 `myPostIds`，杜绝退出或切到账号 B 后在断网状态下仍可读/可复制账号 A 曾获批的受限联系方式。
     */
    fun sanitizeMomentsSnapshotForViewerReset(snapshot: CampusMomentsSnapshot): CampusMomentsSnapshot {
        val scrubbedPosts = snapshot.posts.map { post ->
            val isProtectedContact =
                post.contactVisibility.equals("ON_REQUEST", ignoreCase = true) || post.hasProtectedContact
            val safeContact = if (isProtectedContact) {
                cn.edu.haut.campus.core.model.MASKED_ON_REQUEST_MOMENTS_CONTACT
            } else {
                post.contact
            }
            val safeComments = post.comments.filterNot { isLegacyPrivateMomentsCommentContent(it.content) }
            val safeMatchedClues = post.matchedClues.map { it.copy(contact = "") }
            post.copy(
                contact = safeContact,
                hasProtectedContact = isProtectedContact,
                comments = safeComments,
                matchedClues = safeMatchedClues,
                isOwner = false,
                canManage = false,
                canClaimLegacy = false,
                viewerRole = "GUEST",
                pendingContactRequestsCount = 0,
                hasMyContactRequest = false,
                myContactRequestStatus = ""
            )
        }
        val scrubbedBooks = snapshot.bookListings.map { book ->
            book.copy(isOwner = false, canManage = false)
        }
        return snapshot.copy(
            posts = scrubbedPosts,
            bookListings = scrubbedBooks,
            antiLostTags = emptyList(),
            myPostIds = emptySet(),
            myBookIds = emptySet(),
            myTagCodes = emptySet()
        )
    }

    fun encodeMomentsSnapshotJsonString(snapshot: CampusMomentsSnapshot): String {
        val root = JSONObject()
        root.put("updated_at", snapshot.updatedAt)
        val postsArr = JSONArray()
        for (p in snapshot.posts) {
            val commentsArr = JSONArray()
            for (c in p.comments) {
                // 清理旧版客户端本地缓存中的「【私密联系发起人】」前缀评论，防止历史私密信息残留于本地公开缓存
                if (isLegacyPrivateMomentsCommentContent(c.content)) continue
                commentsArr.put(
                    JSONObject()
                        .put("id", c.id)
                        .put("author_name", c.authorName)
                        .put("content", c.content)
                        .put("contact_hint", c.contactHint)
                        .put("created_at", c.createdAt)
                )
            }
            postsArr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("type", p.type.wireName)
                    .put("title", p.title)
                    .put("category", p.category)
                    .put("campus", p.campus)
                    .put("location", p.location)
                    .put("description", p.description)
                    .put("contact", p.contact)
                    .put("reward_note", p.rewardNote)
                    .put("status", p.status)
                    .put("author_name", p.authorName)
                    .put("author_student_no_masked", p.authorStudentNoMasked)
                    .put("contact_visibility", p.contactVisibility)
                    .put("has_protected_contact", p.hasProtectedContact)
                    .put("is_owner", p.isOwner)
                    .put("can_manage", p.canManage)
                    .put("is_legacy_unowned", p.isLegacyUnowned)
                    .put("can_claim_legacy", p.canClaimLegacy)
                    .put("viewer_role", p.viewerRole)
                    .put("pending_contact_requests_count", p.pendingContactRequestsCount)
                    .put("has_my_contact_request", p.hasMyContactRequest)
                    .put("my_contact_request_status", p.myContactRequestStatus)
                    .put("likes_count", p.likesCount)
                    .put("favorites_count", p.favoritesCount)
                    .put("comments", commentsArr)
                    .put("created_at", p.createdAt)
                    .put("updated_at", p.updatedAt)
            )
        }
        root.put("posts", postsArr)

        val booksArr = JSONArray()
        for (b in snapshot.bookListings) {
            booksArr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("title", b.title)
                    .put("isbn", b.isbn)
                    .put("author_publisher", b.authorPublisher)
                    .put("course_name", b.courseName)
                    .put("major_track", b.majorTrack.name)
                    .put("campus", b.campus)
                    .put("condition_label", b.conditionLabel)
                    .put("price_yuan", b.priceYuan)
                    .put("original_price_yuan", b.originalPriceYuan)
                    .put("delivery_mode", b.deliveryMode)
                    .put("contact", b.contact)
                    .put("seller_name", b.sellerName)
                    .put("status", b.status)
                    .put("likes_count", b.likesCount)
                    .put("is_owner", b.isOwner)
                    .put("can_manage", b.canManage)
                    .put("created_at", b.createdAt)
            )
        }
        root.put("book_listings", booksArr)

        val tagsArr = JSONArray()
        for (t in snapshot.antiLostTags) {
            val repArr = JSONArray()
            for (r in t.reports) {
                repArr.put(
                    JSONObject()
                        .put("id", r.id)
                        .put("finder_name", r.finderName)
                        .put("found_location", r.foundLocation)
                        .put("finder_contact", r.finderContact)
                        .put("message", r.message)
                        .put("created_at", r.createdAt)
                )
            }
            tagsArr.put(
                JSONObject()
                    .put("id", t.id)
                    .put("tag_code", t.tagCode)
                    .put("item_name", t.itemName)
                    .put("category", t.category)
                    .put("campus", t.campus)
                    .put("owner_name", t.ownerName)
                    .put("owner_contact", t.ownerContact)
                    .put("return_note", t.returnNote)
                    .put("status", t.status)
                    .put("is_owner", t.isOwner)
                    .put("can_manage", t.canManage)
                    .put("reports", repArr)
                    .put("created_at", t.createdAt)
                    .put("updated_at", t.updatedAt)
            )
        }
        root.put("anti_lost_tags", tagsArr)

        val isbnArr = JSONArray()
        for (entry in snapshot.isbnCatalog) {
            isbnArr.put(
                JSONObject()
                    .put("isbn", entry.isbn)
                    .put("title", entry.title)
                    .put("author_publisher", entry.authorPublisher)
                    .put("course_name", entry.courseName)
                    .put("major_track", entry.majorTrack.name)
                    .put("original_price_yuan", entry.originalPriceYuan)
            )
        }
        root.put("isbn_catalog", isbnArr)
        return root.toString()
    }

    internal fun parseMomentsPostJson(obj: JSONObject): MomentsPostItem? {
        val id = obj.optCleanString("id")
        val title = obj.optCleanString("title")
        if (id.isEmpty() || title.isEmpty()) return null
        val isOwner = obj.optBoolean("is_owner", false)
        val canManage = obj.optBoolean("can_manage", isOwner)
        val isLegacyUnowned = if (obj.has("is_legacy_unowned")) {
            obj.optBoolean("is_legacy_unowned", false)
        } else {
            obj.optCleanString("owner_cloud_user_id").isEmpty()
        }
        val canClaimLegacy = obj.optBoolean("can_claim_legacy", false)
        val viewerRole = obj.optCleanString(
            "viewer_role",
            when {
                isOwner -> "OWNER"
                canManage -> "ADMIN"
                else -> "GUEST"
            }
        )
        val commentsArr = obj.optJSONArray("comments")
        val comments = buildList {
            if (commentsArr != null) {
                for (i in 0 until commentsArr.length()) {
                    val c = commentsArr.optJSONObject(i) ?: continue
                    val content = c.optCleanString("content")
                    if (content.isEmpty()) continue
                    val isPrivateComment =
                        c.optBoolean("is_private_to_initiator", false) ||
                            isLegacyPrivateMomentsCommentContent(content)
                    // 过滤旧客户端本地缓存或未登录投影中的历史「【私密联系发起人】」前缀评论，杜绝作为普通公开留言展示
                    if (isPrivateComment) continue
                    add(
                        MomentsPostComment(
                            id = c.optCleanString("id", "mc_$i"),
                            authorName = c.optCleanString("author_name", "热心同学"),
                            content = content,
                            contactHint = c.optCleanString("contact_hint"),
                            createdAt = c.optCleanString("created_at").substringBefore("T").ifBlank { "刚刚" }
                        )
                    )
                }
            }
        }
        val cluesArr = obj.optJSONArray("matched_clues")
        val matchedClues = buildList {
            if (cluesArr != null) {
                for (i in 0 until cluesArr.length()) {
                    val cl = cluesArr.optJSONObject(i) ?: continue
                    val cid = cl.optCleanString("id")
                    val cTitle = cl.optCleanString("title")
                    if (cid.isEmpty() || cTitle.isEmpty()) continue
                    add(
                        MomentsMatchedClue(
                            id = cid,
                            type = MomentsPostType.fromWireName(cl.optCleanString("type")),
                            title = cTitle,
                            location = cl.optCleanString("location", "校内"),
                            contact = cl.optCleanString("contact"),
                            matchScore = cl.optInt("match_score", 60)
                        )
                    )
                }
            }
        }
        return MomentsPostItem(
            id = id,
            type = MomentsPostType.fromWireName(obj.optCleanString("type")),
            title = title,
            category = obj.optCleanString("category", "其他物品"),
            campus = obj.optCleanString("campus", "莲花街校区"),
            location = obj.optCleanString("location", "校内"),
            description = obj.optCleanString("description"),
            contact = obj.optCleanString("contact"),
            rewardNote = obj.optCleanString("reward_note"),
            status = obj.optCleanString("status", "OPEN"),
            authorName = obj.optCleanString("author_name", "河工大同学"),
            authorStudentNoMasked = obj.optCleanString("author_student_no_masked"),
            likesCount = obj.optInt("likes_count", 0).coerceAtLeast(0),
            favoritesCount = obj.optInt("favorites_count", 0).coerceAtLeast(0),
            comments = comments,
            matchedClues = matchedClues,
            createdAt = obj.optCleanString("created_at").substringBefore("T").ifBlank { "今天" },
            updatedAt = obj.optCleanString("updated_at"),
            contactVisibility = obj.optCleanString("contact_visibility", "PUBLIC"),
            hasProtectedContact = obj.optBoolean(
                "has_protected_contact",
                obj.optCleanString("contact") == cn.edu.haut.campus.core.model.MASKED_ON_REQUEST_MOMENTS_CONTACT
            ),
            isOwner = isOwner,
            canManage = canManage,
            isLegacyUnowned = isLegacyUnowned,
            canClaimLegacy = canClaimLegacy,
            viewerRole = viewerRole,
            pendingContactRequestsCount = obj.optInt("pending_contact_requests_count", 0).coerceAtLeast(0),
            hasMyContactRequest = obj.optBoolean("has_my_contact_request", false),
            myContactRequestStatus = obj.optCleanString("my_contact_request_status")
        )
    }

    private fun parseMomentsBookJson(obj: JSONObject): MomentsTextbookListing? {
        val id = obj.optCleanString("id")
        val title = obj.optCleanString("title")
        if (id.isEmpty() || title.isEmpty()) return null
        val isOwner = obj.optBoolean("is_owner", false)
        val canManage = obj.optBoolean("can_manage", isOwner)
        return MomentsTextbookListing(
            id = id,
            title = title,
            isbn = obj.optCleanString("isbn"),
            authorPublisher = obj.optCleanString("author_publisher", "高校教材"),
            courseName = obj.optCleanString("course_name"),
            majorTrack = CampusMajorTrack.fromWireName(obj.optCleanString("major_track")),
            campus = obj.optCleanString("campus", "莲花街校区"),
            conditionLabel = obj.optCleanString("condition_label", "九成新"),
            priceYuan = obj.optInt("price_yuan", 15).coerceAtLeast(0),
            originalPriceYuan = obj.optInt("original_price_yuan", 55).coerceAtLeast(0),
            deliveryMode = obj.optCleanString("delivery_mode", "莲花街自提"),
            contact = obj.optCleanString("contact"),
            sellerName = obj.optCleanString("seller_name", "河工大同学"),
            status = obj.optCleanString("status", "AVAILABLE"),
            likesCount = obj.optInt("likes_count", 0).coerceAtLeast(0),
            createdAt = obj.optCleanString("created_at").substringBefore("T").ifBlank { "今天" },
            isOwner = isOwner,
            canManage = canManage
        )
    }

    private fun parseAntiLostTagJson(obj: JSONObject): AntiLostTagItem? {
        val tagCode = obj.optCleanString("tag_code").uppercase()
        val itemName = obj.optCleanString("item_name")
        if (tagCode.isEmpty() || itemName.isEmpty()) return null
        // Missing is_owner / can_manage fields MUST fail closed to false — never grant implicit owner rights!
        val isOwner = obj.optBoolean("is_owner", false)
        val canManage = obj.optBoolean("can_manage", false)
        val repArr = obj.optJSONArray("reports")
        val reports = buildList {
            if (repArr != null) {
                for (i in 0 until repArr.length()) {
                    val r = repArr.optJSONObject(i) ?: continue
                    val loc = r.optCleanString("found_location")
                    if (loc.isEmpty()) continue
                    add(
                        AntiLostTagReport(
                            id = r.optCleanString("id", "rep_$i"),
                            finderName = r.optCleanString("finder_name", "热心同学"),
                            foundLocation = loc,
                            finderContact = r.optCleanString("finder_contact"),
                            message = r.optCleanString("message"),
                            createdAt = r.optCleanString("created_at").substringBefore("T").ifBlank { "刚刚" }
                        )
                    )
                }
            }
        }
        return AntiLostTagItem(
            id = obj.optCleanString("id", "tag_$tagCode"),
            tagCode = tagCode,
            itemName = itemName,
            category = obj.optCleanString("category", "水杯雨伞"),
            campus = obj.optCleanString("campus", "莲花街校区"),
            ownerName = obj.optCleanString("owner_name", "河工大同学"),
            ownerContact = obj.optCleanString("owner_contact"),
            returnNote = obj.optCleanString("return_note", "拾到请联系失主或放至就近服务台"),
            status = obj.optCleanString("status", "NORMAL"),
            reports = reports,
            createdAt = obj.optCleanString("created_at").substringBefore("T").ifBlank { "今天" },
            updatedAt = obj.optCleanString("updated_at"),
            isOwner = isOwner,
            canManage = canManage
        )
    }

    private fun parseMomentsSnapshotJson(data: JSONObject): CampusMomentsSnapshot? {
        return runCatching {
            val postsArr = data.optJSONArray("posts")
            val parsedPosts = buildList {
                if (postsArr != null) {
                    for (i in 0 until postsArr.length()) {
                        val pObj = postsArr.optJSONObject(i) ?: continue
                        parseMomentsPostJson(pObj)?.let { add(it) }
                    }
                }
            }
            val booksArr = data.optJSONArray("book_listings")
            val parsedBooks = buildList {
                if (booksArr != null) {
                    for (i in 0 until booksArr.length()) {
                        val bObj = booksArr.optJSONObject(i) ?: continue
                        parseMomentsBookJson(bObj)?.let { add(it) }
                    }
                }
            }
            val tagsArr = data.optJSONArray("anti_lost_tags")
            val parsedTags = buildList {
                if (tagsArr != null) {
                    for (i in 0 until tagsArr.length()) {
                        val tObj = tagsArr.optJSONObject(i) ?: continue
                        parseAntiLostTagJson(tObj)?.let { add(it) }
                    }
                }
            }
            val isbnArr = data.optJSONArray("isbn_catalog")
            val parsedIsbn = buildList {
                if (isbnArr != null) {
                    for (i in 0 until isbnArr.length()) {
                        val c = isbnArr.optJSONObject(i) ?: continue
                        val isbn = c.optCleanString("isbn")
                        val title = c.optCleanString("title")
                        if (isbn.isNotEmpty() && title.isNotEmpty()) {
                            add(
                                MomentsIsbnCatalogEntry(
                                    isbn = isbn,
                                    title = title,
                                    authorPublisher = c.optCleanString("author_publisher", "高等教育出版社"),
                                    courseName = c.optCleanString("course_name"),
                                    majorTrack = CampusMajorTrack.fromWireName(c.optCleanString("major_track")),
                                    originalPriceYuan = c.optInt("original_price_yuan", 50)
                                )
                            )
                        }
                    }
                }
            }
            CampusMomentsSnapshot(
                updatedAt = data.optCleanString("updated_at"),
                posts = parsedPosts,
                bookListings = parsedBooks.ifEmpty { PresetCampusMomentsCatalog.defaultBookListings },
                antiLostTags = parsedTags.ifEmpty { PresetCampusMomentsCatalog.defaultAntiLostTags },
                isbnCatalog = parsedIsbn.ifEmpty { PresetCampusMomentsCatalog.defaultIsbnCatalog }
            )
        }.getOrNull()
    }
}
