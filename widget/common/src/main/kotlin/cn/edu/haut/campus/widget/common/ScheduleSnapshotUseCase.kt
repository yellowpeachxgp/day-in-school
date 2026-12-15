package cn.edu.haut.campus.widget.common

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.TypedValue
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.DirectScheduleData
import android.widget.RemoteViews
import android.net.Uri
import cn.edu.haut.campus.core.domain.ScheduleEngine
import cn.edu.haut.campus.core.domain.TimelineScheduleAdapter
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.model.CampusDeepLinkContract
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.core.model.ClassStatus
import cn.edu.haut.campus.core.model.DayTimelineSnapshot
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.WidgetInstanceConfig
import cn.edu.haut.campus.core.model.WidgetType
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlin.math.roundToInt

data class WidgetScheduleSnapshot(
    val profileId: String,
    val generation: Long,
    val daySnapshot: DayTimelineSnapshot,
    val weekOccurrences: Map<LocalDate, List<ClassOccurrence>>,
    val config: WidgetInstanceConfig,
    val hasImportedCourses: Boolean,
    val chronometerTargetElapsedRealtime: Long?,
    val themeAccentArgb: Int = 0xFF053968.toInt()
)

object WidgetRoomFormatter {
    private val BUILDING_SPACE_REGEX = Regex("""^(\d+号教学楼|钟楼报告厅|钟楼|工业中心|实验楼|体育馆)(\d+[A-Za-z0-9\-]*)$""")
    private val COMPACT_BUILDING_REGEX = Regex("""^(\d+)号教学楼(\d+[A-Za-z0-9\-]*)$""")

    /**
     * 去除冗余校区前缀并保留完整「楼宇 + 教室号」，确保小组件中教室信息完整清晰、绝不丢失楼号或房间号。
     */
    fun formatFullRoom(rawRoom: String, privacyMode: Boolean = false): String {
        if (privacyMode) return "地点已隐藏"
        val cleaned = rawRoom
            .replace("河南工业大学", "")
            .replace("莲花街校区", "")
            .replace("莲花街", "")
            .trim()
        if (cleaned.isEmpty()) return "待定教室"
        val match = BUILDING_SPACE_REGEX.matchEntire(cleaned)
        return if (match != null) {
            "${match.groupValues[1]} ${match.groupValues[2]}"
        } else {
            cleaned
        }
    }

    /**
     * 紧凑教室名（用于周课表多课并列场景）：如「莲花街校区5号教学楼5204」->「5教5204」，完整保留楼号与房间号。
     */
    fun formatCompactRoom(rawRoom: String, privacyMode: Boolean = false): String {
        if (privacyMode) return "校区"
        val cleaned = rawRoom
            .replace("河南工业大学", "")
            .replace("莲花街校区", "")
            .replace("莲花街", "")
            .trim()
        if (cleaned.isEmpty()) return "待定"
        val match = COMPACT_BUILDING_REGEX.matchEntire(cleaned)
        if (match != null) {
            return "${match.groupValues[1]}教${match.groupValues[2]}"
        }
        return cleaned
            .replace("号教学楼", "教")
            .replace("教学楼", "教")
            .replace("报告厅", "")
    }
}

object ScheduleSnapshotUseCase {

    suspend fun loadForWidget(
        context: Context,
        appWidgetId: Int,
        defaultType: WidgetType,
        now: ZonedDateTime = ZonedDateTime.now(HAUT_ZONE_ID)
    ): WidgetScheduleSnapshot? {
        val coordinator = AccountSessionCoordinator.getInstance(context)
        runCatching { coordinator.initialize() }.getOrElse { return null }
        val active = coordinator.currentSnapshot() ?: return null
        val repository = active.repository
        // W1-05 收尾：课表链读取绕过 CampusRepository 外观，直连拆分后的 Repository
        // （与外观委托目标完全一致，行为不变）。
        val config = repository.campusServicesRepository.getWidgetConfigOrDefault(appWidgetId, defaultType)
        val themeAccentArgb = runCatching { repository.campusServicesRepository.getActiveThemeAccentArgb() }.getOrDefault(0xFF053968.toInt())
        val data = repository.timetableRepository.getDirectScheduleDataSnapshot()
        return composeWidgetSnapshot(
            data = data,
            config = config,
            themeAccentArgb = themeAccentArgb,
            profileId = active.profileId,
            generation = active.generation,
            now = now
        )
    }

    /**
     * 课表链纯组装接缝（测试可注入，绝不另起第二口径）：直连课表数据快照 →
     * 日时间轴 + 当前教学周整周排课 + Chronometer 倒计时基准 + 导入标记。
     * [elapsedRealtime] 为 SystemClock.elapsedRealtime() 的注入点，默认实钟。
     *
     * W1-05 切片三：日时间轴（含下一课前瞻扫描）与整周排课统一经 Timeline 投影读取
     * （[TimelineScheduleAdapter]），与 Today/Timetable 共用同一展开内核；UNCERTAIN/INVALID
     * 证据的事件只保留单调排序锚点，hasResolvedTime=false，绝不伪造精确时间或倒计时。
     */
    internal fun composeWidgetSnapshot(
        data: DirectScheduleData,
        config: WidgetInstanceConfig,
        themeAccentArgb: Int,
        profileId: String,
        generation: Long,
        now: ZonedDateTime,
        elapsedRealtime: Long = SystemClock.elapsedRealtime()
    ): WidgetScheduleSnapshot {
        val today = now.toLocalDate()

        val daySnapshot = ScheduleEngine.buildDayTimelineSnapshot(
            date = today,
            now = now,
            term = data.term,
            courses = data.courses,
            rules = data.rules,
            periodTimes = data.periodTimes,
            calendarOverrides = data.calendarOverrides,
            occurrenceOverrides = data.occurrenceOverrides,
            buildings = data.buildings,
            occurrenceResolver = data.term?.let { activeTerm ->
                TimelineScheduleAdapter.occurrenceResolver(
                    term = activeTerm,
                    courses = data.courses,
                    rules = data.rules,
                    periodTimes = data.periodTimes,
                    calendarOverrides = data.calendarOverrides,
                    occurrenceOverrides = data.occurrenceOverrides,
                    buildings = data.buildings
                )
            }
        )

        val currentWeekNo = daySnapshot.teachingWeek ?: 1
        val activeTerm = data.term
        val weekOccurrences = if (activeTerm != null) {
            TimelineScheduleAdapter.resolveOccurrencesForTeachingWeek(
                teachingWeek = currentWeekNo,
                term = activeTerm,
                courses = data.courses,
                rules = data.rules,
                periodTimes = data.periodTimes,
                calendarOverrides = data.calendarOverrides,
                occurrenceOverrides = data.occurrenceOverrides,
                buildings = data.buildings
            )
        } else {
            emptyMap()
        }

        // 计算基于 SystemClock.elapsedRealtime() 的 Chronometer 目标基准时间（若缺少作息时间定义则禁止伪造倒计时）
        val activeOrNext = daySnapshot.activeOrNextClass
        val chronometerBase = if (activeOrNext != null && activeOrNext.occurrence.hasResolvedTime) {
            val targetTime = when (activeOrNext.status) {
                ClassStatus.UPCOMING -> activeOrNext.occurrence.startTime
                ClassStatus.IN_PROGRESS -> activeOrNext.occurrence.endTime
                ClassStatus.FINISHED -> null
            }
            if (targetTime != null) {
                val deltaMillis = Duration.between(now.toLocalTime(), targetTime).toMillis()
                if (deltaMillis > 0) {
                    elapsedRealtime + deltaMillis
                } else null
            } else null
        } else null

        val activeTermId = data.term?.id
        val hasTermCourses = if (!activeTermId.isNullOrBlank()) {
            data.rules.any { it.termId == activeTermId }
        } else {
            data.rules.isNotEmpty()
        }

        return WidgetScheduleSnapshot(
            profileId = profileId,
            generation = generation,
            daySnapshot = daySnapshot,
            weekOccurrences = weekOccurrences,
            config = config,
            hasImportedCourses = hasTermCourses,
            chronometerTargetElapsedRealtime = chronometerBase,
            themeAccentArgb = themeAccentArgb
        )
    }

    /**
     * 计算下一次课程开始或结束的边界时刻，用于设置非精确 AlarmManager 窗口刷新。
     */
    fun findNextBoundaryEpochMillis(
        daySnapshot: DayTimelineSnapshot,
        now: ZonedDateTime = ZonedDateTime.now(HAUT_ZONE_ID)
    ): Long? {
        val nowTime = now.toLocalTime()
        val candidateTimes = daySnapshot.items
            .filter { it.occurrence.hasResolvedTime }
            .flatMap { listOf(it.occurrence.startTime, it.occurrence.endTime) }
            .filter { it.isAfter(nowTime) }
            .sorted()

        val nextBoundaryLocalTime = candidateTimes.firstOrNull() ?: return null
        return now.with(nextBoundaryLocalTime).toInstant().toEpochMilli()
    }
}

object WidgetRefreshCoordinator {
    const val ACTION_REFRESH_ALL_WIDGETS = "cn.edu.haut.campus.action.REFRESH_ALL_WIDGETS"
    const val EXTRA_NAVIGATE_TAB = CampusDeepLinkContract.EXTRA_NAVIGATE_TAB
    const val EXTRA_COURSE_ID = CampusDeepLinkContract.EXTRA_COURSE_ID
    const val EXTRA_RAW_ROOM = CampusDeepLinkContract.EXTRA_RAW_ROOM
    const val EXTRA_PROFILE_ID = CampusDeepLinkContract.EXTRA_PROFILE_ID
    const val EXTRA_GENERATION = CampusDeepLinkContract.EXTRA_GENERATION

    const val PROVIDER_NEXT_CLASS_2X2 = "cn.edu.haut.campus.widget.nextclass.NextClassAppWidgetProvider"
    const val PROVIDER_TODAY_4X2 = "cn.edu.haut.campus.widget.today.TodayAppWidgetProvider"
    const val PROVIDER_PARCEL_4X2 = "cn.edu.haut.campus.widget.today.ParcelAppWidgetProvider"
    const val PROVIDER_TIMELINE_4X4 = "cn.edu.haut.campus.widget.timeline.TimelineAppWidgetProvider"
    const val PROVIDER_WEEK_4X4 = "cn.edu.haut.campus.widget.week.WeekAppWidgetProvider"

    fun requestPinAppWidget(context: Context, providerClassName: String): Boolean {
        return runCatching {
            val mgr = AppWidgetManager.getInstance(context)
            if (!mgr.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context.packageName, providerClassName)
            mgr.requestPinAppWidget(provider, null, null)
        }.getOrDefault(false)
    }

    const val MAIN_ACTIVITY_CLASS_NAME = "cn.edu.haut.campus.MainActivity"

    /**
     * 构造直达 `MainActivity` 本体的显式启动 Intent，避免依赖 `getLaunchIntentForPackage` 指向后续可能被切换禁用的桌面图标 `<activity-alias>`，
     * 确保切换二次元猫娘/工大钟楼桌面图标后所有已固定桌面小组件点击永久有效（#18）。
     */
    fun createMainActivityLaunchIntent(context: Context): Intent {
        return Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(context.packageName, MAIN_ACTIVITY_CLASS_NAME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
    }

    fun stampIntent(intent: Intent, snapshot: WidgetScheduleSnapshot, widgetId: Int, action: String) {
        intent.data = Uri.Builder().scheme(CampusDeepLinkContract.SCHEME).authority(CampusDeepLinkContract.HOST_WIDGET)
            .appendPath(snapshot.profileId).appendPath(snapshot.generation.toString())
            .appendPath(widgetId.toString()).appendPath(action).build()
        intent.putExtra(EXTRA_PROFILE_ID, snapshot.profileId)
        intent.putExtra(EXTRA_GENERATION, snapshot.generation)
    }

    suspend fun publishIfCurrent(
        context: Context,
        widgetId: Int,
        snapshot: WidgetScheduleSnapshot,
        views: RemoteViews,
        parcelCloudGeneration: Long? = null
    ): Boolean = AccountSessionCoordinator.getInstance(context).withActiveSession(
        snapshot.profileId, snapshot.generation
    ) { active ->
        val manager = AppWidgetManager.getInstance(context)
        if (parcelCloudGeneration != null) {
            // 只接受完整提交的世代。待恢复的身份带有额外标记，即使世代数字相同也不能发布。
            val expected = CloudLoginScope(snapshot.profileId, snapshot.generation, parcelCloudGeneration)
            active.repository.cloudIdentityRepository.withCurrentCloudLoginScope(expected) {
                // 保持会话、擦除和云身份屏障直到桌面接收更新，避免复核后换号。
                manager.updateAppWidget(widgetId, views)
            }
        } else {
            if (snapshot.config.widgetType == WidgetType.PARCEL_4X2) return@withActiveSession false
            manager.updateAppWidget(widgetId, views)
            true
        }
    } ?: false

    fun showSwitching(context: Context, ids: IntArray) {
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_account_switching)
        views.setContentDescription(
            R.id.widget_switching_root,
            context.getString(R.string.widget_a11y_switching_root)
        )
        val density = context.resources.displayMetrics.density
        if (WidgetDisplayStyle.isLargeFont(context)) {
            val padPx = (10 * density).roundToInt()
            views.setViewPadding(R.id.widget_switching_root, padPx, padPx, padPx, padPx)
            views.setTextViewTextSize(
                R.id.tv_widget_switching_message,
                TypedValue.COMPLEX_UNIT_SP,
                WidgetDisplayStyle.cappedLargeFontSp(context, baseSp = 15f, maxRenderedDp = 21f)
            )
        } else {
            val padPx = (14 * density).roundToInt()
            views.setViewPadding(R.id.widget_switching_root, padPx, padPx, padPx, padPx)
            views.setTextViewTextSize(
                R.id.tv_widget_switching_message,
                TypedValue.COMPLEX_UNIT_PX,
                WidgetDisplayStyle.xmlTextSizePx(context, 15f)
            )
        }
        val launchIntent = createMainActivityLaunchIntent(context)
        val pi = PendingIntent.getActivity(
            context,
            9900 + ids.first(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_switching_root, pi)
        AppWidgetManager.getInstance(context).updateAppWidget(ids, views)
    }

    fun clearForAccountSwitch(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        for (provider in registeredProviderClasses) {
            showSwitching(context, manager.getAppWidgetIds(ComponentName(context, provider)))
            val pending = PendingIntent.getBroadcast(context, 2026,
                Intent(context, provider).setAction(ACTION_REFRESH_ALL_WIDGETS),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pending != null) { alarms?.cancel(pending); pending.cancel() }
        }
    }

    private val registeredProviderClasses = mutableSetOf<Class<*>>()

    fun registerWidgetProviders(vararg classes: Class<*>) {
        registeredProviderClasses.addAll(classes)
    }

    fun requestImmediateRefreshAll(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        for (providerClass in registeredProviderClasses) {
            val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, providerClass))
            if (ids.isNotEmpty()) {
                val intent = Intent(context, providerClass).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(intent)
            }
        }
    }

    /**
     * 使用非精确闹钟（AlarmManager.setWindow）在下一节课开始/结束节点请求刷新，
     * 不依赖精确闹钟权限，优雅接受系统 Doze 延迟。
     */
    fun scheduleNextBoundaryRefresh(
        context: Context,
        daySnapshot: DayTimelineSnapshot,
        receiverClass: Class<*>
    ) {
        val triggerAtMillis = ScheduleSnapshotUseCase.findNextBoundaryEpochMillis(daySnapshot) ?: return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, receiverClass).apply {
            action = ACTION_REFRESH_ALL_WIDGETS
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            2026,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            // 5 分钟弹性窗口的非精确唤醒，无需 SCHEDULE_EXACT_ALARM 权限
            alarmManager.setWindow(
                AlarmManager.RTC,
                triggerAtMillis,
                5 * 60 * 1000L,
                pendingIntent
            )
        }
    }
}
