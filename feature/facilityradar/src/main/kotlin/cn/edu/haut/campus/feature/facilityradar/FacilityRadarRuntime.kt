package cn.edu.haut.campus.feature.facilityradar

import android.content.Context
import cn.edu.haut.campus.core.community.CommunityCacheIdentity
import cn.edu.haut.campus.core.community.CommunityClientFactory
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.CloudIdentityRepository
import cn.edu.haut.campus.core.database.automationScope
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityRecoveryJournal
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import java.time.Clock
import kotlinx.coroutines.flow.first

/** feature 侧窄身份 port：UI/Repository 只能按快照取一次请求令牌，不能接触 vault 或 refresh token。 */
internal interface FacilityRadarCloudIdentityPort {
    suspend fun snapshot(): CampusRepository.CloudIdentitySessionSnapshot?
    suspend fun resolveAccessToken(snapshot: CampusRepository.CloudIdentitySessionSnapshot): String
}

internal class CloudIdentityFacilityRadarPort(
    private val repository: CloudIdentityRepository,
) : FacilityRadarCloudIdentityPort {
    override suspend fun snapshot(): CampusRepository.CloudIdentitySessionSnapshot? =
        repository.snapshotCloudIdentitySession()

    override suspend fun resolveAccessToken(snapshot: CampusRepository.CloudIdentitySessionSnapshot): String =
        repository.resolveCommunityAccessToken(snapshot)
}

/**
 * W4-10 组合根。每次组合会话重新装配；access token 只存在于 CommunityClient 单次请求闭包内。
 * 目录按当前档案合并内置图谱和已安装且验签通过的设施包。
 */
internal suspend fun createCommunityFacilityRadarRepository(
    context: Context,
    activeSession: ActiveSession,
    identityPort: FacilityRadarCloudIdentityPort = CloudIdentityFacilityRadarPort(activeSession.repository.cloudIdentityRepository),
    clock: Clock = Clock.systemUTC(),
): CommunityFacilityRadarRepository {
    val repository = activeSession.repository
    val scope = repository.automationScope
    val initialIdentity = identityPort.snapshot()
    val baseUrl = initialIdentity?.apiBaseUrl ?: NetworkProxyConfig.normalizeCloudApiBaseUrl(
        repository.campusServicesRepository.preferencesFlow.first().networkProxyConfig.customCloudApiBaseUrl,
    )
    val sessionSnapshotProvider: suspend () -> CommunitySessionSnapshot = {
        val identity = identityPort.snapshot()
        if (identity == null || identity != initialIdentity || identity.profileId != activeSession.profileId) {
            CommunitySessionSnapshot(accessToken = null, cacheIdentity = null)
        } else {
            val token = identityPort.resolveAccessToken(identity)
            CommunitySessionSnapshot(
                accessToken = token.takeIf { it.isNotBlank() },
                cacheIdentity = CommunityCacheIdentity(
                    cloudUserId = identity.cloudUserId,
                    identityGeneration = identity.generation,
                ),
            )
        }
    }
    val assembly = CommunityClientFactory.createFileBacked(
        filesDir = context.filesDir,
        baseUrl = baseUrl,
        scope = scope,
        sessionSnapshotProvider = sessionSnapshotProvider,
        featureGate = CommunityFeatureGate.ENABLED,
        clock = clock,
    )
    val owner = AccountBackgroundScope.from(activeSession)
    val sessions = AccountSessionCoordinator.getInstance(context)
    val reminders = FacilityTimerReminders.get(context)
    val source = FacilityCatalogSource(context, activeSession, sessions)
    return CommunityFacilityRadarRepository(
        client = assembly.client,
        catalog = emptyList(),
        loadCatalog = source::load,
        loadIndoor = source::indoor,
        recoveryJournal = initialIdentity?.let {
            FacilityRecoveryJournal(context.filesDir, scope, Digests.sha256Hex(it.apiBaseUrl, it.cloudUserId, it.ssoSubject))
        },
        identityCurrent = { sessions.currentSnapshot() === activeSession && identityPort.snapshot() == initialIdentity },
        localStores = FacilityLocalStores.fileBacked(context.filesDir, activeSession.profileId),
        scope = scope,
        zone = repository.timeZone,
        timerSync = { edit ->
            sessions.withActiveSession(owner.profileId, owner.epoch) { reminders.sync(owner, edit) }
                ?: error("档案已切换，请在当前档案设置计时")
        },
    )
}
