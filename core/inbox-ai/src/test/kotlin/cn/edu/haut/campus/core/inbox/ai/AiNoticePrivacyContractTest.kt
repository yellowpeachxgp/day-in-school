package cn.edu.haut.campus.core.inbox.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** C09/C10 静态防线：AI 解析只能产出候选，不能触碰持久化写入、自动化或日志/诊断秘密面。 */
class AiNoticePrivacyContractTest {
    private val repoRoot = File("../..").canonicalFile

    @Test
    fun inboxAiSourcesHaveNoDirectWriteLoggingOrAutomationSurface() {
        val sourceRoot = File(repoRoot, "core/inbox-ai/src/main/kotlin")
        val files = sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(files.isNotEmpty())
        val combined = files.joinToString("\n") { it.readText() }

        listOf(
            "android.util.Log",
            "Log.d(",
            "Log.e(",
            "println(",
            "printStackTrace(",
            "rememberSaveable",
            "savedStateHandle",
            "HautDatabase",
            "CampusRepository",
            "ProposalApplier",
            "HttpURLConnection",
            "java.net.URL",
            "core.automation"
        ).forEach { forbidden ->
            assertFalse("AI 解析模块不得出现 " + forbidden, combined.contains(forbidden))
        }
    }

    @Test
    fun inboxAiModuleDependsOnlyOnParserAndByokPorts() {
        val buildFile = File(repoRoot, "core/inbox-ai/build.gradle.kts")
        assertTrue(buildFile.isFile)
        val source = buildFile.readText()

        assertTrue(source.contains("project(\":core:inbox\")"))
        assertTrue(source.contains("project(\":core:ai\")"))
        assertFalse(source.contains("core:database"))
        assertFalse(source.contains("core:automation"))
        assertFalse(source.contains("core:vault"))
    }
}
