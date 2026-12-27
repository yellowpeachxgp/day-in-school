package cn.edu.haut.campus

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.academic.GitHubReleaseUpdater
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.ProfileDataWipePhase
import cn.edu.haut.campus.core.database.ProfileDataWipeState
import cn.edu.haut.campus.core.database.contentPackIdentityEpoch
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.facility.FacilityDirectory
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.ReminderNotificationFactory
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusDeliveryTracker
import cn.edu.haut.campus.core.reminder.focus.FocusNotificationFactory
import cn.edu.haut.campus.feature.automation.AutomationRoute
import cn.edu.haut.campus.feature.dorm.DormRoute
import cn.edu.haut.campus.feature.facilityradar.FacilityRadarRoute
import cn.edu.haut.campus.feature.facilityradar.state.FacilityMapTarget
import cn.edu.haut.campus.feature.grades.GradesScreen
import cn.edu.haut.campus.feature.importer.ImporterScreen
import cn.edu.haut.campus.feature.inbox.InboxRoute
import cn.edu.haut.campus.feature.map.CampusMapScreen
import cn.edu.haut.campus.feature.map.state.verifiedMapBuildingRef
import cn.edu.haut.campus.feature.opportunities.OpportunitiesRoute
import cn.edu.haut.campus.feature.procedures.ProceduresRoute
import cn.edu.haut.campus.feature.knowledge.CourseOriginalRoute
import cn.edu.haut.campus.feature.knowledge.CourseSpaceRoute
import cn.edu.haut.campus.feature.search.GlobalSearchRoute
import cn.edu.haut.campus.feature.search.state.GlobalSearchInputs
import cn.edu.haut.campus.feature.selectionsandbox.CourseSandboxRoute
import cn.edu.haut.campus.feature.settings.CampusCommunityScreen
import cn.edu.haut.campus.feature.settings.CampusMomentsScreen
import cn.edu.haut.campus.feature.settings.DormElectricityScreen
import cn.edu.haut.campus.feature.settings.EmptyClassroomScreen
import cn.edu.haut.campus.feature.settings.LibraryCatalogScreen
import cn.edu.haut.campus.feature.settings.LibrarySeatBookingScreen
import cn.edu.haut.campus.feature.settings.ParcelHubScreen
import cn.edu.haut.campus.feature.settings.SchoolCenterScreen
import cn.edu.haut.campus.feature.settings.SettingsScreen
import cn.edu.haut.campus.feature.settings.StudyFocusScreen
import cn.edu.haut.campus.feature.settings.XPeachCloudAccountScreen
import cn.edu.haut.campus.feature.settings.ai.AiServiceRoute
import cn.edu.haut.campus.feature.settings.cloud.ui.CloudBrowserLogin
import cn.edu.haut.campus.feature.teamtime.TeamTimeRoute
import cn.edu.haut.campus.feature.timetable.TimetableScreen
import cn.edu.haut.campus.feature.today.TodayScreen
import cn.edu.haut.campus.ui.AccountSessionStatusScreen
import cn.edu.haut.campus.ui.CampusShellBottomDockHost
import cn.edu.haut.campus.ui.CampusShellOverlayHost
import cn.edu.haut.campus.ui.TimetableCourseSandboxChip
import cn.edu.haut.campus.ui.campusRootTransitionSpec
import cn.edu.haut.campus.ui.campusTabTransitionSpec
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class PrimaryBottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    TODAY("today", "今天", Icons.Default.Schedule),
    TIMETABLE("timetable", "课表", Icons.Default.CalendarViewWeek),
    GRADES("grades", "学业", Icons.Default.Assessment),
    CAMPUS("map", "校园", Icons.Default.Map),
    PROFILE("profile", "我的", Icons.Default.Person);

    val dockTestTag: String get() = "bottom_dock_tab_$route"
}

class MainActivity : ComponentActivity() {

    private var deepLinkTab by mutableStateOf<String?>(null)
    private var deepLinkRoomQuery by mutableStateOf<String?>(null)
    private var deepLinkOverlayRoute by mutableStateOf<String?>(null)
    private var cloudBrowserCallback by mutableStateOf<CloudBrowserLogin.Callback?>(null)
    private var pendingAccountIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CloudBrowserLogin.attach(applicationContext)
        lifecycleScope.launch { CloudBrowserLogin.restorePending() }
        pendingAccountIntent = intent?.let(::Intent)?.takeUnless(::consumeCloudCallbackIntent)
        val sessions = AccountSessionCoordinator.getInstance(applicationContext)

        setContent { AccountSessionContent(sessions) }
    }

    @Composable
    private fun AccountSessionContent(sessions: AccountSessionCoordinator) {
        val sessionState by sessions.states.collectAsState()
        LaunchedEffect(sessions) {
            runCatching { sessions.initialize() }
        }
        when (val state = sessionState) {
            is AccountSessionState.Ready -> key(state.active.profileId, state.active.generation) {
                ProfileWipeGate(state, sessions)
            }
            else -> {
                SideEffect {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    if (state is AccountSessionState.Switching) {
                        deepLinkTab = null
                        deepLinkRoomQuery = null
                        deepLinkOverlayRoute = null
                        cloudBrowserCallback = null
                    }
                }
                HautCampusTheme {
                    AccountSessionStatusScreen(
                        message = when (state) {
                            is AccountSessionState.Failure -> state.message
                            is AccountSessionState.Switching -> stringResource(R.string.cis_shell_switching_account)
                            else -> stringResource(R.string.cis_shell_preparing_data)
                        },
                        onRetry = if (state is AccountSessionState.Failure) {
                            { lifecycleScope.launch { runCatching { sessions.initialize() } }; Unit }
                        } else null
                    )
                }
            }
        }
    }

    @Composable
    private fun ProfileWipeGate(state: AccountSessionState.Ready, sessions: AccountSessionCoordinator) {
        val active = state.active
        val wipe by active.repository.profileDataWiper.wipeState.collectAsState()
        // 只保留已挂载页面的读取世代，让设置页发起的清除有机会执行完毕。
        val mounted = remember(state) { mutableStateOf<ProfileDataWipeState?>(null) }
        val access = when {
            wipe.allowsAccess -> wipe
            wipe.phase == ProfileDataWipePhase.WIPING -> mounted.value
            else -> null
        }
        if (access != null) {
            ActiveProfileContent(state, sessions, access) { mounted.value = if (it) access else null }
        } else {
            SideEffect {
                mounted.value = null
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                pendingAccountIntent = null
                deepLinkTab = null
                deepLinkRoomQuery = null
                deepLinkOverlayRoute = null
                cloudBrowserCallback = null
            }
            HautCampusTheme {
                ProfileWipeRecoveryScreen(wipe) { generation ->
                    retryProfileWipe(sessions, active, generation)
                }
            }
        }
    }

    private fun retryProfileWipe(sessions: AccountSessionCoordinator, active: ActiveSession, generation: Long) {
        lifecycleScope.launch {
            val current = (sessions.states.value as? AccountSessionState.Ready)?.active
            if (current === active) {
                try {
                    active.repository.profileDataWiper.retryPendingWipe(generation)
                } catch (_: IOException) {
                    // 失败已由擦除器登记，保持本页可重试。
                }
            }
        }
    }

    private class PreferenceRead {
        var value by mutableStateOf<AppPreferencesState?>(null)
        var failed by mutableStateOf(false)
    }

    @Composable
    private fun ActiveProfileContent(
        state: AccountSessionState.Ready,
        sessions: AccountSessionCoordinator,
        access: ProfileDataWipeState,
        onMounted: (Boolean) -> Unit
    ) {
        val active = state.active
        var current by remember(state, access) { mutableStateOf(PreferenceRead()) }
        val read = current
        fun isCurrent() = current === read && sessions.currentSnapshot() === active &&
            active.repository.profileDataWiper.wipeState.value == access

        LaunchedEffect(read) {
            if (!isCurrent()) return@LaunchedEffect
            try {
                active.repository.campusServicesRepository.preferencesFlow.collect { prefs ->
                    if (isCurrent()) read.value = prefs
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (isCurrent()) {
                    read.value = null
                    read.failed = true
                }
            }
        }
        val readyPrefs = read.value
        SideEffect {
            onMounted(readyPrefs != null)
            if (readyPrefs == null) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        LaunchedEffect(active.profileId, active.generation) {
            pendingAccountIntent?.let { pending ->
                extractWidgetIntent(pending, active)
                pendingAccountIntent = null
            }
            FocusCoordinator.getInstance(applicationContext).restoreOrCompleteActiveSessionAsync()
        }
        if (readyPrefs == null) {
            HautCampusTheme {
                AccountSessionStatusScreen(
                    message = stringResource(
                        if (read.failed) R.string.cis_shell_preferences_failed else R.string.cis_shell_loading_preferences
                    ),
                    onRetry = if (read.failed) {
                        { if (isCurrent()) current = PreferenceRead() }
                    } else null
                )
            }
        } else {
            HautCampusTheme(
                themeMode = readyPrefs.themeMode,
                uiDesignStyleKey = readyPrefs.uiDesignStyle,
                xiaxia = readyPrefs.xiaxia,
                dynamicColor = readyPrefs.useDynamicColor,
                themePaletteKey = readyPrefs.themePaletteKey,
                customSeedArgb = readyPrefs.customThemeSeedArgb,
                customWallpaperPath = readyPrefs.customWallpaperPath,
                wallpaperAlpha = readyPrefs.wallpaperAlpha,
                wallpaperBlurDp = readyPrefs.wallpaperBlurDp,
                wallpaperCardAlpha = readyPrefs.wallpaperCardAlpha
            ) {
                HautCampusRootApp(
                    repository = active.repository,
                    prefs = readyPrefs,
                    readySession = state,
                    sessions = sessions,
                    onSwitchProfile = { profileId ->
                        pendingAccountIntent = null
                        deepLinkTab = null
                        deepLinkRoomQuery = null
                        deepLinkOverlayRoute = null
                        cloudBrowserCallback = null
                        lifecycleScope.launch { runCatching { sessions.switchProfile(profileId) } }
                    },
                    externalTabRequest = deepLinkTab,
                    externalRoomQuery = deepLinkRoomQuery,
                    externalOverlayRequest = deepLinkOverlayRoute,
                    externalCloudBrowserCallback = cloudBrowserCallback,
                    onConsumeCloudBrowserCallback = { callback ->
                        if (cloudBrowserCallback === callback) cloudBrowserCallback = null
                    },
                    onConsumeExternalRequest = {
                        deepLinkTab = null
                        deepLinkRoomQuery = null
                        deepLinkOverlayRoute = null
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        FocusDeliveryTracker.isAppInForeground = true
        if (AccountSessionCoordinator.getInstance(applicationContext).currentSnapshot() != null) {
            FocusCoordinator.getInstance(applicationContext).restoreOrCompleteActiveSessionAsync()
        }
    }

    override fun onPause() {
        FocusDeliveryTracker.isAppInForeground = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (consumeCloudCallbackIntent(intent)) return
        val active = AccountSessionCoordinator.getInstance(applicationContext).currentSnapshot()
        if (active == null) pendingAccountIntent = Intent(intent) else extractWidgetIntent(intent, active)
    }

    private fun consumeCloudCallbackIntent(intent: Intent): Boolean {
        val callback = CloudBrowserLogin.parseCallback(intent.dataString) ?: return false
        intent.data = null
        lifecycleScope.launch {
            CloudBrowserLogin.stageCallback(callback) {
                cloudBrowserCallback = it
                pendingAccountIntent = null
            }
        }
        return true
    }

    private fun extractWidgetIntent(intent: Intent?, active: ActiveSession) {
        if (intent == null) return
        if (!intent.dataString.isNullOrBlank()) intent.data = null
        val hasWidgetNavExtras = intent.hasExtra(WidgetRefreshCoordinator.EXTRA_NAVIGATE_TAB) ||
            intent.hasExtra(WidgetRefreshCoordinator.EXTRA_RAW_ROOM)
        val hasAccountScopedAction = intent.hasExtra(WidgetRefreshCoordinator.EXTRA_PROFILE_ID) ||
            hasWidgetNavExtras ||
            intent.hasExtra(ReminderNotificationFactory.EXTRA_REMINDER_NAV_ACTION) ||
            intent.hasExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE)
        if (!hasAccountScopedAction) {
            pendingAccountIntent = null
            return
        }
        val accountScope = AccountBackgroundScope.read(intent)
        val widgetProfile = intent.getStringExtra(WidgetRefreshCoordinator.EXTRA_PROFILE_ID)
        val widgetGeneration = intent.getLongExtra(WidgetRefreshCoordinator.EXTRA_GENERATION, -1L)
        val widgetScopeValid = widgetProfile != null &&
            widgetProfile == active.profileId && widgetGeneration == active.generation
        val accountScopeValid = accountScope?.matches(active) == true
        val hasWidgetScope = widgetProfile != null || hasWidgetNavExtras
        val requiresAccountScope = intent.hasExtra(ReminderNotificationFactory.EXTRA_REMINDER_NAV_ACTION) ||
            intent.hasExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE)
        if ((hasWidgetScope && !widgetScopeValid && !accountScopeValid) || (requiresAccountScope && !accountScopeValid)) {
            pendingAccountIntent = null
            return
        }

        val overlayRoute = intent.getStringExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE)
        if (!overlayRoute.isNullOrBlank()) {
            deepLinkOverlayRoute = overlayRoute
        }
        val tab = intent.getStringExtra(WidgetRefreshCoordinator.EXTRA_NAVIGATE_TAB)
        val room = intent.getStringExtra(WidgetRefreshCoordinator.EXTRA_RAW_ROOM)
        if (!tab.isNullOrBlank()) {
            if (tab in setOf(
                    "parcel_hub",
                    "importer",
                    "library_seats",
                    "electricity",
                    "library_catalog",
                    "focus",
                    "empty_classrooms",
                    "community",
                    "dorm",
                    "xpeach_cloud",
                    "school_center",
                    "automation",
                    "knowledge_qa",
                    "inbox",
                    "opportunities",
                    "procedures",
                    "global_search"
                )
            ) {
                deepLinkOverlayRoute = tab
            } else {
                deepLinkTab = tab
            }
        }
        if (!room.isNullOrBlank()) {
            deepLinkRoomQuery = room
        }

        val reminderNavAction = intent.getStringExtra(ReminderNotificationFactory.EXTRA_REMINDER_NAV_ACTION)
        if (!reminderNavAction.isNullOrBlank()) {
            val reminderRoom = intent.getStringExtra(ReminderNotificationFactory.EXTRA_REMINDER_ROOM_TEXT)
                ?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra(ReminderNotificationFactory.EXTRA_REMINDER_BUILDING_ID)
            when (reminderNavAction) {
                ReminderNotificationFactory.NAV_ACTION_OPEN_MAP -> {
                    deepLinkTab = PrimaryBottomTab.CAMPUS.route
                    if (!reminderRoom.isNullOrBlank()) {
                        deepLinkRoomQuery = reminderRoom
                    }
                }
                ReminderNotificationFactory.NAV_ACTION_OPEN_EXAMS -> {
                    deepLinkTab = PrimaryBottomTab.GRADES.route
                }
                ReminderNotificationFactory.NAV_ACTION_OPEN_TODAY -> {
                    deepLinkTab = PrimaryBottomTab.TODAY.route
                }
            }
            val reminderTaskId = intent.getStringExtra(ReminderNotificationFactory.EXTRA_REMINDER_TASK_ID)
            if (!reminderTaskId.isNullOrBlank() && accountScopeValid) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    ReminderCoordinator.getInstance(applicationContext).dismissTask(
                        taskId = reminderTaskId,
                        expectedGeneration = null
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProfileWipeRecoveryScreen(wipe: ProfileDataWipeState, retry: (Long) -> Unit) {
    val busy = wipe.phase == ProfileDataWipePhase.WIPING
    AccountSessionStatusScreen(
        message = stringResource(if (busy) R.string.cis_profile_wipe_busy else R.string.cis_profile_wipe_pending),
        onRetry = if (busy) null else ({ retry(wipe.generation) })
    )
}

@Composable
fun HautCampusRootApp(
    repository: CampusRepository,
    prefs: AppPreferencesState,
    readySession: AccountSessionState.Ready,
    sessions: AccountSessionCoordinator,
    onSwitchProfile: (String) -> Unit,
    externalTabRequest: String?,
    externalRoomQuery: String?,
    externalOverlayRequest: String? = null,
    externalCloudBrowserCallback: CloudBrowserLogin.Callback? = null,
    onConsumeCloudBrowserCallback: (CloudBrowserLogin.Callback) -> Unit = {},
    onConsumeExternalRequest: () -> Unit
) {
    val activeSession = readySession.active
    var currentTab by rememberSaveable(activeSession.profileId, activeSession.generation) {
        mutableStateOf(PrimaryBottomTab.TODAY)
    }
    var overlayScreen by rememberSaveable(activeSession.profileId, activeSession.generation) {
        mutableStateOf<String?>(null)
    }
    var searchReturn by remember(activeSession.profileId, activeSession.generation) {
        mutableStateOf<Pair<PrimaryBottomTab, GlobalSearchInputs>?>(null)
    }
    fun closeGlobalSearch() {
        searchReturn?.let { currentTab = it.first }
        searchReturn = null
        overlayScreen = null
    }
    var communityInitialTab by rememberSaveable(activeSession.profileId, activeSession.generation) {
        mutableIntStateOf(0)
    }
    var librarySeatsInitialViewMode by rememberSaveable(activeSession.profileId, activeSession.generation) {
        mutableIntStateOf(1)
    }
    var mapRoomQuery by rememberSaveable(activeSession.profileId, activeSession.generation) {
        mutableStateOf<String?>(null)
    }
    var tabResetCounter by remember(activeSession.profileId, activeSession.generation) { mutableIntStateOf(0) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val isHautCampus = activeSession.school.id == SchoolDirectory.HAUT_SCHOOL_ID
    val reducedMotion = XPeachTheme.reducedMotion

    // 启动自动检测 GitHub Release 最新版本状态
    var detectedUpdateRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var hasCheckedStartupRelease by rememberSaveable(activeSession.profileId, activeSession.generation) {
        mutableStateOf(false)
    }
    var isDownloadingStartupApk by remember { mutableStateOf(false) }
    var startupDownloadProgress by remember { mutableStateOf(0f) }
    var startupDownloadStatusText by remember { mutableStateOf<String?>(null) }
    var downloadedStartupApkFile by remember { mutableStateOf<File?>(null) }

    // 打开应用时若已绑定教务凭据且开启了自动同步，后台自动静默更新最新课表、期初/期中/期末考试与成绩
    val wipe by repository.profileDataWiper.wipeState.collectAsState()
    LaunchedEffect(wipe.allowsAccess, prefs.hasCompletedOnboarding, prefs.autoSyncEnabled, prefs.hasSavedCredentials) {
        if (wipe.allowsAccess && isHautCampus && prefs.hasCompletedOnboarding && prefs.autoSyncEnabled && prefs.hasSavedCredentials) {
            val res = repository.syncOrchestrator.performDynamicAcademicSync(force = false)
            res?.onSuccess {
                WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
            }
        }
    }

    // 打开应用时静默双向同步 XPeach 云端快照（🍑 余额、云端抢座、跨端包裹）及已绑定的小米快递取件码
    LaunchedEffect(repository, wipe.allowsAccess, prefs.hasCompletedOnboarding) {
        if (wipe.allowsAccess && prefs.hasCompletedOnboarding) {
            runCatching {
                val xiaomiAccounts = repository.parcelHubRepository.getXiaomiAccounts()
                if (xiaomiAccounts.any { it.enabled && it.phones.isNotEmpty() }) {
                    repository.parcelHubRepository.syncXiaomiExpressPackages()
                }
            }
            if (!repository.profileDataWiper.wipeState.value.allowsAccess) return@LaunchedEffect
            runCatching {
                repository.campusServicesRepository.refreshCampusCommunityContent()
            }
            runCatching {
                repository.syncOrchestrator.syncWithCampusCloud()
            }
            if (!repository.profileDataWiper.wipeState.value.allowsAccess) return@LaunchedEffect
            runCatching {
                repository.campusServicesRepository.performPeriodicUtilitySampleIfEligible()
            }
            WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
        }
    }

    // 打开应用时自动从 GitHub Release API 检测是否有新版本可直装更新
    LaunchedEffect(prefs.hasCompletedOnboarding, prefs.autoCheckUpdateEnabled) {
        if (prefs.hasCompletedOnboarding && prefs.autoCheckUpdateEnabled && !hasCheckedStartupRelease) {
            hasCheckedStartupRelease = true
            val currentVer = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: BuildConfig.VERSION_NAME
            }.getOrDefault(BuildConfig.VERSION_NAME)
            GitHubReleaseUpdater.checkLatestRelease(
                currentVersionName = currentVer,
                proxyConfig = prefs.networkProxyConfig
            ).onSuccess { release ->
                if (release.hasNewerVersion) {
                    detectedUpdateRelease = release
                }
            }
        }
    }

    BackHandler(enabled = overlayScreen != null || searchReturn != null || currentTab != PrimaryBottomTab.TODAY) {
        when {
            overlayScreen == "global_search" -> closeGlobalSearch()
            overlayScreen == "degree_course_sandbox" -> overlayScreen = "degree"
            overlayScreen != null -> overlayScreen = null
            searchReturn != null -> overlayScreen = "global_search"
            else -> currentTab = PrimaryBottomTab.TODAY
        }
    }

    LaunchedEffect(externalTabRequest, externalRoomQuery, externalOverlayRequest) {
        if (!externalOverlayRequest.isNullOrBlank() || externalTabRequest != null) searchReturn = null
        if (!externalOverlayRequest.isNullOrBlank()) {
            if (externalOverlayRequest == "library_seats") {
                librarySeatsInitialViewMode = 1
            }
            overlayScreen = externalOverlayRequest
            onConsumeExternalRequest()
        } else if (externalTabRequest != null) {
            overlayScreen = null
            currentTab = PrimaryBottomTab.entries.firstOrNull { it.route == externalTabRequest }
                ?: PrimaryBottomTab.TODAY
            if (!externalRoomQuery.isNullOrBlank()) {
                mapRoomQuery = externalRoomQuery
            }
            onConsumeExternalRequest()
        }
    }

    LaunchedEffect(externalCloudBrowserCallback, activeSession) {
        val callback = externalCloudBrowserCallback ?: return@LaunchedEffect
        try {
            CloudBrowserLogin.navigateCallback(callback, sessions, activeSession) {
                overlayScreen = "xpeach_cloud"
            }
        } finally {
            onConsumeCloudBrowserCallback(callback)
        }
    }

    val activeRouteKey = when {
        !isHautCampus && overlayScreen in setOf("electricity", "library_catalog", "library_seats", "empty_classrooms", "community") -> "school_center"
        overlayScreen != null -> overlayScreen!!
        !prefs.hasCompletedOnboarding -> "onboarding"
        else -> "main_tabs"
    }
    var showMapHospitalPharmacyDialog by remember { mutableStateOf(false) }

    AnimatedContent(
        targetState = activeRouteKey,
        transitionSpec = { campusRootTransitionSpec(reducedMotion) },
        label = "rootScreenTransition",
        modifier = Modifier.fillMaxSize()
    ) { routeKey ->
        when (routeKey) {
            "school_center" -> {
                SchoolCenterScreen(
                    onBack = { overlayScreen = null },
                    onOpenOfflineImporter = { overlayScreen = "importer" },
                    sessions = sessions,
                    activeSession = activeSession,
                    onSwitchProfile = onSwitchProfile
                )
            }
            "importer" -> {
                ImporterScreen(
                    repository = repository,
                    onNavigateToTimetable = {
                        overlayScreen = null
                        currentTab = PrimaryBottomTab.TIMETABLE
                    },
                    onBack = { overlayScreen = null }
                )
            }
            "electricity" -> {
                DormElectricityScreen(
                    repository = repository,
                    onBack = { overlayScreen = null }
                )
            }
            "library_catalog" -> {
                LibraryCatalogScreen(
                    onBack = { overlayScreen = null }
                )
            }
            "library_seats" -> {
                LibrarySeatBookingScreen(
                    repository = repository,
                    initialViewMode = librarySeatsInitialViewMode,
                    onNavigateToXpeachCloud = { overlayScreen = "xpeach_cloud" },
                    onBack = { overlayScreen = null }
                )
            }
            "focus" -> {
                StudyFocusScreen(
                    repository = repository,
                    onBack = { overlayScreen = null }
                )
            }
            "empty_classrooms" -> {
                EmptyClassroomScreen(
                    repository = repository,
                    onNavigateToMapWithRoom = { room ->
                        overlayScreen = null
                        mapRoomQuery = room
                        currentTab = PrimaryBottomTab.CAMPUS
                    },
                    onBack = { overlayScreen = null }
                )
            }
            "community" -> {
                CampusCommunityScreen(
                    repository = repository,
                    initialTab = communityInitialTab,
                    onOpenMoments = { overlayScreen = "moments" },
                    onBack = { overlayScreen = null }
                )
            }
            "moments" -> {
                CampusMomentsScreen(
                    repository = repository,
                    onBack = { overlayScreen = null }
                )
            }
            "parcel_hub" -> {
                ParcelHubScreen(
                    repository = repository,
                    onBack = { overlayScreen = null }
                )
            }
            "automation" -> {
                AutomationRoute(
                    activeSession = activeSession,
                    onBack = { overlayScreen = null }
                )
            }
            "ai_service" -> {
                AiServiceRoute(
                    repository = repository,
                    onBack = { overlayScreen = null }
                )
            }
            "knowledge_qa" -> {
                KnowledgeQaOverlayRoute(
                    readySession = readySession,
                    onBack = { overlayScreen = null }
                )
            }
            "inbox" -> {
                InboxRoute(
                    activeSession = activeSession,
                    onBack = { overlayScreen = null }
                )
            }
            "dorm" -> {
                DormRoute(
                    activeSession = activeSession,
                    onBack = { overlayScreen = null },
                    onOpenElectricity = { overlayScreen = "electricity" }
                )
            }
            "global_search" -> {
                GlobalSearchRoute(
                    activeSession = activeSession,
                    onBack = ::closeGlobalSearch,
                    initialInputs = searchReturn?.second ?: GlobalSearchInputs(),
                    hideGradeScores = prefs.gpaPrivacyShieldEnabled,
                    onLeaveForHost = { inputs -> searchReturn = (searchReturn?.first ?: currentTab) to inputs },
                    courseSpace = { courseId, termId, back ->
                        CourseSpaceRoute(activeSession, courseId, termId, onBack = back)
                    },
                    original = { hit, query, back ->
                        CourseOriginalRoute(
                            activeSession = activeSession,
                            materialId = hit.materialId,
                            pageIndex = hit.pageIndex,
                            courseId = hit.courseId,
                            termId = hit.termId,
                            revision = hit.materialRevision,
                            searchPartIndex = hit.partIndex,
                            searchText = query,
                            onBack = back
                        )
                    },
                    onNavigateToTimetable = { _ ->
                        // 单次课的标识不能当作课程标识，仍由课表承接。
                        overlayScreen = null
                        currentTab = PrimaryBottomTab.TIMETABLE
                    },
                    onNavigateToGrades = {
                        overlayScreen = null
                        currentTab = PrimaryBottomTab.GRADES
                    },
                    onNavigateToToday = {
                        overlayScreen = null
                        currentTab = PrimaryBottomTab.TODAY
                    }
                )
            }
            "teamtime" -> {
                TeamTimeRoute(
                    activeSession = activeSession,
                    onBack = { overlayScreen = null },
                    onNavigateToCloudLogin = { overlayScreen = "xpeach_cloud" }
                )
            }
            "opportunities" -> {
                OpportunitiesRoute(
                    activeSession = activeSession,
                    onBack = { overlayScreen = null }
                )
            }
            "procedures" -> {
                ProceduresRoute(
                    activeSession = activeSession,
                    onBack = { overlayScreen = null },
                    onNavigateToMap = { query ->
                        overlayScreen = null
                        mapRoomQuery = query
                        currentTab = PrimaryBottomTab.CAMPUS
                    }
                )
            }
            "facility_radar" -> {
                val epochs = remember(activeSession) { repository.contentPackIdentityEpoch }
                val catalogEpoch by epochs.collectAsState(initial = -1L)
                var pendingMap by remember(activeSession, catalogEpoch) { mutableStateOf<FacilityMapTarget?>(null) }
                LaunchedEffect(activeSession, catalogEpoch, pendingMap) {
                    val target = pendingMap ?: return@LaunchedEffect
                    if (sessions.currentSnapshot() !== activeSession) return@LaunchedEffect
                    val ref = try {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            facilityMapReference(activeSession.school, target, repository.timetableRepository.buildingsFlow.first())
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    if (sessions.currentSnapshot() !== activeSession || overlayScreen != "facility_radar" ||
                        pendingMap != target
                    ) return@LaunchedEffect
                    pendingMap = null
                    if (ref == null) {
                        android.widget.Toast.makeText(
                            context, "未能核对该地点所属的校区和楼宇，请刷新设施目录后重试。", android.widget.Toast.LENGTH_LONG
                        ).show()
                    } else {
                        mapRoomQuery = ref
                        searchReturn = null
                        currentTab = PrimaryBottomTab.CAMPUS
                        overlayScreen = null
                    }
                }
                FacilityRadarRoute(
                    activeSession = activeSession,
                    onBack = { overlayScreen = null },
                    onNavigateToCloudLogin = { overlayScreen = "xpeach_cloud" },
                    onNavigateToMap = if (isHautCampus && catalogEpoch >= 0) {
                        { target -> pendingMap = target }
                    } else null
                )
            }
            "degree" -> {
                AccountDegreeRoute(
                    activeSession = activeSession,
                    sessions = sessions,
                    onBack = { overlayScreen = null },
                    onNavigateToSandbox = { overlayScreen = "degree_course_sandbox" }
                )
            }
            "course_sandbox", "degree_course_sandbox" -> {
                CourseSandboxRoute(
                    coordinator = sessions,
                    session = activeSession,
                    onBack = { overlayScreen = if (routeKey == "degree_course_sandbox") "degree" else null }
                )
            }
            "xpeach_cloud" -> {
                XPeachCloudAccountScreen(
                    repository = repository,
                    onNavigateToCloudSeatBooking = {
                        librarySeatsInitialViewMode = 1
                        overlayScreen = "library_seats"
                    },
                    onBack = { overlayScreen = null }
                )
            }
            "onboarding" -> {
                OnboardingFlowScreen(
                    repository = repository,
                    prefs = prefs,
                    activeSchool = activeSession.school,
                    onOpenSchoolCenter = { overlayScreen = "school_center" },
                    onOpenAdvancedImporter = { overlayScreen = "importer" }
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(XPeachTheme.pageContainerBackground)
                ) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = { campusTabTransitionSpec(reducedMotion) },
                        label = "mainTabTransition",
                        modifier = Modifier.fillMaxSize()
                    ) { targetTab ->
                        when (targetTab) {
                            PrimaryBottomTab.TODAY -> TodayScreen(
                                repository = repository,
                                onNavigateToMapWithRoom = { room ->
                                    mapRoomQuery = room
                                    currentTab = PrimaryBottomTab.CAMPUS
                                },
                                onNavigateToImporter = { overlayScreen = "importer" },
                                onNavigateToSettings = { currentTab = PrimaryBottomTab.PROFILE },
                                onNavigateToFocus = { overlayScreen = "focus" },
                                onNavigateToElectricity = { overlayScreen = "electricity" },
                                onNavigateToLibraryCatalog = { overlayScreen = "library_catalog" },
                                onNavigateToLibrarySeats = {
                                    librarySeatsInitialViewMode = 1
                                    overlayScreen = "library_seats"
                                },
                                onNavigateToEmptyClassrooms = { overlayScreen = "empty_classrooms" },
                                onNavigateToCommunity = {
                                    communityInitialTab = 0
                                    overlayScreen = "community"
                                },
                                onNavigateToCompetitions = {
                                    communityInitialTab = 1
                                    overlayScreen = "community"
                                },
                                onNavigateToMoments = { overlayScreen = "moments" },
                                onNavigateToParcelHub = { overlayScreen = "parcel_hub" },
                                onNavigateToGrades = { currentTab = PrimaryBottomTab.GRADES },
                                onNavigateToTimetable = { currentTab = PrimaryBottomTab.TIMETABLE },
                                resetTrigger = if (currentTab == PrimaryBottomTab.TODAY) tabResetCounter else 0
                            )
                            PrimaryBottomTab.TIMETABLE -> Box(modifier = Modifier.fillMaxSize()) {
                                key(readySession) {
                                    TimetableScreen(
                                        repository = repository,
                                        onNavigateToImporter = { overlayScreen = "importer" },
                                        onNavigateToMapWithRoom = { room ->
                                            mapRoomQuery = room
                                            currentTab = PrimaryBottomTab.CAMPUS
                                        },
                                        resetTrigger = if (currentTab == PrimaryBottomTab.TIMETABLE) tabResetCounter else 0,
                                        courseSpace = { courseId, termId, back ->
                                            CourseSpaceRoute(activeSession, courseId, termId, onBack = back)
                                        }
                                    )
                                }
                                TimetableCourseSandboxChip(
                                    onClick = { overlayScreen = "course_sandbox" },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .navigationBarsPadding()
                                        .padding(
                                            end = SpacingTokens.PageHorizontal,
                                            bottom = SpacingTokens.FloatingDockClearance + SpacingTokens.Md
                                        )
                                )
                            }
                            PrimaryBottomTab.GRADES -> GradesScreen(
                                gradesRepository = repository.gradesRepository,
                                examRepository = repository.examRepository,
                                termRepository = repository.termRepository,
                                timetableRepository = repository.timetableRepository,
                                campusServicesRepository = repository.campusServicesRepository,
                                profileId = repository.profileId,
                                sessionGeneration = repository.sessionGeneration,
                                onNavigateToImporter = { overlayScreen = "importer" },
                                onNavigateToMapWithRoom = { room ->
                                    mapRoomQuery = room
                                    currentTab = PrimaryBottomTab.CAMPUS
                                },
                                onNavigateToLibrarySeats = {
                                    librarySeatsInitialViewMode = 1
                                    overlayScreen = "library_seats"
                                },
                                onNavigateToLibraryCatalog = { overlayScreen = "library_catalog" },
                                onNavigateToFocus = { overlayScreen = "focus" },
                                onNavigateToEmptyClassrooms = { overlayScreen = "empty_classrooms" },
                                onNavigateToCompetitions = {
                                    communityInitialTab = 1
                                    overlayScreen = "community"
                                },
                                resetTrigger = if (currentTab == PrimaryBottomTab.GRADES) tabResetCounter else 0,
                                onNavigateToDegree = { overlayScreen = "degree" },
                                onNavigateToSandbox = { overlayScreen = "course_sandbox" }
                            )
                            PrimaryBottomTab.CAMPUS -> CampusMapScreen(
                                repository = repository,
                                initialClassroomQuery = mapRoomQuery,
                                onNavigateToElectricity = { overlayScreen = "electricity" },
                                onNavigateToEmptyClassrooms = { overlayScreen = "empty_classrooms" },
                                onNavigateToCommunity = {
                                    communityInitialTab = 0
                                    overlayScreen = "community"
                                },
                                onNavigateToCompetitions = {
                                    communityInitialTab = 1
                                    overlayScreen = "community"
                                },
                                onNavigateToSchoolCenter = { overlayScreen = "school_center" },
                                onNavigateToHospitalPharmacy = { showMapHospitalPharmacyDialog = true },
                                activeSchool = activeSession.school,
                                resetTrigger = if (currentTab == PrimaryBottomTab.CAMPUS) tabResetCounter else 0
                            )
                            PrimaryBottomTab.PROFILE -> SettingsScreen(
                                repository = repository,
                                onBack = null,
                                onNavigateToImporter = { overlayScreen = "importer" },
                                onNavigateToMapWithRoom = { room ->
                                    mapRoomQuery = room
                                    currentTab = PrimaryBottomTab.CAMPUS
                                },
                                onNavigateToElectricity = { overlayScreen = "electricity" },
                                onNavigateToLibraryCatalog = { overlayScreen = "library_catalog" },
                                onNavigateToLibrarySeats = {
                                    librarySeatsInitialViewMode = 1
                                    overlayScreen = "library_seats"
                                },
                                onNavigateToCloudSeatBooking = {
                                    librarySeatsInitialViewMode = 1
                                    overlayScreen = "library_seats"
                                },
                                onNavigateToFocus = { overlayScreen = "focus" },
                                onNavigateToEmptyClassrooms = { overlayScreen = "empty_classrooms" },
                                onNavigateToCommunity = {
                                    communityInitialTab = 0
                                    overlayScreen = "community"
                                },
                                onNavigateToCompetitions = {
                                    communityInitialTab = 1
                                    overlayScreen = "community"
                                },
                                onNavigateToFeedbackChannels = {
                                    communityInitialTab = 2
                                    overlayScreen = "community"
                                },
                                onNavigateToMoments = { overlayScreen = "moments" },
                                onNavigateToSchoolCenter = { overlayScreen = "school_center" },
                                onNavigateToParcelHub = { overlayScreen = "parcel_hub" },
                                onNavigateToXpeachCloud = { overlayScreen = "xpeach_cloud" },
                                onNavigateToAutomation = { overlayScreen = "automation" },
                                onNavigateToAiService = { overlayScreen = "ai_service" },
                                onNavigateToKnowledgeQa = { overlayScreen = "knowledge_qa" },
                                onNavigateToInbox = { overlayScreen = "inbox" },
                                onNavigateToGlobalSearch = {
                                    searchReturn = null
                                    overlayScreen = "global_search"
                                },
                                onNavigateToDorm = { overlayScreen = "dorm" },
                                onNavigateToTeamTime = { overlayScreen = "teamtime" },
                                onNavigateToOpportunities = { overlayScreen = "opportunities" },
                                onNavigateToProcedures = { overlayScreen = "procedures" },
                                onNavigateToFacilityRadar = { overlayScreen = "facility_radar" },
                                activeSchool = activeSession.school,
                                activeProfileLabel = activeSession.label,
                                resetTrigger = if (currentTab == PrimaryBottomTab.PROFILE) tabResetCounter else 0
                            )
                        }
                    }

                    CampusShellBottomDockHost(
                        visible = !isImeVisible,
                        currentTab = currentTab,
                        onSelectTab = { clicked ->
                            searchReturn = null
                            if (currentTab == clicked) {
                                tabResetCounter++
                            } else {
                                currentTab = clicked
                            }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }

    CampusShellOverlayHost(
        showMapHospitalPharmacyDialog = showMapHospitalPharmacyDialog,
        onDismissMapHospitalPharmacyDialog = { showMapHospitalPharmacyDialog = false },
        onOpenExternalUrl = { url ->
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        },
        detectedUpdateRelease = detectedUpdateRelease,
        isDownloadingStartupApk = isDownloadingStartupApk,
        startupDownloadProgress = startupDownloadProgress,
        startupDownloadStatusText = startupDownloadStatusText,
        hasDownloadedApk = downloadedStartupApkFile?.exists() == true,
        onDismissUpdateDialog = { detectedUpdateRelease = null },
        onConfirmUpdateAction = {
            val releaseToPrompt = detectedUpdateRelease ?: return@CampusShellOverlayHost
            val readyFile = downloadedStartupApkFile
            if (readyFile != null && readyFile.exists()) {
                GitHubReleaseUpdater.triggerInstallApk(context, readyFile)
                    .onSuccess { installed ->
                        startupDownloadStatusText = context.getString(
                            if (installed) {
                                R.string.cis_shell_update_status_confirm_install
                            } else {
                                R.string.cis_shell_update_status_enable_unknown_sources
                            }
                        )
                    }
                    .onFailure { err ->
                        startupDownloadStatusText = context.getString(
                            R.string.cis_shell_update_status_open_installer_failed,
                            err.message.orEmpty()
                        )
                    }
            } else {
                scope.launch {
                    isDownloadingStartupApk = true
                    startupDownloadProgress = 0f
                    startupDownloadStatusText = context.getString(R.string.cis_shell_update_status_downloading)
                    val dlRes = GitHubReleaseUpdater.downloadReleaseApk(
                        context = context,
                        releaseInfo = releaseToPrompt,
                        proxyConfig = prefs.networkProxyConfig,
                        onProgress = { dl, total ->
                            if (total > 0L) {
                                startupDownloadProgress = dl.toFloat() / total.toFloat()
                                val dlMb = String.format(Locale.US, "%.1f", dl / (1024.0 * 1024.0))
                                val totalMb = String.format(Locale.US, "%.1f", total / (1024.0 * 1024.0))
                                startupDownloadStatusText = context.getString(
                                    R.string.cis_shell_update_status_downloading_percent,
                                    (startupDownloadProgress * 100).toInt(),
                                    dlMb,
                                    totalMb
                                )
                            }
                        }
                    )
                    isDownloadingStartupApk = false
                    dlRes.onSuccess { apkFile ->
                        downloadedStartupApkFile = apkFile
                        GitHubReleaseUpdater.triggerInstallApk(context, apkFile)
                            .onSuccess { installed ->
                                startupDownloadStatusText = context.getString(
                                    if (installed) {
                                        R.string.cis_shell_update_status_download_done_confirm
                                    } else {
                                        R.string.cis_shell_update_status_download_done_permission
                                    }
                                )
                            }
                            .onFailure { err ->
                                startupDownloadStatusText = context.getString(
                                    R.string.cis_shell_update_status_open_installer_failed,
                                    err.message.orEmpty()
                                )
                            }
                    }.onFailure { err ->
                        startupDownloadStatusText = context.getString(
                            R.string.cis_shell_update_status_download_failed,
                            err.message ?: context.getString(R.string.cis_shell_update_status_check_network)
                        )
                    }
                }
            }
        }
    )
}

/**
 * 保留 `cn.edu.haut.campus` 包内兼容入口，委托至 `ui/CampusBottomDock.kt`，
 * 确保既有 `XPeachBottomDockTest` 与宿主测试零改动通过。
 */
@Composable
internal fun XPeachBottomDock(
    currentTab: PrimaryBottomTab,
    onSelectTab: (PrimaryBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    cn.edu.haut.campus.ui.XPeachBottomDock(
        currentTab = currentTab,
        onSelectTab = onSelectTab,
        modifier = modifier
    )
}

// 只缓存内置目录中的编号关系，用户安装的包和当前楼宇列表不能跨档案缓存。
private val radarBuildingBindings by lazy {
    FacilityDirectory.hautBaseline(LegacyCampusGraphMigration.migrateHautLegacySnapshot())
        .groupBy { it.placeRef }
        .mapValues { (_, rows) -> rows.singleOrNull()?.buildingRef }
}

internal fun facilityMapReference(
    school: SchoolProfile,
    target: FacilityMapTarget,
    buildings: List<Building>
): String? {
    if (school.id != SchoolDirectory.HAUT_SCHOOL_ID || target.schoolId != school.id.value) return null
    val parts = target.placeRef.split('/')
    if (parts.size != 4 || parts[0] != target.schoolId || parts[1] != target.campusId || parts[3].isBlank()) return null
    // 已知地点必须与目录中的所属楼宇相同。额外的已验签设施由雷达提供关联，仍须校验地图中的楼宇。
    if (target.placeRef in radarBuildingBindings) {
        if (radarBuildingBindings[target.placeRef] != target.buildingRef) return null
    } else if (parts[2] != "facility") return null
    return verifiedMapBuildingRef(school, target.campusId, target.buildingRef, buildings)
}
