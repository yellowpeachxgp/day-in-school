package cn.edu.haut.campus.feature.settings.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** AI 设置页隐私静态防线：Key 与 consent 不进入 UiState、saved state、日志或诊断。 */
class AiServicePrivacyGuardTest {
    private val repoRoot = File("../..").canonicalFile

    @Test
    fun aiSettingsSourcesHaveNoPersistedSecretOrLoggingSurface() {
        val sourceRoot = File(repoRoot, "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/ai")
        val files = sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(files.isNotEmpty())
        val combined = files.joinToString("\n") { it.readText() }

        assertFalse(combined.contains("rememberSaveable"))
        assertFalse(combined.contains("SavedStateHandle"))
        assertFalse(combined.contains("android.util.Log"))
        assertFalse(combined.contains("println("))
        assertFalse(combined.contains("printStackTrace("))
        assertFalse(combined.contains("Diagnostic"))
    }

    @Test
    fun uiStateDoesNotDeclareKeyOrConsentFields() {
        val source = File(repoRoot, "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/ai/state/AiServiceUiState.kt").readText()
        assertFalse(Regex("(?i)(?:^|[^A-Za-z0-9])key\\s*:").containsMatchIn(source))
        assertFalse(source.contains("CharArray"))
        assertFalse(source.contains("AiConsentToken"))
    }

    @Test
    fun keyNeverRenderedAsPlaintextInScreenSources() {
        // PasswordVisualTransformation 不再出现于本页——因为安全输入框根本不持有明文文本，
        // 比 transformation 更强。防线：不允许任何把 holder 内容转回 String 渲染的路径。
        val screenDir = File(repoRoot, "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/ai/ui")
        val combined = screenDir.walkTopDown().filter { it.isFile }.joinToString("\n") { it.readText() }
        assertFalse(combined.contains("String(holder"))
        assertFalse(combined.contains("copySecret().toString"))
        assertFalse(combined.contains("String(keyHolder"))
        assertFalse(combined.contains("keyText"))
    }

    @Test
    fun fixturesContainNoPlausibleKeyMaterial() {
        val fixtures = File(repoRoot, "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/ai/preview/AiServicePreviewFixtures.kt").readText()
        assertFalse(Regex("sk-[A-Za-z0-9]").containsMatchIn(fixtures))
        assertFalse(Regex("(?i)bearer").containsMatchIn(fixtures))
        assertFalse(Regex("(?i)apikey").containsMatchIn(fixtures))
    }
}
