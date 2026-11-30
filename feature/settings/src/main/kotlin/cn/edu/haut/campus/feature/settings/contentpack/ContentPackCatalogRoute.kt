package cn.edu.haut.campus.feature.settings.contentpack

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.ContentPackCatalogRepository
import cn.edu.haut.campus.core.database.ContentPackCatalogSnapshot
import cn.edu.haut.campus.core.database.InstalledContentPackContent
import cn.edu.haut.campus.core.database.contentPackIdentityEpoch
import cn.edu.haut.campus.core.database.createContentPackCatalog
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogException
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** 叶子入口随活跃档案与云身份世代重新装配。明文令牌留在仓储的单次请求闭包中。 */
@Composable
fun AccountContentPackCatalogRoute(
    active: ActiveSession,
    sessions: AccountSessionCoordinator,
    trustedPublishers: DataPackTrustRoot?,
    onBack: () -> Unit
) {
    val epochs = remember(active.repository) { active.repository.contentPackIdentityEpoch.map<Long, Long?> { it } }
    val epoch by epochs.collectAsStateWithLifecycle(initialValue = null)
    key(active.profileId, active.generation, epoch, trustedPublishers) {
        var repository by remember { mutableStateOf<ContentPackCatalogRepository?>(null) }
        var failure by remember { mutableStateOf<CatalogFailure?>(null) }
        var retry by remember { mutableStateOf(0) }
        LaunchedEffect(retry) {
            if (epoch == null) return@LaunchedEffect
            failure = null
            try {
                repository = sessions.createContentPackCatalog(active, trustedPublishers)
            } catch (error: CancellationException) {
                throw error
            } catch (error: CatalogException) {
                failure = error.failure
            } catch (_: Exception) {
                failure = CatalogFailure.UNAVAILABLE
            }
        }
        val ready = repository
        if (ready != null) {
            ContentPackCatalogRoute(ready, trustedPublishers != null, onBack)
        } else {
            ContentPackCatalogScreen(
                model = null,
                content = null,
                busy = failure == null,
                notice = failure,
                installsEnabled = false,
                onBack = onBack,
                onRefresh = { retry++ },
                onNext = {},
                onInstall = {},
                onOpen = {}
            )
        }
    }
}

@Composable
internal fun ContentPackCatalogRoute(
    repository: ContentPackCatalogRepository,
    installsEnabled: Boolean,
    onBack: () -> Unit
) {
    val coroutine = rememberCoroutineScope()
    var model by remember(repository) { mutableStateOf<ContentPackCatalogSnapshot?>(null) }
    var content by remember(repository) { mutableStateOf<InstalledContentPackContent?>(null) }
    var notice by remember(repository) { mutableStateOf<CatalogFailure?>(null) }
    var busy by remember(repository) { mutableStateOf(false) }

    suspend fun act(operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        notice = null
        try {
            operation()
        } catch (error: CancellationException) {
            throw error
        } catch (error: CatalogException) {
            notice = error.failure
            content = null
            if (error.failure in setOf(
                    CatalogFailure.SESSION_CHANGED, CatalogFailure.ACCESS_DENIED, CatalogFailure.AUTH_REQUIRED
                )
            ) model = null
        } catch (_: Exception) {
            notice = CatalogFailure.UNAVAILABLE
        } finally {
            busy = false
        }
    }

    LaunchedEffect(repository) { act { model = repository.refresh() } }
    ContentPackCatalogScreen(
        model, content, busy, notice, installsEnabled,
        onBack = { if (content == null) onBack() else content = null },
        onRefresh = { coroutine.launch { act { model = repository.refresh() } } },
        onNext = {
            coroutine.launch {
                act {
                    val current = model?.directory ?: return@act
                    val cursor = current.nextCursor ?: return@act
                    val result = repository.refresh(cursor)
                    val next = result.directory
                    model = if (next == null) result else result.copy(
                        directory = next.copy(entries = (current.entries + next.entries).distinctBy { it.packId })
                    )
                }
            }
        },
        onInstall = { entry ->
            coroutine.launch {
                act {
                    try {
                        repository.install(entry.packId, entry.latestVersion)
                    } catch (error: CatalogException) {
                        if (error.failure == CatalogFailure.RETIRED) model = repository.refresh()
                        throw error
                    }
                    model = repository.refresh()
                }
            }
        },
        onOpen = { installed -> coroutine.launch { act { content = repository.readInstalled(installed.packId) } } }
    )
}
