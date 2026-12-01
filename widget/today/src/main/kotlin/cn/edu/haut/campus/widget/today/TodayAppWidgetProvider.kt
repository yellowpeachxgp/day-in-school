package cn.edu.haut.campus.widget.today

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.model.ClassStatus
import cn.edu.haut.campus.core.model.TimeEvidence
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

class TodayAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for (id in appWidgetIds) {
                    val options = appWidgetManager.getAppWidgetOptions(id)
                    updateWidget(context, appWidgetManager, id, options)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidget(context, appWidgetManager, appWidgetId, newOptions)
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
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayAppWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(context, manager, ids)
            }
        }
    }

    companion object {
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
        private val DATE_FMT = DateTimeFormatter.ofPattern("MM月dd日")
        private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MM/dd")
        private const val FOLLOWING_MIN_WIDTH_DP = 320
        private const val FOLLOWING_MIN_HEIGHT_DP = 144
        private const val STANDARD_WIDTH_DP = 360
        private const val STANDARD_HEIGHT_DP = 160
        private const val NARROW_WIDTH_DP = 210

        suspend fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle?
        ) {
            val snapshot = ScheduleSnapshotUseCase.loadForWidget(
                context = context,
                appWidgetId = appWidgetId,
                defaultType = WidgetType.TODAY_4X2
            ) ?: run { WidgetRefreshCoordinator.showSwitching(context, intArrayOf(appWidgetId)); return }
            val day = snapshot.daySnapshot
            val views = RemoteViews(context.packageName, R.layout.widget_today_4x2)

            val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                ?.takeIf { it > 0 } ?: Int.MAX_VALUE
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                ?.takeIf { it > 0 } ?: Int.MAX_VALUE
            val narrow = minWidthDp < NARROW_WIDTH_DP
            val short = minHeightDp < FOLLOWING_MIN_HEIGHT_DP
            val largeFont = WidgetDisplayStyle.isLargeFont(context)
            val hideFollowingForLargeFont = largeFont && minHeightDp < 240
            // 选项的宽高已扣除宿主内边距，紧凑或大字号受限高度时把空间优先留给焦点课程。
            val showFollowing = minWidthDp >= FOLLOWING_MIN_WIDTH_DP && !short && !hideFollowingForLargeFont
            views.setViewVisibility(
                R.id.layout_subsequent,
                if (showFollowing) View.VISIBLE else View.GONE
            )
            val compactSpacing = minWidthDp < STANDARD_WIDTH_DP || minHeightDp < STANDARD_HEIGHT_DP
            val density = context.resources.displayMetrics.density
            fun setSpacing(id: Int, horizontalDp: Int, topDp: Int, bottomDp: Int = topDp) {
                val horizontalPx = (horizontalDp * density).roundToInt()
                val topPx = (topDp * density).roundToInt()
                val bottomPx = (bottomDp * density).roundToInt()
                views.setViewPadding(id, horizontalPx, topPx, horizontalPx, bottomPx)
            }
            // 同一布局可由桌面重用，放大时显式恢复常规间距。
            when {
                largeFont -> {
                    setSpacing(R.id.today_widget_root, 10, 4)
                    setSpacing(R.id.layout_focus_card, 10, 2, 1)
                    setSpacing(R.id.layout_sub_slot_1, 8, 2)
                    setSpacing(R.id.layout_sub_slot_2, 8, 2)
                    views.setViewPadding(R.id.tv_focus_meta, 0, 0, 0, 0)
                    views.setTextViewTextSize(
                        R.id.tv_today_header, TypedValue.COMPLEX_UNIT_SP,
                        WidgetDisplayStyle.cappedLargeFontSp(context, 12.5f, 20f)
                    )
                    views.setTextViewTextSize(
                        R.id.chronometer_today, TypedValue.COMPLEX_UNIT_SP,
                        WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 17f)
                    )
                    views.setTextViewTextSize(
                        R.id.tv_focus_status, TypedValue.COMPLEX_UNIT_SP,
                        WidgetDisplayStyle.cappedLargeFontSp(context, 10f, 16f)
                    )
                    views.setTextViewTextSize(
                        R.id.tv_focus_time, TypedValue.COMPLEX_UNIT_SP,
                        WidgetDisplayStyle.cappedLargeFontSp(context, 10.5f, 16f)
                    )
                    views.setTextViewTextSize(
                        R.id.tv_focus_title, TypedValue.COMPLEX_UNIT_SP,
                        WidgetDisplayStyle.cappedLargeFontSp(context, 14.5f, 23f)
                    )
                    views.setTextViewTextSize(
                        R.id.tv_focus_meta, TypedValue.COMPLEX_UNIT_SP,
                        WidgetDisplayStyle.cappedLargeFontSp(context, 11.5f, 19f)
                    )
                }
                short -> {
                    setSpacing(R.id.today_widget_root, 8, 3, 2)
                    setSpacing(R.id.layout_focus_card, 8, 3, 0)
                    setSpacing(R.id.layout_sub_slot_1, 8, 2)
                    setSpacing(R.id.layout_sub_slot_2, 8, 2)
                }
                compactSpacing -> {
                    setSpacing(R.id.today_widget_root, 8, 4)
                    setSpacing(R.id.layout_focus_card, 8, 8, 0)
                    setSpacing(R.id.layout_sub_slot_1, 8, 2)
                    setSpacing(R.id.layout_sub_slot_2, 8, 2)
                }
                else -> {
                    setSpacing(R.id.today_widget_root, 13, 13)
                    setSpacing(R.id.layout_focus_card, 11, 13, 0)
                    setSpacing(R.id.layout_sub_slot_1, 10, 5)
                    setSpacing(R.id.layout_sub_slot_2, 10, 5)
                }
            }
            if (!largeFont) {
                views.setViewPadding(R.id.tv_focus_meta, 0, (3.5f * density).roundToInt(), 0, 0)
                views.setTextViewTextSize(
                    R.id.tv_today_header, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 12.5f)
                )
                views.setTextViewTextSize(
                    R.id.chronometer_today, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 11f)
                )
                views.setTextViewTextSize(
                    R.id.tv_focus_status, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 10f)
                )
                views.setTextViewTextSize(
                    R.id.tv_focus_time, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 10.5f)
                )
                views.setTextViewTextSize(
                    R.id.tv_focus_title, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 14.5f)
                )
                views.setTextViewTextSize(
                    R.id.tv_focus_meta, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 11.5f)
                )
            }
            views.setInt(R.id.tv_focus_title, "setMaxLines", if (short || largeFont) 1 else 2)
            views.setViewLayoutMargin(
                R.id.tv_focus_title, RemoteViews.MARGIN_TOP,
                if (short || largeFont) 1f else 4.5f, TypedValue.COMPLEX_UNIT_DIP
            )
            views.setViewLayoutMargin(
                R.id.layout_today_body, RemoteViews.MARGIN_TOP,
                when {
                    short || largeFont -> 2f
                    else -> 8f
                },
                TypedValue.COMPLEX_UNIT_DIP
            )

            val accentArgb = WidgetDisplayStyle.resolveAccentTextColor(
                context = context,
                themeAccentArgb = snapshot.themeAccentArgb,
                fallbackAccentColorRes = R.color.today_widget_accent
            )
            views.setTextColor(R.id.chronometer_today, accentArgb)
            views.setTextColor(R.id.tv_focus_status, accentArgb)
            views.setTextColor(R.id.tv_focus_meta, accentArgb)
            views.setTextColor(R.id.tv_sub_1_room, accentArgb)
            views.setTextColor(R.id.tv_sub_2_room, accentArgb)

            val weekText = day.teachingWeek?.let { "第 $it 教学周" } ?: "非教学周"
            val fullHeader = "${day.date.format(DATE_FMT)} ${day.date.dayOfWeek.ChineseLabel} · $weekText"
            val header = if (minWidthDp < 250 && snapshot.chronometerTargetElapsedRealtime != null) {
                "${day.date.format(SHORT_DATE_FMT)} ${day.date.dayOfWeek.ChineseLabel}"
            } else {
                fullHeader
            }
            views.setTextViewText(R.id.tv_today_header, header)

            val focus = day.activeOrNextClass
            if (focus != null) {
                val occ = focus.occurrence
                val isOngoing = focus.status == ClassStatus.IN_PROGRESS
                val compactPeriod = narrow && !occ.hasResolvedTime
                val statusLabel = when {
                    compactPeriod && occ.timeEvidence == TimeEvidence.INVALID -> "时间待确认"
                    compactPeriod -> "作息待设"
                    isOngoing -> "正在上课"
                    else -> "下一节课"
                }
                val timeLabel = if (compactPeriod) occ.periodRangeText else occ.formatTimeOrPeriodRange(TIME_FMT)
                val titleLabel = if (snapshot.config.privacyMode) "课程已隐藏" else occ.courseName
                views.setTextViewText(R.id.tv_focus_status, statusLabel)
                views.setContentDescription(
                    R.id.tv_focus_status,
                    context.getString(R.string.widget_today_a11y_status_badge, statusLabel)
                )
                views.setTextViewText(R.id.tv_focus_time, timeLabel)
                views.setTextViewText(R.id.tv_focus_title, titleLabel)
                val fullFocusRoom = WidgetRoomFormatter.formatFullRoom(occ.rawRoom, snapshot.config.privacyMode)
                val focusMetaText = "$fullFocusRoom · ${occ.periodRangeText}"
                views.setTextViewText(R.id.tv_focus_meta, focusMetaText)
                views.setContentDescription(
                    R.id.tv_focus_meta,
                    context.getString(R.string.widget_today_a11y_focus_map_action, focusMetaText)
                )
                views.setContentDescription(
                    R.id.today_widget_root,
                    context.getString(
                        R.string.widget_today_a11y_root_active,
                        fullHeader,
                        statusLabel,
                        titleLabel,
                        "$timeLabel，$fullFocusRoom"
                    )
                )

                val base = snapshot.chronometerTargetElapsedRealtime
                if (base != null) {
                    views.setViewVisibility(R.id.chronometer_today, View.VISIBLE)
                    views.setChronometerCountDown(R.id.chronometer_today, true)
                    views.setChronometer(
                        R.id.chronometer_today,
                        base,
                        if (isOngoing) "下课 %s" else "上课 %s",
                        true
                    )
                    views.setContentDescription(
                        R.id.chronometer_today,
                        context.getString(
                            if (isOngoing) R.string.widget_today_a11y_countdown_ongoing
                            else R.string.widget_today_a11y_countdown_upcoming
                        )
                    )
                } else {
                    views.setViewVisibility(R.id.chronometer_today, View.GONE)
                }

                // 后续两节课：标题与完整教室分行展示，确保教室绝不截断
                val focusIdx = day.items.indexOf(focus)
                val remaining = if (focusIdx >= 0) day.items.drop(focusIdx + 1) else emptyList()
                val sub1 = remaining.getOrNull(0)
                val sub2 = remaining.getOrNull(1)

                val sub1Title: String
                val sub1Room: String
                if (sub1 != null) {
                    val o1 = sub1.occurrence
                    val t1 = if (o1.hasResolvedTime) o1.startTime.format(TIME_FMT) else o1.periodRangeText
                    sub1Title = "$t1 ${if (snapshot.config.privacyMode) "课程" else o1.courseName}"
                    sub1Room = "${WidgetRoomFormatter.formatFullRoom(o1.rawRoom, snapshot.config.privacyMode)} · ${o1.periodRangeText}"
                } else {
                    sub1Title = "后续无其他课程"
                    sub1Room = "今日共 ${day.items.size} 节课"
                }
                views.setTextViewText(R.id.tv_sub_1, sub1Title)
                views.setTextViewText(R.id.tv_sub_1_room, sub1Room)
                views.setContentDescription(
                    R.id.layout_sub_slot_1,
                    context.getString(R.string.widget_today_a11y_sub_slot, sub1Title, sub1Room)
                )

                val sub2Title: String
                val sub2Room: String
                if (sub2 != null) {
                    val o2 = sub2.occurrence
                    val t2 = if (o2.hasResolvedTime) o2.startTime.format(TIME_FMT) else o2.periodRangeText
                    sub2Title = "$t2 ${if (snapshot.config.privacyMode) "课程" else o2.courseName}"
                    sub2Room = "${WidgetRoomFormatter.formatFullRoom(o2.rawRoom, snapshot.config.privacyMode)} · ${o2.periodRangeText}"
                } else {
                    sub2Title = if (sub1 != null) "再后无课" else "点击查看课表"
                    sub2Room = "今日共 ${day.items.size} 节课"
                }
                views.setTextViewText(R.id.tv_sub_2, sub2Title)
                views.setTextViewText(R.id.tv_sub_2_room, sub2Room)
                views.setContentDescription(
                    R.id.layout_sub_slot_2,
                    context.getString(R.string.widget_today_a11y_sub_slot, sub2Title, sub2Room)
                )
            } else {
                views.setViewVisibility(R.id.chronometer_today, View.GONE)
                val statusLabel = if (!snapshot.hasImportedCourses) "未同步" else "今日结课"
                val titleLabel = when {
                    !snapshot.hasImportedCourses && narrow -> "点击导入课表"
                    !snapshot.hasImportedCourses -> "点击导入本学期课表"
                    day.items.isEmpty() -> "今天没有课程安排"
                    else -> "今日 ${day.items.size} 节课已结束"
                }
                views.setTextViewText(R.id.tv_focus_status, statusLabel)
                views.setContentDescription(
                    R.id.tv_focus_status,
                    context.getString(R.string.widget_today_a11y_status_badge, statusLabel)
                )
                views.setTextViewText(R.id.tv_focus_time, "")
                views.setTextViewText(R.id.tv_focus_title, titleLabel)
                val hint = day.nextClassDayHint
                val metaText = if (!snapshot.hasImportedCourses) {
                    if (narrow) "同步教务课表和考试" else "登录教务系统即可一键同步课表与考试"
                } else {
                    hint?.let {
                        val ht = if (it.hasResolvedStartTime) it.firstCourseStartTime.format(TIME_FMT) else it.firstCoursePeriodRangeText
                        "下次课：${it.nextDate.format(DATE_FMT)} $ht"
                    } ?: (day.calendarNotice ?: "自主安排学习与休息")
                }
                views.setTextViewText(R.id.tv_focus_meta, metaText)
                views.setContentDescription(
                    R.id.tv_focus_meta,
                    context.getString(R.string.widget_today_a11y_focus_meta_readonly, metaText)
                )
                views.setContentDescription(
                    R.id.today_widget_root,
                    if (!snapshot.hasImportedCourses) {
                        context.getString(R.string.widget_today_a11y_root_not_imported, fullHeader)
                    } else {
                        context.getString(R.string.widget_today_a11y_root_finished, fullHeader, titleLabel, metaText)
                    }
                )
                val sub1Title = if (snapshot.config.privacyMode && hint != null) "课程已隐藏" else hint?.firstCourseName ?: "查看完整学期课表"
                val sub1Room = hint?.let { WidgetRoomFormatter.formatFullRoom(it.firstCourseRoom, snapshot.config.privacyMode) }
                    ?: "点击进入应用"
                views.setTextViewText(R.id.tv_sub_1, sub1Title)
                views.setTextViewText(R.id.tv_sub_1_room, sub1Room)
                views.setContentDescription(
                    R.id.layout_sub_slot_1,
                    context.getString(R.string.widget_today_a11y_sub_slot, sub1Title, sub1Room)
                )
                views.setTextViewText(R.id.tv_sub_2, "校园地图与自习")
                views.setTextViewText(R.id.tv_sub_2_room, "点击打开")
                views.setContentDescription(
                    R.id.layout_sub_slot_2,
                    context.getString(R.string.widget_today_a11y_sub_slot, "校园地图与自习", "点击打开")
                )
            }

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
            views.setOnClickPendingIntent(R.id.today_widget_root, pi)

            if (focus != null) {
                val mapIntent = WidgetRefreshCoordinator.createMainActivityLaunchIntent(context).apply {
                    WidgetRefreshCoordinator.stampIntent(this, snapshot, appWidgetId, "map")
                    putExtra(WidgetRefreshCoordinator.EXTRA_NAVIGATE_TAB, "map")
                    putExtra(WidgetRefreshCoordinator.EXTRA_RAW_ROOM, focus.occurrence.rawRoom)
                }
                val mapPi = PendingIntent.getActivity(
                    context,
                    appWidgetId + 20000,
                    mapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.tv_focus_meta, mapPi)
            }

            if (!WidgetRefreshCoordinator.publishIfCurrent(context, appWidgetId, snapshot, views)) return
            WidgetRefreshCoordinator.scheduleNextBoundaryRefresh(
                context = context,
                daySnapshot = day,
                receiverClass = TodayAppWidgetProvider::class.java
            )
        }
    }
}
