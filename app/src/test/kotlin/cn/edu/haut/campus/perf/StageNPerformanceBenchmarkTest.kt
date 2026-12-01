package cn.edu.haut.campus.perf

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.TermContext
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.LocalIsDarkTheme
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.AttemptType
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseCategory
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ExamScheduleItem
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.PeriodTimeScheme
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.StudentProfile
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.CourseTimelineProjection
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.feature.grades.state.GradesScreenStatus
import cn.edu.haut.campus.feature.grades.state.GradesUiState
import cn.edu.haut.campus.feature.grades.ui.GradesScreen
import cn.edu.haut.campus.feature.search.state.GlobalSearchHitUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiState
import cn.edu.haut.campus.feature.search.state.SearchHitDestination
import cn.edu.haut.campus.feature.search.state.SearchTypeFilter
import cn.edu.haut.campus.feature.search.ui.GlobalSearchScreen
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import cn.edu.haut.campus.feature.timetable.state.TimetableUiState
import cn.edu.haut.campus.feature.timetable.state.UnscheduledPracticalCourseUiModel
import cn.edu.haut.campus.feature.timetable.ui.TimetableScreen
import cn.edu.haut.campus.feature.today.state.TodayScreenStatus
import cn.edu.haut.campus.feature.today.state.TodayUiState
import cn.edu.haut.campus.feature.today.ui.TodayScreen
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * 阶段 N 终验性能基准记录（JVM / Robolectric 实测，严禁冒充 Macrobenchmark）。
 *
 * 环境事实：`<devbox>` 当前账号不在 `kvm` 组、未安装 Android emulator/system-images，
 * 无法运行真机/模拟器 Macrobenchmark。本测试在 JVM/Robolectric 环境下提供可重复的
 * 首帧组合、长列表多帧滑动以及主题/字号切换重组耗时基线（P50/P95/Mean/Max ms），
 * 仅采用宽容防退化上限，避免机器负载波动导致 flaky。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h851dp-xhdpi")
class StageNPerformanceBenchmarkTest {

    private val composeRule = createComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain
        .outerRule(RegisterComponentActivityRule())
        .around(composeRule)

    @Test
    fun coldStartFirstFrameComposition_todayTimetableGrades() {
        val fixtures = BenchmarkFixtures.create()
        var target by mutableStateOf<ColdStartTarget?>(null)
        var mountKey by mutableIntStateOf(0)

        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                uiDesignStyleKey = "FLUTTER_M3",
                dynamicColor = false,
                themePaletteKey = "HAUT_BLUE"
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val current = target
                    if (current != null) {
                        key(mountKey) {
                            when (current) {
                                ColdStartTarget.TODAY -> TodayScreen(state = fixtures.todayState, onAction = {})
                                ColdStartTarget.TIMETABLE -> TimetableScreen(state = fixtures.timetableState, onAction = {})
                                ColdStartTarget.GRADES -> GradesScreen(state = fixtures.gradesState, onAction = {})
                            }
                        }
                    }
                }
            }
        }

        fun measureColdStart(
            screen: ColdStartTarget,
            expectedText: String,
            warmupRounds: Int = 2,
            measuredRounds: Int = 9
        ): BenchmarkStats {
            repeat(warmupRounds) {
                composeRule.runOnUiThread { target = null }
                composeRule.waitForIdle()
                composeRule.runOnUiThread {
                    mountKey += 1
                    target = screen
                }
                composeRule.waitForIdle()
            }
            val samples = mutableListOf<Double>()
            repeat(measuredRounds) {
                composeRule.runOnUiThread { target = null }
                composeRule.waitForIdle()
                val startNs = System.nanoTime()
                composeRule.runOnUiThread {
                    mountKey += 1
                    target = screen
                }
                composeRule.waitForIdle()
                samples += nanosToMs(System.nanoTime() - startNs)
            }
            assertTrue(
                "[$ENV_TAG] ${screen.metricName} 应渲染目标内容「$expectedText」",
                composeRule.onAllNodesWithText(expectedText, substring = true).fetchSemanticsNodes().isNotEmpty()
            )
            return summarize(screen.metricName, samples)
        }

        val todayStats = measureColdStart(ColdStartTarget.TODAY, "今日课程")
        val timetableStats = measureColdStart(ColdStartTarget.TIMETABLE, "第 5 周")
        val gradesStats = measureColdStart(ColdStartTarget.GRADES, "学业")

        listOf(todayStats, timetableStats, gradesStats).forEach { stats ->
            logStats(stats, detail = "cold-start first-frame composition")
            assertStatsHealthy(stats, maxAllowedP95Ms = COLD_START_P95_CEILING_MS)
        }
    }

    @Test
    fun todayMajorVerticalScroll_multiFrameSwipeLatency() {
        val fixtures = BenchmarkFixtures.create()
        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                uiDesignStyleKey = "FLUTTER_M3",
                dynamicColor = false,
                themePaletteKey = "HAUT_BLUE"
            ) {
                TodayScreen(state = fixtures.todayState, onAction = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("今天").assertIsDisplayed()
        assertTrue(
            "[$ENV_TAG] TodayScreen 应组合「今日课程」卡片",
            composeRule.onAllNodesWithText("今日课程").fetchSemanticsNodes().isNotEmpty()
        )

        val scroller = composeRule.onNode(hasVerticalScroll())
        val initialRange = readVerticalScrollRange(scroller)
        assertTrue(
            "[$ENV_TAG] TodayScreen 在手机视口下应可垂直滚动 (maxValue=${initialRange.second})",
            initialRange.second > 0f
        )

        // 预热触控与滚动路径
        scroller.performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.15f, durationMillis = 160L) }
        composeRule.waitForIdle()
        scroller.performTouchInput { swipeDown(startY = bottom * 0.20f, endY = bottom * 0.85f, durationMillis = 160L) }
        composeRule.waitForIdle()

        val startOffset = readVerticalScrollRange(scroller).first
        var maxObservedOffset = startOffset
        val frameSamplesMs = mutableListOf<Double>()
        val swipeSamplesMs = mutableListOf<Double>()

        try {
            repeat(4) { round ->
                val current = readVerticalScrollRange(scroller)
                if (round > 0 && current.first >= current.second * 0.85f) {
                    scroller.performTouchInput {
                        swipeDown(startY = bottom * 0.20f, endY = bottom * 0.85f, durationMillis = 140L)
                    }
                    composeRule.waitForIdle()
                }

                composeRule.mainClock.autoAdvance = false
                val swipeStartNs = System.nanoTime()
                scroller.performTouchInput {
                    swipeUp(startY = bottom * 0.85f, endY = bottom * 0.15f, durationMillis = 160L)
                }
                repeat(10) {
                    val frameStartNs = System.nanoTime()
                    composeRule.mainClock.advanceTimeByFrame()
                    frameSamplesMs += nanosToMs(System.nanoTime() - frameStartNs)
                }
                composeRule.mainClock.autoAdvance = true
                composeRule.waitForIdle()
                swipeSamplesMs += nanosToMs(System.nanoTime() - swipeStartNs)

                val after = readVerticalScrollRange(scroller).first
                if (after > maxObservedOffset) {
                    maxObservedOffset = after
                }
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        assertTrue(
            "[$ENV_TAG] TodayScreen swipeUp 后滚动位移应递增 (start=$startOffset, maxObserved=$maxObservedOffset)",
            maxObservedOffset > startOffset
        )

        val frameStats = summarize("today_scroll_frame_ms", frameSamplesMs)
        val swipeStats = summarize("today_scroll_swipe_ms", swipeSamplesMs)
        logStats(frameStats, detail = "TodayScreen verticalScroll advanceTimeByFrame (${frameSamplesMs.size} frames)")
        logStats(swipeStats, detail = "TodayScreen verticalScroll swipeUp+settle (maxOffset=${format2(maxObservedOffset.toDouble())})")
        assertStatsHealthy(frameStats, maxAllowedP95Ms = SCROLL_FRAME_P95_CEILING_MS)
        assertStatsHealthy(swipeStats, maxAllowedP95Ms = SCROLL_SWIPE_P95_CEILING_MS)
    }

    @Test
    fun globalSearch100ItemListScroll_multiFrameSwipeLatency() {
        val state100 = BenchmarkFixtures.globalSearch100ItemsState()
        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                uiDesignStyleKey = "FLUTTER_M3",
                dynamicColor = false,
                themePaletteKey = "HAUT_BLUE"
            ) {
                GlobalSearchScreen(state = state100, onAction = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("结果 100 / 100").assertIsDisplayed()

        val listNode = composeRule.onNode(hasScrollToIndexAction() and hasVerticalScroll())
        val initialRange = readVerticalScrollRange(listNode)
        assertTrue(
            "[$ENV_TAG] GlobalSearch 100 条 LazyColumn 应可垂直滚动 (maxValue=${initialRange.second})",
            initialRange.second > 0f
        )

        // 预热 LazyColumn 滚动与项复用
        listNode.performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.15f, durationMillis = 160L) }
        composeRule.waitForIdle()
        listNode.performScrollToIndex(0)
        composeRule.waitForIdle()

        val beforeOffset = readVerticalScrollRange(listNode).first
        var maxObservedOffset = beforeOffset
        val frameSamplesMs = mutableListOf<Double>()
        val swipeSamplesMs = mutableListOf<Double>()

        try {
            repeat(5) {
                composeRule.mainClock.autoAdvance = false
                val swipeStartNs = System.nanoTime()
                listNode.performTouchInput {
                    swipeUp(startY = bottom * 0.85f, endY = bottom * 0.15f, durationMillis = 160L)
                }
                repeat(10) {
                    val frameStartNs = System.nanoTime()
                    composeRule.mainClock.advanceTimeByFrame()
                    frameSamplesMs += nanosToMs(System.nanoTime() - frameStartNs)
                }
                composeRule.mainClock.autoAdvance = true
                composeRule.waitForIdle()
                swipeSamplesMs += nanosToMs(System.nanoTime() - swipeStartNs)

                val currentOffset = readVerticalScrollRange(listNode).first
                if (currentOffset > maxObservedOffset) {
                    maxObservedOffset = currentOffset
                }
            }
        } finally {
            composeRule.mainClock.autoAdvance = true
        }

        assertTrue(
            "[$ENV_TAG] GlobalSearch 100 条列表 swipeUp 后位移应推进 (before=$beforeOffset, maxObserved=$maxObservedOffset)",
            maxObservedOffset > beforeOffset
        )

        val frameStats = summarize("global_search_100_scroll_frame_ms", frameSamplesMs)
        val swipeStats = summarize("global_search_100_scroll_swipe_ms", swipeSamplesMs)
        logStats(frameStats, detail = "GlobalSearch 100-item LazyColumn advanceTimeByFrame (${frameSamplesMs.size} frames)")
        logStats(swipeStats, detail = "GlobalSearch 100-item LazyColumn swipeUp+settle (maxOffset=${format2(maxObservedOffset.toDouble())})")
        assertStatsHealthy(frameStats, maxAllowedP95Ms = SCROLL_FRAME_P95_CEILING_MS)
        assertStatsHealthy(swipeStats, maxAllowedP95Ms = SCROLL_SWIPE_P95_CEILING_MS)
    }

    @Test
    fun themeAndFontScaleSwitch_recompositionLatency() {
        val fixtures = BenchmarkFixtures.create()
        var darkTheme by mutableStateOf(false)
        var fontScale by mutableFloatStateOf(1.0f)
        var showGrades by mutableStateOf(false)
        var observedDark = false
        var observedFontScale = 1.0f

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = fontScale)
            ) {
                HautCampusTheme(
                    darkTheme = darkTheme,
                    themeMode = if (darkTheme) "DARK" else "LIGHT",
                    uiDesignStyleKey = "FLUTTER_M3",
                    dynamicColor = false,
                    themePaletteKey = "HAUT_BLUE"
                ) {
                    observedDark = LocalIsDarkTheme.current
                    observedFontScale = LocalDensity.current.fontScale
                    if (showGrades) {
                        GradesScreen(state = fixtures.gradesState, onAction = {})
                    } else {
                        TodayScreen(state = fixtures.todayState, onAction = {})
                    }
                }
            }
        }
        composeRule.waitForIdle()

        // 1) Light -> Dark 主题切换重组耗时（TodayScreen）
        repeat(2) {
            composeRule.runOnUiThread { darkTheme = true }
            composeRule.waitForIdle()
            composeRule.runOnUiThread { darkTheme = false }
            composeRule.waitForIdle()
        }
        val themeSwitchSamples = mutableListOf<Double>()
        repeat(9) {
            composeRule.runOnUiThread { darkTheme = false }
            composeRule.waitForIdle()
            val startNs = System.nanoTime()
            composeRule.runOnUiThread { darkTheme = true }
            composeRule.waitForIdle()
            themeSwitchSamples += nanosToMs(System.nanoTime() - startNs)
            assertTrue("[$ENV_TAG] Light->Dark 切换后 LocalIsDarkTheme 应为 true", observedDark)
        }
        composeRule.runOnUiThread { darkTheme = false }
        composeRule.waitForIdle()

        // 2) 1.0x -> 2.0x fontScale 字号切换重组耗时（TodayScreen）
        repeat(2) {
            composeRule.runOnUiThread { fontScale = 2.0f }
            composeRule.waitForIdle()
            composeRule.runOnUiThread { fontScale = 1.0f }
            composeRule.waitForIdle()
        }
        val fontScaleSamples = mutableListOf<Double>()
        repeat(9) {
            composeRule.runOnUiThread { fontScale = 1.0f }
            composeRule.waitForIdle()
            val startNs = System.nanoTime()
            composeRule.runOnUiThread { fontScale = 2.0f }
            composeRule.waitForIdle()
            fontScaleSamples += nanosToMs(System.nanoTime() - startNs)
            assertEquals("[$ENV_TAG] fontScale 切换后应为 2.0x", 2.0f, observedFontScale, 0.001f)
        }

        // 3) Dark + 2.0x 组合切换重组耗时（40 条成绩 GradesScreen）
        composeRule.runOnUiThread {
            darkTheme = false
            fontScale = 1.0f
            showGrades = true
        }
        composeRule.waitForIdle()
        repeat(2) {
            composeRule.runOnUiThread {
                darkTheme = true
                fontScale = 2.0f
            }
            composeRule.waitForIdle()
            composeRule.runOnUiThread {
                darkTheme = false
                fontScale = 1.0f
            }
            composeRule.waitForIdle()
        }
        val gradesCombinedSamples = mutableListOf<Double>()
        repeat(7) {
            composeRule.runOnUiThread {
                darkTheme = false
                fontScale = 1.0f
            }
            composeRule.waitForIdle()
            val startNs = System.nanoTime()
            composeRule.runOnUiThread {
                darkTheme = true
                fontScale = 2.0f
            }
            composeRule.waitForIdle()
            gradesCombinedSamples += nanosToMs(System.nanoTime() - startNs)
            assertTrue("[$ENV_TAG] GradesScreen 暗色切换应生效", observedDark)
            assertEquals("[$ENV_TAG] GradesScreen 2.0x 字号切换应生效", 2.0f, observedFontScale, 0.001f)
        }

        val themeStats = summarize("theme_light_to_dark_today_ms", themeSwitchSamples)
        val fontStats = summarize("font_scale_1x_to_2x_today_ms", fontScaleSamples)
        val gradesCombinedStats = summarize("theme_dark_font_2x_grades_ms", gradesCombinedSamples)

        logStats(themeStats, detail = "TodayScreen Light->Dark theme recomposition")
        logStats(fontStats, detail = "TodayScreen fontScale 1.0x->2.0x recomposition")
        logStats(gradesCombinedStats, detail = "GradesScreen(40 attempts) Light/1.0x->Dark/2.0x recomposition")

        assertStatsHealthy(themeStats, maxAllowedP95Ms = RECOMPOSITION_P95_CEILING_MS)
        assertStatsHealthy(fontStats, maxAllowedP95Ms = RECOMPOSITION_P95_CEILING_MS)
        assertStatsHealthy(gradesCombinedStats, maxAllowedP95Ms = RECOMPOSITION_P95_CEILING_MS)
    }

    private fun hasVerticalScroll(): SemanticsMatcher =
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private fun readVerticalScrollRange(node: SemanticsNodeInteraction): Pair<Float, Float> {
        val range = node.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        return range.value() to range.maxValue()
    }

    private fun assertStatsHealthy(stats: BenchmarkStats, maxAllowedP95Ms: Double) {
        assertTrue("[$ENV_TAG] ${stats.metric} 采样数应大于 0", stats.count > 0)
        assertTrue("[$ENV_TAG] ${stats.metric} 耗时应为正值 (mean=${stats.meanMs})", stats.meanMs > 0.0)
        assertTrue(
            "[$ENV_TAG] ${stats.metric} P95=${format2(stats.p95Ms)}ms 超出防退化上限 ${format2(maxAllowedP95Ms)}ms",
            stats.p95Ms < maxAllowedP95Ms
        )
    }

    private fun logStats(stats: BenchmarkStats, detail: String) {
        println(
            "[STAGE-N-PERF] ENV=$ENV_TAG | metric=${stats.metric} | n=${stats.count} | " +
                "P50=${format2(stats.p50Ms)}ms | P95=${format2(stats.p95Ms)}ms | " +
                "Mean=${format2(stats.meanMs)}ms | Max=${format2(stats.maxMs)}ms | note=$detail"
        )
    }

    private enum class ColdStartTarget(val metricName: String) {
        TODAY("cold_start_today_ms"),
        TIMETABLE("cold_start_timetable_ms"),
        GRADES("cold_start_grades_ms")
    }

    private data class BenchmarkStats(
        val metric: String,
        val count: Int,
        val p50Ms: Double,
        val p95Ms: Double,
        val meanMs: Double,
        val maxMs: Double
    )

    /** 动态登记 ComponentActivity，避免 :app 在未引入 ui-test-manifest 时找不到测试宿主。 */
    private class RegisterComponentActivityRule : ExternalResource() {
        override fun before() {
            val app: Application = ApplicationProvider.getApplicationContext()
            Shadows.shadowOf(app.packageManager).addActivityIfNotPresent(
                ComponentName(app, ComponentActivity::class.java)
            )
        }
    }

    private data class BenchmarkFixtures(
        val todayState: TodayUiState,
        val timetableState: TimetableUiState,
        val gradesState: GradesUiState
    ) {
        companion object {
            private val benchScope = SchoolAccountScope(
                schoolId = SchoolId("bench-school"),
                accountId = AccountId("bench-account"),
                profileId = ProfileId("bench-profile"),
                campusId = CampusId("bench-campus")
            )

            private val coursePalette = longArrayOf(
                0xFF0072BC,
                0xFF2E7D32,
                0xFF6A1B9A,
                0xFFEF6C00,
                0xFF00838F,
                0xFFC62828,
                0xFF3949AB,
                0xFF558B2F,
                0xFFAD1457,
                0xFF455A64
            )

            fun create(): BenchmarkFixtures {
                val today = ZonedDateTime.now(HAUT_ZONE_ID).toLocalDate()
                // 固定落在第 5 教学周，确保无论哪天执行都有完整当日课表与整周课表。
                val termStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(4)
                val term = Term(
                    id = "2025-2026-1",
                    academicYear = "2025-2026",
                    termNumber = 1,
                    startDate = termStart,
                    weekCount = 20,
                    current = true
                )
                val periodTimes = defaultPeriodTimes(term.timeTableId)
                val courses = (1..10).map { index ->
                    Course(
                        id = "bench-course-$index",
                        name = "合成核心课程 $index",
                        teacher = "合成教师 $index",
                        colorArgb = coursePalette[(index - 1) % coursePalette.size]
                    )
                }

                val rules = mutableListOf<CourseScheduleRule>()
                val todayWeekday = today.dayOfWeek
                // 当天排满 5 门双节连堂课，覆盖早中晚全部时段以保证 TodayScreen 具备真实长页高度。
                val todaySlots = listOf(1 to 2, 3 to 4, 5 to 6, 7 to 8, 9 to 10)
                todaySlots.forEachIndexed { idx, (startP, endP) ->
                    rules += CourseScheduleRule(
                        id = "bench-rule-today-${idx + 1}",
                        courseId = courses[idx].id,
                        termId = term.id,
                        weekday = todayWeekday,
                        startPeriod = startP,
                        endPeriod = endP,
                        weeks = (1..16).toSet(),
                        rawRoom = "合成教学楼 A${idx + 1}0${idx + 1}"
                    )
                }
                // 其余 6 天每天补排 2 门课，构成完整一周 17 节次典型课表。
                val otherWeekdays = DayOfWeek.entries.filter { it != todayWeekday }
                otherWeekdays.forEachIndexed { dayIdx, day ->
                    val courseA = courses[(dayIdx + 2) % courses.size]
                    val courseB = courses[(dayIdx + 5) % courses.size]
                    rules += CourseScheduleRule(
                        id = "bench-rule-${day.name}-am",
                        courseId = courseA.id,
                        termId = term.id,
                        weekday = day,
                        startPeriod = 1,
                        endPeriod = 2,
                        weeks = (1..16).toSet(),
                        rawRoom = "合成教学楼 B${dayIdx + 1}01"
                    )
                    rules += CourseScheduleRule(
                        id = "bench-rule-${day.name}-pm",
                        courseId = courseB.id,
                        termId = term.id,
                        weekday = day,
                        startPeriod = 5,
                        endPeriod = 6,
                        weeks = (1..16).toSet(),
                        rawRoom = "合成实验楼 C${dayIdx + 1}02"
                    )
                }

                val window = TimeWindow(
                    start = term.startDate.minusDays(7).atStartOfDay(HAUT_ZONE_ID).toInstant(),
                    end = term.startDate.plusWeeks(term.weekCount.toLong()).plusDays(22)
                        .atStartOfDay(HAUT_ZONE_ID).toInstant()
                )
                val timelineEvents = CourseTimelineProjection.projectAll(
                    snapshot = CourseScheduleTimelineSnapshot(
                        zone = HAUT_ZONE_ID,
                        provenance = DataProvenance(
                            providerId = "bench.fixture",
                            schoolId = benchScope.schoolId,
                            accountId = benchScope.accountId,
                            sourceSystem = "stage-n-perf-benchmark"
                        ),
                        revision = 1L,
                        terms = listOf(term),
                        courses = courses,
                        rules = rules,
                        periodTimes = periodTimes,
                        calendarOverrides = emptyList(),
                        occurrenceOverrides = emptyList()
                    ),
                    scope = benchScope,
                    window = window
                )

                val fixedSyncedAt = Instant.parse("2026-01-15T02:00:00Z")
                val exams = (1..6).map { idx ->
                    val examDate = today.plusDays((idx * 3).toLong())
                    ExamScheduleItem(
                        id = "bench-exam-$idx",
                        termId = term.id,
                        courseCode = "BENCH-EX-0$idx",
                        courseName = "合成核心课程 $idx",
                        examBatchName = "合成期末批次",
                        examStageLabel = "期末",
                        examFormat = "闭卷笔试",
                        rawTimeText = "$examDate 09:00-11:00",
                        examDate = examDate,
                        startTime = LocalTime.of(9, 0),
                        endTime = LocalTime.of(11, 0),
                        rawRoom = "合成考场 D${idx}01",
                        seatNumber = "${10 + idx}",
                        syncedAt = fixedSyncedAt,
                        originTermId = term.id
                    )
                }

                val parcels = (1..3).map { idx ->
                    ParcelItemEntity(
                        id = "bench-parcel-$idx",
                        trackingNumber = "SYNTH0000000$idx",
                        carrierCode = "synth",
                        carrierName = "合成快递",
                        status = "READY_FOR_PICKUP",
                        pickupCode = "$idx-2-30$idx",
                        stationName = "合成东门驿站",
                        itemTitle = "合成教材包裹 $idx",
                        estimatedDeliveryText = "已到合成东门驿站待取件",
                        sourcesJson = "[]",
                        fieldProvenanceJson = "{}",
                        checkpointsJson = "[]",
                        createdAtEpochMillis = 1_768_442_400_000L,
                        updatedAtEpochMillis = 1_768_442_400_000L
                    )
                }

                val todayState = TodayUiState(
                    status = TodayScreenStatus.CONTENT,
                    terms = listOf(term),
                    currentTerm = term,
                    courses = courses,
                    scheduleRules = rules,
                    periodTimes = periodTimes,
                    timelineEvents = timelineEvents,
                    examSchedules = exams,
                    parcelItems = parcels
                )

                val timetableState = TimetableUiState(
                    status = TimetableScreenStatus.CONTENT,
                    terms = listOf(term),
                    currentTerm = term,
                    courses = courses,
                    scheduleRules = rules,
                    periodTimes = periodTimes,
                    periodTimeSchemes = listOf(
                        PeriodTimeScheme(
                            id = "bench-scheme-1",
                            termId = term.id,
                            timeTableId = term.timeTableId,
                            name = "合成考试周作息",
                            startDate = term.startDate.plusWeeks(16),
                            endDate = term.startDate.plusWeeks(17)
                        )
                    ),
                    timelineEvents = timelineEvents,
                    timelineEventsTerm = term,
                    unscheduledCourses = (1..2).map { idx ->
                        UnscheduledPracticalCourseUiModel(
                            termId = term.id,
                            sourceKey = "bench-practical-key-$idx",
                            sourceId = "bench-practical-src-$idx",
                            name = "合成集中实践 $idx",
                            teacher = "合成指导教师 $idx",
                            creditPlain = "2.0",
                            rawWeeks = "15-17周",
                            category = "集中实践",
                            syncedAtEpochMilli = 0L
                        )
                    }
                )

                val termDefs = listOf(
                    Triple("2025-2026-1", "2025-2026", 1),
                    Triple("2024-2025-2", "2024-2025", 2),
                    Triple("2024-2025-1", "2024-2025", 1),
                    Triple("2023-2024-2", "2023-2024", 2)
                )
                val attempts = (1..40).map { idx ->
                    val (tId, year, tNum) = termDefs[(idx - 1) % termDefs.size]
                    val score = 72 + (idx * 7) % 26
                    val gp = BigDecimal.valueOf((score - 50) / 10.0).setScale(1, java.math.RoundingMode.HALF_UP)
                    GradeAttempt(
                        id = "bench-attempt-$idx",
                        termId = tId,
                        academicYear = year,
                        termNumber = tNum,
                        courseKey = "BENCH-C-%02d".format(Locale.US, idx),
                        name = "合成学业课程 %02d".format(Locale.US, idx),
                        category = if (idx % 4 == 0) CourseCategory.PUBLIC_ELECTIVE else CourseCategory.COMPULSORY,
                        credits = if (idx % 3 == 0) BigDecimal("4.0") else BigDecimal("2.5"),
                        rawGrade = score.toString(),
                        numericScore = BigDecimal(score),
                        gradePoint = gp,
                        attemptType = AttemptType.NORMAL,
                        passed = true,
                        syncedAt = fixedSyncedAt
                    )
                }

                val gradesState = GradesUiState(
                    status = GradesScreenStatus.CONTENT,
                    currentTerm = term,
                    termContext = TermContext(
                        viewingTermId = term.id,
                        naturalTermId = term.id,
                        isLockedByUser = false
                    ),
                    attempts = attempts,
                    examSchedules = exams,
                    courses = courses,
                    scheduleRules = rules,
                    prefs = AppPreferencesState(
                        officialGpaValuePlain = "3.74",
                        officialGpaNote = "合成基准口径"
                    ),
                    studentProfile = StudentProfile(
                        id = "bench-profile",
                        schoolId = "bench-school",
                        displayName = "基准合成用户",
                        major = "合成计算机科学",
                        enrollmentYear = 2024
                    )
                )

                return BenchmarkFixtures(
                    todayState = todayState,
                    timetableState = timetableState,
                    gradesState = gradesState
                )
            }

            fun globalSearch100ItemsState(): GlobalSearchUiState {
                val types = listOf(
                    Triple(EntityType.COURSE, "课程", SearchHitDestination.TIMETABLE),
                    Triple(EntityType.EXAM, "考试", SearchHitDestination.GRADES),
                    Triple(EntityType.COURSE_MATERIAL_PAGE, "资料页", SearchHitDestination.KNOWLEDGE),
                    Triple(EntityType.PERSONAL_EVENT, "日程", SearchHitDestination.TODAY)
                )
                val hits = (1..100).map { idx ->
                    val (entityType, typeLabel, destination) = types[(idx - 1) % types.size]
                    val id = "bench-hit-%03d".format(Locale.US, idx)
                    GlobalSearchHitUi(
                        key = "${entityType.name}:$id",
                        ref = EntityRef(entityType, id, benchScope),
                        title = "合成检索条目 #%03d · 离散与算法专题".format(Locale.US, idx),
                        typeLabel = typeLabel,
                        channelLabel = if (entityType == EntityType.COURSE_MATERIAL_PAGE) "正文命中" else "标题命中",
                        snippet = "合成摘要第 $idx 项：包含课程安排、考场教室与讲义正文关键片段，用于评估大列表滑动性能。",
                        termLabel = "2025-2026-1",
                        timeLabel = "索引更新 2026-01-10 09:%02d".format(Locale.US, idx % 60),
                        locationLabel = "合成位置区 #${(idx % 8) + 1}",
                        deeplink = "dayinschool://bench/$id",
                        destination = destination,
                        canNavigate = destination != SearchHitDestination.KNOWLEDGE,
                        navigationHint = "基准合成结果，不触发真实跳转",
                        pageIndex = if (entityType == EntityType.COURSE_MATERIAL_PAGE) (idx % 12) + 1 else null
                    )
                }
                return GlobalSearchUiState(
                    status = GlobalSearchStatus.CONTENT,
                    query = "合成",
                    typeFilter = SearchTypeFilter.ALL,
                    results = hits,
                    totalCount = hits.size,
                    nextOffset = null
                )
            }

            private fun defaultPeriodTimes(timeTableId: String): List<PeriodTime> = listOf(
                1 to (LocalTime.of(8, 30) to LocalTime.of(9, 15)),
                2 to (LocalTime.of(9, 20) to LocalTime.of(10, 5)),
                3 to (LocalTime.of(10, 25) to LocalTime.of(11, 10)),
                4 to (LocalTime.of(11, 15) to LocalTime.of(12, 0)),
                5 to (LocalTime.of(14, 0) to LocalTime.of(14, 45)),
                6 to (LocalTime.of(14, 50) to LocalTime.of(15, 35)),
                7 to (LocalTime.of(15, 55) to LocalTime.of(16, 40)),
                8 to (LocalTime.of(16, 45) to LocalTime.of(17, 30)),
                9 to (LocalTime.of(19, 0) to LocalTime.of(19, 45)),
                10 to (LocalTime.of(19, 50) to LocalTime.of(20, 35))
            ).map { (no, pair) ->
                PeriodTime(
                    id = "bench-period-$no",
                    timeTableId = timeTableId,
                    periodNo = no,
                    startLocalTime = pair.first,
                    endLocalTime = pair.second
                )
            }
        }
    }

    private companion object {
        const val ENV_TAG = "devbox-robolectric-jvm (no-kvm-emulator; Macrobenchmark pending kvm group)"
        const val COLD_START_P95_CEILING_MS = 5_000.0
        const val SCROLL_FRAME_P95_CEILING_MS = 1_000.0
        const val SCROLL_SWIPE_P95_CEILING_MS = 5_000.0
        const val RECOMPOSITION_P95_CEILING_MS = 3_000.0

        fun nanosToMs(nanos: Long): Double = nanos / 1_000_000.0

        fun summarize(metric: String, samples: List<Double>): BenchmarkStats {
            val sorted = samples.sorted()
            return BenchmarkStats(
                metric = metric,
                count = sorted.size,
                p50Ms = percentile(sorted, 0.50),
                p95Ms = percentile(sorted, 0.95),
                meanMs = sorted.average(),
                maxMs = sorted.last()
            )
        }

        fun percentile(sorted: List<Double>, ratio: Double): Double {
            val index = ceil(ratio * sorted.size).toInt().coerceIn(1, sorted.size) - 1
            return sorted[index]
        }

        fun format2(value: Double): String = String.format(Locale.US, "%.2f", value)
    }
}
