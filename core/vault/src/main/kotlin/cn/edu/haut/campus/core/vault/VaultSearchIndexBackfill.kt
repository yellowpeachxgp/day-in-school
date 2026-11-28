package cn.edu.haut.campus.core.vault

import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.SchoolAccountScope

data class SearchIndexBackfillReport(
    val contributorDocumentCount: Int,
    val rebuiltFts: Boolean,
    val integrity: SearchIndexIntegrity,
)

/**
 * Vault 既有行的幂等索引回填器。
 *
 * 它只 upsert 已注册 contributor 的投影，绝不删除 search_docs：课程资料等尚未注册为全量
 * contributor 的领域不会因修复学业/日程索引而被抹掉。重复执行时 RoomSearchIndex 的语义级
 * 幂等比较会跳过未变化文档，避免打开 UI 就重写整表或刷新 updatedAt 排序。
 */
class VaultSearchIndexBackfill(
    private val database: HautDatabase,
    private val searchIndex: RoomSearchIndex = RoomSearchIndex(database),
    contributors: List<SearchIndexContributor>? = null,
) {
    private val contributors = contributors ?: defaultContributors(database)

    suspend fun backfill(scope: SchoolAccountScope): SearchIndexBackfillReport = database.withTransaction {
        var count = 0
        contributors.forEach { contributor ->
            contributor.fullRebuild(scope).forEach { document ->
                require(document.ref.scope == scope) { "backfill contributor 返回跨 scope 文档: " + contributor.type }
                require(document.type == contributor.type) { "backfill contributor 返回类型不一致文档: " + contributor.type }
                searchIndex.upsert(document)
                count++
            }
        }
        var integrity = searchIndex.verifyIntegrity()
        var rebuilt = false
        if (!integrity.isConsistent) {
            database.vaultDao().rebuildSearchFts()
            rebuilt = true
            integrity = searchIndex.verifyIntegrity()
        }
        if (!integrity.isConsistent) {
            throw IllegalStateException("search backfill 后 FTS 计数仍不一致: " + integrity)
        }
        SearchIndexBackfillReport(
            contributorDocumentCount = count,
            rebuiltFts = rebuilt,
            integrity = integrity,
        )
    }

    companion object {
        fun defaultContributors(database: HautDatabase): List<SearchIndexContributor> = listOf(
            CourseSearchIndexContributor(database),
            GradeAttemptSearchIndexContributor(database),
            ExamScheduleSearchIndexContributor(database),
            PersonalEventSearchIndexContributor(database),
        )
    }
}
