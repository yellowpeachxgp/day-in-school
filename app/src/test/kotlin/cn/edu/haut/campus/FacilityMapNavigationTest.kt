package cn.edu.haut.campus

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import cn.edu.haut.campus.feature.facilityradar.state.FacilityMapTarget
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = DegreeNavigationTestApplication::class, qualifiers = "w393dp-h851dp-xhdpi")
class FacilityMapNavigationTest {
    @After
    fun releaseSession() {
        try {
            sessionTask {
                try {
                    FocusCoordinator.deactivateCurrent()
                } finally {
                    ReminderCoordinator.deactivateCurrent()
                }
            }
        } finally {
            ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        }
    }

    @Test
    fun campusLifeOpensRadarThenRoutesSeatsAndAnotherCampusByBuildingId() {
        val previous = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> = throw SecurityException("设施导航回归禁用网络")
            override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
        })
        try {
            val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
            val buildings = sessionTask {
                val repository = sessions.initialize().repository
                repository.campusServicesRepository.setAutoCheckUpdateEnabled(false)
                repository.campusServicesRepository.completeOnboarding()
                repository.campusServicesRepository.updateNetworkProxyConfig(
                    NetworkProxyConfig(customCloudApiBaseUrl = "https://localhost:1")
                )
                repository.timetableRepository.buildingsFlow.first()
            }
            ComposeSemanticsHarness.launchMainActivity().use { app ->
                fun open(query: String, expectedId: String) {
                    app.requireTestTag(PrimaryBottomTab.PROFILE.dockTestTag)
                    app.clickTestTag(PrimaryBottomTab.PROFILE.dockTestTag)
                    app.scrollToText("查看设施状态、追加纠错")
                    app.clickTestTag("settings_home_entry_facility_radar")
                    val searchTag = "facility-radar-search-input"
                    app.requireTestTag(searchTag)
                    val field = app.nodes().single { it.tagged(searchTag) }
                    val editor = field.descendants().single { it.config.contains(SemanticsActions.SetText) }
                    assertTrue(editor.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(query)) == true)
                    app.requireText("在校园地图查看楼宇", timeoutMs = 10_000)
                    app.clickText("在校园地图查看楼宇")
                    app.requireTestTag("map_route_building_title")
                    val title = app.nodes().single { it.tagged("map_route_building_title") }
                    assertEquals(
                        buildings.single { it.id == expectedId }.name,
                        title.config[SemanticsProperties.Text].single().text
                    )
                    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
                    while (app.hasTestTag(searchTag) && System.nanoTime() < deadline) app.pump()
                    app.requireNoText("在校园地图查看楼宇")
                }
                open("5 号楼自习座位", "b_t5")
                open("嵩山路校区图书馆", "b_ss_lib")
            }
        } finally {
            ProxySelector.setDefault(previous)
        }
    }

    @Test
    fun wrongSchoolCampusOrParentNeverFallsBackToTheDisplayedName() {
        val school = SchoolDirectory.hautProfile()
        val library = ClassroomBuildingResolver.HAUT_SONGSHANLU_BUILDINGS.single { it.id == "b_ss_lib" }
        val fifth = library.copy(id = "b_t5", campusId = "lianhuajie", name = "已改名")
        val buildings = listOf(library, fifth, fifth.copy(id = "same-name"))
        val ref = "haut/lianhuajie/building/b_t5"
        val target = FacilityMapTarget("haut", "lianhuajie", "haut/lianhuajie/building/5", ref, library.name)
        for (place in listOf("building/5", "entrance/5-south", "facility/5-study-seats")) {
            assertEquals(ref, facilityMapReference(school, target.copy(placeRef = "haut/lianhuajie/$place"), buildings))
        }
        assertNull(facilityMapReference(school, target.copy(schoolId = "other"), buildings))
        assertNull(facilityMapReference(school, target.copy(campusId = "songshanlu"), buildings))
        assertNull(facilityMapReference(school, target.copy(placeRef = "haut/songshanlu/building/b_ss_lib"), buildings))
        assertNull(facilityMapReference(school, target.copy(buildingRef = "haut/songshanlu/building/b_ss_lib"), buildings))
        val wrong = target.copy(buildingRef = "haut/lianhuajie/building/b_t1")
        assertNull(facilityMapReference(school, wrong, buildings + fifth.copy(id = "b_t1")))
        assertNull(facilityMapReference(school, target, buildings.filterNot { it.id == "b_t5" }))
        assertNull(facilityMapReference(school, target.copy(buildingRef = library.name), buildings))
    }

    private fun SemanticsNode.tagged(tag: String) =
        config.contains(SemanticsProperties.TestTag) && config[SemanticsProperties.TestTag] == tag

    private fun SemanticsNode.descendants(): List<SemanticsNode> = listOf(this) + children.flatMap { it.descendants() }

    private fun <T> sessionTask(block: suspend () -> T): T {
        val worker = CompletableFuture.supplyAsync { runBlocking { withTimeout(15_000) { block() } } }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(16)
        while (!worker.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        return worker.get(100, TimeUnit.MILLISECONDS)
    }
}
