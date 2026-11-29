package cn.edu.haut.campus.feature.search

import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.automationEntityWritePort
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.vault.CampusSearch
import cn.edu.haut.campus.core.vault.ChangeJournal
import cn.edu.haut.campus.core.vault.RoomSearchIndex
import cn.edu.haut.campus.core.vault.VaultSearchIndexBackfill
import java.time.ZoneId

/** 全局搜索页运行边界：只读复用 Vault FTS 与 ChangeJournal；不接触 DAO、outbox 或任意 facade 写能力。 */
internal class GlobalSearchRuntime(
    val campusSearch: CampusSearch,
    val changeJournal: ChangeJournal?,
    val scope: SchoolAccountScope,
    val zone: ZoneId,
    val knowledgeNavigationAvailable: Boolean,
    val backfillIndex: suspend () -> Unit,
)

internal fun createVaultGlobalSearchRuntime(
    activeSession: ActiveSession,
    knowledgeNavigationAvailable: Boolean,
): GlobalSearchRuntime {
    val repository = activeSession.repository
    val database = repository.currentAccountDatabase
    val scope = repository.currentAccountScope
    val searchIndex = RoomSearchIndex(database, scheduleZone = repository.timeZone)
    val backfill = VaultSearchIndexBackfill(database = database, searchIndex = searchIndex)
    return GlobalSearchRuntime(
        campusSearch = searchIndex,
        changeJournal = repository.automationEntityWritePort as? ChangeJournal,
        scope = scope,
        zone = repository.timeZone,
        knowledgeNavigationAvailable = knowledgeNavigationAvailable,
        backfillIndex = { backfill.backfill(scope) },
    )
}
