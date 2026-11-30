package cn.edu.haut.campus.feature.knowledge

import cn.edu.haut.campus.feature.knowledge.preview.KnowledgeQaPreviewFixtures
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeQaPreviewFixturesTest {
    @Test
    fun previewFixturesCoverCompleteElevenStateMatrix() {
        assertEquals(KnowledgeQaStatus.entries.size, KnowledgeQaPreviewFixtures.states.size)
        assertEquals(11, KnowledgeQaPreviewFixtures.states.size)
        KnowledgeQaStatus.entries.forEach { status ->
            assertEquals(status, KnowledgeQaPreviewFixtures.stateFor(status).status)
        }
    }

    @Test
    fun fixturesShowSingleConsentPreviewAndCitationSeparation() {
        val content = KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT)
        val beforeSend = KnowledgeQaPreviewFixtures.sendPreview
        val answer = requireNotNull(content.answer)

        assertTrue(content.byokConfigured)
        assertTrue(content.byokEnabled)
        assertTrue(beforeSend.preview?.messages?.isNotEmpty() == true)
        assertEquals(null, beforeSend.answer)
        val source = answer.evidence.single()
        val quote = answer.segments.single { !it.isModelSupplement }
        assertEquals(source.excerpt, quote.text)
        assertEquals(listOf(source.id), quote.citationIds)
        assertEquals("资料原文", quote.kindLabel)
        assertTrue(source.locationLabel.contains("页"))
        assertTrue(answer.segments.any { it.isModelSupplement && it.citationIds.isEmpty() })

        val fallback = requireNotNull(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.PARTIAL).answer)
        assertTrue(fallback.parseDegraded)
        assertTrue(fallback.evidence.isEmpty())
        assertTrue(fallback.segments.all { it.isModelSupplement && it.citationIds.isEmpty() })
    }

    @Test
    fun qaUiContractsDoNotPersistConsentOrKeyMaterial() {
        val repoRoot = File("../..").canonicalFile
        val stateFiles = listOf(
            "feature/knowledge/src/main/kotlin/cn/edu/haut/campus/feature/knowledge/state/KnowledgeQaUiState.kt",
            "feature/knowledge/src/main/kotlin/cn/edu/haut/campus/feature/knowledge/state/KnowledgeQaUiAction.kt",
            "feature/knowledge/src/main/kotlin/cn/edu/haut/campus/feature/knowledge/state/KnowledgeQaUiEffect.kt"
        )
        val combined = stateFiles.joinToString("\n") { File(repoRoot, it).readText() }

        assertFalse(combined.contains("AiConsentToken"))
        assertFalse(combined.contains("rememberSaveable"))
        assertFalse(combined.contains("apiKey"))
        assertFalse(combined.contains("Authorization"))
    }
}
