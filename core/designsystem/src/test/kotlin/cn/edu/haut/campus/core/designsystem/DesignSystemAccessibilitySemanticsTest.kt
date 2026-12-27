package cn.edu.haut.campus.core.designsystem

import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedContent
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * N-01 Compose 无障碍语义测试：
 * - 验证全部 7+1 种 ProvenanceBadge 的 contentDescription、图标/文案及可点击热区 >= 48dp；
 * - 验证全部 9 种非内容态 + Content 容器的标题语义、contentDescription、操作按钮 >= 48dp 与焦点顺序；
 * - 验证 Reduced Motion（减少动画模式）、200% 字号同步与既有共享原语零像素无障碍语义。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class DesignSystemAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allProvenanceBadgesHaveDistinctContentDescriptionsAnd48dpClickableTargets() {
        val clicked = mutableListOf<ProvenanceBadgeKind>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    ProvenanceBadgeKind.entries.forEach { kind ->
                        ProvenanceBadge(
                            kind = kind,
                            detailHint = "来源-${kind.name}",
                            onClick = { clicked += kind },
                            modifier = Modifier.testTag("badge_${kind.name}")
                        )
                    }
                }
            }
        }

        val seenDescriptions = mutableSetOf<String>()
        for (kind in ProvenanceBadgeKind.entries) {
            val node = composeRule.onNodeWithTag("badge_${kind.name}")
            node.performScrollTo()
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

            val semanticsNode = node.fetchSemanticsNode()
            val desc = semanticsNode.config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("${kind.name} must include clickable basis prompt", desc.contains("点按可查看依据"))
            assertTrue("${kind.name} must include detail hint", desc.contains("来源-${kind.name}"))
            assertTrue("${kind.name} contentDescription must be unique", seenDescriptions.add(desc))

            node.performClick()
        }
        assertEquals(ProvenanceBadgeKind.entries, clicked)
    }

    @Test
    fun provenanceBadgeMapsCoreModelDataProvenanceAndStalenessDirectly() {
        val unverified = DataProvenance(
            providerId = "datapack.haut",
            schoolId = SchoolId("haut"),
            accountId = AccountId("acc_test"),
            sourceSystem = "校园公开资料包",
            trust = VerificationLevel.UNVERIFIED
        )
        val officialStale = unverified.copy(
            sourceSystem = "教务系统缓存",
            trust = VerificationLevel.SCHOOL_VERIFIED
        )

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(
                    modifier = Modifier.padding(SpacingTokens.Xl),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    ProvenanceBadge(provenance = unverified, modifier = Modifier.testTag("model_unverified"))
                    ProvenanceBadge(
                        provenance = officialStale,
                        staleness = Staleness.STALE,
                        modifier = Modifier.testTag("model_stale")
                    )
                }
            }
        }

        composeRule.onNodeWithTag("model_unverified")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
        val unverifiedDesc = composeRule.onNodeWithTag("model_unverified")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(unverifiedDesc.contains("未经核验"))
        assertTrue(unverifiedDesc.contains("校园公开资料包"))

        val staleDesc = composeRule.onNodeWithTag("model_stale")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(staleDesc.contains("数据陈旧"))
        assertTrue(staleDesc.contains("教务系统缓存"))
    }

    @Test
    fun allNineNonContentStatesHaveSemantics48dpActionsAndOrderedTraversal() {
        val invocations = mutableListOf<String>()
        val states: List<Pair<String, CampusViewState>> = listOf(
            "loading" to CampusViewState.Loading(title = "正在同步课表", description = "请稍候"),
            "empty" to CampusViewState.Empty(
                primaryAction = CampusStateAction("立即导入", onClick = { invocations += "empty_primary" }),
                secondaryAction = CampusStateAction("查看帮助", onClick = { invocations += "empty_secondary" })
            ),
            "partial" to CampusViewState.Partial(
                provenanceKind = ProvenanceBadgeKind.ESTIMATED,
                primaryAction = CampusStateAction("重新拉取", onClick = { invocations += "partial_primary" }),
                secondaryAction = CampusStateAction("忽略提示", onClick = { invocations += "partial_secondary" })
            ),
            "stale" to CampusViewState.Stale(
                lastUpdatedText = "2 小时前",
                primaryAction = CampusStateAction("立即刷新", onClick = { invocations += "stale_primary" }),
                secondaryAction = CampusStateAction("稍后再说", onClick = { invocations += "stale_secondary" })
            ),
            "error" to CampusViewState.Error(
                retryable = true,
                errorCode = "TIMEOUT",
                primaryAction = CampusStateAction("重试", onClick = { invocations += "error_primary" }),
                secondaryAction = CampusStateAction("诊断网络", onClick = { invocations += "error_secondary" })
            ),
            "needs_permission" to CampusViewState.NeedsPermission(
                permissionSummary = "需要日历与通知权限",
                primaryAction = CampusStateAction("前往授权", onClick = { invocations += "perm_primary" }),
                secondaryAction = CampusStateAction("暂不授权", onClick = { invocations += "perm_secondary" })
            ),
            "needs_login" to CampusViewState.NeedsLogin(
                primaryAction = CampusStateAction("前往登录", onClick = { invocations += "login_primary" }),
                secondaryAction = CampusStateAction("离线浏览", onClick = { invocations += "login_secondary" })
            ),
            "offline" to CampusViewState.Offline(
                primaryAction = CampusStateAction("重试连接", onClick = { invocations += "offline_primary" }),
                secondaryAction = CampusStateAction("查看缓存", onClick = { invocations += "offline_secondary" })
            ),
            "unsupported" to CampusViewState.Unsupported(
                capabilityState = CapabilityState.NOT_OPEN,
                primaryAction = CampusStateAction("查看说明", onClick = { invocations += "unsupported_primary" }),
                secondaryAction = CampusStateAction("返回上页", onClick = { invocations += "unsupported_secondary" })
            )
        )

        var currentIndex by mutableStateOf(0)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CampusStateView(state = states[currentIndex].second)
            }
        }

        states.forEachIndexed { idx, (key, state) ->
            currentIndex = idx
            composeRule.waitForIdle()

            val rootNode = composeRule.onNodeWithTag("campus_state_$key")
            rootNode.assertIsDisplayed()
            assertTrue(
                "$key root must be a traversal group",
                rootNode.fetchSemanticsNode().config[SemanticsProperties.IsTraversalGroup]
            )

            val summaryNode = composeRule.onNodeWithTag("campus_state_summary_$key")
            summaryNode.assertIsDisplayed()
            val summaryConfig = summaryNode.fetchSemanticsNode().config
            val summaryDesc = summaryConfig[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("$key summary must have non-blank contentDescription", summaryDesc.isNotBlank())
            val summaryOrder = summaryConfig[SemanticsProperties.TraversalIndex]

            // 确认标题带有 Heading 语义
            composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertIsDisplayed()

            if (state !is CampusViewState.Loading) {
                val primaryBtn = composeRule.onNodeWithTag("campus_state_primary_action_$key")
                val secondaryBtn = composeRule.onNodeWithTag("campus_state_secondary_action_$key")

                primaryBtn.assertIsDisplayed()
                    .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                    .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                secondaryBtn.assertIsDisplayed()
                    .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                    .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

                val primaryOrder = primaryBtn.fetchSemanticsNode().config[SemanticsProperties.TraversalIndex]
                val secondaryOrder = secondaryBtn.fetchSemanticsNode().config[SemanticsProperties.TraversalIndex]
                assertTrue("$key traversal order must be summary < primary", summaryOrder < primaryOrder)
                assertTrue("$key traversal order must be primary < secondary", primaryOrder < secondaryOrder)

                primaryBtn.performClick()
                secondaryBtn.performClick()
            } else {
                composeRule.onNodeWithTag("campus_state_loading_reduced_motion").assertIsDisplayed()
            }
        }

        // 8 个带动作的状态 × 2 个按钮 = 16 次回调
        assertEquals(16, invocations.size)
        // 验证 CapabilityState.NOT_OPEN 的中文文案在 Unsupported 中正确呈现
        composeRule.onNodeWithText("该功能当前处于学校系统未开放时段").assertIsDisplayed()
    }

    @Test
    fun stateContainerPreservesContentOnContentAndStaleOverlay() {
        var currentState by mutableStateOf<CampusViewState>(CampusViewState.Content)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CampusStateContainer(state = currentState) {
                    Text("已缓存的课表主内容")
                }
            }
        }

        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
        composeRule.onNodeWithText("已缓存的课表主内容").assertIsDisplayed()

        currentState = CampusViewState.Stale(
            lastUpdatedText = "昨天 21:00",
            primaryAction = CampusStateAction("立即刷新", onClick = {})
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        composeRule.onNodeWithText("数据陈旧").assertIsDisplayed()
        composeRule.onNodeWithText("已缓存的课表主内容").assertIsDisplayed()
    }

    @Test
    fun reducedMotionTruePropagatesAndEliminatesInfiniteLoadingAndTransitions() {
        var visible by mutableStateOf(true)

        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                userReducedMotion = true
            ) {
                val currentReduced = LocalReducedMotion.current
                Column {
                    Text("reduced_state=$currentReduced")
                    CampusStateView(state = CampusViewState.Loading())
                    ReducedAnimatedVisibility(visible = visible) {
                        Text("减少动画可见区块")
                    }
                    ReducedAnimatedContent(targetState = if (visible) "态A" else "态B") { label ->
                        Text(label)
                    }
                }
            }
        }

        // 减少动画模式下无无限旋转动画，默认 autoAdvance=true 的 waitForIdle 可直接收敛
        composeRule.waitForIdle()
        composeRule.onNodeWithText("reduced_state=true").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_reduced_motion").assertIsDisplayed()
        composeRule.onNodeWithText("减少动画可见区块").assertIsDisplayed()
        composeRule.onNodeWithText("态A").assertIsDisplayed()

        visible = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("减少动画可见区块").assertDoesNotExist()
        composeRule.onNodeWithText("态B").assertIsDisplayed()
    }

    @Test
    fun reducedMotionFalsePropagatesAndUsesIndeterminateLoadingIndicator() {
        // 渲染常规无限旋转 CircularProgressIndicator 前关闭自动时钟，手动推进到确定帧
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                userReducedMotion = false
            ) {
                val currentReduced = LocalReducedMotion.current
                Column {
                    Text("reduced_state=$currentReduced")
                    CampusStateView(state = CampusViewState.Loading())
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(160L)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithText("reduced_state=false").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_indeterminate").assertIsDisplayed()
    }

    @Test
    fun tokenizedButtonsAndSharedPrimitivesExposeExpectedAccessibilitySemantics() {
        var tabIdx by mutableStateOf(0)
        var switchChecked by mutableStateOf(false)
        var pillSelected by mutableStateOf(true)

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true, uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    XPeachTopBar(
                        title = "今日校园",
                        subtitle = "第 8 周",
                        onSubtitleClick = {},
                        actions = {
                            XPeachIconButton(
                                icon = Icons.Rounded.Refresh,
                                contentDescription = "刷新页面",
                                onClick = {}
                            )
                        }
                    )
                    XPeachSectionHeader(title = "状态分区")
                    XPeachSegmentedTabs(
                        items = listOf("日程", "待办"),
                        selectedIndex = tabIdx,
                        onSelect = { tabIdx = it }
                    )
                    XPeachFilterPill(
                        label = "仅看必修",
                        selected = pillSelected,
                        onClick = { pillSelected = !pillSelected },
                        modifier = Modifier.testTag("filter_pill")
                    )
                    XPeachSwitchRow(
                        title = "课前提醒",
                        checked = switchChecked,
                        onCheckedChange = { switchChecked = it },
                        modifier = Modifier.testTag("switch_row")
                    )
                    CampusMetricChart(
                        points = listOf(
                            CampusMetricPoint("周一", 3.2, "kWh"),
                            CampusMetricPoint("周二", 4.5, "kWh")
                        )
                    )
                    CampusPrimaryButton(label = "主按钮", onClick = {}, modifier = Modifier.testTag("btn_primary"))
                    CampusTonalButton(label = "柔和按钮", onClick = {}, modifier = Modifier.testTag("btn_tonal"))
                    CampusOutlinedButton(label = "描边按钮", onClick = {}, modifier = Modifier.testTag("btn_outlined"))
                    CampusTextButton(label = "文字按钮", onClick = {}, modifier = Modifier.testTag("btn_text"))
                }
            }
        }

        // 新建 4 类按钮全部 >= 48dp
        listOf("btn_primary", "btn_tonal", "btn_outlined", "btn_text").forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // 共享原语零像素无障碍语义验证
        composeRule.onNodeWithContentDescription("刷新页面")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        composeRule.onNodeWithTag("filter_pill")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "已选中"))
        composeRule.onNodeWithTag("switch_row")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "已关闭"))
        composeRule.onNodeWithContentDescription("待办")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertEquals(1, tabIdx)
        composeRule.onNodeWithContentDescription("日程")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(0, tabIdx)
        composeRule.onNodeWithContentDescription("趋势折线图", substring = true).assertExists()
    }

    @Test
    fun previewHarnessSyncs200PercentFontScaleAndPreserves48dpTargets() {
        var observedDensityScale = 0f
        var observedConfigScale = 0f

        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                observedDensityScale = LocalDensity.current.fontScale
                observedConfigScale = LocalConfiguration.current.fontScale
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
                ) {
                    ProvenanceBadge(kind = ProvenanceBadgeKind.OFFICIAL, onClick = {}, modifier = Modifier.testTag("p_200"))
                    CampusStateView(
                        state = CampusViewState.Error(
                            retryable = true,
                            primaryAction = CampusStateAction("立即重试同步", onClick = {}),
                            secondaryAction = CampusStateAction("查看诊断信息", onClick = {})
                        )
                    )
                }
            }
        }

        assertEquals(2f, observedDensityScale, 1e-4f)
        assertEquals(2f, observedConfigScale, 1e-4f)
        composeRule.onNodeWithTag("p_200")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("campus_state_primary_action_error")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("campus_state_secondary_action_error")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
    }

    @Test
    fun systemReducedMotionObserverUpdatesLocalReducedMotionDynamically() {
        val context = RuntimeEnvironment.getApplication()
        val resolver = context.contentResolver
        val originalScale = runCatching {
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)

        try {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            var mounted by mutableStateOf(true)

            composeRule.setContent {
                if (mounted) {
                    HautCampusTheme(
                        darkTheme = false,
                        themeMode = "LIGHT",
                        userReducedMotion = null
                    ) {
                        Text("dynamic_reduced=${LocalReducedMotion.current}")
                    }
                }
            }

            composeRule.waitForIdle()
            composeRule.onNodeWithText("dynamic_reduced=false").assertIsDisplayed()

            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            resolver.notifyChange(uri, null)
            ShadowLooper.idleMainLooper()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("dynamic_reduced=true").assertIsDisplayed()

            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            resolver.notifyChange(uri, null)
            ShadowLooper.idleMainLooper()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("dynamic_reduced=false").assertIsDisplayed()

            // 验证离开组合树后安全清理 ContentObserver，后续系统变更不会引发异常
            mounted = false
            composeRule.waitForIdle()
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
            resolver.notifyChange(uri, null)
            ShadowLooper.idleMainLooper()
        } finally {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, originalScale)
            resolver.notifyChange(uri, null)
        }
    }

    @Test
    fun switchRowExposesSingleSwitchSemanticsNodeInBothM3AndLiquidGlass() {
        var styleKey by mutableStateOf(UiDesignStyle.FLUTTER_M3.key)
        var checked by mutableStateOf(false)
        var toggleCount = 0

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true, uiDesignStyleKey = styleKey) {
                XPeachSwitchRow(
                    title = "自动同步课表",
                    subtitle = "仅在联网时刷新",
                    checked = checked,
                    onCheckedChange = {
                        checked = it
                        toggleCount += 1
                    },
                    modifier = Modifier.testTag("single_focus_switch_row")
                )
            }
        }

        // Flutter M3 模式下内外合并为唯一 Switch 焦点
        composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertCountEquals(1)
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch),
            useUnmergedTree = true
        ).assertCountEquals(1)

        composeRule.onNodeWithTag("single_focus_switch_row").performClick()
        composeRule.waitForIdle()
        assertEquals(true, checked)
        assertEquals(1, toggleCount)

        // Liquid Glass 模式下同样仅有唯一 Switch 焦点
        styleKey = UiDesignStyle.LIQUID_GLASS.key
        composeRule.waitForIdle()
        composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertCountEquals(1)
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch),
            useUnmergedTree = true
        ).assertCountEquals(1)

        composeRule.onNodeWithTag("single_focus_switch_row").performClick()
        composeRule.waitForIdle()
        assertEquals(false, checked)
        assertEquals(2, toggleCount)
    }

    @Test
    fun stateContainerSupportsOfflineCachedBannerAndFullOfflineFallback() {
        var currentState by mutableStateOf<CampusViewState>(
            CampusViewState.Offline(
                description = "已切换为离线只读视图",
                hasCachedContent = true
            )
        )
        var forceOverlay by mutableStateOf(false)

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CampusStateContainer(
                    state = currentState,
                    overlayContentOnOffline = forceOverlay
                ) {
                    Text("离线缓存课表正文")
                }
            }
        }

        // 1. Offline(hasCachedContent = true) 保留主内容并叠顶部横幅
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
        composeRule.onNodeWithText("离线缓存课表正文").assertIsDisplayed()

        // 2. Offline(hasCachedContent = false) + overlayContentOnOffline = true 同样保留主内容
        currentState = CampusViewState.Offline(hasCachedContent = false)
        forceOverlay = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithText("离线缓存课表正文").assertIsDisplayed()

        // 3. Offline(hasCachedContent = false) 且未开启 overlay 时展示完整离线卡并隐藏主内容
        forceOverlay = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithText("离线缓存课表正文").assertDoesNotExist()
    }

    @Test
    fun segmentedTabsMaintains36dpAt100PercentAndExpandsWithoutClippingAt200Percent() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = fontScale, reduceMotion = true) {
                Column(modifier = Modifier.padding(SpacingTokens.Xl)) {
                    XPeachSegmentedTabs(
                        items = listOf("今日", "课表", "学业"),
                        selectedIndex = 1,
                        onSelect = {},
                        modifier = Modifier.testTag("segmented_tabs_scale_check")
                    )
                }
            }
        }

        // 100% 字号下严格保持 36dp 零像素变动
        composeRule.onNodeWithTag("segmented_tabs_scale_check")
            .assertIsDisplayed()
            .assertHeightIsEqualTo(FlutterM3Tokens.SegmentedControlMinHeight)

        // 200% 字号下自然撑高（严格大于 36dp）且全部标签完整可见
        fontScale = 2f
        composeRule.waitForIdle()
        val expandedHeight = composeRule.onNodeWithTag("segmented_tabs_scale_check")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot().height
        assertTrue(
            "XPeachSegmentedTabs must expand beyond 36dp at 200% fontScale, actual=$expandedHeight",
            expandedHeight > FlutterM3Tokens.SegmentedControlMinHeight
        )
        composeRule.onNodeWithText("今日").assertIsDisplayed()
        composeRule.onNodeWithText("课表").assertIsDisplayed()
        composeRule.onNodeWithText("学业").assertIsDisplayed()
    }

    @Test
    fun pageContainerBackgroundAndHudSurfaceMinAlphaComplyWithVisualGuide() {
        var styleKey by mutableStateOf(UiDesignStyle.FLUTTER_M3.key)
        var paletteKey by mutableStateOf(PresetThemePalette.HAUT_BLUE.key)
        var observedPageBg = Color.Unspecified
        var observedSchemeBg = Color.Unspecified
        var observedHudAlpha = 0f

        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                uiDesignStyleKey = styleKey,
                themePaletteKey = paletteKey,
                wallpaperCardAlpha = 0.18f,
                userReducedMotion = true
            ) {
                observedPageBg = XPeachTheme.pageContainerBackground
                observedSchemeBg = MaterialTheme.colorScheme.background
                observedHudAlpha = XPeachTheme.hudSurfaceColor.alpha
                Text("theme_probe")
            }
        }

        composeRule.waitForIdle()
        assertEquals(observedSchemeBg, observedPageBg)

        styleKey = UiDesignStyle.FRESH_BREEZE.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedPageBg)

        styleKey = UiDesignStyle.CREAM_PASTEL.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedPageBg)

        styleKey = UiDesignStyle.LIQUID_GLASS.key
        paletteKey = PresetThemePalette.LIQUID_GLASS.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedPageBg)
        assertTrue(
            "hudSurfaceColor alpha must be >= 0.62f even at minimal glass alpha, actual=$observedHudAlpha",
            observedHudAlpha >= 0.62f
        )
    }

    @Test
    fun xPeachIconButtonFeedbackBannerAndSearchClearMeet48dpTargetsAt100And200PercentScale() {
        var fontScale by mutableStateOf(1f)
        var styleKey by mutableStateOf(UiDesignStyle.FLUTTER_M3.key)
        var query by mutableStateOf("高等数学")
        var iconClicks = 0
        var bannerActions = 0
        var bannerDismisses = 0

        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = false,
                fontScale = fontScale,
                reduceMotion = true,
                uiDesignStyleKey = styleKey
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
                ) {
                    XPeachIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "同步课表",
                        onClick = { iconClicks += 1 },
                        modifier = Modifier.testTag("n13c_icon_btn")
                    )
                    XPeachFeedbackBanner(
                        message = "当前为缓存快照，建议联网核对最新变更",
                        tone = XPeachFeedbackTone.WARNING,
                        actionLabel = "立即同步",
                        onAction = { bannerActions += 1 },
                        onDismiss = { bannerDismisses += 1 },
                        modifier = Modifier.testTag("n13c_feedback_banner")
                    )
                    XPeachSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "搜索课程或地点",
                        modifier = Modifier.testTag("n13c_search_field")
                    )
                }
            }
        }

        // 1. 100% 字号：三类控件触控热区均严格 >= 48dp
        val iconBtnNode = composeRule.onNodeWithTag("n13c_icon_btn")
        iconBtnNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()

        val bannerActionNode = composeRule.onNodeWithText("立即同步")
        bannerActionNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()

        val bannerDismissNode = composeRule.onNodeWithContentDescription("关闭提示")
        bannerDismissNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()

        val searchClearNode = composeRule.onNodeWithContentDescription("清空")
        searchClearNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        assertEquals(1, iconClicks)
        assertEquals(1, bannerActions)
        assertEquals(1, bannerDismisses)

        // 2. 切换 Liquid Glass + 200% 字号：热区仍 >= 48dp，Banner 按钮自由撑高不裁切
        styleKey = UiDesignStyle.LIQUID_GLASS.key
        fontScale = 2f
        composeRule.waitForIdle()

        iconBtnNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        bannerActionNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        bannerDismissNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        searchClearNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()

        composeRule.waitForIdle()
        assertEquals("", query)
        composeRule.onNodeWithContentDescription("清空").assertDoesNotExist()
    }

    @Test
    fun fourThemesAcrossLightAndDarkComplyWithWcagAaAndReducedMotion() {
        val context = RuntimeEnvironment.getApplication()
        val wallpaperFile = File(context.cacheDir, "n13c-a11y-wallpaper-test.png")
        val sampleBitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(64, 96, 132))
        }
        FileOutputStream(wallpaperFile).use { out ->
            sampleBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val preloaded = runBlocking { WallpaperThemeEngine.loadOrDecodeBitmap(wallpaperFile.absolutePath) }
        assertNotNull("Test wallpaper bitmap must decode and cache deterministically", preloaded)

        data class ThemeProbeCase(
            val name: String,
            val dark: Boolean,
            val uiStyleKey: String,
            val paletteKey: String,
            val dynamicColor: Boolean = false,
            val wallpaperPath: String? = null,
            val wallpaperCardAlpha: Float = 0.82f,
            val reducedMotion: Boolean = true
        )

        data class ThemeSnapshot(
            val scheme: ColorScheme,
            val pageBg: Color,
            val hudSurface: Color,
            val dialogSurface: Color,
            val selectedCard: Color,
            val selectedSubtitle: Color,
            val unselectedSubtitle: Color,
            val readablePrimary: Color,
            val hasActiveBackdrop: Boolean,
            val glassCardAlpha: Float,
            val reducedMotion: Boolean
        )

        val cases = listOf(
            ThemeProbeCase("HautBlue-Light", false, UiDesignStyle.FLUTTER_M3.key, PresetThemePalette.HAUT_BLUE.key, reducedMotion = true),
            ThemeProbeCase("HautBlue-Dark", true, UiDesignStyle.FLUTTER_M3.key, PresetThemePalette.HAUT_BLUE.key, reducedMotion = false),
            ThemeProbeCase("LiquidGlass-Light", false, UiDesignStyle.LIQUID_GLASS.key, PresetThemePalette.LIQUID_GLASS.key, wallpaperCardAlpha = 0.18f, reducedMotion = true),
            ThemeProbeCase("LiquidGlass-Dark", true, UiDesignStyle.LIQUID_GLASS.key, PresetThemePalette.LIQUID_GLASS.key, wallpaperCardAlpha = 0.18f, reducedMotion = true),
            ThemeProbeCase("DynamicColor-Light", false, UiDesignStyle.FLUTTER_M3.key, PresetThemePalette.HAUT_BLUE.key, dynamicColor = true, reducedMotion = true),
            ThemeProbeCase("DynamicColor-Dark", true, UiDesignStyle.FLUTTER_M3.key, PresetThemePalette.HAUT_BLUE.key, dynamicColor = true, reducedMotion = false),
            ThemeProbeCase(
                name = "CustomWallpaper-0.18-Light",
                dark = false,
                uiStyleKey = UiDesignStyle.FLUTTER_M3.key,
                paletteKey = PresetThemePalette.HAUT_BLUE.key,
                wallpaperPath = wallpaperFile.absolutePath,
                wallpaperCardAlpha = 0.18f,
                reducedMotion = true
            ),
            ThemeProbeCase(
                name = "CustomWallpaper-0.18-Dark",
                dark = true,
                uiStyleKey = UiDesignStyle.FLUTTER_M3.key,
                paletteKey = PresetThemePalette.HAUT_BLUE.key,
                wallpaperPath = wallpaperFile.absolutePath,
                wallpaperCardAlpha = 0.18f,
                reducedMotion = true
            )
        )

        var activeCase by mutableStateOf(cases.first())
        var snapshot: ThemeSnapshot? = null

        try {
            composeRule.setContent {
                val probe = activeCase
                HautCampusTheme(
                    darkTheme = probe.dark,
                    themeMode = if (probe.dark) "DARK" else "LIGHT",
                    uiDesignStyleKey = probe.uiStyleKey,
                    dynamicColor = probe.dynamicColor,
                    themePaletteKey = probe.paletteKey,
                    customWallpaperPath = probe.wallpaperPath,
                    wallpaperCardAlpha = probe.wallpaperCardAlpha,
                    userReducedMotion = probe.reducedMotion
                ) {
                    snapshot = ThemeSnapshot(
                        scheme = MaterialTheme.colorScheme,
                        pageBg = XPeachTheme.pageContainerBackground,
                        hudSurface = XPeachTheme.hudSurfaceColor,
                        dialogSurface = XPeachTheme.dialogSurfaceColor,
                        selectedCard = XPeachTheme.primaryAccentCardColor,
                        selectedSubtitle = XPeachTheme.styleCardSubtitleColor(isSelected = true),
                        unselectedSubtitle = XPeachTheme.styleCardSubtitleColor(isSelected = false),
                        readablePrimary = XPeachTheme.readablePrimary,
                        hasActiveBackdrop = XPeachTheme.hasActiveBackdrop,
                        glassCardAlpha = XPeachTheme.glassCardAlpha,
                        reducedMotion = LocalReducedMotion.current
                    )
                    Text(probe.name)
                }
            }

            for (probe in cases) {
                activeCase = probe
                composeRule.waitForIdle()
                val observed = requireNotNull(snapshot) { "Missing theme snapshot for ${probe.name}" }
                assertEquals("${probe.name} LocalReducedMotion mismatch", probe.reducedMotion, observed.reducedMotion)

                val scheme = observed.scheme
                val ambientBackdrop = when {
                    probe.wallpaperPath != null -> if (probe.dark) ColorTokens.WallpaperBackdropDark else ColorTokens.WallpaperBackdropLight
                    probe.uiStyleKey == UiDesignStyle.LIQUID_GLASS.key -> if (probe.dark) ColorTokens.LiquidAmbientBaseDark else ColorTokens.LiquidAmbientBaseLight
                    else -> if (probe.dark) ColorTokens.BgDark else ColorTokens.BgLight
                }
                val resolvedSurface = scheme.surface.compositeOver(ambientBackdrop)
                val resolvedHud = observed.hudSurface.compositeOver(ambientBackdrop)
                val resolvedDialog = observed.dialogSurface.compositeOver(ambientBackdrop)
                val resolvedPrimaryContainer = scheme.primaryContainer.compositeOver(ambientBackdrop)
                val selectedCard = observed.selectedCard.compositeOver(ambientBackdrop)
                assertContrastAtLeast("${probe.name} 选中风格副标题", observed.selectedSubtitle, selectedCard, 4.5f)
                assertEquals("${probe.name} 未选中风格副标题", scheme.onSurfaceVariant, observed.unselectedSubtitle)

                // 正文在卡片 / HUD / 弹窗上的 WCAG AA >= 4.5:1
                assertContrastAtLeast("${probe.name} onSurface/surface", scheme.onSurface, resolvedSurface, 4.5f)
                assertContrastAtLeast("${probe.name} onSurface/hudSurface", scheme.onSurface, resolvedHud, 4.5f)
                assertContrastAtLeast("${probe.name} onSurface/dialogSurface", scheme.onSurface, resolvedDialog, 4.5f)
                assertContrastAtLeast("${probe.name} onPrimaryContainer/primaryContainer", scheme.onPrimaryContainer, resolvedPrimaryContainer, 4.5f)

                // 次要正文、主色可读前景、主按钮与错误按钮至少满足 AA 大号/图标 >= 3.0:1
                assertContrastAtLeast("${probe.name} onSurfaceVariant/hudSurface", scheme.onSurfaceVariant, resolvedHud, 3.0f)
                assertContrastAtLeast("${probe.name} readablePrimary/hudSurface", observed.readablePrimary, resolvedHud, 3.0f)
                assertContrastAtLeast("${probe.name} onPrimary/primary", scheme.onPrimary, scheme.primary, 3.0f)
                assertContrastAtLeast("${probe.name} onError/error", scheme.onError, scheme.error, 3.0f)

                if (probe.name == "HautBlue-Light") {
                    assertEquals("工大蓝浅色主色必须严格锁定 #053968", Color(0xFF053968), scheme.primary)
                }
                if (probe.name.startsWith("HautBlue")) {
                    assertContrastAtLeast("${probe.name} primary CTA AA", scheme.onPrimary, scheme.primary, 4.5f)
                    assertContrastAtLeast("${probe.name} error CTA AA", scheme.onError, scheme.error, 4.5f)
                    assertContrastAtLeast("${probe.name} onSurfaceVariant/surface AA", scheme.onSurfaceVariant, resolvedSurface, 4.5f)
                }
                if (probe.uiStyleKey == UiDesignStyle.LIQUID_GLASS.key || probe.wallpaperPath != null) {
                    assertTrue("${probe.name} must enable active backdrop", observed.hasActiveBackdrop)
                    assertEquals("${probe.name} pageContainerBackground must be transparent", Color.Transparent, observed.pageBg)
                    assertTrue(
                        "${probe.name} hudSurfaceColor alpha must be >= 0.62f, actual=${observed.hudSurface.alpha}",
                        observed.hudSurface.alpha >= 0.62f
                    )
                    assertTrue(
                        "${probe.name} dialogSurfaceColor alpha must be >= 0.56f, actual=${observed.dialogSurface.alpha}",
                        observed.dialogSurface.alpha >= 0.56f
                    )
                    assertEquals(0.18f, observed.glassCardAlpha, 1e-3f)
                }
            }

            // 同步守护全部 8 类 ProvenanceBadge 语义色对（深/浅共 16 组）严格 >= 4.5:1
            val provenancePairs = listOf(
                "OfficialLight" to ColorTokens.Provenance.OfficialLight,
                "OfficialDark" to ColorTokens.Provenance.OfficialDark,
                "DerivedLight" to ColorTokens.Provenance.DerivedLight,
                "DerivedDark" to ColorTokens.Provenance.DerivedDark,
                "EstimatedLight" to ColorTokens.Provenance.EstimatedLight,
                "EstimatedDark" to ColorTokens.Provenance.EstimatedDark,
                "UserReportedLight" to ColorTokens.Provenance.UserReportedLight,
                "UserReportedDark" to ColorTokens.Provenance.UserReportedDark,
                "PredictedLight" to ColorTokens.Provenance.PredictedLight,
                "PredictedDark" to ColorTokens.Provenance.PredictedDark,
                "SimulatedLight" to ColorTokens.Provenance.SimulatedLight,
                "SimulatedDark" to ColorTokens.Provenance.SimulatedDark,
                "StaleLight" to ColorTokens.Provenance.StaleLight,
                "StaleDark" to ColorTokens.Provenance.StaleDark,
                "UnverifiedLight" to ColorTokens.Provenance.UnverifiedLight,
                "UnverifiedDark" to ColorTokens.Provenance.UnverifiedDark
            )
            provenancePairs.forEach { (label, pair) ->
                assertContrastAtLeast("Provenance.$label", pair.onContainer, pair.container, 4.5f)
            }
        } finally {
            wallpaperFile.delete()
        }
    }

    private fun assertContrastAtLeast(label: String, foreground: Color, background: Color, minRatio: Float) {
        val ratio = wcagContrastRatio(foreground, background)
        assertTrue(
            "$label contrast ratio $ratio is below WCAG AA threshold $minRatio",
            ratio >= minRatio
        )
    }

    private fun wcagContrastRatio(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }
}
