package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

    private suspend fun bindImage(file: File) {
        services.saveCustomWallpaperTheme(file.absolutePath, 0xFF123456L, listOf(0xFF123456L), true)
    }

    @Test
    fun wipeRemovesPersonalKeysAndImportedImageWithoutResettingPrivacyOrRevocation() = runBlocking {
        val own = image()
        val other = image()
        val second = RepairTestFixture.create(context, "prof_preference_other")
        try {
            val otherServices = second.repository.campusServicesRepository
            otherServices.saveCustomWallpaperTheme(other.absolutePath, 0xFFAABBCCL, listOf(0xFFAABBCCL))
            otherServices.saveCustomCampusZonesJson("[2]")
            services.completeOnboarding()
            bindImage(own)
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
        bindImage(blocked)
        assertTrue(runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull() is IOException)
        assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
        assertEquals(blocked.absolutePath, fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CUSTOM_WALLPAPER_PATH])
        assertTrue(blocked.delete())
        blocked.writeText("合成壁纸")
        assertTrue(wiper.resumePendingWipe())
        assertFalse(blocked.exists())
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CUSTOM_WALLPAPER_PATH])

        val external = image(context.cacheDir)
        bindImage(external)
        wiper.wipeAllPersonalData()
        assertTrue(external.isFile)
        assertNull(services.preferencesFlow.first().customWallpaperPath)
    }

    @Test
    fun switchingAndClearingWallpaperRemovesOnlyThePreviousImport() = runBlocking {
        val first = image()
        val replacement = image()
        bindImage(first)
        bindImage(replacement)
        assertFalse(first.exists())
        assertTrue(replacement.isFile)
        services.clearCustomWallpaperTheme()
        assertFalse(replacement.exists())
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CUSTOM_THEME_SEED_ARGB])
    }
}
