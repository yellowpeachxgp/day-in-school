package cn.edu.haut.campus.core.vault

import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.SchoolAccountScope

data class SearchIndexBackfillReport(
    val contributorDocumentCount: Int,
    val skippedNewerIndexCount: Int,
    val rebuiltFts: Boolean,
    val integrity: SearchIndexIntegrity,
    val skippedMissingSourceCount: Int = 0,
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
    private val clock: () -> java.time.Instant = java.time.Instant::now,
) {
    private val contributors = contributors ?: defaultContributors(database)
    private val sources = listOf(
        CourseEntitySnapshotStore(database),
        GradeAttemptSnapshotStore(database),
        ExamScheduleSnapshotStore(database),
        PersonalEventSnapshotStore(database, searchIndex),
    ).associateBy { it.type }

    suspend fun backfill(scope: SchoolAccountScope): SearchIndexBackfillReport {
        // 不持有跨全量行的长事务：单行 upsert 与 FTS trigger 已原子一致，部分回填也可在下次打开页面继续；
        // 这样符合 R01 的异步/分批 rebuild 方向，避免打开 UI 时长时间锁住账号库。
        val snapshotStartedAtEpochMs = clock().toEpochMilli()
        var count = 0
        var skippedNewer = 0
        var skippedMissing = 0
        contributors.forEach { contributor ->
            contributor.fullRebuild(scope).forEach { document ->
                require(document.ref.scope == scope) { "backfill contributor 返回跨 scope 文档: " + contributor.type }
                require(document.type == contributor.type) { "backfill contributor 返回类型不一致文档: " + contributor.type }
                val source = sources[contributor.type]
                when (searchIndex.backfillDocument(document, snapshotStartedAtEpochMs) {
                    if (source == null) document else source.projectSearchDocument(document.ref)
                }) {
                    RoomSearchIndex.BackfillWrite.APPLIED -> Unit
                    RoomSearchIndex.BackfillWrite.NEWER_INDEX -> skippedNewer++
                    RoomSearchIndex.BackfillWrite.MISSING_SOURCE -> skippedMissing++
                }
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
        return SearchIndexBackfillReport(
            contributorDocumentCount = count,
            skippedNewerIndexCount = skippedNewer,
            skippedMissingSourceCount = skippedMissing,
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
