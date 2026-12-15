package cn.edu.haut.campus.core.campusservices

import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCatalogEnvelopeTest {
    @Test
    fun missingRowsAndMalformedPayloadsAreNotGenuineEmptyResults() {
        fun parse(json: String) = HautLibraryOpacClient.parseSearchResponse(json, "示例", LibrarySearchField.ALL, 1, 20)
        assertTrue(parse("""{"code":0,"data":{"total":0,"dataList":[]}}""").books.isEmpty())
        for (response in listOf(
            """{"code":0}""",
            """{"code":0,"data":{"total":0}}""",
            """{"code":0,"data":{"total":3,"dataList":[]}}""",
            """{"code":0,"data":{"total":1,"dataList":[{}]}}"""
        )) assertTrue(runCatching { parse(response) }.isFailure)
    }
}
