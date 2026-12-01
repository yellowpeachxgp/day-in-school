package cn.edu.haut.campus.widget.nextclass

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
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

class NextClassAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                for (appWidgetId in appWidgetIds) {
                    val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                    updateSingleWidget(context, appWidgetManager, appWidgetId, options)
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
                updateSingleWidget(context, appWidgetManager, appWidgetId, newOptions)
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
            val ids = manager.getAppWidgetIds(
                android.content.ComponentName(context, NextClassAppWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                onUpdate(context, manager, ids)
            }
        }
    }

    companion object {
        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
        private val DATE_FMT = DateTimeFormatter.ofPattern("MM/dd")
        private const val NARROW_WIDTH_DP = 150
        private const val STANDARD_WIDTH_DP = 200
        private const val STANDARD_HEIGHT_DP = 160

        suspend fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle?
        ) {
            val snapshot = ScheduleSnapshotUseCase.loadForWidget(
                context = context,
                appWidgetId = appWidgetId,
                defaultType = WidgetType.NEXT_CLASS_2X2
            ) ?: run { WidgetRefreshCoordinator.showSwitching(context, intArrayOf(appWidgetId)); return }
            val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                ?.takeIf { it > 0 } ?: 140
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
                ?.takeIf { it > 0 } ?: Int.MAX_VALUE
            val narrowWidth = minWidthDp < NARROW_WIDTH_DP
            val isNarrow = narrowWidth || snapshot.config.compact
            val compactLayout = minWidthDp < STANDARD_WIDTH_DP || minHeightDp < STANDARD_HEIGHT_DP
            val layout = if (compactLayout) R.layout.widget_next_class_compact else R.layout.widget_next_class_2x2
            val largeFont = WidgetDisplayStyle.isLargeFont(context)
            val density = context.resources.displayMetrics.density

            val views = RemoteViews(context.packageName, layout)
            if (compactLayout) {
                views.setViewVisibility(R.id.tv_week_tag, if (!largeFont && minWidthDp >= 190) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.tv_teacher_tag, if (!largeFont && minWidthDp >= 174) View.VISIBLE else View.GONE)
                val roomBarMinHeightDp = if (minHeightDp >= 140) 48 else 24
                views.setInt(R.id.layout_room_bar, "setMinimumHeight", (roomBarMinHeightDp * density).roundToInt())
                val pillH = ((if (minHeightDp >= 140) 7 else 5) * density).roundToInt()
                val pillV = ((if (minHeightDp >= 140) 6 else 2) * density).roundToInt()
                views.setViewPadding(R.id.layout_room_pill, pillH, pillV, pillH, pillV)
                views.setInt(R.id.tv_course_name, "setMaxLines", if (largeFont) 1 else 2)
            } else if (largeFont) {
                val rootH = (10 * density).roundToInt()
                val rootTop = (4 * density).roundToInt()
                val rootBottom = 0
                val wellH = (8 * density).roundToInt()
                val wellV = (2 * density).roundToInt()
                views.setViewPadding(R.id.widget_root, rootH, rootTop, rootH, rootBottom)
                views.setViewPadding(R.id.layout_course_well, wellH, wellV, wellH, wellV)
                views.setViewLayoutMargin(
                    R.id.layout_course_well, RemoteViews.MARGIN_TOP,
                    2f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setViewLayoutMargin(
                    R.id.tv_time_range, RemoteViews.MARGIN_TOP,
                    1f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setTextViewTextSize(
                    R.id.tv_status_badge, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 17f)
                )
                views.setTextViewTextSize(
                    R.id.chronometer_countdown, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 17f)
                )
                views.setTextViewTextSize(
                    R.id.tv_course_name, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 15f, 23f)
                )
                views.setTextViewTextSize(
                    R.id.tv_time_range, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 11.5f, 18f)
                )
                views.setTextViewTextSize(
                    R.id.tv_room_and_teacher, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 12f, 19f)
                )
                views.setInt(R.id.tv_course_name, "setMaxLines", 1)
                views.setViewVisibility(R.id.tv_week_tag, View.GONE)
                views.setViewVisibility(R.id.tv_teacher_tag, View.GONE)
            } else {
                val rootH = (13 * density).roundToInt()
                val rootTop = (13 * density).roundToInt()
                val rootBottom = (4 * density).roundToInt()
                val wellH = (11 * density).roundToInt()
                val wellV = (8 * density).roundToInt()
                views.setViewPadding(R.id.widget_root, rootH, rootTop, rootH, rootBottom)
                views.setViewPadding(R.id.layout_course_well, wellH, wellV, wellH, wellV)
                views.setViewLayoutMargin(
                    R.id.layout_course_well, RemoteViews.MARGIN_TOP,
                    8f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setViewLayoutMargin(
                    R.id.tv_time_range, RemoteViews.MARGIN_TOP,
                    WidgetDisplayStyle.xmlDimensionPx(context, 3.5f), TypedValue.COMPLEX_UNIT_PX
                )
                views.setTextViewTextSize(
                    R.id.tv_status_badge, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 11f)
                )
                views.setTextViewTextSize(
                    R.id.chronometer_countdown, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 11f)
                )
                views.setTextViewTextSize(
                    R.id.tv_course_name, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 15f)
                )
                views.setTextViewTextSize(
                    R.id.tv_time_range, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 11.5f)
                )
                views.setTextViewTextSize(
                    R.id.tv_room_and_teacher, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 12f)
                )
                views.setInt(R.id.tv_course_name, "setMaxLines", 2)
                views.setViewVisibility(R.id.tv_week_tag, View.VISIBLE)
                views.setViewVisibility(R.id.tv_teacher_tag, View.VISIBLE)
            }
            fun roomLabel(rawRoom: String) = if (narrowWidth && !snapshot.config.privacyMode) {
                WidgetRoomFormatter.formatCompactRoom(rawRoom)
            } else {
                WidgetRoomFormatter.formatFullRoom(rawRoom, snapshot.config.privacyMode)
            }

            val day = snapshot.daySnapshot
            val weekLabel = day.teachingWeek?.let { "第${it}周" } ?: "非教学周"
            views.setTextViewText(R.id.tv_week_tag, weekLabel)
            views.setContentDescription(
                R.id.tv_week_tag,
                context.getString(R.string.widget_next_class_a11y_week, weekLabel)
            )

            val accentArgb = WidgetDisplayStyle.resolveAccentTextColor(
                context = context,
                themeAccentArgb = snapshot.themeAccentArgb,
                fallbackAccentColorRes = R.color.widget_accent
            )
            views.setTextColor(R.id.tv_status_badge, accentArgb)
            views.setTextColor(R.id.chronometer_countdown, accentArgb)
            views.setTextColor(R.id.tv_room_and_teacher, accentArgb)

            val activeOrNext = day.activeOrNextClass
            if (!snapshot.hasImportedCourses) {
                val statusLabel = "未同步"
                views.setTextViewText(R.id.tv_status_badge, statusLabel)
                views.setContentDescription(
                    R.id.tv_status_badge,
                    context.getString(R.string.widget_next_class_a11y_status, statusLabel)
                )
                views.setTextViewText(R.id.tv_course_name, "点击导入课表")
                views.setTextViewText(R.id.tv_time_range, "暂无课程数据")
                views.setTextViewText(R.id.tv_room_and_teacher, "支持教务直连同步")
                views.setTextViewText(R.id.tv_teacher_tag, "去导入 ›")
                views.setViewVisibility(R.id.chronometer_countdown, View.GONE)
                views.setContentDescription(
                    R.id.layout_room_bar,
                    context.getString(
                        R.string.widget_next_class_a11y_room_open_action,
                        "支持教务直连同步",
                        "去导入"
                    )
                )
                views.setContentDescription(
                    R.id.widget_root,
                    context.getString(R.string.widget_next_class_a11y_root_not_imported)
                )
            } else if (activeOrNext != null) {
                val occ = activeOrNext.occurrence
                val isOngoing = activeOrNext.status == ClassStatus.IN_PROGRESS
                val statusLabel = when {
                    isOngoing && narrowWidth -> "课中"
                    isOngoing -> "正在上课"
                    narrowWidth -> "待上课"
                    else -> "下一节课"
                }
                val courseTitle = if (snapshot.config.privacyMode) "课程已隐藏" else occ.courseName
                views.setTextViewText(R.id.tv_status_badge, statusLabel)
                views.setContentDescription(
                    R.id.tv_status_badge,
                    context.getString(R.string.widget_next_class_a11y_status, statusLabel)
                )
                views.setTextViewText(R.id.tv_course_name, courseTitle)
                val timeText = if (!occ.hasResolvedTime) {
                    "${occ.periodRangeText} · 作息待设"
                } else if (isNarrow) {
                    "${occ.startTime.format(TIME_FMT)}–${occ.endTime.format(TIME_FMT)}"
                } else {
                    "${occ.startTime.format(TIME_FMT)}–${occ.endTime.format(TIME_FMT)} · ${occ.periodRangeText}"
                }
                views.setTextViewText(R.id.tv_time_range, timeText)

                val baseRealtime = snapshot.chronometerTargetElapsedRealtime
                if (baseRealtime != null) {
                    views.setViewVisibility(R.id.chronometer_countdown, View.VISIBLE)
                    views.setChronometerCountDown(R.id.chronometer_countdown, true)
                    views.setChronometer(
                        R.id.chronometer_countdown,
                        baseRealtime,
                        if (isOngoing) "剩 %s" else "距 %s",
                        true
                    )
                    views.setContentDescription(
                        R.id.chronometer_countdown,
                        context.getString(
                            if (isOngoing) R.string.widget_next_class_a11y_countdown_ongoing
                            else R.string.widget_next_class_a11y_countdown_upcoming
                        )
                    )
                } else {
                    views.setViewVisibility(R.id.chronometer_countdown, View.GONE)
                }

                // 独立完整展示教室，教师姓名放在右侧副标签，彻底杜绝教室显示不全
                val displayRoom = roomLabel(occ.rawRoom)
                val fullRoomForA11y = WidgetRoomFormatter.formatFullRoom(occ.rawRoom, snapshot.config.privacyMode)
                views.setTextViewText(R.id.tv_room_and_teacher, displayRoom)
                val rightTag = if (!isNarrow && !snapshot.config.privacyMode && snapshot.config.showTeacher && !occ.teacher.isNullOrBlank()) {
                    "${occ.teacher} ›"
                } else {
                    "去教室 ›"
                }
                views.setTextViewText(R.id.tv_teacher_tag, rightTag)
                views.setContentDescription(
                    R.id.layout_room_bar,
                    context.getString(
                        R.string.widget_next_class_a11y_room_map_action,
                        fullRoomForA11y,
                        WidgetDisplayStyle.cleanForTalkBack(rightTag)
                    )
                )
                views.setContentDescription(
                    R.id.widget_root,
                    context.getString(
                        R.string.widget_next_class_a11y_root_active,
                        statusLabel,
                        courseTitle,
                        timeText,
                        fullRoomForA11y
                    )
                )
            } else {
                val statusLabel = "今日结课"
                views.setTextViewText(R.id.tv_status_badge, statusLabel)
                views.setContentDescription(
                    R.id.tv_status_badge,
                    context.getString(R.string.widget_next_class_a11y_status, statusLabel)
                )
                views.setViewVisibility(R.id.chronometer_countdown, View.GONE)
                val hint = day.nextClassDayHint
                if (hint != null) {
                    val courseTitle = if (snapshot.config.privacyMode) "课程已隐藏" else hint.firstCourseName
                    views.setTextViewText(R.id.tv_course_name, courseTitle)
                    val hintTime = if (hint.hasResolvedStartTime) {
                        hint.firstCourseStartTime.format(TIME_FMT)
                    } else {
                        hint.firstCoursePeriodRangeText.ifBlank { "作息待设" }
                    }
                    val timeRangeText = if (narrowWidth) {
                        "${hint.nextDate.format(DATE_FMT)} $hintTime"
                    } else {
                        "下次课 ${hint.nextDate.format(DATE_FMT)} ${hint.nextDate.dayOfWeek.ChineseLabel} $hintTime"
                    }
                    views.setTextViewText(R.id.tv_time_range, timeRangeText)
                    val displayRoom = roomLabel(hint.firstCourseRoom)
                    val fullHintRoom = WidgetRoomFormatter.formatFullRoom(hint.firstCourseRoom, snapshot.config.privacyMode)
                    views.setTextViewText(R.id.tv_room_and_teacher, displayRoom)
                    views.setTextViewText(R.id.tv_teacher_tag, "预习 ›")
                    views.setContentDescription(
                        R.id.layout_room_bar,
                        context.getString(R.string.widget_next_class_a11y_room_open_action, fullHintRoom, "预习")
                    )
                    views.setContentDescription(
                        R.id.widget_root,
                        context.getString(R.string.widget_next_class_a11y_root_finished, courseTitle, timeRangeText)
                    )
                } else {
                    val notice = day.calendarNotice ?: "自主安排学习与休息"
                    views.setTextViewText(R.id.tv_course_name, "今天没有安排课程")
                    views.setTextViewText(R.id.tv_time_range, notice)
                    views.setTextViewText(R.id.tv_room_and_teacher, "查看完整学期课表")
                    views.setTextViewText(R.id.tv_teacher_tag, "打开 ›")
                    views.setContentDescription(
                        R.id.layout_room_bar,
                        context.getString(R.string.widget_next_class_a11y_room_open_action, "查看完整学期课表", "打开")
                    )
                    views.setContentDescription(
                        R.id.widget_root,
                        context.getString(R.string.widget_next_class_a11y_root_finished, "今天没有安排课程", notice)
                    )
                }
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
            views.setOnClickPendingIntent(R.id.widget_root, pi)

            if (activeOrNext != null) {
                val mapIntent = WidgetRefreshCoordinator.createMainActivityLaunchIntent(context).apply {
                    WidgetRefreshCoordinator.stampIntent(this, snapshot, appWidgetId, "map")
                    putExtra(WidgetRefreshCoordinator.EXTRA_NAVIGATE_TAB, "map")
                    putExtra(WidgetRefreshCoordinator.EXTRA_RAW_ROOM, activeOrNext.occurrence.rawRoom)
                }
                val mapPi = PendingIntent.getActivity(
                    context,
                    appWidgetId + 10000,
                    mapIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.layout_room_bar, mapPi)
            }

            if (!WidgetRefreshCoordinator.publishIfCurrent(context, appWidgetId, snapshot, views)) return
            WidgetRefreshCoordinator.scheduleNextBoundaryRefresh(
                context = context,
                daySnapshot = day,
                receiverClass = NextClassAppWidgetProvider::class.java
            )
        }
    }
}
