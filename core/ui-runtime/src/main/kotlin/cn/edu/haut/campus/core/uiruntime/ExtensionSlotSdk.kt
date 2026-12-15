package cn.edu.haut.campus.core.uiruntime

import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.v2.ExtensionManifestV2Codec
import cn.edu.haut.campus.core.packages.v2.PluginCommandDeclaration
import java.util.Collections

data class ExtensionSlotPolicy(
    val slotId: String,
    val maxItems: Int,
    val maxNodes: Int,
    val maxHeightDp: Int,
    val routes: Set<String> = emptySet(),
    val requiresBinding: Boolean = false
)

/** 随宿主发布的只读矩阵。槽位集合仍按安装器的正式契约核对，不接受插件自报的能力。 */
object ExtensionSlotPolicies {
    private val matrix = checkNotNull(
        ExtensionSlotPolicies::class.java.getResourceAsStream("/cis-plugin-sdk/android-slot-matrix.json")
    ).bufferedReader(Charsets.UTF_8).use { Json.parse(it.readText()) }

    private fun JsonValue.strings(key: String): Set<String> {
        val values = checkNotNull(arr(key)).map { checkNotNull(it.stringOrNull()).also { s -> check(s.isNotBlank()) } }
        return Collections.unmodifiableSet(values.toSet().also { check(it.size == values.size) })
    }

    internal fun message(key: String): String = checkNotNull(matrix.obj("messages")?.str(key))
    val commands: Set<String> = matrix.strings("commands")
    private val codeExtensions = matrix.strings("non_display_extensions")
    fun isDisplayPath(path: String): Boolean = path.substringAfterLast('.', "").lowercase() !in codeExtensions

    val all: Map<String, ExtensionSlotPolicy> = run {
        check(matrix.obj("host_api")?.intOrNull() == 2)
        val slots = checkNotNull(matrix.arr("slots")).map { row ->
            fun limit(key: String) = checkNotNull(row.obj(key)?.intOrNull()).also { check(it > 0) }
            ExtensionSlotPolicy(
                slotId = checkNotNull(row.str("id")),
                maxItems = limit("max_items"),
                maxNodes = limit("max_nodes"),
                maxHeightDp = limit("max_height_dp"),
                routes = row.strings("routes"),
                requiresBinding = row.obj("requires_binding")?.boolOrNull() ?: false
            )
        }
        val indexed = slots.associateBy { it.slotId }
        check(indexed.size == slots.size && indexed.keys == ExtensionManifestV2Codec.SUPPORTED_UI_SLOTS)
        Collections.unmodifiableMap(indexed)
    }

    fun policyFor(slotId: String): ExtensionSlotPolicy? = all[slotId]
}

/** 模拟和正式按钮走同一个判定。调用者只能缩小公开路由集合，不能自行开放路由。 */
object ExtensionSlotSdk {
    const val SLOT_UNKNOWN = "PLUGIN_SLOT_UNKNOWN"
    const val SLOT_UNAVAILABLE = "PLUGIN_SLOT_UNAVAILABLE"

    fun simulate(
        contribution: ExtensionUiContribution,
        commandName: String,
        boundRoutes: Set<String>,
        cardIndex: Int = 0
    ): DeclarativeCommandDecision {
        val policy = ExtensionSlotPolicies.policyFor(contribution.slotId) ?: return unknownSlot()
        if (contribution.status == ExtensionContributionStatus.PERMISSION_DENIED) return missingRenderPermission()
        val card = contribution.card
        if (cardIndex !in 0 until policy.maxItems ||
            contribution.status != ExtensionContributionStatus.READY || card == null || card.slot != policy.slotId ||
            card.nodes.take(policy.maxNodes).none { it is FeatureUiNode.ActionButtonNode && it.command == commandName }
        ) {
            return DeclarativeCommandDecision.Blocked(SLOT_UNAVAILABLE, ExtensionSlotPolicies.message("unavailable"))
        }
        return resolve(
            contribution.slotId, contribution.pluginId, commandName, contribution.commands,
            contribution.grantedPermissions, contribution.allowedOrigins, boundRoutes, contribution.signedArtifactPaths
        )
    }

    internal fun resolve(
        slotId: String,
        pluginId: String,
        commandName: String,
        declarations: List<PluginCommandDeclaration>,
        grantedPermissions: Set<String>,
        allowedOrigins: Set<String>,
        allowedHostRoutes: Set<String>,
        signedArtifactPaths: Set<String>?
    ): DeclarativeCommandDecision {
        val policy = ExtensionSlotPolicies.policyFor(slotId) ?: return unknownSlot()
        val decision = DeclarativeCommandGate.resolve(
            pluginId, commandName, declarations, grantedPermissions, allowedOrigins,
            policy.routes.intersect(allowedHostRoutes)
        )
        if (decision !is DeclarativeCommandDecision.Allowed) return decision
        if ("ui.slot.render" !in grantedPermissions) return missingRenderPermission()
        val command = decision.command
        if (command.type !in ExtensionSlotPolicies.commands) {
            return DeclarativeCommandDecision.Blocked(DeclarativeCommandGate.COMMAND_UNSUPPORTED, "此槽位不支持该操作")
        }
        if (command.type == "show_data" && signedArtifactPaths != null && command.target !in signedArtifactPaths) {
            return DeclarativeCommandDecision.Blocked(DeclarativeCommandGate.TARGET_INVALID, ExtensionSlotPolicies.message("missing_data"))
        }
        return decision
    }

    private fun unknownSlot() = DeclarativeCommandDecision.Blocked(SLOT_UNKNOWN, ExtensionSlotPolicies.message("unknown_slot"))
    private fun missingRenderPermission() = DeclarativeCommandDecision.Blocked(
        DeclarativeCommandGate.PERMISSION_DENIED, ExtensionSlotPolicies.message("missing_render")
    )
}
