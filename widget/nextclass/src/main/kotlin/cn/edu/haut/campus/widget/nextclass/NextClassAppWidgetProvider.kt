package cn.edu.haut.campus.widget.nextclass

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.model.ClassStatus
import cn.edu.haut.campus.core.model.WidgetType
import cn.edu.haut.campus.widget.common.ScheduleSnapshotUseCase
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import cn.edu.haut.campus.widget.common.WidgetRoomFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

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

            val views = RemoteViews(context.packageName, layout)
            if (compactLayout) {
                views.setViewVisibility(R.id.tv_week_tag, if (minWidthDp >= 190) View.VISIBLE else View.GONE)
                views.setViewVisibility(R.id.tv_teacher_tag, if (minWidthDp >= 174) View.VISIBLE else View.GONE)
            }
            fun roomLabel(rawRoom: String) = if (narrowWidth && !snapshot.config.privacyMode) {
                WidgetRoomFormatter.formatCompactRoom(rawRoom)
            } else {
                WidgetRoomFormatter.formatFullRoom(rawRoom, snapshot.config.privacyMode)
            }

            val day = snapshot.daySnapshot
            val weekLabel = day.teachingWeek?.let { "第${it}周" } ?: "非教学周"
            views.setTextViewText(R.id.tv_week_tag, weekLabel)

            val accentArgb = snapshot.themeAccentArgb
            views.setTextColor(R.id.tv_status_badge, accentArgb)
            views.setTextColor(R.id.chronometer_countdown, accentArgb)
            views.setTextColor(R.id.tv_room_and_teacher, accentArgb)

            val activeOrNext = day.activeOrNextClass
            if (!snapshot.hasImportedCourses) {
                views.setTextViewText(R.id.tv_status_badge, "未同步")
                views.setTextViewText(R.id.tv_course_name, "点击导入课表")
                views.setTextViewText(R.id.tv_time_range, "暂无课程数据")
                views.setTextViewText(R.id.tv_room_and_teacher, "支持教务直连同步")
                views.setTextViewText(R.id.tv_teacher_tag, "去导入 ›")
                views.setViewVisibility(R.id.chronometer_countdown, View.GONE)
            } else if (activeOrNext != null) {
                val occ = activeOrNext.occurrence
                val isOngoing = activeOrNext.status == ClassStatus.IN_PROGRESS
                views.setTextViewText(
                    R.id.tv_status_badge,
                    when {
                        isOngoing && narrowWidth -> "课中"
                        isOngoing -> "正在上课"
                        narrowWidth -> "待上课"
                        else -> "下一节课"
                    }
                )
                views.setTextViewText(
                    R.id.tv_course_name,
                    if (snapshot.config.privacyMode) "课程已隐藏" else occ.courseName
                )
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
                } else {
                    views.setViewVisibility(R.id.chronometer_countdown, View.GONE)
                }

                // 独立完整展示教室，教师姓名放在右侧副标签，彻底杜绝教室显示不全
                views.setTextViewText(R.id.tv_room_and_teacher, roomLabel(occ.rawRoom))
                val rightTag = if (!isNarrow && !snapshot.config.privacyMode && snapshot.config.showTeacher && !occ.teacher.isNullOrBlank()) {
                    "${occ.teacher} ›"
                } else {
                    "去教室 ›"
                }
                views.setTextViewText(R.id.tv_teacher_tag, rightTag)
            } else {
                views.setTextViewText(R.id.tv_status_badge, "今日结课")
                views.setViewVisibility(R.id.chronometer_countdown, View.GONE)
                val hint = day.nextClassDayHint
                if (hint != null) {
                    views.setTextViewText(R.id.tv_course_name, if (snapshot.config.privacyMode) "课程已隐藏" else hint.firstCourseName)
                    val hintTime = if (hint.hasResolvedStartTime) {
                        hint.firstCourseStartTime.format(TIME_FMT)
                    } else {
                        hint.firstCoursePeriodRangeText.ifBlank { "作息待设" }
                    }
                    views.setTextViewText(
                        R.id.tv_time_range,
                        if (narrowWidth) {
                            "${hint.nextDate.format(DATE_FMT)} $hintTime"
                        } else {
                            "下次课 ${hint.nextDate.format(DATE_FMT)} ${hint.nextDate.dayOfWeek.ChineseLabel} $hintTime"
                        }
                    )
                    views.setTextViewText(
                        R.id.tv_room_and_teacher,
                        roomLabel(hint.firstCourseRoom)
                    )
                    views.setTextViewText(R.id.tv_teacher_tag, "预习 ›")
                } else {
                    views.setTextViewText(R.id.tv_course_name, "今天没有安排课程")
                    views.setTextViewText(R.id.tv_time_range, day.calendarNotice ?: "自主安排学习与休息")
                    views.setTextViewText(R.id.tv_room_and_teacher, "查看完整学期课表")
                    views.setTextViewText(R.id.tv_teacher_tag, "打开 ›")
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
                views.setOnClickPendingIntent(R.id.tv_room_and_teacher, mapPi)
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
