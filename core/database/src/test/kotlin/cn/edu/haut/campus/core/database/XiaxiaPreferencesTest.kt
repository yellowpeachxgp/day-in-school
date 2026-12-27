package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import cn.edu.haut.campus.core.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class XiaxiaPreferencesTest {
    private suspend fun assertSessionWriteRejected(block: suspend () -> Unit) {
        assertFailsWith<IllegalStateException> {
            runBlocking { block() }
        }
    }

    @Test fun normalNewRequestSucceedsWithCurrentFrozenToken() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_normal_write")
        try {
            val services = fixture.repository.campusServicesRepository
            val mix = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT)
            val token = services.captureXiaxiaMixWriteToken()
            services.setXiaxiaMix(mix, token)
            assertEquals(mix, services.preferencesFlow.first().xiaxia)
        } finally {
            fixture.close()
        }
    }

    @Test fun delayedOldResetAfterWipeCannotDeleteFreshMix() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_delayed_reset")
        val oldMix = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT, mapOf(MotionSlot.NAV to "37-nav-flip"))
        val freshMix = XiaxiaMix(XiaxiaSkin.Y2K, MotionKit.SPRING, mapOf(MotionSlot.BUTTON to "14-button-burst"))
        val oldToken = fixture.repository.campusServicesRepository.captureXiaxiaMixWriteToken()
        val requestFrozen = CompletableDeferred<Unit>()
        val releaseOldRequest = CompletableDeferred<Unit>()
        try {
            val services = fixture.repository.campusServicesRepository
            services.setXiaxiaMix(oldMix, oldToken)
            val oldReset = async {
                requestFrozen.complete(Unit)
                releaseOldRequest.await()
                runCatching { services.setXiaxiaMix(XiaxiaMix(), oldToken) }
            }
            requestFrozen.await()
            fixture.repository.profileDataWiper.wipeAllPersonalData()
            services.setXiaxiaMix(freshMix)
            releaseOldRequest.complete(Unit)
            assertTrue(oldReset.await().isFailure)
            assertEquals(freshMix, services.preferencesFlow.first().xiaxia)
        } finally {
            releaseOldRequest.complete(Unit)
            fixture.close()
        }
    }

    @Test fun wipeStatesRejectFrozenWriteToken() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_wipe_states")
        try {
            val services = fixture.repository.campusServicesRepository
            val token = services.captureXiaxiaMixWriteToken()
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            fixture.repository.profileDataWiper.registerBeforeWipeHook("xiaxia_wiping_state") {
                entered.complete(Unit)
                release.await()
            }
            val wiping = async { runCatching { fixture.repository.profileDataWiper.wipeAllPersonalData() } }
            entered.await()
            assertSessionWriteRejected { services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), token) }
            release.complete(Unit)
            assertTrue(wiping.await().isSuccess)

            val failedFixture = RepairTestFixture.create(context, "prof_mix_failed_state")
            try {
                val failedServices = failedFixture.repository.campusServicesRepository
                val failedToken = failedServices.captureXiaxiaMixWriteToken()
                failedFixture.repository.profileDataWiper.registerBeforeWipeHook("xiaxia_failed_state") {
                    error("确定性失败注入")
                }
                assertTrue(runCatching { failedFixture.repository.profileDataWiper.wipeAllPersonalData() }.isFailure)
                assertEquals(ProfileDataWipePhase.FAILED, failedFixture.repository.profileDataWiper.wipeState.value.phase)
                assertSessionWriteRejected {
                    failedServices.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), failedToken)
                }
            } finally {
                failedFixture.close()
            }

            val cancelledFixture = RepairTestFixture.create(context, "prof_mix_cancelled_state")
            val cancelRelease = CompletableDeferred<Unit>()
            try {
                val cancelledServices = cancelledFixture.repository.campusServicesRepository
                val cancelledToken = cancelledServices.captureXiaxiaMixWriteToken()
                val cancelEntered = CompletableDeferred<Unit>()
                cancelledFixture.repository.profileDataWiper.registerBeforeWipeHook("xiaxia_cancelled_state") {
                    cancelEntered.complete(Unit)
                    cancelRelease.await()
                }
                val cancelled = launch {
                    runCatching { cancelledFixture.repository.profileDataWiper.wipeAllPersonalData() }
                }
                cancelEntered.await()
                cancelled.cancel()
                cancelRelease.complete(Unit)
                cancelled.join()
                assertEquals(ProfileDataWipePhase.CANCELLED, cancelledFixture.repository.profileDataWiper.wipeState.value.phase)
                assertSessionWriteRejected {
                    cancelledServices.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), cancelledToken)
                }
            } finally {
                cancelRelease.complete(Unit)
                cancelledFixture.close()
            }
        } finally {
            release.complete(Unit)
            fixture.close()
        }
    }

    @Test fun sameGenerationRebuiltActiveSessionRejectsOldWriteHandle() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_rebuilt_session")
        val services = fixture.repository.campusServicesRepository
        val saved = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT)
        val replacement = XiaxiaMix(XiaxiaSkin.Y2K, MotionKit.SPRING)
        try {
            val first = ActiveSession(
                fixture.profile.id, 1L, fixture.repository, fixture.profile.school(), fixture.profile.label
            )
            fixture.repository.bindActiveSession(first)
            services.setXiaxiaMix(saved)
            val oldToken = services.captureXiaxiaMixWriteToken()

            val rebuilt = ActiveSession(
                fixture.profile.id, 1L, fixture.repository, fixture.profile.school(), fixture.profile.label
            )
            fixture.repository.bindActiveSession(rebuilt)

            assertSessionWriteRejected { services.setXiaxiaMix(replacement, oldToken) }
            assertEquals(saved, services.preferencesFlow.first().xiaxia)
        } finally {
            fixture.close()
        }
    }

    @Test fun xiaxiaWriteRejectsInactiveSession() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_inactive")
        try {
            val services = fixture.repository.campusServicesRepository
            val token = services.captureXiaxiaMixWriteToken()
            fixture.repository.deactivateSession()
            assertSessionWriteRejected {
                services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), token)
            }
        } finally {
            fixture.close()
        }
    }

    @Test fun profileStorageReopensWithoutMixingLegacySettings() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val first = RepairTestFixture.create(context, "prof_mix_first")
        val second = RepairTestFixture.create(context, "prof_mix_other")
        val source = first.repository.campusServicesRepository
        val other = second.repository.campusServicesRepository
        val copy = File.createTempFile("cis_mix_", ".preferences_pb")
        val job = SupervisorJob()
        try {
            val mix = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT, mapOf(MotionSlot.NAV to "37-nav-flip"), true)
            assertEquals(XiaxiaMix(), source.preferencesFlow.first().xiaxia)
            source.setUiDesignStyle("CREAM_PASTEL")
            source.setXiaxiaMix(mix)
            assertEquals("CREAM_PASTEL", source.preferencesFlow.first().uiDesignStyle)
            source.applyCuratedThemePreset("FRESH_BREEZE", "MINT_BREEZE")
            assertEquals(mix, source.preferencesFlow.first().xiaxia)
            assertEquals(XiaxiaMix(), other.preferencesFlow.first().xiaxia)
            // 将已经写盘的偏好重新交给全新的文件存储实例读取，不沿用内存流。
            first.copyPreferencesForRestart(copy)
            val reopened = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) { copy }
            assertEquals(mix, XiaxiaMix.decode(reopened.data.first()[CampusRepositoryPrefKeys.XIAXIA_MIX]))
            other.setXiaxiaMix(mix)
            first.repository.profileDataWiper.wipeAllPersonalData()
            assertEquals(XiaxiaMix(), source.preferencesFlow.first().xiaxia)
            assertEquals(mix, other.preferencesFlow.first().xiaxia)
            other.setXiaxiaMix(XiaxiaMix())
            assertNull(second.dataStore.data.first()[CampusRepositoryPrefKeys.XIAXIA_MIX])
        } finally {
            job.cancelAndJoin()
            copy.delete()
            first.close()
            second.close()
        }
    }
}
