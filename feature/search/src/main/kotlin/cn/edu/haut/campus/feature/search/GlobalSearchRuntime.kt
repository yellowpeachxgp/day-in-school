package cn.edu.haut.campus.feature.search

import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.automationEntityWritePort
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.vault.CampusSearch
import cn.edu.haut.campus.core.vault.ChangeJournal
import cn.edu.haut.campus.core.vault.RoomSearchIndex
import java.time.ZoneId

/** 全局搜索页运行边界：只读复用 Vault FTS 与 ChangeJournal；不接触 DAO、outbox 或任意 facade 写能力。 */
internal class GlobalSearchRuntime(
    val campusSearch: CampusSearch,
    val changeJournal: ChangeJournal?,
    val scope: SchoolAccountScope,
    val zone: ZoneId,
    val knowledgeNavigationAvailable: Boolean,
)

internal fun createVaultGlobalSearchRuntime(
    activeSession: ActiveSession,
    knowledgeNavigationAvailable: Boolean,
): GlobalSearchRuntime {
    val repository = activeSession.repository
    val database = repository.currentAccountDatabase
    return GlobalSearchRuntime(
        campusSearch = RoomSearchIndex(database),
        changeJournal = repository.automationEntityWritePort as? ChangeJournal,
        scope = repository.currentAccountScope,
        zone = repository.timeZone,
        knowledgeNavigationAvailable = knowledgeNavigationAvailable,
    )
}
