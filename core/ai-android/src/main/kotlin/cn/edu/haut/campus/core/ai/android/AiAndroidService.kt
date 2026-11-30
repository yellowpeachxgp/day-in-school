package cn.edu.haut.campus.core.ai.android

import android.content.Context
import cn.edu.haut.campus.core.ai.AiAttachmentReader
import cn.edu.haut.campus.core.ai.AiConsentCenter
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiKeyMaterialAccess
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.AiSettingsAccess
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.OpenAiCompatibleProvider
import cn.edu.haut.campus.core.ai.AiTransport
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.SchoolAccountScope
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.ConcurrentHashMap

/** 面向 UI/领域卡的 BYOK 组合入口；ConsentCenter 与 Provider/KeyStore 必须同生命周期，避免 token 被跨实例伪造。 */
class AiAndroidService internal constructor(
    private val store: AndroidAiKeyStore,
    val consentCenter: AiConsentCenter,
    private val attachmentReader: AiAttachmentReader?,
    private val transport: AiTransport
) {
    private val provider = providerUsing(store)

    fun settings(scope: SchoolAccountScope): Flow<AiSettings> = store.observeSettings(scope)
    fun keyStatus(scope: SchoolAccountScope): Flow<AiKeyStatus> = store.status(scope)

    suspend fun saveEndpointAndKey(scope: SchoolAccountScope, endpoint: AiEndpoint, key: CharArray) {
        try {
            store.put(scope, endpoint, key)
        } finally {
            // 覆盖配置无论成败都不再复用旧同意；配置世代是跨 store 实例的第二道防线。
            consentCenter.clear()
        }
    }

    suspend fun setEnabled(scope: SchoolAccountScope, enabled: Boolean) = store.setEnabled(scope, enabled)
    suspend fun clear(scope: SchoolAccountScope) {
        try {
            store.wipeAll(scope)
        } finally {
            consentCenter.clear()
        }
    }
    suspend fun preview(scope: SchoolAccountScope, request: AiRequest): AiSendPreview = provider.preview(scope, request)

    /** 窄化暴露给领域解析器工厂；不暴露 AndroidAiKeyStore 或任何 Key 读取能力。 */
    fun providerPort(): AiProviderPort = provider

    /** 资料问答把宿主的当前会话绑定到同一套 BYOK 提交和撤权。 */
    fun providerPortForSession(coordinator: AccountSessionCoordinator, session: ActiveSession): AiProviderPort =
        providerUsing(store.keyAccessForSession(session.repository.currentAccountScope) { call ->
            coordinator.submitWhileCurrent(session, call::cancel, call::enqueue)
        })

    private fun providerUsing(keys: AiKeyMaterialAccess) = OpenAiCompatibleProvider(
        settingsAccess = store,
        keyMaterialAccess = keys,
        consentCenter = consentCenter,
        attachmentReader = attachmentReader,
        transport = transport
    )

    /** 窄化暴露 BYOK 非秘密设置读取面；endpoint/keyStatus/enabled 可用于入口可用性判断。 */
    fun settingsAccess(): AiSettingsAccess = store

    /** 只有预览页“发送”按钮回调应调用本方法；返回值立刻交给 provider.send，不写入日志、持久层或 saved state。 */
    fun issueConsent(scope: SchoolAccountScope, endpoint: AiEndpoint, preview: AiSendPreview): AiConsentToken =
        consentCenter.issue(scope, endpoint, preview)

    suspend fun send(scope: SchoolAccountScope, request: AiRequest, consent: AiConsentToken): AiResult =
        provider.send(scope, request, consent)

    companion object {
        internal fun create(
            context: Context,
            database: HautDatabase?,
            transport: AiTransport = OkHttpAiTransport()
        ): AiAndroidService = AiAndroidService(
            store = AndroidAiKeyStore(context),
            consentCenter = AiConsentCenter(),
            attachmentReader = database?.let(::VaultAiAttachmentReader),
            transport = transport
        )
    }
}

/** 按 Profile 保持 consent/provider 同生命周期；Profile ID 本身是一一映射，不携带学号或学校账号秘密。 */
object AiAndroidServiceRegistry {
    private val services = ConcurrentHashMap<String, AiAndroidService>()

    fun forProfile(
        context: Context,
        scope: SchoolAccountScope,
        database: HautDatabase?
    ): AiAndroidService = services.computeIfAbsent(AiConsentCenter.scopeFingerprint(scope)) {
        AiAndroidService.create(context.applicationContext, database)
    }

    fun invalidate(scope: SchoolAccountScope) {
        services.remove(AiConsentCenter.scopeFingerprint(scope))?.let { it.consentCenter.clear() }
    }

    internal fun clearForTest() {
        services.clear()
    }
}
