package cn.edu.haut.campus.feature.importer

import cn.edu.haut.campus.core.database.WebAcademicRows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ImporterWebAcademicReaderTest {
    private val term = "2026-2027-1"
    private val empty = """{"items":[],"totalResult":0}"""
    private val emptyTable = """{"kbList":[],"sjkList":[]}"""

    private fun page(index: Int, size: Int, total: Int, year: Int = 2026, start: Int = (index - 1) * size): String {
        val rows = JSONArray()
        for (id in start until minOf(total, start + size)) {
            rows.put(JSONObject().put("kcmc", "合成课$id").put("xnm", year).put("xqm", "3").put("cj", "88"))
        }
        val meta = JSONObject().put("currentPage", index).put("showCount", size).put("totalResult", total)
        return JSONObject().put("queryModel", meta).put("items", rows).toString()
    }

    @Test
    fun readsAll501GradesAnd201ExamsWithoutMixingTargetAndHistory() = runBlocking {
        val requests = mutableListOf<Pair<WebAcademicQuery, Int>>()
        val result = readWebAcademicSnapshot(term) { query, index ->
            requests.add(query to index)
            when (query) {
                WebAcademicQuery.TIMETABLE -> emptyTable
                WebAcademicQuery.CALENDAR -> "[]"
                WebAcademicQuery.GRADES -> page(index, 500, 501)
                WebAcademicQuery.TARGET_EXAMS -> page(index, 200, 201)
                WebAcademicQuery.ALL_EXAMS -> page(index, 200, 201)
            }
        }
        assertTrue(result.complete)
        assertEquals(501, result.grades.rowsOrNull?.size)
        assertEquals(201, result.targetExams.rowsOrNull?.size)
        assertEquals(0, result.otherExams.rowsOrNull?.size)
        for (query in WebAcademicQuery.entries.filter { it.size > 0 }) {
            assertEquals(listOf(1, 2), requests.filter { it.first == query }.map { it.second })
            val js = buildWebAcademicExtractJs("2026", "3", query, 2)
            assertTrue(js.contains("queryModel.showCount=${query.size}&queryModel.currentPage=2"))
            assertTrue(js.contains(if (query.allTerms) "xnm=&xqm=&" else "xnm=2026&xqm=3&"))
        }
    }

    @Test
    fun missingRepeatedEmptyDriftingAndWrongLastPagesCannotPublishPrefix() = runBlocking {
        for (last in listOf(
            null, "<html>未登录</html>", page(2, 2, 4, start = 0), page(2, 2, 4, start = 4),
            page(2, 2, 3), page(1, 2, 4), page(2, 2, 4, start = 1)
        )) {
            val result = readWebAcademicSnapshot(term) { query, index ->
                when (query) {
                    WebAcademicQuery.TIMETABLE -> emptyTable
                    WebAcademicQuery.GRADES, WebAcademicQuery.TARGET_EXAMS -> if (index == 1) page(1, 2, 4) else last
                    WebAcademicQuery.ALL_EXAMS -> page(1, 2, 1)
                    else -> null
                }
            }
            assertEquals(WebAcademicRows.Partial, result.grades)
            assertEquals(WebAcademicRows.Partial, result.targetExams)
            assertTrue(result.otherExams.rowsOrNull!!.isEmpty())
            assertTrue(result.summaryText().startsWith("部分更新"))
            assertFalse(result.complete)
        }
    }

    @Test
    fun gradeHistoryRejectsTermFiltersOnCountedEmptyOrFinalPage() = runBlocking {
        for ((field, value) in listOf(
            "xnm" to "2026", "xqm" to "3", "xnmc" to "2026-2027",
            "xnmmc" to "2026-2027学年", "xqmmc" to "第1学期"
        )) {
            for (nested in listOf(false, true)) {
                for (total in listOf(0, 2)) {
                    val result = readWebAcademicSnapshot(term) { query, index ->
                        if (query != WebAcademicQuery.GRADES) return@readWebAcademicSnapshot empty
                        val root = JSONObject(page(index, 1, total))
                        val meta = if (nested) root.getJSONObject("queryModel") else root
                        if (total == 0 || index == 2) meta.put(field, value)
                        root.toString()
                    }
                    assertEquals("字段 $field，嵌套 $nested，总数 $total", WebAcademicRows.Partial, result.grades)
                    assertNull(result.grades.rowsOrNull)
                    assertTrue(result.summaryText().contains("成绩不完整，已保留原数据"))
                    assertEquals(0, result.targetExams.rowsOrNull?.size)
                }
            }
        }
    }

    @Test
    fun blankHistoryFiltersAndGradeRowLabelsKeepBothTerms() = runBlocking {
        val result = readWebAcademicSnapshot(term) { query, index ->
            if (query != WebAcademicQuery.GRADES) return@readWebAcademicSnapshot empty
            val year = 2024 + index
            val root = JSONObject(page(index, 1, 2, year)).put("xnmc", " ")
            root.getJSONObject("queryModel").put("xnmmc", "").put("xqmmc", " ")
            root.getJSONArray("items").getJSONObject(0)
                .put("xnmc", "$year-${year + 1}").put("xnmmc", "$year-${year + 1}学年").put("xqmmc", "1")
            root.toString()
        }
        assertEquals(setOf("2025-2026-1", term), result.grades.rowsOrNull?.map { it.termId }?.toSet())
    }

    @Test
    fun onlyCountedEmptyIsCompleteAndWrongTermIsNeverAccepted() = runBlocking {
        for (bad in listOf(
            """{"items":[]}""", """{"items":[],"totalResult":0,"queryModel":{"totalResult":1}}""",
            """{"items":[],"totalResult":0,"success":false}""",
            """{"items":[],"totalResult":0,"xnm":"2025","xqm":"12"}""", page(1, 2, 1, year = 2025)
        )) {
            val result = readWebAcademicSnapshot(term) { query, _ ->
                when (query) {
                    WebAcademicQuery.TARGET_EXAMS -> bad
                    WebAcademicQuery.GRADES, WebAcademicQuery.ALL_EXAMS -> empty
                    WebAcademicQuery.TIMETABLE -> emptyTable
                    else -> null
                }
            }
            assertNull(result.targetExams.rowsOrNull)
            assertEquals(0, result.grades.rowsOrNull?.size)
            assertEquals(0, result.timetable.rowsOrNull?.size)
            assertEquals(0, result.practices.rowsOrNull?.size)
        }
    }

    @Test
    fun malformedTimetableDoesNotBecomeEmptyWhenGradesSucceed() = runBlocking {
        for (bad in listOf(
            null, "{}", """{"success":false,"kbList":[],"sjkList":[]}""",
            """{"code":403,"kbList":[],"sjkList":[]}""",
            """{"kbList":[],"sjkList":[],"queryModel":{"total":5}}""",
            """{"kbList":[],"sjkList":[],"queryModel":{"xqmmc":"2"}}""",
            """{"kbList":[{"kcmc":"缺节次"}],"sjkList":[]}""",
            """{"kbList":[{"kcmc":"高数","xqj":"1","jcs":"1-2","zcd":"1-8周,9-X周"}],"sjkList":[]}""",
            """{"kbList":[],"sjkList":[],"totalResult":3}""",
            """{"kbList":[],"sjkList":[],"xnm":"2025","xqm":"12"}"""
        )) {
            val result = readWebAcademicSnapshot(term) { query, _ ->
                when (query) {
                    WebAcademicQuery.TIMETABLE -> bad
                    WebAcademicQuery.GRADES -> page(1, 2, 1)
                    else -> null
                }
            }
            assertNull(result.timetable.rowsOrNull)
            assertNull(result.practices.rowsOrNull)
            assertEquals(1, result.grades.rowsOrNull?.size)
            assertTrue(result.summaryText().contains("已保留原数据"))
        }
    }

    @Test
    fun absentOrBrokenPracticeListNeverClearsPendingCourses() = runBlocking {
        for (table in listOf("""{"kbList":[]}""", """{"kbList":[],"sjkList":[{}]}""")) {
            val result = readWebAcademicSnapshot(term) { query, _ ->
                if (query == WebAcademicQuery.TIMETABLE) table else null
            }
            assertEquals(0, result.timetable.rowsOrNull?.size)
            assertNull(result.practices.rowsOrNull)
        }
    }

    @Test
    fun rootAndNestedCompletenessFlagsMustBothAgreeWithFinalPage() = runBlocking {
        for (nested in listOf(false, true)) {
            for (field in listOf("hasMore", "hasNextPage", "partial", "truncated", "success", "complete", "isLastPage")) {
                val expected = field in setOf("success", "complete", "isLastPage")
                fun contradictory(body: String): String = JSONObject(body)
                    .put(field, if (nested) expected else !expected)
                    .put("queryModel", JSONObject().put(field, if (nested) !expected else expected)).toString()
                val result = readWebAcademicSnapshot(term) { query, _ ->
                    contradictory(if (query == WebAcademicQuery.TIMETABLE) emptyTable else empty)
                }
                assertFalse("$nested / $field", result.hasUpdates)
                assertNull(result.practices.rowsOrNull)
                assertNull(result.otherExams.rowsOrNull)
            }
        }
    }

    @Test
    fun hasMoreIsAllowedOnlyWhileCountConfirmsAnotherPage() = runBlocking {
        for (more in listOf(false, true)) {
            val result = readWebAcademicSnapshot(term) { query, index ->
                if (query != WebAcademicQuery.GRADES) return@readWebAcademicSnapshot null
                val root = JSONObject(page(index, 2, 3))
                root.getJSONObject("queryModel").put("hasMore", index == 1 && more)
                root.toString()
            }
            if (more) assertEquals(3, result.grades.rowsOrNull?.size)
            else assertEquals(WebAcademicRows.Partial, result.grades)
        }
    }

    @Test
    fun targetExamRemovalRequiresMatchingFullQueryAndStillKeepsIndependentHistory() = runBlocking {
        val target = JSONObject(page(1, 2, 1)).getJSONArray("items").getJSONObject(0)
        val history = JSONObject(page(1, 2, 1, year = 2025)).getJSONArray("items").getJSONObject(0)
        val all = JSONObject().put("totalResult", 2).put("items", JSONArray().put(target).put(history)).toString()
        val changed = JSONObject(page(1, 2, 1))
        changed.getJSONArray("items").getJSONObject(0).put("cdmc", "另一个考场")
        for (only in listOf(empty, changed.toString(), page(1, 2, 2), page(1, 2, 1))) {
            val result = readWebAcademicSnapshot(term) { query, _ ->
                when (query) {
                    WebAcademicQuery.TARGET_EXAMS -> only
                    WebAcademicQuery.ALL_EXAMS -> all
                    else -> null
                }
            }
            assertEquals("2025-2026-1", result.otherExams.rowsOrNull!!.single().termId)
            if (only == page(1, 2, 1)) assertEquals(term, result.targetExams.rowsOrNull!!.single().termId)
            else assertEquals(WebAcademicRows.Partial, result.targetExams)
        }
        val confirmed = readWebAcademicSnapshot(term) { _, _ -> empty }
        assertEquals(0, confirmed.targetExams.rowsOrNull?.size)
        val interrupted = readWebAcademicSnapshot(term) { query, _ ->
            if (query == WebAcademicQuery.TARGET_EXAMS) empty else null
        }
        assertNull(interrupted.targetExams.rowsOrNull)
    }

    @Test
    fun cancellationStopsBeforeTheNextQuery() = runBlocking {
        var queries = 0
        try {
            readWebAcademicSnapshot(term) { query, index ->
                queries++
                if (query == WebAcademicQuery.TIMETABLE) return@readWebAcademicSnapshot null
                if (index == 2) throw CancellationException()
                page(1, 2, 3)
            }
            fail("取消不能返回可提交的快照")
        } catch (_: CancellationException) {
            assertEquals(3, queries)
        }
    }
}
