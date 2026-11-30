package cn.edu.haut.campus.feature.settings.library.seat.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.LibrarySeatPagePlans
import cn.edu.haut.campus.core.database.LibrarySeatCloudScope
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
    val schoolOwner: LibrarySeatSessionOwner?,
    val cloud: LibrarySeatCloudScope
) {
    companion object {
        internal fun from(
            owner: LibrarySeatSessionOwner?,
            prefs: AppPreferencesState,
            cloud: LibrarySeatCloudScope
        ): LibrarySeatPlanScope? {
            if (prefs.academicReauthenticationRequired ||
                prefs.hasSavedCredentials != (owner != null) ||
                prefs.savedStudentId?.trim().orEmpty() != owner?.studentNo.orEmpty() ||
                (owner != null && owner.profileId != cloud.profileId)
            ) return null
            return LibrarySeatPlanScope(owner, cloud)
        }
    }
}

@Immutable
data class LibrarySeatPlanSnapshot(
    val scope: LibrarySeatPlanScope,
    val data: LibrarySeatPagePlans
)

internal fun LibrarySeatSessionState.verifiedSchoolOwner(): LibrarySeatSessionOwner? =
    (this as? LibrarySeatSessionState.Authenticated)?.snapshot?.let { snapshot ->
        snapshot.owner?.takeIf { it.studentNo == snapshot.userInfo.userNo.trim() }
    }
