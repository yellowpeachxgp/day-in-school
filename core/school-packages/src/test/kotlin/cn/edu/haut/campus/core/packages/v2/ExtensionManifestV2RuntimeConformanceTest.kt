package cn.edu.haut.campus.core.packages.v2

import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.SyntheticPackages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/** 插件清单测试直接读取两仓同步的 contracts/fixtures/plugins。 */
class ExtensionManifestV2RuntimeConformanceTest {

    @Test
    fun 契约夹具结论与规范错误码稳定() {
        val files = fixtureFiles()
        assertTrue("共享夹具数量不足：" + files.size, files.size >= 72)
        assertTrue(files.any { it.group == "valid" })
        assertTrue(files.any { it.group == "invalid" })

        files.forEach { fixture ->
            val file = fixture.file
            assertEquals(
                file.name + " must be in the directory matching its name",
                if (file.name.startsWith("valid-")) "valid" else "invalid",
                fixture.group
            )
            val text = file.readText(Charsets.UTF_8)
            if (file.name.startsWith("valid-")) {
                val parsed = ExtensionManifestV2Codec.parseOrAdapt(text)
                assertEquals(file.name, "org.example.runtime-fixture", parsed.pluginId)
                println("[PLUGIN-CODEC] " + file.name + " 通过")
                return@forEach
            }

            val expectedMatch = Regex("^invalid-(runtime_[a-z_]+)-").find(file.name)
                ?: error("fixture name does not encode a runtime validation code: " + file.name)
            val expectedCode = expectedMatch.groupValues[1]
            try {
                ExtensionManifestV2Codec.parseOrAdapt(text)
                fail(file.name + " must be rejected")
            } catch (e: PackageException) {
                assertEquals(
                    file.name + ": " + e.message,
                    expectedCode,
                    e.runtimeValidationCode
                )
                println("[PLUGIN-CODEC] " + file.name + " " + e.runtimeValidationCode)
            }
        }
    }

    @Test
    fun parity缺口legacy枚举ECMA空白整数上限与严格词法JSON全部对齐() {
        val legacy = ExtensionManifestV2Codec.parseOrAdapt(fixtureText("valid-legacy-schema-version.json"))
        assertEquals("dis-campus-plugin/v1", legacy.legacySchemaVersion)

        val padded = ExtensionManifestV2Codec.parseOrAdapt(fixtureText("valid-display-strings-padded-nonblank.json"))
        assertEquals("  Runtime Fixture Plugin  ", padded.name)
        assertEquals("  Runtime Fixture Card  ", padded.uiSlots[0].title)

        val controlWhitespaceName = ExtensionManifestV2Codec.parseOrAdapt(fixtureText("valid-ecma-whitespace-u001e-name.json"))
        assertEquals("", controlWhitespaceName.name)
        val hostBoundary = ExtensionManifestV2Codec.parseOrAdapt(fixtureText("valid-host-api-int32-max.json"))
        assertEquals(Int.MAX_VALUE, hostBoundary.maxHostApi)
        val sizeBoundary = ExtensionManifestV2Codec.parseOrAdapt(fixtureText("valid-size-bytes-int32-max.json"))
        assertEquals(Int.MAX_VALUE.toLong(), sizeBoundary.entryArtifacts[0].sizeBytes)

        listOf(
            "invalid-runtime_schema_invalid-invalid-legacy-schema-version.json",
            "invalid-runtime_schema_invalid-blank-name.json",
            "invalid-runtime_schema_invalid-blank-ui-slot-title.json",
            "invalid-runtime_schema_invalid-decimal-integer-min-host-api.json",
            "invalid-runtime_schema_invalid-ecma-whitespace-feff-name.json",
            "invalid-runtime_schema_invalid-host-api-int32-overflow.json",
            "invalid-runtime_schema_invalid-size-bytes-int32-overflow.json",
            "invalid-runtime_schema_invalid-duplicate-top-level-key.json",
            "invalid-runtime_schema_invalid-overlong-number-literal.json"
        ).forEach { fileName ->
            try {
                ExtensionManifestV2Codec.parseOrAdapt(fixtureText(fileName))
                fail(fileName + " must be rejected")
            } catch (e: PackageException) {
                assertEquals(fileName + ": " + e.message, "runtime_schema_invalid", e.runtimeValidationCode)
            }
        }
    }

    @Test
    fun outOfRangeManifestAcceptsMatchingHostVersion() {
        val text = fixtureText("invalid-runtime_host_api_out_of_range-host-api-out-of-range.json")
        val parsed = ExtensionManifestV2Codec.parseOrAdapt(text, currentHostApi = 3)
        assertEquals("org.example.runtime-fixture", parsed.pluginId)
        assertEquals(3, parsed.minHostApi)
    }

    @Test
    fun pureAndroidV1StillAdapts() {
        val bundle = SyntheticPackages.bundle()
        val text = SyntheticPackages.manifest(bundle, id = "org.example.android-legacy-fixture")
        val parsed = ExtensionManifestV2Codec.parseOrAdapt(text)
        assertEquals("dis-extension/v2", parsed.schemaVersion)
        assertEquals("dis-campus-plugin/v1", parsed.legacySchemaVersion)
        assertEquals("org.example.android-legacy-fixture", parsed.pluginId)
    }

    @Test
    fun runtimeSlotsMatchAuthoritativeMatrix() {
        val hostEntry = contractHostApi2Entry()
        val supportedSlots = slotsIn(hostEntry, "supported_ui_slots")
        assertEquals(6, supportedSlots.size)
        assertEquals(supportedSlots, ExtensionManifestV2Codec.SUPPORTED_UI_SLOTS.toList())
        assertEquals(listOf("community.boards"), slotsIn(hostEntry, "reserved_ui_slots"))
        assertEquals(slotsIn(hostEntry, "reserved_ui_slots"), ExtensionManifestV2Codec.RESERVED_UI_SLOTS.toList())
        assertFalse(ExtensionManifestV2Codec.SUPPORTED_UI_SLOTS.contains("community.boards"))
    }

    @Test
    fun reservedCommunitySlotIsRejected() {
        val text = fixtureText("invalid-runtime_slot_unknown-reserved-community-slot.json")
        try {
            ExtensionManifestV2Codec.parseOrAdapt(text)
            fail("保留槽位 community.boards 必须拒绝")
        } catch (error: PackageException) {
            assertEquals("runtime_slot_unknown", error.runtimeValidationCode)
        }
    }

    @Test
    fun commandTargetsArePreserved() {
        val manifest = ExtensionManifestV2Codec.parseOrAdapt(fixtureText("valid-declarative-command-targets.json"))
        val commands = manifest.commands.associateBy { it.name }
        assertEquals("show_data", commands.getValue("ping").type)
        assertEquals("assets/card.json", commands.getValue("ping").artifactPath)
        assertEquals("open_url", commands.getValue("station").type)
        assertEquals("https://plugin.example.com/station", commands.getValue("station").url)
        assertEquals("open_host_route", commands.getValue("openSettings").type)
        assertEquals("settings", commands.getValue("openSettings").route)
    }

    private fun fixtureText(fileName: String): String =
        fixtureFiles().firstOrNull { it.file.name == fileName }?.file?.readText(Charsets.UTF_8)
            ?: error("shared contract fixture is missing: " + fileName)

    private data class ContractFixture(val group: String, val file: File)

    private fun fixtureFiles(): List<ContractFixture> {
        val root = contractFixtureRoot()
        return listOf("valid", "invalid").flatMap { group ->
            val directory = File(root, group)
            directory.listFiles().orEmpty()
                .filter { it.isFile && it.name.endsWith(".json") }
                .sortedBy { it.name }
                .map { ContractFixture(group, it) }
        }.sortedBy { it.file.name }
    }

    private fun repoRoot(): File {
        val configured = System.getProperty("campus.repo.root")
            ?: error("campus.repo.root test system property is missing")
        val root = File(configured)
        require(File(root, "settings.gradle.kts").isFile) {
            "campus.repo.root does not identify the Android repository: " + root.absolutePath
        }
        return root
    }

    private fun contractFixtureRoot(): File {
        val root = File(repoRoot(), "contracts/fixtures/plugins")
        require(root.isDirectory) { "contracts/fixtures/plugins is missing: " + root.absolutePath }
        return root
    }

    private fun contractHostApi2Entry(): List<String> {
        val lines = File(repoRoot(), "contracts/compatibility/host-api-matrix.yaml").readLines(Charsets.UTF_8)
        val start = lines.indexOfFirst { it.trimEnd() == "  - host_api: 2" }
        check(start >= 0) { "权威矩阵缺少 host_api 2" }
        return lines.drop(start + 1).takeWhile { !it.startsWith("  - host_api:") }
    }

    private fun slotsIn(entry: List<String>, field: String): List<String> {
        val start = entry.indexOfFirst { it.trimEnd() == "    " + field + ":" }
        check(start >= 0) { "权威矩阵缺少 " + field }
        return entry.drop(start + 1)
            .takeWhile { it.startsWith("      - ") }
            .map { it.removePrefix("      - ").trim() }
    }
}
