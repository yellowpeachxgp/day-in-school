package cn.edu.haut.campus.feature.settings.ai.state

import cn.edu.haut.campus.core.ai.AiSendPreview

/**
 * AI 服务用户动作面。Key 只在可清零的 CharArray 中传入，ViewModel 必须立即复制并清零入参；
 * 任何动作都不会把 Key 或 consent token 交回 UI。
 */
interface AiServiceUiAction {
    fun openEditor()
    fun closeEditor()
    fun saveConfiguration(baseUrl: String, model: String, supportsVision: Boolean, key: CharArray)
    fun setEnabled(enabled: Boolean)
    fun openClearConfirmation()
    fun closeClearConfirmation()
    fun clearConfiguration()
    fun startConnectivityTest()
    fun cancelConnectivityTest()
    fun confirmConnectivitySend(preview: AiSendPreview)
}
