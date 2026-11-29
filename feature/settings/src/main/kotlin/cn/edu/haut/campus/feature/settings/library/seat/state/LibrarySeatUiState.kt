package cn.edu.haut.campus.feature.settings.library.seat.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.LibrarySeatPagePlans
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/** 图书馆选座/抢座页外部数据不可变渲染快照。 */
@Immutable
data class LibrarySeatUiState(
    val matrix: SettingsUiMatrix = SettingsUiMatrix.Content,
    val planScope: LibrarySeatPlanScope? = null,
    val planSnapshot: LibrarySeatPlanSnapshot? = null
) {
    internal val confirmedPlans: LibrarySeatPlanSnapshot?
        get() = planSnapshot?.takeIf { it.scope == planScope }
}

@Immutable
data class LibrarySeatPlanScope(
    val schoolOwner: LibrarySeatSessionOwner?
) {
    companion object {
        internal fun from(
            owner: LibrarySeatSessionOwner?,
            prefs: AppPreferencesState
        ): LibrarySeatPlanScope? {
            if (prefs.academicReauthenticationRequired ||
                prefs.hasSavedCredentials != (owner != null) ||
                prefs.savedStudentId?.trim().orEmpty() != owner?.studentNo.orEmpty()
            ) return null
            return LibrarySeatPlanScope(owner)
        }
    }
}

@Immutable
data class LibrarySeatPlanSnapshot(
    val scope: LibrarySeatPlanScope,
    val data: LibrarySeatPagePlans
)
