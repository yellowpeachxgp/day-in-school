package cn.edu.haut.campus.feature.settings.cloud

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.NativeOidcLoginResult
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.CloudAccountBookings
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.CloudLoginSupersededException
import cn.edu.haut.campus.core.database.CloudUnlinkConfirmation
import cn.edu.haut.campus.core.database.CloudUnlinkResult
import cn.edu.haut.campus.core.database.InstalledExtensionPluginEntity
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiState
import cn.edu.haut.campus.feature.settings.cloud.ui.NativeCloudLogin
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w480dp-h960dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class XPeachCloudRouteTest {
    @get:Rule val compose = createComposeRule()

    private val actions = mutableStateOf(CloudActions("合成档案甲", 1L))
    private val profileGeneration = mutableStateOf<Long?>(1L)
    private val cloudGeneration = mutableStateOf<Long?>(1L)
    private val alpha = account("甲", 1L, "2041-05-08", 123_000L)
    private val beta = account("乙", 2L, "2041-06-09", 456_000L)
    private val state = mutableStateOf(XPeachCloudUiState(accountBookings = alpha))

    @Test
    fun routeHidesDateSeatAndPaymentWheneverBindingAndSnapshotArriveInEitherOrder() {
        showRoute()
        assertHistory(alpha, visible = true)

        compose.runOnIdle { cloudGeneration.value = null }
        assertHistory(alpha, visible = false)
        compose.runOnIdle { cloudGeneration.value = 2L }
        assertHistory(alpha, visible = false)
        assertHistory(beta, visible = false)
        compose.runOnIdle { state.value = XPeachCloudUiState(accountBookings = beta) }
        assertHistory(beta, visible = true)
        assertHistory(alpha, visible = false)

        val returned = alpha.copy(cloudGeneration = 3L)
        compose.runOnIdle { state.value = XPeachCloudUiState(accountBookings = returned) }
        assertHistory(beta, visible = false)
        assertHistory(alpha, visible = false)
        compose.runOnIdle { cloudGeneration.value = 3L }
        assertHistory(returned, visible = true)
        assertHistory(beta, visible = false)
    }

    @Test
    fun loginStaysLockedThroughSaveAndContainsSupersededResultInCurrentDialog() {
        val source = actions.value
        showRoute()
        submitLogin()
        compose.onNodeWithText("正在保存云账号…").assertIsDisplayed()
        compose.onNodeWithText("关闭").assertIsNotEnabled()
        compose.onNodeWithText("正在登录…").assertIsNotEnabled()
        assertEquals(1, source.saveCalls)

        compose.runOnIdle {
            source.cloudGeneration = 2L
            cloudGeneration.value = 2L
            state.value = XPeachCloudUiState(accountBookings = beta)
            source.saveResult.completeExceptionally(CloudLoginSupersededException())
        }
        compose.onNodeWithText("云端会话已变化，请重新发起登录").assertIsDisplayed()
        compose.onNodeWithText("关闭").assertIsEnabled().performClick()
        assertHistory(beta, visible = true)
        assertHistory(alpha, visible = false)
    }

    @Test
    fun successfulSaveClosesDialogAndPublishesOnlyCommittedAccount() {
        val source = actions.value
        showRoute()
        submitLogin()
        compose.onNodeWithText("正在保存云账号…").assertIsDisplayed()
        compose.runOnIdle {
            source.cloudGeneration = 2L
            cloudGeneration.value = 2L
            state.value = XPeachCloudUiState(accountBookings = beta)
            source.saveResult.complete(checkNotNull(beta.binding))
        }
        compose.onNodeWithText("登录云账号", substring = false).assertDoesNotExist()
        assertHistory(beta, visible = true)
        assertHistory(alpha, visible = false)
    }

    @Test
    fun oldProfileSaveFailureCannotReopenDialogOrPublishFeedbackInNewProfile() {
        val source = actions.value
        showRoute()
        submitLogin()
        compose.onNodeWithText("正在保存云账号…").assertIsDisplayed()
        compose.runOnIdle {
            source.active = false
            profileGeneration.value = null
        }
        compose.onNodeWithText("正在保存云账号…").assertDoesNotExist()
        val next = CloudActions("合成档案乙", 2L)
        compose.runOnIdle {
            actions.value = next
            profileGeneration.value = 2L
            cloudGeneration.value = 1L
            // 新档案已激活但快照仍为旧档案，旧账务和诊断必须隐藏。
        }
        assertHistory(alpha, visible = false)
        compose.runOnIdle {
            source.saveResult.completeExceptionally(IllegalStateException("合成旧档案错误"))
            state.value = XPeachCloudUiState(accountBookings = beta.copy(
                profileId = next.profileId,
                profileGeneration = 2L,
                cloudGeneration = 1L,
                binding = beta.binding?.copy(profileId = next.profileId)
            ))
        }
        assertHistory(beta, visible = true)
        assertHistory(alpha, visible = false)
        compose.onNodeWithText("合成旧档案错误").assertDoesNotExist()
        compose.onNodeWithText("登录未能完成，请重试").assertDoesNotExist()
        compose.onNodeWithText("登录云账号", substring = false).assertDoesNotExist()
    }

    private fun showRoute() {
        compose.setContent {
            MaterialTheme {
                Surface {
                    XPeachCloudRouteContent(
                        state.value, actions.value, profileGeneration.value, cloudGeneration.value, onBack = {},
                        login = NativeCloudLogin { _, _, _, _ ->
                            NativeOidcLoginResult.Success(XpeachCloudAccountProfile(
                                "合成新云用户", "合成发行方", "合成主体", "合成新名称", 0L, linkedAtEpochMillis = 0L
                            ))
                        }
                    )
                }
            }
        }
    }

    private fun submitLogin() {
        compose.onNodeWithText("切换或重新登录云账号").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("用户名或邮箱")).performTextReplacement("合成名称")
        compose.onNode(hasSetTextAction() and hasText("登录密码")).performTextReplacement("合成输入")
        compose.onNodeWithText("登录", substring = false).performScrollTo().performClick()
    }

    private fun assertHistory(account: CloudAccountBookings, visible: Boolean) {
        val plan = account.plans.single()
        val labels = listOf(plan.targetLocalDate, plan.preferredSeatLabel, plan.lastDiagnosticMessage.orEmpty(),
            "已结算 (${plan.priceMicropeach / 10_000.0} 🍑)")
        for (label in labels) {
            val node = compose.onNodeWithText(label, substring = true)
            if (visible) node.performScrollTo().assertIsDisplayed() else node.assertDoesNotExist()
        }
    }

    private fun account(label: String, generation: Long, date: String, amount: Long): CloudAccountBookings {
        val id = "合成云用户$label"
        val profileId = "合成档案甲"
        val binding = CloudIdentityBindingEntity(
            profileId, id, "合成发行方", "合成主体$label", "合成云账号$label", amount,
            linkedAtEpochMillis = 1L, updatedAtEpochMillis = generation
        )
        val plan = LibraryBookingPlanEntity(
            id = "合成计划$label", schoolId = "合成学校", executionMode = "CLOUD_HOSTED", targetLocalDate = date,
            targetLocalTime = "08:30", timezoneId = "Asia/Shanghai", precheckAtEpochMillis = 1L,
            finalCheckAtEpochMillis = 2L, fireAtEpochMillis = 3L, precheckStatus = "ARMED", finalCheckStatus = "ARMED",
            fireStatus = "合成状态", preferredAreaName = "合成阅览区", preferredSeatLabel = "专属座位$label",
            allowAlternativeSeat = false, cloudJobId = null, externalBookingId = null, evidenceSha256 = null,
            priceMicropeach = amount, paymentState = "PAID", status = "合成状态", stateVersion = 1, generation = 1,
            lastDiagnosticMessage = "合成诊断$label", createdAtEpochMillis = 0L, updatedAtEpochMillis = 0L,
            ownerCloudUserId = id
        )
        return CloudAccountBookings(profileId, 1L, generation, binding, listOf(plan))
    }

    private class CloudActions(override val profileId: String, private val profileGeneration: Long) : XPeachCloudUiAction {
        var cloudGeneration = 1L
        var active = true
        var saveCalls = 0
        val saveResult = CompletableDeferred<CloudIdentityBindingEntity>()

        override fun isCurrentProfileSession() = active
        override suspend fun captureCloudLoginScope() = CloudLoginScope(profileId, profileGeneration, cloudGeneration)
        override suspend fun saveVerifiedXpeachCloudAccount(
            profile: XpeachCloudAccountProfile, expected: CloudLoginScope
        ): CloudIdentityBindingEntity {
            check(captureCloudLoginScope() == expected)
            saveCalls++
            return saveResult.await()
        }

        override suspend fun ensureDefaultReferencePluginsInstalled() = Unit
        override suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> = Result.failure(IllegalStateException())
        override suspend fun refreshXpeachWalletBalance(): Double? = null
        override suspend fun prepareCloudUnlink(expectedCloudUserId: String): CloudUnlinkConfirmation = error("合成页面未发起解绑")
        override suspend fun unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation: CloudUnlinkConfirmation) =
            CloudUnlinkResult.REJECTED
        override suspend fun verifyPendingCloudUnlink() = CloudUnlinkResult.ENDED_UNVERIFIED
        override suspend fun reconfirmAndRestoreCloudBookingPlans() = syncWithCampusCloud()
        override suspend fun upsertExtensionPlugin(entity: InstalledExtensionPluginEntity) = Unit
        override suspend fun removeExtensionPlugin(pluginId: String) = Unit
    }
}
