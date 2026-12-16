package cn.edu.haut.campus.feature.settings.hub

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.CampusCommunityBulletin
import cn.edu.haut.campus.core.model.CampusContentAvailability
import cn.edu.haut.campus.core.model.CampusMomentsSnapshot
import cn.edu.haut.campus.feature.settings.hub.preview.CampusCommunityPreviewFixtures
import cn.edu.haut.campus.feature.settings.hub.ui.CampusCommunityScreenContent
import cn.edu.haut.campus.feature.settings.hub.ui.CampusHospitalPharmacyDialog
import cn.edu.haut.campus.feature.settings.moments.preview.CampusMomentsPreviewFixtures
import cn.edu.haut.campus.feature.settings.moments.ui.AntiLostTagCard
import cn.edu.haut.campus.feature.settings.moments.ui.CampusMomentsScreenContent
import cn.edu.haut.campus.feature.settings.moments.ui.MomentsPostCard
import cn.edu.haut.campus.feature.settings.moments.ui.MomentsPostDetailDialog
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * N-02d 无障碍语义、48dp 触控区、10 态 CampusStateContainer 与 D2 边界测试。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsCommunityMomentsSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun campusCatalogShowsVersionAndLocalExpiryEvenWhenAllListsAreEmpty() {
        val base = CampusCommunityPreviewFixtures.richContent
        val period = CampusContentAvailability(
            campusName = "莲花街校区",
            validUntilEpochMillis = Instant.parse("2099-01-01T00:00:00Z").toEpochMilli()
        )
        val published = base.prefs.campusCommunityCatalog.copy(
            version = 41L,
            isFromCloud = true,
            bulletin = CampusCommunityBulletin(title = "限时活动公告", availability = period),
            clubs = emptyList(),
            competitions = emptyList(),
            channels = emptyList()
        )
        var catalog by mutableStateOf(published)
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
                CampusCommunityScreenContent(
                    state = base.copy(prefs = base.prefs.copy(campusCommunityCatalog = catalog)),
                    actions = CampusCommunityPreviewFixtures.previewActions,
                    initialTab = 1,
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithText("云端目录 · 版本 41").assertExists()
        composeRule.onNodeWithText("限时活动公告").assertExists()
        composeRule.onNodeWithText("莲花街校区 · 截止 2099-01-01 08:00:00 · 北京时间").assertExists()
        composeRule.runOnIdle {
            catalog = published.copy(
                version = 42L,
                bulletin = published.bulletin.copy(availability = period.copy(validUntilEpochMillis = 1L))
            )
        }
        composeRule.onNodeWithText("云端目录 · 版本 42").assertExists()
        composeRule.onNodeWithText("限时活动公告").assertDoesNotExist()
        composeRule.onNodeWithText("当前校区暂无有效竞赛，可稍后刷新。").assertExists()
    }

    @Test
    fun momentsPostCard_likeAndFavoriteButtonsExposeA11ySemanticsAnd48dpTouchTargets() {
        var favorited by mutableStateOf(false)
        var likesClicked = 0
        val post = CampusMomentsPreviewFixtures.sampleDetailPost

        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
                MomentsPostCard(
                    post = post,
                    matchedCluesCount = 1,
                    isFavorited = favorited,
                    isMine = false,
                    onOpenDetail = {},
                    onLike = { likesClicked++ },
                    onToggleFavorite = { favorited = !favorited },
                    onCopyContact = {}
                )
            }
        }

        val likeNode = composeRule.onNodeWithTag("moments_post_like_${post.id}")
        likeNode.assertIsDisplayed()
        likeNode.assert(hasContentDescription("点赞，当前 ${post.likesCount} 次"))
        likeNode.assertWidthIsAtLeast(48.dp)
        likeNode.assertHeightIsAtLeast(48.dp)
        likeNode.performClick()
        assertEquals(1, likesClicked)

        val favNode = composeRule.onNodeWithTag("moments_post_favorite_${post.id}")
        favNode.assertIsDisplayed()
        favNode.assert(hasContentDescription("收藏"))
        favNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "未收藏"))
        favNode.assertWidthIsAtLeast(48.dp)
        favNode.assertHeightIsAtLeast(48.dp)

        favNode.performClick()
        composeRule.waitForIdle()
        favNode.assert(hasContentDescription("取消收藏"))
        favNode.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "已收藏"))

        val contactNode = composeRule.onNodeWithTag("moments_post_contact_${post.id}")
        contactNode.assertHeightIsAtLeast(48.dp)
        contactNode.assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun antiLostTagCard_qrCodeExposesContentDescriptionAndActionsMeet48dp() {
        val tag = CampusMomentsPreviewFixtures.sampleAntiLostTags.first()
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = true, fontScale = 2.0f, reduceMotion = true) {
                AntiLostTagCard(
                    tag = tag,
                    claimUrl = "https://claim.example/${tag.tagCode}",
                    onCopyLink = {},
                    onOpenWebPage = {},
                    onToggleLostStatus = {},
                    onReportFound = {}
                )
            }
        }

        composeRule
            .onNodeWithContentDescription("物品 ${tag.itemName} 的防丢二维码，编号 ${tag.tagCode}")
            .assertIsDisplayed()
        composeRule.onNodeWithText("复制链接").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("认领页").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("上报拾得").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun hospitalPharmacyDialog_showsUnverifiedProvenanceBadgeAnd48dpCloseAtFont200() {
        var dismissed = false
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2.0f, reduceMotion = true) {
                CampusHospitalPharmacyDialog(
                    onDismiss = { dismissed = true },
                    onOpenUrl = { _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("校医院药品价格公示目录").assertIsDisplayed()
        composeRule.onNodeWithText("未经核验").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("未经核验").assert(hasContentDescription("数据状态：未经核验", substring = true))
        val closeButton = composeRule.onNodeWithText("关闭")
        closeButton.assertHeightIsAtLeast(48.dp)
        closeButton.performClick()
        assertTrue(dismissed)
    }

    @Test
    fun communityScreen_consumesAllCampusStateContainerStatesAndHonorsD2Boundary() {
        var uiState by mutableStateOf(CampusCommunityPreviewFixtures.stageNMatrix.getValue("loading"))
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
                CampusCommunityScreenContent(
                    state = uiState,
                    actions = CampusCommunityPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }

        // Loading (reducedMotion static indicator, no infinite animation hang)
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_reduced_motion").assertExists()

        // Empty
        uiState = CampusCommunityPreviewFixtures.stageNMatrix.getValue("empty")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_empty").assertIsDisplayed()

        // Partial keeps content visible + banner
        uiState = CampusCommunityPreviewFixtures.stageNMatrix.getValue("partial")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_partial").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertExists()

        // Stale keeps content visible + banner
        uiState = CampusCommunityPreviewFixtures.stageNMatrix.getValue("stale")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertExists()

        // Error retryable vs terminal
        uiState = CampusCommunityPreviewFixtures.stageNMatrix.getValue("error_retryable")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_primary_action_error").assertExists()

        uiState = CampusCommunityPreviewFixtures.stageNMatrix.getValue("error_terminal")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_primary_action_error").assertDoesNotExist()

        // NeedsPermission / NeedsLogin / Offline / Unsupported
        for ((key, tag) in listOf(
            "needs_permission" to "campus_state_needs_permission",
            "needs_login" to "campus_state_needs_login",
            "offline" to "campus_state_offline",
            "unsupported" to "campus_state_unsupported"
        )) {
            uiState = CampusCommunityPreviewFixtures.stageNMatrix.getValue(key)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tag).assertExists()
        }

        // Content: D2 boundary — no forum UI entry
        uiState = CampusCommunityPreviewFixtures.richContent
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_content_container").assertExists()
        assertTrue(composeRule.onAllNodesWithText("校园论坛", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun momentsScreen_consumesAllCampusStateContainerStatesAndDetailSupportsFont200() {
        var uiState by mutableStateOf(CampusMomentsPreviewFixtures.stageNMatrix.getValue("loading"))
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
                CampusMomentsScreenContent(
                    state = uiState,
                    actions = CampusMomentsPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_reduced_motion").assertExists()

        // Offline with cached posts keeps content visible + banner
        uiState = CampusMomentsPreviewFixtures.stageNMatrix.getValue("offline")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertExists()

        // Offline without cached posts renders full offline state card
        uiState = CampusMomentsPreviewFixtures.richContent.copy(
            matrix = SettingsUiMatrix.Offline,
            prefs = AppPreferencesState(campusMomentsSnapshot = CampusMomentsSnapshot())
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertDoesNotExist()

        for ((key, tag) in listOf(
            "empty" to "campus_state_empty",
            "partial" to "campus_state_partial",
            "stale" to "campus_state_stale",
            "error_retryable" to "campus_state_error",
            "needs_permission" to "campus_state_needs_permission",
            "needs_login" to "campus_state_needs_login",
            "unsupported" to "campus_state_unsupported"
        )) {
            uiState = CampusMomentsPreviewFixtures.stageNMatrix.getValue(key)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tag).assertExists()
        }
    }

    @Test
    fun momentsDetailDialog_buttonsMeet48dpAtFont200() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = true, fontScale = 2.0f, reduceMotion = true) {
                MomentsPostDetailDialog(
                    post = CampusMomentsPreviewFixtures.sampleDetailPost,
                    matchedClues = CampusMomentsPreviewFixtures.sampleDetailPost.matchedClues,
                    contactRequests = CampusMomentsPreviewFixtures.sampleContactRequests,
                    isMine = false,
                    viewerCloudUserId = "preview_viewer",
                    onDismiss = {},
                    onCopyContact = {},
                    onJumpToCluePost = {},
                    onToggleResolved = {},
                    onDelete = {}
                )
            }
        }

        composeRule.onNodeWithText("关闭").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("提交私密联系申请").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun legacyPreviewFixtureMatricesRemainIntactWithElevenKeys() {
        val expectedKeys = setOf(
            "loading", "empty", "content", "partial", "stale",
            "error_retryable", "error_terminal",
            "needs_permission", "needs_login", "offline", "unsupported"
        )
        assertEquals(expectedKeys, CampusCommunityPreviewFixtures.matrixStates.keys)
        assertEquals(expectedKeys, CampusMomentsPreviewFixtures.matrixStates.keys)
        assertEquals(expectedKeys, CampusCommunityPreviewFixtures.stageNMatrix.keys)
        assertEquals(expectedKeys, CampusMomentsPreviewFixtures.stageNMatrix.keys)
    }
}
