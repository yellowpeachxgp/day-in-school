package cn.edu.haut.campus.widget.common

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.drawToBitmap
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.DirectScheduleData
import cn.edu.haut.campus.core.model.WidgetType
import cn.edu.haut.campus.widget.nextclass.NextClassAppWidgetProvider
import cn.edu.haut.campus.widget.nextclass.R as NextClassR
import cn.edu.haut.campus.widget.timeline.TimelineAppWidgetProvider
import cn.edu.haut.campus.widget.timeline.R as TimelineR
import cn.edu.haut.campus.widget.today.TodayAppWidgetProvider
import cn.edu.haut.campus.widget.today.R as TodayR
import cn.edu.haut.campus.widget.week.WeekAppWidgetProvider
import cn.edu.haut.campus.widget.week.R as WeekR
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.LooperMode
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers.ClassParameter
import org.xmlpull.v1.XmlPullParser
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36],
    qualifiers = "zh-rCN-w480dp-h800dp-notnight-mdpi",
    instrumentedPackages = ["cn.edu.haut.campus.widget.common"],
    shadows = [FixedWidgetScheduleShadow::class]
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class LegacyWidgetRoborazziTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val fixture = WidgetScheduleFixture
    private val mondayHeader = "09月07日 周一 · 第 1 教学周"
    private val inClassTime = fixture.beforeClasses.withHour(10).withMinute(20)
    private val afterClasses = fixture.beforeClasses.with(LocalTime.of(20, 0))
    private val longCourseTitle = "面向计算机科学与工程的综合实践和系统设计"
    private lateinit var activity: ActivityController<Activity>
    private var snapshotElapsedRealtime = 0L

    @After
    fun closeHost() {
        if (::activity.isInitialized) activity.pause().stop().destroy()
    }

    @Test
    fun todayUpcomingAndTwoFollowingCourses() {
        val root = renderToday()
        root.assertText(TodayR.id.tv_today_header, mondayHeader)
        root.assertUpcomingTodayFocus()
        assertEquals(View.VISIBLE, root.findViewById<View>(TodayR.id.layout_subsequent).visibility)
        root.assertText(TodayR.id.tv_sub_1, "08:55 大学物理B")
        root.assertText(TodayR.id.tv_sub_1_room, "3号教学楼 3101 · 2-3节")
        root.assertText(TodayR.id.tv_sub_2, "10:10 离散数学C")
        root.assertText(TodayR.id.tv_sub_2_room, "3号教学楼 3101 · 3-4节")
        root.captureWidget()
    }

    @Test
    fun todayNotImported() {
        val root = renderToday(fixture.data(rules = emptyList()))
        root.assertText(TodayR.id.tv_today_header, mondayHeader)
        root.assertText(TodayR.id.tv_focus_status, "未同步")
        root.assertText(TodayR.id.tv_focus_title, "点击导入本学期课表")
        root.assertText(TodayR.id.tv_focus_meta, "登录教务系统即可一键同步课表与考试", allowEllipsis = true)
        assertEquals(View.GONE, root.findViewById<Chronometer>(TodayR.id.chronometer_today).visibility)
        root.captureWidget()
    }

    @Test
    fun weekCoursesAcrossWeekdaysAndWeekend() {
        val rules = fixture.chainRules()
        val root = renderWeek(fixture.data(rules = listOf(
            rules[0],
            rules[1].copy(weekday = DayOfWeek.WEDNESDAY),
            rules[2].copy(weekday = DayOfWeek.SATURDAY)
        )))
        root.assertText(WeekR.id.tv_wk_header, "本周课表 · 第 1 教学周")
        root.assertText(WeekR.id.tv_wk_sub, "今日 周一")
        root.assertText(WeekR.id.tv_wk_label_1, "● 周一")
        root.assertText(WeekR.id.tv_wk_day_1, "1-2 高等数学A @3教3101")
        root.assertText(WeekR.id.tv_wk_badge_1, "1节")
        root.assertText(WeekR.id.tv_wk_day_3, "2-3 大学物理B @3教3101")
        root.assertText(WeekR.id.tv_wk_day_6, "3-4 离散数学C @3教3101")
        assertEquals(fixture.accentArgb, root.findViewById<TextView>(WeekR.id.tv_wk_day_1).currentTextColor)
        assertEquals(View.VISIBLE, root.findViewById<View>(WeekR.id.layout_wk_row_6).visibility)
        assertEquals(View.VISIBLE, root.findViewById<View>(WeekR.id.layout_wk_row_7).visibility)
        root.captureWidget()
    }

    @Test
    fun weekEmptyHidesWeekendRows() {
        val root = renderWeek(fixture.data(rules = emptyList()))
        root.assertText(WeekR.id.tv_wk_header, "本周课表 · 第 1 教学周")
        root.assertText(WeekR.id.tv_wk_day_1, "无课")
        root.assertText(WeekR.id.tv_wk_day_5, "无课")
        assertEquals(View.GONE, root.findViewById<View>(WeekR.id.layout_wk_row_6).visibility)
        assertEquals(View.GONE, root.findViewById<View>(WeekR.id.layout_wk_row_7).visibility)
        root.captureWidget()
    }

    @Test
    fun timelineShowsThreeOrderedCoursesAndFreeSlot() {
        val root = renderTimeline()
        root.assertText(TimelineR.id.tv_tl_title, mondayHeader)
        root.assertText(TimelineR.id.tv_tl_now_indicator, "共 3 节课")
        root.assertText(TimelineR.id.tv_tl_time_1, "08:00–09:40")
        root.assertText(TimelineR.id.tv_tl_slot_1, "高等数学A")
        root.assertText(TimelineR.id.tv_tl_room_1, "3教3101")
        root.assertText(TimelineR.id.tv_tl_time_2, "08:55–10:55")
        root.assertText(TimelineR.id.tv_tl_slot_2, "大学物理B")
        root.assertText(TimelineR.id.tv_tl_time_3, "10:10–11:50")
        root.assertText(TimelineR.id.tv_tl_slot_3, "离散数学C")
        root.assertText(TimelineR.id.tv_tl_time_4, "空闲时段")
        root.assertText(TimelineR.id.tv_tl_slot_4, "自由学习或休息")
        assertEquals(View.GONE, root.findViewById<View>(TimelineR.id.tv_tl_room_4).visibility)
        assertEquals(fixture.accentArgb, root.findViewById<TextView>(TimelineR.id.tv_tl_slot_1).currentTextColor)
        root.assertText(TimelineR.id.tv_tl_footer, "距开始 30 分钟 · 高等数学A · 3号教学楼 3101")
        root.captureWidget()
    }

    @Test
    fun timelineFreeDayWithNextCourseHint() {
        val root = renderTimeline(fixture.beforeClasses.plusDays(2))
        root.assertText(TimelineR.id.tv_tl_title, "09月09日 周三 · 第 1 教学周")
        root.assertText(TimelineR.id.tv_tl_now_indicator, "共 0 节课")
        root.assertText(TimelineR.id.tv_tl_slot_1, "今天没有安排课程")
        root.assertText(TimelineR.id.tv_tl_time_2, "09月14日 08:00")
        root.assertText(TimelineR.id.tv_tl_slot_2, "高等数学A")
        root.assertText(TimelineR.id.tv_tl_room_2, "3教3101")
        root.assertText(TimelineR.id.tv_tl_slot_3, "图书馆选座与空教室查询")
        root.assertText(TimelineR.id.tv_tl_slot_4, "查看完整学期课表")
        root.captureWidget()
    }

    @Test
    fun nextClassInProgressCountsDownToEnd() {
        val root = renderNextClass(now = inClassTime)
        root.assertText(NextClassR.id.tv_week_tag, "第1周")
        root.assertText(NextClassR.id.tv_status_badge, "正在上课")
        root.assertText(NextClassR.id.tv_course_name, "大学物理B")
        root.assertText(NextClassR.id.tv_time_range, "08:55–10:55 · 2-3节")
        root.assertText(NextClassR.id.tv_room_and_teacher, "3号教学楼 3101")
        root.assertText(NextClassR.id.tv_teacher_tag, "乙老师 ›")
        root.assertCountdown(NextClassR.id.chronometer_countdown, "剩 35:00", minutes = 35)
        root.captureWidget()
    }

    @Test
    fun nextClassUnresolvedTimeKeepsPeriodAndHidesCountdown() {
        val root = renderNextClass(data = fixture.data(periodTimes = emptyList()))
        root.assertText(NextClassR.id.tv_course_name, "高等数学A")
        root.assertText(NextClassR.id.tv_time_range, "1-2节 · 作息待设")
        root.assertText(NextClassR.id.tv_room_and_teacher, "3号教学楼 3101")
        assertEquals(View.GONE, root.findViewById<Chronometer>(NextClassR.id.chronometer_countdown).visibility)
        root.captureWidget()
    }

    @Test
    fun todayAt144DpHeight() {
        val root = renderToday(heightDp = 144)
        root.assertUpcomingTodayFocus()
        root.assertText(TodayR.id.tv_sub_1, "08:55 大学物理B")
        root.assertText(TodayR.id.tv_sub_1_room, "3号教学楼 3101 · 2-3节")
        root.assertText(TodayR.id.tv_sub_2, "10:10 离散数学C")
        root.assertText(TodayR.id.tv_sub_2_room, "3号教学楼 3101 · 3-4节")
        root.inspectLabels(
            TodayR.id.tv_focus_title, TodayR.id.tv_focus_time, TodayR.id.tv_focus_meta,
            TodayR.id.chronometer_today, TodayR.id.tv_sub_1_room, TodayR.id.tv_sub_2_room
        )
        root.captureWidget()
    }

    @Test
    fun todayFollowingColumnFitsAtCompactWidthBoundary() {
        val root = renderToday(widthDp = 320, heightDp = 144)
        root.assertUpcomingTodayFocus()
        root.assertText(TodayR.id.tv_sub_1_room, "3号教学楼 3101 · 2-3节")
        root.assertText(TodayR.id.tv_sub_2_room, "3号教学楼 3101 · 3-4节")
    }

    @Test
    fun todayAtDeclaredMinimum() {
        val root = renderMinimumToday()
        root.assertText(TodayR.id.tv_today_header, "09/07 周一")
        root.assertUpcomingTodayFocus()
        assertEquals(View.GONE, root.findViewById<View>(TodayR.id.layout_subsequent).visibility)
        assertTrue(root.hasOnClickListeners())
        assertTrue(root.findViewById<View>(TodayR.id.tv_focus_meta).hasOnClickListeners())
        root.inspectLabels(
            TodayR.id.tv_focus_title, TodayR.id.tv_focus_time, TodayR.id.tv_focus_meta,
            TodayR.id.chronometer_today
        )
        root.captureWidget()
    }

    @Test
    fun todayMinimumAfterClassesKeepsNextTeachingDay() {
        val root = renderMinimumToday(now = afterClasses)
        root.assertText(TodayR.id.tv_focus_status, "今日结课")
        root.assertText(TodayR.id.tv_focus_title, "今日 3 节课已结束")
        root.assertText(TodayR.id.tv_focus_meta, "下次课：09月14日 08:00")
        root.assertHidden(TodayR.id.chronometer_today)
        root.captureWidget()
    }

    @Test
    fun todayMinimumWithoutPeriodsKeepsPeriodRange() {
        val root = renderMinimumToday(data = fixture.data(periodTimes = emptyList()))
        root.assertText(TodayR.id.tv_focus_title, "高等数学A")
        root.assertText(TodayR.id.tv_focus_status, "作息待设")
        root.assertText(TodayR.id.tv_focus_time, "1-2节")
        root.assertText(TodayR.id.tv_focus_meta, "3号教学楼 3101 · 1-2节")
        root.assertHidden(TodayR.id.chronometer_today)
    }

    @Test
    fun todayMinimumWithoutImportKeepsEntry() {
        val root = renderMinimumToday(data = fixture.data(rules = emptyList()))
        root.assertText(TodayR.id.tv_focus_status, "未同步")
        root.assertText(TodayR.id.tv_focus_title, "点击导入课表")
        root.assertText(TodayR.id.tv_focus_meta, "同步教务课表和考试")
        assertTrue(root.hasOnClickListeners())
        root.assertHidden(TodayR.id.chronometer_today)
    }

    @Test
    fun todayMinimumLongTitleLeavesRoomForTimeAndPlace() {
        val root = renderMinimumToday(data = longTitleSchedule())
        root.assertText(TodayR.id.tv_focus_title, longCourseTitle, allowEllipsis = true)
        assertEquals(1, root.findViewById<TextView>(TodayR.id.tv_focus_title).layout.lineCount)
        root.assertText(TodayR.id.tv_focus_time, "08:00–09:40")
        root.assertText(TodayR.id.tv_focus_meta, "3号教学楼 3101 · 1-2节")
        root.assertCountdown(TodayR.id.chronometer_today, "上课 30:00", minutes = 30)
    }

    @Test
    fun todayRestoresPaddingOnReapplyAfterGrow() {
        val root = renderMinimumToday()
        val widgetView = root.parent as AppWidgetHostView
        val id = fixture.config.appWidgetId
        val manager = AppWidgetManager.getInstance(context)
        val density = context.resources.displayMetrics.density
        val outerWidth = 360 + (widgetView.paddingLeft + widgetView.paddingRight) / density
        val outerHeight = 168 + (widgetView.paddingTop + widgetView.paddingBottom) / density
        widgetView.updateAppWidgetSize(Bundle(), listOf(SizeF(outerWidth, outerHeight)))
        runBlocking {
            TodayAppWidgetProvider.updateWidget(context, manager, id, manager.getAppWidgetOptions(id))
        }

        assertSame(root, shadowOf(manager).getViewFor(id))
        assertEquals((13 * density).toInt(), root.paddingLeft)
        assertEquals((13 * density).toInt(), root.paddingTop)
        assertEquals(View.VISIBLE, root.findViewById<View>(TodayR.id.layout_subsequent).visibility)
        assertEquals(mondayHeader, root.findViewById<TextView>(TodayR.id.tv_today_header).text.toString())
    }

    @Test
    fun nextClassAt144DpHeight() {
        val root = renderNextClass(now = inClassTime, widthDp = 174, heightDp = 144)
        root.assertText(NextClassR.id.tv_status_badge, "正在上课")
        root.assertText(NextClassR.id.tv_course_name, "大学物理B")
        root.assertText(NextClassR.id.tv_time_range, "08:55–10:55 · 2-3节")
        root.assertText(NextClassR.id.tv_room_and_teacher, "3号教学楼 3101")
        root.assertCountdown(NextClassR.id.chronometer_countdown, "剩 35:00", minutes = 35)
        root.inspectLabels(
            NextClassR.id.tv_course_name, NextClassR.id.tv_time_range,
            NextClassR.id.chronometer_countdown, NextClassR.id.tv_room_and_teacher
        )
        root.captureWidget()
    }

    @Test
    fun nextClassAtDeclaredMinimum() {
        val root = renderMinimumNextClass(now = inClassTime)
        root.assertText(NextClassR.id.tv_status_badge, "课中")
        root.assertText(NextClassR.id.tv_course_name, "大学物理B")
        root.assertText(NextClassR.id.tv_time_range, "08:55–10:55")
        root.assertText(NextClassR.id.tv_room_and_teacher, "3教3101")
        root.assertCountdown(NextClassR.id.chronometer_countdown, "剩 35:00", minutes = 35)
        assertTrue(root.hasOnClickListeners())
        assertTrue(root.findViewById<View>(NextClassR.id.layout_room_bar).hasOnClickListeners())
        root.inspectLabels(
            NextClassR.id.tv_course_name, NextClassR.id.tv_time_range,
            NextClassR.id.chronometer_countdown, NextClassR.id.tv_room_and_teacher
        )
        root.captureWidget()
    }

    @Test
    fun nextClassMinimumUpcomingKeepsHourCountdown() {
        val root = renderMinimumNextClass(now = fixture.beforeClasses.minusHours(1))
        root.assertText(NextClassR.id.tv_status_badge, "待上课")
        root.assertText(NextClassR.id.tv_course_name, "高等数学A")
        root.assertText(NextClassR.id.tv_time_range, "08:00–09:40")
        root.assertCountdown(NextClassR.id.chronometer_countdown, "距 1:30:00", minutes = 90)
    }

    @Test
    fun nextClassMinimumLongTitleLeavesRoomForTimeAndPlace() {
        val root = renderMinimumNextClass(data = longTitleSchedule())
        root.assertText(NextClassR.id.tv_course_name, longCourseTitle, allowEllipsis = true)
        assertEquals(2, root.findViewById<TextView>(NextClassR.id.tv_course_name).layout.lineCount)
        root.assertText(NextClassR.id.tv_time_range, "08:00–09:40")
        root.assertText(NextClassR.id.tv_room_and_teacher, "3教3101")
        root.assertCountdown(NextClassR.id.chronometer_countdown, "距 30:00", minutes = 30)
    }

    @Test
    fun nextClassMinimumAfterClassesKeepsNextTeachingDay() {
        val root = renderMinimumNextClass(now = afterClasses)
        root.assertText(NextClassR.id.tv_status_badge, "今日结课")
        root.assertText(NextClassR.id.tv_course_name, "高等数学A")
        root.assertText(NextClassR.id.tv_time_range, "09/14 08:00")
        root.assertText(NextClassR.id.tv_room_and_teacher, "3教3101")
        root.assertHidden(NextClassR.id.chronometer_countdown)
        root.captureWidget()
    }

    @Test
    fun nextClassMinimumWithoutPeriodsKeepsPeriodRange() {
        val root = renderMinimumNextClass(data = fixture.data(periodTimes = emptyList()))
        root.assertText(NextClassR.id.tv_course_name, "高等数学A")
        root.assertText(NextClassR.id.tv_time_range, "1-2节 · 作息待设")
        root.assertText(NextClassR.id.tv_room_and_teacher, "3教3101")
        root.assertHidden(NextClassR.id.chronometer_countdown)
        root.captureWidget()
    }

    @Test
    fun nextClassMinimumPrivacyHidesCourseAndRoom() {
        val root = renderMinimumNextClass(now = inClassTime, privacyMode = true)
        root.assertText(NextClassR.id.tv_course_name, "课程已隐藏")
        root.assertText(NextClassR.id.tv_room_and_teacher, "地点已隐藏")
        root.assertCountdown(NextClassR.id.chronometer_countdown, "剩 35:00", minutes = 35)
    }

    private fun View.assertUpcomingTodayFocus() {
        assertText(TodayR.id.tv_focus_title, "高等数学A")
        assertText(TodayR.id.tv_focus_status, "下一节课")
        assertText(TodayR.id.tv_focus_time, "08:00–09:40")
        assertText(TodayR.id.tv_focus_meta, "3号教学楼 3101 · 1-2节")
        assertCountdown(TodayR.id.chronometer_today, "上课 30:00", minutes = 30)
    }

    private fun View.assertHidden(id: Int) {
        assertEquals(View.GONE, findViewById<View>(id).visibility)
    }

    private fun longTitleSchedule(): DirectScheduleData {
        val data = fixture.data()
        val courses = data.courses.map { course ->
            if (course.id == fixture.courseA.id) course.copy(name = longCourseTitle) else course
        }
        return data.copy(courses = courses)
    }

    private fun renderMinimumToday(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses
    ): View {
        val (width, height) = declaredMinimum(TodayR.xml.widget_today_info)
        assertEquals(180 to 110, width to height)
        return renderToday(data, now, width, height)
    }

    private fun renderMinimumNextClass(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses,
        privacyMode: Boolean = false
    ): View {
        val (width, height) = declaredMinimum(NextClassR.xml.widget_next_class_info)
        assertEquals(110 to 110, width to height)
        return renderNextClass(data, now, width, height, privacyMode)
    }

    private fun declaredMinimum(resource: Int): Pair<Int, Int> {
        val namespace = "http://schemas.android.com/apk/res/android"
        return context.resources.getXml(resource).use { parser ->
            while (parser.next() != XmlPullParser.START_TAG) {
                check(parser.eventType != XmlPullParser.END_DOCUMENT)
            }
            assertEquals("appwidget-provider", parser.name)
            assertEquals(
                AppWidgetProviderInfo.RESIZE_BOTH,
                parser.getAttributeIntValue(namespace, "resizeMode", 0)
            )
            val sizes = context.resources.obtainAttributes(
                parser, intArrayOf(android.R.attr.minResizeWidth, android.R.attr.minResizeHeight)
            )
            try {
                val density = context.resources.displayMetrics.density
                (sizes.getDimensionPixelSize(0, -1) / density).toInt() to
                    (sizes.getDimensionPixelSize(1, -1) / density).toInt()
            } finally {
                sizes.recycle()
            }
        }
    }

    private fun View.inspectLabels(vararg ids: Int) {
        for (id in ids) {
            val label = findViewById<TextView>(id)
            val layout = label.layout
            val visible = Rect()
            label.getLocalVisibleRect(visible)
            val lines = 0 until (layout?.lineCount ?: 0)
            val textWidth = lines.maxOfOrNull { layout!!.getLineMax(it) } ?: 0f
            val omitted = lines.sumOf { layout!!.getEllipsisCount(it) }
            val contentWidth = label.width - label.compoundPaddingLeft - label.compoundPaddingRight
            val contentHeight = label.height - label.compoundPaddingTop - label.compoundPaddingBottom
            println(
                "R0-7 文字 ${resources.getResourceEntryName(id)} 内容=${label.text} " +
                    "视图=${label.width}×${label.height} 可见=${visible.width()}×${visible.height()} " +
                    "文字区=${contentWidth}×${contentHeight} 排版=${textWidth}×${layout?.height ?: 0} 省略=$omitted"
            )
        }
    }

    private fun renderToday(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses,
        widthDp: Int = 360,
        heightDp: Int = 168
    ) = render(
        WidgetType.TODAY_4X2, TodayAppWidgetProvider::class.java, widthDp, heightDp, data, now
    ) { manager, id, options -> TodayAppWidgetProvider.updateWidget(context, manager, id, options) }

    private fun renderWeek(data: DirectScheduleData) = render(
        WidgetType.WEEK_4X4, WeekAppWidgetProvider::class.java, 360, 288, data
    ) { manager, id, _ -> WeekAppWidgetProvider.updateWidget(context, manager, id) }

    private fun renderTimeline(now: ZonedDateTime = fixture.beforeClasses) = render(
        WidgetType.TIMELINE_4X4, TimelineAppWidgetProvider::class.java, 360, 288, fixture.data(), now
    ) { manager, id, _ -> TimelineAppWidgetProvider.updateWidget(context, manager, id) }

    private fun renderNextClass(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses,
        widthDp: Int = 210,
        heightDp: Int = 176,
        privacyMode: Boolean = false
    ) = render(
        WidgetType.NEXT_CLASS_2X2, NextClassAppWidgetProvider::class.java, widthDp, heightDp, data, now, privacyMode
    ) { manager, id, options -> NextClassAppWidgetProvider.updateSingleWidget(context, manager, id, options) }

    private fun render(
        type: WidgetType,
        provider: Class<out AppWidgetProvider>,
        widthDp: Int,
        heightDp: Int,
        data: DirectScheduleData,
        now: ZonedDateTime = fixture.beforeClasses,
        privacyMode: Boolean = false,
        update: suspend (AppWidgetManager, Int, Bundle) -> Unit
    ): View = runBlocking {
        SystemClock.setCurrentTimeMillis(now.toInstant().toEpochMilli())
        activity = Robolectric.buildActivity(Activity::class.java).setup()
        val widgetContainer = FrameLayout(activity.get())
        activity.get().setContentView(widgetContainer)

        val session = AccountSessionCoordinator.getInstance(context).initialize()
        val config = fixture.config.copy(widgetType = type, privacyMode = privacyMode)
        snapshotElapsedRealtime = SystemClock.elapsedRealtime()
        Shadow.extract<FixedWidgetScheduleShadow>(ScheduleSnapshotUseCase).snapshot = fixture.compose(
            data = data,
            now = now,
            elapsedRealtime = snapshotElapsedRealtime,
            config = config,
            profileId = session.profileId,
            generation = session.generation
        )

        val manager = AppWidgetManager.getInstance(context)
        val host = shadowOf(manager)
        host.addBoundWidget(config.appWidgetId, AppWidgetProviderInfo().apply {
            this.provider = ComponentName(context, provider)
        })
        val widgetView = AppWidgetHostView(context)
        // Robolectric 的默认影子省略 setAppWidget 的系统内边距，使用框架实现设置宿主。
        Shadow.directlyOn<Void, AppWidgetHostView>(
            widgetView, AppWidgetHostView::class.java, "setAppWidget",
            ClassParameter.from(Int::class.javaPrimitiveType!!, config.appWidgetId),
            ClassParameter.from(AppWidgetProviderInfo::class.java, null)
        )
        val density = context.resources.displayMetrics.density
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        val outerWidth = width + widgetView.paddingLeft + widgetView.paddingRight
        val outerHeight = height + widgetView.paddingTop + widgetView.paddingBottom

        widgetView.updateAppWidgetSize(Bundle(), listOf(SizeF(outerWidth / density, outerHeight / density)))
        val options = manager.getAppWidgetOptions(config.appWidgetId)
        assertEquals(widthDp, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH))
        assertEquals(heightDp, options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT))
        update(manager, config.appWidgetId, options)
        val root = requireNotNull(host.getViewFor(config.appWidgetId)) { "小组件未发布 RemoteViews" }

        widgetView.addView(root)
        widgetContainer.addView(widgetView, FrameLayout.LayoutParams(outerWidth, outerHeight))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(root.isAttachedToWindow)
        widgetView.measure(
            View.MeasureSpec.makeMeasureSpec(outerWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(outerHeight, View.MeasureSpec.EXACTLY)
        )
        widgetView.layout(0, 0, outerWidth, outerHeight)
        assertEquals(width to height, root.width to root.height)
        assertEquals(widgetView.paddingLeft to widgetView.paddingTop, root.left to root.top)
        println("R0-7 尺寸 $type 宿主=${outerWidth}×${outerHeight} 内容=${root.width}×${root.height} 选项=${widthDp}×${heightDp}")
        root
    }

    private fun View.assertText(id: Int, expected: String, allowEllipsis: Boolean = false) {
        val label = findViewById<TextView>(id)
        val name = resources.getResourceEntryName(id)
        assertEquals(name, expected, label.text.toString())
        assertEquals(name, View.VISIBLE, label.visibility)
        assertTrue(name, label.width > 0 && label.height > 0)
        val textLayout = requireNotNull(label.layout)
        val visible = Rect()
        assertTrue("$name 应处于宿主的可见区域", label.getLocalVisibleRect(visible))
        // 单行右对齐文本的局部可见矩形可能以滚动量为原点。
        assertEquals("$name 应完整可见", label.width to label.height, visible.width() to visible.height())
        val contentHeight = label.height - label.compoundPaddingTop - label.compoundPaddingBottom
        assertTrue("$name 的排版需要 ${textLayout.height}px，可用 ${contentHeight}px", textLayout.height <= contentHeight)
        if (!allowEllipsis) {
            val contentWidth = label.width - label.compoundPaddingLeft - label.compoundPaddingRight
            assertTrue("$name 的文字应完整落在宽度内", (0 until textLayout.lineCount).all {
                textLayout.getEllipsisCount(it) == 0 && textLayout.getLineMax(it) <= contentWidth
            })
        }
    }

    private fun View.assertCountdown(id: Int, text: String, minutes: Long) {
        assertText(id, text)
        val countdown = findViewById<Chronometer>(id)
        assertTrue(countdown.isCountDown)
        assertEquals(snapshotElapsedRealtime + Duration.ofMinutes(minutes).toMillis(), countdown.base)
    }

    private fun View.captureWidget() {
        drawToBitmap().captureRoboImage()
    }
}

/** 用合成课表替代仓储读取，保留生产快照组装、Provider、账号代际检查和 Android 布局应用。 */
@Implements(ScheduleSnapshotUseCase::class, isInAndroidSdk = false)
class FixedWidgetScheduleShadow {
    lateinit var snapshot: WidgetScheduleSnapshot

    @Implementation
    @Suppress("UNUSED_PARAMETER")
    fun loadForWidget(
        context: Context,
        appWidgetId: Int,
        defaultType: WidgetType,
        now: ZonedDateTime,
        continuation: kotlin.coroutines.Continuation<WidgetScheduleSnapshot?>
    ): Any {
        assertEquals(snapshot.config.appWidgetId, appWidgetId)
        assertEquals(snapshot.config.widgetType, defaultType)
        return snapshot
    }
}
