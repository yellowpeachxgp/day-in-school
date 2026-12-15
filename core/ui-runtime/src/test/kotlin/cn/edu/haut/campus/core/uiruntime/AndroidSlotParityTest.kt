package cn.edu.haut.campus.core.uiruntime

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.v2.PluginCommandDeclaration
import cn.edu.haut.campus.core.uiruntime.preview.ExtensionUiPreviewHarness
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 预期来自正式页面的回调，不从待验矩阵反推。逐槽操作真实按钮，并核对派发次数和拒绝原因。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AndroidSlotParityTest {
    @get:Rule val compose = createComposeRule()

    private val routes = checkNotNull(
        Json.parse(File("../../tools/plugin-sdk/test/host-bindings.json").readText()).asObjOrNull
    ).fields.mapValues { (_, values) ->
        checkNotNull(values.asArrOrNull).items.map { checkNotNull(it.stringOrNull()) }.toSet()
    }
    private val show = PluginCommandDeclaration(
        "show", "查看模拟值班信息", "ui.slot.render", type = "show_data", artifactPath = "assets/service.txt"
    )
    private val open = PluginCommandDeclaration(
        "open", "打开示例网站", "network.request", type = "open_url", url = "https://service.example/info"
    )
    private val route = PluginCommandDeclaration("go", "打开校内页面", null, type = "open_host_route")
    private val label = "查看校园服务"
    private val grants = setOf("ui.slot.render", "network.request")

    private fun contribution(slot: String, command: PluginCommandDeclaration) = ExtensionUiContribution(
        pluginId = "org.example.campus", pluginName = "校园服务示例", publisherId = "fixture",
        activeVersion = "1.0.0", slotId = slot, cardId = "help", status = ExtensionContributionStatus.READY,
        card = FeatureUiCardModel(slot, "help", "action-list/v1", "模拟服务", null,
            listOf(FeatureUiNode.ActionButtonNode(label, command.name))),
        commands = listOf(command), grantedPermissions = grants, allowedOrigins = setOf("https://service.example"),
        signedArtifactPaths = setOf("assets/service.txt")
    )

    @Test
    fun everySlotEnforcesTheSameDecisionsAsTheSimulator() {
        assertEquals(routes, ExtensionSlotPolicies.all.mapValues { it.value.routes })
        assertEquals(setOf("library.actions"), ExtensionSlotPolicies.all.filterValues { it.requiresBinding }.keys)
        val current = mutableStateOf(contribution("home.cards", show))
        val bound = mutableStateOf(emptySet<String>())
        val dispatched = mutableListOf<ResolvedDeclarativeCommand>()
        compose.setContent {
            ExtensionUiPreviewHarness {
                ExtensionSlotHost(
                    slotId = current.value.slotId,
                    contributions = listOf(current.value),
                    allowedHostRoutes = bound.value,
                    onCommand = DeclarativeCommandHandler { dispatched.add(it) }
                )
            }
        }
        fun checkButton(card: ExtensionUiContribution, callbacks: Set<String>, denied: String? = null) {
            dispatched.clear()
            current.value = card
            bound.value = callbacks
            val simulated = ExtensionSlotSdk.simulate(card, card.commands.single().name, callbacks)
            val button = compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
            if (denied == null) {
                assertTrue(simulated is DeclarativeCommandDecision.Allowed)
                button.assertIsEnabled().performClick()
                compose.waitForIdle()
                assertEquals(listOf((simulated as DeclarativeCommandDecision.Allowed).command), dispatched)
            } else {
                val failure = simulated as DeclarativeCommandDecision.Blocked
                assertEquals(denied, failure.errorCode)
                button.assertIsNotEnabled().performTouchInput { click() }
                compose.onNodeWithText(failure.message, useUnmergedTree = true).assertExists()
                compose.waitForIdle()
                assertTrue(dispatched.isEmpty())
            }
        }
        routes.forEach { (slot, callbacks) ->
            checkButton(contribution(slot, show), callbacks)
            checkButton(contribution(slot, open), callbacks)
            checkButton(contribution(slot, open).copy(grantedPermissions = setOf("ui.slot.render")),
                callbacks, DeclarativeCommandGate.PERMISSION_DENIED)
            checkButton(contribution(slot, show).copy(signedArtifactPaths = emptySet()),
                callbacks, DeclarativeCommandGate.TARGET_INVALID)
            callbacks.forEach { target ->
                val go = contribution(slot, route.copy(route = target))
                checkButton(go, callbacks)
                checkButton(go, emptySet(), DeclarativeCommandGate.ROUTE_DENIED)
            }
            val foreign = if ("parcel.hub" in callbacks) "home.today" else "parcel.hub"
            checkButton(contribution(slot, route.copy(route = foreign)), callbacks + foreign, DeclarativeCommandGate.ROUTE_DENIED)
        }
    }

    @Test
    fun oldProgramEntryNeverDisplaysSourceAsCampusInformation() {
        val program = show.copy(name = "ping", artifactPath = "dist/index.mjs")
        val legacy = contribution("campus.services", program).copy(signedArtifactPaths = setOf("dist/index.mjs"))
        val decision = ExtensionSlotSdk.simulate(legacy, program.name, emptySet()) as DeclarativeCommandDecision.Blocked
        assertEquals(DeclarativeCommandGate.TARGET_INVALID, decision.errorCode)
        assertTrue(decision.message.contains("请更新"))
        val dispatched = mutableListOf<ResolvedDeclarativeCommand>()
        compose.setContent {
            ExtensionUiPreviewHarness {
                ExtensionSlotHost(
                    slotId = legacy.slotId, contributions = listOf(legacy),
                    onCommand = DeclarativeCommandHandler { dispatched.add(it) }
                )
            }
        }
        compose.onNodeWithText(label).performScrollTo().assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithText(decision.message, useUnmergedTree = true).assertExists()
        assertTrue(dispatched.isEmpty())
    }

    @Test
    fun reservedSlotsInactiveCardsAndTruncatedButtonsDoNotSimulateSuccess() {
        val slot = "settings.entries"
        val item = contribution(slot, show)
        val card = checkNotNull(item.card)
        val overflow = card.copy(nodes = List(4) { FeatureUiNode.TextNode("说明") } + card.nodes)
        fun denied(input: ExtensionUiContribution) =
            (ExtensionSlotSdk.simulate(input, show.name, emptySet()) as DeclarativeCommandDecision.Blocked).errorCode
        assertEquals(ExtensionSlotSdk.SLOT_UNKNOWN, denied(contribution("community.boards", show)))
        assertEquals(ExtensionSlotSdk.SLOT_UNAVAILABLE, denied(item.copy(card = overflow)))
        val hidden = ExtensionSlotSdk.simulate(item, show.name, emptySet(), cardIndex = 3)
        assertEquals(ExtensionSlotSdk.SLOT_UNAVAILABLE, (hidden as DeclarativeCommandDecision.Blocked).errorCode)
        assertEquals(ExtensionSlotSdk.SLOT_UNAVAILABLE, denied(item.copy(status = ExtensionContributionStatus.DISABLED)))
        assertEquals(DeclarativeCommandGate.PERMISSION_DENIED, denied(item.copy(grantedPermissions = emptySet())))
    }
}
