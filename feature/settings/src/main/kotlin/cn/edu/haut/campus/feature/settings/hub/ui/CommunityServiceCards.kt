package cn.edu.haut.campus.feature.settings.hub.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.CategoryColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CampusClubCategory
import cn.edu.haut.campus.core.model.CampusClubItem
import cn.edu.haut.campus.core.model.CampusCompetitionItem
import cn.edu.haut.campus.core.model.CompetitionCareerGoal
import cn.edu.haut.campus.core.model.CompetitionCompassResult
import cn.edu.haut.campus.core.model.CompetitionGradeStage
import cn.edu.haut.campus.core.model.CompetitionSkillPreference
import cn.edu.haut.campus.core.model.PresetQqChannelItem

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MajorInterestCompassCard(
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    gradeStage: CompetitionGradeStage,
    onSelectGradeStage: (CompetitionGradeStage) -> Unit,
    careerGoal: CompetitionCareerGoal,
    onSelectCareerGoal: (CompetitionCareerGoal) -> Unit,
    skillPref: CompetitionSkillPreference,
    onSelectSkillPref: (CompetitionSkillPreference) -> Unit,
    compassResult: CompetitionCompassResult,
    onInspectCompetition: (CampusCompetitionItem) -> Unit,
    onJoinClub: (CampusClubItem) -> Unit,
    onApplyToFilter: () -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.primaryAccentCardColor
    ) {
        val headerLead: @Composable (Modifier) -> Unit = { leadModifier ->
            Row(
                modifier = leadModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Box(
                    modifier = Modifier
                        .size(SizeTokens.Size40)
                        .clip(RoundedCornerShape(RadiusTokens.Control))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = AlphaTokens.MutedText)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(SizeTokens.Size22)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                    Text(
                        text = "参赛方向筛选",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "按年级、目标和兴趣推荐适合的竞赛",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        val togglePill: @Composable () -> Unit = {
            XPeachFilterPill(
                label = if (isExpanded) "收起" else "展开",
                selected = isExpanded,
                compact = true,
                modifier = Modifier.minimumInteractiveComponentSize(),
                onClick = onToggleExpand
            )
        }

        if (isLargeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                headerLead(Modifier.fillMaxWidth())
                togglePill()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                headerLead(
                    Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Regular)
                )
                togglePill()
            }
        }

        if (isExpanded) {
            Spacer(modifier = Modifier.height(SpacingTokens.Lg))
            XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)
            Spacer(modifier = Modifier.height(SpacingTokens.Md))

            Text(
                text = "1. 年级阶段",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (st in CompetitionGradeStage.entries) {
                    XPeachFilterPill(
                        label = st.shortLabel,
                        selected = gradeStage == st,
                        compact = true,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { onSelectGradeStage(st) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))
            Text(
                text = "2. 参赛目标",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (goal in CompetitionCareerGoal.entries) {
                    XPeachFilterPill(
                        label = goal.shortLabel,
                        selected = careerGoal == goal,
                        compact = true,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { onSelectCareerGoal(goal) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))
            Text(
                text = "3. 兴趣方向",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (pref in CompetitionSkillPreference.entries) {
                    XPeachFilterPill(
                        label = pref.shortLabel,
                        selected = skillPref == pref,
                        compact = true,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        onClick = { onSelectSkillPref(pref) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Lg))
            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Lg)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Text(
                        text = "推荐竞赛",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = XPeachTheme.readablePrimary
                    )
                    Text(
                        text = compassResult.stageSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    for ((stepTitle, item) in compassResult.entryStepOrder) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                .clip(RoundedCornerShape(RadiusTokens.Md))
                                .background(XPeachTheme.elevatedWellColor)
                                .clickable(role = Role.Button) { onInspectCompetition(item) }
                                .padding(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Compact)
                        ) {
                            Text(
                                text = stepTitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = XPeachTheme.readablePrimary
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${item.tierBadge} · ${item.registrationWindow}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (compassResult.recommendedClubs.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                        Text(
                            text = "相关社团",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            for (club in compassResult.recommendedClubs) {
                                XPeachFilterPill(
                                    label = "加群 · ${club.name} (${club.qqGroupNumber})",
                                    selected = false,
                                    compact = true,
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                    onClick = { onJoinClub(club) }
                                )
                            }
                            XPeachFilterPill(
                                label = "应用到列表筛选",
                                selected = true,
                                compact = true,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                                onClick = onApplyToFilter
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommunityBulletinHeroCard(
    title: String,
    content: String,
    tag: String,
    availability: cn.edu.haut.campus.core.model.CampusContentAvailability,
    clubsCount: Int,
    competitionsCount: Int
) {
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.secondaryAccentCardColor
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
        ) {
            Box(
                modifier = Modifier
                    .size(SizeTokens.Size40)
                    .clip(RoundedCornerShape(RadiusTokens.Control))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = AlphaTokens.MutedText)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Campaign,
                    contentDescription = null,
                    tint = XPeachTheme.readablePrimary,
                    modifier = Modifier.size(SizeTokens.Size22)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    if (tag.isNotBlank()) {
                        XPeachStatusDotText(
                            text = tag,
                            dotColor = XPeachTheme.readablePrimary
                        )
                    }
                    XPeachStatusBadge(
                        text = "$clubsCount 个社团 · $competitionsCount 项竞赛",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )

                CampusContentPeriod(availability)
                if (content.isNotBlank()) {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

internal data class ClubCategoryVisualMeta(
    val icon: ImageVector,
    val accentColor: Color
)

@Composable
internal fun resolveClubCategoryVisual(category: CampusClubCategory): ClubCategoryVisualMeta {
    val isDark = XPeachTheme.isDark
    return when (category) {
        CampusClubCategory.TECH_INNOVATION -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.Memory,
            accentColor = CategoryColorTokens.techBlue(isDark)
        )
        CampusClubCategory.ART_PERFORMANCE -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.Palette,
            accentColor = CategoryColorTokens.artPink(isDark)
        )
        CampusClubCategory.ACADEMIC_CULTURE -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.AutoAwesome,
            accentColor = CategoryColorTokens.academicPurple(isDark)
        )
        CampusClubCategory.SPORTS_FITNESS -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.EmojiEvents,
            accentColor = CategoryColorTokens.sportsEmerald(isDark)
        )
        CampusClubCategory.VOLUNTEER_ORG -> ClubCategoryVisualMeta(
            icon = Icons.Rounded.VolunteerActivism,
            accentColor = CategoryColorTokens.volunteerAmber(isDark)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CampusClubCard(
    club: CampusClubItem,
    effectiveGroupNo: String,
    isGroupCustomized: Boolean,
    onEditGroupNo: () -> Unit,
    onCopyGroupNo: () -> Unit,
    onJoinGroup: () -> Unit
) {
    val visual = resolveClubCategoryVisual(club.category)
    val iconBgAlpha = if (XPeachTheme.isDark) AlphaTokens.SubtleFillDark else AlphaTokens.SubtleFillLight

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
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
                    text = club.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { heading() }
                )

                CampusContentPeriod(club.availability)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    if (club.pinned) {
                        XPeachStatusBadge(
                            text = "合作社团",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = XPeachTheme.readablePrimary
                        )
                    }
                    XPeachStatusBadge(
                        text = club.category.label,
                        containerColor = visual.accentColor.copy(alpha = iconBgAlpha),
                        contentColor = visual.accentColor
                    )
                    if (club.affiliatedUnit.isNotBlank()) {
                        XPeachStatusBadge(
                            text = club.affiliatedUnit,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (club.summary.isNotBlank()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Regular))
            Text(
                text = club.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (club.highlights.isNotEmpty()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (tag in club.highlights) {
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
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(TouchTargetTokens.IconSm)
                    )
                    Text(
                        text = "活动场地：${club.activityVenue}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Row(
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
                            text = "QQ 群：$effectiveGroupNo",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                    if (isGroupCustomized) {
                        XPeachStatusDotText(
                            text = "已修改",
                            dotColor = XPeachTheme.readablePrimary
                        )
                    }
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
                label = "修改群号",
                selected = false,
                compact = true,
                modifier = Modifier.minimumInteractiveComponentSize(),
                onClick = onEditGroupNo
            )
            XPeachFilterPill(
                label = "复制群号",
                selected = false,
                compact = true,
                modifier = Modifier.minimumInteractiveComponentSize(),
                onClick = onCopyGroupNo
            )
            XPeachFilterPill(
                label = "加入群聊",
                selected = true,
                compact = false,
                modifier = Modifier.minimumInteractiveComponentSize(),
                onClick = onJoinGroup
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CampusChannelCard(
    channel: PresetQqChannelItem,
    effectiveUrl: String,
    isCustomized: Boolean,
    onEditUrl: () -> Unit,
    onOpenChannel: () -> Unit
) {
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenChannel
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
        ) {
            Box(
                modifier = Modifier
                    .size(TouchTargetTokens.EmptyIconContainer)
                    .clip(RoundedCornerShape(RadiusTokens.Control))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = AlphaTokens.ContainerSoft)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Forum,
                    contentDescription = null,
                    tint = XPeachTheme.readablePrimary,
                    modifier = Modifier.size(SizeTokens.IconLg)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = channel.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { heading() }
                )

                CampusContentPeriod(channel.availability)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    if (channel.pinned) {
                        XPeachStatusBadge(
                            text = "置顶频道",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = XPeachTheme.readablePrimary
                        )
                    }
                    XPeachStatusBadge(
                        text = if (isCustomized) "已自定义" else channel.tagLabel,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        if (channel.subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            Text(
                text = channel.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        XPeachWell(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md)
        ) {
            Text(
                text = effectiveUrl,
                style = MaterialTheme.typography.labelSmall,
                color = XPeachTheme.readablePrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            XPeachFilterPill(
                label = "修改链接",
                selected = false,
                compact = true,
                modifier = Modifier.minimumInteractiveComponentSize(),
                onClick = onEditUrl
            )
            XPeachFilterPill(
                label = "进入频道",
                selected = true,
                compact = false,
                modifier = Modifier.minimumInteractiveComponentSize(),
                onClick = onOpenChannel
            )
        }
    }
}
