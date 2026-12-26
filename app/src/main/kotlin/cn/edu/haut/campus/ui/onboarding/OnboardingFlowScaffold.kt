package cn.edu.haut.campus.ui.onboarding

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import cn.edu.haut.campus.OnboardingWizardStep
import cn.edu.haut.campus.R
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTokens
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedContent
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.SchoolProfile
import kotlin.math.roundToInt

/**
 * 新手引导纯展示与交互骨架（无 Repository / ActivityResult 副作用），
 * 供生产 [cn.edu.haut.campus.OnboardingFlowScreen]、Roborazzi 截图测试与无障碍语义测试直接复用。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingFlowContent(
    activeStep: OnboardingWizardStep,
    activeSchool: SchoolProfile = SchoolDirectory.hautProfile(),
    isHautSchool: Boolean = activeSchool.id == SchoolDirectory.HAUT_SCHOOL_ID,
    prefs: AppPreferencesState = AppPreferencesState(),
    bannerMessage: String? = null,
    bannerTone: XPeachFeedbackTone = XPeachFeedbackTone.INFO,
    hasLocationPermission: Boolean = false,
    canPostNotifications: Boolean = false,
    canScheduleExactAlarms: Boolean = false,
    academicSyncState: OnboardingAcademicSyncUiState = OnboardingAcademicSyncUiState(),
    onSelectStep: (OnboardingWizardStep) -> Unit = {},
    onDismissBanner: () -> Unit = {},
    onCompleteOnboarding: () -> Unit = {},
    onPinSampleWidget: () -> Unit = {},
    onSelectDesignStyle: (UiDesignStyle) -> Unit = {},
    onSyncDesktopWallpaper: () -> Unit = {},
    onExtractDesktopColors: () -> Unit = {},
    onPickGalleryWallpaper: () -> Unit = {},
    onClearWallpaper: () -> Unit = {},
    onSelectThemeMode: (String) -> Unit = {},
    onToggleDynamicColor: (Boolean) -> Unit = {},
    onSelectPalette: (String, Long?) -> Unit = { _, _ -> },
    onUpdateGlassParams: (Float?, Float?, Float?) -> Unit = { _, _, _ -> },
    onOpenSchoolCenter: () -> Unit = {},
    onSelectCampusId: (String) -> Unit = {},
    onRequestLocationPermission: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onOpenExactAlarmSettings: () -> Unit = {},
    onToggleRemindersEnabled: (Boolean) -> Unit = {},
    onSelectClassLeadMinutes: (Int) -> Unit = {},
    onDismissSyncStatus: () -> Unit = {},
    onTriggerAcademicSync: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onOpenAdvancedImporter: () -> Unit = {},
    onPreviewDemo: () -> Unit = {}
) {
    val steps = OnboardingWizardStep.entries
    val currentStepIndex = activeStep.ordinal.coerceIn(0, steps.lastIndex)
    val reducedMotion = XPeachTheme.reducedMotion
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    val animatedProgress by animateFloatAsState(
        targetValue = (currentStepIndex + 1).toFloat() / steps.size.toFloat(),
        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.MediumMs, reducedMotion),
        label = "onboardingStepProgress"
    )
    val progressA11y = stringResource(
        R.string.cis_onboarding_progress_a11y,
        activeStep.stepNumber,
        steps.size,
        activeStep.shortTitle
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 顶部步骤进度导航栏
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = XPeachTokens.Spacing.PageHorizontal, vertical = SpacingTokens.Lg)
                .semantics { isTraversalGroup = true },
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    modifier = Modifier.padding(vertical = SpacingTokens.Xs)
                ) {
                    XPeachStatusBadge(
                        text = stringResource(R.string.cis_onboarding_step_badge, activeStep.stepNumber, steps.size),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary
                    )
                    Text(
                        text = activeStep.shortTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                CampusTextButton(
                    label = stringResource(R.string.cis_onboarding_skip),
                    onClick = onCompleteOnboarding,
                    modifier = Modifier.testTag("onboarding_skip_button")
                )
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SizeTokens.IndicatorSm)
                    .clip(CircleShape)
                    .testTag("onboarding_step_progress")
                    .semantics { contentDescription = progressA11y },
                color = XPeachTheme.readablePrimary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            // 可点击步骤胶囊条（随 currentStep 自动滚动居中定位）
            val stepStripScrollState = rememberScrollState()
            var stripViewportWidth by remember { mutableIntStateOf(0) }
            val stepPillBounds = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }
            val activePillBounds = stepPillBounds[currentStepIndex]
            LaunchedEffect(
                currentStepIndex,
                activePillBounds,
                stripViewportWidth,
                stepStripScrollState.maxValue,
                reducedMotion
            ) {
                val maxScroll = stepStripScrollState.maxValue
                if (maxScroll <= 0) return@LaunchedEffect
                val targetScroll = if (activePillBounds != null && stripViewportWidth > 0) {
                    val (pillLeft, pillWidth) = activePillBounds
                    val pillCenter = pillLeft + pillWidth / 2
                    (pillCenter - stripViewportWidth / 2).coerceIn(0, maxScroll)
                } else {
                    ((maxScroll.toFloat() * currentStepIndex) / steps.lastIndex.coerceAtLeast(1))
                        .roundToInt()
                        .coerceIn(0, maxScroll)
                }
                if (reducedMotion) {
                    stepStripScrollState.scrollTo(targetScroll)
                } else {
                    stepStripScrollState.animateScrollTo(targetScroll)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { stripViewportWidth = it.width }
                    .horizontalScroll(stepStripScrollState)
                    .semantics { selectableGroup() },
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                steps.forEachIndexed { idx, step ->
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_onboarding_step_pill, step.stepNumber, step.shortTitle),
                        selected = idx == currentStepIndex,
                        compact = false,
                        onClick = { onSelectStep(step) },
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                val bounds = coords.positionInParent().x.roundToInt() to coords.size.width
                                if (stepPillBounds[idx] != bounds) {
                                    stepPillBounds[idx] = bounds
                                }
                            }
                            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                            .testTag("onboarding_step_pill_${step.stepNumber}")
                    )
                }
            }

            XPeachFeedbackBanner(
                message = bannerMessage,
                tone = bannerTone,
                onDismiss = onDismissBanner
            )
        }

        // 主体步骤内容区（严格遵循 LocalReducedMotion）
        ReducedAnimatedContent(
            targetState = activeStep,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                val slideDir = if (forward) {
                    AnimatedContentTransitionScope.SlideDirection.Start
                } else {
                    AnimatedContentTransitionScope.SlideDirection.End
                }
                (slideIntoContainer(
                    towards = slideDir,
                    animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
                ) { it / 8 } + fadeIn(tween(MotionTokens.TrackMs))) togetherWith (slideOutOfContainer(
                    towards = slideDir,
                    animationSpec = tween(MotionTokens.TrackMs, easing = FastOutSlowInEasing)
                ) { it / 10 } + fadeOut(tween(MotionTokens.FastMs)))
            },
            label = "onboardingStepContent",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { step ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = XPeachTokens.Spacing.PageHorizontal, vertical = SpacingTokens.Sm)
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = step.headline,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .testTag("onboarding_step_headline")
                            .semantics { heading() }
                    )
                    Text(
                        text = step.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when (step) {
                    OnboardingWizardStep.WELCOME_FEATURES -> OnboardingWelcomeFeaturesStep(
                        activeSchool = activeSchool,
                        onJumpToStep = onSelectStep,
                        onPinSampleWidget = onPinSampleWidget
                    )

                    OnboardingWizardStep.VISUAL_THEME_STUDIO -> OnboardingVisualThemeStudioStep(
                        prefs = prefs,
                        onSelectDesignStyle = onSelectDesignStyle,
                        onSyncDesktopWallpaper = onSyncDesktopWallpaper,
                        onExtractDesktopColors = onExtractDesktopColors,
                        onPickGalleryWallpaper = onPickGalleryWallpaper,
                        onClearWallpaper = onClearWallpaper,
                        onSelectThemeMode = onSelectThemeMode,
                        onToggleDynamicColor = onToggleDynamicColor,
                        onSelectPalette = onSelectPalette,
                        onUpdateGlassParams = onUpdateGlassParams
                    )

                    OnboardingWizardStep.SCHOOL_AND_PERMISSIONS -> OnboardingSchoolAndPermissionsStep(
                        activeSchool = activeSchool,
                        isHautSchool = isHautSchool,
                        prefs = prefs,
                        hasLocationPermission = hasLocationPermission,
                        canPostNotifications = canPostNotifications,
                        canScheduleExactAlarms = canScheduleExactAlarms,
                        onOpenSchoolCenter = onOpenSchoolCenter,
                        onSelectCampusId = onSelectCampusId,
                        onRequestLocationPermission = onRequestLocationPermission,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                        onToggleRemindersEnabled = onToggleRemindersEnabled,
                        onSelectClassLeadMinutes = onSelectClassLeadMinutes
                    )

                    OnboardingWizardStep.ACADEMIC_DATA_SETUP -> OnboardingAcademicDataSetupStep(
                        activeSchool = activeSchool,
                        isHautSchool = isHautSchool,
                        initialXnm = prefs.syncXnm,
                        initialXqm = prefs.syncXqm,
                        syncState = academicSyncState,
                        onDismissSyncStatus = onDismissSyncStatus,
                        onTriggerAcademicSync = onTriggerAcademicSync,
                        onOpenAdvancedImporter = onOpenAdvancedImporter,
                        onPreviewDemo = onPreviewDemo,
                        onSkipToHome = onCompleteOnboarding
                    )
                }

                Spacer(modifier = Modifier.height(SpacingTokens.Lg))
            }
        }

        // 底部固定操作栏
        OnboardingBottomActionBar(
            currentStepIndex = currentStepIndex,
            steps = steps,
            schoolDisplayName = activeSchool.displayName,
            isLargeFont = isLargeFont,
            onPrevStep = { onSelectStep(steps[(currentStepIndex - 1).coerceAtLeast(0)]) },
            onNextStep = { onSelectStep(steps[(currentStepIndex + 1).coerceAtMost(steps.lastIndex)]) },
            onFinish = onCompleteOnboarding
        )
    }
}

@Composable
private fun OnboardingBottomActionBar(
    currentStepIndex: Int,
    steps: List<OnboardingWizardStep>,
    schoolDisplayName: String,
    isLargeFont: Boolean,
    onPrevStep: () -> Unit,
    onNextStep: () -> Unit,
    onFinish: () -> Unit
) {
    val primaryButton: @Composable (Modifier) -> Unit = { buttonModifier ->
        if (currentStepIndex < steps.lastIndex) {
            val nextLabel = stringResource(
                R.string.cis_onboarding_next_with_title,
                steps[currentStepIndex + 1].shortTitle
            )
            val buttonShape = RoundedCornerShape(
                if (XPeachTheme.isLiquidGlass) RadiusTokens.Pill else RadiusTokens.Control
            )
            Button(
                onClick = onNextStep,
                shape = buttonShape,
                contentPadding = PaddingValues(
                    horizontal = SpacingTokens.ButtonHorizontal,
                    vertical = SpacingTokens.ButtonVertical
                ),
                modifier = buttonModifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.ActionButtonMinWidth,
                        minHeight = TouchTargetTokens.ActionButtonMinHeight
                    )
                    .testTag("onboarding_next_button")
            ) {
                Text(
                    text = nextLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.width(SpacingTokens.Sm))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(SizeTokens.IconSm)
                )
            }
        } else {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_onboarding_finish),
                leadingIcon = Icons.Rounded.CheckCircle,
                onClick = onFinish,
                modifier = buttonModifier.testTag("onboarding_finish_button")
            )
        }
    }

    XPeachGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = XPeachTokens.Spacing.PageHorizontal, vertical = SpacingTokens.Regular)
            .testTag("onboarding_bottom_bar")
            .semantics { isTraversalGroup = true },
        shape = RoundedCornerShape(RadiusTokens.LiquidCard),
        contentPadding = PaddingValues(horizontal = SpacingTokens.CardInnerHorizontal, vertical = SpacingTokens.Regular)
    ) {
        if (isLargeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                primaryButton(Modifier.fillMaxWidth())
                if (currentStepIndex > 0) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_onboarding_prev),
                        leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                        onClick = onPrevStep,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_prev_button")
                    )
                } else {
                    Text(
                        text = schoolDisplayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentStepIndex > 0) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_onboarding_prev),
                        leadingIcon = Icons.AutoMirrored.Rounded.ArrowBack,
                        onClick = onPrevStep,
                        modifier = Modifier.testTag("onboarding_prev_button")
                    )
                } else {
                    Text(
                        text = schoolDisplayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                primaryButton(Modifier)
            }
        }
    }
}
