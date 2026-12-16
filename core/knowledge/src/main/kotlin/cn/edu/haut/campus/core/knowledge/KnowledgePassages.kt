package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.vault.SearchTextNormalizer

/** rows 是当前页渲染列表的位置，lineIndex 是原始物理行号。跨行命中不能冒充单行引文。 */
data class KnowledgePassage(
    val rows: List<Int>,
    val paragraph: Int?
) {
    val firstRow: Int get() = rows.first()
}

/**
 * 同页内按索引规则回读。笔记的段落按空行分隔，图片和 PDF 只报告抽取行，不推测版面段落。
 * 跨行词组保留每个词所在的位置，不把它们拼成一段原文。
 */
fun locateKnowledgePassages(
    lines: List<KnowledgeTextLine>,
    query: String? = null,
    partIndex: Int? = null,
    lineIndex: Int? = null,
    excerpt: String? = null
): List<KnowledgePassage> {
    if (lines.isEmpty() || lines.any { it.pageIndex != lines.first().pageIndex }) return emptyList()
    val indexed = lines.indices.filter { lines[it].text.isNotBlank() }
    val candidates = if (partIndex == null) indexed else {
        val part = chunkLinesForSearch(indexed.map(lines::get)).getOrNull(partIndex) ?: return emptyList()
        part.rows.map(indexed::get)
    }
    val paragraphs = IntArray(lines.size)
    var number = 0
    var previous = -1
    for (row in indexed) {
        val physical = lines[row].lineIndex
        if (previous < 0 || physical - previous > 1) number++
        paragraphs[row] = number
        previous = physical
    }
    fun passage(rows: List<Int>): KnowledgePassage {
        val first = rows.first()
        val paragraph = paragraphs[first].takeIf { n ->
            lines[first].coordinateSpace == KnowledgeCoordinateSpace.TEXT_LINE && rows.all { paragraphs[it] == n }
        }
        return KnowledgePassage(rows, paragraph)
    }
    val units = queryUnits(query.orEmpty())
    val exact = mutableListOf<KnowledgePassage>()
    val matches = IntArray(units.size) { -1 }
    for (row in candidates) {
        val line = lines[row]
        if (lineIndex != null && line.lineIndex != lineIndex) continue
        if (excerpt != null && !line.text.trim().startsWith(excerpt)) continue
        if (units.isEmpty()) {
            if (lineIndex != null || excerpt != null) exact += passage(listOf(row))
            continue
        }
        val text = SearchTextNormalizer.normalizePlain(line.text)
        var count = 0
        units.forEachIndexed { i, unit ->
            if (unitMatchesNormalizedText(text, unit, isQueryTail = i == units.lastIndex)) {
                if (matches[i] < 0) matches[i] = row
                count++
            }
        }
        if (count == units.size) exact += passage(listOf(row))
    }
    if (exact.isNotEmpty() || units.isEmpty() || matches.any { it < 0 }) return exact
    return listOf(passage(matches.distinct().sorted()))
}

private fun queryUnits(query: String): List<String> =
    SearchTextNormalizer.normalizePlain(query).split(' ').filter { it.isNotBlank() }

private fun unitMatchesNormalizedText(normalizedText: String, unit: String, isQueryTail: Boolean): Boolean {
    // 含 CJK 的查询片必须保持原字符连续性。token 流只保留 token 顺序，无法区分
    // "CPU缓存" 与 "CPU、缓存"；这里用 normalized plain text 防止跨标点/行边界假命中。
    // 单字 CJK fallback 也按原文子串定位，因为索引层本来就用 normalizedText fallback。
    if (unit.any(::isCjkCharacter)) {
        if (unit.all(::isCjkCharacter)) return normalizedText.contains(unit)
        val startsWithNonCjkWord = !isCjkCharacter(unit.first())
        val endsWithNonCjkWord = !isCjkCharacter(unit.last())
        val tailPrefixRunLength = trailingNonCjkWordRunLength(unit)
        var mixedIndex = normalizedText.indexOf(unit)
        while (mixedIndex >= 0) {
            val mixedEnd = mixedIndex + unit.length
            // 只在匹配片自身以非 CJK 词开头/结尾时检查该侧嵌入；CJK 与非 CJK 相邻本来就是
            // Vault 混合脚本分词边界，不能把 CPU缓存RAM 误判成一个英文词。
            val leftEmbedded = startsWithNonCjkWord && mixedIndex > 0 &&
                isNonCjkWordContinuationCharacter(normalizedText[mixedIndex - 1])
            val rightEmbedded = endsWithNonCjkWord && mixedEnd < normalizedText.length &&
                isNonCjkWordContinuationCharacter(normalizedText[mixedEnd])
            val allowsTailPrefixContinuation = isQueryTail && tailPrefixRunLength >= 3
            if (!leftEmbedded && (!rightEmbedded || allowsTailPrefixContinuation)) return true
            mixedIndex = normalizedText.indexOf(unit, mixedIndex + 1)
        }
        return false
    }
    var index = normalizedText.indexOf(unit)
    while (index >= 0) {
        val end = index + unit.length
        val leftBoundary = index == 0 ||
            normalizedText[index - 1].isWhitespace() ||
            isCjkCharacter(normalizedText[index - 1])
        val rightBoundary = end == normalizedText.length ||
            normalizedText[end].isWhitespace() ||
            isCjkCharacter(normalizedText[end])
        val tailPrefixContinuation = isQueryTail &&
            unit.length >= 3 &&
            end < normalizedText.length &&
            isWordContinuationCharacter(normalizedText[end])
        if (leftBoundary && (rightBoundary || tailPrefixContinuation)) return true
        index = normalizedText.indexOf(unit, index + 1)
    }
    return false
}

private fun trailingNonCjkWordRunLength(unit: String): Int {
    var length = 0
    var index = unit.length
    while (index > 0) {
        val char = unit[index - 1]
        if (isCjkCharacter(char) || !isWordContinuationCharacter(char)) break
        length++
        index--
    }
    return length
}

private fun isWordContinuationCharacter(char: Char): Boolean {
    val type = Character.getType(char.code)
    return char.isLetterOrDigit() || char == '_' ||
        type == Character.NON_SPACING_MARK.toInt() ||
        type == Character.COMBINING_SPACING_MARK.toInt() ||
        type == Character.ENCLOSING_MARK.toInt()
}

private fun isNonCjkWordContinuationCharacter(char: Char): Boolean =
    !isCjkCharacter(char) && isWordContinuationCharacter(char)

private fun isCjkCharacter(char: Char): Boolean = when (Character.UnicodeScript.of(char.code)) {
    Character.UnicodeScript.HAN,
    Character.UnicodeScript.HIRAGANA,
    Character.UnicodeScript.KATAKANA,
    Character.UnicodeScript.HANGUL -> true
    else -> false
}
