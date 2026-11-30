package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.academic.HautAcademicEndpoints
import cn.edu.haut.campus.core.campusservices.HautLibrarySeatAuthClient
import cn.edu.haut.campus.core.campusservices.LibraryRegionSeatsSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionOutcome
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionType
import cn.edu.haut.campus.core.campusservices.LibrarySeatAuthException
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatRefreshSource
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionExpiredException
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionVault
import cn.edu.haut.campus.core.campusservices.LibrarySeatUserInfo
import cn.edu.haut.campus.core.campusservices.LibraryStudyRegionItem
import cn.edu.haut.campus.core.model.AcademicTermResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * LibrarySeat 拆分期运行时端口。
 * 教务凭据保存仍由兼容外观的 Sync 后续批次所有者提供；本批只保持原有凭据写入与学生切换隔离时序。
 */
internal interface LibrarySeatRuntimePort {
    val activeSessionGeneration: Long?

    fun requireActiveSession()

    suspend fun migrateLegacyAcademicCredentialsIfNeeded()

    suspend fun saveAuthorizedSyncCredentials(
        studentId: String,
        passwordPlain: String,
        xnm: String,
        xqm: String
    ): Result<Unit>?
}

internal interface LibrarySeatReadTransport {
    suspend fun validate(rawToken: String): LibrarySeatUserInfo?
    suspend fun exchange(tgc: String, session: String?): LibrarySeatSessionSnapshot?
    suspend fun login(studentNo: String, password: String): Result<LibrarySeatSessionSnapshot>
    suspend fun overview(rawToken: String): Result<LibrarySeatOverviewSnapshot>
    suspend fun regions(rawToken: String, date: String): Result<List<LibraryStudyRegionItem>>
    suspend fun seats(rawToken: String, regionId: Long, date: String): Result<LibraryRegionSeatsSnapshot>
}

private object OfficialLibrarySeatReadTransport : LibrarySeatReadTransport {
    override suspend fun validate(rawToken: String) = HautLibrarySeatAuthClient.validateTokenOnline(rawToken)
    override suspend fun exchange(tgc: String, session: String?) =
        HautLibrarySeatAuthClient.tryExchangeTokenWithPersistedCookie(tgc, session)
    override suspend fun login(studentNo: String, password: String) =
        HautLibrarySeatAuthClient.loginWithCredentials(studentNo, password)
    override suspend fun overview(rawToken: String) = HautLibrarySeatAuthClient.fetchSeatBookingOverview(rawToken)
    override suspend fun regions(rawToken: String, date: String) =
        HautLibrarySeatAuthClient.fetchLibraryStudyRegions(rawToken, date)
    override suspend fun seats(rawToken: String, regionId: Long, date: String) =
        HautLibrarySeatAuthClient.fetchLibraryRegionSeats(rawToken, regionId, date)
}

/** 图书馆读会话与当前 Profile、学校学号和凭据代次共同绑定。 */
class LibrarySeatRepository internal constructor(
    private val environment: CampusRepositoryEnvironment,
    private val librarySeatSessionVault: LibrarySeatSessionVault,
    private val academicCredentialVault: AcademicCredentialVault,
    private val academicCredentialMutex: Mutex,
    private val runtimePort: LibrarySeatRuntimePort
) {
    private val preferences = environment.preferences
    private val dao = environment.dao
    private val librarySeatAuthMutex = Mutex()

    /** 与学号换绑、擦除和缓存提交共同由教务凭据锁保护。 */
    private var sessionRevision = 0L
    private val confirmedOwner = MutableStateFlow<LibrarySeatSessionOwner?>(null)

    /** 凭据仅是输入。当前进程核对校方实际返回的学号后才发布会话归属。 */
    val confirmedSessionOwners = confirmedOwner.asStateFlow()

    @Volatile
    internal var readTransportForTest: LibrarySeatReadTransport? = null

    private val readTransport: LibrarySeatReadTransport
        get() = readTransportForTest ?: OfficialLibrarySeatReadTransport

    private data class SeatRequest(val owner: LibrarySeatSessionOwner, val revision: Long)

    private val identityChangedMessage = "学校账号已切换，请刷新图书馆记录"
    private val credentialsRequired = LibrarySeatSessionState.CredentialsRequired(
        "尚未保存统一身份认证凭据；绑定后将加密保存在本地数据库中，Cookie 失效时自动后台登录"
    )

    val sessionOwners: Flow<LibrarySeatSessionOwner?> =
        preferences.data.map { currentRequest()?.owner }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private val supportsHautServices: Boolean
        get() = environment.supportsHautServices

    private val schoolId: String
        get() = environment.accountProfile.schoolId

    private fun requireActiveSession() = runtimePort.requireActiveSession()

    private suspend fun migrateLegacyAcademicCredentialsIfNeeded() =
        runtimePort.migrateLegacyAcademicCredentialsIfNeeded()

    private suspend fun saveAuthorizedSyncCredentials(
        studentId: String,
        passwordPlain: String,
        xnm: String,
        xqm: String
    ) = runtimePort.saveAuthorizedSyncCredentials(
        studentId = studentId,
        passwordPlain = passwordPlain,
        xnm = xnm,
        xqm = xqm
    )

    private fun academicCredentialScope(accountId: String) = AcademicCredentialScope(
        schoolId = schoolId,
        accountId = accountId,
        providerId = if (supportsHautServices) "haut-zf-modern" else "offline"
    )

    private fun ownerForCredential(accountId: String, studentNo: String): LibrarySeatSessionOwner? {
        val generation = runtimePort.activeSessionGeneration ?: return null
        val verifiedStudent = studentNo.trim().takeIf(String::isNotEmpty) ?: return null
        if (!supportsHautServices) return null
        return LibrarySeatSessionOwner(environment.accountProfile.id, schoolId, accountId, verifiedStudent, generation)
    }

    private suspend fun <T> withCredential(block: (SeatRequest, AcademicCredentials) -> T): T? =
        academicCredentialMutex.withLock {
            val prefs = preferences.data.first()
            if (prefs[CampusRepositoryPrefKeys.ACADEMIC_REAUTH_REQUIRED] == true) return@withLock null
            val id = prefs[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID] ?: return@withLock null
            val result = academicCredentialVault.read(academicCredentialScope(id))
            if (result !is AcademicCredentialReadResult.Available) return@withLock null
            result.credentials.use { credential ->
                val owner = ownerForCredential(id, credential.studentId) ?: return@withLock null
                block(SeatRequest(owner, sessionRevision), credential)
            }
        }

    private suspend fun currentRequest(): SeatRequest? = withCredential { request, _ -> request }

    private suspend fun isCurrent(request: SeatRequest): Boolean = currentRequest() == request

    private fun readOwnedCache(owner: LibrarySeatSessionOwner): LibrarySeatSessionSnapshot? {
        val saved = librarySeatSessionVault.readSnapshot() ?: return null
        if (saved.owner == owner && saved.userInfo.userNo.trim() == owner.studentNo) return saved
        librarySeatSessionVault.clear()
        return null
    }

    /** 调用方持有教务凭据锁并已核验这笔凭据。 */
    internal fun readCachedSessionForCredentialLocked(accountId: String, studentNo: String): LibrarySeatSessionSnapshot? =
        ownerForCredential(accountId, studentNo)?.let(::readOwnedCache)

    suspend fun readCachedLibrarySeatSession(): LibrarySeatSessionSnapshot? =
        withCredential { request, _ -> readOwnedCache(request.owner) }

    /** 凭据换绑和擦除在持有教务凭据锁时只撤回本 Profile 的图书馆缓存。 */
    internal fun revokeLibrarySeatSessionLocked() {
        sessionRevision++
        confirmedOwner.value = null
        librarySeatSessionVault.clear()
    }

    suspend fun clearLibrarySeatSession() = withContext(Dispatchers.IO) {
        academicCredentialMutex.withLock { revokeLibrarySeatSessionLocked() }
    }

    /** 历史网页回调入口。官方页面在浏览器内使用自己的会话。 */
    @Suppress("UNUSED_PARAMETER")
    suspend fun captureLibrarySeatWebToken(rawToken: String): LibrarySeatSessionSnapshot? = null

    suspend fun ensureLibrarySeatSession(forceRefresh: Boolean = false): LibrarySeatSessionState =
        withContext(Dispatchers.IO) {
            if (runtimePort.activeSessionGeneration == null) return@withContext identityChanged()
            if (!supportsHautServices) {
                return@withContext LibrarySeatSessionState.AuthError("当前学校暂不支持图书馆空间预约服务")
            }
            migrateLegacyAcademicCredentialsIfNeeded()
            val request = currentRequest() ?: return@withContext credentialsRequired
            authenticate(request, forceRefresh)
        }

    private fun identityChanged(): LibrarySeatSessionState.AuthError =
        LibrarySeatSessionState.AuthError(identityChangedMessage)

    private suspend fun cachedForRequest(request: SeatRequest): LibrarySeatSessionSnapshot? =
        withCredential { current, _ -> if (current == request) readOwnedCache(current.owner) else null }

    private suspend fun discardCache(request: SeatRequest) {
        withCredential { current, _ ->
            if (request == current) {
                confirmedOwner.value = null
                librarySeatSessionVault.clear()
            }
        }
    }

    private suspend fun acceptSession(
        request: SeatRequest,
        snapshot: LibrarySeatSessionSnapshot
    ): LibrarySeatSessionState =
        withCredential { current, _ ->
            when {
                current != request -> identityChanged()
                snapshot.userInfo.userNo.trim() != request.owner.studentNo -> {
                    confirmedOwner.value = null
                    librarySeatSessionVault.clear()
                    LibrarySeatSessionState.AuthError("图书馆返回的学号与当前绑定不一致")
                }
                snapshot.rawToken.isBlank() -> {
                    confirmedOwner.value = null
                    LibrarySeatSessionState.AuthError("无法核验图书馆登录状态")
                }
                else -> LibrarySeatSessionState.Authenticated(snapshot.copy(owner = request.owner).also {
                    librarySeatSessionVault.saveSnapshot(it)
                    confirmedOwner.value = request.owner
                })
            }
        } ?: identityChanged()

    private suspend fun authenticate(request: SeatRequest, forceRefresh: Boolean): LibrarySeatSessionState =
        librarySeatAuthMutex.withLock {
            if (!isCurrent(request)) return@withLock identityChanged()
            val transport = readTransport
            var cached = cachedForRequest(request)
            if (!forceRefresh && cached != null) {
                val user = transport.validate(cached.rawToken)
                if (!isCurrent(request)) return@withLock identityChanged()
                if (user != null && user.userNo.trim() == request.owner.studentNo) {
                    return@withLock acceptSession(request, cached.copy(
                        userInfo = user,
                        updatedAtEpochMs = System.currentTimeMillis(),
                        refreshSource = LibrarySeatRefreshSource.CACHED_TOKEN
                    ))
                }
                if (user != null) {
                    discardCache(request)
                    cached = null
                }
            }

            val cookie = cached?.casTgcCookie
            if (!cookie.isNullOrBlank() && isCurrent(request)) {
                val exchanged = transport.exchange(cookie, cached?.casJsessionId)
                if (!isCurrent(request)) return@withLock identityChanged()
                if (exchanged != null) return@withLock acceptSession(request, exchanged)
            }

            val password = withCredential { current, credential ->
                credential.passwordPlain.takeIf { current == request }
            } ?: return@withLock identityChanged()
            val login = transport.login(request.owner.studentNo, password)
            if (!isCurrent(request)) return@withLock identityChanged()
            login.fold(
                onSuccess = { acceptSession(request, it) },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    withCredential { current, _ ->
                        if (current == request) confirmedOwner.value = null
                    }
                    val authError = error as? LibrarySeatAuthException
                    LibrarySeatSessionState.AuthError(
                        message = authError?.message ?: "图书馆登录未完成，请核对当前学校账号",
                        requiresManualVerification = authError?.requiresManualVerification == true
                    )
                }
            )
        }

    /** 保存待验证的凭据并撤回旧缓存。校方学号核验成功后才建立只读会话。 */
    suspend fun saveLibrarySeatCredentialsAndLogin(
        studentId: String,
        passwordPlain: String
    ): LibrarySeatSessionState = withContext(Dispatchers.IO) {
        requireActiveSession()
        val cleanId = studentId.trim()
        if (cleanId.isBlank() || passwordPlain.isBlank()) {
            return@withContext LibrarySeatSessionState.AuthError("请输入学号和统一身份认证密码")
        }
        val prefs = preferences.data.first()
        val currentTerm = dao.getCurrentTerm()
        val defaultPair = currentTerm?.id?.let { HautAcademicEndpoints.fromTermId(it) }
            ?: (AcademicTermResolver.defaultAcademicYearCode() to AcademicTermResolver.defaultSemesterCode())
        try {
            saveAuthorizedSyncCredentials(
                studentId = cleanId,
                passwordPlain = passwordPlain,
                xnm = prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM] ?: defaultPair.first,
                xqm = prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM] ?: defaultPair.second
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: IllegalStateException) {
            return@withContext LibrarySeatSessionState.AuthError("无法保存当前学校账号，请重新确认")
        }
        val request = currentRequest()?.takeIf { it.owner.studentNo == cleanId }
            ?: return@withContext identityChanged()
        authenticate(request, forceRefresh = true)
    }

    /** 从起始请求到读取回执始终使用同一学校身份，过期重试也不可切换身份。 */
    private suspend fun <T> readForCurrentOwner(
        useCached: Boolean,
        missingMessage: String,
        expectedOwner: LibrarySeatSessionOwner? = null,
        query: suspend (LibrarySeatReadTransport, String) -> Result<T>
    ): Result<T> = withContext(Dispatchers.IO) {
        fun failure(message: String) = Result.failure<T>(IllegalStateException(message))
        if (runtimePort.activeSessionGeneration == null) return@withContext failure(identityChangedMessage)
        migrateLegacyAcademicCredentialsIfNeeded()
        val request = currentRequest() ?: return@withContext failure(missingMessage)
        if (expectedOwner != null && request.owner != expectedOwner) return@withContext failure(identityChangedMessage)
        val cached = if (useCached) cachedForRequest(request) else null
        val signedIn = if (cached != null) LibrarySeatSessionState.Authenticated(cached) else authenticate(request, false)
        val token = when (signedIn) {
            is LibrarySeatSessionState.Authenticated -> signedIn.snapshot.rawToken
            is LibrarySeatSessionState.AuthError -> return@withContext failure(signedIn.message)
            else -> return@withContext failure(missingMessage)
        }

        if (!isCurrent(request)) return@withContext failure(identityChangedMessage)
        val result = query(readTransport, token)
        if (!isCurrent(request)) return@withContext failure(identityChangedMessage)
        if (result.exceptionOrNull() !is LibrarySeatSessionExpiredException) return@withContext result

        val refreshed = authenticate(request, true)
        if (refreshed !is LibrarySeatSessionState.Authenticated || !isCurrent(request)) {
            return@withContext failure((refreshed as? LibrarySeatSessionState.AuthError)?.message ?: identityChangedMessage)
        }
        val retry = query(readTransport, refreshed.snapshot.rawToken)
        if (isCurrent(request)) retry else failure(identityChangedMessage)
    }

    suspend fun fetchLibrarySeatOverview(expectedOwner: LibrarySeatSessionOwner? = null): Result<LibrarySeatOverviewSnapshot> =
        readForCurrentOwner(false, credentialsRequired.message, expectedOwner, LibrarySeatReadTransport::overview)

    /** 原生座位管理入口只引导用户前往学校官方页面。 */
    @Suppress("UNUSED_PARAMETER")
    suspend fun executeLibrarySeatAction(
        action: LibrarySeatActionType,
        bookingId: Long? = null
    ): Result<LibrarySeatActionOutcome> =
        Result.failure(IllegalStateException(HautLibrarySeatAuthClient.OFFICIAL_MANUAL_ACTION_MESSAGE))

    private val librarySeatPlanningCatalog by lazy {
        LibrarySeatPlanningCatalog(preferences, ::fetchLibraryStudyRegions, ::fetchLibraryRegionSeats)
    }

    suspend fun loadLibraryPlanningRegions(date: String, refresh: Boolean = false): Result<List<LibraryStudyRegionItem>> =
        librarySeatPlanningCatalog.loadRegions(date, refresh)

    suspend fun loadLibraryPlanningSeats(region: LibraryStudyRegionItem, date: String, refresh: Boolean = false): Result<LibraryRegionSeatsSnapshot> =
        librarySeatPlanningCatalog.loadSeats(region, date, refresh)

    suspend fun fetchLibraryStudyRegions(bookingDate: String): Result<List<LibraryStudyRegionItem>> =
        readForCurrentOwner(true, "请先登录图书馆账号") { transport, token ->
            transport.regions(token, bookingDate)
        }

    suspend fun fetchLibraryRegionSeats(regionId: Long, bookingDate: String): Result<LibraryRegionSeatsSnapshot> =
        readForCurrentOwner(true, "请先登录图书馆账号") { transport, token ->
            transport.seats(token, regionId, bookingDate)
        }
}
