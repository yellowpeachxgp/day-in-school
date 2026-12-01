package cn.edu.haut.campus.widget.week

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
import cn.edu.haut.campus.core.model.WidgetType
import cn.edu.haut.campus.widget.common.ScheduleSnapshotUseCase
import cn.edu.haut.campus.widget.common.WidgetDisplayStyle
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import cn.edu.haut.campus.widget.common.WidgetRoomFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import kotlin.math.roundToInt

class WeekAppWidgetProvider : AppWidgetProvider() {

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
            val ids = manager.getAppWidgetIds(ComponentName(context, WeekAppWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(context, manager, ids)
            }
        }
    }

    companion object {
        private data class WeekDayRowSpec(
            val weekday: DayOfWeek,
            val rowContainerId: Int,
            val labelViewId: Int,
            val summaryViewId: Int,
            val badgeViewId: Int
        )

        suspend fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val snapshot = ScheduleSnapshotUseCase.loadForWidget(
                context = context,
                appWidgetId = appWidgetId,
                defaultType = WidgetType.WEEK_4X4
            ) ?: run { WidgetRefreshCoordinator.showSwitching(context, intArrayOf(appWidgetId)); return }
            val day = snapshot.daySnapshot
            val views = RemoteViews(context.packageName, R.layout.widget_week_4x4)

            val weekLabel = day.teachingWeek?.let { "第 $it 教学周" } ?: "非教学周"
            val todayWeekday = day.date.dayOfWeek.ChineseLabel
            val headerText = "本周课表 · $weekLabel"
            val subText = "今日 $todayWeekday"
            views.setTextViewText(R.id.tv_wk_header, headerText)
            views.setTextViewText(R.id.tv_wk_sub, subText)
            views.setContentDescription(
                R.id.tv_wk_sub,
                context.getString(R.string.widget_week_a11y_sub, todayWeekday)
            )
            views.setContentDescription(
                R.id.week_widget_root,
                context.getString(R.string.widget_week_a11y_root, weekLabel, subText)
            )

            val rowSpecs = listOf(
                WeekDayRowSpec(DayOfWeek.MONDAY, R.id.layout_wk_row_1, R.id.tv_wk_label_1, R.id.tv_wk_day_1, R.id.tv_wk_badge_1),
                WeekDayRowSpec(DayOfWeek.TUESDAY, R.id.layout_wk_row_2, R.id.tv_wk_label_2, R.id.tv_wk_day_2, R.id.tv_wk_badge_2),
                WeekDayRowSpec(DayOfWeek.WEDNESDAY, R.id.layout_wk_row_3, R.id.tv_wk_label_3, R.id.tv_wk_day_3, R.id.tv_wk_badge_3),
                WeekDayRowSpec(DayOfWeek.THURSDAY, R.id.layout_wk_row_4, R.id.tv_wk_label_4, R.id.tv_wk_day_4, R.id.tv_wk_badge_4),
                WeekDayRowSpec(DayOfWeek.FRIDAY, R.id.layout_wk_row_5, R.id.tv_wk_label_5, R.id.tv_wk_day_5, R.id.tv_wk_badge_5),
                WeekDayRowSpec(DayOfWeek.SATURDAY, R.id.layout_wk_row_6, R.id.tv_wk_label_6, R.id.tv_wk_day_6, R.id.tv_wk_badge_6),
                WeekDayRowSpec(DayOfWeek.SUNDAY, R.id.layout_wk_row_7, R.id.tv_wk_label_7, R.id.tv_wk_day_7, R.id.tv_wk_badge_7)
            )

            val largeFont = WidgetDisplayStyle.isLargeFont(context)
            val density = context.resources.displayMetrics.density
            if (largeFont) {
                val rootH = (10 * density).roundToInt()
                val rootV = (6 * density).roundToInt()
                val rowH = (8 * density).roundToInt()
                val rowLabelSp = WidgetDisplayStyle.cappedLargeFontSp(context, 11f, 18f)
                val rowBadgeSp = WidgetDisplayStyle.cappedLargeFontSp(context, 10f, 16f)
                views.setViewPadding(R.id.week_widget_root, rootH, rootV, rootH, rootV)
                views.setViewLayoutMargin(
                    R.id.layout_wk_rows, RemoteViews.MARGIN_TOP,
                    4f, TypedValue.COMPLEX_UNIT_DIP
                )
                views.setTextViewTextSize(
                    R.id.tv_wk_header, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 13f, 20f)
                )
                views.setTextViewTextSize(
                    R.id.tv_wk_sub, TypedValue.COMPLEX_UNIT_SP,
                    WidgetDisplayStyle.cappedLargeFontSp(context, 10.5f, 17f)
                )
                for ((idx, spec) in rowSpecs.withIndex()) {
                    views.setViewPadding(spec.rowContainerId, rowH, 0, rowH, 0)
                    views.setViewLayoutWidth(spec.labelViewId, 72f, TypedValue.COMPLEX_UNIT_DIP)
                    views.setTextViewTextSize(spec.labelViewId, TypedValue.COMPLEX_UNIT_SP, rowLabelSp)
                    views.setTextViewTextSize(spec.summaryViewId, TypedValue.COMPLEX_UNIT_SP, rowLabelSp)
                    views.setTextViewTextSize(spec.badgeViewId, TypedValue.COMPLEX_UNIT_SP, rowBadgeSp)
                    if (idx > 0) {
                        views.setViewLayoutMargin(
                            spec.rowContainerId, RemoteViews.MARGIN_TOP,
                            2f, TypedValue.COMPLEX_UNIT_DIP
                        )
                    }
                }
            } else {
                val rootP = (13 * density).roundToInt()
                val rowH = (10 * density).roundToInt()
                views.setViewPadding(R.id.week_widget_root, rootP, rootP, rootP, rootP)
                views.setViewLayoutMargin(
                    R.id.layout_wk_rows, RemoteViews.MARGIN_TOP,
                    8f, TypedValue.COMPLEX_UNIT_DIP
                )
                val rowLabelPx = WidgetDisplayStyle.xmlTextSizePx(context, 11f)
                val rowBadgePx = WidgetDisplayStyle.xmlTextSizePx(context, 10f)
                val rowMarginTopPx = WidgetDisplayStyle.xmlDimensionPx(context, 3.5f)
                views.setTextViewTextSize(
                    R.id.tv_wk_header, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 13f)
                )
                views.setTextViewTextSize(
                    R.id.tv_wk_sub, TypedValue.COMPLEX_UNIT_PX,
                    WidgetDisplayStyle.xmlTextSizePx(context, 10.5f)
                )
                for ((idx, spec) in rowSpecs.withIndex()) {
                    views.setViewPadding(spec.rowContainerId, rowH, 0, rowH, 0)
                    views.setViewLayoutWidth(spec.labelViewId, 40f, TypedValue.COMPLEX_UNIT_DIP)
                    views.setTextViewTextSize(spec.labelViewId, TypedValue.COMPLEX_UNIT_PX, rowLabelPx)
                    views.setTextViewTextSize(spec.summaryViewId, TypedValue.COMPLEX_UNIT_PX, rowLabelPx)
                    views.setTextViewTextSize(spec.badgeViewId, TypedValue.COMPLEX_UNIT_PX, rowBadgePx)
                    if (idx > 0) {
                        views.setViewLayoutMargin(
                            spec.rowContainerId, RemoteViews.MARGIN_TOP,
                            rowMarginTopPx, TypedValue.COMPLEX_UNIT_PX
                        )
                    }
                }
            }

            val primaryColor = ContextCompat.getColor(context, R.color.wk_widget_primary)
            val secondaryColor = ContextCompat.getColor(context, R.color.wk_widget_secondary)
            val accentColor = WidgetDisplayStyle.resolveAccentTextColor(
                context = context,
                themeAccentArgb = snapshot.themeAccentArgb,
                fallbackAccentColorRes = R.color.wk_widget_accent
            )
            views.setTextColor(R.id.tv_wk_sub, accentColor)

            val byWeekday = snapshot.weekOccurrences.entries.associate { (date, list) ->
                date.dayOfWeek to (date to list)
            }
            val hasWeekendClasses = byWeekday[DayOfWeek.SATURDAY]?.second.orEmpty().isNotEmpty() ||
                byWeekday[DayOfWeek.SUNDAY]?.second.orEmpty().isNotEmpty()

            for (spec in rowSpecs) {
                val pair = byWeekday[spec.weekday]
                val occurrences = pair?.second.orEmpty().sortedBy { it.startPeriod }
                if (spec.weekday.value >= 6 && !hasWeekendClasses) {
                    views.setViewVisibility(spec.rowContainerId, View.GONE)
                    continue
                }
                views.setViewVisibility(spec.rowContainerId, View.VISIBLE)
                val isToday = pair?.first == day.date || spec.weekday == day.date.dayOfWeek
                val weekdayText = spec.weekday.ChineseLabel
                val dayLabel = if (isToday) "● $weekdayText" else weekdayText
                val a11yDayLabel = if (isToday) {
                    context.getString(R.string.widget_week_a11y_day_label_today, weekdayText)
                } else {
                    context.getString(R.string.widget_week_a11y_day_label, weekdayText)
                }
                val summary = if (occurrences.isEmpty()) {
                    "无课"
                } else {
                    occurrences.joinToString("  ·  ") { occ ->
                        val shortName = if (snapshot.config.privacyMode) "课程" else occ.courseName.take(10)
                        val compactRoom = WidgetRoomFormatter.formatCompactRoom(occ.rawRoom, snapshot.config.privacyMode)
                        "${occ.startPeriod}-${occ.endPeriod} $shortName @$compactRoom"
                    }
                }
                val a11ySummary = if (occurrences.isEmpty()) {
                    context.getString(R.string.widget_week_a11y_row_empty, a11yDayLabel)
                } else {
                    val spokenCourses = occurrences.joinToString("；") { occ ->
                        val name = if (snapshot.config.privacyMode) "课程" else occ.courseName
                        val fullRoom = WidgetRoomFormatter.formatFullRoom(occ.rawRoom, snapshot.config.privacyMode)
                        "第${occ.startPeriod}至${occ.endPeriod}节 $name 地点 $fullRoom"
                    }
                    context.getString(R.string.widget_week_a11y_row_courses, a11yDayLabel, occurrences.size, spokenCourses)
                }
                val badgeText = if (occurrences.isEmpty()) "无课" else "${occurrences.size}节"

                views.setInt(
                    spec.rowContainerId,
                    "setBackgroundResource",
                    if (isToday) R.drawable.bg_week_row_today else R.drawable.bg_week_row
                )
                views.setTextViewText(spec.labelViewId, dayLabel)
                views.setTextColor(spec.labelViewId, if (isToday) accentColor else secondaryColor)
                views.setContentDescription(spec.labelViewId, a11yDayLabel)

                views.setTextViewText(spec.summaryViewId, summary)
                views.setTextColor(
                    spec.summaryViewId,
                    when {
                        isToday -> accentColor
                        occurrences.isEmpty() -> secondaryColor
                        else -> primaryColor
                    }
                )

                views.setTextViewText(spec.badgeViewId, badgeText)
                views.setTextColor(
                    spec.badgeViewId,
                    if (isToday || occurrences.isNotEmpty()) accentColor else secondaryColor
                )
                views.setContentDescription(
                    spec.badgeViewId,
                    context.getString(R.string.widget_week_a11y_badge, badgeText)
                )
                views.setContentDescription(spec.rowContainerId, a11ySummary)
            }

            val launchIntent = WidgetRefreshCoordinator.createMainActivityLaunchIntent(context).apply {
                WidgetRefreshCoordinator.stampIntent(this, snapshot, appWidgetId, "open")
                putExtra(WidgetRefreshCoordinator.EXTRA_NAVIGATE_TAB, "timetable")
            }
            val pi = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.week_widget_root, pi)

            if (!WidgetRefreshCoordinator.publishIfCurrent(context, appWidgetId, snapshot, views)) return
        }
    }
}
