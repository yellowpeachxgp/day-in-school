package cn.edu.haut.campus.widget.timeline

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.model.ClassStatus
import cn.edu.haut.campus.core.model.WidgetType
import cn.edu.haut.campus.widget.common.ScheduleSnapshotUseCase
import cn.edu.haut.campus.widget.common.WidgetDisplayStyle
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import cn.edu.haut.campus.widget.common.WidgetRoomFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

class TimelineAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for (id in appWidgetIds) {
                    updateWidget(context, appWidgetManager, id)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetRefreshCoordinator.ACTION_REFRESH_ALL_WIDGETS ||
            intent.action == Intent.ACTION_DATE_CHANGED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TimelineAppWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(context, manager, ids)
            }
        }
    }

    companion object {
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
        private val DATE_FMT = DateTimeFormatter.ofPattern("MM月dd日")

        private data class SlotViewGroup(
            val containerId: Int,
            val timeId: Int,
            val titleId: Int,
            val roomId: Int
        )

        suspend fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val snapshot = ScheduleSnapshotUseCase.loadForWidget(
                context = context,
                appWidgetId = appWidgetId,
                defaultType = WidgetType.TIMELINE_4X4
            ) ?: run { WidgetRefreshCoordinator.showSwitching(context, intArrayOf(appWidgetId)); return }
            val day = snapshot.daySnapshot
            val views = RemoteViews(context.packageName, R.layout.widget_timeline_4x4)

            val weekText = day.teachingWeek?.let { "第 $it 教学周" } ?: "非教学周"
            val titleText = "${day.date.format(DATE_FMT)} ${day.date.dayOfWeek.ChineseLabel} · $weekText"
            val indicatorText = "共 ${day.items.size} 节课"
            views.setTextViewText(R.id.tv_tl_title, titleText)
            views.setTextViewText(R.id.tv_tl_now_indicator, indicatorText)
            views.setContentDescription(
                R.id.tv_tl_now_indicator,
                context.getString(R.string.widget_timeline_a11y_indicator, indicatorText)
            )

            val slotGroups = listOf(
                SlotViewGroup(R.id.layout_tl_slot_1, R.id.tv_tl_time_1, R.id.tv_tl_slot_1, R.id.tv_tl_room_1),
                SlotViewGroup(R.id.layout_tl_slot_2, R.id.tv_tl_time_2, R.id.tv_tl_slot_2, R.id.tv_tl_room_2),
                SlotViewGroup(R.id.layout_tl_slot_3, R.id.tv_tl_time_3, R.id.tv_tl_slot_3, R.id.tv_tl_room_3),
                SlotViewGroup(R.id.layout_tl_slot_4, R.id.tv_tl_time_4, R.id.tv_tl_slot_4, R.id.tv_tl_room_4)
            )

            val largeFont = WidgetDisplayStyle.isLargeFont(context)
            val density = context.resources.displayMetrics.density
            if (largeFont) {
                val rootH = (10 * density).roundToInt()
                val rootV = (8 * density).roundToInt()
                val slotH = (8 * density).roundToInt()
                val timeSp = WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 16f)
                val titleSp = WidgetDisplayStyle.cappedLargeFontSp(context, 13f, 19f)
                val roomSp = WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 16f)
                views.setViewPadding(R.id.timeline_widget_root, rootH, rootV, rootH, rootV)
                views.setViewLayoutMargin(
                    R.id.layout_tl_slots, RemoteViews.MARGIN_TOP,
                    5f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setViewLayoutMargin(
                    R.id.tv_tl_footer, RemoteViews.MARGIN_TOP,
                    5f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setTextViewTextSize(
                    R.id.tv_tl_title, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 13f, 19f)
                )
                views.setTextViewTextSize(
                    R.id.tv_tl_now_indicator, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 10.5f, 16f)
                )
                views.setTextViewTextSize(
                    R.id.tv_tl_footer, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 16.5f)
                )
                for (grp in slotGroups) {
                    views.setViewPadding(grp.containerId, slotH, 0, slotH, 0)
                    views.setViewLayoutWidth(grp.timeId, 102f, TypedValue.COMPLEX_UNIT_DIP)
                    views.setTextViewTextSize(grp.timeId, TypedValue.COMPLEX_UNIT_SP, timeSp)
                    views.setTextViewTextSize(grp.titleId, TypedValue.COMPLEX_UNIT_SP, titleSp)
                    views.setTextViewTextSize(grp.roomId, TypedValue.COMPLEX_UNIT_SP, roomSp)
                }
            } else {
                val rootP = (13 * density).roundToInt()
                val slotH = (11 * density).roundToInt()
                views.setViewPadding(R.id.timeline_widget_root, rootP, rootP, rootP, rootP)
                views.setViewLayoutMargin(
                    R.id.layout_tl_slots, RemoteViews.MARGIN_TOP,
                    8f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setViewLayoutMargin(
                    R.id.tv_tl_footer, RemoteViews.MARGIN_TOP,
                    WidgetDisplayStyle.xmlDimensionPx(context, 6.5f), TypedValue.COMPLEX_UNIT_PX
                )
                val timePx = WidgetDisplayStyle.xmlTextSizePx(context, 11f)
                val titlePx = WidgetDisplayStyle.xmlTextSizePx(context, 13f)
                val roomPx = WidgetDisplayStyle.xmlTextSizePx(context, 11f)
                views.setTextViewTextSize(R.id.tv_tl_title, TypedValue.COMPLEX_UNIT_PX, titlePx)
                views.setTextViewTextSize(
                    R.id.tv_tl_now_indicator, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 10.5f)
                )
                views.setTextViewTextSize(R.id.tv_tl_footer, TypedValue.COMPLEX_UNIT_PX, timePx)
                for (grp in slotGroups) {
                    views.setViewPadding(grp.containerId, slotH, 0, slotH, 0)
                    views.setViewLayoutWidth(grp.timeId, 76f, TypedValue.COMPLEX_UNIT_DIP)
                    views.setTextViewTextSize(grp.timeId, TypedValue.COMPLEX_UNIT_PX, timePx)
                    views.setTextViewTextSize(grp.titleId, TypedValue.COMPLEX_UNIT_PX, titlePx)
                    views.setTextViewTextSize(grp.roomId, TypedValue.COMPLEX_UNIT_PX, roomPx)
                }
            }

            val primaryColor = ContextCompat.getColor(context, R.color.tl_widget_primary)
            val secondaryColor = ContextCompat.getColor(context, R.color.tl_widget_secondary)
            val accentColor = WidgetDisplayStyle.resolveAccentTextColor(
                context = context,
                themeAccentArgb = snapshot.themeAccentArgb,
                fallbackAccentColorRes = R.color.tl_widget_accent
            )
            views.setTextColor(R.id.tv_tl_now_indicator, accentColor)

            val activeItem = day.activeOrNextClass

            if (day.items.isEmpty()) {
                val hint = day.nextClassDayHint
                for ((idx, grp) in slotGroups.withIndex()) {
                    views.setInt(
                        grp.containerId,
                        "setBackgroundResource",
                        if (idx == 0) R.drawable.bg_timeline_slot_active else R.drawable.bg_timeline_slot
                    )
                    views.setTextColor(grp.timeId, secondaryColor)
                    views.setTextColor(grp.titleId, if (idx == 0) accentColor else secondaryColor)
                    views.setTextColor(grp.roomId, accentColor)
                }
                val emptyRoom1 = day.calendarNotice ?: "无课"
                views.setTextViewText(R.id.tv_tl_time_1, "今日")
                views.setTextViewText(R.id.tv_tl_slot_1, "今天没有安排课程")
                views.setTextViewText(R.id.tv_tl_room_1, emptyRoom1)
                views.setViewVisibility(R.id.tv_tl_room_1, View.VISIBLE)
                views.setContentDescription(
                    R.id.layout_tl_slot_1,
                    context.getString(R.string.widget_timeline_a11y_slot_course, "今日", "今天没有安排课程", emptyRoom1)
                )

                val slot2Time = hint?.let {
                    val ht = if (it.hasResolvedStartTime) it.firstCourseStartTime.format(TIME_FMT) else it.firstCoursePeriodRangeText
                    "${it.nextDate.format(DATE_FMT)} $ht"
                } ?: "下次课"
                val slot2Title = if (snapshot.config.privacyMode && hint != null) "课程已隐藏" else (hint?.firstCourseName ?: "近期暂无排课")
                views.setTextViewText(R.id.tv_tl_time_2, slot2Time)
                views.setTextViewText(R.id.tv_tl_slot_2, slot2Title)
                val hintRoom = hint?.let { WidgetRoomFormatter.formatCompactRoom(it.firstCourseRoom, snapshot.config.privacyMode) }.orEmpty()
                views.setTextViewText(R.id.tv_tl_room_2, hintRoom)
                views.setViewVisibility(R.id.tv_tl_room_2, if (hintRoom.isNotBlank()) View.VISIBLE else View.GONE)
                views.setContentDescription(
                    R.id.layout_tl_slot_2,
                    if (hintRoom.isNotBlank()) {
                        context.getString(R.string.widget_timeline_a11y_slot_course, slot2Time, slot2Title, hintRoom)
                    } else {
                        context.getString(R.string.widget_timeline_a11y_slot_course_no_room, slot2Time, slot2Title)
                    }
                )

                views.setTextViewText(R.id.tv_tl_time_3, "自习")
                views.setTextViewText(R.id.tv_tl_slot_3, "图书馆选座与空教室查询")
                views.setTextViewText(R.id.tv_tl_room_3, "去学业 ›")
                views.setViewVisibility(R.id.tv_tl_room_3, View.VISIBLE)
                views.setContentDescription(
                    R.id.layout_tl_slot_3,
                    context.getString(
                        R.string.widget_timeline_a11y_slot_course,
                        "自习",
                        "图书馆选座与空教室查询",
                        WidgetDisplayStyle.cleanForTalkBack("去学业 ›")
                    )
                )

                views.setTextViewText(R.id.tv_tl_time_4, "课表")
                views.setTextViewText(R.id.tv_tl_slot_4, "查看完整学期课表")
                views.setTextViewText(R.id.tv_tl_room_4, "打开 ›")
                views.setViewVisibility(R.id.tv_tl_room_4, View.VISIBLE)
                views.setContentDescription(
                    R.id.layout_tl_slot_4,
                    context.getString(
                        R.string.widget_timeline_a11y_slot_course,
                        "课表",
                        "查看完整学期课表",
                        WidgetDisplayStyle.cleanForTalkBack("打开 ›")
                    )
                )
            } else {
                for (index in slotGroups.indices) {
                    val item = day.items.getOrNull(index)
                    val grp = slotGroups[index]
                    val isFocus = item != null && item == activeItem
                    views.setInt(
                        grp.containerId,
                        "setBackgroundResource",
                        if (isFocus) R.drawable.bg_timeline_slot_active else R.drawable.bg_timeline_slot
                    )
                    if (item != null) {
                        val occ = item.occurrence
                        val isFinished = item.status == ClassStatus.FINISHED
                        val timeText = occ.formatTimeOrPeriodRange(TIME_FMT)
                        val courseTitle = if (snapshot.config.privacyMode) "课程已隐藏" else occ.courseName
                        views.setTextColor(grp.timeId, if (isFocus) accentColor else secondaryColor)
                        views.setTextColor(
                            grp.titleId,
                            when {
                                isFocus -> accentColor
                                isFinished -> secondaryColor
                                else -> primaryColor
                            }
                        )
                        views.setTextColor(grp.roomId, if (isFinished) secondaryColor else accentColor)
                        views.setTextViewText(grp.timeId, timeText)
                        views.setTextViewText(grp.titleId, courseTitle)
                        val compactRoom = WidgetRoomFormatter.formatCompactRoom(occ.rawRoom, snapshot.config.privacyMode)
                        val fullRoom = WidgetRoomFormatter.formatFullRoom(occ.rawRoom, snapshot.config.privacyMode)
                        views.setTextViewText(grp.roomId, compactRoom)
                        views.setViewVisibility(grp.roomId, if (compactRoom.isNotBlank()) View.VISIBLE else View.GONE)
                        views.setContentDescription(
                            grp.containerId,
                            when {
                                isFocus -> context.getString(
                                    R.string.widget_timeline_a11y_slot_course_focus,
                                    timeText,
                                    courseTitle,
                                    fullRoom
                                )
                                compactRoom.isNotBlank() -> context.getString(
                                    R.string.widget_timeline_a11y_slot_course,
                                    timeText,
                                    courseTitle,
                                    fullRoom
                                )
                                else -> context.getString(
                                    R.string.widget_timeline_a11y_slot_course_no_room,
                                    timeText,
                                    courseTitle
                                )
                            }
                        )
                    } else {
                        views.setTextColor(grp.timeId, secondaryColor)
                        views.setTextColor(grp.titleId, secondaryColor)
                        views.setTextColor(grp.roomId, secondaryColor)
                        views.setTextViewText(grp.timeId, "空闲时段")
                        views.setTextViewText(grp.titleId, "自由学习或休息")
                        views.setTextViewText(grp.roomId, "")
                        views.setViewVisibility(grp.roomId, View.GONE)
                        views.setContentDescription(
                            grp.containerId,
                            context.getString(R.string.widget_timeline_a11y_slot_free)
                        )
                    }
                }
            }

            val footerText = activeItem?.let {
                val room = WidgetRoomFormatter.formatFullRoom(it.occurrence.rawRoom, snapshot.config.privacyMode)
                val title = if (snapshot.config.privacyMode) "课程已隐藏" else it.occurrence.courseName
                "${it.statusText} · $title · $room"
            } ?: "今日课程已全部结束"
            views.setTextViewText(R.id.tv_tl_footer, footerText)
            views.setContentDescription(
                R.id.tv_tl_footer,
                context.getString(R.string.widget_timeline_a11y_footer, footerText)
            )
            views.setContentDescription(
                R.id.timeline_widget_root,
                context.getString(
                    R.string.widget_timeline_a11y_root,
                    titleText,
                    day.items.size,
                    footerText
                )
            )

            val defaultTargetTab = if (!snapshot.hasImportedCourses) "importer" else "today"
            val launchIntent = WidgetRefreshCoordinator.createMainActivityLaunchIntent(context).apply {
                WidgetRefreshCoordinator.stampIntent(this, snapshot, appWidgetId, "open")
                putExtra(WidgetRefreshCoordinator.EXTRA_NAVIGATE_TAB, defaultTargetTab)
            }
            val pi = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.timeline_widget_root, pi)

            if (!WidgetRefreshCoordinator.publishIfCurrent(context, appWidgetId, snapshot, views)) return
            WidgetRefreshCoordinator.scheduleNextBoundaryRefresh(
                context = context,
                daySnapshot = day,
                receiverClass = TimelineAppWidgetProvider::class.java
            )
        }
    }
}
