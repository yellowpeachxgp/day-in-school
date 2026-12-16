package cn.edu.haut.campus.feature.dorm

import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.vault.VaultRuntimeInstaller
import cn.edu.haut.campus.feature.dorm.preview.DormPreviewFixtures
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class DormPrivateStoreTest {
    @Test
    fun 采购待核对状态跨重启保持同一请求并阻止更换分摊人() {
        val ids = DormPreviewFixtures.members.map { it.memberId }
        val item = DormPurchase(
            "公共用品", stage = PurchaseStage.BOUGHT, amountFen = 10000,
            boughtAt = Instant.parse("2026-12-16T04:00:00Z"),
        )
        val prepared = item.prepare(ids)
        val restored = DormPurchaseCodec.decode(DormPurchaseCodec.encode(listOf(prepared))).single()
        assertEquals(prepared.id, restored.id)
        assertTrue(restored.input(ids.first(), ids).requireFullRoster)
        assertTrue(runCatching { restored.prepare(ids + "新增室友") }.isFailure)
        assertEquals(prepared.input(ids.first(), ids), restored.input(ids.first(), ids.reversed()))
        assertTrue(runCatching { restored.prepare(ids.dropLast(1)) }.isFailure)
        assertTrue(runCatching { restored.copy(stage = PurchaseStage.POSTED).prepare(ids) }.isFailure)
        assertTrue(runCatching { DormPurchaseCodec.encode(listOf(item, item)) }.isFailure)
    }

    @Test
    fun 本人采购和图片按群及成员期隔离且擦除后归零() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        VaultRuntimeInstaller.install()
        val session = AccountSessionCoordinator.getInstance(context).initialize()
        session.repository.campusServicesRepository.completeOnboarding()
        var actor = "first"
        val client = cn.edu.haut.campus.core.community.CommunityClient(
            baseUrl = "https://campus.example.test",
            scope = session.repository.currentAccountScope,
            sessionSnapshotProvider = { cn.edu.haut.campus.core.community.CommunitySessionSnapshot(null, null) },
            featureGate = cn.edu.haut.campus.core.community.CommunityFeatureGate.ENABLED,
            transport = object : cn.edu.haut.campus.core.community.CommunityTransport {
                override suspend fun execute(request: cn.edu.haut.campus.core.community.CommunityHttpRequest): Nothing =
                    error("本机清单不能发起网络请求")
            },
        )
        val runtime = DormCollaborationRuntime(
            cn.edu.haut.campus.feature.dorm.data.CommunityDormCollaborationAdapter(client),
            DormUtilityStatusPort.EMPTY, { actor },
        )
        fun store(group: String = "room", member: String = "period") =
            DormPrivateStore(context, session, runtime, "first", group, member)
        val first = store()
        fun journal(group: String = "room") =
            DormPrivateStore(context, session, runtime, "first", group, null).ledgerJournal()
        val id = java.util.UUID.randomUUID()
        journal().begin(id)
        assertEquals(id, journal().pending())
        assertNull(journal("another").pending())
        assertTrue(runCatching { journal().begin(java.util.UUID.randomUUID()) }.isFailure)
        assertTrue(runCatching { journal().finish(java.util.UUID.randomUUID()) }.isFailure)
        assertEquals(id, journal().pending())
        journal().finish(id)
        assertNull(journal().pending())
        journal().begin(id)
        val rows = listOf(DormPurchase("垃圾袋"))
        first.replace(emptyList(), rows)
        val photo = byteArrayOf(1, 2, 3)
        first.replacePhoto("repair:one", null, photo)
        assertEquals(rows, store().list())
        assertArrayEquals(photo, store().photo("repair:one"))
        assertNull(first.photo("entry:one"))
        assertTrue(store(group = "another").list().isEmpty())
        assertNull(store(member = "next").photo("repair:one"))
        assertTrue(runCatching { first.replace(emptyList(), rows) }.isFailure)
        actor = "other"
        assertTrue(runCatching { first.list() }.isFailure)
        assertTrue(runCatching { journal().pending() }.isFailure)
        actor = "first"
        session.repository.profileDataWiper.wipeAllPersonalData()
        assertEquals(0, session.repository.currentAccountDatabase.vaultDao().countBlobStore())
        session.repository.campusServicesRepository.completeOnboarding()
        assertTrue(runCatching { first.list() }.isFailure)
        assertNull(journal().pending())
        assertTrue(store().list().isEmpty())
        assertNull(store().photo("repair:one"))
    }
}
