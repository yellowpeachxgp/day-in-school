package cn.edu.haut.campus.widget.common

import android.view.View
import android.widget.TextView
import androidx.core.view.drawToBitmap
import cn.edu.haut.campus.widget.nextclass.R as NextClassR
import cn.edu.haut.campus.widget.timeline.R as TimelineR
import cn.edu.haut.campus.widget.today.R as TodayR
import cn.edu.haut.campus.widget.week.R as WeekR
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.time.DayOfWeek

/**
 * N-13b 补齐第 5 款快递取件码小组件、账号切换占位以及全部小组件的浅色 / 深色 / 200% 字号 Roborazzi 基线。
 * 与既有 LegacyWidgetRoborazziTest 15 张浅色基线解耦并存，共同构成完整覆盖矩阵。
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36],
    qualifiers = "zh-rCN-w480dp-h800dp-notnight-mdpi",
    instrumentedPackages = ["cn.edu.haut.campus.widget.common"],
    shadows = [FixedWidgetScheduleShadow::class]
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class WidgetThemeAndScaleRoborazziTest {
    private val fixture = WidgetScheduleFixture
    private val host = WidgetTestHost()

    @After
    fun tearDown() {
        host.close()
    }

    // --- 1. 快递取件码小组件（第 5 款）：浅色待取 / 浅色空态 / 深色待取 / 200% 字号 ---

    @Test
    fun parcelPendingLight() {
        val root = host.renderParcel()
        assertEquals("待取 3 件", root.findViewById<TextView>(TodayR.id.tv_parcel_count_badge).text.toString())
        assertEquals("3-2-1048", root.findViewById<TextView>(TodayR.id.tv_parcel_code_main).text.toString())
        assertEquals("5-1-2089", root.findViewById<TextView>(TodayR.id.tv_parcel_sub_1_code).text.toString())
        assertEquals("7-4-3012", root.findViewById<TextView>(TodayR.id.tv_parcel_sub_2_code).text.toString())
        root.captureWidget()
    }

    @Test
    fun parcelEmptyLight() {
        val root = host.renderParcel(parcels = emptyList())
        assertEquals("无待取", root.findViewById<TextView>(TodayR.id.tv_parcel_count_badge).text.toString())
        assertEquals("暂无待取件", root.findViewById<TextView>(TodayR.id.tv_parcel_code_main).text.toString())
        root.captureWidget()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w480dp-h800dp-night-mdpi")
    fun parcelPendingDark() {
        val root = host.renderParcel()
        assertEquals("3-2-1048", root.findViewById<TextView>(TodayR.id.tv_parcel_code_main).text.toString())
        root.captureWidget()
    }

    @Test
    fun parcelPendingFont200() {
        host.applyFontScale(2.0f)
        val root = host.renderParcel()
        assertEquals(View.GONE, root.findViewById<View>(TodayR.id.layout_parcel_secondary).visibility)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_parcel_header)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_parcel_station)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_parcel_code_main)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_parcel_meta_main)
        root.captureWidget()
    }

    // --- 2. 账号切换占位小组件：浅色 / 深色 / 200% 字号 ---

    @Test
    fun accountSwitchingLight() {
        val root = host.renderAccountSwitching()
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, R.id.tv_widget_switching_message)
        root.captureWidget()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w480dp-h800dp-night-mdpi")
    fun accountSwitchingDark() {
        val root = host.renderAccountSwitching()
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, R.id.tv_widget_switching_message)
        root.captureWidget()
    }

    @Test
    fun accountSwitchingFont200() {
        host.applyFontScale(2.0f)
        val root = host.renderAccountSwitching()
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, R.id.tv_widget_switching_message)
        root.captureWidget()
    }

    // --- 3. 今日课表 4×2：深色 / 200% 字号 ---

    @Test
    @Config(qualifiers = "zh-rCN-w480dp-h800dp-night-mdpi")
    fun todayUpcomingDark() {
        val root = host.renderToday()
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_focus_title)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_focus_meta)
        WidgetTestHost.assertMinTouchTarget(root.findViewById(TodayR.id.tv_focus_meta))
        root.captureWidget()
    }

    @Test
    fun todayUpcomingFont200() {
        host.applyFontScale(2.0f)
        val root = host.renderToday()
        assertEquals(View.GONE, root.findViewById<View>(TodayR.id.layout_subsequent).visibility)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_today_header)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_focus_status)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_focus_title)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TodayR.id.tv_focus_meta)
        WidgetTestHost.assertMinTouchTarget(root.findViewById(TodayR.id.tv_focus_meta))
        root.captureWidget()
    }

    // --- 4. 下一节课 2×2：深色 / 200% 字号 ---

    @Test
    @Config(qualifiers = "zh-rCN-w480dp-h800dp-night-mdpi")
    fun nextClassInProgressDark() {
        val root = host.renderNextClass()
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, NextClassR.id.tv_course_name)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, NextClassR.id.tv_room_and_teacher)
        root.captureWidget()
    }

    @Test
    fun nextClassInProgressFont200() {
        host.applyFontScale(2.0f)
        val root = host.renderNextClass()
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, NextClassR.id.tv_status_badge)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, NextClassR.id.tv_course_name)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, NextClassR.id.tv_time_range)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, NextClassR.id.tv_room_and_teacher)
        WidgetTestHost.assertMinTouchTarget(root.findViewById(NextClassR.id.layout_room_bar))
        root.captureWidget()
    }

    // --- 5. 今日时间轴 4×4：深色 / 200% 字号 ---

    @Test
    @Config(qualifiers = "zh-rCN-w480dp-h800dp-night-mdpi")
    fun timelineCoursesDark() {
        val root = host.renderTimeline()
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TimelineR.id.tv_tl_slot_1)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TimelineR.id.tv_tl_footer)
        root.captureWidget()
    }

    @Test
    fun timelineCoursesFont200() {
        host.applyFontScale(2.0f)
        val root = host.renderTimeline()
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TimelineR.id.tv_tl_title)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TimelineR.id.tv_tl_time_1)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TimelineR.id.tv_tl_slot_1)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, TimelineR.id.tv_tl_footer)
        root.captureWidget()
    }

    // --- 6. 本周课表 4×4：深色 / 200% 字号 ---

    @Test
    @Config(qualifiers = "zh-rCN-w480dp-h800dp-night-mdpi")
    fun weekCoursesDark() {
        val root = host.renderWeek(data = weekWithWeekendData())
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, WeekR.id.tv_wk_day_1)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, WeekR.id.tv_wk_day_6)
        root.captureWidget()
    }

    @Test
    fun weekCoursesFont200() {
        host.applyFontScale(2.0f)
        val root = host.renderWeek(data = weekWithWeekendData())
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, WeekR.id.tv_wk_header)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, WeekR.id.tv_wk_label_1)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, WeekR.id.tv_wk_day_1)
        WidgetTestHost.assertVisibleWithoutVerticalClipping(root, WeekR.id.tv_wk_label_6)
        root.captureWidget()
    }

    private fun weekWithWeekendData() = fixture.data(
        rules = listOf(
            fixture.chainRules()[0],
            fixture.chainRules()[1].copy(weekday = DayOfWeek.WEDNESDAY),
            fixture.chainRules()[2].copy(weekday = DayOfWeek.SATURDAY)
        )
    )

    private fun View.captureWidget() {
        drawToBitmap().captureRoboImage()
    }
}
