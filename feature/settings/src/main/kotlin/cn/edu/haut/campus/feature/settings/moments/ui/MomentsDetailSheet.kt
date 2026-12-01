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
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
    onReportPost: () -> Unit = {},
    onToggleResolved: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val parentDensity = LocalDensity.current
    val parentConfiguration = LocalConfiguration.current
    val isLargeFont = parentDensity.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var legacyProofInput by remember { mutableStateOf("") }
    var showLegacyClaimBox by remember { mutableStateOf(false) }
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

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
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
                                text = "${clue.location} · ${clue.contact}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (contactRequests.isNotEmpty()) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    Text(
                        text = if (isMine) "收到的私密认领/联系会话 (${contactRequests.size})" else "我的私密认领/联系会话 (${contactRequests.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.readablePrimary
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
                            val approvedInitiatorContact = req.initiatorContact
                            if (!approvedInitiatorContact.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = "发起人已授权公开联系方式：$approvedInitiatorContact",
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
                            if (req.status != "BLOCKED" && req.status != "REJECTED") {
                                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                                OutlinedTextField(
                                    value = replyDraft,
                                    onValueChange = { composer.updateReplyDraft(req.id, it) },
                                    label = {
                                        Text(
                                            if (isMine) "私信回复申请人（核对特征/约定地点）"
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
                                        label = "发送私信回复",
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
                                    if (isMine && req.status != "APPROVED") {
                                        XPeachFilterPill(
                                            label = "同意共享联系",
                                            selected = true,
                                            compact = true,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                            onClick = {
                                                val payload = composer.captureReplyPayload(req.id)
                                                val cleanReply = payload.text.ifBlank { null }
                                                onHandleContactRequestAction(req.id, "APPROVE", cleanReply, payload.clientMessageId) { ok ->
                                                    if (ok) {
                                                        composer.onReplySucceeded(req.id, payload.clientMessageId)
                                                    } else {
                                                        composer.onReplyFailed(req.id, payload.clientMessageId)
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    if (isMine && req.status == "PENDING") {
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
                                            label = "拉黑",
                                            selected = false,
                                            compact = true,
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                            onClick = { onHandleContactRequestAction(req.id, "BLOCK", null, null) { } }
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
                                        label = "拉黑",
                                        selected = false,
                                        compact = true,
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = { onHandleContactRequestAction(req.id, "BLOCK", null, null) { } }
                                    )
                                }
                            }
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

                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                Text(
                    text = if (isMine) "补充公开说明（发帖人不可向自己发起私信申请）" else "联系发起人 / 提供认领线索",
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
                        "通过云端受控接口发送认领/联系申请，仅帖子发起人与您本人可见，建立后支持多轮私信沟通（需先登录云端账号）"
                    } else {
                        "公开线索留言对所有人可见，请勿在公开留言中填写手机号、微信号等个人敏感隐私"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                            if (effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) "我的联系方式（必填，仅发起人可见）"
                            else "公开备注（选填，所有人可见）"
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )

                val extractedDigits = remember(post.contact, post.canViewerReadRealContact) {
                    if (!post.canViewerReadRealContact) null
                    else Regex("""\d{5,11}""").find(post.contact)?.value
                }
                if (extractedDigits != null) {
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
                            text = if (post.canClaimLegacy) {
                                "该帖支持凭发帖时签发的原始高熵所有权凭证（32位以上）认领管理权；为防止冒领，已关闭基于联系方式或脱敏学号的自助认领。"
                            } else {
                                "该帖为历史无主发布记录，为防冒领已关闭自助认领；如需结案、删除或核验处理，请点击下方提交由管理员人工核查。"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (post.canClaimLegacy) {
                            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                            if (!showLegacyClaimBox) {
                                OutlinedButton(
                                    onClick = { showLegacyClaimBox = true },
                                    shape = RoundedCornerShape(RadiusTokens.Md),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                ) {
                                    Text("凭原始高熵所有权凭证认领旧帖", style = MaterialTheme.typography.labelSmall)
                                }
                            } else {
                                OutlinedTextField(
                                    value = legacyProofInput,
                                    onValueChange = { legacyProofInput = it },
                                    label = { Text("输入 32 位以上原始所有权凭证 (claim_token)") },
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
                                    Text("提交所有权凭证核验", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                if (isMine) {
                    if (isLargeFont) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            OutlinedButton(
                                onClick = onToggleResolved,
                                shape = RoundedCornerShape(RadiusTokens.Md),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                            ) {
                                Text(if (post.isResolved) "重新开启" else "标记已找回")
                            }
                            OutlinedButton(
                                onClick = onDelete,
                                shape = RoundedCornerShape(RadiusTokens.Md),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                            ) {
                                Text("删除", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            OutlinedButton(
                                onClick = onToggleResolved,
                                shape = RoundedCornerShape(RadiusTokens.Md),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                            ) {
                                Text(if (post.isResolved) "重新开启" else "标记已找回")
                            }
                            OutlinedButton(
                                onClick = onDelete,
                                shape = RoundedCornerShape(RadiusTokens.Md),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                            ) {
                                Text("删除", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onReportPost,
                        shape = RoundedCornerShape(RadiusTokens.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                    ) {
                        Text(if (post.isLegacyUnowned) "举报 / 申请管理员结案处理" else "举报不良或虚假信息")
                    }
                }
                }
            }
        },
        confirmButton = {
            CompositionLocalProvider(
                LocalDensity provides parentDensity,
                LocalConfiguration provides parentConfiguration
            ) {
                CampusPrimaryButton(
                    label = if (composer.effectiveAudience == ContactComposerAudience.PRIVATE_REQUEST) "提交私密联系申请" else "发表公开留言",
                    enabled = when (composer.effectiveAudience) {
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
