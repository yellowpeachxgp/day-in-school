package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.vault.SearchTextNormalizer

/**
 * 面向课程资料 FTS 的保守查询词抽取器。
 *
 * Vault 搜索要求一个查询的全部词元命中，直接搜索完整中文疑问句几乎必然无结果。
 * 这里优先保留原内容短语，再拆分连接词覆盖并列概念，最后才用 n-gram 兜底；
 * 不做语义推断，也不编造用户没有写出的概念。
 */
internal object KnowledgeQaQueryTerms {
    private val questionPhrases = listOf(
        "请问一下", "告诉我一下", "解释一下", "说明一下", "帮我解释", "帮我说明",
        "有什么关系", "有什么区别", "是什么", "什么是", "为什么", "怎么样", "怎样", "如何", "怎么", "哪些", "哪里",
        "哪个", "谁", "吗", "呢", "啊", "吧", "请问", "告诉我", "给我讲讲", "讲讲",
        "意思", "定义", "答案", "一下", "好不好", "对吗", "是不是", "有没有", "能否"
    ).sortedByDescending { it.length }

    private val stopwords = setOf(
        "什么", "为什么", "怎么", "怎样", "如何", "哪些", "哪里", "哪个", "谁", "吗", "呢", "啊", "吧",
        "请问", "告诉", "解释", "说明", "意思", "定义", "答案", "一下", "可以", "能否", "是否",
        "课程", "资料", "课件", "老师", "学生", "问题", "内容", "知识", "学习", "复习"
    )

    private val fillerCharacters = setOf('的', '了', '着', '过', '嘛', '哦', '呀', '呃')
    private val separatorPhrases = listOf(
        "没有", "是不是", "和", "与", "或", "及", "在", "是", "有", "对", "为", "把", "被", "让",
        "吗", "呢", "的", "了", "着", "过"
    ).sortedByDescending { it.length }

    fun derive(question: String, maxTerms: Int = 8): List<String> {
        require(maxTerms in 1..16) { "检索词数量非法" }
        val normalized = SearchTextNormalizer.normalizePlain(question)
        if (normalized.isBlank()) return emptyList()
        val candidates = linkedMapOf<String, Int>()
        var order = 0

        fun add(raw: String) {
            val term = raw.trim()
            if (term.length < 2 || term.length > 32) return
            if (term.any { it.isWhitespace() }) return
            if (term in stopwords) return
            if (!candidates.containsKey(term)) candidates[term] = order++
        }

        fun addNgrams(piece: String, maxNgram: Int) {
            val maxN = minOf(maxNgram, piece.length)
            var produced = 0
            for (size in maxN downTo 2) {
                var index = 0
                while (index + size <= piece.length && produced < 10) {
                    add(piece.substring(index, index + size))
                    produced++
                    index++
                }
            }
        }

        fun addCjkFragment(fragment: String) {
            if (fragment.length < 2) return
            val pieces = splitContentPieces(fragment)
            val compact = fragment.filterNot { it in fillerCharacters }
            if (fragment.length in 2..10) add(fragment)
            if (compact.length in 2..10 && compact != fragment) add(compact)
            if (pieces.size >= 2) {
                val joined = pieces.joinToString("")
                if (joined.length in 2..10) add(joined)
            }
            pieces.sortedByDescending { it.length }.take(5).forEach(::add)
            pieces.filter { it.length >= 3 }.sortedByDescending { it.length }.take(3).forEach { piece ->
                addNgrams(piece, maxNgram = 4)
            }
        }

        normalized.split(' ').filter { it.isNotBlank() }.forEach { unit ->
            splitScriptRuns(unit).forEach { run ->
                if (!run.isCjk) {
                    if (run.text.length >= 3) add(run.text)
                } else {
                    var cleaned = run.text
                    questionPhrases.forEach { phrase -> cleaned = cleaned.replace(phrase, " ") }
                    cleaned.split(' ').filter { it.isNotBlank() }.forEach(::addCjkFragment)
                }
            }
        }

        return candidates.keys.take(maxTerms)
    }

    private fun splitContentPieces(fragment: String): List<String> {
        var spaced = fragment
        separatorPhrases.forEach { separator -> spaced = spaced.replace(separator, " ") }
        return spaced.split(' ')
            .map { it.trim() }
            .filter { it.length >= 2 && it !in stopwords }
    }

    private data class ScriptRun(val text: String, val isCjk: Boolean)

    private fun splitScriptRuns(unit: String): List<ScriptRun> {
        if (unit.isEmpty()) return emptyList()
        val result = mutableListOf<ScriptRun>()
        var current = StringBuilder()
        var currentCjk = isCjk(unit.first())
        unit.forEach { char ->
            val cjk = isCjk(char)
            if (cjk != currentCjk && current.isNotEmpty()) {
                result += ScriptRun(current.toString(), currentCjk)
                current = StringBuilder()
                currentCjk = cjk
            }
            current.append(char)
        }
        if (current.isNotEmpty()) result += ScriptRun(current.toString(), currentCjk)
        return result
    }

    private fun isCjk(char: Char): Boolean = when (Character.UnicodeScript.of(char.code)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.HANGUL -> true
        else -> false
    }
}
