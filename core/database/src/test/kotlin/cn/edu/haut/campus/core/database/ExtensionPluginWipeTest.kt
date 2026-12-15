package cn.edu.haut.campus.core.database

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** AC-23: identity data wipe must erase legacy rows and v2 file partitions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ExtensionPluginWipeTest {
    private lateinit var fixture: RepairTestFixture

    @Before
    fun setUp() {
        ExtensionPluginRuntimeRegistry.clearInstallersForTest()
        fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_extension_wipe")
    }

    @After
    fun tearDown() {
        fixture.close()
        ExtensionPluginRuntimeRegistry.clearInstallersForTest()
    }

    @Test
    fun wipeLeavesPluginInstallationGrantStorageAndCacheAtZero() = runBlocking {
        val db = fixture.database.openHelper.writableDatabase
        db.execSQL(
            "INSERT INTO installed_extension_plugins (" +
                "pluginId, name, activeVersion, previousVersion, schemaFormat, status, grantedPermissionsJson, uiSlotsJson, updatedAtEpochMillis" +
                ") VALUES ('org.example.legacy', 'legacy', '1.0.0', NULL, 'dis-extension/v2', 'ENABLED', '[\"ui.slot.render\"]', '[]', 1)"
        )
        val context = RuntimeEnvironment.getApplication()
        val root = ExtensionPluginWipeRegistration.rootForProfile(context.filesDir, fixture.profile.id)
        val installer = ExtensionPluginRuntimeRegistry.installerForProfile(context.filesDir, fixture.profile.id)
        val revisionBeforeWipe = installer.revision.value
        val installFile = File(root, "installations/school/plugin.json")
        val storageFile = File(root, "storage/school/plugin/value.bin")
        val cacheFile = File(root, "cache/school/plugin/value.bin")
        val publisherFile = File(root, "publishers/school/record.json")
        listOf(installFile, storageFile, cacheFile, publisherFile).forEach {
            it.parentFile?.mkdirs()
            it.writeBytes(byteArrayOf(1))
        }

        ExtensionPluginWipeRegistration.register(fixture.repository, root)
        fixture.repository.profileDataWiper.wipeAllPersonalData()

        db.query("SELECT COUNT(*) FROM installed_extension_plugins").use { cursor ->
            cursor.moveToFirst()
            assertEquals(0L, cursor.getLong(0))
        }
        assertEquals(false, installFile.exists())
        assertEquals(false, storageFile.exists())
        assertEquals(false, cacheFile.exists())
        assertEquals(false, publisherFile.exists())
        assertEquals(false, File(root, "publishers").exists())
        assertTrue("wipe must notify the shared installer revision", installer.revision.value > revisionBeforeWipe)
    }
}
