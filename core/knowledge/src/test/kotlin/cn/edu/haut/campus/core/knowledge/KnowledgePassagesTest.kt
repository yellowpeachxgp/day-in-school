package cn.edu.haut.campus.core.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgePassagesTest {
    private fun lines(text: String) = prepareNoteExtraction(text.toByteArray()).payload.lines

    @Test
    fun physicalLineNumbersAndParagraphsSurviveBlanksAndRepeatedHits() {
        val page = lines("标题\n\n矩阵的秩\n矩阵的转置\n\n\n矩阵分析")
        val hits = locateKnowledgePassages(page, "矩阵")
        assertEquals(listOf(2, 2, 3), hits.map { it.paragraph })
        assertEquals(listOf(2, 3, 6), hits.map { page[it.firstRow].lineIndex })
        assertEquals(3, locateKnowledgePassages(page, lineIndex = 6, excerpt = "矩阵分析").single().firstRow)
        assertTrue(locateKnowledgePassages(page, lineIndex = 2, excerpt = "矩阵分析").isEmpty())
        assertTrue(locateKnowledgePassages(page).isEmpty())
    }

    @Test
    fun normalizedKeywordsCanSpanRowsButCannotCrossPagesOrPretendToBeOneQuote() {
        val page = lines("ＭＡＴＲＩＸ 变换\n\n向量空间")
        val hit = locateKnowledgePassages(page, "matrix 向量").single()
        assertEquals(listOf(0, 1), hit.rows)
        assertNull(hit.paragraph)
        assertTrue(locateKnowledgePassages(page, "matrix 向量", lineIndex = 0).isEmpty())
        assertTrue(locateKnowledgePassages(listOf(page[0], page[1].copy(pageIndex = 1)), "matrix 向量").isEmpty())
        assertTrue(locateKnowledgePassages(page, "matrix缺失").isEmpty())
    }

    @Test
    fun multipleFragmentsOnSamePhysicalLineKeepTheirSearchPart() {
        val page = lines("开头" + "甲".repeat(16 * 1024 - 2) + "第二段" + "乙".repeat(9 * 1024))
        assertEquals(listOf(0, 0), page.map { it.lineIndex })
        assertTrue(locateKnowledgePassages(page, "第二段", partIndex = 0).isEmpty())
        assertEquals(1, locateKnowledgePassages(page, "第二段", partIndex = 1).single().firstRow)
        assertEquals(1, locateKnowledgePassages(page, lineIndex = 0, excerpt = "第二段").single().firstRow)
        assertTrue(locateKnowledgePassages(page, "第二段", partIndex = 2).isEmpty())
    }

    @Test
    fun imageLineDoesNotAcquireAFictitiousParagraphNumber() {
        val photo = lines("黑板公式").map { it.copy(coordinateSpace = KnowledgeCoordinateSpace.IMAGE_PIXEL_TOP_LEFT) }
        assertNull(locateKnowledgePassages(photo, "公式").single().paragraph)
    }
}
