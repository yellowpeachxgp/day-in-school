package cn.edu.haut.campus.core.academic

import org.json.JSONArray
import org.json.JSONObject
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import java.security.MessageDigest

/** 仅返回脱敏错误；校方响应正文、认证票据和凭据不得进入错误 UI。 */
class AcademicReadException(val code: String, message: String) : IllegalStateException(message)

object HautAcademicUrlPolicy {
    const val ACADEMIC_HOST = "jwglxt.haut.edu.cn"
    const val CAS_HOST = "mapp.haut.edu.cn"
    private val hosts = setOf(ACADEMIC_HOST, CAS_HOST)

    fun validate(raw: String, credentialPost: Boolean = false): URI {
        val uri = try { URI(raw) } catch (_: Exception) { reject() }
        if (uri.scheme != "https" || uri.host !in hosts || uri.rawUserInfo != null ||
            uri.port !in setOf(-1, 443) || uri.rawFragment != null || raw.any { it.isISOControl() } ||
            '\\' in raw
        ) reject()
        if (credentialPost && (uri.host != CAS_HOST ||
                !(uri.path == "/cas/login" || uri.path.startsWith("/cas/login;")))) reject()
        return uri
    }

    fun resolve(location: String, currentUrl: String): String {
        val base = validate(currentUrl)
        val trimmed = location.trim()
        if (trimmed.any { it.isISOControl() } || '\\' in trimmed) reject()
        val target = try {
            val relative = URI(trimmed)
            if (relative.rawFragment != null) reject()
            val resolved = if (!relative.isAbsolute && relative.rawAuthority == null && relative.rawPath.isEmpty() && relative.rawQuery != null) {
                URI(currentUrl.substringBefore('?') + "?" + relative.rawQuery)
            } else {
                base.resolve(relative)
            }
            upgradeOfficialHttpRedirect(resolved)
        } catch (_: Exception) { reject() }
        return validate(target).toString()
    }

    private fun upgradeOfficialHttpRedirect(uri: URI): String {
        if (uri.scheme == "http" && uri.host in hosts && uri.rawUserInfo == null && uri.port in setOf(-1, 80)) {
            return buildString {
                append("https://")
                append(uri.host)
                if (!uri.rawPath.isNullOrEmpty()) append(uri.rawPath)
                if (uri.rawQuery != null) {
                    append('?')
                    append(uri.rawQuery)
                }
            }
        }
        return uri.toString()
    }

    private fun reject(): Nothing = throw AcademicReadException(
        "UNTRUSTED_REDIRECT", "学校认证跳转到了未授权地址，已停止请求；请使用官方入口重新登录"
    )
}

/** 每次登录独立创建，并且只向精确来源发送符合路径/有效期的 Cookie。 */
internal class OfficialAcademicCookieJar(val host: String) {
    private val manager = CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER)
    fun headers(uri: URI): Map<String, List<String>> {
        check(uri.host == host) { "认证会话来源不匹配" }
        return manager.get(uri, emptyMap())
    }
    fun accept(uri: URI, headers: Map<String, List<String>>) {
        check(uri.host == host) { "认证会话来源不匹配" }
        manager.put(uri, headers)
    }
    fun cookieValue(name: String): String? =
        manager.cookieStore.cookies
            .lastOrNull { it.name.equals(name, ignoreCase = true) }
            ?.value
            ?.takeIf { it.isNotBlank() }
}

/** 完整分页只在终止证据和去重计数均成立后返回，任何中途失败都不发布部分列表。 */
object AcademicPageReader {
    fun readAll(
        pageSize: Int = 200,
        maxPages: Int = 100,
        maxRecords: Int = 20_000,
        fetch: (page: Int, pageSize: Int) -> String
    ): String = readPages(pageSize, maxPages, maxRecords, requireTotal = false, fetch = fetch)

    /** 网页分次回调取页，只有校验过总数的结果才允许替换本地快照。 */
    suspend fun readCountedPages(
        pageSize: Int,
        fetch: suspend (page: Int, pageSize: Int) -> String
    ): String = readPages(pageSize, 100, 20_000, requireTotal = true) { page, size -> fetch(page, size) }

    private inline fun readPages(
        pageSize: Int,
        maxPages: Int,
        maxRecords: Int,
        requireTotal: Boolean,
        fetch: (Int, Int) -> String
    ): String {
        require(pageSize > 0 && maxPages > 0 && maxRecords > 0)
        val rows = JSONArray()
        val seenPages = mutableSetOf<String>()
        val seenRows = mutableSetOf<String>()
        var expectedTotal: Int? = null
        var expectedPages: Int? = null
        for (page in 1..maxPages) {
            val response = fetch(page, pageSize)
            val root = try { JSONObject(response) }
            catch (_: org.json.JSONException) { fail("PAGE_CHANGED", "教务数据格式发生变化，已保留之前的数据") }
            val items = root.optJSONArray("items")
                ?: fail("PAGE_CHANGED", "教务未返回有效数据列表，已保留之前的数据")
            if (root.has("success") && root.opt("success") == false) {
                fail("ACCESS_DENIED", "学校未允许本次数据查询，已保留之前的数据")
            }
            val sourcePage = root.number(requireTotal, "currentPage", "page")
            if (sourcePage != null && sourcePage != page) fail("PARTIAL_RESPONSE", "教务返回的页码不一致，已保留之前的数据")
            val total = root.number(requireTotal, "totalResult", "totalCount", "records", "total")
            if (requireTotal && total == null) fail("PARTIAL_RESPONSE", "教务未提供记录总数，无法确认已读完")
            val pages = root.number(requireTotal, "totalPage", "totalPages")
            val effectiveSize = root.number(requireTotal, "showCount", "pageSize") ?: pageSize
            if (effectiveSize <= 0 || items.length() > effectiveSize) fail("SOURCE_DATA_INVALID", "教务分页大小无效")
            if (expectedTotal != null && total != expectedTotal || expectedPages != null && pages != expectedPages) {
                fail("STALE_SNAPSHOT", "教务数据在读取期间发生变化，请稍后重新同步")
            }
            if (page == 1) { expectedTotal = total; expectedPages = pages }
            if (total != null && total > maxRecords || pages != null && pages > maxPages) {
                fail("PARTIAL_RESPONSE", "教务数据超过本次读取上限，已保留之前的数据")
            }
            val canonicalRows = (0 until items.length()).map { index ->
                val item = items.optJSONObject(index) ?: fail("SOURCE_DATA_INVALID", "教务列表包含无效记录")
                canonical(item)
            }
            if (items.length() > 0 && !seenPages.add(stableAcademicId(*canonicalRows.sorted().toTypedArray()))) {
                fail("PAGINATION_LOOP", "教务重复返回同一页，已停止同步并保留之前的数据")
            }
            for (index in canonicalRows.indices) {
                if (!seenRows.add(canonicalRows[index])) fail("PARTIAL_RESPONSE", "教务分页包含重复记录，无法确认完整性")
                rows.put(items.getJSONObject(index))
            }
            if (rows.length() > maxRecords || total != null && rows.length() > total) fail("PARTIAL_RESPONSE", "教务数据总数与分页不一致")
            val terminal = when {
                total != null -> rows.length() == total
                pages != null -> page == pages || pages == 0 && rows.length() == 0
                else -> items.length() < effectiveSize
            }
            checkWebCompleteness(root, terminal)
            if (terminal) {
                if (pages != null && !(page == pages || pages == 0 && page == 1 && rows.length() == 0)) {
                    fail("PARTIAL_RESPONSE", "教务页数与记录总数不一致")
                }
                return JSONObject().put("items", rows).put("totalResult", rows.length()).toString()
            }
            if (items.length() == 0 || pages != null && page >= pages) fail("PARTIAL_RESPONSE", "教务分页提前结束，已保留之前的数据")
        }
        fail("PARTIAL_RESPONSE", "教务分页未能完整结束，已保留之前的数据")
    }

    /** HTTP 成功只证明取得响应。直连与网页都须核对根节点和分页对象的业务状态。 */
    fun checkWebCompleteness(root: JSONObject, terminal: Boolean) {
        val query = root.optJSONObject("queryModel")
        if (root.has("queryModel") && query == null) fail("PAGE_CHANGED", "教务分页结构无效")
        for (meta in listOfNotNull(root, query)) {
            if (!meta.isNull("error") && meta.optString("error").isNotBlank() && meta.opt("error") != false) {
                fail("ACCESS_DENIED", "教务查询未成功")
            }
            if (meta.opt("result") == false || meta.optString("result").trim().lowercase() in setOf("false", "error", "fail", "failed")) {
                fail("ACCESS_DENIED", "教务查询未成功，已保留之前的数据")
            }
            for (field in listOf("code", "status", "errorCode")) {
                if (!meta.has(field)) continue
                val value = meta.optString(field).trim().lowercase()
                if (field == "errorCode" && (meta.isNull(field) || value.isEmpty())) continue
                if (value !in setOf("0", "200", "ok", "success", "true")) {
                    fail("ACCESS_DENIED", "教务查询未成功，已保留之前的数据")
                }
            }
            for (field in listOf("success", "ok", "complete", "isComplete")) meta.checkFlag(field, expected = true)
            for (field in listOf("partial", "isPartial", "truncated", "isTruncated")) meta.checkFlag(field, expected = false)
            for (field in listOf("hasMore", "hasNext", "hasNextPage")) meta.checkFlag(field, expected = !terminal)
            meta.checkFlag("isLastPage", expected = terminal)
        }
    }

    /** 正方接口允许省略学期，明确提供的年、学期编码和名称必须与发起请求一致。 */
    fun checkTermMetadata(meta: JSONObject, termId: String) {
        val year = termId.substringBefore('-')
        val academicYear = termId.substringBeforeLast('-')
        val semester = termId.substringAfterLast('-')
        val codes = when (semester) {
            "1" -> setOf("1", "3")
            "2" -> setOf("2", "12")
            "3" -> setOf("16")
            else -> fail("SOURCE_DATA_INVALID", "请求学期无效")
        }
        fun mismatch(): Nothing = fail("SOURCE_DATA_INVALID", "教务响应与请求学期不符，已保留之前的数据")
        if (meta.has("xnm") && meta.optString("xnm").trim() !in setOf(year, academicYear)) mismatch()
        if (meta.has("xqm") && meta.optString("xqm").trim() !in codes) mismatch()
        for (field in listOf("xnmc", "xnmmc")) {
            val label = meta.optString(field).trim().removeSuffix("学年")
            if (label.contains('-') && label != academicYear) mismatch()
        }
        val label = meta.optString("xqmmc").trim().removePrefix("第").removeSuffix("学期")
        if (label in setOf("1", "2", "3") && label != semester) mismatch()
    }

    /** 课表接口不分页。缺少数组、计数矛盾或非末页都不能授权删除。 */
    fun checkTimetableRows(root: JSONObject, key: String, termId: String?): JSONArray {
        checkWebCompleteness(root, terminal = true)
        val rows = root.optJSONArray(key) ?: fail("PAGE_CHANGED", "课表数据列表缺失，已保留之前的数据")
        val counts = when (key) {
            "kbList" -> listOf("totalResult", "totalCount", "records", "total", "kbCount", "kbListCount")
            "sjkList" -> listOf("sjkCount", "sjkListCount")
            else -> fail("SOURCE_DATA_INVALID", "课表分项无法识别")
        }
        for (meta in listOfNotNull(root, root.optJSONObject("queryModel"))) {
            if (termId != null) checkTermMetadata(meta, termId)
            for (field in counts) {
                if (meta.has(field) && meta.optString(field).trim().toIntOrNull() != rows.length()) {
                    fail("PARTIAL_RESPONSE", "课表记录总数不符，已保留之前的数据")
                }
            }
            if (key != "kbList") continue
            for (field in listOf("totalPage", "totalPages")) {
                if (!meta.has(field)) continue
                val pages = meta.optString(field).trim().toIntOrNull()
                if (pages != 1 && !(pages == 0 && rows.length() == 0)) fail("PARTIAL_RESPONSE", "课表页数不符")
            }
            for (field in listOf("currentPage", "page")) {
                if (meta.has(field) && meta.optString(field).trim().toIntOrNull() != 1) {
                    fail("PARTIAL_RESPONSE", "课表页码不符")
                }
            }
        }
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: fail("SOURCE_DATA_INVALID", "课表记录无效")
            if (row.isNull("kcmc")) fail("SOURCE_DATA_INVALID", "课表课程名称缺失")
            if (termId != null) checkTermMetadata(row, termId)
        }
        return rows
    }

    private fun JSONObject.checkFlag(field: String, expected: Boolean) {
        if (!has(field)) return
        val flag = when (optString(field).trim().lowercase()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> fail("SOURCE_DATA_INVALID", "教务完整性标记无法识别")
        }
        if (flag != expected) fail("PARTIAL_RESPONSE", "教务完整性标记与读取结果不一致")
    }

    private fun JSONObject.number(strict: Boolean, vararg names: String): Int? {
        val meta = optJSONObject("queryModel")
        var value: Int? = null
        for (name in names) {
            for (owner in listOfNotNull(this, meta)) {
                if (!owner.has(name) || owner.isNull(name)) continue
                val number = owner.opt(name)?.toString()?.toIntOrNull()?.takeIf { it >= 0 }
                    ?: fail("SOURCE_DATA_INVALID", "教务分页信息无效，已保留之前的数据")
                if (!strict) return number
                if (value != null && value != number) fail("PARTIAL_RESPONSE", "教务分页信息相互矛盾")
                value = number
            }
        }
        return value
    }

    private fun canonical(value: Any?): String = when (value) {
        is JSONObject -> value.keys().asSequence().toList().sorted().joinToString(prefix = "{", postfix = "}") {
            JSONObject.quote(it) + ":" + canonical(value.opt(it))
        }
        is JSONArray -> (0 until value.length()).joinToString(prefix = "[", postfix = "]") { canonical(value.opt(it)) }
        null, JSONObject.NULL -> "null"
        is String -> JSONObject.quote(value)
        else -> value.toString()
    }
    private fun fail(code: String, message: String): Nothing = throw AcademicReadException(code, message)
}

internal fun stableAcademicId(vararg parts: String): String {
    val input = parts.joinToString("") { "${it.length}:$it" }
    return MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
