package cn.edu.haut.campus.core.vault.sync

import android.content.Context
import androidx.annotation.VisibleForTesting
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.CloudIdentityE2eeAccessTokenProviderRegistry

/** 生产装配工厂。token 只在 HttpE2eeSyncApi 当前请求中使用；base URL 沿 repository 已验证身份快照。 */
object E2eeSyncClientFactory {
    fun create(
        context: Context,
        repository: CampusRepository,
        transport: E2eeSyncHttpTransport? = null
    ): E2eeSyncClient? {
        val backupStore = E2eeSyncBackupStoreRegistry.forProfile(repository.profileId) ?: return null
        val appContext = context.applicationContext
        val cloudTokenDelegate = CloudIdentityE2eeAccessTokenProviderRegistry.forProfile(repository.profileId) ?: return null
        val tokenProvider = E2eeSyncAccessTokenProvider { forceRefresh, failedAccessToken ->
            cloudTokenDelegate.resolve(forceRefresh, failedAccessToken)
        }
        val httpTransport = transport ?: HttpsE2eeSyncHttpTransport()
        return E2eeSyncClient(
            stateStore = FileE2eeSyncStateStore(appContext, repository.profileId),
            keyStore = AndroidE2eeSyncKeyStore(appContext, repository.profileId),
            backupStore = backupStore,
            cloudUserIdProvider = { repository.cloudIdentityRepository.snapshotCloudIdentitySession()?.cloudUserId },
            apiFactory = { deviceProvider ->
                val baseUrl = repository.cloudIdentityRepository.snapshotCloudIdentitySession()?.apiBaseUrl
                    ?: CampusCloudOidcHelper.DEFAULT_CLOUD_BASE_URL
                HttpE2eeSyncApi(
                    cloudBaseUrl = baseUrl,
                    tokenProvider = tokenProvider,
                    syncDeviceIdProvider = deviceProvider,
                    transport = httpTransport
                )
            }
        )
    }

    /** 仅用于跨模块确定性单测注入自定义传输与内存 store，不触盘且不含真实备份行。 */
    @VisibleForTesting(otherwise = VisibleForTesting.NONE)
    fun createForTesting(
        cloudBaseUrl: String,
        cloudUserIdProvider: suspend () -> String?,
        tokenProvider: E2eeSyncAccessTokenProvider,
        transport: E2eeSyncHttpTransport,
        stateStore: E2eeSyncStateStore = InMemoryE2eeSyncStateStore(),
        keyStore: E2eeSyncKeyStore = InMemoryE2eeSyncKeyStore()
    ): E2eeSyncClient = E2eeSyncClient(
        stateStore = stateStore,
        keyStore = keyStore,
        backupStore = object : SyncBackupStore {
            override val schemaVersion: Int = 13
            override suspend fun captureRows(): List<SyncBackupRowSnapshot> = emptyList()
            override suspend fun readRow(table: String, rowKey: String): SyncBackupRowSnapshot? = null
            override suspend fun applyUpserts(rows: List<SyncBackupRowSnapshot>) = Unit
            override suspend fun applyDeletes(deletes: List<Pair<String, String>>) = Unit
        },
        apiFactory = { deviceProvider ->
            HttpE2eeSyncApi(
                cloudBaseUrl = cloudBaseUrl,
                tokenProvider = tokenProvider,
                syncDeviceIdProvider = deviceProvider,
                transport = transport
            )
        },
        cloudUserIdProvider = cloudUserIdProvider
    )
}
