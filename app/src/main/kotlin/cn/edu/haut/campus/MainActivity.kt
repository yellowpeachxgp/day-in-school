package cn.edu.haut.campus

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarViewWeek
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.academic.GitHubReleaseUpdater
import java.io.File
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.LiquidGlassMaterial
import cn.edu.haut.campus.core.designsystem.LiquidGlassOptics
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.liquidGlassEffect
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.ReminderNotificationFactory
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusDeliveryTracker
import cn.edu.haut.campus.core.reminder.focus.FocusNotificationFactory
import cn.edu.haut.campus.feature.automation.AutomationRoute
import cn.edu.haut.campus.feature.inbox.InboxRoute
import cn.edu.haut.campus.feature.dorm.DormRoute
import cn.edu.haut.campus.feature.grades.GradesScreen
import cn.edu.haut.campus.feature.importer.ImporterScreen
import cn.edu.haut.campus.feature.map.CampusMapScreen
import cn.edu.haut.campus.feature.opportunities.OpportunitiesRoute
import cn.edu.haut.campus.feature.procedures.ProceduresRoute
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
import cn.edu.haut.campus.feature.settings.SettingsScreen
import cn.edu.haut.campus.feature.settings.SchoolCenterScreen
import cn.edu.haut.campus.feature.settings.StudyFocusScreen
import cn.edu.haut.campus.feature.settings.XPeachCloudAccountScreen
import cn.edu.haut.campus.feature.settings.cloud.ui.CloudBrowserLogin
import cn.edu.haut.campus.feature.settings.ai.AiServiceRoute
import cn.edu.haut.campus.feature.facilityradar.FacilityRadarRoute
import cn.edu.haut.campus.feature.teamtime.TeamTimeRoute
import cn.edu.haut.campus.feature.timetable.TimetableScreen
import cn.edu.haut.campus.feature.today.TodayScreen
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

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

        setContent {
            val sessionState by sessions.states.collectAsState()
            LaunchedEffect(sessions) {
                runCatching { sessions.initialize() }
            }
            when (val state = sessionState) {
                is AccountSessionState.Ready -> key(state.active.profileId, state.active.generation) {
                    val active = state.active
                    val prefs by active.repository.campusServicesRepository.preferencesFlow.collectAsState(initial = null)
                    val readyPrefs = prefs
                    SideEffect {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    LaunchedEffect(active.profileId, active.generation) {
                        pendingAccountIntent?.let { pending ->
                            extractWidgetIntent(pending, active)
                            pendingAccountIntent = null
                        }
                        FocusCoordinator.getInstance(applicationContext).restoreOrCompleteActiveSessionAsync()
                    }
                    if (readyPrefs == null) {
                        HautCampusTheme { AccountSessionStatusScreen("正在加载...") }
                    } else {
                        HautCampusTheme(
                            themeMode = readyPrefs.themeMode,
                            uiDesignStyleKey = readyPrefs.uiDesignStyle,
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
                                is AccountSessionState.Switching -> "正在切换账号..."
                                else -> "正在准备数据..."
                            },
                            onRetry = if (state is AccountSessionState.Failure) {
                                { lifecycleScope.launch { runCatching { sessions.initialize() } }; Unit }
                            } else null
                        )
                    }
                }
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

        val overlayRoute = intent?.getStringExtra(FocusNotificationFactory.EXTRA_OVERLAY_ROUTE)
        if (!overlayRoute.isNullOrBlank()) {
            deepLinkOverlayRoute = overlayRoute
        }
        val tab = intent?.getStringExtra(WidgetRefreshCoordinator.EXTRA_NAVIGATE_TAB)
        val room = intent?.getStringExtra(WidgetRefreshCoordinator.EXTRA_RAW_ROOM)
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

        val reminderNavAction = intent?.getStringExtra(ReminderNotificationFactory.EXTRA_REMINDER_NAV_ACTION)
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
            if (!reminderTaskId.isNullOrBlank() &&
                accountScopeValid
            ) {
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
private fun AccountSessionStatusScreen(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (onRetry == null) CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(message, style = MaterialTheme.typography.titleMedium)
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRetry, shape = RoundedCornerShape(12.dp)) { Text("重试") }
        }
    }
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
    LaunchedEffect(prefs.hasCompletedOnboarding, prefs.autoSyncEnabled, prefs.hasSavedCredentials) {
        if (isHautCampus && prefs.hasCompletedOnboarding && prefs.autoSyncEnabled && prefs.hasSavedCredentials) {
            val res = repository.syncOrchestrator.performDynamicAcademicSync(force = false)
            res?.onSuccess {
                WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
            }
        }
    }

    // 打开应用时静默双向同步 XPeach 云端快照（🍑 余额、云端抢座、跨端包裹）及已绑定的小米快递取件码
    LaunchedEffect(repository, prefs.hasCompletedOnboarding) {
        if (prefs.hasCompletedOnboarding) {
            runCatching {
                val xiaomiAccounts = repository.parcelHubRepository.getXiaomiAccounts()
                if (xiaomiAccounts.any { it.enabled && it.phones.isNotEmpty() }) {
                    repository.parcelHubRepository.syncXiaomiExpressPackages()
                }
            }
            runCatching {
                repository.campusServicesRepository.refreshCampusCommunityContent()
            }
            runCatching {
                repository.syncOrchestrator.syncWithCampusCloud()
            }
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
        transitionSpec = {
            val isOpeningOverlay = targetState != "main_tabs" && targetState != "onboarding"
            val isClosingOverlay = initialState != "main_tabs" && initialState != "onboarding" &&
                (targetState == "main_tabs" || targetState == "onboarding")
            when {
                isOpeningOverlay -> {
                    (slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(280, easing = FastOutSlowInEasing)
                    ) { it / 6 } + fadeIn(tween(220)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = tween(280, easing = FastOutSlowInEasing)
                    )) togetherWith (slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.Start,
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ) { it / 10 } + fadeOut(tween(170)) + scaleOut(
                        targetScale = 0.96f,
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ))
                }
                isClosingOverlay -> {
                    (slideIntoContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(260, easing = FastOutSlowInEasing)
                    ) { it / 10 } + fadeIn(tween(210)) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = tween(260, easing = FastOutSlowInEasing)
                    )) togetherWith (slideOutOfContainer(
                        towards = AnimatedContentTransitionScope.SlideDirection.End,
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ) { it / 6 } + fadeOut(tween(170)) + scaleOut(
                        targetScale = 0.96f,
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ))
                }
                else -> {
                    (fadeIn(tween(240)) + scaleIn(
                        initialScale = 0.97f,
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    )) togetherWith fadeOut(tween(180))
                }
            }.using(SizeTransform(clip = false))
        },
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
                    onNavigateToTimetable = { _ ->
                        // 课表尚无公开行级高亮接缝；先做宿主级定位，不把稳定 courseId 假装成已高亮。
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
                FacilityRadarRoute(
                    activeSession = activeSession,
                    onBack = { overlayScreen = null },
                    onNavigateToCloudLogin = { overlayScreen = "xpeach_cloud" }
                )
            }
            "degree" -> {
                AccountDegreeRoute(
                    activeSession = activeSession,
                    sessions = sessions,
                    onBack = { overlayScreen = null }
                )
            }
            "course_sandbox" -> {
                CourseSandboxRoute(
                    coordinator = sessions,
                    session = activeSession,
                    onBack = { overlayScreen = null }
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
                    activeSchool = activeSession.school,
                    onOpenSchoolCenter = { overlayScreen = "school_center" },
                    onOpenAdvancedImporter = { overlayScreen = "importer" }
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (XPeachTheme.hasActiveBackdrop || XPeachTheme.isSoftFreshStyle) {
                                Color.Transparent
                            } else {
                                MaterialTheme.colorScheme.background
                            }
                        )
                ) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            val direction = if (targetState.ordinal >= initialState.ordinal) {
                                AnimatedContentTransitionScope.SlideDirection.Start
                            } else {
                                AnimatedContentTransitionScope.SlideDirection.End
                            }
                            (slideIntoContainer(
                                towards = direction,
                                animationSpec = tween(240, easing = FastOutSlowInEasing)
                            ) { it / 12 } + fadeIn(animationSpec = tween(200))) togetherWith
                                (slideOutOfContainer(
                                    towards = direction,
                                    animationSpec = tween(200, easing = FastOutSlowInEasing)
                                ) { it / 14 } + fadeOut(animationSpec = tween(140)))
                        },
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
                            PrimaryBottomTab.TIMETABLE -> Column(Modifier.fillMaxSize().statusBarsPadding()) {
                                TextButton(
                                    onClick = { overlayScreen = "course_sandbox" },
                                    modifier = Modifier.align(Alignment.End).padding(end = 16.dp)
                                ) {
                                    Text("选课沙盘")
                                }
                                Box(Modifier.weight(1f)) {
                                    TimetableScreen(
                                        repository = repository,
                                        onNavigateToImporter = { overlayScreen = "importer" },
                                        onNavigateToMapWithRoom = { room ->
                                            mapRoomQuery = room
                                            currentTab = PrimaryBottomTab.CAMPUS
                                        },
                                        resetTrigger = if (currentTab == PrimaryBottomTab.TIMETABLE) tabResetCounter else 0
                                    )
                                }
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
                                onNavigateToDegree = { overlayScreen = "degree" }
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

                    // 软键盘弹出时自动收起底部悬浮椭圆导航栏，避免挤压输入区域
                    AnimatedVisibility(
                        visible = !isImeVisible,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it },
                        exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { it },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        XPeachBottomDock(
                            currentTab = currentTab,
                            onSelectTab = { clicked ->
                                searchReturn = null
                                if (currentTab == clicked) {
                                    tabResetCounter++
                                } else {
                                    currentTab = clicked
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showMapHospitalPharmacyDialog) {
        cn.edu.haut.campus.feature.settings.CampusHospitalPharmacyDialog(
            onDismiss = { showMapHospitalPharmacyDialog = false },
            onOpenUrl = { _, url ->
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
        )
    }

    val releaseToPrompt = detectedUpdateRelease
    if (releaseToPrompt != null) {
        XPeachAlertDialog(
            onDismissRequest = {
                if (!isDownloadingStartupApk) {
                    detectedUpdateRelease = null
                }
            },
            title = {
                Text(
                    text = "发现新版本 ${releaseToPrompt.tagName}",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "当前版本 v${releaseToPrompt.currentVersionNormalized} → 最新版本 ${releaseToPrompt.tagName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = XPeachTheme.readablePrimary
                    )
                    Text(
                        text = "本次更新内容：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    XPeachWell(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = releaseToPrompt.changelog.ifBlank { "常规性能优化与体验改进。" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isDownloadingStartupApk || startupDownloadStatusText != null) {
                        if (isDownloadingStartupApk) {
                            LinearProgressIndicator(
                                progress = { startupDownloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                        }
                        startupDownloadStatusText?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = XPeachTheme.readablePrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isDownloadingStartupApk,
                    onClick = {
                        val readyFile = downloadedStartupApkFile
                        if (readyFile != null && readyFile.exists()) {
                            GitHubReleaseUpdater.triggerInstallApk(context, readyFile)
                                .onSuccess { installed ->
                                    startupDownloadStatusText = if (installed) {
                                        "请在系统弹窗中确认安装"
                                    } else {
                                        "请先在设置中允许安装未知应用，再点击安装"
                                    }
                                }
                                .onFailure { err ->
                                    startupDownloadStatusText = "打开安装器失败：${err.message}"
                                }
                        } else {
                            scope.launch {
                                isDownloadingStartupApk = true
                                startupDownloadProgress = 0f
                                startupDownloadStatusText = "正在下载安装包..."
                                val dlRes = GitHubReleaseUpdater.downloadReleaseApk(
                                    context = context,
                                    releaseInfo = releaseToPrompt,
                                    proxyConfig = prefs.networkProxyConfig,
                                    onProgress = { dl, total ->
                                        if (total > 0L) {
                                            startupDownloadProgress = dl.toFloat() / total.toFloat()
                                            val dlMb = String.format("%.1f", dl / (1024.0 * 1024.0))
                                            val totalMb = String.format("%.1f", total / (1024.0 * 1024.0))
                                            startupDownloadStatusText =
                                                "正在下载 ${(startupDownloadProgress * 100).toInt()}% ($dlMb / $totalMb MB)"
                                        }
                                    }
                                )
                                isDownloadingStartupApk = false
                                dlRes.onSuccess { apkFile ->
                                    downloadedStartupApkFile = apkFile
                                    GitHubReleaseUpdater.triggerInstallApk(context, apkFile)
                                        .onSuccess { installed ->
                                            startupDownloadStatusText = if (installed) {
                                                "下载完成，请确认安装"
                                            } else {
                                                "下载完成，开启安装权限后即可安装"
                                            }
                                        }
                                        .onFailure { err ->
                                            startupDownloadStatusText = "打开安装器失败：${err.message}"
                                        }
                                }.onFailure { err ->
                                    startupDownloadStatusText = "下载失败：${err.message ?: "请检查网络"}"
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = when {
                            isDownloadingStartupApk -> "正在下载..."
                            downloadedStartupApkFile?.exists() == true -> "安装更新"
                            else -> "立即更新"
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDownloadingStartupApk,
                    onClick = { detectedUpdateRelease = null }
                ) {
                    Text("稍后")
                }
            }
        )
    }
}

/**
 * Apple Liquid Glass 风格悬浮椭圆胶囊导航栏：
 * - 支持手指按住连续左右拖拽滑动选框（Pan Scrubbing）与单击切换
 * - 跨 Tab 位移时根据速度动态产生水平液态拉伸与垂直回弹形变（Velocity Stretch & Squish）
 * - 线性马达触觉反馈（Haptics）+ 斜向高光折射边框 + 底部柔和渐隐遮罩（Bottom Scrim）
 */
@Composable
internal fun XPeachBottomDock(
    currentTab: PrimaryBottomTab,
    onSelectTab: (PrimaryBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = PrimaryBottomTab.entries
    val selectedIndex = tabs.indexOf(currentTab).coerceAtLeast(0)
    val haptic = LocalHapticFeedback.current
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val latestCurrentTab by rememberUpdatedState(currentTab)

    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var isPressing by remember { mutableStateOf(false) }

    val targetFraction = dragFraction ?: selectedIndex.toFloat()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 400f
        ),
        label = "liquidOvalFraction"
    )

    // 根据目标位置与当前动画位置的瞬时差值计算液态弹性拉伸系数
    val travelDelta = abs(targetFraction - animatedFraction)
    val pillScaleX by animateFloatAsState(
        targetValue = 1f + (travelDelta * 0.28f).coerceAtMost(0.24f) + (if (isPressing) 0.05f else 0f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "pillScaleX"
    )
    val pillScaleY by animateFloatAsState(
        targetValue = 1f - (travelDelta * 0.09f).coerceAtMost(0.09f) + (if (isPressing) 0.03f else 0f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "pillScaleY"
    )

    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val hasBackdrop = XPeachTheme.hasActiveBackdrop
    val glassAlpha = XPeachTheme.glassCardAlpha
    val bgColor = MaterialTheme.colorScheme.background
    val dockSurfaceColor = when {
        isLiquid || hasBackdrop -> {
            val base = if (isDark) Color(0xFF151E2E) else Color(0xFFFAFCFF)
            base.copy(alpha = (glassAlpha * 0.88f).coerceIn(0.42f, 0.90f))
        }
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f)
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
    }
    val dockBorderStroke = if (isLiquid || hasBackdrop) {
        BorderStroke(width = 0.85.dp, brush = XPeachTheme.specularRimBrush(intensity = 0.95f))
    } else {
        BorderStroke(
            width = 0.65.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.48f else 0.42f)
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 368.dp)
                .fillMaxWidth()
                .height(62.dp)
                .then(
                    if (!isLiquid && !hasBackdrop) {
                        Modifier.graphicsLayer {
                            shadowElevation = (if (isDark) 10.dp else 8.dp).toPx()
                            shape = CircleShape
                            clip = false
                        }
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape)
                .liquidGlassEffect(
                    enabled = isLiquid,
                    isDark = isDark,
                    cornerRadius = 999.dp,
                    baseColor = dockSurfaceColor,
                    material = LiquidGlassMaterial.REGULAR,
                    nested = false,
                    refractionDp = 24f
                ),
            shape = CircleShape,
            color = if (isLiquid) Color.Transparent else dockSurfaceColor,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            border = if (isLiquid) null else dockBorderStroke
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 5.dp)
                    .pointerInput(tabs.size) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            isPressing = true
                            val totalWidthPx = size.width.toFloat().coerceAtLeast(1f)
                            val slotWidthPx = totalWidthPx / tabs.size

                            var lastTriggeredIndex = (down.position.x / slotWidthPx)
                                .toInt()
                                .coerceIn(0, tabs.lastIndex)
                            var hasDragged = false
                            var completedAsTap = false

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) {
                                        if (!hasDragged && change.changedToUp()) {
                                            completedAsTap = true
                                        }
                                        change.consume()
                                        break
                                    }
                                    val moveDx = abs(change.position.x - down.position.x)
                                    if (moveDx > viewConfiguration.touchSlop * 0.45f) {
                                        hasDragged = true
                                    }
                                    if (hasDragged) {
                                        change.consume()
                                        val rawFraction = ((change.position.x / slotWidthPx) - 0.5f)
                                            .coerceIn(0f, (tabs.size - 1).toFloat())
                                        dragFraction = rawFraction
                                        val hoveredIndex = rawFraction.roundToInt().coerceIn(0, tabs.lastIndex)
                                        if (hoveredIndex != lastTriggeredIndex) {
                                            lastTriggeredIndex = hoveredIndex
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnSelectTab(tabs[hoveredIndex])
                                        }
                                    }
                                }

                                if (hasDragged) {
                                    val finalIndex = (dragFraction ?: selectedIndex.toFloat())
                                        .roundToInt()
                                        .coerceIn(0, tabs.lastIndex)
                                    if (tabs[finalIndex] != latestCurrentTab) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnSelectTab(tabs[finalIndex])
                                    }
                                } else if (completedAsTap) {
                                    val tappedIndex = (down.position.x / slotWidthPx)
                                        .toInt()
                                        .coerceIn(0, tabs.lastIndex)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestOnSelectTab(tabs[tappedIndex])
                                }
                            } finally {
                                isPressing = false
                                dragFraction = null
                            }
                        }
                    }
            ) {
                val tabWidth = maxWidth / tabs.size
                val indicatorOffset = tabWidth * animatedFraction

                // 动态液态椭圆选中框（对齐 GlassTabsIndicator: 透明清玻璃透镜 + 柔和提亮，避免底部色块）
                val pillBaseColor = when {
                    isLiquid -> {
                        if (isDark) {
                            Color.White.copy(alpha = 0.14f)
                        } else {
                            Color.White.copy(alpha = (glassAlpha * 0.72f).coerceIn(0.38f, 0.76f))
                        }
                    }
                    isDark -> XPeachTheme.readablePrimary.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.primaryContainer.copy(
                        alpha = if (hasBackdrop) (glassAlpha * 0.75f).coerceIn(0.36f, 0.78f) else 0.72f
                    )
                }
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = pillScaleX
                            scaleY = pillScaleY
                        }
                        .clip(CircleShape)
                        .then(
                            if (isLiquid) {
                                Modifier.liquidGlassEffect(
                                    enabled = true,
                                    isDark = isDark,
                                    cornerRadius = 999.dp,
                                    baseColor = pillBaseColor,
                                    material = LiquidGlassMaterial.CLEAR,
                                    accentTint = null,
                                    nested = true,
                                    refractionDp = 16f,
                                    pressProgress = if (isPressing) 1f else 0f
                                )
                            } else {
                                Modifier
                                    .background(pillBaseColor)
                                    .border(
                                        width = 0.65.dp,
                                        color = if (isDark) {
                                            XPeachTheme.readablePrimary.copy(alpha = 0.28f)
                                        } else {
                                            XPeachTheme.readablePrimary.copy(alpha = 0.18f)
                                        },
                                        shape = CircleShape
                                    )
                            }
                        )
                )

                // 5 个导航项（今天 / 课表 / 学业 / 校园 / 我的）
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { selectableGroup() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val distance = abs(animatedFraction - index)
                        val visuallySelected = distance < 0.5f
                        val isCurrentTab = tab == currentTab
                        val contentColor by animateColorAsState(
                            targetValue = if (visuallySelected) {
                                XPeachTheme.readablePrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = spring(stiffness = 500f),
                            label = "tabColor"
                        )
                        val itemScale by animateFloatAsState(
                            targetValue = if (visuallySelected) 1.06f else 0.95f,
                            animationSpec = spring(
                                dampingRatio = 0.65f,
                                stiffness = 420f
                            ),
                            label = "tabScale"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .testTag(tab.dockTestTag)
                                .semantics(mergeDescendants = true) {
                                    role = Role.Tab
                                    selected = isCurrentTab
                                    onClick {
                                        latestOnSelectTab(tab)
                                        true
                                    }
                                }
                                .graphicsLayer {
                                    scaleX = itemScale
                                    scaleY = itemScale
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (visuallySelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = contentColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
