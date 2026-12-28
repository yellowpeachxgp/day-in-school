package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ProfilePreferencesWipeTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var fixture: RepairTestFixture
    private val services get() = fixture.repository.campusServicesRepository
    private val wiper get() = fixture.repository.profileDataWiper
    private val images = mutableListOf<File>()

    @Before
    fun setUp() {
        fixture = RepairTestFixture.create(context, "prof_preference_wipe")
    }

    @After
    fun tearDown() {
        fixture.close()
        images.forEach { it.delete() }
    }

    private fun image(dir: File = File(context.filesDir, "wallpapers")): File {
        dir.mkdirs()
        return File.createTempFile("custom_theme_wallpaper_", ".jpg", dir).also {
            it.writeText("合成壁纸")
            images.add(it)
        }
    }

    private val pathKey = CampusRepositoryPrefKeys.CUSTOM_WALLPAPER_PATH
    private val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 1, 2, 0xff.toByte(), 0xd9.toByte())
    private val draft = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg)

    @Test
    fun layoutWipeRejectsIncompletePersistedPhaseEvenWithIdleMemory() = runBlocking {
        fixture.awaitInitialCleanup()
        val layout = HomeCardLayout(services.preferencesFlow.first())
        val wipe = wiper.wipeState.value
        val phase = stringPreferencesKey("profile_data_wipe_phase_v1")
        for (blocked in listOf(ProfileDataWipePhase.WIPING, ProfileDataWipePhase.FAILED, ProfileDataWipePhase.CANCELLED)) {
            fixture.dataStore.edit { it[phase] = blocked.name }
            assertTrue(wiper.wipeState.value.allowsAccess)
            assertFalse("未完成清除时不能恢复默认", services.commitHomeCardLayout(wipe, layout, null) { true })
            assertFalse(services.commitHomeCardLayout(wipe, layout, layout.copy(order = layout.order.reversed())) { true })
            assertEquals(layout, HomeCardLayout(services.preferencesFlow.first()))
        }
    }

    @Test
    fun layoutWipeRejectsInFlightFailedAndCancelledUntilSuccessfulRetry() = runBlocking {
        fixture.awaitInitialCleanup()
        val layout = HomeCardLayout(services.preferencesFlow.first())
        val opened = wiper.wipeState.value
        suspend fun assertBlocked() {
            val state = wiper.wipeState.value
            assertFalse(state.allowsAccess)
            for (source in listOf(opened, state)) {
                assertFalse(services.commitHomeCardLayout(source, layout, null) { true })
                assertFalse(services.commitHomeCardLayout(source, layout, layout.copy(order = layout.order.reversed())) { true })
            }
        }
        withTimeout(30_000L) {
            for (phase in listOf(ProfileDataWipePhase.FAILED, ProfileDataWipePhase.CANCELLED)) {
                wiper.registerBeforeWipeHook("layout_test") {
                    assertEquals(ProfileDataWipePhase.WIPING, wiper.wipeState.value.phase)
                    assertBlocked()
                    if (phase == ProfileDataWipePhase.FAILED) throw IOException("合成擦除失败")
                    throw CancellationException("合成擦除取消")
                }
                val failure = runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull()
                assertTrue(if (phase == ProfileDataWipePhase.FAILED) failure is IOException else failure is CancellationException)
                assertEquals(phase, wiper.wipeState.value.phase)
                assertBlocked()
            }
            wiper.registerBeforeWipeHook("layout_test") {}
            wiper.wipeAllPersonalData()
            assertFalse(services.commitHomeCardLayout(opened, layout, null) { true })
            assertTrue(services.commitHomeCardLayout(wiper.wipeState.value, layout, null) { true })
        }
    }

    @Test
    fun layoutWipeWaitsForCancelledWriteAndNoMutationReachesStorage() = runBlocking {
        val armed = AtomicBoolean(false)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val owner = RepairTestFixture.create(context, "layout_cancel", decoratePreferences = { store ->
            object : DataStore<Preferences> by store {
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                    if (armed.compareAndSet(true, false)) {
                        entered.complete(Unit)
                        release.await()
                    }
                    return store.updateData(transform)
                }
            }
        })
        try {
            owner.awaitInitialCleanup()
            val service = owner.repository.campusServicesRepository
            val barrier = owner.repository.profileDataWiper
            val opened = barrier.wipeState.value
            val layout = HomeCardLayout(service.preferencesFlow.first())
            // 在真正删键前核实，不能让后续擦除掩盖取消后写回。
            barrier.registerBeforeWipeHook("layout_cancel") {
                assertNull(owner.dataStore.data.first()[CampusRepositoryPrefKeys.HOME_CARD_ORDER])
            }
            withTimeout(30_000L) {
                armed.set(true)
                val save = async {
                    service.commitHomeCardLayout(opened, layout, layout.copy(order = layout.order.reversed())) { true }
                }
                val wipe = try {
                    entered.await()
                    save.cancel()
                    val pending = async(start = CoroutineStart.UNDISPATCHED) { barrier.wipeAllPersonalData() }
                    assertEquals("事务退出前不得推进代次", opened, barrier.wipeState.value)
                    assertFalse(pending.isCompleted)
                    pending
                } finally {
                    release.complete(Unit)
                }
                save.join()
                assertTrue(save.isCancelled)
                wipe.await()
                assertEquals(ProfileDataWipePhase.SUCCEEDED, barrier.wipeState.value.phase)
            }
        } finally {
            owner.close()
        }
    }

    @Test fun layoutResetCancelledBeforeTransformKeepsAllKeysUntilWipe() = checkCancelledReset(approved = false)
    @Test fun layoutResetCancelledAfterTransformRemovesAllKeysBeforeWipe() = checkCancelledReset(approved = true)

    private fun checkCancelledReset(approved: Boolean) = runBlocking {
        val armed = AtomicBoolean(false)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val exited = CompletableDeferred<Unit>()
        val owner = RepairTestFixture.create(context, "layout_reset", decoratePreferences = { store ->
            object : DataStore<Preferences> by store {
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                    if (!armed.compareAndSet(true, false)) return store.updateData(transform)
                    try {
                        return store.updateData { prefs ->
                            // 两处都在真实事务内暂停，转换完成时尚未写文件。
                            if (!approved) { entered.complete(Unit); release.await() }
                            transform(prefs).also {
                                if (approved) { entered.complete(Unit); release.await() }
                            }
                        }
                    } finally {
                        exited.complete(Unit)
                    }
                }
            }
        })
        try {
            owner.awaitInitialCleanup()
            val service = owner.repository.campusServicesRepository
            val barrier = owner.repository.profileDataWiper
            val opened = barrier.wipeState.value
            val defaults = HomeCardLayout(service.preferencesFlow.first())
            val custom = HomeCardLayout(defaults.order.reversed(), setOf(defaults.order[1]), setOf(defaults.order[2]))
            assertTrue(service.commitHomeCardLayout(opened, defaults, custom) { true })
            assertEquals(custom, HomeCardLayout(service.preferencesFlow.first()))
            val keys = with(CampusRepositoryPrefKeys) {
                setOf<Preferences.Key<*>>(HOME_CARD_ORDER, HIDDEN_HOME_CARDS, FULL_WIDTH_HOME_CARDS)
            }
            val initial = owner.dataStore.data.first().asMap().filterKeys { it in keys }
            assertEquals(keys, initial.keys)
            val checked = CompletableDeferred<Unit>()
            barrier.registerBeforeWipeHook("layout_reset") {
                assertTrue("擦除必须等待恢复默认事务退出", exited.isCompleted)
                // 擦除随即也会删键，必须在此时独立重读文件。
                assertEquals(if (approved) emptyMap() else initial, owner.reopenLayoutKeys(keys))
                checked.complete(Unit)
            }
            withTimeout(30_000L) {
                armed.set(true)
                val cancelled = CompletableDeferred<Unit>()
                val reset = async {
                    try {
                        service.commitHomeCardLayout(opened, custom, null) { true }
                    } catch (failure: CancellationException) {
                        cancelled.complete(Unit)
                        throw failure
                    }
                }
                val wipe = try {
                    entered.await()
                    reset.cancel()
                    val pending = async(start = CoroutineStart.UNDISPATCHED) { barrier.wipeAllPersonalData() }
                    assertFalse(exited.isCompleted)
                    assertFalse(pending.isCompleted)
                    assertEquals("事务退出前不得推进擦除代次", opened, barrier.wipeState.value)
                    pending
                } finally {
                    release.complete(Unit)
                }
                reset.join()
                assertTrue("写入口本身必须传播取消，不能正常返回", cancelled.isCompleted)
                wipe.await()
                assertTrue(checked.isCompleted)
                assertEquals(ProfileDataWipePhase.SUCCEEDED, barrier.wipeState.value.phase)
                assertEquals(opened.generation + 1, barrier.wipeState.value.generation)
                assertTrue(owner.reopenLayoutKeys(keys).isEmpty())
                assertEquals(defaults, HomeCardLayout(service.preferencesFlow.first()))
            }
        } finally {
            owner.close()
        }
    }

    private suspend fun RepairTestFixture.reopenLayoutKeys(keys: Set<Preferences.Key<*>>): Map<Preferences.Key<*>, Any> {
        val copy = File.createTempFile("cis_layout_", ".preferences_pb")
        val job = SupervisorJob()
        try {
            copyPreferencesForRestart(copy)
            val reopened = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) { copy }
            return reopened.data.first().asMap().filterKeys { it in keys }
        } finally {
            job.cancelAndJoin()
            copy.delete()
        }
    }

    /** 旧版本在取色阶段写文件，再把原始路径存入偏好。升级测试直接还原该磁盘状态。 */
    private suspend fun bindLegacyImage(file: File) {
        fixture.dataStore.edit { it[pathKey] = file.absolutePath }
    }

    private suspend fun importImage(owner: RepairTestFixture = fixture): File {
        val service = owner.repository.campusServicesRepository
        service.saveCustomWallpaperTheme(draft, 0xFF123456L, listOf(0xFF123456L), true)
        val file = File(checkNotNull(service.preferencesFlow.first().customWallpaperPath))
        images.add(file)
        assertTrue(file.readBytes().contentEquals(jpeg))
        assertEquals(file.absolutePath, owner.dataStore.data.first()[pathKey])
        assertFalse(owner.dataStore.data.first().asMap().values.any { it.toString().contains(draft) })
        return file
    }

    @Test
    fun latePickerDesktopAndColorResultsCannotRepopulateAfterAnotherWipeInSameSession() = runBlocking {
        val repo = fixture.repository
        val session = checkNotNull(repo.sessionGeneration)
        // 两端都是已清除，单独比较阶段或会话均无法识别迟到回调。
        wiper.wipeAllPersonalData()
        val start = wiper.wipeState.value
        val release = CompletableDeferred<Unit>()
        val callbacks = listOf(draft to false, draft to true, null to false).map { (path, glass) ->
            async(start = CoroutineStart.UNDISPATCHED) {
                val read = checkNotNull(WallpaperReadScope.capture(repo))
                release.await()
                read.commit(repo, path, 0xFF123456L, listOf(0xFF123456L), glass)
            }
        }

        wiper.wipeAllPersonalData()
        assertEquals(session, repo.sessionGeneration)
        assertEquals(start.phase, wiper.wipeState.value.phase)
        assertTrue(start.generation < wiper.wipeState.value.generation)
        val dir = File(context.filesDir, "wallpapers")
        val files = dir.list().orEmpty().toSet()
        val cleared = fixture.dataStore.data.first()
        release.complete(Unit)
        callbacks.forEach { assertFalse(it.await()) }
        assertEquals(files, dir.list().orEmpty().toSet())
        assertEquals(cleared, fixture.dataStore.data.first())
        assertNull(cleared[pathKey])
        assertNull(cleared[CampusRepositoryPrefKeys.EXTRACTED_WALLPAPER_COLORS])
        assertNull(cleared[CampusRepositoryPrefKeys.CUSTOM_THEME_SEED_ARGB])

        val fresh = checkNotNull(WallpaperReadScope.capture(repo))
        assertTrue(fresh.commit(repo, draft, 1L, listOf(1L)))
        val image = File(checkNotNull(fixture.dataStore.data.first()[pathKey]))
        images.add(image)
        assertTrue(image.isFile)
    }

    @Test
    fun wallpaperReadCannotBeUsedByAnotherProfileWithMatchingGenerations() = runBlocking {
        val other = RepairTestFixture.create(context, "prof_other_wallpaper_read")
        try {
            val read = checkNotNull(WallpaperReadScope.capture(fixture.repository))
            val before = other.dataStore.data.first()
            assertFalse(read.commit(other.repository, draft, 1L, listOf(1L)))
            assertEquals(before, other.dataStore.data.first())
        } finally {
            other.close()
        }
    }

    @Test
    fun wipeRemovesPersonalKeysAndImportedImageWithoutResettingPrivacyOrRevocation() = runBlocking {
        val own = importImage()
        val second = RepairTestFixture.create(context, "prof_preference_other")
        try {
            val otherServices = second.repository.campusServicesRepository
            val other = importImage(second)
            otherServices.saveCustomCampusZonesJson("[2]")
            services.completeOnboarding()
            services.updateWallpaperVisualParams(0.5f, 4f, 0.8f)
            services.saveCanteenDishReview("canteen", "合成菜品", stars = 4, comment = "个人评价")
            services.setSelectedCampusId("campus_test")
            services.saveCustomCampusZonesJson("[1]")
            services.saveCustomChannelUrl("group", "https://example.invalid/channel")
            services.saveCustomClubGroupNumber("club", "合成群号")
            services.markMealRecommendNotified("合成用餐时段")
            services.setSelectedFocusMinutes(42)
            val catalog = stringPreferencesKey("library_seat_planning_catalog_v1")
            val unknown = stringPreferencesKey("synthetic_personal_preference")
            val keys = with(CampusRepositoryPrefKeys) {
                fixture.dataStore.edit {
                    it[LAST_UTILITY_DAILY_NOTIFY_DATE] = "2026-12-15"
                    it[PROXY_HOST] = "example.invalid"
                    it[PROXY_CUSTOM_PREFIX] = "https://example.invalid/"
                    it[HOME_CARD_ORDER] = "合成布局"
                    it[catalog] = "合成目录"
                    it[unknown] = "合成偏好"
                    it[CLOUD_IDENTITY_GENERATION] = 7L
                    it[GPA_PRIVACY] = true
                    it[WIDGET_DEFAULT_PRIVACY_MODE] = true
                    it[REMINDERS_ENABLED] = false
                    it[MEAL_RECOMMEND_ENABLED] = false
                }
                setOf<Preferences.Key<*>>(
                    CUSTOM_WALLPAPER_PATH, CUSTOM_THEME_SEED_ARGB, EXTRACTED_WALLPAPER_COLORS,
                    WALLPAPER_ALPHA, WALLPAPER_BLUR_DP, WALLPAPER_CARD_ALPHA, THEME_PALETTE_KEY,
                    UI_DESIGN_STYLE, DYNAMIC_COLOR, CANTEEN_DISH_REVIEWS, CUSTOM_CAMPUS_ZONES_JSON,
                    SELECTED_CAMPUS_ID, CUSTOM_CHANNEL_URLS, CUSTOM_CLUB_GROUPS, LAST_MEAL_RECOMMEND_BLOCK_KEY,
                    LAST_UTILITY_DAILY_NOTIFY_DATE, SELECTED_FOCUS_MINUTES, PROXY_HOST, PROXY_CUSTOM_PREFIX,
                    HOME_CARD_ORDER, catalog, unknown
                )
            }
            val initial = fixture.dataStore.data.first().asMap()
            assertTrue(initial.keys.containsAll(keys))
            assertEquals("个人评价", services.getCanteenDishReviewsSnapshot().single().comment)
            assertTrue(own.isFile)

            wiper.wipeAllPersonalData()

            assertEquals(ProfileDataWipePhase.SUCCEEDED, wiper.wipeState.value.phase)
            val cleared = fixture.dataStore.data.first()
            assertEquals(emptySet<Preferences.Key<*>>(), cleared.asMap().keys.intersect(keys))
            assertFalse(own.exists())
            assertTrue(other.isFile)
            assertEquals(other.absolutePath, otherServices.preferencesFlow.first().customWallpaperPath)
            assertEquals("[2]", otherServices.preferencesFlow.first().customCampusZonesJson)
            assertEquals(8L, cleared[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION])
            assertTrue(cleared[CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_TOMBSTONE]?.startsWith(":8:") == true)
            val state = services.preferencesFlow.first()
            assertFalse(state.hasCompletedOnboarding)
            assertFalse(state.autoSyncEnabled)
            assertTrue(state.gpaPrivacyShieldEnabled && state.widgetDefaultPrivacyMode)
            assertFalse(state.reminderConfig.enabled)
            assertFalse(state.mealRecommendEnabled)
            assertNull(state.customWallpaperPath)
            assertTrue(state.extractedWallpaperColors.isEmpty())
            assertTrue(state.customChannelUrls.isEmpty() && state.customClubGroupNumbers.isEmpty())
            assertTrue(state.canteenDishReviews.isEmpty())
            assertTrue(services.getCanteenDishReviewsSnapshot().isEmpty())
            assertEquals("auto", state.selectedCampusId)
            assertEquals("[]", state.customCampusZonesJson)
            assertNull(state.lastMealRecommendBlockKey)
            assertNull(state.lastUtilityDailyNotifyDate)
            services.completeOnboarding()
            assertTrue(fixture.dataStore.data.first().asMap().keys.intersect(keys).isEmpty())
        } finally {
            second.close()
        }
    }

    @Test
    fun failedWallpaperRemovalKeepsPathForRetryAndNeverDeletesExternalSource() = runBlocking {
        val blocked = image()
        assertTrue(blocked.delete() && blocked.mkdir())
        bindLegacyImage(blocked)
        assertTrue(runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull() is IOException)
        assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
        assertEquals(blocked.absolutePath, fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CUSTOM_WALLPAPER_PATH])
        assertTrue(blocked.delete())
        blocked.writeText("合成壁纸")
        assertTrue(wiper.resumePendingWipe())
        assertFalse(blocked.exists())
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CUSTOM_WALLPAPER_PATH])

        val external = image(context.cacheDir)
        bindLegacyImage(external)
        wiper.wipeAllPersonalData()
        assertTrue(external.isFile)
        assertNull(services.preferencesFlow.first().customWallpaperPath)
    }

    @Test
    fun switchingAndClearingWallpaperRemovesOnlyThePreviousImport() = runBlocking {
        val first = image()
        bindLegacyImage(first)
        val second = importImage()
        val replacement = importImage()
        assertFalse(second.exists())
        assertFalse(first.exists())
        assertTrue(replacement.isFile)
        services.clearCustomWallpaperTheme()
        assertFalse(replacement.exists())
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CUSTOM_THEME_SEED_ARGB])
    }

    @Test
    fun restartBeforeImageCommitDiscardsOnlyThePartialCopyAndKeepsOldTheme() = runBlocking {
        val old = importImage()
        val other = image()
        val partial = newWallpaperTarget(context, fixture.profile.id).also { images.add(it) }
        fixture.dataStore.edit { it[pathKey] = WallpaperSwap(old.absolutePath, partial.absolutePath).encode() }
        partial.writeBytes(jpeg.copyOf(3))
        // 模拟写到一半进程退出，重新订阅偏好时没有原导入协程或草稿可用。
        assertEquals(old.absolutePath, services.preferencesFlow.first().customWallpaperPath)
        assertEquals(old.absolutePath, fixture.dataStore.data.first()[pathKey])
        assertTrue(old.isFile && other.isFile)
        assertFalse(partial.exists())
        wiper.wipeAllPersonalData()
        assertFalse(old.exists())
        assertTrue(other.isFile)
    }

    @Test
    fun firstImportInterruptedBeforeCreationOrDuringWriteCanBeWipedWithoutOpeningTheme() = runBlocking {
        val other = image()
        for (started in listOf(false, true)) {
            val pending = newWallpaperTarget(context, fixture.profile.id).also { images.add(it) }
            val record = WallpaperSwap(null, pending.absolutePath).encode()
            fixture.dataStore.edit { it[pathKey] = record }
            if (started) pending.writeBytes(jpeg.copyOf(2))
            assertNull(visibleWallpaper(record))
            wiper.wipeAllPersonalData()
            assertFalse(pending.exists())
            assertNull(fixture.dataStore.data.first()[pathKey])
            assertTrue(other.isFile)
        }
    }

    @Test
    fun restartAfterCommitKeepsNewFileAndRetriesOnlyOldFileRemoval() = runBlocking {
        val old = image()
        val fresh = importImage()
        val unclaimed = image()
        val record = WallpaperSwap(fresh.absolutePath, old.absolutePath).encode()
        fixture.dataStore.edit { it[pathKey] = record }
        assertTrue(old.delete() && old.mkdir())
        assertEquals(fresh.absolutePath, services.preferencesFlow.first().customWallpaperPath)
        assertEquals(record, fixture.dataStore.data.first()[pathKey])
        assertTrue(old.delete())
        old.writeText("合成旧图")
        assertEquals(fresh.absolutePath, services.preferencesFlow.first().customWallpaperPath)
        assertFalse(old.exists())
        assertEquals(fresh.absolutePath, fixture.dataStore.data.first()[pathKey])
        assertTrue(fresh.isFile && unclaimed.isFile)
    }

    @Test
    fun cannotAdoptAnotherProfilesPathOrInjectCleanupInstructions() = runBlocking {
        val own = importImage()
        val second = RepairTestFixture.create(context, "prof_other_import")
        try {
            val foreign = importImage(second)
            val external = image(context.cacheDir)
            assertTrue(runCatching { WallpaperSwap(own.absolutePath, foreign.absolutePath) }.isFailure)
            val forged = WallpaperSwap(null, foreign.absolutePath).encode()
            for (input in listOf(foreign.absolutePath, external.absolutePath, forged, "data:image/jpeg;base64,AA==")) {
                assertTrue(runCatching { services.saveCustomWallpaperTheme(input, 1L, emptyList()) }.isFailure)
                assertEquals(own.absolutePath, fixture.dataStore.data.first()[pathKey])
                assertTrue(own.isFile && foreign.isFile && external.isFile)
            }
            wiper.wipeAllPersonalData()
            assertFalse(own.exists())
            assertTrue(foreign.isFile && external.isFile)
        } finally {
            second.close()
        }
    }

    @Test
    fun pendingCleanupNeverFollowsLinksAndFailedWipeRetainsBothReferences() = runBlocking {
        val own = importImage()
        val external = image(context.cacheDir)
        val pending = newWallpaperTarget(context, fixture.profile.id).also { images.add(it) }
        val record = WallpaperSwap(own.absolutePath, pending.absolutePath).encode()
        fixture.dataStore.edit { it[pathKey] = record }
        Files.createSymbolicLink(pending.toPath(), external.toPath())
        assertTrue(runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull() is IOException)
        assertEquals(record, fixture.dataStore.data.first()[pathKey])
        assertTrue(external.isFile)
        Files.delete(pending.toPath())
        assertTrue(wiper.resumePendingWipe())
        assertFalse(own.exists())
        assertTrue(external.isFile)
    }
}
