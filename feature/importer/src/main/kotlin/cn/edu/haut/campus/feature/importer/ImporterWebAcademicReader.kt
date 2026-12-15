package cn.edu.haut.campus.feature.importer

import cn.edu.haut.campus.core.academic.AcademicPageReader
import cn.edu.haut.campus.core.academic.HautAcademicEndpoints
import cn.edu.haut.campus.core.academic.HautZfsoftParser
import cn.edu.haut.campus.core.database.WebAcademicRows
import cn.edu.haut.campus.core.database.WebAcademicSnapshot
import java.time.Instant
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

internal enum class WebAcademicQuery(val path: String, val size: Int = 0, val allTerms: Boolean = false) {
    TIMETABLE(HautAcademicEndpoints.TIMETABLE_API_PATH),
    CALENDAR(HautAcademicEndpoints.TERM_WEEKS_API_PATH),
    GRADES(HautAcademicEndpoints.GRADES_API_PATH, 500, allTerms = true),
    TARGET_EXAMS(HautAcademicEndpoints.EXAMS_API_PATH, 200),
    ALL_EXAMS(HautAcademicEndpoints.EXAMS_API_PATH, 200, allTerms = true)
}

/** 每次读取冻结请求学期。先收齐各分项，再交给编排器决定哪些快照能替换。 */
internal suspend fun readWebAcademicSnapshot(
    termId: String,
    fetch: suspend (WebAcademicQuery, Int) -> String?
): WebAcademicSnapshot {
    val root = readOrNull { JSONObject(fetch(WebAcademicQuery.TIMETABLE, 1).orEmpty()) }
    val timetable = readTimetableRows(root, "kbList", termId) { rows ->
        HautZfsoftParser.parseTimetableJson(JSONObject().put("kbList", rows).toString())
    }
    val practices = if (timetable.rowsOrNull == null) {
        WebAcademicRows.Failed
    } else {
        readTimetableRows(root, "sjkList", termId) { rows ->
            val json = JSONObject().put("kbList", JSONArray()).put("sjkList", rows)
            HautZfsoftParser.parseTimetableWithBreakdown(json.toString()).unscheduledCourses
        }
    }
    val calendar = if (timetable.rowsOrNull == null) null else readOrNull {
        val body = fetch(WebAcademicQuery.CALENDAR, 1).orEmpty()
        val days = JSONArray(body)
        for (index in 0 until days.length()) days.getJSONObject(index).checkTerm(termId)
        HautZfsoftParser.parseTermCalendarJson(body)
    }
    val grades = readPages(WebAcademicQuery.GRADES, termId, fetch, HautZfsoftParser::parseGradesJson)
    val targetPage = readPages(WebAcademicQuery.TARGET_EXAMS, termId, fetch) { json ->
        HautZfsoftParser.parseExamsJson(json).also { rows -> require(rows.all { it.termId == termId }) }
    }
    val allExams = readPages(WebAcademicQuery.ALL_EXAMS, termId, fetch, HautZfsoftParser::parseExamsJson)
    // 先交叉核对两份目标学期快照，再从历年结果分离其他学期。两个请求的本机读取时间自然不同。
    val fromAll = allExams.rowsOrNull?.filter { it.termId == termId }
    val fromTarget = targetPage.rowsOrNull
    val targetExams = when {
        fromTarget == null -> targetPage
        fromAll == null -> WebAcademicRows.Partial
        fromTarget.map { it.copy(syncedAt = Instant.EPOCH) }.toSet() !=
            fromAll.map { it.copy(syncedAt = Instant.EPOCH) }.toSet() -> WebAcademicRows.Partial
        else -> targetPage
    }
    val otherExams = allExams.rowsOrNull?.let { rows ->
        WebAcademicRows.Complete(rows.filter { it.termId != termId })
    } ?: allExams
    return WebAcademicSnapshot(
        termId, timetable, practices, grades, targetExams, otherExams,
        calendar = calendar,
        studentProfile = if (timetable.rowsOrNull == null) null else
            HautZfsoftParser.parseStudentProfileFromTimetableJson(root.toString())
    )
}

private inline fun <T> readOrNull(block: () -> T): T? = try {
    block()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

/** 课表通常省略学期字段。若有明确学年或学期，须与查询一致，不用默认学期修正异常响应。 */
private fun JSONObject.checkTerm(termId: String) {
    val (year, semester) = HautAcademicEndpoints.fromTermId(termId)
    if (has("xnm")) require(optString("xnm").trim() in setOf(year, termId.substringBeforeLast('-')))
    if (has("xqm")) require(optString("xqm").trim() in setOf(semester, termId.substringAfterLast('-')))
}

private fun <T> readTimetableRows(
    root: JSONObject?,
    key: String,
    termId: String,
    parse: (JSONArray) -> List<T>
): WebAcademicRows<T> {
    val rows = root?.optJSONArray(key) ?: return WebAcademicRows.Failed
    return readOrNull {
        AcademicPageReader.checkWebCompleteness(root, terminal = true)
        if (key == "kbList") {
            for (meta in listOfNotNull(root, root.optJSONObject("queryModel"))) {
                for (field in listOf("totalResult", "totalCount", "records")) {
                    if (meta.has(field)) require(meta.optString(field).toIntOrNull() == rows.length())
                }
                meta.checkTerm(termId)
                for (field in listOf("totalPage", "totalPages")) {
                    if (meta.has(field)) require((meta.optString(field).toIntOrNull() ?: -1) in 0..1)
                }
                for (field in listOf("currentPage", "page")) {
                    if (meta.has(field)) require(meta.optString(field).toIntOrNull() == 1)
                }
            }
        }
        for (index in 0 until rows.length()) {
            val item = rows.getJSONObject(index)
            require(!item.isNull("kcmc"))
            item.checkTerm(termId)
        }
        WebAcademicRows.Complete(parse(rows))
    } ?: WebAcademicRows.Partial
}

private suspend fun <T> readPages(
    query: WebAcademicQuery,
    termId: String,
    fetch: suspend (WebAcademicQuery, Int) -> String?,
    parse: (String) -> List<T>
): WebAcademicRows<T> {
    var receivedList = false
    return readOrNull {
        val body = AcademicPageReader.readCountedPages(query.size) { page, _ ->
            val raw = requireNotNull(fetch(query, page))
            val root = JSONObject(raw)
            val rows = root.getJSONArray("items")
            receivedList = true
            for (meta in listOfNotNull(root, root.optJSONObject("queryModel"))) {
                if (query.allTerms) {
                    // 查询被服务端收窄到单学期时，不能拿它替换历年成绩或其他学期考试。
                    require(meta.optString("xnm").isBlank() && meta.optString("xqm").isBlank())
                } else {
                    meta.checkTerm(termId)
                }
            }
            for (index in 0 until rows.length()) {
                val item = rows.getJSONObject(index)
                require(!item.isNull("kcmc"))
                if (query == WebAcademicQuery.GRADES) require(!item.isNull("cj"))
                // 考试解析器兼容名称字段，网页导入不能让冲突的名称把行移入另一学期。
                if (item.optString("xnmc").contains('-')) {
                    val year = item.getString("xnm").take(4).toInt()
                    require(item.getString("xnmc").trim() == "$year-${year + 1}")
                }
                val semester = item.optString("xqmmc").trim()
                if (semester in setOf("1", "2", "3")) {
                    val code = item.getString("xqm").trim()
                    require(semester == when (code) {
                        "16" -> "3"
                        "2", "12" -> "2"
                        else -> "1"
                    })
                }
            }
            raw
        }
        WebAcademicRows.Complete(parse(body))
    } ?: if (receivedList) WebAcademicRows.Partial else WebAcademicRows.Failed
}

internal fun WebAcademicSnapshot.summaryText(): String = buildString {
    append(if (complete) "同步完成" else if (hasUpdates) "部分更新" else "未更新")
    append("（$termId）")
    viewingTermId?.let { append("\n当前查看 $it") }
    fun detail(name: String, rows: WebAcademicRows<*>) {
        append("\n$name")
        when (rows) {
            is WebAcademicRows.Complete<*> -> append("已读取 ${rows.rowsOrNull.orEmpty().size} 条")
            WebAcademicRows.Partial -> append("不完整，已保留原数据")
            WebAcademicRows.Failed -> append("读取失败，已保留原数据")
        }
    }
    detail("课表", timetable)
    detail("待排实践课", practices)
    detail("成绩", grades)
    detail("目标学期考试", targetExams)
    detail("其他学期考试", otherExams)
}
