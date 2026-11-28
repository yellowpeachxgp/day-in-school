package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.vault.SearchTextNormalizer

/**
 * 面向课程资料 FTS 的保守查询词抽取器。
 *
 * Vault 搜索要求一个查询的全部词元命中，直接搜索完整中文疑问句几乎必然无结果。
 * 这里只产生较短的内容词/短语候选；疑问词、礼貌前缀和填空式虚词不参与检索。
 * 该器不做语义推断，宁可用多个碎片候选合并证据，也不编造用户没有写出的概念。
 */
internal object KnowledgeQaQueryTerms {
    private val questionPhrases = listOf(
        "请问一下", "告诉我一下", "解释一下", "说明一下", "帮我解释", "帮我说明",
        "是什么", "什么是", "为什么", "怎么样", "怎样", "如何", "怎么", "哪些", "哪里",
        "哪个", "谁", "吗", "呢", "啊", "吧", "请问", "告诉我", "给我讲讲", "讲讲",
        "意思", "定义", "答案", "一下", "好不好", "对吗", "是不是", "有没有", "能否"
    ).sortedByDescending { it.length }

    private val stopwords = setOf(
        "什么", "为什么", "怎么", "怎样", "如何", "哪些", "哪里", "哪个", "谁", "吗", "呢", "啊", "吧",
        "请问", "告诉", "解释", "说明", "意思", "定义", "答案", "一下", "可以", "能否", "是否",
        "课程", "资料", "课件", "老师", "学生", "问题", "内容", "知识", "学习", "复习"
    )

    private val fillerCharacters = setOf('的', '了', '着', '过', '嘛', '哦', '呀', '呃')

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

        fun addCjkFragment(fragment: String) {
            if (fragment.length < 2) return
            val compact = fragment.filterNot { it in fillerCharacters }
            if (fragment.length in 2..12) add(fragment)
            if (compact.length >= 2 && compact != fragment) add(compact)
            val ngramSource = when {
                compact.length >= 2 -> compact
                else -> fragment
            }
            if (ngramSource.length < 2) return
            val maxN = minOf(6, ngramSource.length)
            var produced = 0
            for (size in maxN downTo 2) {
                var index = 0
                while (index + size <= ngramSource.length && produced < 24) {
                    val piece = ngramSource.substring(index, index + size)
                    if (piece !in stopwords) {
                        add(piece)
                        produced++
                    }
                    index++
                }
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

        return candidates.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.key.length }.thenBy { it.value })
            .map { it.key }
            .distinct()
            .take(maxTerms)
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
