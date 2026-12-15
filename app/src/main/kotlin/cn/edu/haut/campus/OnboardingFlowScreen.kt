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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.haut.campus.core.academic.HautLiveSyncResult
import cn.edu.haut.campus.core.academic.syncSummaryText
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.TimetableDemoProfile
import cn.edu.haut.campus.core.designsystem.WallpaperThemeEngine
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.reminder.ReminderPermissions
import cn.edu.haut.campus.ui.onboarding.OnboardingAcademicSyncUiState
import cn.edu.haut.campus.ui.onboarding.OnboardingDemoDialog
import cn.edu.haut.campus.ui.onboarding.OnboardingFlowContent
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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
        subtitle = "选择导入方式，也可以稍后再导入"
    );
}

internal data class OnboardingAcademicSyncGateway(
    val fetchLiveAcademicData: suspend (
        studentId: String,
        passwordPlain: String,
        xnm: String,
        xqm: String
    ) -> Result<HautLiveSyncResult>,
    val applyLiveSyncData: suspend (HautLiveSyncResult) -> Unit = {},
    val saveAuthorizedSyncCredentials: suspend (
        studentId: String,
        passwordPlain: String,
        xnm: String,
        xqm: String
    ) -> Unit = { _, _, _, _ -> },
    val setAutoSyncEnabled: suspend (Boolean) -> Unit = {},
    val completeOnboarding: suspend () -> Unit = {},
    val requestWidgetRefresh: () -> Unit = {}
)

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
    val prefs by repository.campusServicesRepository.preferencesFlow.collectAsState(initial = AppPreferencesState())
    val wipe by repository.profileDataWiper.wipeState.collectAsState()
    val syncGateway = remember(repository, context, wipe) {
        // 旧协程持有旧网关，即使擦除完成后仍是同一会话，也不能借用新世代提交。
        val start = wipe
        OnboardingAcademicSyncGateway(
            fetchLiveAcademicData = { studentId, plainPwd, xnm, xqm ->
                repository.syncOrchestrator.fetchAcademicData(studentId, plainPwd, xnm, xqm, start)
            },
            applyLiveSyncData = { syncData ->
                repository.syncOrchestrator.applyLiveSyncData(syncData, overwriteUserConflicts = false, start = start)
            },
            saveAuthorizedSyncCredentials = { studentId, plainPwd, xnm, xqm ->
                repository.syncOrchestrator.saveAuthorizedSyncCredentials(studentId, plainPwd, xnm, xqm, start)
            },
            setAutoSyncEnabled = { repository.syncOrchestrator.setAutoSyncEnabled(it, start) },
            completeOnboarding = {
                if (start.allowsAccess) {
                    repository.profileDataWiper.withProfileDataAccess(start.generation, requireConfiguration = false) {
                        repository.campusServicesRepository.completeOnboarding()
                    }
                }
            },
            requestWidgetRefresh = { WidgetRefreshCoordinator.requestImmediateRefreshAll(context) }
        )
    }

    OnboardingFlowScreenHost(
        prefs = prefs,
        activeSchool = activeSchool,
        syncGateway = syncGateway,
        repository = repository,
        onOpenSchoolCenter = onOpenSchoolCenter,
        onOpenAdvancedImporter = onOpenAdvancedImporter
    )
}

@Composable
internal fun OnboardingFlowScreenHost(
    prefs: AppPreferencesState,
    activeSchool: SchoolProfile = SchoolDirectory.hautProfile(),
    syncGateway: OnboardingAcademicSyncGateway,
    repository: CampusRepository? = null,
    onOpenSchoolCenter: () -> Unit = {},
    onOpenAdvancedImporter: () -> Unit = {},
    initialStepIndex: Int = 0,
    openDemoProfile: () -> TimetableDemoProfile = { checkNotNull(repository).timetableRepository.openDemoProfile() }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val isHautSchool = activeSchool.id == SchoolDirectory.HAUT_SCHOOL_ID

    val steps = OnboardingWizardStep.entries
    var currentStepIndex by rememberSaveable {
        mutableIntStateOf(initialStepIndex.coerceIn(0, steps.lastIndex))
    }
    val activeStep = steps[currentStepIndex.coerceIn(0, steps.lastIndex)]
    val latestActiveStep by rememberUpdatedState(activeStep)
    val latestSchoolId by rememberUpdatedState(activeSchool.id)

    var bannerMessage by remember(activeStep, activeSchool.id, repository) { mutableStateOf<String?>(null) }
    var bannerTone by remember { mutableStateOf(XPeachFeedbackTone.INFO) }
    var academicSyncState by remember { mutableStateOf(OnboardingAcademicSyncUiState()) }
    var syncJob by remember { mutableStateOf<Job?>(null) }
    var syncGeneration by remember { mutableLongStateOf(0L) }

    fun cancelAcademicSync() {
        val activeJob = syncJob
        if (activeJob == null && !academicSyncState.isSyncing) return
        syncGeneration += 1L
        activeJob?.cancel()
        syncJob = null
        if (academicSyncState.isSyncing) {
            academicSyncState = OnboardingAcademicSyncUiState()
        }
    }

    fun navigateToStep(targetIndex: Int) {
        val clamped = targetIndex.coerceIn(0, steps.lastIndex)
        if (steps[clamped] != OnboardingWizardStep.ACADEMIC_DATA_SETUP) {
            cancelAcademicSync()
        }
        currentStepIndex = clamped
    }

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
                        repository?.campusServicesRepository?.saveCustomWallpaperTheme(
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

    // 离开第 4 步、切换学校或账号、引导页退栈时立即取消教务同步，防止旧请求继续写库、落盘凭据或强退引导
    DisposableEffect(activeStep, activeSchool.id, repository) {
        onDispose { cancelAcademicSync() }
    }

    // 演示只属于当前引导步骤和账号，不能随页面重建或切换学校恢复。
    var demoProfile by remember(activeStep, activeSchool.id, repository) { mutableStateOf<TimetableDemoProfile?>(null) }
    demoProfile?.let { OnboardingDemoDialog(it, onExit = { demoProfile = null }) }

    BackHandler(enabled = currentStepIndex > 0 && demoProfile == null) {
        navigateToStep(currentStepIndex - 1)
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
        onSelectStep = { target -> navigateToStep(target.ordinal) },
        onDismissBanner = { bannerMessage = null },
        onCompleteOnboarding = {
            cancelAcademicSync()
            scope.launch {
                syncGateway.completeOnboarding()
                syncGateway.requestWidgetRefresh()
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
                repository?.campusServicesRepository?.setUiDesignStyle(style.key)
                bannerTone = XPeachFeedbackTone.SUCCESS
                bannerMessage = context.getString(R.string.cis_onboarding_style_switched, style.label)
            }
        },
        onSyncDesktopWallpaper = {
            scope.launch {
                WallpaperThemeEngine.syncSystemDesktopWallpaper(context)
                    .onSuccess { res ->
                        repository?.campusServicesRepository?.saveCustomWallpaperTheme(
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
                        repository?.campusServicesRepository?.saveExtractedDesktopSwatches(primarySeed, swatches)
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
                repository?.campusServicesRepository?.clearCustomWallpaperTheme()
                bannerTone = XPeachFeedbackTone.INFO
                bannerMessage = context.getString(R.string.cis_onboarding_wallpaper_cleared)
            }
        },
        onSelectThemeMode = { mode -> scope.launch { repository?.campusServicesRepository?.setThemeMode(mode) } },
        onToggleDynamicColor = { enabled -> scope.launch { repository?.campusServicesRepository?.setUseDynamicColor(enabled) } },
        onSelectPalette = { key, seed -> scope.launch { repository?.campusServicesRepository?.setThemePalette(key, seed) } },
        onUpdateGlassParams = { alpha, blurDp, cardAlpha ->
            scope.launch { repository?.campusServicesRepository?.updateWallpaperVisualParams(alpha, blurDp, cardAlpha) }
        },
        onOpenSchoolCenter = onOpenSchoolCenter,
        onSelectCampusId = { campusId ->
            scope.launch {
                repository?.campusServicesRepository?.setSelectedCampusId(campusId)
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
            scope.launch { repository?.campusServicesRepository?.updateReminderGlobalConfig { it.copy(enabled = enabled) } }
        },
        onSelectClassLeadMinutes = { minutes ->
            scope.launch { repository?.campusServicesRepository?.updateReminderGlobalConfig { it.copy(classLeadMinutes = minutes) } }
        },
        onDismissSyncStatus = { academicSyncState = academicSyncState.copy(statusMessage = null) },
        onTriggerAcademicSync = { studentId, plainPwd, xnm, xqm ->
            if (activeStep != OnboardingWizardStep.ACADEMIC_DATA_SETUP) return@OnboardingFlowContent
            cancelAcademicSync()
            val startedSchoolId = activeSchool.id
            val start = repository?.profileDataWiper?.wipeState?.value
            if (start?.allowsAccess == false) return@OnboardingFlowContent
            val generation = syncGeneration + 1L
            syncGeneration = generation
            academicSyncState = OnboardingAcademicSyncUiState(
                isSyncing = true,
                statusMessage = context.getString(R.string.cis_onboarding_academic_syncing_status),
                isError = false
            )
            fun isSyncStillValid(): Boolean =
                syncGeneration == generation &&
                    repository?.profileDataWiper?.wipeState?.value == start &&
                    latestActiveStep == OnboardingWizardStep.ACADEMIC_DATA_SETUP &&
                    latestSchoolId == startedSchoolId

            val launchedJob = scope.launch {
                try {
                    coroutineContext.ensureActive()
                    val result = syncGateway.fetchLiveAcademicData(studentId, plainPwd, xnm, xqm)
                    coroutineContext.ensureActive()
                    if (!isSyncStillValid()) return@launch

                    if (result.isFailure) {
                        val err = result.exceptionOrNull()
                        if (err is CancellationException) throw err
                        if (!isSyncStillValid()) return@launch
                        academicSyncState = OnboardingAcademicSyncUiState(
                            isSyncing = false,
                            statusMessage = err?.message
                                ?: context.getString(R.string.cis_onboarding_academic_login_failed),
                            isError = true
                        )
                        return@launch
                    }

                    val syncData = result.getOrThrow()
                    val applied = try {
                        syncGateway.applyLiveSyncData(syncData)
                        true
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        false
                    }
                    coroutineContext.ensureActive()
                    if (!isSyncStillValid()) return@launch

                    if (!applied) {
                        academicSyncState = OnboardingAcademicSyncUiState(
                            isSyncing = false,
                            statusMessage = context.getString(R.string.cis_onboarding_academic_save_failed),
                            isError = true
                        )
                        return@launch
                    }

                    val saved = try {
                        syncGateway.saveAuthorizedSyncCredentials(studentId, plainPwd, xnm, xqm)
                        true
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        false
                    }
                    coroutineContext.ensureActive()
                    if (!isSyncStillValid()) return@launch

                    syncGateway.setAutoSyncEnabled(saved)
                    coroutineContext.ensureActive()
                    if (!isSyncStillValid()) return@launch

                    academicSyncState = OnboardingAcademicSyncUiState(
                        isSyncing = false,
                        statusMessage = syncData.syncSummaryText() +
                            if (!saved) {
                                context.getString(R.string.cis_onboarding_academic_pwd_save_failed_suffix)
                            } else {
                                ""
                            },
                        isError = false
                    )
                    syncGateway.completeOnboarding()
                    if (isSyncStillValid()) syncGateway.requestWidgetRefresh()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    if (isSyncStillValid()) {
                        academicSyncState = OnboardingAcademicSyncUiState(
                            isSyncing = false,
                            statusMessage = context.getString(R.string.cis_onboarding_academic_save_failed),
                            isError = true
                        )
                    }
                } finally {
                    if (syncGeneration == generation) {
                        syncJob = null
                        if (academicSyncState.isSyncing) {
                            academicSyncState = academicSyncState.copy(isSyncing = false)
                        }
                    }
                }
            }
            if (syncGeneration == generation && launchedJob.isActive) {
                syncJob = launchedJob
            }
        },
        onOpenAdvancedImporter = onOpenAdvancedImporter,
        onPreviewDemo = {
            if (latestActiveStep != OnboardingWizardStep.ACADEMIC_DATA_SETUP ||
                latestSchoolId != SchoolDirectory.HAUT_SCHOOL_ID || demoProfile != null
            ) return@OnboardingFlowContent
            cancelAcademicSync()
            try {
                demoProfile = openDemoProfile()
                bannerMessage = null
            } catch (_: Exception) {
                bannerTone = XPeachFeedbackTone.WARNING
                bannerMessage = context.getString(R.string.cis_onboarding_demo_failed)
            }
        }
    )
}
