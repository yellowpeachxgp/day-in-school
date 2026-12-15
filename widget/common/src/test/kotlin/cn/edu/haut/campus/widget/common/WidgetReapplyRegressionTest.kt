package cn.edu.haut.campus.widget.common

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.util.SizeF
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.widget.nextclass.NextClassAppWidgetProvider
import cn.edu.haut.campus.widget.nextclass.R as NextClassR
import cn.edu.haut.campus.widget.timeline.TimelineAppWidgetProvider
import cn.edu.haut.campus.widget.timeline.R as TimelineR
import cn.edu.haut.campus.widget.today.ParcelAppWidgetProvider
import cn.edu.haut.campus.widget.today.R as TodayR
import cn.edu.haut.campus.widget.today.TodayAppWidgetProvider
import cn.edu.haut.campus.widget.week.R as WeekR
import cn.edu.haut.campus.widget.week.WeekAppWidgetProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.util.ReflectionHelpers
import java.time.DayOfWeek
import kotlin.math.roundToInt

/**
 * N-13b PR #245 P1-1 回归单测：验证 Android 桌面复用同一 layoutId 宿主视图执行 RemoteViews.reapply() 时，
 * 全部 6 处小组件从 200% 大字号回切 100%（以及 NextClass 紧凑态 144dp 缩窄至 110dp）后，
 * 所有动态覆盖属性（可见性、maxLines、字号、列宽、最小高度、边距/内边距）均精确恢复至 XML 默认值。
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
class WidgetReapplyRegressionTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val fixture = WidgetScheduleFixture
    private val host = WidgetTestHost()

    @After
    fun tearDown() {
        host.close()
    }

    @Test
    fun nextClassStandard_reapplyFromFont200To100_restoresAllAttributes() {
        host.applyFontScale(2.0f)
        val root = host.renderNextClass(widthDp = 210, heightDp = 176)

        // 先确认 200% 大字号态覆盖已生效
        assertPaddingDp(root, 10, 4, 10, 0)
        assertPaddingDp(root.findViewById(NextClassR.id.layout_course_well), 8, 2, 8, 2)
        assertTopMarginDp(root.findViewById(NextClassR.id.layout_course_well), 2f)
        assertTopMarginDp(root.findViewById(NextClassR.id.tv_time_range), 1f)
        assertEquals(1, root.findViewById<TextView>(NextClassR.id.tv_course_name).maxLines)
        assertEquals(View.GONE, root.findViewById<View>(NextClassR.id.tv_week_tag).visibility)
        assertEquals(View.GONE, root.findViewById<View>(NextClassR.id.tv_teacher_tag).visibility)
        assertTextSizeSp(
            root.findViewById(NextClassR.id.tv_status_badge),
            WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 17f)
        )
        assertTextSizeSp(
            root.findViewById(NextClassR.id.tv_course_name),
            WidgetDisplayStyle.cappedLargeFontSp(context, 15f, 23f)
        )

        // 回切 100% 并在同一宿主视图执行 RemoteViews.reapply
        host.applyFontScale(1.0f)
        reapplyWidget(root) { manager, id, options ->
            NextClassAppWidgetProvider.updateSingleWidget(context, manager, id, options)
        }

        assertPaddingDp(root, 13, 13, 13, 4)
        assertPaddingDp(root.findViewById(NextClassR.id.layout_course_well), 11, 8, 11, 8)
        assertTopMarginDp(root.findViewById(NextClassR.id.layout_course_well), 8f)
        assertTopMarginDp(root.findViewById(NextClassR.id.tv_time_range), 3.5f)
        assertXmlTextSizeSp(root.findViewById(NextClassR.id.tv_status_badge), 11f)
        assertXmlTextSizeSp(root.findViewById(NextClassR.id.chronometer_countdown), 11f)
        assertXmlTextSizeSp(root.findViewById(NextClassR.id.tv_course_name), 15f)
        assertXmlTextSizeSp(root.findViewById(NextClassR.id.tv_time_range), 11.5f)
        assertXmlTextSizeSp(root.findViewById(NextClassR.id.tv_room_and_teacher), 12f)
        assertEquals(2, root.findViewById<TextView>(NextClassR.id.tv_course_name).maxLines)
        assertEquals(View.VISIBLE, root.findViewById<View>(NextClassR.id.tv_week_tag).visibility)
        assertEquals(View.VISIBLE, root.findViewById<View>(NextClassR.id.tv_teacher_tag).visibility)
    }

    @Test
    fun nextClassCompact_reapplyFrom144DpAndFont200To110DpAndFont100_restoresPillPaddingAndDefaults() {
        host.applyFontScale(2.0f)
        val root = host.renderNextClass(widthDp = 190, heightDp = 144)

        val roomBar = root.findViewById<View>(NextClassR.id.layout_room_bar)
        val roomPill = root.findViewById<View>(NextClassR.id.layout_room_pill)
        val courseName = root.findViewById<TextView>(NextClassR.id.tv_course_name)
        val weekTag = root.findViewById<View>(NextClassR.id.tv_week_tag)
        val teacherTag = root.findViewById<View>(NextClassR.id.tv_teacher_tag)

        assertEquals(dpToPx(48f), roomBar.minimumHeight)
        assertPaddingDp(roomPill, 7, 6, 7, 6)
        assertEquals(1, courseName.maxLines)
        assertEquals(View.GONE, weekTag.visibility)
        assertEquals(View.GONE, teacherTag.visibility)

        // 第一步：在 190x144 紧凑布局下从 200% 回切 100%，校验标签可见性与 maxLines 恢复
        host.applyFontScale(1.0f)
        reapplyWidget(root) { manager, id, options ->
            NextClassAppWidgetProvider.updateSingleWidget(context, manager, id, options)
        }
        assertEquals(dpToPx(48f), roomBar.minimumHeight)
        assertPaddingDp(roomPill, 7, 6, 7, 6)
        assertEquals(2, courseName.maxLines)
        assertEquals(View.VISIBLE, weekTag.visibility)
        assertEquals(View.VISIBLE, teacherTag.visibility)

        // 第二步：在同一紧凑宿主视图从 190x144 缩窄至 110x110，校验 room_bar minHeight 与 room_pill padding 恢复
        reapplyWidget(root, resizeWidthDp = 110, resizeHeightDp = 110) { manager, id, options ->
            NextClassAppWidgetProvider.updateSingleWidget(context, manager, id, options)
        }
        assertEquals(dpToPx(24f), roomBar.minimumHeight)
        assertPaddingDp(roomPill, 5, 2, 5, 2)
        assertEquals(2, courseName.maxLines)
        assertEquals(View.GONE, weekTag.visibility)
        assertEquals(View.GONE, teacherTag.visibility)
    }

    @Test
    fun todayWidget_reapplyFromFont200To100_restoresPaddingMarginsVisibilityAndTextSizes() {
        host.applyFontScale(2.0f)
        val root = host.renderToday(widthDp = 360, heightDp = 168)

        assertEquals(View.GONE, root.findViewById<View>(TodayR.id.layout_subsequent).visibility)
        assertPaddingDp(root, 10, 4, 10, 4)
        assertPaddingDp(root.findViewById(TodayR.id.layout_focus_card), 10, 2, 10, 1)
        assertPaddingDp(root.findViewById(TodayR.id.layout_sub_slot_1), 8, 2, 8, 2)
        assertPaddingDp(root.findViewById(TodayR.id.layout_sub_slot_2), 8, 2, 8, 2)
        assertPaddingPx(root.findViewById(TodayR.id.tv_focus_meta), 0, 0, 0, 0)
        assertEquals(1, root.findViewById<TextView>(TodayR.id.tv_focus_title).maxLines)
        assertTopMarginDp(root.findViewById(TodayR.id.tv_focus_title), 1f)
        assertTopMarginDp(root.findViewById(TodayR.id.layout_today_body), 2f)
        assertTextSizeSp(
            root.findViewById(TodayR.id.tv_today_header),
            WidgetDisplayStyle.cappedLargeFontSp(context, 12.5f, 20f)
        )
        assertTextSizeSp(
            root.findViewById(TodayR.id.tv_focus_title),
            WidgetDisplayStyle.cappedLargeFontSp(context, 14.5f, 23f)
        )

        host.applyFontScale(1.0f)
        reapplyWidget(root) { manager, id, options ->
            TodayAppWidgetProvider.updateWidget(context, manager, id, options)
        }

        assertEquals(View.VISIBLE, root.findViewById<View>(TodayR.id.layout_subsequent).visibility)
        assertPaddingDp(root, 13, 13, 13, 13)
        assertPaddingDp(root.findViewById(TodayR.id.layout_focus_card), 11, 13, 11, 0)
        assertPaddingDp(root.findViewById(TodayR.id.layout_sub_slot_1), 10, 5, 10, 5)
        assertPaddingDp(root.findViewById(TodayR.id.layout_sub_slot_2), 10, 5, 10, 5)
        assertPaddingPx(root.findViewById(TodayR.id.tv_focus_meta), 0, dpToPx(3.5f), 0, 0)
        assertEquals(2, root.findViewById<TextView>(TodayR.id.tv_focus_title).maxLines)
        assertTopMarginPx(
            root.findViewById(TodayR.id.tv_focus_title),
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4.5f, context.resources.displayMetrics).toInt()
        )
        assertTopMarginDp(root.findViewById(TodayR.id.layout_today_body), 8f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_today_header), 12.5f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.chronometer_today), 11f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_focus_status), 10f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_focus_time), 10.5f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_focus_title), 14.5f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_focus_meta), 11.5f)
    }

    @Test
    fun todayWidgetCompact_reapplyFromFont200To100_restoresFocusMetaPaddingAndTextSizes() {
        host.applyFontScale(2.0f)
        val root = host.renderToday(widthDp = 320, heightDp = 144)
        assertPaddingPx(root.findViewById(TodayR.id.tv_focus_meta), 0, 0, 0, 0)

        host.applyFontScale(1.0f)
        reapplyWidget(root) { manager, id, options ->
            TodayAppWidgetProvider.updateWidget(context, manager, id, options)
        }

        assertPaddingDp(root, 8, 4, 8, 4)
        assertPaddingDp(root.findViewById(TodayR.id.layout_focus_card), 8, 8, 8, 0)
        assertPaddingPx(root.findViewById(TodayR.id.tv_focus_meta), 0, dpToPx(3.5f), 0, 0)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_today_header), 12.5f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.chronometer_today), 11f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_focus_status), 10f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_focus_time), 10.5f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_focus_title), 14.5f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_focus_meta), 11.5f)
    }

    @Test
    fun parcelWidget_readFailureClearsOldCodesAndIsDistinctFromEmptyAndRecovery() {
        val root = host.renderParcel()
        val code = root.findViewById<TextView>(TodayR.id.tv_parcel_code_main)
        val previousCode = code.text.toString()
        reapplyWidget(root) { manager, id, options ->
            ParcelAppWidgetProvider.updateWidget(context, manager, id, options) { error("合成读取异常") }
        }
        assertParcelReadFailure(root)

        reapplyWidget(root) { manager, id, options ->
            ParcelAppWidgetProvider.updateWidget(context, manager, id, options) { emptyList() }
        }
        assertEquals("暂无待取件", code.text.toString())
        reapplyWidget(root) { manager, id, options ->
            ParcelAppWidgetProvider.updateWidget(context, manager, id, options)
        }
        assertEquals(previousCode, code.text.toString())
        assertEquals(View.VISIBLE, root.findViewById<View>(TodayR.id.layout_parcel_secondary).visibility)
    }

    @Test
    fun parcelWidget_profileSessionAloneDoesNotAuthorizePublication() {
        val root = host.renderParcel()
        val snapshot = org.robolectric.shadow.api.Shadow.extract<FixedWidgetScheduleShadow>(ScheduleSnapshotUseCase).snapshot
        val code = root.findViewById<TextView>(TodayR.id.tv_parcel_code_main)
        val original = code.text.toString()
        val stale = RemoteViews(context.packageName, TodayR.layout.widget_parcel_pickup_4x2).apply {
            setTextViewText(TodayR.id.tv_parcel_code_main, "过期内容")
        }
        val published = runBlocking {
            WidgetRefreshCoordinator.publishIfCurrent(context, snapshot.config.appWidgetId, snapshot, stale)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(published)
        assertEquals(original, code.text.toString())
    }

    @Test
    fun parcelWidget_lateCodesCannotPublishAfterCloudGenerationChangesInSameSession() {
        val root = host.renderParcel()
        val session = requireNotNull(AccountSessionCoordinator.getInstance(context).currentSnapshot())
        val services = session.repository.campusServicesRepository
        val identity = session.repository.cloudIdentityRepository
        reapplyWidget(root) { manager, id, options ->
            val original = services.getNetworkProxyConfigSnapshot()
            val before = identity.captureCloudLoginScope()
            ParcelAppWidgetProvider.updateWidget(context, manager, id, options) { parcels ->
                val old = parcels.parcelItemsFlow.first()
                assertTrue(old.isNotEmpty())
                // 只更改夹具的本地配置并恢复，不联网。档案、会话、最终地址都相同，只有云世代变化。
                try {
                    services.updateNetworkProxyConfig(original.copy(customCloudApiBaseUrl = "https://widget.invalid"))
                } finally {
                    services.updateNetworkProxyConfig(original)
                }
                old
            }
            val after = identity.captureCloudLoginScope()
            assertEquals(before.profileGeneration, after.profileGeneration)
            assertTrue(after.cloudGeneration > before.cloudGeneration)
        }
        assertParcelReadFailure(root)
    }

    @Test
    fun parcelWidget_pendingIdentityBeforeOrDuringReadCannotPublishEmptyAndRetryRecovers() {
        val root = host.renderParcel()
        val session = requireNotNull(AccountSessionCoordinator.getInstance(context).currentSnapshot())
        val identity = session.repository.cloudIdentityRepository
        // 仅在宿主夹具中还原身份事务中断的持久标记，走正式投影和发布锁。
        val prefs = ReflectionHelpers.getField<DataStore<Preferences>>(session.repository, "preferences")
        val pending = longPreferencesKey("cloud_identity_commit_pending_v1")
        val generation = runBlocking { identity.captureCloudLoginScope().cloudGeneration }
        try {
            reapplyWidget(root) { manager, id, options ->
                ParcelAppWidgetProvider.updateWidget(context, manager, id, options) { parcels ->
                    prefs.edit { it[pending] = generation }
                    parcels.parcelItemsFlow.first().also { assertTrue(it.isEmpty()) }
                }
            }
            assertParcelReadFailure(root)
            reapplyWidget(root) { manager, id, options ->
                ParcelAppWidgetProvider.updateWidget(context, manager, id, options) {
                    throw AssertionError("待提交的云身份不得开始读取包裹")
                }
            }
            assertParcelReadFailure(root)
        } finally {
            runBlocking { prefs.edit { it.remove(pending) } }
        }
        reapplyWidget(root) { manager, id, options ->
            ParcelAppWidgetProvider.updateWidget(context, manager, id, options) { emptyList() }
        }
        assertEquals("暂无待取件", root.findViewById<TextView>(TodayR.id.tv_parcel_code_main).text.toString())
    }

    private fun assertParcelReadFailure(root: View) {
        val code = root.findViewById<TextView>(TodayR.id.tv_parcel_code_main)
        assertEquals("读取失败", code.text.toString())
        assertEquals("读取失败", code.contentDescription.toString())
        assertEquals("待重试", root.findViewById<TextView>(TodayR.id.tv_parcel_count_badge).text.toString())
        assertEquals("快递读取失败，点击重试", root.contentDescription.toString())
        assertEquals(View.GONE, root.findViewById<View>(TodayR.id.layout_parcel_secondary).visibility)
        assertEquals("", root.findViewById<TextView>(TodayR.id.tv_parcel_sub_1_code).text.toString())
        assertEquals("", root.findViewById<TextView>(TodayR.id.tv_parcel_sub_2_code).text.toString())
        assertEquals("", root.findViewById<TextView>(TodayR.id.tv_parcel_sub_1_desc).text.toString())
        assertEquals("", root.findViewById<TextView>(TodayR.id.tv_parcel_sub_2_desc).text.toString())
        assertEquals("", root.findViewById<View>(TodayR.id.layout_parcel_sub_1).contentDescription.toString())
        assertEquals("", root.findViewById<View>(TodayR.id.layout_parcel_sub_2).contentDescription.toString())
    }

    @Test
    fun parcelWidget_rejectsDifferentProfileOrGenerationBeforeReadingParcels() {
        host.renderParcel()
        val shadow = org.robolectric.shadow.api.Shadow.extract<FixedWidgetScheduleShadow>(ScheduleSnapshotUseCase)
        val original = shadow.snapshot
        val manager = AppWidgetManager.getInstance(context)
        val id = original.config.appWidgetId
        try {
            for (stale in listOf(original.copy(profileId = "切换前档案"), original.copy(generation = original.generation + 1))) {
                shadow.snapshot = stale
                runBlocking {
                    ParcelAppWidgetProvider.updateWidget(context, manager, id, manager.getAppWidgetOptions(id)) {
                        throw AssertionError("档案或世代不符时不得读取快递")
                    }
                }
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(R.id.widget_switching_root, requireNotNull(shadowOf(manager).getViewFor(id)).id)
            }
        } finally {
            shadow.snapshot = original
        }
    }

    @Test
    fun parcelWidget_reapplyFromFont200To100_restoresPaddingMarginsVisibilityAndTextSizes() {
        host.applyFontScale(2.0f)
        val root = host.renderParcel(widthDp = 360, heightDp = 168)

        assertEquals(View.GONE, root.findViewById<View>(TodayR.id.layout_parcel_secondary).visibility)
        assertPaddingDp(root, 10, 4, 10, 4)
        assertPaddingDp(root.findViewById(TodayR.id.layout_parcel_primary), 10, 2, 10, 2)
        assertTopMarginDp(root.findViewById(TodayR.id.layout_parcel_body), 2f)
        assertTopMarginDp(root.findViewById(TodayR.id.tv_parcel_code_main), 1f)
        assertTopMarginDp(root.findViewById(TodayR.id.tv_parcel_meta_main), 1f)
        assertTextSizeSp(
            root.findViewById(TodayR.id.tv_parcel_code_main),
            WidgetDisplayStyle.cappedLargeFontSp(context, 19f, 30f)
        )

        host.applyFontScale(1.0f)
        reapplyWidget(root) { manager, id, options ->
            ParcelAppWidgetProvider.updateWidget(context, manager, id, options)
        }

        assertEquals(View.VISIBLE, root.findViewById<View>(TodayR.id.layout_parcel_secondary).visibility)
        assertPaddingDp(root, 13, 13, 13, 13)
        assertPaddingDp(root.findViewById(TodayR.id.layout_parcel_primary), 11, 9, 11, 9)
        assertTopMarginDp(root.findViewById(TodayR.id.layout_parcel_body), 8f)
        assertTopMarginDp(root.findViewById(TodayR.id.tv_parcel_code_main), 3f)
        assertTopMarginDp(root.findViewById(TodayR.id.tv_parcel_meta_main), 3f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_parcel_header), 12.5f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_parcel_count_badge), 11f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_parcel_station), 10.5f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_parcel_code_main), 19f)
        assertXmlTextSizeSp(root.findViewById(TodayR.id.tv_parcel_meta_main), 11f)
    }

    @Test
    fun timelineWidget_reapplyFromFont200To100_restoresPaddingMarginsWidthsAndTextSizes() {
        host.applyFontScale(2.0f)
        val root = host.renderTimeline(widthDp = 360, heightDp = 288)

        val slots = listOf(
            Triple(TimelineR.id.layout_tl_slot_1, TimelineR.id.tv_tl_time_1, TimelineR.id.tv_tl_slot_1 to TimelineR.id.tv_tl_room_1),
            Triple(TimelineR.id.layout_tl_slot_2, TimelineR.id.tv_tl_time_2, TimelineR.id.tv_tl_slot_2 to TimelineR.id.tv_tl_room_2),
            Triple(TimelineR.id.layout_tl_slot_3, TimelineR.id.tv_tl_time_3, TimelineR.id.tv_tl_slot_3 to TimelineR.id.tv_tl_room_3),
            Triple(TimelineR.id.layout_tl_slot_4, TimelineR.id.tv_tl_time_4, TimelineR.id.tv_tl_slot_4 to TimelineR.id.tv_tl_room_4)
        )

        assertPaddingDp(root, 10, 8, 10, 8)
        assertTopMarginDp(root.findViewById(TimelineR.id.layout_tl_slots), 5f)
        assertTopMarginDp(root.findViewById(TimelineR.id.tv_tl_footer), 5f)
        for ((containerId, timeId, _) in slots) {
            assertPaddingDp(root.findViewById(containerId), 8, 0, 8, 0)
            assertEquals(dpToPx(102f), root.findViewById<View>(timeId).layoutParams.width)
        }

        host.applyFontScale(1.0f)
        reapplyWidget(root) { manager, id, _ ->
            TimelineAppWidgetProvider.updateWidget(context, manager, id)
        }

        assertPaddingDp(root, 13, 13, 13, 13)
        assertTopMarginDp(root.findViewById(TimelineR.id.layout_tl_slots), 8f)
        assertTopMarginDp(root.findViewById(TimelineR.id.tv_tl_footer), 6.5f)
        assertXmlTextSizeSp(root.findViewById(TimelineR.id.tv_tl_title), 13f)
        assertXmlTextSizeSp(root.findViewById(TimelineR.id.tv_tl_now_indicator), 10.5f)
        assertXmlTextSizeSp(root.findViewById(TimelineR.id.tv_tl_footer), 11f)
        for ((containerId, timeId, titleAndRoom) in slots) {
            assertPaddingDp(root.findViewById(containerId), 11, 0, 11, 0)
            assertEquals(dpToPx(76f), root.findViewById<View>(timeId).layoutParams.width)
            assertXmlTextSizeSp(root.findViewById(timeId), 11f)
            assertXmlTextSizeSp(root.findViewById(titleAndRoom.first), 13f)
            assertXmlTextSizeSp(root.findViewById(titleAndRoom.second), 11f)
        }
    }

    @Test
    fun weekWidget_reapplyFromFont200To100_restoresPaddingMarginsWidthsAndTextSizes() {
        val rules = fixture.chainRules()
        val dataWithWeekend = fixture.data(
            rules = listOf(
                rules[0],
                rules[1].copy(weekday = DayOfWeek.WEDNESDAY),
                rules[2].copy(weekday = DayOfWeek.SATURDAY)
            )
        )
        host.applyFontScale(2.0f)
        val root = host.renderWeek(data = dataWithWeekend, widthDp = 360, heightDp = 288)

        val rows = listOf(
            Triple(WeekR.id.layout_wk_row_1, WeekR.id.tv_wk_label_1, WeekR.id.tv_wk_day_1 to WeekR.id.tv_wk_badge_1),
            Triple(WeekR.id.layout_wk_row_2, WeekR.id.tv_wk_label_2, WeekR.id.tv_wk_day_2 to WeekR.id.tv_wk_badge_2),
            Triple(WeekR.id.layout_wk_row_3, WeekR.id.tv_wk_label_3, WeekR.id.tv_wk_day_3 to WeekR.id.tv_wk_badge_3),
            Triple(WeekR.id.layout_wk_row_4, WeekR.id.tv_wk_label_4, WeekR.id.tv_wk_day_4 to WeekR.id.tv_wk_badge_4),
            Triple(WeekR.id.layout_wk_row_5, WeekR.id.tv_wk_label_5, WeekR.id.tv_wk_day_5 to WeekR.id.tv_wk_badge_5),
            Triple(WeekR.id.layout_wk_row_6, WeekR.id.tv_wk_label_6, WeekR.id.tv_wk_day_6 to WeekR.id.tv_wk_badge_6),
            Triple(WeekR.id.layout_wk_row_7, WeekR.id.tv_wk_label_7, WeekR.id.tv_wk_day_7 to WeekR.id.tv_wk_badge_7)
        )

        assertPaddingDp(root, 10, 6, 10, 6)
        assertTopMarginDp(root.findViewById(WeekR.id.layout_wk_rows), 4f)
        for ((idx, row) in rows.withIndex()) {
            val (containerId, labelId, _) = row
            assertPaddingDp(root.findViewById(containerId), 8, 0, 8, 0)
            assertEquals(dpToPx(72f), root.findViewById<View>(labelId).layoutParams.width)
            if (idx > 0) {
                assertTopMarginDp(root.findViewById(containerId), 2f)
            }
        }

        host.applyFontScale(1.0f)
        reapplyWidget(root) { manager, id, _ ->
            WeekAppWidgetProvider.updateWidget(context, manager, id)
        }

        assertPaddingDp(root, 13, 13, 13, 13)
        assertTopMarginDp(root.findViewById(WeekR.id.layout_wk_rows), 8f)
        assertXmlTextSizeSp(root.findViewById(WeekR.id.tv_wk_header), 13f)
        assertXmlTextSizeSp(root.findViewById(WeekR.id.tv_wk_sub), 10.5f)
        for ((idx, row) in rows.withIndex()) {
            val (containerId, labelId, dayAndBadge) = row
            assertPaddingDp(root.findViewById(containerId), 10, 0, 10, 0)
            assertEquals(dpToPx(40f), root.findViewById<View>(labelId).layoutParams.width)
            assertXmlTextSizeSp(root.findViewById(labelId), 11f)
            assertXmlTextSizeSp(root.findViewById(dayAndBadge.first), 11f)
            assertXmlTextSizeSp(root.findViewById(dayAndBadge.second), 10f)
            if (idx > 0) {
                assertTopMarginDp(root.findViewById(containerId), 3.5f)
            }
        }
    }

    @Test
    fun accountSwitching_reapplyFromFont200To100_restoresPaddingAndTextSize() {
        host.applyFontScale(2.0f)
        val root = host.renderAccountSwitching(widthDp = 260, heightDp = 148)

        assertPaddingDp(root, 10, 10, 10, 10)
        assertTextSizeSp(
            root.findViewById(R.id.tv_widget_switching_message),
            WidgetDisplayStyle.cappedLargeFontSp(context, baseSp = 15f, maxRenderedDp = 21f)
        )

        host.applyFontScale(1.0f)
        reapplyWidget(root) { _, id, _ ->
            WidgetRefreshCoordinator.showSwitching(context, intArrayOf(id))
        }

        assertPaddingDp(root, 14, 14, 14, 14)
        assertXmlTextSizeSp(root.findViewById(R.id.tv_widget_switching_message), 15f)
    }

    @Test
    fun xmlTextSizePxAndDimensionPx_matchNativeXmlInflation() {
        host.applyFontScale(1.0f)
        val inflater = LayoutInflater.from(context)
        val parent = FrameLayout(context)

        val todayXml = inflater.inflate(TodayR.layout.widget_today_4x2, parent, false)
        assertEquals(
            todayXml.findViewById<TextView>(TodayR.id.tv_today_header).textSize,
            WidgetDisplayStyle.xmlTextSizePx(context, 12.5f),
            0.01f
        )
        assertEquals(
            todayXml.findViewById<TextView>(TodayR.id.tv_focus_title).textSize,
            WidgetDisplayStyle.xmlTextSizePx(context, 14.5f),
            0.01f
        )
        assertEquals(
            todayXml.findViewById<TextView>(TodayR.id.tv_focus_meta).textSize,
            WidgetDisplayStyle.xmlTextSizePx(context, 11.5f),
            0.01f
        )

        val nextClassXml = inflater.inflate(NextClassR.layout.widget_next_class_2x2, parent, false)
        val nextClassTimeRange = nextClassXml.findViewById<TextView>(NextClassR.id.tv_time_range)
        assertEquals(
            nextClassTimeRange.textSize,
            WidgetDisplayStyle.xmlTextSizePx(context, 11.5f),
            0.01f
        )
        assertEquals(
            (nextClassTimeRange.layoutParams as ViewGroup.MarginLayoutParams).topMargin,
            WidgetDisplayStyle.xmlDimensionPx(context, 3.5f).toInt()
        )

        val timelineXml = inflater.inflate(TimelineR.layout.widget_timeline_4x4, parent, false)
        val timelineFooter = timelineXml.findViewById<TextView>(TimelineR.id.tv_tl_footer)
        assertEquals(
            (timelineFooter.layoutParams as ViewGroup.MarginLayoutParams).topMargin,
            WidgetDisplayStyle.xmlDimensionPx(context, 6.5f).toInt()
        )

        val weekXml = inflater.inflate(WeekR.layout.widget_week_4x4, parent, false)
        val weekRow2 = weekXml.findViewById<View>(WeekR.id.layout_wk_row_2)
        assertEquals(
            (weekRow2.layoutParams as ViewGroup.MarginLayoutParams).topMargin,
            WidgetDisplayStyle.xmlDimensionPx(context, 3.5f).toInt()
        )
    }

    private fun reapplyWidget(
        root: View,
        resizeWidthDp: Int? = null,
        resizeHeightDp: Int? = null,
        update: suspend (AppWidgetManager, Int, Bundle) -> Unit
    ) {
        val widgetView = root.parent as AppWidgetHostView
        val id = fixture.config.appWidgetId
        val manager = AppWidgetManager.getInstance(context)
        val density = context.resources.displayMetrics.density
        if (resizeWidthDp != null && resizeHeightDp != null) {
            val outerWidth = resizeWidthDp + (widgetView.paddingLeft + widgetView.paddingRight) / density
            val outerHeight = resizeHeightDp + (widgetView.paddingTop + widgetView.paddingBottom) / density
            widgetView.updateAppWidgetSize(Bundle(), listOf(SizeF(outerWidth, outerHeight)))
        }
        val options = manager.getAppWidgetOptions(id)
        runBlocking {
            update(manager, id, options)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertSame("同一 layoutId 应通过 RemoteViews.reapply 复用宿主视图实例", root, shadowOf(manager).getViewFor(id))

        val width = if (resizeWidthDp != null) {
            (resizeWidthDp * density).toInt() + widgetView.paddingLeft + widgetView.paddingRight
        } else {
            widgetView.width
        }
        val height = if (resizeHeightDp != null) {
            (resizeHeightDp * density).toInt() + widgetView.paddingTop + widgetView.paddingBottom
        } else {
            widgetView.height
        }
        widgetView.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        widgetView.layout(0, 0, width, height)
    }

    private fun dpToPx(dp: Float): Int = (dp * context.resources.displayMetrics.density).roundToInt()

    private fun assertPaddingDp(view: View, leftDp: Int, topDp: Int, rightDp: Int, bottomDp: Int) {
        assertPaddingPx(
            view,
            dpToPx(leftDp.toFloat()),
            dpToPx(topDp.toFloat()),
            dpToPx(rightDp.toFloat()),
            dpToPx(bottomDp.toFloat())
        )
    }

    private fun assertPaddingPx(view: View, leftPx: Int, topPx: Int, rightPx: Int, bottomPx: Int) {
        assertEquals("paddingLeft 不匹配", leftPx, view.paddingLeft)
        assertEquals("paddingTop 不匹配", topPx, view.paddingTop)
        assertEquals("paddingRight 不匹配", rightPx, view.paddingRight)
        assertEquals("paddingBottom 不匹配", bottomPx, view.paddingBottom)
    }

    private fun assertTopMarginDp(view: View, marginDp: Float) {
        val expected = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            marginDp,
            context.resources.displayMetrics
        ).roundToInt()
        assertTopMarginPx(view, expected)
    }

    private fun assertTopMarginPx(view: View, expectedPx: Int) {
        val lp = view.layoutParams as ViewGroup.MarginLayoutParams
        assertEquals("topMargin 不匹配", expectedPx, lp.topMargin)
    }

    private fun assertTextSizeSp(view: TextView, expectedSp: Float) {
        val expectedPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            expectedSp,
            context.resources.displayMetrics
        )
        assertEquals("textSize(px) 不匹配", expectedPx, view.textSize, 0.01f)
    }

    private fun assertXmlTextSizeSp(view: TextView, expectedSp: Float) {
        val expectedPx = WidgetDisplayStyle.xmlTextSizePx(context, expectedSp)
        assertEquals("常规态 textSize(px) 应与 XML 默认像素一致", expectedPx, view.textSize, 0.01f)
    }
}
