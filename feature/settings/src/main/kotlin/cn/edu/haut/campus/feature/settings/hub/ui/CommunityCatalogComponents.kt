package cn.edu.haut.campus.feature.settings.hub.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateActions
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.CategoryColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.designsystem.tokens.TypographyTokens
import cn.edu.haut.campus.core.model.CampusCompetitionCategory
import cn.edu.haut.campus.core.model.CampusCompetitionItem
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

@Composable
internal fun SettingsUiMatrix.toCommunityCampusViewState(
    hasCachedCatalog: Boolean,
    lastUpdatedText: String? = null,
    onRefresh: () -> Unit,
    onBack: () -> Unit
): CampusViewState = when (status) {
    SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
    SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.settings_hub_community_loading_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_community_loading_desc)
    )
    SettingsUiMatrix.Status.EMPTY -> CampusViewState.Empty(
        title = stringResource(R.string.settings_hub_community_empty_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_community_empty_desc),
        primaryAction = CampusStateActions.refresh(onRefresh)
    )
    SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.settings_hub_community_partial_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_community_partial_desc),
        provenanceKind = ProvenanceBadgeKind.UNVERIFIED,
        primaryAction = CampusStateActions.refresh(onRefresh)
    )
    SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.settings_hub_community_stale_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_community_stale_desc),
        lastUpdatedText = lastUpdatedText,
        primaryAction = CampusStateActions.refresh(onRefresh)
    )
    SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
        title = stringResource(R.string.settings_hub_community_error_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(
                if (retryable) {
                    R.string.settings_hub_community_error_retry_desc
                } else {
                    R.string.settings_hub_community_error_terminal_desc
                }
            ),
        retryable = retryable,
        primaryAction = if (retryable) CampusStateActions.retry(onRefresh) else null,
        secondaryAction = CampusStateActions.back(onBack)
    )
    SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.settings_hub_community_permission_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_community_permission_desc),
        primaryAction = CampusStateActions.refresh(onRefresh),
        secondaryAction = CampusStateActions.back(onBack)
    )
    SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.settings_hub_community_login_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_community_login_desc),
        primaryAction = CampusStateActions.refresh(onRefresh),
        secondaryAction = CampusStateActions.back(onBack)
    )
    SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.settings_hub_community_offline_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(
                if (hasCachedCatalog) {
                    R.string.settings_hub_community_offline_cached_desc
                } else {
                    R.string.settings_hub_community_offline_empty_desc
                }
            ),
        hasCachedContent = hasCachedCatalog,
        primaryAction = CampusStateActions.retry(onRefresh)
    )
    SettingsUiMatrix.Status.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.settings_hub_community_unsupported_title),
        description = message?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.settings_hub_community_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED,
        secondaryAction = CampusStateActions.back(onBack)
    )
}

@Composable
internal fun resolveCompetitionCategoryVisual(category: CampusCompetitionCategory): ClubCategoryVisualMeta {
    val isDark = XPeachTheme.isDark
    return when (category) {
        CampusCompetitionCategory.ALGO_PROGRAMMING -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.Code,
            accentColor = CategoryColorTokens.techBlue(isDark)
        )
        CampusCompetitionCategory.ELECTRONICS_ROBO -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.Memory,
            accentColor = CategoryColorTokens.electronicsCyan(isDark)
        )
        CampusCompetitionCategory.MATH_MODELING -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.Calculate,
            accentColor = CategoryColorTokens.academicPurple(isDark)
        )
        CampusCompetitionCategory.INNOVATION_ENTREPRENEURSHIP -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.EmojiEvents,
            accentColor = CategoryColorTokens.innovationOrange(isDark)
        )
        CampusCompetitionCategory.CYBER_SECURITY_AI -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.Security,
            accentColor = CategoryColorTokens.sportsEmerald(isDark)
        )
        CampusCompetitionCategory.DIGITAL_MEDIA_ART -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.Palette,
            accentColor = CategoryColorTokens.artPink(isDark)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CampusCompetitionCard(
    comp: CampusCompetitionItem,
    isCoreForSelectedMajor: Boolean,
    effectivePartnerQq: String,
    onOpenDetail: () -> Unit,
    onCopyWebsite: () -> Unit,
    onOpenWebsite: () -> Unit,
    onJoinPartnerClub: () -> Unit
) {
    val visual = resolveCompetitionCategoryVisual(comp.category)
    val iconBgAlpha = if (XPeachTheme.isDark) AlphaTokens.SubtleFillDark else AlphaTokens.SubtleFillLight

    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenDetail
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
        ) {
            Box(
                modifier = Modifier
                    .size(SizeTokens.Size44)
                    .clip(RoundedCornerShape(RadiusTokens.Control))
                    .background(visual.accentColor.copy(alpha = iconBgAlpha)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = visual.accentColor,
                    modifier = Modifier.size(SizeTokens.Size22)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = comp.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { heading() }
                )

                CampusContentPeriod(comp.availability)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    if (isCoreForSelectedMajor) {
                        XPeachStatusBadge(
                            text = "本专业推荐",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = XPeachTheme.readablePrimary
                        )
                    } else if (comp.pinned) {
                        XPeachStatusBadge(
                            text = "推荐",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = XPeachTheme.readablePrimary
                        )
                    }
                    XPeachStatusBadge(
                        text = comp.tierBadge,
                        containerColor = visual.accentColor.copy(alpha = iconBgAlpha),
                        contentColor = visual.accentColor
                    )
                    XPeachStatusBadge(
                        text = comp.difficultyLabel,
                        containerColor = if (comp.beginnerFriendly) {
                            XPeachTheme.successContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (comp.beginnerFriendly) {
                            XPeachTheme.onSuccessContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        if (comp.summary.isNotBlank()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Regular))
            Text(
                text = comp.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (comp.interestTags.isNotEmpty()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (tag in comp.interestTags) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(RadiusTokens.Xs))
                            .background(
                                MaterialTheme.colorScheme.primaryContainer.copy(
                                    alpha = if (XPeachTheme.isDark) AlphaTokens.SubtleFillDark else AlphaTokens.ContainerSoft
                                )
                            )
                            .padding(horizontal = SpacingTokens.Md, vertical = SpacingTokens.BadgeVertical)
                    ) {
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = XPeachTheme.readablePrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        XPeachWell(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier
                            .size(SizeTokens.IconSm)
                            .padding(top = SpacingTokens.Xxs)
                    )
                    Text(
                        text = "适合专业：${comp.recommendedMajorTracks.joinToString(" · ") { it.label }}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (comp.skillRoadmap.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = visual.accentColor,
                            modifier = Modifier
                                .size(TouchTargetTokens.IconSm)
                                .padding(top = SpacingTokens.Xxs)
                        )
                        Text(
                            text = "备赛建议：${comp.skillRoadmap}",
                            style = MaterialTheme.typography.labelSmall,
                            lineHeight = TypographyTokens.BodySmallLineHeight,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = "赛程与赛制：${comp.registrationWindow} · ${comp.teamMode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "承办与主办：${comp.hautHostCollege}（${comp.organizer}）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (comp.partnerClubName.isNotBlank() && effectivePartnerQq.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = XPeachTheme.readablePrimary,
                            modifier = Modifier.size(SizeTokens.IconSm)
                        )
                        Text(
                            text = "关联社团：${comp.partnerClubName}（QQ 群：$effectivePartnerQq）",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = XPeachTheme.readablePrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(TouchTargetTokens.IconSm)
                    )
                    Text(
                        text = if (comp.officialWebsiteUrl.isBlank()) "暂未提供赛事官网" else "官方网站：${comp.officialWebsiteUrl}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.readablePrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            XPeachFilterPill(
                label = "赛事详情",
                selected = false,
                compact = true,
                modifier = Modifier.minimumInteractiveComponentSize(),
                onClick = onOpenDetail
            )
            if (comp.officialWebsiteUrl.isNotBlank()) {
                XPeachFilterPill(
                    label = "复制链接",
                    selected = false,
                    compact = true,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    onClick = onCopyWebsite
                )
            }
            if (comp.partnerClubName.isNotBlank() && effectivePartnerQq.isNotBlank()) {
                XPeachFilterPill(
                    label = "加入社团群",
                    selected = false,
                    compact = true,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    onClick = onJoinPartnerClub
                )
            }
            if (comp.officialWebsiteUrl.isNotBlank()) {
                XPeachFilterPill(
                    label = "打开官网",
                    selected = true,
                    compact = false,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                    onClick = onOpenWebsite
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CompetitionDetailDialog(
    comp: CampusCompetitionItem,
    effectivePartnerQq: String,
    onDismiss: () -> Unit,
    onCopyWebsite: () -> Unit,
    onOpenWebsite: () -> Unit,
    onJoinPartnerClub: () -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                Text(
                    text = comp.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    XPeachStatusBadge(
                        text = comp.tierBadge,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary
                    )
                    XPeachStatusBadge(
                        text = comp.difficultyLabel,
                        containerColor = if (comp.beginnerFriendly) {
                            XPeachTheme.successContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (comp.beginnerFriendly) {
                            XPeachTheme.onSuccessContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                CampusContentPeriod(comp.availability)
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = "赛事级别与认可度",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = XPeachTheme.readablePrimary
                        )
                        Text(
                            text = comp.recognitionValueText(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = "适合专业与对象",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = comp.targetPersonaText(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        Text(
                            text = "分阶段备赛建议",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        for ((stageTitle, stageDesc) in comp.stagedProgressionRoadmap()) {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                                Text(
                                    text = stageTitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = XPeachTheme.readablePrimary
                                )
                                Text(
                                    text = stageDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = "组织单位与官网",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "校内承办：${comp.hautHostCollege}\n主办单位：${comp.organizer}\n赛程窗口：${comp.registrationWindow}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (comp.partnerClubName.isNotBlank() && effectivePartnerQq.isNotBlank()) {
                            Text(
                                text = "关联社团：${comp.partnerClubName}（QQ 群：$effectivePartnerQq）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = XPeachTheme.readablePrimary
                            )
                        }
                        Text(
                            text = if (comp.officialWebsiteUrl.isBlank()) "暂未提供赛事官网" else "官方网站：${comp.officialWebsiteUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    if (comp.officialWebsiteUrl.isNotBlank()) {
                        XPeachFilterPill(
                            label = "复制链接",
                            selected = false,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = onCopyWebsite
                        )
                    }
                    if (comp.partnerClubName.isNotBlank() && effectivePartnerQq.isNotBlank()) {
                        XPeachFilterPill(
                            label = "加社团群",
                            selected = false,
                            compact = true,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                            onClick = onJoinPartnerClub
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (comp.officialWebsiteUrl.isNotBlank()) {
                CampusPrimaryButton(
                    label = "打开官网",
                    onClick = onOpenWebsite
                )
            }
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_hub_action_close),
                onClick = onDismiss
            )
        }
    )
}

internal fun openCompetitionWebsite(
    context: Context,
    title: String,
    url: String
): String {
    val cleanUrl = url.trim()
    copyCommunityText(context, "$title 官网", cleanUrl)
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "已复制链接，正在打开「$title」官网…"
    }.getOrElse {
        "已复制「$title」官网链接到剪贴板：$cleanUrl"
    }
}

internal fun copyCommunityText(context: Context, label: String, text: String) {
    runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}

internal fun openOrCopyClubQqGroup(
    context: Context,
    clubName: String,
    groupNumber: String
): String {
    val cleanNo = cn.edu.haut.campus.feature.settings.hub.state.feedbackGroup(groupNumber)
        ?: return "暂未配置有效群号，请通过社团公布的渠道核实。"
    copyCommunityText(context, "$clubName QQ群号", cleanNo)
    val qqCardUri = Uri.parse(
        "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$cleanNo&card_type=group&source=qrcode"
    )
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, qqCardUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "已复制群号，正在打开手机 QQ…"
    }.getOrElse {
        "已将群号复制到剪贴板"
    }
}

internal fun openPresetQqChannel(
    context: Context,
    channelTitle: String,
    inviteUrl: String
): String {
    val cleanUrl = cn.edu.haut.campus.feature.settings.hub.state.feedbackChannel(inviteUrl)
        ?: return "暂无有效频道链接，可通过问题反馈入口联系维护者。"
    copyCommunityText(context, channelTitle, cleanUrl)
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        "正在打开「$channelTitle」..."
    }.getOrElse {
        "已复制「$channelTitle」链接"
    }
}
