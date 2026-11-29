package cn.edu.haut.campus.core.inbox

import java.time.Instant
import java.util.Locale

/** 只用明确的通知编号或「原定时间 → 新时间」建立更新依据。 */
object NoticeUpdateParser {
    private val numberLine = Regex("""(?m)^[ \t\u3000]*(?:通知编号|通知号)[ \t\u3000]*[:：][ \t\u3000]*([A-Za-z0-9][A-Za-z0-9._-]{1,63})[ \t\u3000]*$""")
    private val updateHeader = Regex("""(?m)^\s*(?:【(?:更新|更正|改期)(?:通知)?】|(?:更新通知|通知更新|更正通知|改期通知)\s*[:：])\s*""")
    private val originalTimeMarker = Regex("""(.{1,80}?)\s*原定(.+?)(?:现\s*)?(?:改到|改至|改为|调到|调整至|推迟至|延期至)\s*(.+)""")
    private val titlePrefix = Regex("""^(?:【[^】]{0,24}】|(?:紧急)?通知\s*[:：]?|关于)\s*""")

    data class Evidence(
        val noticeId: String?,
        val oldStart: Instant? = null,
        val oldTitle: String? = null,
        val replacement: String? = null
    )

    fun noticeIds(text: String): Set<String> =
        numberLine.findAll(text).map { it.groupValues[1].uppercase(Locale.ROOT) }.toSet()

    fun updateEvidence(input: ExtractedText, context: ParseContext): Evidence? {
        val ids = noticeIds(input.plainText)
        if (ids.size > 1) return Evidence(null)
        val id = ids.singleOrNull()
        if (updateHeader.containsMatchIn(input.plainText)) {
            val revised = updateHeader.replace(input.plainText, "").let { numberLine.replace(it, "") }.trim()
            // 裁掉标题式标记后仍允许正文用「原定…改至…」说明前后的时间。
            return findTimeRevision(ExtractedText.fromPlainText(revised), context, id)
                ?: Evidence(id, replacement = revised)
        }
        return findTimeRevision(input, context, id)
    }

    private fun findTimeRevision(input: ExtractedText, context: ParseContext, id: String?): Evidence? {
        val matches = originalTimeMarker.findAll(input.plainText).take(2).toList()
        if (matches.size > 1) return Evidence(null)
        val match = matches.singleOrNull() ?: return null
        val title = cleanTitle(match.groupValues[1])
        // 改课由课表实例和学期证据处理，原定日期本身不是已应用通知的更新标记。
        if (context.courses.any { title.contains(it.name) || it.aliases.any(title::contains) }) return null
        val before = ExtractedText.fromPlainText(match.groupValues[2])
        val oldDate = ChineseRelativeDateResolver.resolveAll(before.plainText, context.referenceDate, context.term)
            .singleOrNull()?.date
        val oldTime = NoticeTimeParser.findAll(before).map { it.time }.distinct().singleOrNull()
        val oldStart = if (oldDate != null && oldTime != null) oldDate.atTime(oldTime).atZone(context.zone).toInstant() else null
        val replacement = (title + " " + match.groupValues[3]).trim()
        return Evidence(id, oldStart, title, replacement)
    }

    fun hasSingleNewTime(text: String, context: ParseContext): Boolean {
        val dates = ChineseRelativeDateResolver.resolveAll(text, context.referenceDate, context.term)
        val times = NoticeTimeParser.findAll(ExtractedText.fromPlainText(text))
        return dates.size == 1 && dates.single().resolved && times.size <= 1
    }

    fun cleanTitle(text: String): String =
        titlePrefix.replace(text.trim(), "").trim(' ', '，', '、', '：', ':', '；')
}
