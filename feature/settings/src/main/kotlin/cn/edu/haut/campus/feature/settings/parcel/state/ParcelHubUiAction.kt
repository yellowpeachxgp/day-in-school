package cn.edu.haut.campus.feature.settings.parcel.state

import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.campusservices.XiaomiApiSimpleResult
import cn.edu.haut.campus.core.campusservices.XiaomiTrackPoint
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.ParcelPickupResult
import cn.edu.haut.campus.core.database.ParcelPickupUndo
import cn.edu.haut.campus.core.database.ParcelSyncResult
import cn.edu.haut.campus.core.database.ParcelSyncSource
import cn.edu.haut.campus.core.database.StationPickup

/** 快递聚合页用户动作面。 */
interface ParcelHubUiAction {
    suspend fun ensureDefaultReferencePluginsInstalled()
    fun getXiaomiAccounts(): List<XiaomiAccountCredential>
    suspend fun markParcelPickedUp(parcelId: String): ParcelPickupResult
    suspend fun deleteParcelById(parcelId: String)
    fun takePickupConfirmation(): StationPickup?
    suspend fun markAllStationParcelsPickedUp(selection: StationPickup): ParcelPickupResult
    suspend fun undoParcelPickup(receipt: ParcelPickupUndo): ParcelPickupResult
    suspend fun upsertParcelItemFromInput(
        trackingNumberRaw: String,
        carrierName: String = "校园快递",
        providerId: String = "parcel.manual",
        pickupCodeInput: String? = null,
        stationNameInput: String? = null,
        itemTitleInput: String? = null,
        rawNotificationText: String? = null
    ): Result<ParcelItemEntity>
    suspend fun saveXiaomiAccountFromWebLogin(
        token: String,
        cUserId: String,
        accountId: String,
        detectedPhones: List<String>
    ): Result<XiaomiAccountCredential>
    suspend fun removeXiaomiAccount(accountIdOrId: String)
    suspend fun refreshParcelSource(source: ParcelSyncSource): ParcelSyncResult
    suspend fun sendXiaomiPhoneVerificationCode(
        accountIdOrId: String,
        phone: String
    ): Result<XiaomiApiSimpleResult>
    suspend fun verifyAndBindXiaomiPhone(
        accountIdOrId: String,
        phone: String,
        verificationCode: String
    ): Result<XiaomiAccountCredential>
    suspend fun addXiaomiPhoneDirectly(
        accountIdOrId: String,
        phone: String
    ): Result<XiaomiAccountCredential>
    suspend fun unbindXiaomiPhone(
        accountIdOrId: String,
        phone: String
    ): Result<XiaomiAccountCredential>
    suspend fun fetchXiaomiParcelDetail(parcelId: String): Result<List<XiaomiTrackPoint>>
}
