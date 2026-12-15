package cn.edu.haut.campus.feature.settings.root.backup

import cn.edu.haut.campus.core.vault.BackupCategory
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCoverageTest {
    private val root = generateSequence(File(".").canonicalFile) { it.parentFile }
        .first { it.resolve("core/database/schemas").isDirectory }

    @Test
    fun everyCurrentRoomTableHasOneVisiblePolicy() {
        val names = listOf("HautDatabase", "GlobalProfileRegistry").flatMap { database ->
            val schema = root.resolve("core/database/schemas/cn.edu.haut.campus.core.database." + database)
                .listFiles().orEmpty().filter { it.extension == "json" }
                .maxBy { it.nameWithoutExtension.toInt() }
            val tables = JSONObject(schema.readText()).getJSONObject("database").getJSONArray("entities")
            (0 until tables.length()).map { tables.getJSONObject(it).getString("tableName") }
        }
        assertEquals(names.sorted(), backupScopeRows.map { it.table }.sorted())
        assertTrue(backupScopeRows.all { it.label.isNotBlank() && it.erase.isNotBlank() })
    }

    @Test
    fun portableCategoriesAndSyncExclusionsFollowVaultCatalog() {
        // 白名单在仓库模块内不可见，按声明交叉核对，不将其复制到业务写入路径。
        val vault = root.resolve("core/vault/src/main/kotlin/cn/edu/haut/campus/core/vault")
        val policies = Regex("""table\s*=\s*"([a-z_]+)",\s*category\s*=\s*BackupCategory\.([A-Z_]+)""")
            .findAll(vault.resolve("BackupTableCatalog.kt").readText())
            .associate { it.groupValues[1] to BackupCategory.valueOf(it.groupValues[2]) }
        val excluded = Regex("""\s+"([a-z_]+)"\s+to\s+""")
            .findAll(vault.resolve("sync/SyncBackupTableSelection.kt").readText())
            .map { it.groupValues[1] }.toSet()
        assertEquals(setOf("focus_sessions", "library_booking_plans"), excluded)
        assertEquals(BackupCategory.entries.toSet(), policies.values.toSet())
        assertEquals(policies, backupScopeRows.mapNotNull { row -> row.category?.let { row.table to it } }.toMap())
        assertEquals(policies.keys - excluded, backupScopeRows.filter { it.sync }.map { it.table }.toSet())
    }
}
