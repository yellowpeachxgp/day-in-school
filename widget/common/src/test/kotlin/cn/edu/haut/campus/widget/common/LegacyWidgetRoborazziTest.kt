package cn.edu.haut.campus.widget.common

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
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
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36],
    qualifiers = "zh-rCN-notnight-mdpi",
    instrumentedPackages = ["cn.edu.haut.campus.widget.common"],
    shadows = [FixedWidgetScheduleShadow::class]
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class LegacyWidgetRoborazziTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val fixture = WidgetScheduleFixture
    private val mondayHeader = "09月07日 周一 · 第 1 教学周"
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
        root.assertText(TodayR.id.tv_focus_title, "高等数学A")
        root.assertText(TodayR.id.tv_focus_status, "下一节课")
        root.assertText(TodayR.id.tv_focus_time, "08:00–09:40")
        root.assertText(TodayR.id.tv_focus_meta, "3号教学楼 3101 · 1-2节")
        root.assertCountdown(TodayR.id.chronometer_today, "上课 30:00", minutes = 30)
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
        val root = renderNextClass(now = fixture.beforeClasses.withHour(10).withMinute(20))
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

    private fun renderToday(data: DirectScheduleData = fixture.data()) = render(
        WidgetType.TODAY_4X2, TodayAppWidgetProvider::class.java, 360, 168, data
    ) { manager, id, options -> TodayAppWidgetProvider.updateWidget(context, manager, id, options) }

    private fun renderWeek(data: DirectScheduleData) = render(
        WidgetType.WEEK_4X4, WeekAppWidgetProvider::class.java, 360, 288, data
    ) { manager, id, _ -> WeekAppWidgetProvider.updateWidget(context, manager, id) }

    private fun renderTimeline(now: ZonedDateTime = fixture.beforeClasses) = render(
        WidgetType.TIMELINE_4X4, TimelineAppWidgetProvider::class.java, 360, 288, fixture.data(), now
    ) { manager, id, _ -> TimelineAppWidgetProvider.updateWidget(context, manager, id) }

    private fun renderNextClass(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses
    ) = render(
        WidgetType.NEXT_CLASS_2X2, NextClassAppWidgetProvider::class.java, 210, 176, data, now
    ) { manager, id, options -> NextClassAppWidgetProvider.updateSingleWidget(context, manager, id, options) }

    private fun render(
        type: WidgetType,
        provider: Class<out AppWidgetProvider>,
        widthDp: Int,
        heightDp: Int,
        data: DirectScheduleData,
        now: ZonedDateTime = fixture.beforeClasses,
        update: suspend (AppWidgetManager, Int, Bundle) -> Unit
    ): View = runBlocking {
        SystemClock.setCurrentTimeMillis(now.toInstant().toEpochMilli())
        activity = Robolectric.buildActivity(Activity::class.java).setup()
        val widgetContainer = FrameLayout(activity.get())
        activity.get().setContentView(widgetContainer)

        val session = AccountSessionCoordinator.getInstance(context).initialize()
        val config = fixture.config.copy(widgetType = type)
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
        val options = Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp) }
        update(manager, config.appWidgetId, options)
        val root = requireNotNull(host.getViewFor(config.appWidgetId)) { "小组件未发布 RemoteViews" }

        val density = context.resources.displayMetrics.density
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        // 倒计时首次以配置的格式显示时，组件已经挂到可见窗口。
        widgetContainer.addView(root, FrameLayout.LayoutParams(width, height))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(root.isAttachedToWindow)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, width, height)
        root
    }

    private fun View.assertText(id: Int, expected: String, allowEllipsis: Boolean = false) {
        val label = findViewById<TextView>(id)
        val name = resources.getResourceEntryName(id)
        assertEquals(name, expected, label.text.toString())
        assertEquals(name, View.VISIBLE, label.visibility)
        assertTrue(name, label.width > 0 && label.height > 0)
        val textLayout = requireNotNull(label.layout)
        val contentHeight = label.height - label.compoundPaddingTop - label.compoundPaddingBottom
        assertTrue("$name 的文字应完整落在高度内", textLayout.height <= contentHeight)
        if (!allowEllipsis) {
            assertTrue("$name 的文字不应被省略", (0 until textLayout.lineCount).all {
                textLayout.getEllipsisCount(it) == 0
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
