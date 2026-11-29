package cn.edu.haut.campus

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.android.AiAndroidServiceRegistry
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.core.textextract.android.AndroidTextExtractors
import cn.edu.haut.campus.core.textextract.ocr.PaddleOcrConfig
import cn.edu.haut.campus.feature.knowledge.KnowledgeQaRoute

/** W3-06 应用组合 owner：把当前 Profile 的 Vault scope/database、BYOK service 与文本抽取器显式接进课程问答。 */
@Composable
fun KnowledgeQaOverlayRoute(
    repository: CampusRepository,
    activeSession: ActiveSession,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = remember(repository) { repository.currentAccountScope }
    val database = remember(repository) { repository.currentAccountDatabase }
    val aiService = remember(scope, database) {
        AiAndroidServiceRegistry.forProfile(context.applicationContext, scope, database)
    }
    val aiProvider = remember(aiService) { AiServiceProviderAdapter(aiService) }
    val aiSettings = remember(aiService, scope) { aiService.settings(scope) }
    val ocrConfig = remember { PaddleOcrConfig() }
    val textExtractor = remember(scope, activeSession.generation, ocrConfig) {
        LazyAndroidTextExtractPort(context.applicationContext, ocrConfig)
    }
    DisposableEffect(textExtractor) {
        onDispose { textExtractor.close() }
    }
    val serviceFactory = remember(database, scope, aiProvider, textExtractor) {
        {
            KnowledgeQaService(
                repository = KnowledgeRuntimeFactory.create(
                    database = database,
                    scope = scope,
                    textExtractor = textExtractor
                ),
                aiProvider = aiProvider
            )
        }
    }

    KnowledgeQaRoute(
        serviceFactory = serviceFactory,
        scope = scope,
        aiSettings = aiSettings,
        issueConsent = { endpoint, preview -> aiService.issueConsent(scope, endpoint, preview) },
        sessionGeneration = activeSession.generation,
        profileLabel = activeSession.label,
        maxPhotoPixels = ocrConfig.maxInputPixels,
        onNavigateToLogin = onBack,
        onBack = onBack
    )
}

private class AiServiceProviderAdapter(
    private val service: cn.edu.haut.campus.core.ai.android.AiAndroidService
) : AiProviderPort {
    override suspend fun preview(scope: SchoolAccountScope, req: AiRequest): AiSendPreview =
        service.preview(scope, req)

    override suspend fun send(scope: SchoolAccountScope, req: AiRequest, consent: AiConsentToken): AiResult =
        service.send(scope, req, consent)
}

/** OCR/PDF 模型只在真正归档抽取时初始化；问答只读已有索引时不在主线程加载 6 MiB 模型。 */
private class LazyAndroidTextExtractPort(
    context: Context,
    ocrConfig: PaddleOcrConfig
) : TextExtractPort {
    private val delegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AndroidTextExtractors.create(context.applicationContext, ocrConfig)
    }

    override suspend fun extractImage(request: ImageExtractionRequest) = delegate.value.extractImage(request)

    override suspend fun extractPdf(request: PdfExtractionRequest) = delegate.value.extractPdf(request)

    override fun close() {
        if (delegate.isInitialized()) delegate.value.close()
    }
}
