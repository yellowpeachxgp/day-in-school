package cn.edu.haut.campus.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.academic.GitHubReleaseUpdater
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedContent
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.feature.settings.root.academic.SettingsAcademicRouteSection
import cn.edu.haut.campus.feature.settings.root.data.SettingsDataRouteSection
import cn.edu.haut.campus.feature.settings.root.home.SettingsHomeRouteSection
import cn.edu.haut.campus.feature.settings.root.network.SettingsNetworkRouteSection
import cn.edu.haut.campus.feature.settings.root.theme.SettingsThemeRouteSection
import cn.edu.haut.campus.feature.settings.root.theme.isPinnedThemeFeedback
import cn.edu.haut.campus.feature.settings.root.ui.SyncHistoryDialog
import cn.edu.haut.campus.feature.settings.root.update.SettingsUpdateRouteSection
import cn.edu.haut.campus.feature.settings.root.update.SettingsUpdateViewModel
import cn.edu.haut.campus.feature.settings.state.SettingsTransientResetRegistry
import cn.edu.haut.campus.feature.settings.state.rememberSettingsSessionViewModelStoreOwner
import cn.edu.haut.campus.feature.settings.state.settingsSessionKey
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: CampusRepository,
    onBack: (() -> Unit)? = null,
    onNavigateToImporter: () -> Unit = {},
    onNavigateToMapWithRoom: (String) -> Unit = {},
    onNavigateToElectricity: () -> Unit = {},
    onNavigateToLibraryCatalog: () -> Unit = {},
    onNavigateToLibrarySeats: () -> Unit = {},
    onNavigateToCloudSeatBooking: () -> Unit = onNavigateToLibrarySeats,
    onNavigateToFocus: () -> Unit = {},
    onNavigateToEmptyClassrooms: () -> Unit = {},
    onNavigateToCommunity: () -> Unit = {},
    onNavigateToCompetitions: () -> Unit = onNavigateToCommunity,
    onNavigateToFeedbackChannels: () -> Unit = onNavigateToCommunity,
    onNavigateToMoments: () -> Unit = onNavigateToCommunity,
    onNavigateToSchoolCenter: () -> Unit = {},
    onNavigateToParcelHub: () -> Unit = {},
    onNavigateToXpeachCloud: () -> Unit = {},
    onNavigateToAutomation: () -> Unit = {},
    onNavigateToAiService: () -> Unit = {},
    onNavigateToKnowledgeQa: () -> Unit = {},
    onNavigateToInbox: () -> Unit = {},
    onNavigateToDorm: () -> Unit = {},
    onNavigateToTeamTime: () -> Unit = {},
    onNavigateToOpportunities: () -> Unit = {},
    onNavigateToProcedures: () -> Unit = {},
    onNavigateToFacilityRadar: () -> Unit = {},
    activeSchool: SchoolProfile = SchoolDirectory.hautProfile(),
    activeProfileLabel: String = "默认账号",
    resetTrigger: Int = 0,
    onNavigateToGlobalSearch: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val rootSessionKey = settingsSessionKey(repository.profileId, repository.sessionGeneration)
    val rootViewModelStoreOwner = rememberSettingsSessionViewModelStoreOwner(rootSessionKey)
    val transientResetRegistry = remember { SettingsTransientResetRegistry() }
    // GitHub Release 自动版本检测与在线拉取直装状态；ViewModel 与拆分前一样随根设置页创建。
    val currentInstalledVersion = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.18.0" }
            .getOrDefault("0.18.0")
    }
    val updateSessionKey = "settings-update-" + rootSessionKey
    val settingsUpdateViewModel: SettingsUpdateViewModel = viewModel(
        viewModelStoreOwner = rootViewModelStoreOwner,
        key = updateSessionKey,
        factory = SettingsUpdateViewModel.factory(
            repository = repository,
            currentInstalledVersion = currentInstalledVersion,
            apkDownloader = { info, proxy, onProgress ->
                GitHubReleaseUpdater.downloadReleaseApk(
                    context = context,
                    releaseInfo = info,
                    proxyConfig = proxy,
                    onProgress = onProgress
                )
            },
            apkInstaller = { file -> GitHubReleaseUpdater.triggerInstallApk(context, file) }
        )
    )
    // 拆分前同步/资料/更新等 remember 都挂在根 SettingsScreen；底栏切换导致根页退出时才统一重置。
    DisposableEffect(repository, transientResetRegistry) {
        onDispose { transientResetRegistry.resetAll() }
    }
    var showSystemSettingsMenu by remember { mutableStateOf(onBack != null) }

    BackHandler(enabled = showSystemSettingsMenu && onBack == null) {
        showSystemSettingsMenu = false
    }

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            showSystemSettingsMenu = false
            scrollState.animateScrollTo(0)
        }
    }

    val importAudits by repository.timetableRepository.importAuditsFlow.collectAsState(initial = emptyList())
    val currentTerm by repository.termRepository.currentTermFlow.collectAsState(initial = null)
    val calendarOverrides by repository.termRepository.calendarOverridesFlow.collectAsState(initial = emptyList())

    val today = remember { ZonedDateTime.now(HAUT_ZONE_ID).toLocalDate() }
    val resolvedWeekInfo = remember(today, currentTerm, calendarOverrides) {
        currentTerm?.let { TeachingWeekCalculator.resolveDate(today, it, calendarOverrides) }
    }

    var showImportHistoryDialog by remember { mutableStateOf(false) }
    var feedbackText by remember(rootSessionKey) { mutableStateOf<String?>(null) }

    SettingsRootScaffold(
        showSystemSettingsMenu = showSystemSettingsMenu,
        hasExternalBack = onBack != null,
        activeSchoolName = activeSchool.displayName,
        activeProfileLabel = activeProfileLabel,
        versionText = currentInstalledVersion,
        teachingWeek = resolvedWeekInfo?.teachingWeek,
        feedbackText = feedbackText,
        scrollState = scrollState,
        onNavigateBack = {
            if (onBack != null) {
                onBack()
            } else {
                showSystemSettingsMenu = false
                scope.launch { scrollState.animateScrollTo(0) }
            }
        },
        onOpenSystemSettings = {
            showSystemSettingsMenu = true
            scope.launch { scrollState.animateScrollTo(0) }
        },
        onNavigateToImporter = onNavigateToImporter,
        onShowImportHistory = { showImportHistoryDialog = true },
        onDismissFeedback = { feedbackText = null },
        profileHomeContent = {
            SettingsHomeRouteSection(
                repository = repository,
                activeSchool = activeSchool,
                onNavigateToImporter = onNavigateToImporter,
                onNavigateToElectricity = onNavigateToElectricity,
                onNavigateToLibraryCatalog = onNavigateToLibraryCatalog,
                onNavigateToLibrarySeats = onNavigateToLibrarySeats,
                onNavigateToCloudSeatBooking = onNavigateToCloudSeatBooking,
                onNavigateToFocus = onNavigateToFocus,
                onNavigateToEmptyClassrooms = onNavigateToEmptyClassrooms,
                onNavigateToCommunity = onNavigateToCommunity,
                onNavigateToCompetitions = onNavigateToCompetitions,
                onNavigateToFeedbackChannels = onNavigateToFeedbackChannels,
                onNavigateToMoments = onNavigateToMoments,
                onNavigateToSchoolCenter = onNavigateToSchoolCenter,
                onNavigateToParcelHub = onNavigateToParcelHub,
                onNavigateToXpeachCloud = onNavigateToXpeachCloud,
                onNavigateToAutomation = onNavigateToAutomation,
                onNavigateToAiService = onNavigateToAiService,
                onNavigateToKnowledgeQa = onNavigateToKnowledgeQa,
                onNavigateToInbox = onNavigateToInbox,
                onNavigateToGlobalSearch = onNavigateToGlobalSearch,
                onNavigateToDorm = onNavigateToDorm,
                onNavigateToTeamTime = onNavigateToTeamTime,
                onNavigateToOpportunities = onNavigateToOpportunities,
                onNavigateToProcedures = onNavigateToProcedures,
                onNavigateToFacilityRadar = onNavigateToFacilityRadar,
                onFeedback = { feedbackText = it },
                onRefreshWidgets = { WidgetRefreshCoordinator.requestImmediateRefreshAll(context) },
                onShowImportHistory = { showImportHistoryDialog = true },
                transientResetRegistry = transientResetRegistry,
                viewModelStoreOwner = rootViewModelStoreOwner
            )
        },
        systemSettingsContent = {
            SettingsAcademicRouteSection(
                repository = repository,
                onNavigateToImporter = onNavigateToImporter,
                onFeedback = { feedbackText = it },
                onRefreshWidgets = { WidgetRefreshCoordinator.requestImmediateRefreshAll(context) },
                viewModelStoreOwner = rootViewModelStoreOwner
            )

            SettingsThemeRouteSection(
                repository = repository,
                onFeedback = { feedbackText = it },
                currentFeedback = { feedbackText },
                onRefreshWidgets = { WidgetRefreshCoordinator.requestImmediateRefreshAll(context) },
                viewModelStoreOwner = rootViewModelStoreOwner
            )

            SettingsDataRouteSection(
                repository = repository,
                onBack = onBack,
                isHautCampus = activeSchool.id == SchoolDirectory.HAUT_SCHOOL_ID,
                onFeedback = { feedbackText = it },
                onRefreshWidgets = { WidgetRefreshCoordinator.requestImmediateRefreshAll(context) },
                viewModelStoreOwner = rootViewModelStoreOwner
            )

            SettingsNetworkRouteSection(
                repository = repository,
                onFeedback = { feedbackText = it },
                viewModelStoreOwner = rootViewModelStoreOwner
            )

            SettingsUpdateRouteSection(
                transientResetRegistry = transientResetRegistry,
                viewModel = settingsUpdateViewModel
            )
        }
    )

    if (showImportHistoryDialog) {
        SyncHistoryDialog(
            importAudits = importAudits,
            onDismiss = { showImportHistoryDialog = false }
        )
    }
}

/**
 * 设置/我的根壳纯 UI 容器：统一采用 [XPeachTheme.pageContainerBackground]、
 * 底部 `navigationBarsPadding() + SpacingTokens.FloatingDockClearance` 悬浮 Dock 避让、
 * 减少动画模式过渡与 `>= 48dp` 无障碍触控热区。
 */
@Composable
internal fun SettingsRootScaffold(
    showSystemSettingsMenu: Boolean,
    hasExternalBack: Boolean,
    activeSchoolName: String,
    activeProfileLabel: String,
    versionText: String,
    teachingWeek: Int?,
    feedbackText: String?,
    scrollState: ScrollState = rememberScrollState(),
    onNavigateBack: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onNavigateToImporter: () -> Unit,
    onShowImportHistory: () -> Unit,
    onDismissFeedback: () -> Unit,
    profileHomeContent: @Composable () -> Unit,
    systemSettingsContent: @Composable () -> Unit
) {
    val topBarActionModifier = Modifier.sizeIn(
        minWidth = TouchTargetTokens.MinInteractive,
        minHeight = TouchTargetTokens.MinInteractive
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .testTag("settings_root_container")
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(
                if (showSystemSettingsMenu) {
                    R.string.settings_home_tab_title_settings
                } else {
                    R.string.settings_home_tab_title_profile
                }
            ),
            subtitle = if (showSystemSettingsMenu) {
                stringResource(R.string.settings_home_settings_subtitle)
            } else {
                stringResource(R.string.settings_home_profile_subtitle_fmt, activeSchoolName, activeProfileLabel)
            },
            badgeText = if (showSystemSettingsMenu) {
                stringResource(R.string.settings_home_version_badge_fmt, versionText)
            } else {
                teachingWeek?.let { stringResource(R.string.settings_home_week_badge_fmt, it) }
            },
            navigationIcon = if (showSystemSettingsMenu || hasExternalBack) {
                {
                    XPeachIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.settings_home_cd_back),
                        onClick = onNavigateBack,
                        modifier = topBarActionModifier.testTag("settings_root_back_button")
                    )
                }
            } else {
                null
            },
            actions = {
                if (showSystemSettingsMenu) {
                    XPeachIconButton(
                        icon = Icons.Default.History,
                        contentDescription = stringResource(R.string.settings_home_cd_sync_history),
                        onClick = onShowImportHistory,
                        modifier = topBarActionModifier.testTag("settings_root_history_button")
                    )
                    XPeachIconButton(
                        icon = Icons.Default.CloudSync,
                        contentDescription = stringResource(R.string.settings_home_cd_academic_sync),
                        onClick = onNavigateToImporter,
                        modifier = topBarActionModifier.testTag("settings_root_sync_button")
                    )
                } else {
                    XPeachIconButton(
                        icon = Icons.Default.CloudSync,
                        contentDescription = stringResource(R.string.settings_home_cd_academic_sync),
                        onClick = onNavigateToImporter,
                        modifier = topBarActionModifier.testTag("settings_root_sync_button")
                    )
                    XPeachIconButton(
                        icon = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.settings_home_cd_open_settings),
                        onClick = onOpenSystemSettings,
                        modifier = topBarActionModifier.testTag("settings_root_settings_button")
                    )
                }
            }
        )

        // 搭配和卡片布局都在长页下方。回执单独占位，保留编辑处的滚动位置。
        val pinnedReceipt = isPinnedThemeFeedback(feedbackText)
        SettingsFeedbackBanner(
            feedbackText = feedbackText.takeIf { pinnedReceipt },
            onDismissFeedback = onDismissFeedback,
            modifier = Modifier.padding(horizontal = SpacingTokens.PageHorizontal)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Regular),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            SettingsFeedbackBanner(feedbackText.takeUnless { pinnedReceipt }, onDismissFeedback)

            ReducedAnimatedContent(
                targetState = showSystemSettingsMenu,
                transitionSpec = {
                    val direction = if (targetState) {
                        AnimatedContentTransitionScope.SlideDirection.Start
                    } else {
                        AnimatedContentTransitionScope.SlideDirection.End
                    }
                    (slideIntoContainer(
                        towards = direction,
                        animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
                    ) { it / 8 } + fadeIn(tween(MotionTokens.TrackMs))) togetherWith
                        (slideOutOfContainer(
                            towards = direction,
                            animationSpec = tween(MotionTokens.TrackMs, easing = FastOutSlowInEasing)
                        ) { it / 10 } + fadeOut(tween(MotionTokens.FastMs)))
                },
                label = "profileSettingsMenuTransition",
                modifier = Modifier.fillMaxWidth()
            ) { inSystemSettings ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                ) {
                    if (!inSystemSettings) {
                        profileHomeContent()
                    } else {
                        systemSettingsContent()
                    }
                }
            }

            // 预留系统导航栏与底部悬浮胶囊导航栏避让高度
            Spacer(
                modifier = Modifier
                    .testTag("settings_root_bottom_clearance")
                    .navigationBarsPadding()
                    .height(SpacingTokens.FloatingDockClearance)
            )
        }
    }
}

@Composable
private fun SettingsFeedbackBanner(
    feedbackText: String?,
    onDismissFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSingleColumn = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    ReducedAnimatedVisibility(
        visible = feedbackText != null,
        enter = expandVertically(tween(MotionTokens.MediumMs)) + fadeIn(tween(MotionTokens.ToggleMs)),
        exit = shrinkVertically(tween(MotionTokens.ToggleMs)) + fadeOut(tween(MotionTokens.FastMs)),
        label = "settingsRootFeedbackBanner"
    ) {
        feedbackText?.let { msg ->
            XPeachCard(
                modifier = modifier.fillMaxWidth().testTag("settings_root_feedback_card"),
                containerColor = XPeachTheme.primaryAccentCardColor,
                borderColor = Color.Transparent
            ) {
                val message: @Composable (Modifier) -> Unit = { textModifier ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = textModifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                val confirm: @Composable (Modifier) -> Unit = { buttonModifier ->
                    CampusTextButton(
                        label = stringResource(R.string.settings_home_feedback_ack),
                        onClick = onDismissFeedback,
                        modifier = buttonModifier.testTag("settings_root_feedback_dismiss")
                    )
                }
                if (isSingleColumn) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        message(Modifier)
                        confirm(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        message(Modifier.weight(1f).padding(end = SpacingTokens.Md))
                        confirm(Modifier)
                    }
                }
            }
        }
    }
}
