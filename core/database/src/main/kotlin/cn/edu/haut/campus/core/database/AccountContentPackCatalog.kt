package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.readCampusCloudBytes
import cn.edu.haut.campus.core.model.json.Json
import java.util.Base64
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

    override suspend fun token(snapshot: CampusRepository.CloudIdentitySessionSnapshot): String {
        val bearer = identity.resolveCommunityAccessToken(snapshot)
        if (bearer.isNotBlank() && !contentPackBearerMatches(bearer, snapshot)) sessionChanged()
        return bearer
    }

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

/** 这里只检测缓存令牌和本地绑定错位。令牌签名、有效期及撤权仍由 Cloud 判定。 */
internal fun contentPackBearerMatches(
    bearer: String,
    expected: CampusRepository.CloudIdentitySessionSnapshot
): Boolean {
    if (bearer.length !in 1..16_384 || expected.cloudUserId.isBlank() || expected.ssoSubject.isBlank()) return false
    val parts = bearer.split('.', limit = 4)
    if (parts.size != 3 || parts.any { it.isBlank() }) return false
    val claims = try {
        val body = Base64.getUrlDecoder().decode(parts[1])
        Json.parse(body.decodeToString(throwOnInvalidSequence = true), 16_384)
    } catch (_: IllegalArgumentException) {
        return false
    } catch (_: java.nio.charset.CharacterCodingException) {
        return false
    }
    return claims.str("sub") == expected.cloudUserId && claims.str("sso_sub") == expected.ssoSubject
}
