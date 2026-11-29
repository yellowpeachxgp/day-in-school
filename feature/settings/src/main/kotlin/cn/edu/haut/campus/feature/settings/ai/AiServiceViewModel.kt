package cn.edu.haut.campus.feature.settings.ai

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiMessage
import cn.edu.haut.campus.core.ai.AiMessageRole
import cn.edu.haut.campus.core.ai.AiProviderException
import cn.edu.haut.campus.core.ai.AiPurpose
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.feature.settings.ai.state.AiConnectivityStage
import cn.edu.haut.campus.feature.settings.ai.state.AiConnectivityUiState
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiAction
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiState
import cn.edu.haut.campus.feature.settings.state.ProfileSessionScopedViewModel
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * AI 服务配置 ViewModel：保存/开关/擦除配置，并把连通性发送严格切成预览→用户点击→单次 consent。
 *
 * Key 生命周期：入参 CharArray 在方法入口立即复制并清零原数组（调用方持有的 holder
 * 也在 UI 层清空）；内部副本由会话 Job 的完成回调清零，包括协程体未执行的情况。
 * Key 从不进入 UiState、日志、saved state 或异常消息。
 */
class AiServiceViewModel(
    private val gateway: AiServiceGateway,
    profileId: String,
    sessionGeneration: Long?,
    isSessionActive: () -> Boolean,
    sessionStates: StateFlow<AccountSessionState>
) : ProfileSessionScopedViewModel(
    profileId = profileId,
    sessionGeneration = sessionGeneration,
    isSessionActive = isSessionActive,
    sessionStates = sessionStates
), AiServiceUiAction {
    private val mutableUiState = MutableStateFlow(AiServiceUiState())
    val uiState: StateFlow<AiServiceUiState> = mutableUiState.asStateFlow()

    private val connectivityLock = Any()
    private var currentSettings: AiSettings? = null
    private var pendingConnectivityRequest: AiRequest? = null

    init {
        launchSessionCollect(gateway.settings) { settings ->
            synchronized(connectivityLock) {
                val configurationChanged = currentSettings != settings
                currentSettings = settings
                if (configurationChanged) pendingConnectivityRequest = null
                mutableUiState.update { state ->
                    val endpoint = settings.endpoint
                    state.copy(
                        matrix = if (endpoint == null) SettingsUiMatrix.Empty else SettingsUiMatrix.Content,
                        serviceAvailable = true,
                        keyStatus = settings.keyStatus,
                        enabled = settings.enabled,
                        endpointHost = endpoint?.host,
                        endpointBaseUrl = endpoint?.baseUrl?.withoutTrailingSlash,
                        model = endpoint?.model,
                        supportsVision = endpoint?.supportsVision == true,
                        connectivity = if (configurationChanged) AiConnectivityUiState() else state.connectivity
                    )
                }
            }
        }
    }

    override fun openEditor() {
        mutableUiState.update { it.copy(editorVisible = true, statusMessage = null) }
    }

    override fun closeEditor() {
        mutableUiState.update { it.copy(editorVisible = false) }
    }

    override fun saveConfiguration(baseUrl: String, model: String, supportsVision: Boolean, key: CharArray) {
        // 立即复制并清零调用方数组：从此刻起本副本是内存中唯一的可清零 Key 载体。
        val keyCopy = key.copyOf()
        key.fill('\u0000')
        saveConfigurationWithOwnedKey(baseUrl, model, supportsVision, keyCopy)
    }

    /** 接管调用方的副本，保证任务完成时清零，即使任务在开始前被取消。 */
    internal fun saveConfigurationWithOwnedKey(baseUrl: String, model: String, supportsVision: Boolean, ownedKey: CharArray) {
        try {
            launchSessionJob {
                if (!isSessionValidForEmission()) return@launchSessionJob
                mutableUiState.update { it.copy(matrix = SettingsUiMatrix.Loading, statusMessage = null) }
                try {
                    val endpoint = AiEndpoint(
                        baseUrl = HttpsUrl(baseUrl.trim()),
                        model = model.trim(),
                        supportsVision = supportsVision
                    )
                    gateway.saveEndpointAndKey(endpoint, ownedKey)
                    mutableUiState.update {
                        it.copy(
                            matrix = SettingsUiMatrix.Content,
                            editorVisible = false,
                            statusMessage = "已在本机安全保存 AI 配置；默认开关仍需手动开启。"
                        )
                    }
                } catch (error: Throwable) {
                    if (error is CancellationException) throw error
                    mutableUiState.update {
                        it.copy(
                            matrix = SettingsUiMatrix.error(retryable = true, message = "保存 AI 配置失败"),
                            statusMessage = userSafeMessage(error, "保存 AI 配置失败")
                        )
                    }
                }
            }.invokeOnCompletion {
                ownedKey.fill('\u0000')
            }
        } catch (error: Throwable) {
            ownedKey.fill('\u0000')
            throw error
        }
    }

    override fun setEnabled(enabled: Boolean) {
        launchSessionJob {
            try {
                gateway.setEnabled(enabled)
                mutableUiState.update {
                    it.copy(statusMessage = if (enabled) "BYOK AI 已开启；每次发送仍会先预览。" else "BYOK AI 已关闭。")
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                mutableUiState.update {
                    it.copy(statusMessage = userSafeMessage(error, "更新 AI 开关失败"))
                }
            }
        }
    }

    override fun openClearConfirmation() {
        mutableUiState.update { it.copy(confirmClearVisible = true) }
    }

    override fun closeClearConfirmation() {
        mutableUiState.update { it.copy(confirmClearVisible = false) }
    }

    override fun clearConfiguration() {
        launchSessionJob {
            gateway.clear()
            synchronized(connectivityLock) {
                pendingConnectivityRequest = null
                mutableUiState.update {
                    it.copy(
                        confirmClearVisible = false,
                        connectivity = AiConnectivityUiState(),
                        statusMessage = "已清除本 Profile 的 AI endpoint、Key 与开关状态。"
                    )
                }
            }
        }
    }

    override fun startConnectivityTest() {
        val preparing = AiConnectivityUiState(stage = AiConnectivityStage.PREPARING)
        synchronized(connectivityLock) {
            val stage = mutableUiState.value.connectivity.stage
            if (stage == AiConnectivityStage.PREPARING || stage == AiConnectivityStage.SENDING) return
            pendingConnectivityRequest = null
            mutableUiState.update { it.copy(connectivity = preparing, statusMessage = null) }
        }
        launchSessionJob {
            if (!isSessionValidForEmission() || mutableUiState.value.connectivity !== preparing) return@launchSessionJob
            try {
                val request = connectivityRequest()
                val preview = gateway.preview(request)
                synchronized(connectivityLock) {
                    if (mutableUiState.value.connectivity !== preparing) return@launchSessionJob
                    pendingConnectivityRequest = request
                    mutableUiState.update {
                        it.copy(
                            connectivity = AiConnectivityUiState(
                                stage = AiConnectivityStage.PREVIEW_READY,
                                preview = preview
                            )
                        )
                    }
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                completeConnectivity(
                    preparing,
                    AiConnectivityUiState(
                        stage = AiConnectivityStage.FAILED,
                        errorMessage = userSafeMessage(error, "无法生成发送预览"),
                        errorRetryable = true
                    )
                )
            }
        }
    }

    override fun cancelConnectivityTest() {
        synchronized(connectivityLock) {
            val stage = mutableUiState.value.connectivity.stage
            if (stage != AiConnectivityStage.PREPARING && stage != AiConnectivityStage.PREVIEW_READY) return
            pendingConnectivityRequest = null
            mutableUiState.update { it.copy(connectivity = AiConnectivityUiState()) }
        }
    }

    override fun confirmConnectivitySend(preview: AiSendPreview) {
        val sending = AiConnectivityUiState(stage = AiConnectivityStage.SENDING, preview = preview)
        val (request, endpoint) = synchronized(connectivityLock) {
            val connectivity = mutableUiState.value.connectivity
            if (connectivity.stage != AiConnectivityStage.PREVIEW_READY || connectivity.preview !== preview) return
            val request = pendingConnectivityRequest ?: return
            val endpoint = currentSettings?.endpoint ?: return
            // 在同一临界区领取请求并发布发送中状态；重复回调无法再领到同一份请求。
            pendingConnectivityRequest = null
            mutableUiState.update { it.copy(connectivity = sending) }
            request to endpoint
        }
        launchSessionJob {
            if (!isSessionValidForEmission() || mutableUiState.value.connectivity !== sending) return@launchSessionJob
            val outcome = try {
                // consent token 只在这个局部变量中存在一次，立刻交给 send 原子消费；
                // 不写入 UiState、日志或任何持久层。
                val consent = gateway.issueConsent(endpoint, preview)
                when (val result = gateway.send(request, consent)) {
                    is AiResult.Success -> AiConnectivityUiState(
                        stage = AiConnectivityStage.SUCCESS,
                        usage = result.usage,
                        resultSummary = successSummary(result)
                    )
                    is AiResult.Failure -> AiConnectivityUiState(
                        stage = AiConnectivityStage.FAILED,
                        errorMessage = failureMessage(result),
                        errorRetryable = result.retryable
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                AiConnectivityUiState(
                    stage = AiConnectivityStage.FAILED,
                    errorMessage = userSafeMessage(error, "连通性测试发送失败"),
                    errorRetryable = true
                )
            }
            val statusMessage = if (outcome.stage == AiConnectivityStage.SUCCESS) {
                "连通性测试成功；结果未写入任何日志或诊断。"
            } else {
                null
            }
            completeConnectivity(sending, outcome, statusMessage)
        }
    }

    private fun completeConnectivity(
        active: AiConnectivityUiState,
        outcome: AiConnectivityUiState,
        statusMessage: String? = null
    ) {
        mutableUiState.update {
            if (it.connectivity !== active) it
            else it.copy(connectivity = outcome, statusMessage = statusMessage ?: it.statusMessage)
        }
    }

    override fun resetStateForInvalidSession() {
        synchronized(connectivityLock) {
            pendingConnectivityRequest = null
            currentSettings = null
            mutableUiState.value = AiServiceUiState(matrix = SettingsUiMatrix.Empty, serviceAvailable = false)
        }
    }

    private fun connectivityRequest(): AiRequest = AiRequest(
        purpose = AiPurpose.CONNECTIVITY_TEST,
        messages = listOf(
            AiMessage(
                role = AiMessageRole.USER,
                text = "连通性测试：请只回复 ok。"
            )
        ),
        attachments = emptyList(),
        maxTokens = 8
    )

    /** 用量呈现：只展示 token 计数与模型名等非秘密元数据。 */
    private fun successSummary(result: AiResult.Success): String {
        val usage = result.usage
        val usageText = when {
            usage?.totalTokens != null -> " · tokens " + usage.totalTokens
            usage?.promptTokens != null || usage?.completionTokens != null ->
                " · tokens " + (usage.promptTokens ?: 0) + "/" + (usage.completionTokens ?: 0)
            else -> ""
        }
        return "连通性测试成功 · 模型 " + result.model + usageText
    }

    /**
     * 错误呈现：core 层已保证 detail 不反射远端 error 对象、不回显 Key；
     * 这里只做固定枚举映射，永不拼接请求原文、endpoint 之外的配置或任何 secret。
     */
    private fun failureMessage(result: AiResult.Failure): String {
        val base = when (result.error) {
            AiError.AUTH_REJECTED -> "Provider 拒绝了 Key，请检查是否过期或填错"
            AiError.RATE_LIMITED -> "Provider 限流，请稍后重试"
            AiError.TIMEOUT -> "连接超时"
            AiError.NETWORK_OFFLINE -> "网络不可达"
            AiError.TLS_ERROR -> "TLS 校验失败"
            AiError.ENDPOINT_NOT_HTTPS -> "endpoint 不是允许的 HTTPS"
            AiError.FEATURE_DISABLED -> "BYOK AI 仍处于关闭状态"
            AiError.NOT_CONFIGURED -> "尚未配置 endpoint 或 Key"
            AiError.CONSENT_INVALID,
            AiError.CONSENT_EXPIRED,
            AiError.CONSENT_CONSUMED,
            AiError.CONSENT_MISMATCH -> "发送同意已失效，请重新生成预览"
            AiError.CANCELLED -> "已取消"
            else -> "连通性测试失败"
        }
        return result.detail?.let { base + "（" + it + "）" } ?: base
    }

    private fun userSafeMessage(error: Throwable, fallback: String): String = when (error) {
        is AiProviderException -> error.message ?: fallback
        is IllegalArgumentException -> error.message?.take(160) ?: fallback
        is IllegalStateException -> error.message?.take(160) ?: fallback
        else -> fallback
    }

    companion object {
        fun factory(
            repository: CampusRepository,
            gateway: AiServiceGateway,
            sessionStates: StateFlow<AccountSessionState>
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AiServiceViewModel(
                    gateway = gateway,
                    profileId = repository.profileId,
                    sessionGeneration = repository.sessionGeneration,
                    isSessionActive = { repository.isSessionActive },
                    sessionStates = sessionStates
                )
            }
        }
    }
}
