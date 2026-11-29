package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.readCampusCloudBytes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogException
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogResponse
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogTransport
import java.time.Clock

val CampusRepository.contentPackIdentityEpoch: Flow<Long>
    get() = repositoryEnvironment.preferences.data.map {
        it[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L
    }

/** 仅组合根提供受信任发行者。未配置公钥时能阅读目录，安装与离线验签关闭。 */
suspend fun AccountSessionCoordinator.createContentPackCatalog(
    active: ActiveSession,
    trustedPublishers: DataPackTrustRoot?
): ContentPackCatalogRepository {
    val repository = active.repository
    val scope = repository.currentAccountScope
    check(scope.profileId.value == active.profileId && scope.schoolId == active.school.id)
    val access = AccountContentPackSession(this, active, repository.cloudIdentityRepository)
    return ContentPackCatalogRepository(
        database = repository.currentAccountDatabase,
        scope = scope,
        sessions = access,
        boundIdentity = access.snapshot(),
        trustRoot = trustedPublishers,
        transportFor = { identity, accessToken ->
            DataPackCatalogTransport { request ->
                val response = readCampusCloudBytes(
                    identity.apiBaseUrl, request.pathAndQuery, accessToken, request.accept, request.maxBytes
                )
                DataPackCatalogResponse(response.status, response.headers, response.bytes)
            }
        },
        clock = Clock.system(repository.timeZone)
    )
}

private class AccountContentPackSession(
    private val coordinator: AccountSessionCoordinator,
    private val active: ActiveSession,
    private val identity: CloudIdentityRepository
) : ContentPackSessionAccess {
    override suspend fun snapshot(): CampusRepository.CloudIdentitySessionSnapshot? =
        coordinator.withActiveSession(active.profileId, active.generation) {
            if (it !== active) sessionChanged()
            Result.success(identity.snapshotCloudIdentitySession())
        }?.getOrThrow() ?: if (coordinator.currentSnapshot() === active) null else sessionChanged()

    override suspend fun token(snapshot: CampusRepository.CloudIdentitySessionSnapshot): String =
        identity.resolveCommunityAccessToken(snapshot)

    override suspend fun <T> withCurrent(
        snapshot: CampusRepository.CloudIdentitySessionSnapshot,
        block: suspend () -> T
    ): T {
        val result = coordinator.withActiveSession(active.profileId, active.generation) {
            if (it !== active) sessionChanged()
            identity.withCloudIdentityCommit(snapshot) { Result.success(block()) }
        } ?: sessionChanged()
        return result.getOrThrow()
    }

    private fun sessionChanged(): Nothing = throw CatalogException(CatalogFailure.SESSION_CHANGED)
}
