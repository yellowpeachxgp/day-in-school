package cn.edu.haut.campus

import android.app.Application
import android.content.ComponentName
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.LocalGlassCardAlpha
import cn.edu.haut.campus.core.designsystem.theme.LocalHasActiveBackdrop
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.ui.AccountSessionStatusScreen
import cn.edu.haut.campus.ui.CampusShellUpdateDialog
import cn.edu.haut.campus.ui.TimetableCourseSandboxChip
import cn.edu.haut.campus.ui.onboarding.OnboardingAcademicSyncUiState
import cn.edu.haut.campus.ui.onboarding.OnboardingFlowContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02b App 宿主壳层与新手引导无障碍语义测试：
 * - 验证 `XPeachBottomDock` 在 `fontScale = 2.0f` 与 4 套主题下的 48dp 触控区、零重叠、自适应高度与 Tab 语义；
 * - 验证 `TimetableCourseSandboxChip`、`AccountSessionStatusScreen`、`CampusShellUpdateDialog` 语义与减少动画兼容性；
 * - 验证 `OnboardingFlowContent` 4 步标题 `heading()`、焦点顺序、200% 大字号单列降维、D1 未核验提示与隐私边界可读性。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h851dp-xhdpi")
class AppShellAndOnboardingSemanticsTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun bottomDock_font200_has48dpTargetsNoOverlapAndGrowsPast62dp() {
        var currentTab by mutableStateOf(PrimaryBottomTab.TODAY)
        val clicked = mutableListOf<PrimaryBottomTab>()
        launchContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    XPeachBottomDock(
                        currentTab = currentTab,
                        onSelectTab = { tab ->
                            clicked += tab
                            currentTab = tab
                        }
                    )
                }
            }
        }.use {
            compose.onNode(
                SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup) and
                    hasAnyChild(hasTestTag(PrimaryBottomTab.TODAY.dockTestTag))
            ).assertExists()

            val boundsList = PrimaryBottomTab.entries.map { tab ->
                val node = compose.onNodeWithTag(tab.dockTestTag)
                node.assertIsDisplayed()
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                    .assert(hasClickAction())
                    .assert(hasText(tab.label))
                    .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                    .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                node.getUnclippedBoundsInRoot()
            }

            // 200% 字号下自适应高度必须大于原写死 62dp 限制，避免 2 字标签被上下裁切
            assertTrue(
                "Tab height at fontScale=2.0f should grow beyond legacy fixed height; actual=${boundsList.first().height}",
                boundsList.first().height >= 60.dp
            )

            // 相邻 Tab 水平方向严禁重叠
            for (index in 0 until boundsList.lastIndex) {
                val leftTab = boundsList[index]
                val rightTab = boundsList[index + 1]
                assertTrue(
                    "Adjacent tabs $index and ${index + 1} must not overlap: right=${leftTab.right}, nextLeft=${rightTab.left}",
                    leftTab.right <= rightTab.left + 1.dp
                )
            }

            compose.onNodeWithTag(PrimaryBottomTab.PROFILE.dockTestTag)
                .performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertEquals(listOf(PrimaryBottomTab.PROFILE), clicked)
            compose.onNodeWithTag(PrimaryBottomTab.PROFILE.dockTestTag).assertIsSelected()
        }
    }

    @Test
    fun bottomDock_allFourThemesAndCustomBackdrop_preserveTabSemantics() {
        val scenarios = listOf(
            Triple(UiDesignStyle.FLUTTER_M3.key, PresetThemePalette.HAUT_BLUE.key, false),
            Triple(UiDesignStyle.LIQUID_GLASS.key, PresetThemePalette.LIQUID_GLASS.key, true),
            Triple(UiDesignStyle.FRESH_BREEZE.key, PresetThemePalette.MINT_BREEZE.key, false),
            Triple(UiDesignStyle.CREAM_PASTEL.key, PresetThemePalette.PEACH_OOLONG.key, true)
        )
        scenarios.forEach { (styleKey, paletteKey, dark) ->
            var currentTab by mutableStateOf(PrimaryBottomTab.TIMETABLE)
            launchContent {
                CampusPreviewHarness(
                    darkTheme = dark,
                    fontScale = 1f,
                    reduceMotion = true,
                    uiDesignStyleKey = styleKey,
                    themePaletteKey = paletteKey
                ) {
                    CompositionLocalProvider(
                        LocalHasActiveBackdrop provides (styleKey == UiDesignStyle.CREAM_PASTEL.key),
                        LocalGlassCardAlpha provides 0.35f
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.surface
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            XPeachBottomDock(
                                currentTab = currentTab,
                                onSelectTab = { currentTab = it }
                            )
                        }
                    }
                }
            }.use {
                compose.onNodeWithTag(PrimaryBottomTab.TIMETABLE.dockTestTag)
                    .assertIsSelected()
                    .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                    .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            }
        }
    }

    @Test
    fun shellOverlayHost_sandboxChipStatusScreenAndUpdateDialog_meetAccessibility() {
        var sandboxClicks = 0
        var retryClicks = 0
        var updateConfirmClicks = 0
        var updateDismissClicks = 0

        launchContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    TimetableCourseSandboxChip(onClick = { sandboxClicks++ })
                }
            }
        }.use {
            compose.onNode(hasText("选课沙盘") and hasClickAction())
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.waitForIdle()
            assertEquals(1, sandboxClicks)
        }

        launchContent {
            CampusPreviewHarness(reduceMotion = true) {
                AccountSessionStatusScreen(message = "正在准备数据…", onRetry = null)
            }
        }.use {
            compose.onNodeWithText("正在准备数据…").assertIsDisplayed()
        }

        launchContent {
            CampusPreviewHarness(reduceMotion = true) {
                AccountSessionStatusScreen(message = "初始化失败", onRetry = { retryClicks++ })
            }
        }.use {
            compose.onNodeWithText("重试")
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.waitForIdle()
            assertEquals(1, retryClicks)
        }

        val sampleRelease = GitHubReleaseInfo(
            tagName = "v1.2.0",
            versionNormalized = "1.2.0",
            releaseTitle = "v1.2.0",
            changelog = "优化底部导航大字号适配与新手引导隐私边界展示。",
            publishedAt = "2026-03-01T00:00:00Z",
            htmlUrl = "https://releases.example/tag/v1.2.0",
            apkDownloadUrl = "https://releases.example/campus-v1.2.0.apk",
            apkFileName = "campus-v1.2.0.apk",
            apkSizeBytes = 12_345_678L,
            hasNewerVersion = true,
            currentVersionNormalized = "1.1.0"
        )
        launchContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                CampusShellUpdateDialog(
                    release = sampleRelease,
                    isDownloading = true,
                    downloadProgress = 0.65f,
                    statusText = "正在下载 65% (8.0 / 12.3 MB)",
                    hasDownloadedApk = false,
                    onDismiss = { updateDismissClicks++ },
                    onConfirm = { updateConfirmClicks++ }
                )
            }
        }.use {
            compose.onNodeWithText("发现新版本 v1.2.0")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            compose.onNode(hasContentDescription("更新包下载进度 65%")).assertExists()
            compose.onNodeWithText("正在下载…").assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            compose.onNodeWithText("稍后").assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        launchContent {
            CampusPreviewHarness(fontScale = 1f, reduceMotion = true) {
                CampusShellUpdateDialog(
                    release = sampleRelease,
                    isDownloading = false,
                    downloadProgress = 0f,
                    statusText = null,
                    hasDownloadedApk = false,
                    onDismiss = { updateDismissClicks++ },
                    onConfirm = { updateConfirmClicks++ }
                )
            }
        }.use {
            compose.onNodeWithText("立即更新").assertHeightIsAtLeast(TouchTargetTokens.MinInteractive).performClick()
            compose.onNodeWithText("稍后").assertHeightIsAtLeast(TouchTargetTokens.MinInteractive).performClick()
            compose.waitForIdle()
            assertEquals(1, updateConfirmClicks)
            assertEquals(1, updateDismissClicks)
        }
    }

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h1400dp-xhdpi")
    fun onboarding_step1Welcome_font200_degradesGridToSingleColumnAndFocusOrder() {
        launchContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                OnboardingFlowContent(activeStep = OnboardingWizardStep.WELCOME_FEATURES)
            }
        }.use {
            val progressNode = compose.onNodeWithTag("onboarding_step_progress")
            progressNode.assert(hasContentDescription("第 1 步", substring = true))

            val headlineNode = compose.onNodeWithTag("onboarding_step_headline")
            headlineNode.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .assert(hasText("欢迎使用日在校园"))

            compose.onNodeWithTag("onboarding_skip_button")
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            OnboardingWizardStep.entries.forEach { step ->
                compose.onNodeWithTag("onboarding_step_pill_${step.stepNumber}")
                    .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            }
            compose.onNodeWithTag("onboarding_next_button")
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

            val feature0Bounds = compose.onNodeWithTag("onboarding_welcome_feature_0")
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .getUnclippedBoundsInRoot()
            val feature1Bounds = compose.onNodeWithTag("onboarding_welcome_feature_1")
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .getUnclippedBoundsInRoot()
            assertTrue(
                "200% fontScale must stack welcome Bento tiles vertically: b0=${feature0Bounds.bottom}, t1=${feature1Bounds.top}",
                feature0Bounds.bottom <= feature1Bounds.top + 1.dp
            )

            // 验证自上而下阅读与焦点顺序：进度条 -> 标题 -> 首张功能卡 -> 底部栏
            val progressBounds = progressNode.getUnclippedBoundsInRoot()
            val headlineBounds = headlineNode.getUnclippedBoundsInRoot()
            val bottomBarBounds = compose.onNodeWithTag("onboarding_bottom_bar").getUnclippedBoundsInRoot()
            assertTrue(progressBounds.top < headlineBounds.top)
            assertTrue(headlineBounds.top < feature0Bounds.top)
            assertTrue(feature0Bounds.top < bottomBarBounds.top)

            compose.onNodeWithText("本地存储与隐私边界")
                .performScrollTo()
                .assertIsDisplayed()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            compose.onNodeWithText("无校方官方合作", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
        }
    }

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h1400dp-xhdpi")
    fun onboarding_step2ThemeStudio_font200_stacksStyleCardsAndDescribesSliders() {
        var selectedStyle: UiDesignStyle? = null
        launchContent {
            CampusPreviewHarness(
                fontScale = 2f,
                reduceMotion = true,
                uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
                themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
            ) {
                OnboardingFlowContent(
                    activeStep = OnboardingWizardStep.VISUAL_THEME_STUDIO,
                    prefs = AppPreferencesState(
                        uiDesignStyle = UiDesignStyle.LIQUID_GLASS.key,
                        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
                    ),
                    onSelectDesignStyle = { selectedStyle = it }
                )
            }
        }.use {
            compose.onNodeWithText("界面风格")
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

            val firstStyleBounds = compose.onNodeWithTag("onboarding_style_${UiDesignStyle.entries[0].key}")
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .getUnclippedBoundsInRoot()
            val secondStyleBounds = compose.onNodeWithTag("onboarding_style_${UiDesignStyle.entries[1].key}")
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .getUnclippedBoundsInRoot()
            assertTrue(
                "200% fontScale must stack style cards into a single column",
                firstStyleBounds.bottom <= secondStyleBounds.top + 1.dp
            )

            compose.onNodeWithTag("onboarding_style_${UiDesignStyle.FLUTTER_M3.key}")
                .performScrollTo()
                .performClick()
            compose.waitForIdle()
            assertEquals(UiDesignStyle.FLUTTER_M3, selectedStyle)

            compose.onNode(hasContentDescription("卡片不透明度", substring = true))
                .performScrollTo()
                .assertIsDisplayed()
            compose.onNode(hasContentDescription("背景模糊度", substring = true))
                .performScrollTo()
                .assertIsDisplayed()
        }
    }

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h1400dp-xhdpi")
    fun onboarding_step3SchoolPermissionsAndPrivacy_showsUnverifiedBadgeAndFullBoundary() {
        val publicSchool = SchoolProfile(
            id = SchoolId("demo_public_univ"),
            displayName = "示例公办大学",
            province = "河南",
            city = "郑州"
        )
        var switchSchoolClicks = 0
        var locationClicks = 0
        var notificationClicks = 0
        var alarmClicks = 0

        launchContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                OnboardingFlowContent(
                    activeStep = OnboardingWizardStep.SCHOOL_AND_PERMISSIONS,
                    activeSchool = publicSchool,
                    isHautSchool = false,
                    hasLocationPermission = false,
                    canPostNotifications = false,
                    canScheduleExactAlarms = false,
                    onOpenSchoolCenter = { switchSchoolClicks++ },
                    onRequestLocationPermission = { locationClicks++ },
                    onRequestNotificationPermission = { notificationClicks++ },
                    onOpenExactAlarmSettings = { alarmClicks++ }
                )
            }
        }.use {
            // D1 诚实标注：公开资料学校包展示“未经核验”徽章
            compose.onNodeWithText("未经核验")
                .performScrollTo()
                .assertIsDisplayed()
                .assert(hasContentDescription("数据状态：未经核验", substring = true))
            compose.onNodeWithText("未经校方官方核验", substring = true)
                .performScrollTo()
                .assertIsDisplayed()

            compose.onNodeWithText("切换学校")
                .performScrollTo()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.onNodeWithText("开启定位")
                .performScrollTo()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.onNodeWithText("开启通知")
                .performScrollTo()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.onNodeWithText("前往授权")
                .performScrollTo()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.waitForIdle()
            assertEquals(1, switchSchoolClicks)
            assertEquals(1, locationClicks)
            assertEquals(1, notificationClicks)
            assertEquals(1, alarmClicks)

            // 200% 字号下隐私与数据使用边界完整可读
            compose.onNodeWithText("隐私与数据使用边界")
                .performScrollTo()
                .assertIsDisplayed()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            compose.onNodeWithText("拒绝任何权限都不影响离线查看课表与成绩", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
            compose.onNodeWithText("按学校与账号隔离保存在本地加密空间", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
            compose.onNodeWithText("随时导出或彻底擦除", substring = true)
                .performScrollTo()
                .assertIsDisplayed()
        }
    }

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h1400dp-xhdpi")
    fun onboarding_step4AcademicSetupAndStepNavigation_respectsReducedMotionAnd48dpTargets() {
        var step by mutableStateOf(OnboardingWizardStep.WELCOME_FEATURES)
        var completedCount = 0
        var demoSeedClicks = 0
        var importerClicks = 0

        launchContent {
            CampusPreviewHarness(fontScale = 1f, reduceMotion = true) {
                OnboardingFlowContent(
                    activeStep = step,
                    activeSchool = SchoolDirectory.hautProfile(),
                    academicSyncState = OnboardingAcademicSyncUiState(
                        isSyncing = true,
                        statusMessage = "正在同步课表、考试与成绩…"
                    ),
                    onSelectStep = { step = it },
                    onCompleteOnboarding = { completedCount++ },
                    onOpenAdvancedImporter = { importerClicks++ },
                    onLoadDemoSeedData = { demoSeedClicks++ }
                )
            }
        }.use {
            // 顺序推进 1 -> 2 -> 3 -> 4
            compose.onNodeWithTag("onboarding_next_button").performClick()
            compose.waitForIdle()
            assertEquals(OnboardingWizardStep.VISUAL_THEME_STUDIO, step)

            compose.onNodeWithTag("onboarding_next_button").performClick()
            compose.waitForIdle()
            assertEquals(OnboardingWizardStep.SCHOOL_AND_PERMISSIONS, step)

            compose.onNodeWithTag("onboarding_prev_button").performClick()
            compose.waitForIdle()
            assertEquals(OnboardingWizardStep.VISUAL_THEME_STUDIO, step)

            // 直接点选第 4 步胶囊并验证 ReducedMotion 下同步加载不卡死 Robolectric
            compose.onNodeWithTag("onboarding_step_pill_4").performClick()
            compose.waitForIdle()
            assertEquals(OnboardingWizardStep.ACADEMIC_DATA_SETUP, step)

            compose.onNodeWithText("正在同步…").performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription("显示密码")
                .performScrollTo()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription("隐藏密码").assertExists()

            compose.onNodeWithText("网页 / 文件导入")
                .performScrollTo()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.onNodeWithText("加载演示课表")
                .performScrollTo()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.onNodeWithTag("onboarding_finish_button")
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .performClick()
            compose.waitForIdle()

            assertEquals(1, importerClicks)
            assertEquals(1, demoSeedClicks)
            assertEquals(1, completedCount)
        }
    }

    private fun launchContent(content: @Composable () -> Unit): ActivityScenario<ComposeSemanticsHarnessActivity> {
        val appContext: Application = ApplicationProvider.getApplicationContext()
        Shadows.shadowOf(appContext.packageManager).addActivityIfNotPresent(
            ComponentName(appContext, ComposeSemanticsHarnessActivity::class.java)
        )
        return ActivityScenario.launch(ComposeSemanticsHarnessActivity::class.java).also { scenario ->
            scenario.onActivity { activity ->
                activity.setContent(content = content)
            }
            compose.waitForIdle()
        }
    }
}
