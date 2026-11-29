package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/**
 * LibraryBooking 拆分期运行时端口。
 * preferencesFlow、会话门禁、测试传输钩子、repoScope 与云同步回连仍由兼容外观持有；
 * 预约创建/执行片段逐次现读同一实例，保持搬迁前触发与回连时序。
 */
internal interface LibraryBookingRuntimePort {
    val preferencesFlow: Flow<AppPreferencesState>

    /** 门面同一 CoroutineScope：后台 syncWithCampusCloud 火后即忘顺序不得改变。 */
    val repoScope: CoroutineScope

    val isSessionActive: Boolean

    /** 当前 Profile 会话世代；闹钟 PendingIntent 必须绑定它，账号切换后旧唤醒 fail-closed。 */
    val activeSessionGeneration: Long?

    fun requireActiveSession()

    fun cloudHttpTransportForTest(): CloudHttpTransportForTest?

    suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult>
}

/** 预约请求跨挂起边界时的所有权。即使未绑定云账号也保留擦除世代。 */
internal data class LibraryBookingOwner(
    val profileId: String,
    val sessionGeneration: Long,
    val credentialAccountId: String?,
    val studentId: String,
    val cloudGeneration: Long,
    val cloudSession: CampusRepository.CloudIdentitySessionSnapshot?
) {
    fun owns(plan: LibraryBookingPlanEntity, schoolId: String): Boolean {
        if (plan.schoolId != schoolId || plan.ownerStudentId?.trim().orEmpty() != studentId) return false
        val cloudOwner = plan.ownerCloudUserId?.trim().orEmpty()
        return if (plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName || cloudOwner.isNotEmpty()) {
            cloudOwner.isNotEmpty() && cloudOwner == cloudSession?.cloudUserId?.trim()
        } else {
            true
        }
    }
}
