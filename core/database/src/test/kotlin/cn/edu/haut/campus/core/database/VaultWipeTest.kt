package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.model.json.Digests
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** C27/W1-03：六张 vault 新表（含 FTS external-content 索引）都必须进入全量擦除链路。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class VaultWipeTest {
    private lateinit var fixture: RepairTestFixture

    @Before
    fun setUp() {
        fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_vault_wipe")
    }

    @After
    fun tearDown() = fixture.close()

    private val phase = stringPreferencesKey("profile_data_wipe_phase_v1")
    private val pending = stringSetPreferencesKey("profile_data_wipe_pending_v1")

    @Test
    fun wipeAllPersonalDataLeavesEveryVaultTableAndFtsIndexAtZero() = runBlocking {
        seedVault()
        fixture.repository.profileDataWiper.wipeAllPersonalData()
        assertVaultCount(0)
    }

    @Test
    fun failedHookBlocksRoomAndCannotDisappearOnReopen() = runBlocking {
        seedVault()
        fixture.dataStore.edit { it[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] = true }
        val wiper = fixture.repository.profileDataWiper
        val failure = IOException("合成任务尚未停止")
        wiper.registerBeforeWipeHook("a_stopped") {}
        wiper.registerBeforeWipeHook("b_pending") { throw failure }
        assertSame(failure, runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull())
        assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
        assertNull(wiper.isConfiguredForShare(wiper.wipeState.value.generation))
        val persisted = fixture.dataStore.data.first()
        assertEquals("FAILED", persisted[phase])
        val remaining = checkNotNull(persisted[pending])
        assertFalse("hook_" + Digests.sha256Hex("a_stopped") in remaining)
        assertTrue("hook_" + Digests.sha256Hex("b_pending") in remaining)
        assertVaultCount(1)

        // 复用同一份 Room 和偏好，重建仓库后不再具有旧钩子或旧内存状态。
        fixture.repository.deactivateSession()
        val reopened = CampusRepository(
            RuntimeEnvironment.getApplication(), fixture.database, fixture.dataStore, fixture.profile
        ).also { it.activateSession(2L) }
        fixture = fixture.copy(repository = reopened)
        val restored = reopened.profileDataWiper
        assertNull(restored.isConfiguredForShare(0))
        assertTrue(runCatching { restored.resumePendingWipe() }.exceptionOrNull() is IOException)
        assertVaultCount(1)
        var retries = 0
        restored.registerBeforeWipeHook("b_pending") { retries++ }
        assertTrue(restored.resumePendingWipe())
        assertFalse(restored.resumePendingWipe())
        assertEquals(1, retries)
        assertVaultCount(0)
        assertEquals(ProfileDataWipePhase.SUCCEEDED, restored.wipeState.value.phase)
        assertNull(fixture.dataStore.data.first()[pending])
        assertEquals(false, restored.isConfiguredForShare(restored.wipeState.value.generation))
    }

    @Test
    fun cancellationRemainsClosedUntilExplicitRetryAndInterruptedProcessCanResume() = runBlocking {
        val wiper = fixture.repository.profileDataWiper
        assertFalse(wiper.resumePendingWipe())
        val cancelled = CancellationException("合成取消")
        wiper.onBeforeWipePersonalDataHook = { throw cancelled }
        assertSame(cancelled, runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull())
        assertEquals("CANCELLED", fixture.dataStore.data.first()[phase])
        assertFalse(wiper.resumePendingWipe())
        assertFalse(wiper.wipeState.value.allowsAccess)
        wiper.onBeforeWipePersonalDataHook = {}
        wiper.wipeAllPersonalData()
        assertEquals("SUCCEEDED", fixture.dataStore.data.first()[phase])

        seedVault()
        fixture.dataStore.edit { it[phase] = "WIPING" }
        assertTrue(wiper.resumePendingWipe())
        assertVaultCount(0)
    }

    @Test
    fun hookTimeoutIsRetryableFailureAndBlocksSyncUntilOneSuccessfulRetry() = runBlocking {
        val repo = fixture.repository
        val wiper = repo.profileDataWiper
        wiper.registerBeforeWipeHook("a_timeout") { withTimeout(5L) { awaitCancellation() } }
        val failure = runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals("FAILED", fixture.dataStore.data.first()[phase])
        assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
        val failedGeneration = wiper.wipeState.value.generation
        val cloud = repo.syncOrchestrator.syncWithCampusCloud().exceptionOrNull()
        assertEquals("当前档案清除未完成，已暂停同步", cloud?.message)
        val academic = runCatching { repo.syncOrchestrator.performDynamicAcademicSync(force = true) }.exceptionOrNull()
        assertEquals(cloud?.message, academic?.message)
        assertEquals(cloud?.message, repo.parcelHubRepository.syncXiaomiExpressPackages().exceptionOrNull()?.message)
        wiper.registerBeforeWipeHook("a_timeout") {}
        assertTrue(wiper.retryPendingWipe(failedGeneration))
        assertFalse(wiper.retryPendingWipe(failedGeneration))
        assertTrue(wiper.wipeState.value.allowsAccess)
    }

    @Test
    fun calendarAndBuildingOverridesAreResetEvenWhenTheyShadowPublicKeys() = runBlocking {
        val calendar = HautMockSeedData.defaultCalendarOverrides.map { it.toEntity() }
        val aliases = (HautMockSeedData.defaultBuildingAliases + ClassroomBuildingResolver.HAUT_SONGSHANLU_ALIASES)
            .map { it.toEntity() }
        val changed = calendar.first().copy(title = "合成调休")
        val alias = aliases.first().copy(rawNameOrPattern = "合成教室")
        fixture.dao.upsertCalendarOverrides(listOf(changed, changed.copy(id = "legacy_calendar")))
        fixture.dao.upsertBuildingAliases(listOf(alias, alias.copy(id = "legacy_alias")))
        fixture.dataStore.edit { it[CampusRepositoryPrefKeys.CLOUD_CAMPUS_CONTENT_JSON_LEGACY_V1] = "旧缓存" }
        val other = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_other_calendar")
        try {
            other.dao.upsertCalendarOverrides(listOf(changed))
            other.dao.upsertBuildingAliases(listOf(alias))
            fixture.repository.profileDataWiper.wipeAllPersonalData()
            assertEquals(calendar.associateBy { it.id }, fixture.dao.getCalendarOverridesSnapshot().associateBy { it.id })
            assertEquals(aliases.associateBy { it.id }, fixture.dao.getBuildingAliasesSnapshot().associateBy { it.id })
            assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CLOUD_CAMPUS_CONTENT_JSON_LEGACY_V1])
            assertEquals(listOf(changed), other.dao.getCalendarOverridesSnapshot())
            assertEquals(listOf(alias), other.dao.getBuildingAliasesSnapshot())
        } finally {
            other.close()
        }
    }

    @Test
    fun offlineWipeDoesNotIntroduceAnotherSchoolsCalendarOrAliases() = runBlocking {
        fixture.repository.deactivateSession()
        val offline = CampusRepository(
            RuntimeEnvironment.getApplication(), fixture.database, fixture.dataStore,
            fixture.profile.copy(schoolId = "offline")
        ).also { it.activateSession(2L) }
        fixture = fixture.copy(repository = offline)
        fixture.dao.upsertCalendarOverrides(listOf(HautMockSeedData.defaultCalendarOverrides.first().toEntity()))
        fixture.dao.upsertBuildingAliases(listOf(HautMockSeedData.defaultBuildingAliases.first().toEntity()))
        offline.profileDataWiper.wipeAllPersonalData()
        assertTrue(fixture.dao.getCalendarOverridesSnapshot().isEmpty())
        assertTrue(fixture.dao.getBuildingAliasesSnapshot().isEmpty())
    }

    @Test
    fun legacyTombstoneDropsOldIdentityButPreservesNewerOwnerAndGeneration() = runBlocking {
        val key = CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_TOMBSTONE
        val owner = CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION_OWNER
        val generation = CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION
        for (current in listOf(8L, 9L)) {
            fixture.dataStore.edit {
                it[key] = "old:account:8:123"
                it[owner] = if (current == 8L) "old:account" else "new"
                it[generation] = current
            }
            fixture.repository.profileDataWiper.restoreAccessBarrier()
            val prefs = fixture.dataStore.data.first()
            assertEquals(":8:123", prefs[key])
            assertEquals(current, prefs[generation])
            assertEquals(if (current == 8L) null else "new", prefs[owner])
        }
    }

    @Test
    fun cloudLoginAndCallbackCannotCrossAnInterruptedWipe() = runBlocking {
        val repo = fixture.repository
        val cloud = repo.cloudIdentityRepository
        val wiper = repo.profileDataWiper
        val login = cloud.captureCloudLoginScope()
        val profile = XpeachCloudAccountProfile(
            cloudUserId = "fixture-login", ssoIssuer = "合成发行方", ssoSubject = "合成主体",
            displayName = "合成用户", peachBalanceMicropeach = 0L, linkedAtEpochMillis = 1L
        )
        repo.cloudHttpTransportForTest = { _, _, _, _, _ -> error("禁止网络访问") }
        var callbacks = 0
        suspend fun assertClosed() {
            assertFalse(cloud.withCurrentCloudLoginScope(login) { callbacks++ })
            assertTrue(runCatching { cloud.captureCloudLoginScope() }.exceptionOrNull() is CloudLoginSupersededException)
            for (expected in listOf(login, null)) {
                val error = runCatching { cloud.saveVerifiedXpeachCloudAccount(profile, expected) }.exceptionOrNull()
                assertTrue(error is CloudLoginSupersededException)
            }
        }
        wiper.registerBeforeWipeHook("login_in_flight") {
            assertClosed()
            throw IOException("合成任务中断")
        }
        assertTrue(runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull() is IOException)
        assertClosed()
        wiper.registerBeforeWipeHook("login_in_flight") {}
        assertTrue(wiper.resumePendingWipe())
        assertFalse(cloud.withCurrentCloudLoginScope(login) { callbacks++ })
        val stale = runCatching { cloud.saveVerifiedXpeachCloudAccount(profile, login) }.exceptionOrNull()
        assertTrue(stale is CloudLoginSupersededException)
        assertNull(fixture.database.cloudAndParcelDao().getCloudIdentityBindingSnapshot())
        assertEquals(0, callbacks)
        val fresh = cloud.captureCloudLoginScope()
        assertTrue(cloud.withCurrentCloudLoginScope(fresh) { callbacks++ })
        assertEquals(1, callbacks)
    }

    @Test
    fun coldStartAfterWipeStillWaitsForReconfiguration() = runBlocking {
        fixture.repository.profileDataWiper.wipeAllPersonalData()
        fixture.repository.deactivateSession()
        val reopened = CampusRepository(
            RuntimeEnvironment.getApplication(), fixture.database, fixture.dataStore, fixture.profile
        ).also { it.activateSession(2L) }
        fixture = fixture.copy(repository = reopened)
        val wiper = reopened.profileDataWiper
        wiper.restoreAccessBarrier()
        assertEquals(ProfileDataWipePhase.SUCCEEDED, wiper.wipeState.value.phase)
        assertEquals(false, wiper.isConfiguredForShare(wiper.wipeState.value.generation))
        reopened.campusServicesRepository.completeOnboarding()
        assertEquals(true, wiper.isConfiguredForShare(wiper.wipeState.value.generation))
    }

    private suspend fun seedVault() {
        val dao = fixture.database.vaultDao()
        dao.upsertPersonalEvent(
            PersonalEventEntity(
                id = "personal:wipe-1",
                scopeSchoolId = "haut",
                scopeAccountId = "acct_prof_vault_wipe",
                scopeProfileId = "prof_vault_wipe",
                scopeCampusId = "lianhuajie",
                kind = "PERSONAL",
                title = "擦除测试",
                note = null,
                startAtEpochMs = 1L,
                endAtEpochMs = null,
                timeSemantics = "DEADLINE",
                zoneId = "Asia/Shanghai",
                placeText = null,
                placeRefId = null,
                status = "SCHEDULED",
                busy = "BUSY",
                termId = null,
                revision = 1L,
                provenanceJson = "{}",
                sourceEntityType = null,
                sourceEntityId = null,
                linksJson = "[]",
                createdAtEpochMs = 1L,
                updatedAtEpochMs = 1L
            )
        )
        dao.upsertJournal(
            EntityJournalEntity(
                writeGroupId = "wipe-group",
                entityType = "PERSONAL_EVENT",
                entityId = "personal:wipe-1",
                scopeSchoolId = "haut",
                scopeAccountId = "acct_prof_vault_wipe",
                scopeProfileId = "prof_vault_wipe",
                scopeCampusId = "lianhuajie",
                op = "CREATED",
                beforeJson = null,
                afterJson = "{}",
                actor = "USER",
                actorDetail = null,
                occurredAtEpochMs = 1L,
                sourceJson = null,
                revertedByChangeId = null,
                eventId = "vault-wipe-event"
            )
        )
        dao.insertOutbox(
            DomainOutboxEntity(
                eventId = "vault-wipe-event",
                eventType = "vault.entity.changed",
                schemaVersion = 1,
                occurredAtIso = "2026-01-02T03:04:05Z",
                scopeKey = "haut/acct_prof_vault_wipe/prof_vault_wipe/lianhuajie",
                envelopeJson = "{}",
                ackedConsumerGroupsJson = "[]",
                createdAtEpochMs = 1L
            )
        )
        dao.upsertSearchDoc(
            SearchDocEntity(
                entityType = "PERSONAL_EVENT",
                entityId = "personal:wipe-1",
                scopeSchoolId = "haut",
                scopeAccountId = "acct_prof_vault_wipe",
                scopeProfileId = "prof_vault_wipe",
                scopeCampusId = "lianhuajie",
                title = "擦除测试",
                body = "正文",
                code = null,
                aliasesJson = "[]",
                normalizedText = "擦除测试 正文",
                tokenStream = "擦除 除测 测试 正文",
                tokenStreamTitle = "擦除 除测 测试",
                tokenStreamBody = "正文",
                tokenStreamCode = "",
                tokenStreamAlias = "",
                termId = null,
                atEpochMs = 1L,
                deeplink = null,
                facetsJson = "{}",
                updatedAtEpochMs = 1L,
                deleted = false
            )
        )
        dao.insertBlobOrAbort(
            BlobStoreEntity(
                blobId = "blob-wipe",
                scopeSchoolId = "haut",
                scopeAccountId = "acct_prof_vault_wipe",
                scopeProfileId = "prof_vault_wipe",
                scopeCampusId = "lianhuajie",
                sha256 = "0".repeat(64),
                mimeType = "text/plain",
                byteCount = 1L,
                content = byteArrayOf(1),
                ownerEntityType = null,
                ownerEntityId = null,
                createdAtEpochMs = 1L
            )
        )
    }

    private suspend fun assertVaultCount(expected: Int) {
        val dao = fixture.database.vaultDao()
        assertEquals(expected, dao.countPersonalEvents())
        assertEquals(expected, dao.countEntityJournal())
        assertEquals(expected, dao.countDomainOutbox())
        assertEquals(expected, dao.countSearchDocs())
        assertEquals(expected, dao.countSearchFtsRows())
        assertEquals(expected, dao.countBlobStore())
    }
}
