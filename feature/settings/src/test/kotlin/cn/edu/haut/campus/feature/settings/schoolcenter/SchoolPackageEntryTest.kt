package cn.edu.haut.campus.feature.settings.schoolcenter

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.core.app.ActivityOptionsCompat
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.InstalledSchoolDirectory
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.AcademicProtocolFamily
import cn.edu.haut.campus.core.protocol.ProtocolGatewayRegistry
import cn.edu.haut.campus.feature.settings.SchoolCenterScreen
import cn.edu.haut.campus.feature.settings.schoolcenter.ui.protocolSummary
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SchoolPackageEntryTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun signedDocumentNeedsConfirmationBeforeSchoolCanBeSelected() {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val owner = runBlocking { sessions.initialize() }
        val picker = Picker()
        var wrongProfileImports = 0
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                CampusPreviewHarness(reduceMotion = true) {
                    SchoolCenterScreen(
                        onBack = {}, sessions = sessions, activeSession = owner,
                        onOpenOfflineImporter = { wrongProfileImports++ }
                    )
                }
            }
        }

        fun find(text: String) {
            compose.onNodeWithTag("school-directory-list").performScrollToNode(hasText(text))
            compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()
        }
        fun click(text: String) {
            find(text)
            compose.onNodeWithText(text).performClick()
        }

        click("管理离线学校包")
        click("选择签名学校包")
        val sample = File("../../tools/school-packages/second-school/sample-academy-1.0.0.json").canonicalFile
        assertTrue(sample.isFile)
        compose.runOnIdle {
            assertTrue(picker.activityResultRegistry.dispatchResult(
                checkNotNull(picker.code), Activity.RESULT_OK, Intent().setData(Uri.fromFile(sample))
            ))
        }
        compose.waitUntil(10_000L) {
            compose.onAllNodesWithText("确认安装学校包").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(InstalledSchoolDirectory.state.value.directory.search("云杉").isEmpty())
        click("确认安装学校包")
        compose.waitUntil(10_000L) { InstalledSchoolDirectory.state.value.directory.search("云杉").size == 1 }
        click("云杉学院（合成）")
        find("离线学校包 1.0.0 · 未经学校核验")
        find("模拟资料，未经核验。借阅咨询在松林校区旧馆。")
        find("2 · 旧馆")
        find("请先创建或切换到这所学校的离线身份，再导入课表。")
        find("为这所学校添加离线身份")
        assertEquals(0, wrongProfileImports)
    }

    @Test
    fun allNineProtocolSummariesDistinguishImplementationFromSchoolVerification() {
        val descriptors = ProtocolGatewayRegistry.descriptors()
        assertEquals(AcademicProtocolFamily.entries.toSet(), descriptors.keys)
        assertEquals(9, descriptors.size)
        descriptors.values.forEach {
            val text = protocolSummary(it)
            assertTrue(it.id, it.id in text && "未核验" in text)
            assertTrue(it.id, "课表" in text && "成绩" in text && "考试" in text)
        }
    }

    private class Picker : ActivityResultRegistryOwner {
        var code: Int? = null
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?
            ) {
                val intent = contract.createIntent(RuntimeEnvironment.getApplication(), input)
                assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
                assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false))
                code = requestCode
            }
        }
    }
}
