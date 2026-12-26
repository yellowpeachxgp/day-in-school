package cn.edu.haut.campus.feature.settings.moments.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateActions
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.MomentsMatchedClue
import cn.edu.haut.campus.core.model.MomentsPostItem
import cn.edu.haut.campus.core.model.MomentsPostType
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.moments.state.ContactComposerAudience
import cn.edu.haut.campus.feature.settings.moments.state.MomentsContactComposerStateMachine
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

@Composable
internal fun SettingsUiMatrix.toMomentsCampusViewState(
    hasCachedContent: Boolean,
    lastUpdatedText: String? = null,
    onRefresh: () -> Unit,
    onBack: () -> Unit
): CampusViewState = when (status) {
    SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
    SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.settings_hub_moments_loading_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_moments_loading_desc)
    )
    SettingsUiMatrix.Status.EMPTY -> CampusViewState.Empty(
        title = stringResource(R.string.settings_hub_moments_empty_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_moments_empty_desc),
        primaryAction = CampusStateActions.refresh(onRefresh)
    )
    SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.settings_hub_moments_partial_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_moments_partial_desc),
        provenanceKind = ProvenanceBadgeKind.USER_REPORTED,
        primaryAction = CampusStateActions.refresh(onRefresh)
    )
    SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.settings_hub_moments_stale_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_moments_stale_desc),
        lastUpdatedText = lastUpdatedText,
        primaryAction = CampusStateActions.refresh(onRefresh)
    )
    SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
        title = stringResource(R.string.settings_hub_moments_error_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(
                if (retryable) {
                    R.string.settings_hub_moments_error_retry_desc
                } else {
                    R.string.settings_hub_moments_error_terminal_desc
                }
            ),
        retryable = retryable,
        primaryAction = if (retryable) CampusStateActions.retry(onRefresh) else null,
        secondaryAction = CampusStateActions.back(onBack)
    )
    SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.settings_hub_moments_permission_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_moments_permission_desc),
        primaryAction = CampusStateActions.refresh(onRefresh),
        secondaryAction = CampusStateActions.back(onBack)
    )
    SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.settings_hub_moments_login_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_moments_login_desc),
        primaryAction = CampusStateActions.refresh(onRefresh),
        secondaryAction = CampusStateActions.back(onBack)
    )
    SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.settings_hub_moments_offline_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(
                if (hasCachedContent) {
                    R.string.settings_hub_moments_offline_cached_desc
                } else {
                    R.string.settings_hub_moments_offline_empty_desc
                }
            ),
        hasCachedContent = hasCachedContent,
        primaryAction = CampusStateActions.retry(onRefresh)
    )
    SettingsUiMatrix.Status.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.settings_hub_moments_unsupported_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_moments_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED,
        secondaryAction = CampusStateActions.back(onBack)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MomentsPostDetailDialog(
    post: MomentsPostItem,
    matchedClues: List<MomentsMatchedClue>,
    contactRequests: List<CampusCloudOidcHelper.MomentsContactRequestDto> = emptyList(),
    isMine: Boolean,
    viewerCloudUserId: String = "",
    onDismiss: () -> Unit,
    onCopyContact: (String) -> Unit,
    onJumpToCluePost: (String) -> Unit,
    onSubmitContactRequest: (message: String, contactInfo: String, clientMessageId: String, onResult: (Boolean) -> Unit) -> Unit = { _, _, _, _ -> },
    onHandleContactRequestAction: (requestId: String, action: String, replyMessage: String?, clientMessageId: String?, onResult: (Boolean) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onClaimLegacyOwnership: (contactProof: String) -> Unit = {},
    onSubmitComment: (content: String, contactHint: String, clientMessageId: String, onResult: (Boolean) -> Unit) -> Unit = { _, _, _, _ -> },
    onReport: (String?, String) -> Unit = { _, _ -> },
    canManagePost: Boolean = isMine,
    canWrite: Boolean = post.status == "OPEN",
    blocked: Boolean = false,
    loading: Boolean = false,
    loadFailed: Boolean = false,
    busy: Boolean = false,
    feedback: String? = null,
    onLogin: () -> Unit = {},
    onRetry: () -> Unit = {},
    onToggleResolved: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val parentDensity = LocalDensity.current
    val parentConfiguration = LocalConfiguration.current
    val isLargeFont = parentDensity.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var legacyProofInput by remember(post.id, viewerCloudUserId) { mutableStateOf("") }
    var showLegacyClaimBox by remember(post.id, viewerCloudUserId) { mutableStateOf(false) }
    var confirmation by remember(post.id, viewerCloudUserId, post.status, canManagePost, isMine) {
        mutableStateOf<MomentsConfirmation?>(null)
    }
    val signedIn = viewerCloudUserId.isNotBlank()
    // A1：composer 状态严格绑定 postId+viewerId，绝不绑定 contactRequests 异步长度；
    // 私密/公开草稿分离，受众只由用户主动切换或管理者身份决定，异步刷新不得翻转。
    val composer = remember(post.id, viewerCloudUserId) {
        MomentsContactComposerStateMachine(
            postId = post.id,
            viewerId = viewerCloudUserId,
            initialCanManagePost = isMine
        )
    }
    composer.canManagePost = isMine
    val effectiveAudience = composer.effectiveAudience
    // 当前受众对应的草稿（私密与公开字段互不共享）
    val activeMessageDraft = if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) composer.privateMessage else composer.publicComment
    val activeContactDraft = if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) composer.privateContact else composer.publicHint

    confirmation?.let { pending ->
        val request = contactRequests.firstOrNull { it.id == pending.requestId }
        MomentsPostConfirmation(
            confirmation = pending,
            postTitle = post.title,
            applicant = request?.senderName,
            onCancel = { confirmation = null },
            onConfirm = { reason ->
                confirmation = null
                if (!busy && (pending.requestId == null || request != null)) {
                    when (pending.decision) {
                        MomentsDecision.DELETE -> if (canManagePost) onDelete()
                        MomentsDecision.FINISH, MomentsDecision.REOPEN -> if (canManagePost) onToggleResolved()
                        MomentsDecision.REPORT -> onReport(pending.requestId, reason)
                        MomentsDecision.BLOCK -> if (isMine && request != null) {
                            onHandleContactRequestAction(request.id, "BLOCK", null, null) {}
                        }
                        MomentsDecision.SHARE -> if (isMine && request != null && canWrite && request.status == "PENDING") {
                            onHandleContactRequestAction(request.id, "APPROVE", null, null) {}
                        }
                    }
                }
            }
        )
    }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                Column {
                    Text(
                        text = post.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (busy || feedback != null) {
                        Text(if (busy) "正在提交…" else feedback.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        text = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                Text(
                    text = "${post.campus} · ${post.location} · ${post.category}",
                    style = MaterialTheme.typography.labelMedium,
                    color = XPeachTheme.readablePrimary
                )
                if (post.isResolved) Text("已完结，已停止接收新申请与回复。")
                if (isMine && post.status == "OPEN" && contactRequests.count { it.status == "PENDING" } > 1) {
                    Text("有多位申请人，请分别核对未公开的物品特征。发生争议时可在对应申请下举报。")
                }
                when {
                    loading -> Text("正在核对线索权限…")
                    loadFailed -> {
                        Text("暂时无法核对权限。可能已退出登录、帖子已删除或网络不可用，私密线索已隐藏。")
                        CampusTextButton(label = "重新核对权限", onClick = onRetry)
                    }
                    blocked -> Text("本帖已停止与你联系。你仍可就原申请提交举报。")
                    !signedIn -> {
                        Text("当前仅可浏览公开内容和发表公开线索。登录云账号后可核对本人发布和认领申请。")
                        CampusTextButton(label = "登录云账号", onClick = onLogin)
                    }
                    !canManagePost -> Text("你没有本帖的管理权限，只能查看公开信息和自己的申请。")
                }
                if (post.description.isNotBlank()) {
                    Text(
                        text = post.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (post.rewardNote.isNotBlank()) {
                    Text(
                        text = post.rewardNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (post.contact.isNotBlank()) {
                    XPeachWell(modifier = Modifier.fillMaxWidth()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = post.contact,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            if (post.canViewerReadRealContact) {
                                FilledTonalButton(
                                    onClick = { onCopyContact(post.contact) },
                                    shape = RoundedCornerShape(RadiusTokens.Sm),
                                    contentPadding = PaddingValues(
                                        horizontal = SpacingTokens.Regular,
                                        vertical = SpacingTokens.Sm
                                    ),
                                    modifier = Modifier.defaultMinSize(
                                        minWidth = TouchTargetTokens.MinTouchTarget,
                                        minHeight = TouchTargetTokens.MinTouchTarget
                                    )
                                ) {
                                    Text("复制", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (matchedClues.isNotEmpty()) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    Text(
                        text = "相关线索 (${matchedClues.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.readablePrimary
                    )
                    for (clue in matchedClues) {
                        XPeachWell(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                .clickable(role = Role.Button) { onJumpToCluePost(clue.id) }
                        ) {
                            Text(
                                text = "${clue.type.badgeLabel} · ${clue.title}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${clue.location} · 查看原帖",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (contactRequests.isNotEmpty()) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    Text(
                        text = if (isMine) "收到的认领线索 (${contactRequests.size})" else "我的认领线索 (${contactRequests.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.readablePrimary
                    )
                    Text(
                        if (isMine) "只在本帖核对特征和约定交接。共享后可通过屏蔽停止联系。"
                        else "可在本帖补充核对说明。已发送的申请暂不支持自行撤回，有争议可举报。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    for (req in contactRequests) {
                        val replyDraft = composer.replyDraft(req.id)
                        XPeachWell(modifier = Modifier.fillMaxWidth()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                Text(
                                    text = req.senderName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                XPeachStatusDotText(
                                    text = when (req.status) {
                                        "APPROVED" -> "已同意共享联系"
                                        "REJECTED" -> "已拒绝"
                                        "BLOCKED" -> "已拉黑屏蔽"
                                        else -> "待发起人确认"
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                            if (req.messages.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                                    for (msg in req.messages) {
                                        val isOwnerMsg = msg.senderRole.equals("OWNER", ignoreCase = true)
                                        val roleTag = if (isOwnerMsg) "发起人" else "申请人"
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = SpacingTokens.Xxs)
                                        ) {
                                            Text(
                                                text = "$roleTag · ${msg.senderName}  ${msg.createdAt}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isOwnerMsg) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = msg.content,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = req.message,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (req.contactInfo.isNotBlank()) {
                                Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = "申请人联系方式：${req.contactInfo}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = XPeachTheme.readablePrimary,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    XPeachFilterPill(
                                        label = "复制",
                                        selected = false,
                                        compact = true,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = { onCopyContact(req.contactInfo) }
                                    )
                                }
                            }
                            val approvedInitiatorContact = req.initiatorContact?.takeIf { req.status == "APPROVED" && !blocked }
                            if (!approvedInitiatorContact.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = "发起人已向你共享联系方式：$approvedInitiatorContact",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = XPeachTheme.readablePrimary,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    XPeachFilterPill(
                                        label = "复制",
                                        selected = true,
                                        compact = true,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = { onCopyContact(approvedInitiatorContact) }
                                    )
                                }
                            }
                            if (canWrite && req.status in setOf("PENDING", "APPROVED")) {
                                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                                OutlinedTextField(
                                    value = replyDraft,
                                    onValueChange = { composer.updateReplyDraft(req.id, it) },
                                    label = {
                                        Text(
                                            if (isMine) "回复申请人（核对特征或交接地点）"
                                            else "继续回复发起人（补充特征/时间）"
                                        )
                                    },
                                    maxLines = 2,
                                    shape = RoundedCornerShape(RadiusTokens.Md),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    XPeachFilterPill(
                                        label = "发送核对说明",
                                        selected = replyDraft.trim().isNotEmpty(),
                                        compact = true,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = {
                                            val payload = composer.captureReplyPayload(req.id)
                                            val cleanReply = payload.text
                                            if (cleanReply.isNotEmpty()) {
                                                onHandleContactRequestAction(req.id, "REPLY", cleanReply, payload.clientMessageId) { ok ->
                                                    if (ok) {
                                                        composer.onReplySucceeded(req.id, payload.clientMessageId)
                                                    } else {
                                                        composer.onReplyFailed(req.id, payload.clientMessageId)
                                                    }
                                                }
                                            }
                                        }
                                    )
                                    if (isMine && req.status == "PENDING") {
                                        XPeachFilterPill(
                                            label = "共享联系方式",
                                            selected = true,
                                            compact = true,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                            onClick = { confirmation = MomentsConfirmation(MomentsDecision.SHARE, req.id) }
                                        )
                                        XPeachFilterPill(
                                            label = "拒绝",
                                            selected = false,
                                            compact = true,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                            onClick = { onHandleContactRequestAction(req.id, "REJECT", null, null) { } }
                                        )
                                    }
                                    if (isMine) {
                                        XPeachFilterPill(
                                            label = "屏蔽并停止联系",
                                            selected = false,
                                            compact = true,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                            onClick = { confirmation = MomentsConfirmation(MomentsDecision.BLOCK, req.id) }
                                        )
                                    }
                                }
                            } else if (isMine && req.status != "BLOCKED") {
                                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    XPeachFilterPill(
                                        label = "屏蔽并停止联系",
                                        selected = false,
                                        compact = true,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = { confirmation = MomentsConfirmation(MomentsDecision.BLOCK, req.id) }
                                    )
                                }
                            }
                            CampusTextButton(
                                label = "举报这条认领申请",
                                onClick = { confirmation = MomentsConfirmation(MomentsDecision.REPORT, req.id) }
                            )
                        }
                    }
                }

                if (post.comments.isNotEmpty()) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    Text(
                        text = "公开线索留言 (${post.comments.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    for (c in post.comments) {
                        XPeachWell(modifier = Modifier.fillMaxWidth()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                Text(
                                    text = c.authorName.ifBlank { "热心同学" },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = XPeachTheme.readablePrimary
                                )
                                XPeachStatusDotText(text = "公开留言")
                            }
                            Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                            Text(
                                text = c.content,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (c.contactHint.isNotBlank()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = "公开备注联系：${c.contactHint}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = XPeachTheme.readablePrimary,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    XPeachFilterPill(
                                        label = "复制",
                                        selected = false,
                                        compact = true,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = { onCopyContact(c.contactHint) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (canWrite) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    Text(
                        text = if (isMine) "补充公开说明" else "联系发起人 / 提供认领线索",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!isMine) {
                        val audienceLabels = listOf("私密联系申请", "公开线索留言")
                        val audienceSelected = if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) 0 else 1
                        val onSelectAudience: (Int) -> Unit = {
                            composer.selectAudience(
                                if (it == 0) ContactComposerAudience.PRIVATE_REQUEST else ContactComposerAudience.PUBLIC_COMMENT
                            )
                        }
                        if (isLargeFont) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                audienceLabels.forEachIndexed { index, label ->
                                    XPeachFilterPill(
                                        label = label,
                                        selected = audienceSelected == index,
                                        compact = true,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = { onSelectAudience(index) }
                                    )
                                }
                            }
                        } else {
                            XPeachSegmentedTabs(
                                items = audienceLabels,
                                selectedIndex = audienceSelected,
                                onSelect = onSelectAudience
                            )
                        }
                    }
                    Text(
                        text = if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) {
                            "核对说明和联系信息仅供你与发帖人核对。无主旧帖由获授权的管理员核对。提交后暂不能自行撤回。"
                        } else {
                            "公开线索留言对所有人可见，请勿在公开留言中填写手机号、微信号等个人敏感隐私"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (signedIn || effectiveAudience == ContactComposerAudience.PUBLIC_COMMENT) {
                        val quickTemplates = remember(post.type) {
                            if (post.type == MomentsPostType.LOST) {
                                listOf(
                                    "我捡到了这件物品，请联系我核对",
                                    "在附近看到了类似物品",
                                    "已放至就近值班室/服务台"
                                )
                            } else {
                                listOf(
                                    "这是我遗失的物品，可提供学号/特征核实",
                                    "请问现在方便在哪里当面认领？"
                                )
                            }
                        }
                        if (!isMine) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                for (tpl in quickTemplates) {
                                    XPeachFilterPill(
                                        label = tpl,
                                        selected = activeMessageDraft == tpl,
                                        compact = true,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = {
                                            if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) {
                                                composer.updatePrivateMessage(tpl)
                                            } else {
                                                composer.updatePublicComment(tpl)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = activeMessageDraft,
                            onValueChange = {
                                if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) {
                                    composer.updatePrivateMessage(it)
                                } else {
                                    composer.updatePublicComment(it)
                                }
                            },
                            label = {
                                Text(
                                    if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) "给发起人的认领说明 / 物品特征（必填，1-240字）"
                                    else "公开线索留言（所有人可见，1-240字）"
                                )
                            },
                            maxLines = 3,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = activeContactDraft,
                            onValueChange = {
                                if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) {
                                    composer.updatePrivateContact(it)
                                } else {
                                    composer.updatePublicHint(it)
                                }
                            },
                            label = {
                                Text(
                                    if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) "我的联系方式（必填，仅供核对）"
                                    else "公开备注（选填，所有人可见）"
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier.fillMaxWidth()
                        )

                    }
                }

                val extractedDigits = remember(post.contact, post.canViewerReadRealContact) {
                    if (!post.canViewerReadRealContact) null
                    else Regex("""\d{5,11}""").find(post.contact)?.value
                }
                if (canWrite && !isMine && extractedDigits != null) {
                    Text("外部联系会打开其他应用，已复制或发送的信息无法在这里撤回。", style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        if (extractedDigits.length == 11 && extractedDigits.startsWith("1")) {
                            FilledTonalButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$extractedDigits")).apply {
                                                putExtra("sms_body", "同学你好，我在工大课表互助广场看到你发布的「${post.title}」：")
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(RadiusTokens.Md),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                            ) {
                                Text("短信联系发起人", style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    onCopyContact(extractedDigits)
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Intent.ACTION_VIEW,
                                                Uri.parse("mqqwpa://im/chat?chat_type=wpa&uin=$extractedDigits&version=1&src_type=web")
                                            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(RadiusTokens.Md),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                            ) {
                                Text("打开 QQ 联系发起人", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (!isMine && post.isLegacyUnowned) {
                    XPeachWell(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (signedIn && post.canClaimLegacy && !loading && !loadFailed) {
                                "可核对发帖时的云账号，或使用当时保存的认领码。找不到认领码时可在下方举报说明情况。"
                            } else {
                                "旧帖尚未绑定云账号。仅凭联系方式或学号无法认领管理权，可在下方举报并说明旧帖归属问题。"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (signedIn && post.canClaimLegacy && !loading && !loadFailed) {
                            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                            CampusTextButton(label = "用原云账号核对归属", onClick = { onClaimLegacyOwnership("") })
                            if (!showLegacyClaimBox) {
                                OutlinedButton(
                                    onClick = { showLegacyClaimBox = true },
                                    shape = RoundedCornerShape(RadiusTokens.Md),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                ) {
                                    Text("认领以前发布的帖子", style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                OutlinedTextField(
                                    value = legacyProofInput,
                                    visualTransformation = PasswordVisualTransformation(),
                                    onValueChange = { legacyProofInput = it },
                                    label = { Text("输入发帖时保存的认领码") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(RadiusTokens.Md),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                                Button(
                                    enabled = legacyProofInput.trim().length >= 32,
                                    onClick = {
                                        onClaimLegacyOwnership(legacyProofInput.trim())
                                        legacyProofInput = ""
                                        showLegacyClaimBox = false
                                    },
                                    shape = RoundedCornerShape(RadiusTokens.Md),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                ) {
                                    Text("核对认领码", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (canManagePost) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            confirmation = MomentsConfirmation(if (post.isResolved) MomentsDecision.REOPEN else MomentsDecision.FINISH)
                        },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                    ) {
                        Text(if (post.isResolved) "重新开启" else "交接完成，完结帖子")
                    }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { confirmation = MomentsConfirmation(MomentsDecision.DELETE) },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                    ) {
                        Text("删除帖子", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    CampusTextButton(
                        label = if (post.isLegacyUnowned) "举报并说明旧帖归属" else "认领争议与举报",
                        onClick = { confirmation = MomentsConfirmation(MomentsDecision.REPORT) }
                    )
                }
                }
            }
        },
        confirmButton = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                if (canWrite && !signedIn && composer.effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) {
                    CampusPrimaryButton(label = "登录后申请", onClick = onLogin)
                } else if (canWrite) CampusPrimaryButton(
                    label = if (composer.effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) "提交私密联系申请" else "发表公开留言",
                    enabled = !busy && when (composer.effectiveAudience) {
                        ContactComposerAudience.PRIVATE_REQUEST ->
                            composer.privateMessage.trim().isNotEmpty() && composer.privateContact.trim().isNotEmpty()
                        ContactComposerAudience.PUBLIC_COMMENT ->
                            composer.publicComment.trim().isNotEmpty()
                    },
                    onClick = {
                        val payload = composer.captureSubmitPayload()
                        if (payload.audience == ContactComposerAudience.PRIVATE_REQUEST) {
                            onSubmitContactRequest(
                                payload.text,
                                payload.contact,
                                payload.clientMessageId
                            ) { ok ->
                                if (ok) composer.onSubmitSucceeded(payload) else composer.onSubmitFailed(payload)
                            }
                        } else {
                            onSubmitComment(
                                payload.text,
                                payload.contact,
                                payload.clientMessageId
                            ) { ok ->
                                if (ok) composer.onSubmitSucceeded(payload) else composer.onSubmitFailed(payload)
                            }
                        }
                    }
                )
            }
        },
        dismissButton = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                CampusTextButton(
                    label = stringResource(R.string.settings_hub_action_close),
                    onClick = onDismiss
                )
            }
        }
    )
}

internal fun copyTextToClipboard(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
}
