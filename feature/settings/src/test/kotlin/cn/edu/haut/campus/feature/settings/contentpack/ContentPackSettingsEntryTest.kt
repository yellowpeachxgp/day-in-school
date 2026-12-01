package cn.edu.haut.campus.feature.settings.contentpack

import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ContentPackCatalogSnapshot
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.feature.settings.root.data.SettingsDataRouteSection
import java.io.ByteArrayInputStream
import java.security.KeyPairGenerator
import java.util.Base64
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContentPackSettingsEntryTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun tappingTheRealDataSettingsEntryOpensTheScopedCatalog() {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runBlocking { withTimeout(10_000) { sessions.initialize() } }
        compose.setContent {
            SettingsDataRouteSection(
                repository = active.repository,
                onBack = null,
                isHautCampus = true,
                onFeedback = {},
                onRefreshWidgets = {},
                viewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
            )
        }
        compose.onNodeWithText("内容包").assertIsDisplayed().performClick()
        val login = CatalogFailure.AUTH_REQUIRED.messageZh
        compose.waitUntil(10_000) { compose.onAllNodesWithText(login).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(login).assertIsDisplayed()
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithText("内容包").assertIsDisplayed()
    }

    @Test
    fun hostTrustConfigurationAppliesOnlyToTheConfiguredSchool() {
        val publicKey = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().public.encoded
        val encoded = Base64.getEncoder().encodeToString(publicKey)
        val json = """{"study":["$encoded"]}""".toByteArray()
        assertNotNull(decodeHostContentPackTrust(ByteArrayInputStream(json), SchoolId("study")))
        assertNull(decodeHostContentPackTrust(ByteArrayInputStream(json), SchoolId("other")))
        assertNull(decodeHostContentPackTrust(ByteArrayInputStream(ByteArray(16_385)), SchoolId("study")))
    }

    @Test
    fun trustAssetIsPresentInTheNormalSettingsVariant() {
        val assets = RuntimeEnvironment.getApplication().assets
        assets.open("content-packs/trusted-publishers.json").use { input ->
            assertTrue(input.bufferedReader().readText().trim().startsWith("{"))
        }
    }

    @Test
    fun catalogScreenShowsChineseUnsupportedMessageWhenCloudDoesNotEnableCatalog() {
        val snapshot = ContentPackCatalogSnapshot(
            installed = emptyList(),
            directory = null,
            failure = CatalogFailure.UNSUPPORTED
        )
        compose.setContent {
            ContentPackCatalogScreen(
                model = snapshot,
                content = null,
                busy = false,
                notice = null,
                installsEnabled = true,
                onBack = {},
                onRefresh = {},
                onNext = {},
                onInstall = {},
                onOpen = {}
            )
        }
        compose.onNodeWithText("当前云端暂未启用内容包目录").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("Route not found", substring = true).fetchSemanticsNodes().isEmpty())
    }
}
