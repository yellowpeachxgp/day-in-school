package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.room.withTransaction
import cn.edu.haut.campus.core.campusservices.ParcelHubEngine
import cn.edu.haut.campus.core.campusservices.ParcelLifecycleStatus
import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.campusservices.XiaomiAccountSecureVault
import cn.edu.haut.campus.core.campusservices.XiaomiApiSimpleResult
import cn.edu.haut.campus.core.campusservices.XiaomiExpressApi
import cn.edu.haut.campus.core.campusservices.XiaomiExpressDetailDto
import cn.edu.haut.campus.core.campusservices.XiaomiExpressParcelDto
import cn.edu.haut.campus.core.campusservices.XiaomiPassportClient
import cn.edu.haut.campus.core.campusservices.XiaomiSyncSummary
import cn.edu.haut.campus.core.campusservices.XiaomiTrackPoint
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

/**
 * ParcelHub 拆分期运行时端口。
 * 云同步编排仍由兼容外观的 Cloud/Sync 后续批次所有者提供；本批只保留原有异步触发时序。
 */
internal interface ParcelHubRuntimePort {
    val identity: CloudIdentityRepository
    val wiper: ProfileDataWiper
    fun launchCloudSync()
}

/**
 * 快递聚合、取件码解析合并、手动取件状态与小米智能助理账号/手机号绑定。
 * 实现从 CampusRepository 兼容门面逐字迁入；Room schema、通知原因与云同步触发时序保持不变。
 */
class ParcelHubRepository internal constructor(
    private val environment: CampusRepositoryEnvironment,
    private val appContext: Context,
    private val xiaomiAccountVault: XiaomiAccountSecureVault,
    private val runtimePort: ParcelHubRuntimePort
) {
    private val cloudAndParcelDao = environment.database.cloudAndParcelDao()

    private suspend fun notifyScheduleOrPolicyChanged(reason: String) {
        environment.notifyScheduleOrPolicyChanged(reason)
    }

    // --- Parcel Hub (Multi-Source Express Aggregation, OTP Filter & Provenance Merge) ---
    val parcelItemsFlow: Flow<List<ParcelItemEntity>> by lazy {
        combine(cloudAndParcelDao.observeParcelItems(), runtimePort.identity.cloudBindingProjection) { rows, projection ->
            if (projection.blocked) emptyList() else rows.filter { it.visibleToParcelAccount(projection.binding?.cloudUserId) }
        }
    }

    val parcelSourceConnectionsFlow: Flow<List<ParcelSourceConnectionEntity>> =
        cloudAndParcelDao.observeParcelSourceConnections().withCurrentParcelPermissions()

    suspend fun upsertParcelItemFromInput(
        trackingNumberRaw: String,
        carrierName: String = "校园快递",
        providerId: String = "parcel.manual",
        pickupCodeInput: String? = null,
        stationNameInput: String? = null,
        itemTitleInput: String? = null,
        rawNotificationText: String? = null
    ): Result<ParcelItemEntity> = runCatching {
        val spec = ParcelHubEngine.enforceProviderAuthority(providerId)
        if (!spec.allowClientImport) throw SecurityException("此快递来源不支持录入")
        require(providerId != ParcelHubEngine.NOTIFICATION || ParcelHubEngine.resolvePickupCodeFromText(rawNotificationText) != null) {
            "未能安全识别取件码，请清空通知后手动填写"
        }
        val normalizedTracking = ParcelHubEngine.normalizeTrackingNumber(trackingNumberRaw)
        val extracted = ParcelHubEngine.resolvePickupCodeFromText(rawNotificationText)
        val effectivePickup = pickupCodeInput.cleanNullableLiteral() ?: extracted?.pickupCode.cleanNullableLiteral()
        val effectiveStation = stationNameInput.cleanNullableLiteral() ?: extracted?.stationName.cleanNullableLiteral()
        val effectiveTitle = itemTitleInput.cleanNullableLiteral()
        val now = System.currentTimeMillis()

        val bindingAtInput = runtimePort.identity.cloudBindingProjection.first()
        val entity = runtimePort.identity.parcelTransaction { current ->
            val owner = current.binding?.cloudUserId
            check(!current.blocked && bindingAtInput == current) { "云账号已变化，请重新录入" }
            val existing = cloudAndParcelDao.getParcelByTrackingNumber(normalizedTracking)
            check(existing == null || existing.visibleToParcelAccount(owner)) {
                "已有同号运单归属其他账号，请切回原账号核对"
            }
            val cleanExistingPickup = existing?.pickupCode.cleanNullableLiteral()
            val mergedPickup = effectivePickup ?: cleanExistingPickup
            val nextStatus = when {
                existing?.isPickedUpUi() == true -> existing.status
                effectivePickup != null -> ParcelLifecycleStatus.READY_FOR_PICKUP.wireName
                else -> existing?.status.cleanNullLiteral(ParcelLifecycleStatus.IN_TRANSIT.wireName)
            }

            val cleanCarrier = carrierName.cleanNullLiteral(existing?.carrierName.cleanNullLiteral("校园快递"))
            val entity = ParcelItemEntity(
                id = existing?.id ?: "prc_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                trackingNumber = normalizedTracking,
                carrierCode = cleanCarrier.uppercase().take(8),
                carrierName = cleanCarrier,
                status = nextStatus,
                pickupCode = mergedPickup,
                stationName = effectiveStation ?: existing?.stationName.cleanNullableLiteral(),
                itemTitle = effectiveTitle ?: existing?.itemTitle.cleanNullableLiteral(),
                estimatedDeliveryText = when (nextStatus) {
                    ParcelLifecycleStatus.READY_FOR_PICKUP.wireName -> "已到达驿站/快递柜，请凭取件码取件"
                    ParcelLifecycleStatus.PICKED_UP.wireName -> existing?.estimatedDeliveryText ?: "已取件"
                    else -> "运输中，预计 1-2 日送达校园驿站"
                },
                sourcesJson = """[{"provider_id":"${spec.providerId}","priority":${spec.sourcePriority}}]""",
                fieldProvenanceJson = org.json.JSONObject().put("provider_id", spec.providerId)
                    .put("updated_at", now).withParcelOwner(existing, owner),
                checkpointsJson = existing?.checkpointsJson ?: "[]",
                createdAtEpochMillis = existing?.createdAtEpochMillis ?: now,
                updatedAtEpochMillis = now
            )
            cloudAndParcelDao.upsertParcelItem(entity)
            entity
        }
        notifyScheduleOrPolicyChanged("PARCEL_UPSERTED")
        runtimePort.launchCloudSync()
        entity
    }

    internal val refresh = ParcelRefresh(environment.preferences)
    val syncHistory = refresh.history

    internal suspend fun clearLocalParcelActions() {
        pendingPickup.set(null)
        pickups.clearUndo()
        refresh.clear()
    }

    private val pickups = ParcelPickupStore(environment.database) { runtimePort.identity }
    val pickupUndo = pickups.undo

    // 今日卡片只传站名。在本档案的快递中心逐件确认，导航本身不写入。
    private val pendingPickup = AtomicReference<StationPickup?>()
    fun requestPickupConfirmation(selection: StationPickup?) = pendingPickup.set(selection)
    fun takePickupConfirmation(): StationPickup? = pendingPickup.getAndSet(null)

    suspend fun markParcelPickedUp(parcelId: String): ParcelPickupResult =
        reportPickup(pickups.markOne(parcelId), "PARCEL_PICKED_UP")

    suspend fun markAllStationParcelsPickedUp(selection: StationPickup): ParcelPickupResult =
        reportPickup(pickups.markBatch(selection), "PARCEL_STATION_BATCH_PICKED_UP")

    suspend fun undoParcelPickup(receipt: ParcelPickupUndo): ParcelPickupResult =
        reportPickup(pickups.undo(receipt), "PARCEL_PICKUP_UNDONE")

    private suspend fun reportPickup(result: ParcelPickupResult, reason: String): ParcelPickupResult {
        if (result.updatedCount > 0) {
            notifyScheduleOrPolicyChanged(reason)
            runtimePort.launchCloudSync()
        }
        return result
    }

    suspend fun deleteParcelById(parcelId: String) {
        val deleted = runtimePort.identity.parcelTransaction { current ->
            if (current.blocked) return@parcelTransaction false
            val row = cloudAndParcelDao.getParcelById(parcelId) ?: return@parcelTransaction false
            if (!row.visibleToParcelAccount(current.binding?.cloudUserId)) return@parcelTransaction false
            cloudAndParcelDao.deleteParcelItemById(parcelId)
            true
        }
        if (!deleted) return
        notifyScheduleOrPolicyChanged("PARCEL_DELETED")
    }

    // --- Xiaomi Smart Assistant Account, Phone Number SMS Binding & Express Sync ---
    fun getXiaomiAccounts(): List<XiaomiAccountCredential> =
        xiaomiAccountVault.readAccounts().map { account ->
            if (ParcelHubEngine.xiaomiSyncAvailable) account
            else account.copy(enabled = false, token = "", cUserId = "", oaid = "", vaid = "")
        }

    suspend fun saveXiaomiAccountFromWebLogin(
        token: String,
        cUserId: String,
        accountId: String,
        detectedPhones: List<String>
    ): Result<XiaomiAccountCredential> = withContext(Dispatchers.IO) {
        runCatching {
            ParcelHubEngine.requireXiaomiSync()
            require(token.isNotBlank()) { "小米 serviceToken 不能为空" }
            val effectiveAccountId = accountId.trim().ifBlank { cUserId.trim() }
            require(effectiveAccountId.isNotBlank()) { "小米账号标识不能为空" }
            val oaid = XiaomiExpressApi.resolveOaid(appContext, effectiveAccountId)
            val vaid = XiaomiExpressApi.resolveVaid(appContext, effectiveAccountId)
            val credId = "xiaomi_$effectiveAccountId"
            val cleanPhones = detectedPhones
                .map { it.trim() }
                .filter { XiaomiPassportClient.isValidMainlandPhone(it) }
                .distinct()
            val list = xiaomiAccountVault.upsertAccount(
                XiaomiAccountCredential(
                    id = credId,
                    label = "小米账号",
                    token = token.trim(),
                    cUserId = cUserId.trim().ifBlank { effectiveAccountId },
                    accountId = effectiveAccountId,
                    oaid = oaid,
                    vaid = vaid,
                    phones = cleanPhones,
                    enabled = true,
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
            val saved = list.first { it.id == credId || it.accountId == effectiveAccountId }
            cloudAndParcelDao.upsertParcelSourceConnection(
                ParcelSourceConnectionEntity(
                    id = saved.id,
                    providerId = ParcelHubEngine.XIAOMI,
                    accountAlias = "${saved.label} · ${saved.maskedPhonesSummary}",
                    authorityStatus = ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX.getValue(ParcelHubEngine.XIAOMI).authorityStatus.name,
                    status = "ACTIVE",
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
            saved
        }
    }

    suspend fun sendXiaomiPhoneVerificationCode(
        accountIdOrId: String,
        phone: String
    ): Result<XiaomiApiSimpleResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cred = xiaomiAccountVault.readAccounts()
                .firstOrNull { it.id == accountIdOrId || it.accountId == accountIdOrId }
                ?: throw IllegalStateException("未找到对应的小米登录账号，请先完成小米账号登录")
            XiaomiExpressApi.sendVerificationCode(appContext, cred, phone)
        }
    }

    suspend fun verifyAndBindXiaomiPhone(
        accountIdOrId: String,
        phone: String,
        verificationCode: String
    ): Result<XiaomiAccountCredential> = withContext(Dispatchers.IO) {
        runCatching {
            ParcelHubEngine.requireXiaomiSync()
            val cleanPhone = phone.trim()
            require(XiaomiPassportClient.isValidMainlandPhone(cleanPhone)) {
                "请输入有效的 11 位中国大陆手机号"
            }
            require(verificationCode.trim().isNotEmpty()) {
                "请输入短信验证码"
            }
            val cred = xiaomiAccountVault.readAccounts()
                .firstOrNull { it.id == accountIdOrId || it.accountId == accountIdOrId }
                ?: throw IllegalStateException("未找到对应的小米登录账号")
            val checkRes = XiaomiExpressApi.checkVerificationCode(
                appContext,
                cred,
                cleanPhone,
                verificationCode.trim()
            )
            if (!checkRes.ok) {
                throw IllegalStateException("验证码校验失败: ${checkRes.message}")
            }
            val nextPhones = (cred.phones + cleanPhone).distinct()
            val bindRes = XiaomiExpressApi.bindPhone(
                appContext,
                cred,
                cleanPhone,
                nextPhones,
                bind = true
            )
            if (!bindRes.ok) {
                throw IllegalStateException("绑定手机号失败: ${bindRes.message}")
            }
            val updated = xiaomiAccountVault.updateAccountPhones(cred.id, nextPhones)
                ?: throw IllegalStateException("更新本地手机号列表失败")
            cloudAndParcelDao.upsertParcelSourceConnection(
                ParcelSourceConnectionEntity(
                    id = updated.id,
                    providerId = ParcelHubEngine.XIAOMI,
                    accountAlias = "${updated.label} · ${updated.maskedPhonesSummary}",
                    authorityStatus = ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX.getValue(ParcelHubEngine.XIAOMI).authorityStatus.name,
                    status = "ACTIVE",
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
            updated
        }
    }

    suspend fun addXiaomiPhoneDirectly(
        accountIdOrId: String,
        phone: String
    ): Result<XiaomiAccountCredential> = withContext(Dispatchers.IO) {
        runCatching {
            ParcelHubEngine.requireXiaomiSync()
            val cleanPhone = phone.trim()
            require(XiaomiPassportClient.isValidMainlandPhone(cleanPhone)) {
                "请输入有效的 11 位中国大陆手机号"
            }
            val cred = xiaomiAccountVault.readAccounts()
                .firstOrNull { it.id == accountIdOrId || it.accountId == accountIdOrId }
                ?: throw IllegalStateException("未找到对应的小米登录账号")
            val nextPhones = (cred.phones + cleanPhone).distinct()
            runCatching {
                XiaomiExpressApi.bindPhone(appContext, cred, cleanPhone, nextPhones, bind = true)
            }
            val updated = xiaomiAccountVault.updateAccountPhones(cred.id, nextPhones)
                ?: throw IllegalStateException("保存收件手机号失败")
            cloudAndParcelDao.upsertParcelSourceConnection(
                ParcelSourceConnectionEntity(
                    id = updated.id,
                    providerId = ParcelHubEngine.XIAOMI,
                    accountAlias = "${updated.label} · ${updated.maskedPhonesSummary}",
                    authorityStatus = ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX.getValue(ParcelHubEngine.XIAOMI).authorityStatus.name,
                    status = "ACTIVE",
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
            updated
        }
    }

    suspend fun unbindXiaomiPhone(
        accountIdOrId: String,
        phone: String
    ): Result<XiaomiAccountCredential> = withContext(Dispatchers.IO) {
        runCatching {
            ParcelHubEngine.requireXiaomiSync()
            val cleanPhone = phone.trim()
            val cred = xiaomiAccountVault.readAccounts()
                .firstOrNull { it.id == accountIdOrId || it.accountId == accountIdOrId }
                ?: throw IllegalStateException("未找到对应的小米登录账号")
            val remaining = cred.phones.filterNot { it == cleanPhone }
            runCatching {
                XiaomiExpressApi.bindPhone(appContext, cred, cleanPhone, remaining, bind = false)
            }
            val updated = xiaomiAccountVault.updateAccountPhones(cred.id, remaining)
                ?: throw IllegalStateException("解绑手机号更新失败")
            cloudAndParcelDao.upsertParcelSourceConnection(
                ParcelSourceConnectionEntity(
                    id = updated.id,
                    providerId = ParcelHubEngine.XIAOMI,
                    accountAlias = "${updated.label} · ${updated.maskedPhonesSummary}",
                    authorityStatus = ParcelHubEngine.PROVIDER_AUTHORITY_MATRIX.getValue(ParcelHubEngine.XIAOMI).authorityStatus.name,
                    status = "ACTIVE",
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
            updated
        }
    }

    suspend fun removeXiaomiAccount(accountIdOrId: String) = withContext(Dispatchers.IO) {
        val current = xiaomiAccountVault.readAccounts()
            .firstOrNull { it.id == accountIdOrId || it.accountId == accountIdOrId }
        xiaomiAccountVault.removeAccount(accountIdOrId)
        if (current != null) {
            cloudAndParcelDao.deleteParcelSourceConnection(current.id)
        } else {
            cloudAndParcelDao.deleteParcelSourceConnection(accountIdOrId)
        }
    }

    suspend fun syncXiaomiExpressPackages(): Result<XiaomiSyncSummary> =
        syncXiaomiParcels(checkSession = {}).onSuccess { runtimePort.launchCloudSync() }

    internal suspend fun syncXiaomiParcels(
        checkSession: () -> Unit,
        fetch: suspend (XiaomiAccountCredential) -> List<XiaomiExpressParcelDto> = { XiaomiExpressApi.fetchExpressList(appContext, it) }
    ): Result<XiaomiSyncSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val wipe = runtimePort.wiper.wipeState.value
            check(wipe.allowsAccess) { "当前档案清除未完成，已暂停同步" }
            val accounts = xiaomiAccountVault.readAccounts().filter { it.enabled }
            if (accounts.isEmpty()) {
                throw ParcelSourceUnbound("尚未登录小米账号，请先点击「手机号/扫码登录小米账号」")
            }
            val activeWithPhones = accounts.filter { it.phones.isNotEmpty() }
            if (activeWithPhones.isEmpty()) {
                throw ParcelSourceUnbound("已登录小米账号，但尚未绑定收件手机号。请点击「绑定/管理收件手机号」添加手机号后再同步")
            }
            // 先完成全部请求再开事务，第二个账号失败时不会留下半批数据。
            val requested = cloudAndParcelDao.getParcelItemsSnapshot().associateBy { it.trackingNumber }
            val batches = activeWithPhones.map { account ->
                check(runtimePort.wiper.wipeState.value == wipe) { "档案已变化，已暂停同步" }
                checkSession()
                currentCoroutineContext().ensureActive()
                account to fetch(account)
            }
            checkSession()
            check(xiaomiAccountVault.readAccounts().filter { it.enabled && it.phones.isNotEmpty() } == activeWithPhones) {
                "小米绑定已变更，请重新同步"
            }
            var totalFetched = 0
            var addedCount = 0
            var readyCount = 0
            runtimePort.wiper.withProfileDataAccess(wipe.generation, requireConfiguration = false) {
                environment.database.withTransaction {
                    val now = System.currentTimeMillis()
                    for ((cred, remoteItems) in batches) {
                        for (dto in remoteItems) {
                            val normalizedTracking = runCatching {
                                ParcelHubEngine.normalizeTrackingNumber(dto.mailNo)
                            }.getOrElse { dto.mailNo.trim().uppercase() }
                            totalFetched++
                            val existing = cloudAndParcelDao.getParcelByTrackingNumber(normalizedTracking)
                            // 回包期间可能已标记、撤销、删除或重新录入。即使状态相同也须复核整行版本。
                            if (existing != requested[normalizedTracking]) continue
                            check(existing == null || existing.visibleToParcelAccount(null)) { "同号运单来自云账号，已保留原记录" }
                            val priorSource = existing?.let { org.json.JSONObject(it.fieldProvenanceJson).optString("xiaomi_account_id") }
                            check(priorSource.isNullOrBlank() || priorSource == cred.id) { "同号运单来自另一物流账号，请核对来源" }
                            val mergedPickup = dto.pickupCode.cleanNullableLiteral() ?: existing?.pickupCode.cleanNullableLiteral()
                            val mergedStation = dto.stationName.cleanNullableLiteral()
                                ?: existing?.stationName.cleanNullableLiteral()
                            val effectiveStatus = existing.mergeParcelStatus(dto.lifecycleStatus)
                            if (effectiveStatus == ParcelLifecycleStatus.READY_FOR_PICKUP.wireName) {
                                readyCount++
                            }
                            val checkpointsArr = org.json.JSONArray()
                            for (pt in dto.checkpoints) {
                                checkpointsArr.put(
                                    org.json.JSONObject()
                                        .put("desc", pt.desc.cleanNullLiteral())
                                        .put("time", pt.time.cleanNullLiteral())
                                )
                            }
                            val provenanceObj = org.json.JSONObject()
                                .put("provider_id", "parcel.xiaomi.personal-assistant")
                                .put("xiaomi_account_id", cred.id)
                                .put("cp_code", dto.cpCode.cleanNullLiteral())
                                .put("provider", dto.provider.cleanNullLiteral())
                                .put("state_num", dto.stateNum)
                                .put("latest_time", dto.latestTime.cleanNullLiteral())
                                .put("phone", dto.phone.cleanNullableLiteral() ?: cred.phones.firstOrNull().orEmpty())
                                .put("query_channel", dto.queryChannel.cleanNullLiteral())
                                .put("updated_at", now)

                            val cleanCompany = dto.companyName.cleanNullLiteral(existing?.carrierName.cleanNullLiteral("校园快递"))
                            val cleanStateLabel = dto.stateName.cleanNullLiteral(dto.lifecycleStatus.label)
                            val entity = ParcelItemEntity(
                                id = existing?.id ?: "prc_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                trackingNumber = normalizedTracking,
                                carrierCode = dto.cpCode.cleanNullLiteral("XIAOMI").uppercase().take(12),
                                carrierName = cleanCompany,
                                status = effectiveStatus,
                                pickupCode = mergedPickup,
                                stationName = mergedStation,
                                itemTitle = existing?.itemTitle.cleanNullableLiteral() ?: "$cleanCompany · $cleanStateLabel",
                                estimatedDeliveryText = dto.latestText.cleanNullLiteral().ifBlank {
                                    if (dto.latestTime.cleanNullLiteral().isNotBlank()) "更新于 ${dto.latestTime.cleanNullLiteral()}" else "来自小米智能助理"
                                },
                                sourcesJson = """[{"provider_id":"parcel.xiaomi.personal-assistant","priority":95,"account":"${cred.id}"}]""",
                                // 第三方账号不自动获得向当前云账号上传的授权。
                                fieldProvenanceJson = provenanceObj.withParcelOwner(existing, null),
                                checkpointsJson = if (checkpointsArr.length() > 0) checkpointsArr.toString() else (existing?.checkpointsJson ?: "[]"),
                                createdAtEpochMillis = existing?.createdAtEpochMillis ?: now,
                                updatedAtEpochMillis = now
                            )
                            cloudAndParcelDao.upsertParcelItem(entity)
                            if (existing == null) addedCount++
                        }
                    }
                    checkSession()
                }
            } ?: error("档案已变化，已停止写入快递")
            val totalPhones = activeWithPhones.sumOf { it.phones.size }
            notifyScheduleOrPolicyChanged("XIAOMI_PARCEL_SYNCED")
            XiaomiSyncSummary(
                accountCount = activeWithPhones.size,
                phoneCount = totalPhones,
                fetchedParcelCount = totalFetched,
                readyPickupCount = readyCount,
                message = "小米快递新增 $addedCount 件，共同步 $totalFetched 件（待取 $readyCount 件）",
                addedParcelCount = addedCount
            )
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun fetchXiaomiParcelDetail(parcelId: String): Result<List<XiaomiTrackPoint>> = withContext(Dispatchers.IO) {
        runCatching {
            val wipe = runtimePort.wiper.wipeState.value
            check(wipe.allowsAccess) { "当前档案清除未完成，已暂停更新物流" }
            val parcel = cloudAndParcelDao.getParcelById(parcelId)
                ?: throw IllegalArgumentException("未找到该包裹记录")
            val prov = runCatching { org.json.JSONObject(parcel.fieldProvenanceJson) }.getOrNull()
            val accountId = prov?.optString("xiaomi_account_id").orEmpty()
            val accounts = xiaomiAccountVault.readAccounts()
            check(parcel.parcelOwner() == null && accountId.isNotBlank()) { "请从原物流账号查看这张运单" }
            val cred = accounts.firstOrNull { it.enabled && (it.id == accountId || it.accountId == accountId) }
                ?: throw IllegalStateException("未找到可用的小米登录账号")
            val detail = XiaomiExpressApi.fetchExpressDetail(
                context = appContext,
                cred = cred,
                mailNo = parcel.trackingNumber,
                cpCode = prov?.optString("cp_code")?.takeIf { it.isNotBlank() } ?: parcel.carrierCode,
                companyName = parcel.carrierName,
                provider = prov?.optString("provider"),
                stateNum = prov?.optInt("state_num", 0) ?: 0,
                latestTime = prov?.optString("latest_time"),
                phone = prov?.optString("phone")?.takeIf { it.isNotBlank() } ?: cred.phones.firstOrNull(),
                queryChannel = prov?.optString("query_channel")
            )
            runtimePort.wiper.withProfileDataAccess(wipe.generation, requireConfiguration = false) {
                applyXiaomiDetail(parcel, detail)
            } ?: error("档案已变化，已停止更新物流")
            detail.points
        }.onFailure { if (it is CancellationException) throw it }
    }

    internal suspend fun applyXiaomiDetail(requested: ParcelItemEntity, detail: XiaomiExpressDetailDto) {
        if (detail.points.isEmpty() || requested.trackingNumber != detail.mailNo) return
        val arr = org.json.JSONArray()
        for (point in detail.points) {
            arr.put(org.json.JSONObject().put("desc", point.desc).put("time", point.time))
        }
        val latest = detail.points.first().desc
        // 历史轨迹里的取件码不能证明本次已经到站。
        val extracted = ParcelHubEngine.resolvePickupCodeFromText(latest)
        environment.database.withTransaction {
            if (cloudAndParcelDao.getParcelById(requested.id) != requested) return@withTransaction
            val observed = detail.lifecycleStatus
            val status = when {
                detail.isReceived || requested.isPickedUpUi() -> ParcelLifecycleStatus.PICKED_UP.wireName
                observed != null -> requested.mergeParcelStatus(observed)
                extracted != null -> ParcelLifecycleStatus.READY_FOR_PICKUP.wireName
                else -> requested.status
            }
            cloudAndParcelDao.upsertParcelItem(
                requested.copy(
                    pickupCode = extracted?.pickupCode ?: requested.pickupCode,
                    stationName = extracted?.stationName ?: requested.stationName,
                    status = status,
                    estimatedDeliveryText = latest,
                    checkpointsJson = arr.toString(),
                    updatedAtEpochMillis = System.currentTimeMillis()
                )
            )
        }
    }
}
