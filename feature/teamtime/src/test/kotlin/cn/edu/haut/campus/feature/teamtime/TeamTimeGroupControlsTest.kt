package cn.edu.haut.campus.feature.teamtime

import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import cn.edu.haut.campus.core.community.CommunityError
import cn.edu.haut.campus.core.community.CommunityErrorKind
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.GroupInviteReceipt
import cn.edu.haut.campus.core.community.GroupMemberInfo
import cn.edu.haut.campus.core.community.GroupMemberRole
import cn.edu.haut.campus.core.community.GroupMemberRoster
import cn.edu.haut.campus.core.community.GroupMembershipPort
import cn.edu.haut.campus.core.community.JoinedGroupSummary
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.feature.teamtime.preview.TeamTimePreviewFixtures
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeStatus
import cn.edu.haut.campus.feature.teamtime.ui.TeamTimeGroupControls
import cn.edu.haut.campus.feature.teamtime.ui.TeamTimeScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 复用阶段 S 页面状态样例，通过真实群组控件执行合成交互。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class TeamTimeGroupControlsTest {
    @get:Rule val compose = createComposeRule()

    private var enteredGroup: String? = null
    private var exitedGroup: String? = null
    private var updatedRole: GroupMemberRole? = null

    @Test
    fun expiredInviteGolden() {
        val port = SyntheticMembership("study", failFirstJoin = true)
        launch(port, selected = false)
        compose.onNodeWithText("邀请码加入").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("邀请码")).performScrollTo().performTextReplacement("Synthetic_84g9xQ")
        compose.onNodeWithText("加入").performScrollTo().performClick()
        compose.onNodeWithText("邀请码已过期", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("group-panel").captureRoboImage()
        assertNull(enteredGroup)

        compose.onNode(hasSetTextAction() and hasText("邀请码")).performScrollTo().performTextReplacement("Synthetic_84g9xR")
        compose.onNodeWithText("加入").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(port.id, enteredGroup) }
    }

    @Test
    fun groupInviteAndRosterGolden() {
        val port = SyntheticMembership("study")
        launch(port, selected = true)
        compose.onNodeWithText("成员与邀请").performScrollTo().performClick()
        compose.onNodeWithText("生成邀请码").performScrollTo().performClick()
        compose.onNodeWithText("Synthetic_84g9xQ").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("group-panel").captureRoboImage()

        compose.onNodeWithText("转让群主").performScrollTo().performClick()
        compose.onNodeWithText("确认转让群主", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("确认").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(GroupMemberRole.MEMBER, updatedRole) }

        compose.onNodeWithText("退出群组").performScrollTo().performClick()
        compose.onNodeWithText("确认退出当前群组", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("确认").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(port.id, exitedGroup)
            assertEquals("owner", port.removedMembership)
        }
    }

    @Test
    fun inviteOfAnotherTypeDoesNotOpenCurrentFeature() {
        val port = SyntheticMembership("dorm")
        launch(port, selected = false)
        compose.onNodeWithText("邀请码加入").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("邀请码")).performScrollTo().performTextReplacement("Synthetic_84g9xQ")
        compose.onNodeWithText("加入").performScrollTo().performClick()
        compose.onNodeWithText("请到", substring = true).performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertNull(enteredGroup) }
    }

    private fun launch(port: SyntheticMembership, selected: Boolean) {
        val status = if (selected) TeamTimeStatus.CONTENT else TeamTimeStatus.EMPTY
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                TeamTimeScreen(
                    TeamTimePreviewFixtures.stateFor(status).copy(candidates = emptyList(), poll = null),
                    onAction = {},
                    groupControls = {
                        TeamTimeGroupControls(
                            port = port,
                            inviteZone = java.time.ZoneId.of("Asia/Shanghai"),
                            groupId = port.id.takeIf { selected },
                            enabled = true,
                            onJoined = { enteredGroup = it },
                            onLeft = { exitedGroup = it },
                            onRosterChanged = { _, roster -> updatedRole = roster?.ownRole },
                        )
                    },
                )
            }
        }
    }

    private class SyntheticMembership(
        private val type: String,
        private var failFirstJoin: Boolean = false,
    ) : GroupMembershipPort {
        val id = "synthetic-group"
        var removedMembership: String? = null
        private var ownRole = GroupMemberRole.OWNER
        private var otherRole = GroupMemberRole.MEMBER

        override suspend fun roster(groupId: String) = success(GroupMemberRoster(listOf(
            GroupMemberInfo("owner", "合成群主", ownRole, isSelf = true),
            GroupMemberInfo("member", "合成成员", otherRole, isSelf = false),
        )))

        override suspend fun invite(groupId: String, expiresAt: Instant, maxUses: Int, key: String) =
            success(GroupInviteReceipt("Synthetic_84g9xQ", Instant.parse("2027-01-01T12:00:00Z"), maxUses))

        override suspend fun join(code: String, key: String): CommunityResult<String> {
            if (failFirstJoin) {
                failFirstJoin = false
                return CommunityResult.Failure(CommunityError(CommunityErrorKind.HTTP, "GROUP_INVITE_EXPIRED", "合成过期回执"))
            }
            return success(id)
        }

        override suspend fun joinedGroup(groupId: String) = success(JoinedGroupSummary(id, "合成群组", type))

        override suspend fun changeRole(groupId: String, memberId: String, role: GroupMemberRole, key: String): CommunityResult<Unit> {
            check(memberId == "member")
            otherRole = role
            if (role == GroupMemberRole.OWNER) ownRole = GroupMemberRole.MEMBER
            return success(Unit)
        }

        override suspend fun remove(groupId: String, memberId: String, key: String): CommunityResult<Unit> {
            removedMembership = memberId
            return success(Unit)
        }

        private fun <T> success(value: T) = CommunityResult.Success(
            value,
            DataProvenance(
                providerId = "synthetic-group",
                schoolId = SchoolId("haut"),
                accountId = AccountId("synthetic"),
                sourceSystem = "local-test",
                completeness = SnapshotCompleteness.COMPLETE,
                trust = VerificationLevel.UNVERIFIED,
                schemaVersion = 1,
            ),
            Staleness.FRESH,
        )
    }
}
