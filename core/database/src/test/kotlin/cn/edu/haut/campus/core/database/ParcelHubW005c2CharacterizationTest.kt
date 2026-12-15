package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import android.security.keystore.KeyGenParameterSpec
import cn.edu.haut.campus.core.campusservices.ParcelLifecycleStatus
import cn.edu.haut.campus.core.campusservices.XiaomiExpressDetailDto
import cn.edu.haut.campus.core.campusservices.XiaomiExpressParcelDto
import cn.edu.haut.campus.core.campusservices.XiaomiTrackPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.campusservices.XiaomiAccountSecureVault
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import javax.crypto.KeyGenerator
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey

/**
 * W0-05-c2 搬迁前特征冻结：Parcel Hub 手动包裹、取件状态流转、
 * 数据源权限 Fail-Closed 与小米账号本地连接元数据。
 * 不访问真实网络、真实小米账号或真实学校账号。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ParcelHubW005c2CharacterizationTest {
    companion object {
        /** 内存 JCE 密钥端口：只替换 Robolectric 缺失的 AndroidKeyStore Provider，不冒充硬件隔离。 */
        val keys = mutableMapOf<String, Key>()
    }

    class TestKeyStore : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?) = keys[alias]
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineGetCreationDate(alias: String) = Date(0)
        override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<out Certificate>?) { keys[alias] = key }
        override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) { error("不支持字节密钥") }
        override fun engineSetCertificateEntry(alias: String, cert: Certificate) { error("不支持证书写入") }
        override fun engineDeleteEntry(alias: String) { keys.remove(alias) }
        override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys)
        override fun engineContainsAlias(alias: String) = keys.containsKey(alias)
        override fun engineSize() = keys.size
        override fun engineIsKeyEntry(alias: String) = keys.containsKey(alias)
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCertificateAlias(cert: Certificate): String? = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
    }

    class TestKeyGenerator : KeyGeneratorSpi() {
        private var alias = ""
        override fun engineInit(random: SecureRandom?) = Unit
        override fun engineInit(size: Int, random: SecureRandom?) = Unit
        override fun engineInit(params: AlgorithmParameterSpec, random: SecureRandom?) {
            alias = (params as KeyGenParameterSpec).keystoreAlias
        }
        override fun engineGenerateKey(): SecretKey =
            KeyGenerator.getInstance("AES", "SunJCE").apply { init(256) }.generateKey().also { keys[alias] = it }
    }

    private val provider = object : Provider("AndroidKeyStore", 1.0, "隔离测试密钥端口") {
        init {
            put("KeyStore.AndroidKeyStore", TestKeyStore::class.java.name)
            put("KeyGenerator.AES", TestKeyGenerator::class.java.name)
        }
    }

    private lateinit var fixture: RepairTestFixture
    private val repo get() = fixture.repository
    private val parcelDao get() = fixture.database.cloudAndParcelDao()

    @Before
    fun setUp() {
        keys.clear()
        Security.addProvider(provider)
        fixture = RepairTestFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_w005c2_parcel_" + System.nanoTime()
        )
    }

    @After
    fun tearDown() {
        repo.onScheduleOrPolicyChangedListener = null
        fixture.close()
        Security.removeProvider(provider.name)
        keys.clear()
    }

    @Test
    fun d05_explicit_import_merges_by_waybill_keeps_both_sources_and_rejects_ambiguous_input() = runBlocking {
        val hub = repo.parcelHubRepository
        val first = hub.upsertParcelItemFromInput(
            "sf-123 456", carrierName = "合成快递", itemTitleInput = "教材"
        ).getOrThrow()
        val text = "【校园驿站】取件码 A-1-2345，合成通知原文"
        val denied = hub.upsertParcelItemFromInput(
            "SF123456", providerId = "parcel.notification-parser", rawNotificationText = "登录验证码。$text"
        )
        assertTrue(denied.isFailure)
        for (provider in listOf("parcel.xiaomi.personal-assistant", "parcel.campus-station", "parcel.jd.orders",
            "parcel.kd100", "parcel.taobao.cainiao", "parcel.pdd.orders", "parcel.unknown")) {
            assertTrue(hub.upsertParcelItemFromInput("SF123456", providerId = provider).isFailure)
        }
        assertEquals(listOf(first), parcelDao.getParcelItemsSnapshot())
        repeat(2) {
            hub.upsertParcelItemFromInput(
                "SF123456", carrierName = "", providerId = "parcel.notification-parser",
                stationNameInput = "手动更正驿站", rawNotificationText = text
            ).getOrThrow()
        }
        val saved = parcelDao.getParcelItemsSnapshot().single()
        assertEquals(first.id, saved.id)
        assertEquals("教材", saved.itemTitle)
        assertEquals("合成快递", saved.carrierName)
        assertEquals("手动更正驿站", saved.stationName)
        assertEquals("A-1-2345", saved.pickupCode)
        assertTrue(saved.isPendingPickup())
        assertFalse(saved.toString().contains("合成通知原文"))
        val sources = org.json.JSONArray(saved.sourcesJson)
        assertEquals(2, sources.length())
        assertEquals(setOf("parcel.manual", "parcel.notification-parser"),
            (0 until sources.length()).map { sources.getJSONObject(it).getString("provider_id") }.toSet())

        val second = hub.upsertParcelItemFromInput(
            "YT123456", pickupCodeInput = saved.pickupCode, stationNameInput = saved.stationName
        ).getOrThrow()
        assertNotEquals(first.id, second.id)
        assertEquals(2, hub.parcelItemsFlow.first().count { it.isPendingPickup() })
        hub.markParcelPickedUp(second.id)
        assertEquals(first.id, hub.parcelItemsFlow.first().single { it.isPendingPickup() }.id)
    }

    @Test
    fun d05_removing_a_legacy_source_preserves_other_connections_and_offline_parcels() = runBlocking {
        val hub = repo.parcelHubRepository
        val parcel = hub.upsertParcelItemFromInput(
            "OFFLINE01", pickupCodeInput = "B-2-3456", stationNameInput = "南门"
        ).getOrThrow()
        val manual = ParcelSourceConnectionEntity("local", "parcel.manual", "手录", "USER_LOCAL_ONLY", "ACTIVE", 1L)
        val legacy = manual.copy(id = "legacy", providerId = "parcel.xiaomi.personal-assistant")
        parcelDao.upsertParcelSourceConnection(manual)
        parcelDao.upsertParcelSourceConnection(legacy)
        hub.removeXiaomiAccount(manual.id)
        assertEquals(2, parcelDao.observeParcelSourceConnections().first().size)
        hub.removeXiaomiAccount(legacy.id)
        assertEquals(listOf(manual), parcelDao.observeParcelSourceConnections().first())
        assertEquals(parcel, hub.parcelItemsFlow.first().single())
    }

    @Test
    fun w005c2_manual_parcel_upsert_merge_pickup_batch_and_delete_snapshot() = runBlocking {
        val notifications = mutableListOf<String>()
        repo.onScheduleOrPolicyChangedListener = { reason -> notifications += reason }

        val first = repo.parcelHubRepository.upsertParcelItemFromInput(
            trackingNumberRaw = " sf-123 456 ",
            carrierName = " 顺丰速运 ",
            pickupCodeInput = null,
            stationNameInput = null,
            itemTitleInput = " 教材包裹 ",
            rawNotificationText = "【莲花街北苑菜鸟驿站】您的包裹已到，取件码 A-1-2345，请尽快取件"
        ).getOrThrow()

        assertEquals("SF123456", first.trackingNumber)
        assertEquals("顺丰速运", first.carrierName)
        assertEquals(ParcelLifecycleStatus.READY_FOR_PICKUP.wireName, first.status)
        assertEquals("A-1-2345", first.pickupCode)
        assertEquals("莲花街北苑菜鸟驿站", first.stationName)
        assertEquals("教材包裹", first.itemTitle)
        assertEquals("已到达驿站/快递柜，请凭取件码取件", first.estimatedDeliveryText)
        assertTrue(first.sourcesJson.contains("parcel.manual"))
        assertTrue(first.fieldProvenanceJson.contains("parcel.manual"))
        assertEquals("[]", first.checkpointsJson)
        assertEquals(first, parcelDao.getParcelByTrackingNumber("SF123456"))
        assertEquals(listOf(first), repo.parcelHubRepository.parcelItemsFlow.first())

        val merged = repo.parcelHubRepository.upsertParcelItemFromInput(
            trackingNumberRaw = "SF123456",
            carrierName = " null ",
            pickupCodeInput = " undefined ",
            stationNameInput = "  ",
            itemTitleInput = null,
            rawNotificationText = null
        ).getOrThrow()
        assertEquals(first.id, merged.id)
        assertEquals(first.createdAtEpochMillis, merged.createdAtEpochMillis)
        assertEquals("A-1-2345", merged.pickupCode)
        assertEquals("莲花街北苑菜鸟驿站", merged.stationName)
        assertEquals("教材包裹", merged.itemTitle)
        assertEquals(ParcelLifecycleStatus.READY_FOR_PICKUP.wireName, merged.status)

        repo.parcelHubRepository.markParcelPickedUp(first.id)
        val picked = parcelDao.getParcelByTrackingNumber("SF123456")!!
        assertEquals(ParcelLifecycleStatus.PICKED_UP.wireName, picked.status)
        assertEquals("本人已取件签收", picked.estimatedDeliveryText)

        val targetA = repo.parcelHubRepository.upsertParcelItemFromInput(
            trackingNumberRaw = "YT00000001",
            pickupCodeInput = "A-2-2345",
            stationNameInput = "莲花街北苑菜鸟驿站"
        ).getOrThrow()
        val targetB = repo.parcelHubRepository.upsertParcelItemFromInput(
            trackingNumberRaw = "YT00000002",
            stationNameInput = "莲花街北苑菜鸟驿站"
        ).getOrThrow()
        val otherStation = repo.parcelHubRepository.upsertParcelItemFromInput(
            trackingNumberRaw = "YT00000003",
            stationNameInput = "嵩山路菜鸟驿站"
        ).getOrThrow()

        val confirmed = requireNotNull(StationPickup.fromVisible("莲花街北苑菜鸟驿站", parcelDao.getParcelItemsSnapshot()))
        assertEquals(listOf(targetA.id), confirmed.items.map { it.id })
        assertEquals(ParcelPickupResult(1, 0), repo.parcelHubRepository.markAllStationParcelsPickedUp(confirmed))
        val afterBatch = parcelDao.getParcelItemsSnapshot().associateBy { it.id }
        assertEquals(ParcelLifecycleStatus.PICKED_UP.wireName, afterBatch.getValue(targetA.id).status)
        assertEquals(targetB, afterBatch.getValue(targetB.id))
        assertNotEquals(ParcelLifecycleStatus.PICKED_UP.wireName, afterBatch.getValue(otherStation.id).status)

        repo.parcelHubRepository.deleteParcelById(otherStation.id)
        assertNull(parcelDao.getParcelItemsSnapshot().firstOrNull { it.id == otherStation.id })
        assertTrue(parcelDao.observeParcelSourceConnections().first().isEmpty())
        assertEquals(
            listOf(
                "PARCEL_UPSERTED",
                "PARCEL_UPSERTED",
                "PARCEL_PICKED_UP",
                "PARCEL_UPSERTED",
                "PARCEL_UPSERTED",
                "PARCEL_UPSERTED",
                "PARCEL_STATION_BATCH_PICKED_UP",
                "PARCEL_DELETED"
            ),
            notifications
        )
    }

    @Test
    fun d01_only_confirmed_ready_items_change_and_undo_respects_later_updates() = runBlocking {
        // 等历史记录清洗完成再插入带首尾空格的站点，避免把启动规范化误判成撤销改写。
        fixture.awaitInitialCleanup()
        val hub = repo.parcelHubRepository
        val base = hub.upsertParcelItemFromInput("SF10000001", pickupCodeInput = "A-3-0001").getOrThrow()
        assertNull(base.stationName)
        val station = "北苑驿站"
        suspend fun seed(id: String, status: String = "READY_FOR_PICKUP", site: String? = station): ParcelItemEntity {
            val item = base.copy(id = id, trackingNumber = "TEST" + id, status = status, stationName = site)
            parcelDao.upsertParcelItem(item)
            return item
        }
        val ready = seed("01", site = " 北苑驿站 ")
        val laterChanged = seed("02")
        val unselected = seed("03")
        val moved = seed("04")
        val deleted = seed("05")
        val noLongerReady = seed("06")
        val inTransitWithOldCode = seed("07", "IN_TRANSIT")
        val signed = seed("08", "PICKED_UP")
        val other = seed("09", site = "南苑驿站")
        val absent = seed("10", site = null)
        val visible = parcelDao.getParcelItemsSnapshot() + ready
        assertNull(StationPickup.fromVisible(" undefined ", visible))
        val snapshot = requireNotNull(StationPickup.fromVisible(station, visible))
        assertEquals(setOf("01", "02", "03", "04", "05", "06"), snapshot.items.map { it.id }.toSet())
        val confirmed = snapshot.selected(snapshot.items.map { it.id }.toSet() - unselected.id)

        val newArrival = seed("11")
        parcelDao.upsertParcelItem(moved.copy(stationName = "南苑驿站"))
        parcelDao.deleteParcelItemById(deleted.id)
        parcelDao.upsertParcelItem(noLongerReady.copy(status = "IN_TRANSIT"))
        val before = parcelDao.getParcelItemsSnapshot().associateBy { it.id }
        val reasons = mutableListOf<String>()
        repo.onScheduleOrPolicyChangedListener = { reasons += it }
        assertEquals(ParcelPickupResult(2, 3), hub.markAllStationParcelsPickedUp(confirmed))
        val after = parcelDao.getParcelItemsSnapshot().associateBy { it.id }
        assertEquals(before.keys, after.keys)
        assertEquals(setOf(ready.id, laterChanged.id), before.keys.filter { before[it] != after[it] }.toSet())
        listOf(inTransitWithOldCode, signed, other, absent, newArrival, unselected).forEach { assertEquals(it, after[it.id]) }
        assertEquals(ParcelPickupResult(0, 5), hub.markAllStationParcelsPickedUp(confirmed))
        assertEquals(ParcelPickupResult(0, 1), hub.markParcelPickedUp(inTransitWithOldCode.id))

        val receipt = requireNotNull(hub.pickupUndo.value)
        val external = after.getValue(laterChanged.id).copy(estimatedDeliveryText = "物流已确认签收")
        parcelDao.upsertParcelItem(external)
        assertEquals(ParcelPickupResult(1, 1), hub.undoParcelPickup(receipt))
        val restored = requireNotNull(parcelDao.getParcelById(ready.id))
        assertEquals(ready, restored.copy(updatedAtEpochMillis = ready.updatedAtEpochMillis))
        assertEquals(external, parcelDao.getParcelById(external.id))
        assertEquals(ParcelPickupResult(0, 2), hub.undoParcelPickup(receipt))
        assertEquals(listOf("PARCEL_STATION_BATCH_PICKED_UP", "PARCEL_PICKUP_UNDONE"), reasons)
    }

    @Test
    fun d01_stale_receipt_cannot_undo_another_operation_or_profile() = runBlocking {
        val hub = repo.parcelHubRepository
        val first = hub.upsertParcelItemFromInput("SF10000002", pickupCodeInput = "A-1-0002").getOrThrow()
        val second = hub.upsertParcelItemFromInput("SF10000003", pickupCodeInput = "A-1-0003").getOrThrow()
        hub.markParcelPickedUp(first.id)
        val oldReceipt = requireNotNull(hub.pickupUndo.value)
        hub.markParcelPickedUp(second.id)
        val receipt = requireNotNull(hub.pickupUndo.value)
        assertEquals(ParcelPickupResult(0, 1), hub.undoParcelPickup(oldReceipt))
        val other = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_d01_other")
        try {
            val marked = requireNotNull(parcelDao.getParcelById(second.id))
            other.database.cloudAndParcelDao().upsertParcelItem(marked)
            assertEquals(ParcelPickupResult(0, 1), other.repository.parcelHubRepository.undoParcelPickup(receipt))
            assertEquals(marked, other.database.cloudAndParcelDao().getParcelById(second.id))
        } finally {
            other.close()
        }
        assertEquals(ParcelPickupResult(1, 0), hub.undoParcelPickup(receipt))
        assertTrue(requireNotNull(parcelDao.getParcelById(first.id)).isPickedUpUi())
        assertTrue(requireNotNull(parcelDao.getParcelById(second.id)).isPendingPickup())
    }

    @Test
    fun switchingCloudAccountHidesOldTrackingAndRejectsStaleActions() = runBlocking {
        val hub = repo.parcelHubRepository
        val owner = CloudIdentityBindingEntity(fixture.profile.id, "first", "issuer", "first", "甲", 0L,
            linkedAtEpochMillis = 1L, updatedAtEpochMillis = 1L)
        val local = hub.upsertParcelItemFromInput("SF10000005").getOrThrow()
        parcelDao.upsertCloudIdentityBinding(owner)
        val first = hub.upsertParcelItemFromInput("SF10000006", pickupCodeInput = "A-1-0004", stationNameInput = "北苑").getOrThrow()
        val second = hub.upsertParcelItemFromInput("SF10000007", pickupCodeInput = "A-1-0005").getOrThrow()
        val stale = requireNotNull(StationPickup.fromVisible("北苑", hub.parcelItemsFlow.first()))
        assertEquals(1, hub.markParcelPickedUp(second.id).updatedCount)
        val receipt = requireNotNull(hub.pickupUndo.value)
        parcelDao.upsertCloudIdentityBinding(owner.copy(cloudUserId = "second", ssoSubject = "second"))
        assertEquals(listOf(local), hub.parcelItemsFlow.first())
        assertEquals(0, hub.markParcelPickedUp(first.id).updatedCount)
        assertEquals(0, hub.markAllStationParcelsPickedUp(stale).updatedCount)
        assertEquals(0, hub.undoParcelPickup(receipt).updatedCount)
        hub.deleteParcelById(first.id)
        assertEquals(first, parcelDao.getParcelById(first.id))
        assertTrue(requireNotNull(parcelDao.getParcelById(second.id)).isPickedUpUi())
        parcelDao.upsertCloudIdentityBinding(owner)
        assertEquals(3, hub.parcelItemsFlow.first().size)
        fixture.dataStore.edit { it[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] = 0L }
        assertTrue(hub.parcelItemsFlow.first().isEmpty())
        assertTrue(hub.upsertParcelItemFromInput("SF10000008").isFailure)
        assertEquals(0, hub.markParcelPickedUp(first.id).updatedCount)
        hub.deleteParcelById(first.id)
        assertEquals(first, parcelDao.getParcelById(first.id))
        fixture.dataStore.edit { it.remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING) }
        assertEquals(3, hub.parcelItemsFlow.first().size)
    }

    @Test
    fun w005c2_manual_parcel_rejects_invalid_tracking_and_unauthorized_provider() = runBlocking {
        val invalidTracking = repo.parcelHubRepository.upsertParcelItemFromInput(" abc ")
        assertTrue(invalidTracking.isFailure)
        assertTrue(invalidTracking.exceptionOrNull()!!.message!!.contains("运单号格式不合法"))

        val unauthorized = repo.parcelHubRepository.upsertParcelItemFromInput(
            trackingNumberRaw = "SF123456",
            providerId = "parcel.taobao.cainiao"
        )
        assertTrue(unauthorized.isFailure)
        assertTrue(unauthorized.exceptionOrNull() is SecurityException)
        assertTrue(parcelDao.getParcelItemsSnapshot().isEmpty())
    }

    @Test
    fun w005c2_unlicensed_login_cannot_replace_or_reactivate_legacy_connections() = runBlocking {
        assertTrue(repo.parcelHubRepository.getXiaomiAccounts().isEmpty())
        val blankToken = repo.parcelHubRepository.saveXiaomiAccountFromWebLogin(
            token = " ",
            cUserId = "123456789",
            accountId = "123456789",
            detectedPhones = emptyList()
        )
        assertTrue(blankToken.isFailure)

        val savedResult = repo.parcelHubRepository.saveXiaomiAccountFromWebLogin(
            token = "dummy",
            cUserId = " 123456789 ",
            accountId = " 123456789 ",
            detectedPhones = listOf("13800000000", "not-a-phone", "13800000000")
        )
        assertTrue(savedResult.exceptionOrNull() is SecurityException)
        assertTrue(repo.parcelHubRepository.getXiaomiAccounts().isEmpty())
        assertTrue(parcelDao.observeParcelSourceConnections().first().isEmpty())

        // 直接预置旧版隔离数据。生产登录不能为测试放开，历史账号只允许在本机移除。
        val saved = XiaomiAccountCredential(
            id = "xiaomi_legacy", label = "历史账号", token = "dummy",
            cUserId = "legacy", accountId = "legacy", phones = listOf("13800000000")
        )
        val vault = XiaomiAccountSecureVault(RuntimeEnvironment.getApplication(), scopeId = repo.profileId)
        vault.saveAccounts(listOf(saved))
        parcelDao.upsertParcelSourceConnection(
            ParcelSourceConnectionEntity(saved.id, "parcel.xiaomi.personal-assistant",
                "${saved.label} · ${saved.maskedPhonesSummary}", "PRODUCTION_ENABLED", "ACTIVE", 1L)
        )
        val local = repo.parcelHubRepository.getXiaomiAccounts().single()
        assertFalse(local.enabled)
        assertTrue(local.token.isEmpty())
        val source = repo.parcelHubRepository.parcelSourceConnectionsFlow.first().single()
        assertEquals("RESEARCH_SANDBOX_ONLY", source.authorityStatus)
        assertEquals("DISABLED", source.status)
        val parcels = repo.parcelHubRepository
        assertTrue(parcels.syncXiaomiExpressPackages().exceptionOrNull() is SecurityException)
        assertTrue(parcels.addXiaomiPhoneDirectly(saved.id, "13900000000").exceptionOrNull() is SecurityException)
        assertTrue(parcels.unbindXiaomiPhone(saved.id, saved.phones.single()).exceptionOrNull() is SecurityException)
        assertTrue(parcels.sendXiaomiPhoneVerificationCode(saved.id, saved.phones.single()).exceptionOrNull() is SecurityException)
        assertEquals(saved.phones, vault.readAccounts().single().phones)
        assertTrue(parcelDao.getParcelItemsSnapshot().isEmpty())

        val connection = parcelDao.observeParcelSourceConnections().first().single()
        assertEquals(saved.id, connection.id)
        assertEquals("parcel.xiaomi.personal-assistant", connection.providerId)
        assertEquals("PRODUCTION_ENABLED", connection.authorityStatus)
        assertEquals("ACTIVE", connection.status)
        assertEquals("${saved.label} · ${saved.maskedPhonesSummary}", connection.accountAlias)

        // 复用隔离账号，注入合成清单，实际写 Room。同运单重复返回只算一件新增。
        val packet = XiaomiExpressParcelDto(
            mailNo = "SF20000001", cpCode = "SF", companyName = "快递", latestText = "运输中",
            latestTime = "", stateName = "运输中", stateNum = 1, lifecycleStatus = ParcelLifecycleStatus.IN_TRANSIT,
            phone = null, provider = "", queryChannel = "", iconUrl = "", pickupCode = null,
            stationName = null, checkpoints = emptyList()
        )
        val hub = repo.parcelHubRepository
        val firstSync = hub.syncXiaomiParcels({}) { listOf(packet, packet) }.getOrThrow()
        assertEquals(2, firstSync.fetchedParcelCount)
        assertEquals(1, firstSync.addedParcelCount)
        val previous = parcelDao.getParcelItemsSnapshot().single()
        assertTrue(hub.syncXiaomiParcels({}) { error("合成断网") }.isFailure)
        assertEquals(previous, parcelDao.getParcelItemsSnapshot().single())
        assertEquals(0, hub.syncXiaomiParcels({}) { listOf(packet) }.getOrThrow().addedParcelCount)
        assertEquals(0, hub.syncXiaomiParcels({}) { emptyList() }.getOrThrow().addedParcelCount)
        assertEquals(1, parcelDao.getParcelItemsSnapshot().size)

        checkXiaomiPickupRace(packet)
        val owner = "fixture-first"
        val protectedParcel = previous.copy(
            fieldProvenanceJson = org.json.JSONObject().withParcelOwner(null, owner),
            pickupCode = "原取件码"
        )
        parcelDao.upsertParcelItem(protectedParcel)
        val second = CloudIdentityBindingEntity(fixture.profile.id, "fixture-second", "issuer", "subject", "第二账号",
            0L, linkedAtEpochMillis = 1L, updatedAtEpochMillis = 1L)
        parcelDao.upsertCloudIdentityBinding(second)
        assertTrue(hub.upsertParcelItemFromInput(packet.mailNo, pickupCodeInput = "其他取件码").isFailure)
        assertTrue(hub.syncXiaomiParcels({}) { listOf(packet.copy(pickupCode = "其他取件码")) }.isFailure)
        parcelDao.upsertCloudIdentityBinding(second.copy(cloudUserId = owner))
        assertEquals(protectedParcel, parcelDao.getParcelByTrackingNumber(packet.mailNo))
        repo.parcelHubRepository.removeXiaomiAccount(saved.accountId)
        assertTrue(repo.parcelHubRepository.getXiaomiAccounts().isEmpty())
        assertTrue(parcelDao.observeParcelSourceConnections().first().isEmpty())
    }

    private suspend fun checkXiaomiPickupRace(transit: XiaomiExpressParcelDto) {
        val hub = repo.parcelHubRepository
        val station = "北苑驿站"
        val ready = transit.copy(
            pickupCode = "A-1-2345", stationName = station, lifecycleStatus = ParcelLifecycleStatus.READY_FOR_PICKUP
        )
        suspend fun current() = requireNotNull(parcelDao.getParcelByTrackingNumber(transit.mailNo))
        hub.syncXiaomiParcels({}) { listOf(ready) }.getOrThrow()
        val confirmed = requireNotNull(StationPickup.fromVisible(station, listOf(current())))
        val inTransit = hub.syncXiaomiParcels({}) { listOf(transit) }.getOrThrow()
        assertEquals(0, inTransit.readyPickupCount)
        assertEquals("IN_TRANSIT", current().status)
        assertFalse(current().isPendingPickup())
        assertEquals(ParcelPickupResult(0, 1), hub.markAllStationParcelsPickedUp(confirmed))

        hub.syncXiaomiParcels({}) { listOf(ready) }.getOrThrow()
        val before = current()
        val detail = XiaomiExpressDetailDto(
            transit.mailNo, transit.companyName, 105, false, listOf(XiaomiTrackPoint("驿站取件码 A-1-3456", "合成轨迹"))
        )
        // 请求已取得起始快照，在回包之前标记。旧列表和旧详情均不能使撤销回执失效。
        lateinit var marked: ParcelItemEntity
        hub.syncXiaomiParcels({}) {
            assertEquals(ParcelPickupResult(1, 0), hub.markParcelPickedUp(before.id))
            marked = current()
            listOf(transit.copy(stationName = "旧站"))
        }.getOrThrow()
        hub.applyXiaomiDetail(before, detail)
        assertEquals(marked, current())

        lateinit var restored: ParcelItemEntity
        hub.syncXiaomiParcels({}) {
            assertEquals(ParcelPickupResult(1, 0), hub.undoParcelPickup(requireNotNull(hub.pickupUndo.value)))
            restored = current()
            listOf(transit.copy(lifecycleStatus = ParcelLifecycleStatus.PICKED_UP))
        }.getOrThrow()
        hub.applyXiaomiDetail(marked, detail.copy(isReceived = true))
        assertEquals(restored, current())
        assertTrue(current().isPendingPickup())

        // 同一请求期间标记再撤销，状态恢复原值但版本前进。
        hub.syncXiaomiParcels({}) {
            hub.markParcelPickedUp(before.id)
            hub.undoParcelPickup(requireNotNull(hub.pickupUndo.value))
            restored = current()
            listOf(transit)
        }.getOrThrow()
        assertEquals(restored, current())
        assertTrue(current().isPendingPickup())
        hub.deleteParcelById(before.id)
        hub.applyXiaomiDetail(restored, detail)
        assertNull(parcelDao.getParcelById(before.id))
    }

    @Test
    fun d02_sourceFailuresKeepIndependentHistoryAndRetryOnlyFailedSource() = runBlocking {
        val hub = repo.parcelHubRepository
        val unbound = repo.refreshParcels()
        assertEquals(listOf(ParcelSyncStatus.UNBOUND, ParcelSyncStatus.UNBOUND), unbound.map { it.status })
        assertTrue(unbound.all { it.lastSuccessEpochMillis == null && it.addedCount == null })
        val failed = IllegalStateException("合成异常原文")
        val first = hub.refresh.run(null, {}, { Result.success(2) }, { Result.failure(failed) })
        assertEquals(2, first.first().addedCount)
        val saved = requireNotNull(first.first().lastSuccessEpochMillis)
        assertTrue(first.last().canRetry)
        assertFalse(first.last().summary().contains("合成异常原文"))
        val recovered = hub.refresh.run(ParcelSyncSource.CLOUD, {}, { throw AssertionError("不应重试小米") }, { Result.success(0) })
        assertEquals(0, recovered.single().addedCount)
        val cloudSaved = requireNotNull(recovered.single().lastSuccessEpochMillis)
        val fresh = ParcelRefresh(fixture.dataStore)
        val bothFailed = fresh.run(null, {}, { throw failed }, { Result.failure(failed) })
        assertTrue(bothFailed.all { it.canRetry && it.addedCount == null })
        assertEquals(listOf(saved, cloudSaved), bothFailed.map { it.lastSuccessEpochMillis })
        val second = fresh.run(null, {}, { Result.failure(failed) }, { Result.success(1) })
        assertEquals(listOf(ParcelSyncStatus.FAILED, ParcelSyncStatus.SUCCESS), second.map { it.status })
        val other = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_d02_other")
        try {
            assertTrue(other.repository.parcelHubRepository.syncHistory.first().all { it.lastSuccessEpochMillis == null })
        } finally {
            other.close()
        }
    }

    @Test
    fun d02_cancellationOrProfileSwitchDoesNotPublishOrStartNextSource() = runBlocking {
        val refresh = repo.parcelHubRepository.refresh
        var current = true
        val result = runCatching {
            refresh.run(null, { if (!current) throw CancellationException() }, {
                current = false
                Result.success(1)
            }, { throw AssertionError("切档后不能继续同步") })
        }
        assertTrue(result.exceptionOrNull() is CancellationException)
        assertTrue(refresh.history.first().all { it.status == ParcelSyncStatus.IDLE && it.lastSuccessEpochMillis == null })
        val cancelled = runCatching {
            refresh.run(null, {}, { Result.failure(CancellationException()) }, { throw AssertionError("取消后不能继续同步") })
        }
        assertTrue(cancelled.exceptionOrNull() is CancellationException)
    }

    @Test
    fun w005c2_xiaomi_network_entrypoints_fail_closed_without_local_prerequisites() = runBlocking {
        val codeWithoutAccount = repo.parcelHubRepository.sendXiaomiPhoneVerificationCode("missing", "13800000000")
        assertTrue(codeWithoutAccount.isFailure)
        assertTrue(codeWithoutAccount.exceptionOrNull()!!.message!!.contains("未找到对应的小米登录账号"))

        val syncWithoutAccount = repo.parcelHubRepository.syncXiaomiExpressPackages()
        assertTrue(syncWithoutAccount.isFailure)
        assertTrue(syncWithoutAccount.exceptionOrNull()!!.message!!.contains("尚未登录小米账号"))

        val detailWithoutParcel = repo.parcelHubRepository.fetchXiaomiParcelDetail("missing-parcel")
        assertTrue(detailWithoutParcel.isFailure)
        assertTrue(detailWithoutParcel.exceptionOrNull()!!.message!!.contains("未找到该包裹记录"))
        assertFalse(parcelDao.getParcelItemsSnapshot().isNotEmpty())
    }
}
