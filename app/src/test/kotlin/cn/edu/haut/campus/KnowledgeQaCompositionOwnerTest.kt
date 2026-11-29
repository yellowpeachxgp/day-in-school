package cn.edu.haut.campus

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** W3-06 组合 owner 回归：入口必须继续使用 Profile scoped Vault/BYOK，不能在组合外泄漏生命周期。 */
class KnowledgeQaCompositionOwnerTest {
    private val repoRoot = File("..").canonicalFile

    @Test
    fun overlayRouteComposesProfileScopedKnowledgeQaDependencies() {
        val entry = File(repoRoot, "app/src/main/kotlin/cn/edu/haut/campus/KnowledgeQaEntry.kt").readText()

        assertTrue(entry.contains("val activeSession = readySession.active"))
        assertTrue(entry.contains("val repository = activeSession.repository"))
        assertTrue(entry.contains("repository.currentAccountScope"))
        assertTrue(entry.contains("repository.currentAccountDatabase"))
        assertTrue(entry.contains("AiAndroidServiceRegistry.forProfile"))
        assertTrue(entry.contains("AccountSessionCoordinator.getInstance(context)"))
        assertTrue(entry.contains("aiService.providerPortForSession(coordinator, activeSession)"))
        assertTrue(entry.contains("KnowledgeRuntimeFactory.create"))
        assertTrue(entry.contains("KnowledgeQaService("))
        assertTrue(entry.contains("aiService.issueConsent(scope, endpoint, preview)"))
        assertTrue(entry.contains("DisposableEffect(textExtractor)"))
        assertTrue(entry.contains("textExtractor.close()"))
        assertTrue(entry.contains("coordinator = coordinator"))
        assertTrue(entry.contains("readySession = readySession"))
        assertTrue(entry.contains("remember(aiService, coordinator, readySession)"))
        assertTrue(entry.contains("maxPhotoPixels = ocrConfig.maxInputPixels"))
        assertTrue(entry.contains("AndroidTextExtractors.create(context.applicationContext, ocrConfig)"))
    }

    @Test
    fun mainAndSettingsExposeOnlyOverlayEntryNotBusinessLogic() {
        val main = File(repoRoot, "app/src/main/kotlin/cn/edu/haut/campus/MainActivity.kt").readText()
        val settingsHome = File(
            repoRoot,
            "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/root/home/ui/SettingsHomeSection.kt"
        ).readText()

        assertTrue(main.contains("\"knowledge_qa\" ->"))
        assertTrue(main.contains("readySession = state"))
        assertTrue(main.contains("KnowledgeQaOverlayRoute(\n                    readySession = readySession,"))
        assertTrue(main.contains("onNavigateToKnowledgeQa = { overlayScreen = \"knowledge_qa\" }"))
        assertTrue(main.contains("onNavigateToAiService = { overlayScreen = \"ai_service\" }"))
        assertTrue(main.contains("AiServiceRoute("))
        assertTrue(settingsHome.contains("onClick = onNavigateToKnowledgeQa"))
        assertTrue(settingsHome.contains("课程问答"))
        assertTrue(settingsHome.contains("onClick = onNavigateToAiService"))
        assertTrue(settingsHome.contains("AI 服务"))
    }
}
