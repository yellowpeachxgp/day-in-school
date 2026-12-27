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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class XiaxiaPreferencesTest {
    @Test fun xiaxiaWriteRejectsInactiveSessionAndWipeWindow() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_barrier")
        val mix = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT, mapOf(MotionSlot.NAV to "37-nav-flip"))
        val enteredWipe = CompletableDeferred<Unit>()
        val releaseWipe = CompletableDeferred<Unit>()
        try {
            val services = fixture.repository.campusServicesRepository
            services.setXiaxiaMix(mix)

            fixture.repository.deactivateSession()
            assertFailsWith<IllegalStateException> { services.setXiaxiaMix(XiaxiaMix()) }
            assertEquals(mix, services.preferencesFlow.first().xiaxia)

            fixture.repository.activateSession(2L)
            fixture.repository.profileDataWiper.registerBeforeWipeHook("xiaxia_test_barrier") {
                enteredWipe.complete(Unit)
                releaseWipe.await()
            }
            val wipe = async { fixture.repository.profileDataWiper.wipeAllPersonalData() }
            enteredWipe.await()

            assertFailsWith<IllegalStateException> { services.setXiaxiaMix(XiaxiaMix()) }
            releaseWipe.complete(Unit)
            wipe.await()
            assertEquals(XiaxiaMix(), services.preferencesFlow.first().xiaxia)
        } finally {
            releaseWipe.complete(Unit)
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
