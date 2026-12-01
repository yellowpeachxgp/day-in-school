package cn.edu.haut.campus

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.haut.campus.core.academic.HautLiveAcademicClient
import cn.edu.haut.campus.core.academic.syncSummaryText
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.designsystem.WallpaperThemeEngine
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.reminder.ReminderPermissions
import cn.edu.haut.campus.ui.onboarding.OnboardingAcademicSyncUiState
import cn.edu.haut.campus.ui.onboarding.OnboardingFlowContent
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import kotlinx.coroutines.launch

/**
 * 新用户四步交互式引导流程阶段枚举。
 */
enum class OnboardingWizardStep(
    val stepNumber: Int,
    val shortTitle: String,
    val headline: String,
    val subtitle: String
) {
    WELCOME_FEATURES(
        stepNumber = 1,
        shortTitle = "功能概览",
        headline = "欢迎使用日在校园",
        subtitle = "课表查询、校区地图、图书馆预约与取件管理"
    ),
    VISUAL_THEME_STUDIO(
        stepNumber = 2,
        shortTitle = "外观主题",
        headline = "选择外观风格",
        subtitle = "设置界面风格、深浅模式与主题配色"
    ),
    SCHOOL_AND_PERMISSIONS(
        stepNumber = 3,
        shortTitle = "校区与提醒",
        headline = "设置校区与上课提醒",
        subtitle = "选择默认校区，按需开启定位与课前提醒权限"
    ),
    ACADEMIC_DATA_SETUP(
        stepNumber = 4,
        shortTitle = "导入课表",
        headline = "导入课表与成绩",
        subtitle = "支持教务登录同步、文件导入或加载演示课表"
    );
}

/**
 * 生产级多步交互式新用户引导流（支持首次启动引导及从「我的 -> 重新进入引导页」随时唤起）。
 *
 * 状态采集、权限启动器与仓库同步在宿主入口完成，分步展示 UI 拆分在 `ui/onboarding/` 子包中。
 */
@Composable
fun OnboardingFlowScreen(
    repository: CampusRepository,
    activeSchool: SchoolProfile = SchoolDirectory.hautProfile(),
    onOpenSchoolCenter: () -> Unit = {},
    onOpenAdvancedImporter: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs by repository.campusServicesRepository.preferencesFlow.collectAsState(initial = AppPreferencesState())
    val isHautSchool = activeSchool.id == SchoolDirectory.HAUT_SCHOOL_ID

    var currentStepIndex by rememberSaveable { mutableIntStateOf(0) }
    val steps = OnboardingWizardStep.entries
    val activeStep = steps[currentStepIndex.coerceIn(0, steps.lastIndex)]

    var bannerMessage by remember { mutableStateOf<String?>(null) }
    var bannerTone by remember { mutableStateOf(XPeachFeedbackTone.INFO) }
    var academicSyncState by remember { mutableStateOf(OnboardingAcademicSyncUiState()) }

    var hasLocationPermission by remember { mutableStateOf(CampusMapNavigator.hasLocationPermission(context)) }
    var reminderPermSnapshot by remember { mutableStateOf(ReminderPermissions.inspect(context)) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasLocationPermission = result.values.any { it } || CampusMapNavigator.hasLocationPermission(context)
        if (hasLocationPermission) {
            bannerTone = XPeachFeedbackTone.SUCCESS
            bannerMessage = context.getString(R.string.cis_onboarding_perm_location_enabled)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        reminderPermSnapshot = ReminderPermissions.inspect(context)
        if (reminderPermSnapshot.canPostNotifications) {
            bannerTone = XPeachFeedbackTone.SUCCESS
            bannerMessage = context.getString(R.string.cis_onboarding_perm_notification_enabled)
        }
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                WallpaperThemeEngine.importWallpaperAndExtractPalette(context, uri)
                    .onSuccess { imported ->
                        repository.campusServicesRepository.saveCustomWallpaperTheme(
                            localPath = imported.localFilePath,
                            primarySeedArgb = imported.primarySeedArgb,
                            extractedSwatches = imported.extractedSwatches,
                            enableLiquidGlass = true
                        )
                        bannerTone = XPeachFeedbackTone.SUCCESS
                        bannerMessage = imported.statusMessage
                    }
                    .onFailure {
                        bannerTone = XPeachFeedbackTone.WARNING
                        bannerMessage = context.getString(R.string.cis_onboarding_wallpaper_read_failed)
                    }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocationPermission = CampusMapNavigator.hasLocationPermission(context)
                reminderPermSnapshot = ReminderPermissions.inspect(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = currentStepIndex > 0) {
        currentStepIndex = (currentStepIndex - 1).coerceAtLeast(0)
    }

    OnboardingFlowContent(
        activeStep = activeStep,
        activeSchool = activeSchool,
        isHautSchool = isHautSchool,
        prefs = prefs,
        bannerMessage = bannerMessage,
        bannerTone = bannerTone,
        hasLocationPermission = hasLocationPermission,
        canPostNotifications = reminderPermSnapshot.canPostNotifications,
        canScheduleExactAlarms = reminderPermSnapshot.exactAlarmAllowed,
        academicSyncState = academicSyncState,
        onSelectStep = { target -> currentStepIndex = target.ordinal.coerceIn(0, steps.lastIndex) },
        onDismissBanner = { bannerMessage = null },
        onCompleteOnboarding = {
            scope.launch {
                repository.campusServicesRepository.completeOnboarding()
                WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
            }
        },
        onPinSampleWidget = {
            val ok = WidgetRefreshCoordinator.requestPinAppWidget(
                context,
                WidgetRefreshCoordinator.PROVIDER_NEXT_CLASS_2X2
            )
            bannerTone = if (ok) XPeachFeedbackTone.SUCCESS else XPeachFeedbackTone.INFO
            bannerMessage = context.getString(
                if (ok) R.string.cis_onboarding_widget_pin_confirm else R.string.cis_onboarding_widget_pin_fallback
            )
        },
        onSelectDesignStyle = { style ->
            scope.launch {
                repository.campusServicesRepository.setUiDesignStyle(style.key)
                bannerTone = XPeachFeedbackTone.SUCCESS
                bannerMessage = context.getString(R.string.cis_onboarding_style_switched, style.label)
            }
        },
        onSyncDesktopWallpaper = {
            scope.launch {
                WallpaperThemeEngine.syncSystemDesktopWallpaper(context)
                    .onSuccess { res ->
                        repository.campusServicesRepository.saveCustomWallpaperTheme(
                            localPath = res.localFilePath,
                            primarySeedArgb = res.primarySeedArgb,
                            extractedSwatches = res.extractedSwatches,
                            enableLiquidGlass = true
                        )
                        bannerTone = XPeachFeedbackTone.SUCCESS
                        bannerMessage = res.statusMessage
                    }
                    .onFailure {
                        bannerTone = XPeachFeedbackTone.WARNING
                        bannerMessage = context.getString(R.string.cis_onboarding_desktop_wallpaper_failed)
                    }
            }
        },
        onExtractDesktopColors = {
            scope.launch {
                WallpaperThemeEngine.extractSystemDesktopColorsOnly(context)
                    .onSuccess { swatches ->
                        val primarySeed = swatches.firstOrNull() ?: ColorTokens.FallbackAccentSeedArgb
                        repository.campusServicesRepository.saveExtractedDesktopSwatches(
                            primarySeedArgb = primarySeed,
                            extractedSwatches = swatches
                        )
                        bannerTone = XPeachFeedbackTone.SUCCESS
                        bannerMessage = context.getString(R.string.cis_onboarding_desktop_color_applied)
                    }
                    .onFailure {
                        bannerTone = XPeachFeedbackTone.WARNING
                        bannerMessage = context.getString(R.string.cis_onboarding_desktop_color_failed)
                    }
            }
        },
        onPickGalleryWallpaper = { wallpaperPickerLauncher.launch("image/*") },
        onClearWallpaper = {
            scope.launch {
                repository.campusServicesRepository.clearCustomWallpaperTheme()
                bannerTone = XPeachFeedbackTone.INFO
                bannerMessage = context.getString(R.string.cis_onboarding_wallpaper_cleared)
            }
        },
        onSelectThemeMode = { mode -> scope.launch { repository.campusServicesRepository.setThemeMode(mode) } },
        onToggleDynamicColor = { enabled -> scope.launch { repository.campusServicesRepository.setUseDynamicColor(enabled) } },
        onSelectPalette = { key, seed -> scope.launch { repository.campusServicesRepository.setThemePalette(key, seed) } },
        onUpdateGlassParams = { alpha, blurDp, cardAlpha ->
            scope.launch {
                repository.campusServicesRepository.updateWallpaperVisualParams(
                    alpha = alpha,
                    blurDp = blurDp,
                    cardAlpha = cardAlpha
                )
            }
        },
        onOpenSchoolCenter = onOpenSchoolCenter,
        onSelectCampusId = { campusId ->
            scope.launch {
                repository.campusServicesRepository.setSelectedCampusId(campusId)
                bannerTone = XPeachFeedbackTone.SUCCESS
                bannerMessage = context.getString(
                    when (campusId) {
                        "lianhuajie" -> R.string.cis_onboarding_campus_lianhuajie_set
                        "songshanlu" -> R.string.cis_onboarding_campus_songshanlu_set
                        else -> R.string.cis_onboarding_campus_auto_set
                    }
                )
            }
        },
        onRequestLocationPermission = {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        },
        onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !reminderPermSnapshot.notificationPermissionGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                runCatching { context.startActivity(ReminderPermissions.buildNotificationSettingsIntent(context)) }
            }
        },
        onOpenExactAlarmSettings = {
            runCatching { context.startActivity(ReminderPermissions.buildExactAlarmSettingsIntent(context)) }
        },
        onToggleRemindersEnabled = { enabled ->
            scope.launch { repository.campusServicesRepository.updateReminderGlobalConfig { it.copy(enabled = enabled) } }
        },
        onSelectClassLeadMinutes = { minutes ->
            scope.launch { repository.campusServicesRepository.updateReminderGlobalConfig { it.copy(classLeadMinutes = minutes) } }
        },
        onDismissSyncStatus = { academicSyncState = academicSyncState.copy(statusMessage = null) },
        onTriggerAcademicSync = { studentId, plainPwd, xnm, xqm ->
            scope.launch {
                academicSyncState = OnboardingAcademicSyncUiState(
                    isSyncing = true,
                    statusMessage = context.getString(R.string.cis_onboarding_academic_syncing_status),
                    isError = false
                )
                val result = HautLiveAcademicClient.fetchLiveAcademicData(
                    studentId = studentId,
                    passwordPlain = plainPwd,
                    xnm = xnm,
                    xqm = xqm
                )
                result.onSuccess { syncData ->
                    val applied = runCatching {
                        repository.syncOrchestrator.applyLiveSyncData(syncData, overwriteUserConflicts = false)
                    }
                    if (applied.isFailure) {
                        academicSyncState = OnboardingAcademicSyncUiState(
                            isSyncing = false,
                            statusMessage = context.getString(R.string.cis_onboarding_academic_save_failed),
                            isError = true
                        )
                        return@onSuccess
                    }
                    val saved = runCatching {
                        repository.syncOrchestrator.saveAuthorizedSyncCredentials(studentId, plainPwd, xnm, xqm)
                    }
                    repository.syncOrchestrator.setAutoSyncEnabled(saved.isSuccess)
                    academicSyncState = OnboardingAcademicSyncUiState(
                        isSyncing = false,
                        statusMessage = syncData.syncSummaryText() +
                            if (saved.isFailure) context.getString(R.string.cis_onboarding_academic_pwd_save_failed_suffix) else "",
                        isError = false
                    )
                    repository.campusServicesRepository.completeOnboarding()
                    WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
                }.onFailure { err ->
                    academicSyncState = OnboardingAcademicSyncUiState(
                        isSyncing = false,
                        statusMessage = err.message ?: context.getString(R.string.cis_onboarding_academic_login_failed),
                        isError = true
                    )
                }
            }
        },
        onOpenAdvancedImporter = onOpenAdvancedImporter,
        onLoadDemoSeedData = {
            scope.launch {
                runCatching { repository.timetableRepository.resetToDemoSeedData() }
                repository.campusServicesRepository.completeOnboarding()
                WidgetRefreshCoordinator.requestImmediateRefreshAll(context)
            }
        }
    )
}
