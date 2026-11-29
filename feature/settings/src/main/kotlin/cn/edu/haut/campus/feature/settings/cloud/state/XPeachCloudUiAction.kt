package cn.edu.haut.campus.feature.settings.cloud.state

import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.CloudUnlinkConfirmation
import cn.edu.haut.campus.core.database.CloudUnlinkResult
import cn.edu.haut.campus.core.database.InstalledExtensionPluginEntity

/** 云账号与扩展页用户动作面；不包含任何手填安装入口。 */
interface XPeachCloudUiAction {
    val profileId: String
    fun isCurrentProfileSession(): Boolean
    suspend fun ensureDefaultReferencePluginsInstalled()
    suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult>
    suspend fun refreshXpeachWalletBalance(): Double?
    suspend fun captureCloudLoginScope(): CloudLoginScope
    suspend fun saveVerifiedXpeachCloudAccount(
        profile: XpeachCloudAccountProfile, expected: CloudLoginScope
    ): CloudIdentityBindingEntity
    suspend fun prepareCloudUnlink(expectedCloudUserId: String): CloudUnlinkConfirmation
    suspend fun unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation: CloudUnlinkConfirmation): CloudUnlinkResult
    suspend fun verifyPendingCloudUnlink(): CloudUnlinkResult
    suspend fun reconfirmAndRestoreCloudBookingPlans(): Result<CloudSyncSnapshotResult>
    suspend fun upsertExtensionPlugin(entity: InstalledExtensionPluginEntity)
    suspend fun removeExtensionPlugin(pluginId: String)
}
