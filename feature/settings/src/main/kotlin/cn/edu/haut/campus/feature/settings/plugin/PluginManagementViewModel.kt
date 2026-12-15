package cn.edu.haut.campus.feature.settings.plugin

import android.content.ContentResolver
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.net.Uri
import android.os.CancellationSignal
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.packages.PackageError
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.v2.ExtensionInstallation
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementPluginUi
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiAction
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiState
import cn.edu.haut.campus.feature.settings.plugin.state.PluginPermissionDiff
import cn.edu.haut.campus.feature.settings.plugin.state.PluginReviewUi
import cn.edu.haut.campus.feature.settings.plugin.state.PublisherDirectoryUi
import cn.edu.haut.campus.feature.settings.state.ProfileSessionScopedViewModel
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resumeWithException

/** 插件管理页状态 holder；生命周期写操作直连 W6-01a 安装器，不新增 CampusRepository facade。 */
class PluginManagementViewModel(
    private val schoolId: String,
    private val installer: ExtensionPluginInstaller,
    profileId: String,
    sessionGeneration: Long?,
    isSessionActive: () -> Boolean,
    private val sessionStates: StateFlow<AccountSessionState>
) : ProfileSessionScopedViewModel(profileId, sessionGeneration, isSessionActive, sessionStates) {
    private val mutableUiState = MutableStateFlow(PluginManagementUiState())
    val uiState: StateFlow<PluginManagementUiState> = mutableUiState.asStateFlow()
    private val refreshGeneration = AtomicLong(0L)
    private sealed interface DocumentResult
    private class Feedback(val message: String) : DocumentResult
    private class PendingReview(
        val session: ActiveSession,
        val coordinator: AccountSessionCoordinator,
        val summary: PluginReviewUi,
        val publisher: Boolean = true,
        val accept: () -> String
    ) : DocumentResult

    private var pending: PendingReview? = null

    init {
        launchSessionCollect(installer.revision) {
            if (!mutableUiState.value.busy) launchSessionJob { refreshSnapshot() }
        }
    }

    fun onAction(action: PluginManagementUiAction) {
        when (action) {
            is PluginManagementUiAction.ImportSignedZip -> importDocument(action.context, action.uri, action.session, false)
            is PluginManagementUiAction.ImportPublisher -> importDocument(action.context, action.uri, action.session, true)
            is PluginManagementUiAction.RequestRevokePublisher -> requestRevoke(action)
            is PluginManagementUiAction.ConfirmReview -> confirmReview(action.review)
            is PluginManagementUiAction.CancelReview -> if (pending?.summary === action.review) {
                pending = null
                mutableUiState.update { it.copy(review = null) }
            }
            is PluginManagementUiAction.RevokePermission -> runLifecycle(action.pluginId, "已撤销权限 " + action.permission) {
                installer.revokePermission(schoolId, action.pluginId, action.permission)
            }
            is PluginManagementUiAction.SetEnabled -> runLifecycle(
                action.pluginId,
                if (action.enabled) "已启用插件" else "已停用插件"
            ) {
                installer.setEnabled(schoolId, action.pluginId, action.enabled)
            }
            is PluginManagementUiAction.ConfirmUpgrade -> runLifecycle(action.pluginId, "已确认升级权限") {
                installer.confirmPendingPermissions(
                    schoolId,
                    action.pluginId,
                    action.reviewedVersion,
                    action.reviewedManifestDigest
                )
            }
            is PluginManagementUiAction.Rollback -> runLifecycle(action.pluginId, "已回滚插件") {
                installer.rollback(schoolId, action.pluginId)
            }
            is PluginManagementUiAction.Uninstall -> runLifecycle(action.pluginId, "已卸载插件并清理数据") {
                installer.uninstall(schoolId, action.pluginId)
            }
            PluginManagementUiAction.ConsumeFeedback -> mutableUiState.update { it.copy(feedback = null) }
        }
    }

    private fun importDocument(context: Context, uri: Uri, session: ActiveSession, publisher: Boolean) {
        val coordinator = AccountSessionCoordinator.getInstance(context)
        if (pending != null || uiState.value.busy || currentPluginSession() !== session || coordinator.currentSnapshot() !== session) return
        runDocumentAction(session, publisher) {
            // 读取提供者不占用切档锁。只在核对同一会话后准备审核或安装内置包。
            val cap = if (publisher) MAX_PUBLISHER_BYTES else MAX_SIGNED_ZIP_BYTES
            val bytes = readLocalDocument(context.contentResolver, uri, cap) {
                if (coordinator.currentSnapshot() !== session) throw CancellationException()
            }
            try {
                coordinator.withActiveSession(session.profileId, session.generation) { current ->
                    currentCoroutineContext().ensureActive()
                    if (current !== session) throw CancellationException()
                    if (publisher) {
                        val review = installer.reviewPublisher(schoolId, bytes)
                        PendingReview(session, coordinator, review.summary()) {
                            installer.approvePublisher(schoolId, review)
                            if (review.candidate.revoked) "已应用目录撤销记录" else "已审核发布者，请另行导入签名插件包"
                        }
                    } else {
                        val review = installer.reviewArchive(bytes, schoolId)
                        val install = {
                            val result = installer.installReviewedArchive(schoolId, review)
                            if (result.installation.pendingVersion == null) "已导入签名插件包" else "插件包已验证，请复核升级权限"
                        }
                        if (review.publisher == null) Feedback(install())
                        else PendingReview(session, coordinator, review.summary(), publisher = false, accept = install)
                    }
                }
            } finally {
                bytes.fill(0)
            }
        }
    }

    private fun requestRevoke(action: PluginManagementUiAction.RequestRevokePublisher) {
        val session = currentPluginSession() ?: return
        val coordinator = AccountSessionCoordinator.getInstance(action.context)
        val publisher = action.publisher
        if (coordinator.currentSnapshot() !== session || pending != null || uiState.value.busy || publisher.revoked ||
            uiState.value.directory?.publishers?.contains(publisher) != true
        ) return
        val review = publisher.revocationSummary()
        pending = PendingReview(session, coordinator, review) {
            installer.revokePublisher(schoolId, publisher)
            "已撤销发布者，相关插件已停用"
        }
        mutableUiState.update { it.copy(review = review, feedback = null) }
    }

    private fun confirmReview(review: PluginReviewUi) {
        val action = pending?.takeIf { it.summary === review && !uiState.value.busy } ?: return
        pending = null
        mutableUiState.update { it.copy(review = null) }
        val session = action.session
        if (currentPluginSession() !== session || action.coordinator.currentSnapshot() !== session) return
        runDocumentAction(session, action.publisher) {
            action.coordinator.withActiveSession(session.profileId, session.generation) { current ->
                currentCoroutineContext().ensureActive()
                if (current !== session) throw CancellationException()
                Feedback(action.accept())
            }
        }
    }

    private fun runDocumentAction(session: ActiveSession, publisher: Boolean, block: suspend () -> DocumentResult?) {
        mutableUiState.update { it.copy(importing = true, feedback = null) }
        launchSessionJob {
            try {
                val result = try {
                    withContext(Dispatchers.IO) { block() }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Feedback(importFailure(error, publisher))
                }
                if (currentPluginSession() === session) {
                    refreshSnapshot()
                    if (currentPluginSession() !== session) return@launchSessionJob
                    pending = result as? PendingReview
                    mutableUiState.update { it.copy(feedback = (result as? Feedback)?.message, review = pending?.summary) }
                }
            } finally {
                mutableUiState.update { it.copy(importing = false) }
            }
        }
    }

    private fun runLifecycle(pluginId: String, successMessage: String, block: () -> Unit) {
        val session = currentPluginSession() ?: return
        if (mutableUiState.value.busy || pending != null) return
        mutableUiState.update { it.copy(busyPluginId = pluginId, feedback = null) }
        launchSessionJob {
            try {
                val feedback = try {
                    withContext(Dispatchers.IO) {
                        if (currentPluginSession() !== session) throw CancellationException()
                        block()
                    }
                    successMessage
                } catch (error: CancellationException) {
                    throw error
                } catch (error: PackageException) {
                    if (error.error == PackageError.PERMISSION_REAUTHORIZATION_REQUIRED) {
                        "待审插件包已变化，请重新核对"
                    } else {
                        "插件操作失败，请重试"
                    }
                } catch (_: Exception) {
                    "插件操作失败，请重试"
                }
                if (currentPluginSession() === session) {
                    refreshSnapshot()
                    mutableUiState.update { it.copy(feedback = feedback) }
                }
            } finally {
                mutableUiState.update { it.copy(busyPluginId = null) }
            }
        }
    }

    private fun currentPluginSession(): ActiveSession? = (sessionStates.value as? AccountSessionState.Ready)
        ?.active
        ?.takeIf { isSessionValidForEmission() && it.repository.schoolId == schoolId }

    private suspend fun refreshSnapshot() {
        val session = currentPluginSession() ?: return
        val generation = refreshGeneration.incrementAndGet()
        val (snapshot, directory) = withContext(Dispatchers.IO) {
            val records = runCatching { installer.publisherSnapshot(schoolId) }.getOrNull()
            loadSnapshot() to PublisherDirectoryUi(
                installer.builtInPublishers.sorted(), installer.directoryConfigured,
                records?.records.orEmpty(), records?.unreadable ?: true
            )
        }
        if (generation == refreshGeneration.get() && currentPluginSession() === session) {
            mutableUiState.update {
                it.copy(
                    matrix = if (snapshot.isEmpty()) SettingsUiMatrix.Empty else SettingsUiMatrix.Content,
                    plugins = snapshot,
                    directory = directory
                )
            }
        }
    }

    private fun loadSnapshot(): List<PluginManagementPluginUi> =
        installer.snapshot()
            .filter { it.schoolId == schoolId }
            .sortedBy { it.pluginId }
            .map(::toUiModel)

    private fun toUiModel(installation: ExtensionInstallation): PluginManagementPluginUi {
        val activeVerified = runCatching {
            installer.verifiedStoredPackage(schoolId, installation.pluginId, installation.activeVersion)
        }.getOrNull()
        val pendingVerified = installation.pendingVersion?.let { pending ->
            runCatching { installer.verifiedStoredPackage(schoolId, installation.pluginId, pending) }.getOrNull()
        }
        val activePermissions = activeVerified?.manifest?.permissions.orEmpty()
        val pendingPermissions = pendingVerified?.manifest?.permissions.orEmpty()
        val usage = installer.scopedStorageUsage(schoolId, installation.pluginId)
        val verificationErrors = buildList {
            if (activeVerified == null) add("当前版本未通过验签")
            if (installation.pendingVersion != null && pendingVerified == null) add("待确认版本未通过验签")
        }
        return PluginManagementPluginUi(
            pluginId = installation.pluginId,
            name = activeVerified?.manifest?.name ?: installation.name,
            publisherId = activeVerified?.publisherId ?: "未能验证",
            schemaFormat = installation.schemaFormat,
            activeVersion = installation.activeVersion,
            previousVersion = installation.previousVersion,
            pendingVersion = installation.pendingVersion,
            status = installation.status,
            signatureVerified = activeVerified != null,
            declaredPermissions = activePermissions.sorted(),
            grantedPermissions = installation.grantedPermissions.toSet(),
            pendingPermissionDiff = if (installation.pendingVersion == null) {
                PluginPermissionDiff()
            } else if (pendingVerified != null && activeVerified != null) {
                PluginPermissionDiff(
                    added = (pendingPermissions - activePermissions).sorted(),
                    removed = (activePermissions - pendingPermissions).sorted(),
                    restored = ((pendingPermissions intersect activePermissions) - installation.grantedPermissions.toSet()).sorted()
                )
            } else {
                // 目标版本损坏时不得把“无法验证”误报成“全部权限被移除”。
                PluginPermissionDiff(added = installation.pendingPermissions.sorted())
            },
            storageFiles = usage.first.files,
            storageBytes = usage.first.bytes,
            cacheFiles = usage.second.files,
            cacheBytes = usage.second.bytes,
            recentErrors = verificationErrors,
            disabledReason = when {
                installation.status != "DISABLED" || installation.disabledReason == null -> null
                installation.publisherGrantId != null && activeVerified == null -> "发布者授权失效或验签失败，请重新审核或卸载"
                else -> "宿主已记录停用"
            },
            uiSlotCount = activeVerified?.manifest?.uiSlots?.size ?: 0,
            updatedAtEpochMillis = installation.updatedAtEpochMillis,
            pendingManifestDigest = pendingVerified?.manifestDigest
        )
    }

    override fun resetStateForInvalidSession() {
        pending = null
        mutableUiState.value = PluginManagementUiState()
    }

    companion object {
        fun factory(
            profileId: String,
            schoolId: String,
            sessionGeneration: Long?,
            isSessionActive: () -> Boolean,
            installer: ExtensionPluginInstaller,
            sessionStates: StateFlow<AccountSessionState>
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PluginManagementViewModel(
                    schoolId = schoolId,
                    installer = installer,
                    profileId = profileId,
                    sessionGeneration = sessionGeneration,
                    isSessionActive = isSessionActive,
                    sessionStates = sessionStates
                )
            }
        }
    }
}

// 与包内 16 MiB 解包上限分开计量，为 ZIP 目录及头部预留空间。
internal const val MAX_SIGNED_ZIP_BYTES = 20 * 1024 * 1024

internal const val MAX_PUBLISHER_BYTES = 16 * 1024

private suspend fun readLocalDocument(
    resolver: ContentResolver,
    uri: Uri,
    limit: Int,
    ensureCurrent: () -> Unit
): ByteArray {
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw IOException()
    val archive = ByteArrayOutputStream()
    coroutineScope {
        ensureActive()
        ensureCurrent()
        val descriptor = openSignedZipDescriptor(resolver, uri)
        val source = try {
            ensureActive()
            ensureCurrent()
            descriptor.createInputStream()
        } catch (error: Throwable) {
            runCatching { descriptor.close() }
            throw error
        }
        // 子协程在首块读取前接管关闭，取消时能在另一 IO 线程主动关闭提供者的流和随附描述符。
        val closeSource = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                source.close()
            }
        }
        try {
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                ensureActive()
                ensureCurrent()
                val remaining = limit - archive.size()
                val count = source.read(buffer, 0, minOf(buffer.size, remaining + 1))
                if (count < 0) break
                if (count > remaining) {
                    throw PackageException(PackageError.SIZE_LIMIT_EXCEEDED, "文件超过导入上限")
                }
                if (count == 0) throw IOException()
                archive.write(buffer, 0, count)
            }
        } finally {
            closeSource.cancel()
        }
    }
    return archive.toByteArray()
}

private suspend fun openSignedZipDescriptor(resolver: ContentResolver, uri: Uri): AssetFileDescriptor =
    suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        // 打开调用可能阻塞。由另一 IO 线程通知提供者，避免切档等待远端取消。
        continuation.invokeOnCancellation {
            Dispatchers.IO.dispatch(EmptyCoroutineContext) { runCatching { signal.cancel() } }
        }
        val descriptor = try {
            continuation.context.ensureActive()
            resolver.openAssetFileDescriptor(uri, "r", signal) ?: throw IOException()
        } catch (error: Exception) {
            continuation.resumeWithException(error)
            return@suspendCancellableCoroutine
        }
        // 提供者可能在取消后仍返回，交接失败时继续由打开方清理描述符。
        continuation.resume(descriptor) { _, lateDescriptor, _ -> runCatching { lateDescriptor.close() } }
    }
