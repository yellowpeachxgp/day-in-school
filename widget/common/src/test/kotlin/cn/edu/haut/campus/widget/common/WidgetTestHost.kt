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
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.DirectScheduleData
import cn.edu.haut.campus.core.model.WidgetType
import cn.edu.haut.campus.widget.nextclass.NextClassAppWidgetProvider
import cn.edu.haut.campus.widget.timeline.TimelineAppWidgetProvider
import cn.edu.haut.campus.widget.today.ParcelAppWidgetProvider
import cn.edu.haut.campus.widget.today.TodayAppWidgetProvider
import cn.edu.haut.campus.widget.week.WeekAppWidgetProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.time.ZonedDateTime

internal data class ParcelSeed(
    val trackingNumber: String,
    val carrierName: String,
    val pickupCode: String?,
    val stationName: String?,
    val itemTitle: String?
)

/**
 * 桌面小组件统一渲染宿主（供无障碍单测与浅/深/200% Roborazzi 截图复用）。
 * 全程走真实 Provider、AccountSessionCoordinator 与 RemoteViews 布局膨胀链路。
 */
internal class WidgetTestHost {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val fixture = WidgetScheduleFixture
    private var activity: ActivityController<Activity>? = null

    fun close() {
        activity?.pause()?.stop()?.destroy()
        activity = null
        RuntimeEnvironment.setFontScale(1.0f)
    }

    fun applyFontScale(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        assertEquals(fontScale, context.resources.configuration.fontScale, 0.01f)
    }

    fun renderToday(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses,
        widthDp: Int = 360,
        heightDp: Int = 168
    ): View = render(
        type = WidgetType.TODAY_4X2,
        provider = TodayAppWidgetProvider::class.java,
        widthDp = widthDp,
        heightDp = heightDp,
        data = data,
        now = now
    ) { manager, id, options ->
        TodayAppWidgetProvider.updateWidget(context, manager, id, options)
    }

    fun renderParcel(
        parcels: List<ParcelSeed> = defaultPendingParcels(),
        widthDp: Int = 360,
        heightDp: Int = 168
    ): View = render(
        type = WidgetType.PARCEL_4X2,
        provider = ParcelAppWidgetProvider::class.java,
        widthDp = widthDp,
        heightDp = heightDp,
        data = fixture.data(),
        now = fixture.beforeClasses,
        beforeUpdate = { session ->
            val repo = session.repository.parcelHubRepository
            val existing = repo.parcelItemsFlow.first()
            for (item in existing) {
                repo.deleteParcelById(item.id)
            }
            // SQL 按 updatedAtEpochMillis DESC 排序：逆序写入并间隔 5ms 确保顺序 100% 确定。
            for (seed in parcels.asReversed()) {
                repo.upsertParcelItemFromInput(
                    trackingNumberRaw = seed.trackingNumber,
                    carrierName = seed.carrierName,
                    pickupCodeInput = seed.pickupCode,
                    stationNameInput = seed.stationName,
                    itemTitleInput = seed.itemTitle
                ).getOrThrow()
                Thread.sleep(5)
            }
        }
    ) { manager, id, options ->
        ParcelAppWidgetProvider.updateWidget(context, manager, id, options)
    }

    fun renderNextClass(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses.withHour(10).withMinute(20),
        widthDp: Int = 210,
        heightDp: Int = 176,
        privacyMode: Boolean = false
    ): View = render(
        type = WidgetType.NEXT_CLASS_2X2,
        provider = NextClassAppWidgetProvider::class.java,
        widthDp = widthDp,
        heightDp = heightDp,
        data = data,
        now = now,
        privacyMode = privacyMode
    ) { manager, id, options ->
        NextClassAppWidgetProvider.updateSingleWidget(context, manager, id, options)
    }

    fun renderTimeline(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses,
        widthDp: Int = 360,
        heightDp: Int = 288
    ): View = render(
        type = WidgetType.TIMELINE_4X4,
        provider = TimelineAppWidgetProvider::class.java,
        widthDp = widthDp,
        heightDp = heightDp,
        data = data,
        now = now
    ) { manager, id, _ ->
        TimelineAppWidgetProvider.updateWidget(context, manager, id)
    }

    fun renderWeek(
        data: DirectScheduleData = fixture.data(),
        now: ZonedDateTime = fixture.beforeClasses,
        widthDp: Int = 360,
        heightDp: Int = 288
    ): View = render(
        type = WidgetType.WEEK_4X4,
        provider = WeekAppWidgetProvider::class.java,
        widthDp = widthDp,
        heightDp = heightDp,
        data = data,
        now = now
    ) { manager, id, _ ->
        WeekAppWidgetProvider.updateWidget(context, manager, id)
    }

    fun renderAccountSwitching(
        widthDp: Int = 260,
        heightDp: Int = 148
    ): View = runBlocking {
        activity?.pause()?.stop()?.destroy()
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        activity = controller
        val widgetContainer = FrameLayout(controller.get())
        controller.get().setContentView(widgetContainer)

        val widgetId = fixture.config.appWidgetId
        val manager = AppWidgetManager.getInstance(context)
        val host = shadowOf(manager)
        host.addBoundWidget(widgetId, AppWidgetProviderInfo().apply {
            provider = ComponentName(context, TodayAppWidgetProvider::class.java)
        })
        val widgetView = AppWidgetHostView(context)
        Shadow.directlyOn<Void, AppWidgetHostView>(
            widgetView, AppWidgetHostView::class.java, "setAppWidget",
            ClassParameter.from(Int::class.javaPrimitiveType!!, widgetId),
            ClassParameter.from(AppWidgetProviderInfo::class.java, null)
        )
        val density = context.resources.displayMetrics.density
        val width = (widthDp * density).toInt()
        val height = (heightDp * density).toInt()
        val outerWidth = width + widgetView.paddingLeft + widgetView.paddingRight
        val outerHeight = height + widgetView.paddingTop + widgetView.paddingBottom

        WidgetRefreshCoordinator.showSwitching(context, intArrayOf(widgetId))
        val root = requireNotNull(host.getViewFor(widgetId)) { "账号切换占位小组件未发布 RemoteViews" }
        widgetView.addView(root)
        widgetContainer.addView(widgetView, FrameLayout.LayoutParams(outerWidth, outerHeight))
        shadowOf(Looper.getMainLooper()).idle()
        widgetView.measure(
            View.MeasureSpec.makeMeasureSpec(outerWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(outerHeight, View.MeasureSpec.EXACTLY)
        )
        widgetView.layout(0, 0, outerWidth, outerHeight)
        root
    }

    private fun render(
        type: WidgetType,
        provider: Class<out AppWidgetProvider>,
        widthDp: Int,
        heightDp: Int,
        data: DirectScheduleData,
        now: ZonedDateTime,
        privacyMode: Boolean = false,
        beforeUpdate: suspend (cn.edu.haut.campus.core.database.ActiveSession) -> Unit = {},
        update: suspend (AppWidgetManager, Int, Bundle) -> Unit
    ): View = runBlocking {
        activity?.pause()?.stop()?.destroy()
        SystemClock.setCurrentTimeMillis(now.toInstant().toEpochMilli())
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        activity = controller
        val widgetContainer = FrameLayout(controller.get())
        controller.get().setContentView(widgetContainer)

        val session = AccountSessionCoordinator.getInstance(context).initialize()
        beforeUpdate(session)
        val config = fixture.config.copy(widgetType = type, privacyMode = privacyMode)
        val snapshotElapsedRealtime = SystemClock.elapsedRealtime()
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
        update(manager, config.appWidgetId, options)
        val root = requireNotNull(host.getViewFor(config.appWidgetId)) { "小组件未发布 RemoteViews" }

        widgetView.addView(root)
        widgetContainer.addView(widgetView, FrameLayout.LayoutParams(outerWidth, outerHeight))
        shadowOf(Looper.getMainLooper()).idle()
        widgetView.measure(
            View.MeasureSpec.makeMeasureSpec(outerWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(outerHeight, View.MeasureSpec.EXACTLY)
        )
        widgetView.layout(0, 0, outerWidth, outerHeight)
        root
    }

    companion object {
        fun defaultPendingParcels(): List<ParcelSeed> = listOf(
            ParcelSeed(
                trackingNumber = "SF2026090001",
                carrierName = "顺丰速运",
                pickupCode = "3-2-1048",
                stationName = "莲花街北苑菜鸟驿站",
                itemTitle = "专业课教材"
            ),
            ParcelSeed(
                trackingNumber = "ZT2026090002",
                carrierName = "中通快递",
                pickupCode = "5-1-2089",
                stationName = "莲花街北苑菜鸟驿站",
                itemTitle = "实验护目镜"
            ),
            ParcelSeed(
                trackingNumber = "YT2026090003",
                carrierName = "圆通速递",
                pickupCode = "7-4-3012",
                stationName = "钟楼南门快递柜",
                itemTitle = "运动水杯"
            )
        )

        fun assertMinTouchTarget(view: View, minDp: Int = 48) {
            val density = view.resources.displayMetrics.density
            val minPx = (minDp * density).toInt()
            val name = runCatching { view.resources.getResourceEntryName(view.id) }.getOrDefault(view.javaClass.simpleName)
            assertTrue(
                "$name 宽度应 >= ${minDp}dp (${minPx}px)，实际为 ${view.width}px",
                view.width >= minPx
            )
            assertTrue(
                "$name 高度应 >= ${minDp}dp (${minPx}px)，实际为 ${view.height}px",
                view.height >= minPx
            )
        }

        fun assertVisibleWithoutVerticalClipping(root: View, viewId: Int) {
            val label = root.findViewById<TextView>(viewId)
            val name = root.resources.getResourceEntryName(viewId)
            assertEquals("$name 应处于可见状态", View.VISIBLE, label.visibility)
            assertTrue("$name 应有非零宽高", label.width > 0 && label.height > 0)
            val visible = Rect()
            assertTrue("$name 应在宿主可视区域内", label.getLocalVisibleRect(visible))
            assertEquals("$name 不应被垂直裁切", label.height, visible.height())
            val layout = requireNotNull(label.layout) { "$name 缺少文本排版 Layout" }
            val contentHeight = label.height - label.compoundPaddingTop - label.compoundPaddingBottom
            assertTrue(
                "$name 排版高度 ${layout.height}px 不应超出内容可用高度 ${contentHeight}px",
                layout.height <= contentHeight
            )
        }

        fun assertContrastAtLeast(label: String, foregroundArgb: Int, backgroundArgb: Int, minRatio: Double = 4.5) {
            val ratio = ColorUtils.calculateContrast(foregroundArgb, backgroundArgb)
            assertTrue(
                "$label 对比度应 >= $minRatio，实际为 ${"%.2f".format(ratio)} " +
                    "(fg=#${Integer.toHexString(foregroundArgb)}, bg=#${Integer.toHexString(backgroundArgb)})",
                ratio >= minRatio
            )
        }
    }
}
