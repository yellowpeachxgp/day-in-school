package cn.edu.haut.campus.feature.settings.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.ai.preview.AiServicePreviewFixtures
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiAction
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiState
import cn.edu.haut.campus.feature.settings.ai.ui.AiServiceScreenContent
import cn.edu.haut.campus.feature.settings.ai.ui.SecureKeyInput
import cn.edu.haut.campus.feature.settings.ai.ui.SecureKeyInputField
import cn.edu.haut.campus.feature.settings.ai.ui.resolveAiDialogSurfaceColor
import cn.edu.haut.campus.feature.settings.ai.ui.resolveStatusBannerTone
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-07 AI 服务配置页与发送预览页无障碍语义与 D3 隐私边界测试：
 * - 验证全部 11 个矩阵状态通过 CampusStateContainer 正确呈现；
 * - 验证 vision 行合并为单一 toggleable(Role.Checkbox) 焦点，BYOK 开关为单一 Role.Switch 焦点；
 * - 验证 SecureKeyInput 的密文遮蔽切换与清空键 >= 48dp 且绝不把 Key 写入语义树/TalkBack；
 * - 验证非法 HTTP endpoint 被即时拦截且禁用安全保存；
 * - 验证 AiSendPreviewDialog 高不透明度表面色、多行完整可读与 200% 字号按钮纵向堆叠及焦点顺序。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class AiServiceAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allElevenMatrixStatesRenderViaCampusStateContainerWithAccessibleControls() {
        var currentState by mutableStateOf<AiServiceUiState>(AiServicePreviewFixtures.loading)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = currentState,
                    onBack = {},
                    actions = RecordingAiActions()
                )
            }
        }

        // 1. Loading（ReducedMotion 下静态加载，不阻塞）
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_reduced_motion").assertIsDisplayed()

        // 2. Empty（AI 默认关闭，提供 >=48dp 配置按钮）
        currentState = AiServicePreviewFixtures.empty
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_primary_action_empty")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        // 3. Content（展示主内容与 ProvenanceBadge）
        currentState = AiServicePreviewFixtures.content
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("未经核验", substring = true).assertExists()

        // 4. Partial（顶部横幅 + 保留主内容）
        currentState = AiServicePreviewFixtures.partial
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_partial").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()

        // 5. Stale（顶部横幅 + 保留主内容）
        currentState = AiServicePreviewFixtures.stale
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()

        // 6. Error Retryable（可重试，含主重试与次返回动作）
        currentState = AiServicePreviewFixtures.errorRetryable
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_primary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("campus_state_secondary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        // 7. Error Terminal（不可恢复，不提供死循环重试主按钮，仅保留次返回按钮）
        currentState = AiServicePreviewFixtures.errorTerminal
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_primary_action_error").assertDoesNotExist()
        composeRule.onNodeWithTag("campus_state_secondary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        // 8. NeedsPermission
        currentState = AiServicePreviewFixtures.needsPermission
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_needs_permission").assertIsDisplayed()

        // 9. NeedsLogin
        currentState = AiServicePreviewFixtures.needsLogin
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_needs_login").assertIsDisplayed()

        // 10. Offline（已配置时保留本地配置内容并叠离线横幅，同时禁用远端连通性测试）
        currentState = AiServicePreviewFixtures.offline
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
        composeRule.onNodeWithTag("ai-connectivity-start").performScrollTo().assertIsNotEnabled()

        // 11. Unsupported
        currentState = AiServicePreviewFixtures.unsupported
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
    }

    @Test
    fun visionCheckboxRowExposesSingleCheckboxFocusWith48dpTarget() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.editor,
                    onBack = {},
                    actions = RecordingAiActions()
                )
            }
        }
        composeRule.waitForIdle()

        // 合并树与未合并树均仅存在唯一 Role.Checkbox 焦点节点
        composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assertCountEquals(1)
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox),
            useUnmergedTree = true
        ).assertCountEquals(1)

        val visionRow = composeRule.onNodeWithTag("ai-input-vision-row")
        visionRow
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
            .performClick()

        composeRule.waitForIdle()
        visionRow.assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
    }

    @Test
    fun byokSwitchRowExposesSingleSwitchFocusWith48dpTarget() {
        val actions = RecordingAiActions()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.content,
                    onBack = {},
                    actions = actions
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertCountEquals(1)
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch),
            useUnmergedTree = true
        ).assertCountEquals(1)

        val switchNode = composeRule.onNodeWithTag("ai-enabled-switch")
        switchNode
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))

        val switchConfig = switchNode.fetchSemanticsNode().config
        assertNull(
            "BYOK switch row should not absorb Heading semantics into Role.Switch",
            switchConfig.getOrNull(SemanticsProperties.Heading)
        )
        assertNull(
            "BYOK switch row should not duplicate subtitle text in StateDescription",
            switchConfig.getOrNull(SemanticsProperties.StateDescription)
        )

        switchNode.performClick()

        assertEquals(listOf("enabled:false"), actions.events)
    }

    @Test
    fun secureKeyInputControlsMeet48dpTargetsAndNeverLeakSecretIntoSemantics() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.editor,
                    onBack = {},
                    actions = RecordingAiActions()
                )
            }
        }
        composeRule.waitForIdle()

        val maskToggle = composeRule.onNodeWithTag("ai-input-key-mask-toggle")
        val clearButton = composeRule.onNodeWithTag("ai-input-key-clear")

        maskToggle
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        clearButton
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsNotEnabled()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        composeRule.onNodeWithTag("ai-input-key").performTextInput("canary-secret-9981")
        composeRule.waitForIdle()
        clearButton.assertIsEnabled()
        composeRule.onNodeWithTag("ai-save-config").assertIsEnabled()

        assertSemanticsTreeContainsNoSecret("canary", "9981")

        // 切换密文遮蔽模式后，TalkBack 描述更新且同样绝不泄露明文
        val beforeDesc = maskToggle.fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
        assertTrue(beforeDesc.contains("始终不显示明文"))
        maskToggle.performClick()
        composeRule.waitForIdle()
        val afterDesc = maskToggle.fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
        assertTrue(afterDesc.contains("始终不显示明文"))
        assertFalse("Mask toggle description should reflect toggled state", beforeDesc == afterDesc)
        assertSemanticsTreeContainsNoSecret("canary", "9981")

        // 清空键 >=48dp，TalkBack 描述明确，点击后立即清空缓冲区并禁用保存按钮
        val clearDesc = clearButton.fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
        assertTrue(clearDesc.contains("清空"))
        assertFalse(clearDesc.contains("canary"))
        clearButton.performClick()
        composeRule.waitForIdle()
        clearButton.assertIsNotEnabled()
        composeRule.onNodeWithTag("ai-save-config").assertIsNotEnabled()
    }

    @Test
    fun nonHttpsBaseUrlIsBlockedInEditorAndPreventsSaving() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.editorHttpBlocked,
                    onBack = {},
                    actions = RecordingAiActions()
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ai-https-error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai-input-key").performScrollTo().performTextInput("valid-key-input")
        composeRule.waitForIdle()

        // 即使已输入 Key，非 HTTPS 地址仍强制拦截，保存按钮保持禁用
        composeRule.onNodeWithTag("ai-save-config").assertIsNotEnabled()

        // 更正为合法 HTTPS 地址后拦截解除，允许保存
        val baseUrlNode = composeRule.onNodeWithTag("ai-input-baseurl")
        baseUrlNode.performScrollTo()
        baseUrlNode.performTextClearance()
        baseUrlNode.performTextInput("https://provider.example/v1")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ai-https-error").assertDoesNotExist()
        composeRule.onNodeWithTag("ai-save-config").assertIsEnabled()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun sendPreviewDialogStacksButtonsVerticallyAt200PercentWithClearFocusOrderAndReadableContent() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.fullPreviewReady,
                    onBack = {},
                    actions = RecordingAiActions()
                )
            }
        }
        composeRule.waitForIdle()

        // 外发字段摘要、脱敏命中和多条出站消息均完整可读
        composeRule.onNodeWithText("目标：provider.example · 模型：chat-vision-test").assertIsDisplayed()
        composeRule.onNodeWithText("· 学号 × 1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("· 手机号 × 1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("· 宿舍号 × 1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai-preview-message-0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai-preview-message-1").performScrollTo().assertIsDisplayed()

        // 200% 字号下确认与取消按钮均 >= 48dp、纵向堆叠且焦点顺序为 确认 -> 取消
        val sendNode = composeRule.onNodeWithTag("ai-preview-send")
        val cancelNode = composeRule.onNodeWithTag("ai-preview-cancel")
        sendNode
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        cancelNode
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        val sendBounds = sendNode.getUnclippedBoundsInRoot()
        val cancelBounds = cancelNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected confirm button stacked above cancel button at 200% fontScale, send=$sendBounds cancel=$cancelBounds",
            sendBounds.bottom <= cancelBounds.top
        )

        val sendOrder = sendNode.fetchSemanticsNode().config[SemanticsProperties.TraversalIndex]
        val cancelOrder = cancelNode.fetchSemanticsNode().config[SemanticsProperties.TraversalIndex]
        assertTrue(
            "Expected clear focus order confirm ($sendOrder) < cancel ($cancelOrder)",
            sendOrder < cancelOrder
        )
    }

    @Test
    fun dialogSurfaceColorEnforcesHighOpacityUnderLowWallpaperAlpha() {
        var resolvedColor = Color.Transparent
        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
                themePaletteKey = PresetThemePalette.LIQUID_GLASS.key,
                wallpaperCardAlpha = 0.18f,
                userReducedMotion = true
            ) {
                resolvedColor = resolveAiDialogSurfaceColor()
            }
        }
        composeRule.waitForIdle()
        assertTrue(
            "AI dialog surface color must preserve high readability (>= 0.78f alpha), actual=${resolvedColor.alpha}",
            resolvedColor.alpha >= 0.78f
        )
    }

    @Test
    fun mainScreenActionsMeet48dpTouchTargets() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.content,
                    onBack = {},
                    actions = RecordingAiActions()
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ai-back-button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        listOf("ai-open-editor", "ai-open-clear", "ai-connectivity-start").forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }
    }

    @Test
    fun invalidKeyInEmptyMatrixDisplaysCorruptionAndAllowsClearing() {
        var currentState by mutableStateOf(
            AiServiceUiState(
                matrix = SettingsUiMatrix.Empty,
                keyStatus = AiKeyStatus.INVALID,
                enabled = false,
                endpointHost = null
            )
        )
        val events = mutableListOf<String>()
        val actions = object : AiServiceUiAction {
            override fun openEditor() { events += "open-editor" }
            override fun closeEditor() { events += "close-editor" }
            override fun saveConfiguration(baseUrl: String, model: String, supportsVision: Boolean, key: CharArray) {
                key.fill('\u0000')
                events += "save"
            }
            override fun setEnabled(enabled: Boolean) { events += "enabled:$enabled" }
            override fun openClearConfirmation() {
                events += "open-clear"
                currentState = currentState.copy(confirmClearVisible = true)
            }
            override fun closeClearConfirmation() {
                events += "close-clear"
                currentState = currentState.copy(confirmClearVisible = false)
            }
            override fun clearConfiguration() { events += "clear" }
            override fun startConnectivityTest() { events += "start-test" }
            override fun cancelConnectivityTest() { events += "cancel-test" }
            override fun confirmConnectivitySend(preview: AiSendPreview) { events += "confirm-send" }
        }

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = currentState,
                    onBack = {},
                    actions = actions
                )
            }
        }
        composeRule.waitForIdle()

        // 损坏凭据态绝不误报未配置，必须展示损坏说明并提供「重新配置」与「清除 Key」双操作
        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_empty").assertDoesNotExist()
        composeRule.onNodeWithText("AI 服务未配置，默认关闭").assertDoesNotExist()
        composeRule.onNodeWithText("配置损坏，无法解密本地 Key").assertIsDisplayed()

        composeRule.onNodeWithTag("campus_state_primary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertEquals(listOf("open-editor"), events)

        composeRule.onNodeWithTag("campus_state_secondary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("open-editor", "open-clear"), events)
        composeRule.onNodeWithText("清除 AI Key 与配置？").assertIsDisplayed()
        composeRule.onNodeWithTag("ai-confirm-clear").assertIsDisplayed()
    }

    @Test
    fun externalHolderClearResetsFieldAndPreventsBulletPollutionOnRetype() {
        val holder = SecureKeyInput()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                SecureKeyInputField(holder = holder)
            }
        }
        composeRule.waitForIdle()

        val keyNode = composeRule.onNodeWithTag("ai-input-key")
        val clearNode = composeRule.onNodeWithTag("ai-input-key-clear")

        keyNode.performTextInput("first-secret")
        composeRule.waitForIdle()
        assertEquals(12, holder.length)
        assertEquals(
            SecureKeyInput.mask(12),
            keyNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text
        )
        clearNode.assertIsEnabled()

        // 模拟保存失败时外部直接调用 holder.clear()：输入框 UI 必须立即同步归零，不得残留 '•'
        composeRule.runOnIdle { holder.clear() }
        composeRule.waitForIdle()
        assertTrue(holder.isEmpty)
        assertEquals(
            "",
            keyNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text
        )
        clearNode.assertIsNotEnabled()

        // 续输新密钥与含圆点注入片段时，绝不把占位符 '•' 写入真实 CharArray 缓冲区
        keyNode.performTextInput("fresh-key-42")
        composeRule.waitForIdle()
        val firstRetype = holder.copySecret()
        try {
            assertArrayEquals("fresh-key-42".toCharArray(), firstRetype)
            assertFalse(firstRetype.contains(SecureKeyInput.MASK_CHAR))
        } finally {
            firstRetype.fill('\u0000')
        }

        keyNode.performTextInput("${SecureKeyInput.MASK_CHAR}${SecureKeyInput.MASK_CHAR}X${SecureKeyInput.MASK_CHAR}Y")
        composeRule.waitForIdle()
        val afterBulletInput = holder.copySecret()
        try {
            assertArrayEquals("fresh-key-42XY".toCharArray(), afterBulletInput)
            assertFalse(afterBulletInput.contains(SecureKeyInput.MASK_CHAR))
        } finally {
            afterBulletInput.fill('\u0000')
        }
    }

    @Test
    fun editorSaveFailureClearsKeyFieldCleanlyWithoutBulletPollutionOnRetry() {
        val capturedKeys = mutableListOf<String>()
        val actions = object : AiServiceUiAction {
            override fun openEditor() = Unit
            override fun closeEditor() = Unit
            override fun saveConfiguration(baseUrl: String, model: String, supportsVision: Boolean, key: CharArray) {
                // 模拟保存失败弹窗保持打开的场景，记录收到的 Key 后立即清零
                capturedKeys += String(key)
                key.fill('\u0000')
            }
            override fun setEnabled(enabled: Boolean) = Unit
            override fun openClearConfirmation() = Unit
            override fun closeClearConfirmation() = Unit
            override fun clearConfiguration() = Unit
            override fun startConnectivityTest() = Unit
            override fun cancelConnectivityTest() = Unit
            override fun confirmConnectivitySend(preview: AiSendPreview) = Unit
        }

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.editor,
                    onBack = {},
                    actions = actions
                )
            }
        }
        composeRule.waitForIdle()

        val keyNode = composeRule.onNodeWithTag("ai-input-key")
        val saveNode = composeRule.onNodeWithTag("ai-save-config")

        keyNode.performScrollTo().performTextInput("first-secret")
        composeRule.waitForIdle()
        saveNode.assertIsEnabled().performClick()
        composeRule.waitForIdle()

        // 弹窗仍打开，但 keyHolder.clear() 已立即把文本框归零并禁用保存与清空键
        assertEquals(listOf("first-secret"), capturedKeys)
        assertEquals(
            "",
            keyNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text
        )
        saveNode.assertIsNotEnabled()
        composeRule.onNodeWithTag("ai-input-key-clear").assertIsNotEnabled()

        // 重输新密钥再次提交，绝不携带任何残留圆点
        keyNode.performTextInput("second-secret")
        composeRule.waitForIdle()
        saveNode.assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf("first-secret", "second-secret"), capturedKeys)
    }

    @Test
    fun invalidModelShowsRealtimeErrorAndDisablesSaving() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.editor,
                    onBack = {},
                    actions = RecordingAiActions()
                )
            }
        }
        composeRule.waitForIdle()

        val modelNode = composeRule.onNodeWithTag("ai-input-model")
        val saveNode = composeRule.onNodeWithTag("ai-save-config")
        composeRule.onNodeWithTag("ai-input-key").performScrollTo().performTextInput("valid-key-input")
        composeRule.waitForIdle()
        saveNode.assertIsEnabled()

        // 1. 中间空格
        modelNode.performScrollTo()
        modelNode.performTextClearance()
        modelNode.performTextInput("gpt 4o")
        composeRule.waitForIdle()
        assertNotNull(modelNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error))
        composeRule.onNodeWithTag("ai-model-error", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("AI model 不能包含空白或控制字符", useUnmergedTree = true).assertIsDisplayed()
        saveNode.assertIsNotEnabled()

        // 2. 控制字符
        modelNode.performScrollTo()
        modelNode.performTextClearance()
        modelNode.performTextInput("gpt\u00074o")
        composeRule.waitForIdle()
        assertNotNull(modelNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error))
        composeRule.onNodeWithTag("ai-model-error", useUnmergedTree = true).assertIsDisplayed()
        saveNode.assertIsNotEnabled()

        // 3. 仅空白字符
        modelNode.performScrollTo()
        modelNode.performTextClearance()
        modelNode.performTextInput("   ")
        composeRule.waitForIdle()
        assertNotNull(modelNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error))
        composeRule.onNodeWithTag("ai-model-error", useUnmergedTree = true).assertIsDisplayed()
        saveNode.assertIsNotEnabled()

        // 4. 超过 256 字符上限
        modelNode.performScrollTo()
        modelNode.performTextClearance()
        modelNode.performTextInput("m".repeat(257))
        composeRule.waitForIdle()
        assertNotNull(modelNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error))
        composeRule.onNodeWithTag("ai-model-error", useUnmergedTree = true).assertIsDisplayed()
        saveNode.assertIsNotEnabled()

        // 5. 更正为合法模型名后错误消失并恢复保存
        modelNode.performScrollTo()
        modelNode.performTextClearance()
        modelNode.performTextInput("gpt-4o-mini")
        composeRule.waitForIdle()
        assertNull(modelNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Error))
        composeRule.onNodeWithTag("ai-model-error", useUnmergedTree = true).assertDoesNotExist()
        saveNode.assertIsEnabled()
    }

    @Test
    @Config(sdk = [36], qualifiers = SHORT_200_QUALIFIERS)
    fun clearConfirmationDialogScrollsBodyAndStacksButtonsAt200PercentShortViewport() {
        val actions = RecordingAiActions()
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                AiServiceScreenContent(
                    state = AiServicePreviewFixtures.confirmClear,
                    onBack = {},
                    actions = actions
                )
            }
        }
        composeRule.waitForIdle()

        // 正文容器具备垂直滚动保护，确保 200% 字号与矮视口下完整可读无截断
        val bodyScrollNode = composeRule.onNodeWithTag("ai-clear-body-scroll").fetchSemanticsNode()
        assertNotNull(
            "AiClearConfirmationDialog body must be vertically scrollable",
            bodyScrollNode.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
        )
        composeRule.onNodeWithText("将删除当前档案的服务地址、密钥、开关设置和本机加密密钥。其他档案不受影响。备份不含 AI 密钥，无法从中恢复。").assertIsDisplayed()

        // 按钮保留在滚动区外，200% 字号下纵向堆叠且均满足 >= 48dp 触控热区
        val confirmNode = composeRule.onNodeWithTag("ai-confirm-clear")
        val cancelNode = composeRule.onNodeWithTag("ai-cancel-clear")
        confirmNode
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        cancelNode
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        val confirmBounds = confirmNode.getUnclippedBoundsInRoot()
        val cancelBounds = cancelNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected confirm button stacked above cancel button at 200% fontScale, confirm=$confirmBounds cancel=$cancelBounds",
            confirmBounds.bottom <= cancelBounds.top
        )

        confirmNode.performClick()
        assertEquals(listOf("clear"), actions.events)
    }

    @Test
    fun statusBannerToneMapsValidationErrorsToDanger() {
        listOf(
            "AI baseUrl 只允许 HTTPS",
            "AI model 不能包含空白或控制字符",
            "AI baseUrl 长度非法",
            "AI model 为空或过长",
            "保存 AI 配置失败"
        ).forEach { message ->
            assertEquals("Expected DANGER for $message", XPeachFeedbackTone.DANGER, resolveStatusBannerTone(message))
        }
        assertEquals(
            XPeachFeedbackTone.SUCCESS,
            resolveStatusBannerTone("已在本机安全保存 AI 配置；默认开关仍需手动开启。")
        )
        assertEquals(XPeachFeedbackTone.INFO, resolveStatusBannerTone("BYOK AI 已关闭。"))
    }

    private fun assertSemanticsTreeContainsNoSecret(vararg fragments: String) {
        val roots = composeRule.onAllNodes(isRoot(), useUnmergedTree = false).fetchSemanticsNodes() +
            composeRule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
        val allStrings = mutableListOf<String>()
        fun walk(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.Text)?.forEach { allStrings += it.text }
            node.config.getOrNull(SemanticsProperties.EditableText)?.let { allStrings += it.text }
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.let { allStrings += it }
            node.config.getOrNull(SemanticsProperties.StateDescription)?.let { allStrings += it }
            node.children.forEach(::walk)
        }
        roots.forEach(::walk)
        val combined = allStrings.joinToString("\n")
        assertTrue("Dialog semantics tree should contain non-empty accessible labels", combined.contains("API Key"))
        fragments.forEach { secretFragment ->
            assertFalse(
                "Secret fragment must never leak into semantics tree",
                combined.contains(secretFragment, ignoreCase = true)
            )
        }
    }

    private class RecordingAiActions : AiServiceUiAction {
        val events = mutableListOf<String>()
        override fun openEditor() { events += "open-editor" }
        override fun closeEditor() { events += "close-editor" }
        override fun saveConfiguration(baseUrl: String, model: String, supportsVision: Boolean, key: CharArray) {
            key.fill('\u0000')
            events += "save"
        }
        override fun setEnabled(enabled: Boolean) { events += "enabled:$enabled" }
        override fun openClearConfirmation() { events += "open-clear" }
        override fun closeClearConfirmation() { events += "close-clear" }
        override fun clearConfiguration() { events += "clear" }
        override fun startConnectivityTest() { events += "start-test" }
        override fun cancelConnectivityTest() { events += "cancel-test" }
        override fun confirmConnectivitySend(preview: AiSendPreview) { events += "confirm-send" }
    }

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
        const val SHORT_200_QUALIFIERS = "w393dp-h480dp-440dpi"
    }
}
