package cn.edu.haut.campus.core.vault.sync

import android.content.Context
import cn.edu.haut.campus.core.database.CampusRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 云端撤销仅尽力执行。本机停工、游标、待写队列、冲突缓存和密钥必须全部清理成功。 */
object E2eeSyncRuntimeRegistration {
    const val WIPE_HOOK_KEY = "e2ee_sync_client_wipe"

    fun register(context: Context, repository: CampusRepository) {
        cn.edu.haut.campus.core.vault.BackupRefreshStore.registerWipe(context, repository)
        val appContext = context.applicationContext
        val profileId = repository.profileId
        repository.profileDataWiper.registerBeforeWipeHook(WIPE_HOOK_KEY) {
            val state = FileE2eeSyncStateStore(appContext, profileId)
            wipeProfile(
                state, AndroidE2eeSyncKeyStore(appContext, profileId),
                stopWork = {
                    val generation = checkNotNull(repository.sessionGeneration) { "同步会话已切换" }
                    E2eeSyncScheduler.cancelForWipe(appContext, profileId, generation)
                },
                withdraw = {
                    val saved = state.load()
                    if (saved.enabled && !saved.cloudUserId.isNullOrBlank() &&
                        saved.cloudUserId == repository.cloudIdentityRepository.snapshotCloudIdentitySession()?.cloudUserId
                    ) {
                        // 不删除云端账号或云端数据。未装配同步客户端时也必须清理本机分区。
                        E2eeSyncClientFactory.create(appContext, repository)?.disableAndWithdraw()
                    }
                }
            )
        }
    }

    internal suspend fun wipeProfile(
        state: FileE2eeSyncStateStore,
        keys: E2eeSyncKeyStore,
        stopWork: suspend () -> Unit,
        withdraw: suspend () -> Unit
    ): Unit = withContext(Dispatchers.IO) {
        stopWork()
        try {
            withTimeoutOrNull(5_000L) { withdraw() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 断网、旧状态损坏或云端不可用均不能阻止本机销毁；不据此声明云端撤销成功。
        }
        currentCoroutineContext().ensureActive()
        // WorkManager 已确认取消仍可能有协程在收尾，必须与所有客户端共享档案锁。
        val mutex = E2eeSyncEngine.mutexFor(state)
        if (!mutex.tryLock()) throw IOException("本机同步任务尚未停止，请重试")
        try {
            state.wipe()
            keys.wipe()
            val root = state.rootDirectory()
            if (root.exists() && (!root.deleteRecursively() || root.exists())) {
                throw IOException("本机同步缓存未能完全清除，请重试")
            }
        } finally {
            mutex.unlock()
        }
    }
}

/** 文件缺失是幂等成功。真实删除失败要传回擦除屏障，不能借递归删除掩盖。 */
internal fun deleteSyncFile(file: File) {
    if (file.exists() && (!file.delete() || file.exists())) {
        throw IOException("本机同步文件清理失败，请重试")
    }
}
