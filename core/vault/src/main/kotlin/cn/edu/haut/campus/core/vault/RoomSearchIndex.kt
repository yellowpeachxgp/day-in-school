package cn.edu.haut.campus.core.vault

import androidx.room.withTransaction
import androidx.sqlite.db.SimpleSQLiteQuery
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.SearchDocEntity
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.timeline.examStartAt
import java.time.Instant
import java.time.ZoneId

/** Room FTS4 external-content 索引实现；写入/删除文档与业务写入可在同一 Room 事务内调用。 */
class RoomSearchIndex(
    private val database: HautDatabase,
    private val clock: () -> Instant = Instant::now,
    private val scheduleZone: ZoneId = HAUT_ZONE_ID,
) : CampusSearch {
    private val dao = database.vaultDao()

    suspend fun upsert(document: SearchDocument) {
        val metadataSearchable = document.metadataSearchable && document.type != EntityType.COURSE_MATERIAL_PAGE
        val indexedTitle = document.title.takeIf { metadataSearchable }
        val indexedCode = document.code?.takeIf { metadataSearchable }
        val indexedAliases = if (metadataSearchable) document.aliases else emptyList()
        val normalized = SearchTextNormalizer.normalizePlain(
            listOfNotNull(indexedTitle, document.body, indexedCode).plus(indexedAliases).joinToString(" ")
        )
        val titleStream = SearchTextNormalizer.tokenStreamFor(indexedTitle)
        val bodyStream = SearchTextNormalizer.tokenStreamFor(document.body)
        val codeStream = SearchTextNormalizer.tokenStreamFor(indexedCode)
        val aliasStream = SearchTextNormalizer.tokenStreamFor(*indexedAliases.toTypedArray())
        val tokenStream = listOf(titleStream, bodyStream, codeStream, aliasStream)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        val existing = dao.getSearchDoc(
            entityType = document.type.name,
            entityId = document.ref.id,
            schoolId = document.ref.scope.schoolId.value,
            accountId = document.ref.scope.accountId.value,
            profileId = document.ref.scope.profileId.value
        )
        val next = SearchDocEntity(
            rowId = existing?.rowId ?: 0,
            entityType = document.type.name,
            entityId = document.ref.id,
            scopeSchoolId = document.ref.scope.schoolId.value,
            scopeAccountId = document.ref.scope.accountId.value,
            scopeProfileId = document.ref.scope.profileId.value,
            scopeCampusId = document.ref.scope.campusId?.value,
            title = document.title,
            body = document.body,
            code = document.code,
            aliasesJson = encodeStringList(document.aliases),
            normalizedText = normalized,
            tokenStream = tokenStream,
            tokenStreamTitle = titleStream,
            tokenStreamBody = bodyStream,
            tokenStreamCode = codeStream,
            tokenStreamAlias = aliasStream,
            termId = document.termId,
            atEpochMs = document.at?.toEpochMilli(),
            deeplink = document.deeplink,
            facetsJson = encodeFacets(document.facets),
            updatedAtEpochMs = clock().toEpochMilli(),
            deleted = false
        )
        if (existing != null && !existing.deleted && existing.semanticEquals(next)) {
            // backfill/幂等修复不能每次刷新 updatedAt，否则仅打开搜索页就会重写全部索引行并扰乱排序。
            return
        }
        dao.upsertSearchDoc(next)
    }

    /** 在单行事务内校验索引版本及源实体，删除已提交时不会重新插入旧快照。 */
    internal suspend fun backfillDocument(
        document: SearchDocument,
        snapshotStartedAtEpochMs: Long,
        readCurrent: suspend () -> SearchDocument?,
    ): BackfillWrite = database.withTransaction {
            val existing = dao.getSearchDoc(
                entityType = document.type.name,
                entityId = document.ref.id,
                schoolId = document.ref.scope.schoolId.value,
                accountId = document.ref.scope.accountId.value,
                profileId = document.ref.scope.profileId.value
            )
            // 毫秒分辨率下 “== 快照起点” 也无法证明先于快照提交；保守跳过，下一轮回填再评估。
            if (existing != null && existing.updatedAtEpochMs >= snapshotStartedAtEpochMs) {
                return@withTransaction BackfillWrite.NEWER_INDEX
            }
            val current = readCurrent() ?: return@withTransaction BackfillWrite.MISSING_SOURCE
            require(current.ref == document.ref) { "回填重新投影改变了实体身份" }
            upsert(current)
            BackfillWrite.APPLIED
        }

    internal enum class BackfillWrite { APPLIED, NEWER_INDEX, MISSING_SOURCE }

    suspend fun delete(ref: EntityRef): Int = dao.deleteSearchDoc(
        entityType = ref.type.name,
        entityId = ref.id,
        schoolId = ref.scope.schoolId.value,
        accountId = ref.scope.accountId.value,
        profileId = ref.scope.profileId.value
    )

    override suspend fun query(scope: SchoolAccountScope, q: SearchQuery): SearchPage {
        require(q.scope == scope) { "SearchQuery scope 与调用 scope 不一致" }
        require(q.after == null || q.after.scope == scope) { "搜索游标不属于当前账号" }
        val rewrite = SearchTextNormalizer.rewriteQuery(q.text)
        if (rewrite.isEmpty || (rewrite.ftsQuery == null && rewrite.singleCharFallbacks.isEmpty())) {
            return SearchPage(hits = emptyList(), totalCount = 0, nextOffset = null)
        }
        val units = structuredQueryUnits(rewrite.normalizedQuery)
        val sql = buildSearchSql(scope, q, units, rewrite.ftsQuery, rewrite.singleCharFallbacks)
        // 归因与回读共用同一快照，避免并发写入替换 rowid 后把旧命中证据关联到新正文。
        return database.withTransaction {
            val schedule = if (q.types.isEmpty() || EntityType.COURSE in q.types) {
                CourseSearchSchedule.read(database, q, scheduleZone)
            } else {
                null
            }
            val exams = if (q.types.isEmpty() || EntityType.EXAM in q.types) {
                database.campusDao().getExamSchedulesSnapshot().associate { row ->
                    val exam = row.toDomain()
                    row.id to ExamSearchTime(exam.examStartAt(scheduleZone), exam.startTime == null)
                }
            } else {
                emptyMap()
            }
            val buckets = scanClassifiedCandidates(sql, units, q, schedule, exams)
            val totalCount = buckets.sumOf { it.size }
            val window = buckets.asSequence().flatten().withIndex()
                .filter { (position, candidate) -> q.after?.let(candidate::isAfter) ?: (position >= q.offset) }
                .take(q.limit + 1)
                .toList()
            val selected = window.take(q.limit)
            val rowsById = loadRowsById(selected.map { it.value.rowId })
            val hits = selected.map { (_, candidate) ->
                val row = rowsById.getValue(candidate.rowId)
                val document = row.toDocument().let {
                    when {
                        candidate.courseEvidence != null ->
                            it.copy(termId = candidate.courseEvidence.termId, at = candidate.courseEvidence.at)
                        it.type == EntityType.EXAM -> it.copy(at = candidate.examTime?.anchor)
                        q.hideGradeScores && it.type == EntityType.GRADE_ATTEMPT -> it.copy(body = "")
                        else -> it
                    }
                }
                SearchHit(
                    document = document,
                    snippet = makeSnippet(document),
                    channel = candidate.primaryChannel,
                    updatedAt = Instant.ofEpochMilli(row.updatedAtEpochMs),
                    matchedChannels = candidate.matchedChannels,
                    examDateOnly = candidate.examTime?.dateOnly == true,
                )
            }
            val next = selected.lastOrNull()?.takeIf { window.size > q.limit }
            SearchPage(
                hits = hits,
                totalCount = totalCount,
                nextOffset = next?.let { it.index + 1 },
                nextCursor = next?.value?.let { SearchCursor(scope, it.primaryChannel, it.updatedAtEpochMs, it.rowId) },
            )
        }
    }

    suspend fun rebuild(scope: SchoolAccountScope, contributors: List<SearchIndexContributor>): SearchRebuildReport =
        database.withTransaction {
            dao.deleteSearchDocsForScope(
                schoolId = scope.schoolId.value,
                accountId = scope.accountId.value,
                profileId = scope.profileId.value
            )
            var count = 0
            contributors.forEach { contributor ->
                contributor.fullRebuild(scope).forEach { document ->
                    require(document.ref.scope == scope) { "contributor 返回跨 scope 文档: " + contributor.type }
                    require(document.type == contributor.type) { "contributor 返回类型不一致文档: " + contributor.type }
                    upsert(document)
                    count++
                }
            }
            dao.rebuildSearchFts()
            val integrity = verifyIntegrity()
            if (!integrity.isConsistent) {
                throw IllegalStateException("search FTS rebuild 后计数不一致: " + integrity)
            }
            SearchRebuildReport(indexedDocCount = count, integrity = integrity)
        }

    suspend fun verifyIntegrity(): SearchIndexIntegrity = database.withTransaction {
        val activeDocs = dao.countActiveSearchDocs()
        val ftsRows = dao.countSearchFtsRows()
        val orphan = querySingleLong(
            "SELECT COUNT(*) FROM search_fts LEFT JOIN search_docs " +
                "ON search_fts.docid = search_docs.rowid AND search_docs.deleted = 0 " +
                "WHERE search_docs.rowid IS NULL",
            emptyList()
        ).toInt()
        val missing = querySingleLong(
            "SELECT COUNT(*) FROM search_docs LEFT JOIN search_fts " +
                "ON search_fts.docid = search_docs.rowid " +
                "WHERE search_docs.deleted = 0 AND search_fts.docid IS NULL",
            emptyList()
        ).toInt()
        SearchIndexIntegrity(
            activeDocCount = activeDocs,
            ftsRowCount = ftsRows,
            orphanFtsRowCount = orphan,
            missingFtsRowCount = missing
        )
    }

    private fun scanClassifiedCandidates(
        sql: SearchSql,
        units: List<FieldQueryUnit>,
        query: SearchQuery,
        schedule: CourseSearchSchedule?,
        exams: Map<String, ExamSearchTime>,
    ): List<MutableList<ClassifiedCandidate>> {
        val buckets = Array(SearchHitChannel.entries.size) { mutableListOf<ClassifiedCandidate>() }
        database.openHelper.writableDatabase.query(sql.selectSql, bindArgs(sql.args)).use { cursor ->
            while (cursor.moveToNext()) {
                val type = cursor.getString(5)
                val examTime = if (type == EntityType.EXAM.name) exams[cursor.getString(7)] else null
                if (type == EntityType.EXAM.name && !query.containsTime(examTime?.anchor)) continue
                val match = classifyHit(
                    title = cursor.getString(1),
                    body = if (query.hideGradeScores && type == EntityType.GRADE_ATTEMPT.name) "" else cursor.getString(2),
                    code = if (cursor.isNull(3)) null else cursor.getString(3),
                    aliasesJson = cursor.getString(4),
                    units = units,
                    metadataEvidenceAllowed = type != EntityType.COURSE_MATERIAL_PAGE.name,
                ) ?: continue
                val courseEvidence = if (schedule != null && type == EntityType.COURSE.name) {
                    schedule.match(
                        courseId = cursor.getString(7),
                        indexedTerm = cursor.getString(8),
                        indexedAt = if (cursor.isNull(9)) null else Instant.ofEpochMilli(cursor.getLong(9)),
                    ) ?: continue
                } else {
                    null
                }
                buckets[match.primaryChannel.ordinal] += ClassifiedCandidate(
                    courseEvidence = courseEvidence,
                    examTime = examTime,
                    rowId = cursor.getLong(0),
                    updatedAtEpochMs = cursor.getLong(6),
                    primaryChannel = match.primaryChannel,
                    matchedChannels = match.matchedChannels,
                )
            }
        }
        return buckets.asList()
    }

    private suspend fun loadRowsById(rowIds: List<Long>): Map<Long, SearchDocEntity> {
        if (rowIds.isEmpty()) return emptyMap()
        val placeholders = rowIds.joinToString(",") { "?" }
        val query = SimpleSQLiteQuery(
            "SELECT search_docs.* FROM search_docs WHERE search_docs.rowid IN (" + placeholders + ")",
            rowIds.map { it as Any }.toTypedArray(),
        )
        return dao.searchDocsRaw(query).associateBy { it.rowId }
    }

    private fun buildSearchSql(
        scope: SchoolAccountScope,
        query: SearchQuery,
        units: List<FieldQueryUnit>,
        ftsQuery: String?,
        singleCharFallbacks: List<String>
    ): SearchSql {
        val args = mutableListOf<Any?>()
        val fromWhere = StringBuilder()
        if (ftsQuery != null) {
            fromWhere.append("FROM search_docs JOIN search_fts ON search_fts.docid = search_docs.rowid WHERE search_fts MATCH ?")
            args += ftsQuery
        } else {
            fromWhere.append("FROM search_docs WHERE 1 = 1")
        }
        singleCharFallbacks.forEach { fallback ->
            fromWhere.append(" AND instr(search_docs.normalizedText, ?) > 0")
            args += fallback
        }
        appendFieldAttributionPredicate(fromWhere, args, units)
        fromWhere.append(" AND search_docs.scopeSchoolId = ? AND search_docs.scopeAccountId = ? AND search_docs.scopeProfileId = ?")
        args.addAll(listOf(scope.schoolId.value, scope.accountId.value, scope.profileId.value))
        scope.campusId?.let { campus ->
            fromWhere.append(" AND search_docs.scopeCampusId = ?")
            args += campus.value
        }
        fromWhere.append(" AND search_docs.deleted = 0")
        query.facetEquals.forEach { (key, value) ->
            // facetsJson 由 canonical JSON 写入；键/值在本模型中禁止引号与反斜线，因此精确键值子串安全。
            fromWhere.append(" AND instr(search_docs.facetsJson, ?) > 0")
            val exactPair = "\"" + key + "\":\"" + value + "\""
            args += exactPair
        }
        if (query.types.isNotEmpty()) {
            fromWhere.append(" AND search_docs.entityType IN (")
            query.types.forEachIndexed { index, type ->
                if (index > 0) fromWhere.append(',')
                fromWhere.append('?')
                args += type.name
            }
            fromWhere.append(")")
        }
        query.termId?.let { termId ->
            fromWhere.append(" AND (search_docs.entityType = 'COURSE' OR search_docs.termId = ?)")
            args += termId
        }
        query.atFrom?.let { atFrom ->
            fromWhere.append(" AND (search_docs.entityType IN ('COURSE', 'EXAM') OR search_docs.atEpochMs >= ?)")
            args += atFrom.toEpochMilli()
        }
        query.atToExclusive?.let { atToExclusive ->
            fromWhere.append(" AND (search_docs.entityType IN ('COURSE', 'EXAM') OR search_docs.atEpochMs < ?)")
            args += atToExclusive.toEpochMilli()
        }
        // bm25/matchinfo 在 Android FTS4/Robolectric 组合中不是可移植能力（实测 no such function）。
        // 候选扫描必须保持确定 SQL 顺序；Kotlin 只按 channel 分桶，不能再先 LIMIT，否则窗口外 TITLE 会被永久漏掉。
        val order = " ORDER BY search_docs.updatedAtEpochMs DESC, search_docs.rowid ASC"
        val selectSql = "SELECT search_docs.rowid, search_docs.title, search_docs.body, search_docs.code, " +
            "search_docs.aliasesJson, search_docs.entityType, search_docs.updatedAtEpochMs, " +
            "search_docs.entityId, search_docs.termId, search_docs.atEpochMs " + fromWhere + order
        return SearchSql(selectSql = selectSql, args = args)
    }

    /**
     * 用现有分字段 tokenStream 约束候选行。合并 tokenStream 只作为 FTS 粗筛，不再决定逻辑命中：
     * 一个查询的全部词元必须归因到同一个 title/body/code/alias 字段，跨字段拼合不会产生结果。
     */
    private fun appendFieldAttributionPredicate(
        fromWhere: StringBuilder,
        args: MutableList<Any?>,
        units: List<FieldQueryUnit>
    ) {
        if (units.isEmpty()) return
        val columns = listOf("tokenStreamTitle", "tokenStreamBody", "tokenStreamCode", "tokenStreamAlias")
        val conditionArgs = mutableListOf<String>()
        val fieldConditions = columns.map { column ->
            val unitConditions = units.map { unit ->
                val runConditions = unit.runs.mapNotNull { run ->
                    if (run.kind == SearchTextNormalizer.ScriptKind.CJK && run.text.codePointCount(0, run.text.length) == 1) {
                        // 多字 CJK 在 tokenStream 中保存为重叠 bigram，单字查询通常没有独立 token；
                        // 但目标字只会作为孤立 token 或 bigram 的一部分出现，字段内 substring
                        // 与 normalized plain 中的单字存在性等价，因此也必须参与字段归因。
                        conditionArgs += run.text
                        "instr(search_docs." + column + ", ?) > 0"
                    } else {
                        val tokenConditions = run.tokens.distinct().map { token ->
                            val pattern = if (run.tailPrefix) " " + token else " " + token + " "
                            conditionArgs += pattern
                            "instr(' ' || search_docs." + column + " || ' ', ?) > 0"
                        }
                        tokenConditions.takeIf { it.isNotEmpty() }?.joinToString(" AND ")
                    }
                }
                if (runConditions.isEmpty()) "1 = 1" else runConditions.joinToString(" AND ")
            }
            "(" + unitConditions.joinToString(" AND ") + ")"
        }
        fromWhere.append(" AND ").append(fieldConditions.joinToString(" OR ", "(", ")"))
        args.addAll(conditionArgs)
    }

    private fun structuredQueryUnits(normalizedQuery: String): List<FieldQueryUnit> {
        val units = normalizedQuery.split(' ').filter { it.isNotBlank() }
        return units.mapIndexed { unitIndex, unit ->
            val runs = SearchTextNormalizer.splitScriptRuns(unit)
            FieldQueryUnit(
                runs = runs.mapIndexed { runIndex, run ->
                    FieldQueryRun(
                        kind = run.kind,
                        text = run.text,
                        tokens = SearchTextNormalizer.normalize(run.text).tokens,
                        tailPrefix = unitIndex == units.lastIndex &&
                            runIndex == runs.lastIndex &&
                            run.kind == SearchTextNormalizer.ScriptKind.WORD &&
                            run.text.length >= 3
                    )
                }
            )
        }
    }

    private fun classifyHit(
        title: String,
        body: String,
        code: String?,
        aliasesJson: String,
        units: List<FieldQueryUnit>,
        metadataEvidenceAllowed: Boolean,
    ): ChannelMatch? {
        fun containsAll(normalized: String): Boolean = normalized.isNotBlank() && units.all { unit ->
            unit.runs.all { run -> queryRunMatches(normalized, run) }
        }
        val titleMatched = metadataEvidenceAllowed && containsAll(SearchTextNormalizer.normalizePlain(title))
        val aliasMatched = metadataEvidenceAllowed && decodeStringList(aliasesJson).any { alias ->
            containsAll(SearchTextNormalizer.normalizePlain(alias))
        }
        val codeMatched = metadataEvidenceAllowed && code != null && containsAll(SearchTextNormalizer.normalizePlain(code))
        val bodyMatched = containsAll(SearchTextNormalizer.normalizePlain(body))
        val matched = linkedSetOf<SearchHitChannel>()
        if (titleMatched) matched += SearchHitChannel.TITLE
        if (aliasMatched) matched += SearchHitChannel.ALIAS
        if (codeMatched) matched += SearchHitChannel.CODE
        if (bodyMatched) matched += SearchHitChannel.BODY
        val primary = when {
            titleMatched -> SearchHitChannel.TITLE
            aliasMatched -> SearchHitChannel.ALIAS
            codeMatched -> SearchHitChannel.CODE
            bodyMatched -> SearchHitChannel.BODY
            else -> return null
        }
        return ChannelMatch(primaryChannel = primary, matchedChannels = matched)
    }

    private fun queryRunMatches(normalizedText: String, run: FieldQueryRun): Boolean = when (run.kind) {
        SearchTextNormalizer.ScriptKind.CJK -> normalizedText.contains(run.text)
        SearchTextNormalizer.ScriptKind.WORD -> wordRunMatches(normalizedText, run.text, run.tailPrefix)
    }

    private fun wordRunMatches(normalizedText: String, unit: String, tailPrefix: Boolean): Boolean {
        var index = normalizedText.indexOf(unit)
        while (index >= 0) {
            val end = index + unit.length
            val leftBoundary = index == 0 ||
                normalizedText[index - 1].isWhitespace() ||
                isCjkCharacter(normalizedText[index - 1])
            val rightBoundary = end == normalizedText.length ||
                normalizedText[end].isWhitespace() ||
                isCjkCharacter(normalizedText[end])
            val tailPrefixContinuation = tailPrefix &&
                end < normalizedText.length &&
                isWordContinuationCharacter(normalizedText[end])
            if (leftBoundary && (rightBoundary || tailPrefixContinuation)) return true
            index = normalizedText.indexOf(unit, index + 1)
        }
        return false
    }

    private fun isWordContinuationCharacter(char: Char): Boolean {
        val type = Character.getType(char.code)
        return char.isLetterOrDigit() || char == '_' ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    private fun isCjkCharacter(char: Char): Boolean = when (Character.UnicodeScript.of(char.code)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.HANGUL -> true
        else -> false
    }

    private data class FieldQueryUnit(
        val runs: List<FieldQueryRun>
    )

    private data class FieldQueryRun(
        val kind: SearchTextNormalizer.ScriptKind,
        val text: String,
        val tokens: List<String>,
        val tailPrefix: Boolean
    )

    private fun bindArgs(args: List<Any?>): Array<Any?> {
        val bindArgs = arrayOfNulls<Any?>(args.size)
        args.forEachIndexed { index, value ->
            bindArgs[index] = when (value) {
                null -> null
                is String -> value
                is Int -> value.toLong()
                is Long -> value
                is Boolean -> if (value) 1L else 0L
                else -> value.toString()
            }
        }
        return bindArgs
    }

    private fun querySingleLong(sql: String, args: List<Any?>): Long {
        database.openHelper.writableDatabase.query(sql, bindArgs(args)).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }
    }

    private fun SearchDocEntity.semanticEquals(other: SearchDocEntity): Boolean =
        copy(rowId = 0L, updatedAtEpochMs = 0L) == other.copy(rowId = 0L, updatedAtEpochMs = 0L)

    private fun SearchDocEntity.toDocument(): SearchDocument = SearchDocument(
        ref = EntityRef(
            type = EntityType.valueOf(entityType),
            id = entityId,
            scope = SchoolAccountScope(
                schoolId = SchoolId(scopeSchoolId),
                accountId = AccountId(scopeAccountId),
                profileId = ProfileId(scopeProfileId),
                campusId = scopeCampusId?.let(::CampusId)
            )
        ),
        type = EntityType.valueOf(entityType),
        title = title,
        body = body,
        code = code,
        aliases = decodeStringList(aliasesJson),
        termId = termId,
        at = atEpochMs?.let(Instant::ofEpochMilli),
        deeplink = deeplink,
        facets = decodeFacets(facetsJson)
    )

    private fun makeSnippet(document: SearchDocument): String {
        val source = when {
            document.body.isNotBlank() -> document.body
            document.code != null -> document.title + " " + document.code
            else -> document.title
        }
        return source.replace(Regex("\\s+"), " ").take(160)
    }

    private fun encodeStringList(values: List<String>): String =
        cn.edu.haut.campus.core.model.json.Json.canonical(
            JsonValue.Arr(values.map(JsonValue::Str))
        )

    private fun decodeStringList(raw: String): List<String> =
        cn.edu.haut.campus.core.model.json.Json.parse(raw).asArrOrNull?.items?.mapNotNull { it.stringOrNull() } ?: emptyList()

    private fun encodeFacets(facets: Map<String, String>): String =
        cn.edu.haut.campus.core.model.json.Json.canonical(
            JsonValue.Obj(facets.mapValues { (_, value) -> JsonValue.Str(value) })
        )

    private fun decodeFacets(raw: String): Map<String, String> =
        cn.edu.haut.campus.core.model.json.Json.parse(raw).asObjOrNull?.fields?.mapValues { (_, value) ->
            value.stringOrNull() ?: ""
        } ?: emptyMap()

    private data class SearchSql(
        val selectSql: String,
        val args: List<Any?>
    )

    private data class ClassifiedCandidate(
        val rowId: Long,
        val updatedAtEpochMs: Long,
        val primaryChannel: SearchHitChannel,
        val matchedChannels: Set<SearchHitChannel>,
        val courseEvidence: CourseSearchEvidence?,
        val examTime: ExamSearchTime?,
    ) {
        fun isAfter(cursor: SearchCursor): Boolean = when {
            primaryChannel != cursor.channel -> primaryChannel.ordinal > cursor.channel.ordinal
            updatedAtEpochMs != cursor.updatedAtEpochMs -> updatedAtEpochMs < cursor.updatedAtEpochMs
            else -> rowId > cursor.rowId
        }
    }

    private data class ExamSearchTime(val anchor: Instant?, val dateOnly: Boolean)

    private data class ChannelMatch(
        val primaryChannel: SearchHitChannel,
        val matchedChannels: Set<SearchHitChannel>,
    )
}
