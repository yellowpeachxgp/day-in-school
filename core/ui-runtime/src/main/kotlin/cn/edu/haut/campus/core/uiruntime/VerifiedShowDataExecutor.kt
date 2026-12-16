package cn.edu.haut.campus.core.uiruntime

import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import java.nio.charset.StandardCharsets

/** 每次点击都重新核对当前版本、签名、授权和命令声明。只读取已签名的数据文件。 */
object VerifiedShowDataExecutor {
    fun readUtf8(
        installer: ExtensionPluginInstaller,
        schoolId: String,
        command: ResolvedDeclarativeCommand,
        maxChars: Int = 600
    ): String? = if (command.type != "show_data") null else
        verify(installer, schoolId, command, slotId = null, routes = emptySet(), maxChars = maxChars)?.text

    internal data class VerifiedAction(val command: ResolvedDeclarativeCommand, val text: String?)

    internal fun verify(
        installer: ExtensionPluginInstaller,
        schoolId: String,
        command: ResolvedDeclarativeCommand,
        slotId: String?,
        routes: Set<String>,
        maxChars: Int = 600
    ): VerifiedAction? = runCatching {
        val revision = installer.revision.value
        val installation = checkNotNull(installer.installation(schoolId, command.pluginId))
        check(installation.status == "ENABLED" || installation.status == "PENDING_PERMISSION_REVIEW")
        val verified = installer.verifiedStoredPackage(schoolId, command.pluginId)
        val manifest = verified.manifest
        check(manifest.version.value == installation.activeVersion)
        val grants = installation.grantedPermissions.toSet()
        check("ui.slot.render" in grants)
        val decision = if (slotId == null) {
            check(command.type == "show_data")
            DeclarativeCommandGate.resolve(
                command.pluginId, command.declaration.name, manifest.commands, grants, manifest.allowedOrigins, emptySet()
            )
        } else {
            check(manifest.uiSlots.any { it.slotId == slotId })
            ExtensionSlotSdk.resolve(
                slotId, command.pluginId, command.declaration.name, manifest.commands, grants,
                manifest.allowedOrigins, routes, verified.artifactMap.keys
            )
        }
        check(decision is DeclarativeCommandDecision.Allowed && decision.command == command)
        val text = if (command.type == "show_data") {
            val bytes = checkNotNull(verified.artifactMap[command.target])
            String(bytes, StandardCharsets.UTF_8).take(maxChars).also { check(it.isNotBlank()) }
        } else null
        check(installer.revision.value == revision)
        VerifiedAction(command, text)
    }.getOrNull()
}
