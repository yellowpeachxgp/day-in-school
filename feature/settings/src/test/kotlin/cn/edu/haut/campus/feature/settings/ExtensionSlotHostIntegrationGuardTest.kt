package cn.edu.haut.campus.feature.settings

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** AC-32 static integration evidence: all six runtime slots are wired into real host surfaces. */
class ExtensionSlotHostIntegrationGuardTest {
    @Test
    fun sixRuntimeSlotsHaveExactlyMappedHostIntegration() {
        val repoRoot = File("../..").canonicalFile
        fun text(path: String) = File(repoRoot, path).readText()

        assertTrue(text("feature/today/src/main/kotlin/cn/edu/haut/campus/feature/today/TodayExtensionSlot.kt").contains("home.cards"))
        assertTrue(text("feature/today/src/main/kotlin/cn/edu/haut/campus/feature/today/TodayScreen.kt").contains("TodayExtensionSlot("))
        assertTrue(text("feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/schoolcenter/SchoolCenterRoute.kt").contains("campus.services"))
        assertTrue(text("feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/library/seat/LibrarySeatRoute.kt").contains("library.actions"))
        val parcel = text("feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/parcel/ParcelHubRoute.kt")
        assertTrue(parcel.contains("parcel.cards"))
        assertTrue(parcel.contains("parcel.providers"))
        assertTrue(text("feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/root/home/SettingsHomeRouteSection.kt").contains("settings.entries"))

        val today = text("feature/today/src/main/kotlin/cn/edu/haut/campus/feature/today/TodayExtensionSlot.kt")
        assertTrue(today.contains("allowedHostRoutes = callbacks.keys"))
        assertTrue(today.contains("callbacks.getValue(route).invoke()"))
        assertTrue(today.contains("\"parcel.hub\" to onNavigateToParcelHub"))
        assertTrue(today.contains("\"library.seats\" to onNavigateToLibrarySeats"))
        assertTrue(today.contains("\"library.catalog\" to onNavigateToLibraryCatalog"))
        assertTrue(!today.contains("settings.extensions"))
        val settingsHome = text("feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/root/home/SettingsHomeRouteSection.kt")
        val entries = mapOf(
            "settings.extensions" to "onNavigateToXpeachCloud",
            "parcel.hub" to "onNavigateToParcelHub",
            "library.seats" to "onNavigateToLibrarySeats",
            "library.catalog" to "onNavigateToLibraryCatalog",
            "campus.services" to "onNavigateToSchoolCenter"
        )
        val declared = settingsHome.substringAfter("allowedHostRoutes = setOf(").substringBefore(")")
            .split(',').map { it.trim().trim('"') }.toSet()
        assertTrue(declared == entries.keys)
        entries.forEach { (route, callback) ->
            assertTrue(route, settingsHome.contains("\"$route\" -> $callback()"))
        }
    }

    @Test
    fun pluginManagementUsesSharedInstallerForEveryLifecycleOperation() {
        val repoRoot = File("../..").canonicalFile
        val text = File(repoRoot, "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/plugin/PluginManagementViewModel.kt").readText()
        listOf("revokePermission", "setEnabled", "confirmPendingPermissions", "rollback", "uninstall").forEach { operation ->
            assertTrue(operation, text.contains("installer." + operation))
        }
        assertTrue(!text.contains("private val repository: CampusRepository"))
    }

    @Test
    fun slotHostsConsumeSharedInstallerRatherThanFacadeLifecycleWrites() {
        val repoRoot = File("../..").canonicalFile
        val bindings = listOf(
            "feature/settings/src/main/kotlin/cn/edu/haut/campus/feature/settings/extension/ExtensionPluginSlotBinding.kt",
            "feature/today/src/main/kotlin/cn/edu/haut/campus/feature/today/TodayExtensionSlot.kt"
        )
        bindings.forEach { path ->
            val text = File(repoRoot, path).readText()
            assertTrue(path, text.contains("ExtensionPluginRuntimeRegistry"))
            assertTrue(path, text.contains("rememberExtensionUiContributions"))
            assertTrue(path, text.contains("VerifiedExtensionSlot("))
            assertTrue(path, !text.contains("upsertExtensionPlugin"))
        }
    }
}
