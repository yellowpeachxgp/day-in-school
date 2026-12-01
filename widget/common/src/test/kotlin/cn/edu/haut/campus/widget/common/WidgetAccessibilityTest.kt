package cn.edu.haut.campus.widget.common

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import cn.edu.haut.campus.widget.nextclass.R as NextClassR
import cn.edu.haut.campus.widget.timeline.R as TimelineR
import cn.edu.haut.campus.widget.today.R as TodayR
import cn.edu.haut.campus.widget.week.R as WeekR
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.time.DayOfWeek

/**
 * N-13b 五款桌面小组件 + 账号切换占位无障碍属性与深色对比度单元测试：
 * 1) 校验装饰元素 importantForAccessibility=NO；
 * 2) 校验交互与状态元素具备清晰中文 contentDescription（不含裸装饰符号）；
 * 3) 校验可点击容器满足 >= 48dp 最小触控尺寸；
 * 4) 校验深色模式下全部小组件（含 widget_account_switching）满足 WCAG AA 4.5:1 对比度。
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
class WidgetAccessibilityTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val fixture = WidgetScheduleFixture
    private val host = WidgetTestHost()

    @After
    fun tearDown() {
        host.close()
    }

    @Test
    fun accountSwitchingLight_hasA11ySemanticsTouchTargetAndContrast() {
        val root = host.renderAccountSwitching()
        assertTrue(root.hasOnClickListeners())
        WidgetTestHost.assertMinTouchTarget(root)

        val rootDesc = root.contentDescription?.toString().orEmpty()
        assertTrue("账号切换根容器应包含中文无障碍描述", rootDesc.contains("账号切换") && rootDesc.contains("点按打开应用"))

        val message = root.findViewById<TextView>(R.id.tv_widget_switching_message)
        assertNotNull(message)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, message.importantForAccessibility)
        assertEquals(ContextCompat.getColor(context, R.color.widget_common_text_primary), message.currentTextColor)
        WidgetTestHost.assertContrastAtLeast(
            "账号切换浅色正文",
            message.currentTextColor,
            ContextCompat.getColor(context, R.color.widget_common_surface_bg)
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w480dp-h800dp-night-mdpi")
    fun accountSwitchingDark_usesNightPaletteWithHighContrast() {
        val root = host.renderAccountSwitching()
        WidgetTestHost.assertMinTouchTarget(root)

        val bg = ContextCompat.getColor(context, R.color.widget_common_surface_bg)
        val fg = root.findViewById<TextView>(R.id.tv_widget_switching_message).currentTextColor
        assertEquals(0xFF121722.toInt(), bg)
        assertEquals(0xFFF1F5F9.toInt(), fg)
        assertNotEquals(ContextCompat.getColor(context, android.R.color.system_neutral1_900), fg)
        WidgetTestHost.assertContrastAtLeast("账号切换深色正文", fg, bg)
    }

    @Test
    fun todayWidget_hasDecorativeExclusionContentDescriptionsAnd48DpTargets() {
        val root = host.renderToday()
        assertTrue(root.hasOnClickListeners())
        WidgetTestHost.assertMinTouchTarget(root)

        val accentBar = root.findViewById<View>(TodayR.id.view_today_accent_bar)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, accentBar.importantForAccessibility)

        val focusMeta = root.findViewById<View>(TodayR.id.tv_focus_meta)
        assertTrue(focusMeta.hasOnClickListeners())
        WidgetTestHost.assertMinTouchTarget(focusMeta)

        assertContainsChineseDescription(root, "今日课表小组件", "高等数学A")
        assertContainsChineseDescription(root.findViewById(TodayR.id.tv_focus_status), "当前课程状态", "下一节课")
        // Android Chronometer 原生重写 getContentDescription() 返回本地化实时剩余时长（如 "30分钟0秒钟"）
        assertContainsChineseDescription(root.findViewById(TodayR.id.chronometer_today), "30分钟")
        assertContainsChineseDescription(focusMeta, "上课地点", "校园地图")
        assertContainsChineseDescription(root.findViewById(TodayR.id.layout_sub_slot_1), "后续安排", "大学物理B")
        assertContainsChineseDescription(root.findViewById(TodayR.id.layout_sub_slot_2), "后续安排", "离散数学C")
    }

    @Test
    fun parcelWidget_hasDecorativeExclusionContentDescriptionsAnd48DpTarget() {
        val root = host.renderParcel()
        assertTrue(root.hasOnClickListeners())
        WidgetTestHost.assertMinTouchTarget(root)

        val accentBar = root.findViewById<View>(TodayR.id.view_parcel_accent_bar)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, accentBar.importantForAccessibility)

        assertContainsChineseDescription(root, "校园驿站取件码小组件", "待取 3 件", "3-2-1048")
        assertContainsChineseDescription(root.findViewById(TodayR.id.tv_parcel_count_badge), "快递待取状态", "待取 3 件")
        assertContainsChineseDescription(root.findViewById(TodayR.id.tv_parcel_code_main), "首要取件码", "3-2-1048")
        assertContainsChineseDescription(root.findViewById(TodayR.id.layout_parcel_sub_1), "5-1-2089")
        assertContainsChineseDescription(root.findViewById(TodayR.id.layout_parcel_sub_2), "7-4-3012")

        // 空态也不应包含裸装饰箭头符号
        val emptyRoot = host.renderParcel(parcels = emptyList())
        assertContainsChineseDescription(emptyRoot, "暂无待取件", "快递中心")
        val sub2Desc = emptyRoot.findViewById<View>(TodayR.id.layout_parcel_sub_2).contentDescription.toString()
        assertFalse("无障碍文案不应包含装饰箭头符号", sub2Desc.contains("›"))
    }

    @Test
    fun nextClassWidget_hasDecorativeExclusionMergedRoomActionAnd48DpTargets() {
        val root = host.renderNextClass()
        assertTrue(root.hasOnClickListeners())
        WidgetTestHost.assertMinTouchTarget(root)

        val accentBar = root.findViewById<View>(NextClassR.id.view_accent_bar)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, accentBar.importantForAccessibility)
        val teacherTag = root.findViewById<View>(NextClassR.id.tv_teacher_tag)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, teacherTag.importantForAccessibility)

        val roomBar = root.findViewById<View>(NextClassR.id.layout_room_bar)
        assertTrue(roomBar.hasOnClickListeners())
        WidgetTestHost.assertMinTouchTarget(roomBar)
        assertFalse(
            "子文本不应再挂重复点击监听器，点击统一由 >=48dp 容器承载",
            root.findViewById<View>(NextClassR.id.tv_room_and_teacher).hasOnClickListeners()
        )

        assertContainsChineseDescription(root, "下一节课小组件", "大学物理B")
        assertContainsChineseDescription(root.findViewById(NextClassR.id.tv_status_badge), "正在上课")
        // Android Chronometer 原生重写 getContentDescription() 返回本地化实时剩余时长（如 "35分钟0秒钟"）
        assertContainsChineseDescription(root.findViewById(NextClassR.id.chronometer_countdown), "35分钟")
        assertContainsChineseDescription(roomBar, "上课地点", "3号教学楼 3101", "校园地图")
        assertFalse("无障碍文案不应包含装饰箭头符号", roomBar.contentDescription.toString().contains("›"))

        // 144dp 紧凑高度下 roomBar 仍满足 >= 48dp
        val compact144 = host.renderNextClass(widthDp = 174, heightDp = 144)
        WidgetTestHost.assertMinTouchTarget(compact144)
        WidgetTestHost.assertMinTouchTarget(compact144.findViewById(NextClassR.id.layout_room_bar))
    }

    @Test
    fun timelineWidget_hasContentDescriptionsAnd48DpTarget() {
        val root = host.renderTimeline()
        assertTrue(root.hasOnClickListeners())
        WidgetTestHost.assertMinTouchTarget(root)

        assertContainsChineseDescription(root, "今日时间轴小组件", "共 3 节课")
        assertContainsChineseDescription(root.findViewById(TimelineR.id.tv_tl_now_indicator), "共 3 节课")
        assertContainsChineseDescription(root.findViewById(TimelineR.id.layout_tl_slot_1), "当前焦点课程", "高等数学A")
        assertContainsChineseDescription(root.findViewById(TimelineR.id.layout_tl_slot_2), "大学物理B")
        assertContainsChineseDescription(root.findViewById(TimelineR.id.layout_tl_slot_4), "空闲时段")
        assertContainsChineseDescription(root.findViewById(TimelineR.id.tv_tl_footer), "高等数学A")

        // 空课日清理装饰箭头符号
        val freeRoot = host.renderTimeline(now = fixture.beforeClasses.plusDays(2))
        val slot3Desc = freeRoot.findViewById<View>(TimelineR.id.layout_tl_slot_3).contentDescription.toString()
        assertFalse("时间轴无障碍文案不应包含装饰箭头符号", slot3Desc.contains("›"))
    }

    @Test
    fun weekWidget_stripsBulletSymbolFromA11yAndHas48DpTarget() {
        val rules = fixture.chainRules()
        val data = fixture.data(
            rules = listOf(
                rules[0],
                rules[1].copy(weekday = DayOfWeek.WEDNESDAY),
                rules[2].copy(weekday = DayOfWeek.SATURDAY)
            )
        )
        val root = host.renderWeek(data = data)
        assertTrue(root.hasOnClickListeners())
        WidgetTestHost.assertMinTouchTarget(root)

        assertContainsChineseDescription(root, "本周课表小组件", "第 1 教学周")
        assertContainsChineseDescription(root.findViewById(WeekR.id.tv_wk_sub), "今天是 周一")

        val todayLabel = root.findViewById<View>(WeekR.id.tv_wk_label_1)
        val todayLabelDesc = todayLabel.contentDescription?.toString().orEmpty()
        assertTrue("今日行星期标签应朗读为今日周一", todayLabelDesc.contains("今日") && todayLabelDesc.contains("周一"))
        assertFalse("无障碍标签不应包含视觉实心圆点符号", todayLabelDesc.contains("●"))

        assertContainsChineseDescription(root.findViewById(WeekR.id.layout_wk_row_1), "今日 周一", "高等数学A")
        assertContainsChineseDescription(root.findViewById(WeekR.id.layout_wk_row_2), "周二", "无课")
        assertContainsChineseDescription(root.findViewById(WeekR.id.tv_wk_badge_1), "课程数", "1节")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w480dp-h800dp-night-mdpi")
    fun allFiveWidgetsDarkMode_accentTextMeetsWcagAaContrast() {
        val todayRoot = host.renderToday()
        WidgetTestHost.assertContrastAtLeast(
            "Today 深色倒计时",
            todayRoot.findViewById<TextView>(TodayR.id.chronometer_today).currentTextColor,
            ContextCompat.getColor(context, TodayR.color.today_widget_badge_bg)
        )
        WidgetTestHost.assertContrastAtLeast(
            "Today 深色教室",
            todayRoot.findViewById<TextView>(TodayR.id.tv_focus_meta).currentTextColor,
            ContextCompat.getColor(context, TodayR.color.today_widget_highlight_bg)
        )

        val parcelRoot = host.renderParcel()
        WidgetTestHost.assertContrastAtLeast(
            "Parcel 深色取件码",
            parcelRoot.findViewById<TextView>(TodayR.id.tv_parcel_code_main).currentTextColor,
            ContextCompat.getColor(context, TodayR.color.today_widget_highlight_bg)
        )

        val nextClassRoot = host.renderNextClass()
        WidgetTestHost.assertContrastAtLeast(
            "NextClass 深色教室",
            nextClassRoot.findViewById<TextView>(NextClassR.id.tv_room_and_teacher).currentTextColor,
            ContextCompat.getColor(context, NextClassR.color.widget_pill_bg)
        )

        val timelineRoot = host.renderTimeline()
        WidgetTestHost.assertContrastAtLeast(
            "Timeline 深色焦点课名",
            timelineRoot.findViewById<TextView>(TimelineR.id.tv_tl_slot_1).currentTextColor,
            ContextCompat.getColor(context, TimelineR.color.tl_widget_active_bg)
        )

        val weekRoot = host.renderWeek()
        WidgetTestHost.assertContrastAtLeast(
            "Week 深色今日摘要",
            weekRoot.findViewById<TextView>(WeekR.id.tv_wk_day_1).currentTextColor,
            ContextCompat.getColor(context, WeekR.color.wk_widget_today_bg)
        )
    }

    private fun assertContainsChineseDescription(view: View, vararg expectedSubstrings: String) {
        val desc = view.contentDescription?.toString().orEmpty()
        assertTrue("视图应包含非空无障碍描述", desc.isNotBlank())
        for (expected in expectedSubstrings) {
            assertTrue("无障碍描述 \"$desc\" 应包含 \"$expected\"", desc.contains(expected))
        }
    }
}
