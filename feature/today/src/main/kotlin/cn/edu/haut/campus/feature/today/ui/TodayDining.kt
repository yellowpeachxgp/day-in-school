package cn.edu.haut.campus.feature.today.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachSwitch
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.AggregatedDishRating
import cn.edu.haut.campus.core.domain.CampusDiningRecommender
import cn.edu.haut.campus.core.domain.CanteenDishReview
import cn.edu.haut.campus.core.domain.ClassEndMealRecommendation
import cn.edu.haut.campus.feature.today.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayDiningRecommendHeroCard(
    recommendation: ClassEndMealRecommendation,
    onShuffle: () -> Unit,
    onOpenAllCanteens: () -> Unit,
    onNavigateToCanteen: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val primary = recommendation.primaryCandidate
    val minsLeft = recommendation.minutesUntilClassEnd
    val badgeText = if (minsLeft != null && minsLeft > 0) {
        "距下课 ${minsLeft} 分钟"
    } else {
        "${recommendation.mealSlot.label}推荐"
    }

    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.primaryAccentCardColor,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
        onClick = onOpenAllCanteens
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                XPeachStatusBadge(
                    text = badgeText,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
                Text(
                    text = "下课去 · ${primary.profile.name} 参考★${primary.averageStars}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                ProvenanceBadge(kind = ProvenanceBadgeKind.ESTIMATED, compact = true)
            }
            CampusTextButton(
                label = "收起",
                onClick = onDismiss
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Xs))

        Text(
            text = primary.reasonTag,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Xs))

        Text(
            text = "推荐：${primary.recommendedDishes.joinToString(" · ").ifBlank { "当前无符合偏好的菜品" }}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                XPeachFilterPill(
                    label = "换一家",
                    selected = false,
                    compact = true,
                    onClick = onShuffle
                )
                XPeachFilterPill(
                    label = "打星与红黑榜",
                    selected = false,
                    compact = true,
                    onClick = onOpenAllCanteens
                )
            }
            XPeachFilterPill(
                label = "导航去${primary.profile.shortName}",
                selected = true,
                compact = true,
                onClick = { onNavigateToCanteen(primary.profile.name) }
            )
        }
    }
}

internal fun diningReviewLabel(dish: AggregatedDishRating): String {
    val source = if (dish.hasPresetRating) "含预设参考分 · " else ""
    return "${source}${dish.totalReviewCount} 条个人评价"
}

internal fun diningPriceLabel(price: Int, review: CanteenDishReview?): String {
    val whenRecorded = review?.takeIf { it.priceYuan == price && it.updatedAtEpochMs > 0L }?.let {
        java.time.Instant.ofEpochMilli(it.updatedAtEpochMs)
            .atZone(cn.edu.haut.campus.core.model.HAUT_ZONE_ID).toLocalDate()
    }
    return when {
        whenRecorded != null -> "¥$price · 本人记录 $whenRecorded"
        review?.priceYuan == price -> "¥$price · 本人记录，日期未知"
        else -> "¥$price · 内置参考价，日期未知"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CampusDiningRecommendationDialog(
    recommendation: ClassEndMealRecommendation,
    userReviews: List<CanteenDishReview>,
    mealRecommendEnabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSaveReview: (
        canteenBuildingId: String,
        dishName: String,
        stallLocation: String,
        priceYuan: Int?,
        stars: Int,
        tags: List<String>,
        comment: String
    ) -> Unit,
    onDeleteReview: (canteenBuildingId: String, dishName: String) -> Unit,
    onShuffle: () -> Unit,
    onTestNotification: () -> Unit,
    onNavigateToCanteen: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val primary = recommendation.primaryCandidate
    val block = recommendation.block
    val minsLeft = recommendation.minutesUntilClassEnd

    var selectedDialogTab by remember { mutableIntStateOf(0) } // 0: 下课推荐, 1: 饭菜打星与红黑榜
    var selectedCanteenFilter by remember { mutableStateOf<String?>(null) }
    var editingDishTarget by remember { mutableStateOf<AggregatedDishRating?>(null) }
    var showCustomDishEditor by remember { mutableStateOf(false) }

    val aggregatedDishes = remember(userReviews, selectedCanteenFilter) {
        CampusDiningRecommender.aggregateDishRatings(
            userReviews = userReviews,
            canteenBuildingIdFilter = selectedCanteenFilter
        )
    }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text("食堂推荐与饭菜评价")
                if (selectedDialogTab == 0) {
                    XPeachFilterPill(
                        label = "换个推荐",
                        selected = true,
                        compact = true,
                        onClick = onShuffle
                    )
                } else {
                    XPeachFilterPill(
                        label = "+ 写评价",
                        selected = true,
                        compact = true,
                        onClick = { showCustomDishEditor = true }
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Text(
                    "推荐根据校区、课表和本机评价生成。菜单与评分含内置样例，采集日期未提供，不能确认当前营业或供应。",
                    style = MaterialTheme.typography.bodySmall
                )
                XPeachSegmentedTabs(
                    items = listOf("下课推荐", "饭菜打星 (${userReviews.size})"),
                    selectedIndex = selectedDialogTab,
                    onSelect = { selectedDialogTab = it }
                )

                if (selectedDialogTab == 0) {
                    // 1. 当前首选推荐卡片
                    XPeachWell {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = "首选 · ${primary.profile.name} 参考★${primary.averageStars}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = XPeachTheme.readablePrimary
                            )
                            XPeachStatusBadge(
                                text = if (minsLeft != null && minsLeft > 0) "距下课 ${minsLeft}m" else recommendation.mealSlot.label
                            )
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                        if (block != null) {
                            Text(
                                text = "参考课段：${block.courseTitle}（${block.classroomText} · ${block.endTime.format(TIME_FMT)} 下课）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                        }
                        Text(
                            text = primary.reasonTag,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                        Text(
                            text = "推荐档口：${primary.recommendedDishes.joinToString(" / ").ifBlank { "当前无符合偏好的菜品" }}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.Md))
                        if (isLargeFont) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                            ) {
                                CampusTonalButton(
                                    label = "导航去${primary.profile.shortName}",
                                    leadingIcon = Icons.Default.Navigation,
                                    onClick = { onNavigateToCanteen(primary.profile.name) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                CampusOutlinedButton(
                                    label = "饭菜打星",
                                    onClick = {
                                        selectedCanteenFilter = primary.profile.buildingId
                                        selectedDialogTab = 1
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                                FilledTonalButton(
                                    onClick = { onNavigateToCanteen(primary.profile.name) },
                                    shape = RoundedCornerShape(RadiusTokens.Md),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = TouchTargetTokens.MinInteractive)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Navigation,
                                        contentDescription = null,
                                        modifier = Modifier.size(SizeTokens.IconSm)
                                    )
                                    Spacer(modifier = Modifier.width(SpacingTokens.Xs))
                                    Text("导航去${primary.profile.shortName}")
                                }
                                OutlinedButton(
                                    onClick = {
                                        selectedCanteenFilter = primary.profile.buildingId
                                        selectedDialogTab = 1
                                    },
                                    shape = RoundedCornerShape(RadiusTokens.Md),
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                                ) {
                                    Text("饭菜打星")
                                }
                            }
                        }
                    }

                    // 2. 校区全部食堂对比
                    Text(
                        text = "全部食堂（按教室距离与你的打星偏好排序）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    for (cand in recommendation.allCandidates) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .clip(RoundedCornerShape(RadiusTokens.Control))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable(role = Role.Button) {
                                    selectedCanteenFilter = cand.profile.buildingId
                                    selectedDialogTab = 1
                                }
                                .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = "${cand.profile.name} 参考★${cand.averageStars}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    cand.walkMinutes?.let { wm ->
                                        Text(
                                            text = "约 ${wm} 分钟",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = XPeachTheme.readablePrimary
                                        )
                                    }
                                }
                                Text(
                                    text = cand.profile.areaLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = cand.recommendedDishes.joinToString(" · ").ifBlank { "当前无符合偏好的菜品" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            XPeachFilterPill(
                                label = "去这里",
                                selected = cand.profile.buildingId == primary.profile.buildingId,
                                compact = true,
                                onClick = { onNavigateToCanteen(cand.profile.name) }
                            )
                        }
                    }

                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

                    // 3. 离下课 1 小时自动通知开关与测试
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "离下课 1 小时自动通知",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "距连续课段下课 60 分钟时弹窗推荐就近食堂",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        XPeachSwitch(
                            checked = mealRecommendEnabled,
                            onCheckedChange = onToggleEnabled
                        )
                    }

                    OutlinedButton(
                        onClick = onTestNotification,
                        shape = RoundedCornerShape(RadiusTokens.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = TouchTargetTokens.MinInteractive)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(SizeTokens.IconSm)
                        )
                        Spacer(modifier = Modifier.width(SpacingTokens.Sm))
                        Text("发送测试推荐通知")
                    }
                } else {
                    // Tab 1: 食堂饭菜红黑榜与打星系统
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        XPeachFilterPill(
                            label = "全部",
                            selected = selectedCanteenFilter == null,
                            compact = true,
                            onClick = { selectedCanteenFilter = null }
                        )
                        for (canteen in CampusDiningRecommender.OPERATING_CANTEENS) {
                            XPeachFilterPill(
                                label = canteen.shortName,
                                selected = selectedCanteenFilter == canteen.buildingId,
                                compact = true,
                                onClick = { selectedCanteenFilter = canteen.buildingId }
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        ProvenanceBadge(kind = ProvenanceBadgeKind.USER_REPORTED, compact = true)
                        Text(
                            text = "打 4-5★ 将在下课前优先推荐，打 1-2★ 将自动从你的推荐中剔除",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    for (dish in aggregatedDishes) {
                        val myStars = dish.myReview?.stars
                        XPeachWell {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = SpacingTokens.Md)
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                    ) {
                                        Text(
                                            text = dish.dishName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        dish.priceYuan?.let { p ->
                                            Text(
                                                text = diningPriceLabel(p, dish.myReview),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = XPeachTheme.readablePrimary
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${dish.canteenShortName} · ${dish.stallLocation} · ${diningReviewLabel(dish)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                XPeachStatusBadge(
                                    text = "★ ${dish.averageStars}",
                                    containerColor = if (dish.isAvoidedByUser) {
                                        XPeachTheme.dangerContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    contentColor = if (dish.isAvoidedByUser) {
                                        XPeachTheme.onDangerContainer
                                    } else {
                                        XPeachTheme.readablePrimary
                                    }
                                )
                            }

                            if (dish.tags.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                                Text(
                                    text = dish.tags.joinToString(" · ") { "#$it" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = XPeachTheme.readablePrimary
                                )
                            }

                            if (dish.displayComment.isNotBlank()) {
                                Spacer(modifier = Modifier.height(SpacingTokens.Compact))
                                Text(
                                    text = dish.displayComment,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Spacer(modifier = Modifier.height(SpacingTokens.Md))

                            // 快捷 1-5 星打分栏 + 写短评按钮（自适应折行，无固定单行高度截断）
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .testTag("today_dining_stars_row_${dish.dishName}")
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    for (star in 1..5) {
                                        val isSelectedStar = myStars != null && star <= myStars
                                        val starA11y = stringResource(
                                            R.string.cis_today_dining_rate_star_a11y,
                                            dish.dishName,
                                            star
                                        )
                                        Box(
                                            modifier = Modifier
                                                .defaultMinSize(
                                                    minWidth = TouchTargetTokens.MinInteractive,
                                                    minHeight = TouchTargetTokens.MinInteractive
                                                )
                                                .clip(RoundedCornerShape(RadiusTokens.Xs))
                                                .semantics(mergeDescendants = true) {
                                                    contentDescription = starA11y
                                                }
                                                .clickable(role = Role.Button) {
                                                    onSaveReview(
                                                        dish.canteenBuildingId,
                                                        dish.dishName,
                                                        dish.stallLocation,
                                                        dish.priceYuan,
                                                        star,
                                                        dish.myReview?.tags ?: if (star <= 2) listOf("避雷") else listOf("味道正"),
                                                        dish.myReview?.comment.orEmpty()
                                                    )
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isSelectedStar) "★" else "☆",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelectedStar) {
                                                    if (myStars <= 2) MaterialTheme.colorScheme.error else XPeachTheme.readablePrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                    if (myStars != null) {
                                        Text(
                                            text = if (myStars <= 2) "${myStars}★ 已避雷" else "我的 ${myStars}★",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (myStars <= 2) MaterialTheme.colorScheme.error else XPeachTheme.readablePrimary
                                        )
                                    }
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    if (dish.myReview != null) {
                                        TextButton(
                                            onClick = { onDeleteReview(dish.canteenBuildingId, dish.dishName) },
                                            contentPadding = PaddingValues(
                                                horizontal = SpacingTokens.Md,
                                                vertical = SpacingTokens.Xs
                                            ),
                                            modifier = Modifier
                                                .testTag("today_dining_revoke_review_${dish.dishName}")
                                                .heightIn(min = TouchTargetTokens.MinInteractive)
                                        ) {
                                            Text("撤销", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    XPeachFilterPill(
                                        label = if (dish.myReview != null) "改评语" else "写评价",
                                        selected = false,
                                        compact = true,
                                        onClick = { editingDishTarget = dish }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = "关闭",
                onClick = onDismiss
            )
        }
    )

    val targetDish = editingDishTarget
    if (targetDish != null || showCustomDishEditor) {
        DishReviewEditorDialog(
            initialDish = targetDish,
            defaultCanteenId = selectedCanteenFilter ?: primary.profile.buildingId,
            onDismiss = {
                editingDishTarget = null
                showCustomDishEditor = false
            },
            onConfirm = { canteenId, dishName, stall, price, stars, tags, comment ->
                onSaveReview(canteenId, dishName, stall, price, stars, tags, comment)
                editingDishTarget = null
                showCustomDishEditor = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DishReviewEditorDialog(
    initialDish: AggregatedDishRating?,
    defaultCanteenId: String,
    onDismiss: () -> Unit,
    onConfirm: (
        canteenBuildingId: String,
        dishName: String,
        stallLocation: String,
        priceYuan: Int?,
        stars: Int,
        tags: List<String>,
        comment: String
    ) -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var canteenId by remember(initialDish, defaultCanteenId) {
        mutableStateOf(initialDish?.canteenBuildingId ?: defaultCanteenId)
    }
    var dishName by remember(initialDish) {
        mutableStateOf(initialDish?.dishName.orEmpty())
    }
    var stallLocation by remember(initialDish) {
        mutableStateOf(initialDish?.stallLocation.orEmpty())
    }
    var priceText by remember(initialDish) {
        mutableStateOf(initialDish?.priceYuan?.toString().orEmpty())
    }
    var stars by remember(initialDish) {
        mutableIntStateOf(initialDish?.myReview?.stars ?: 5)
    }
    var selectedTags by remember(initialDish) {
        mutableStateOf((initialDish?.myReview?.tags ?: initialDish?.tags.orEmpty()).toSet())
    }
    var comment by remember(initialDish) {
        mutableStateOf(initialDish?.myReview?.comment.orEmpty())
    }

    val starMeaning = when (stars) {
        1 -> "1★ 踩雷（下课不再推荐）"
        2 -> "2★ 一般（下课不再推荐）"
        3 -> "3★ 还行"
        4 -> "4★ 推荐（下课优先推荐）"
        else -> "5★ 强烈推荐（下课优先推荐）"
    }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialDish != null) "评价 · ${initialDish.dishName}" else "新增食堂菜品评价") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                if (initialDish == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for (canteen in CampusDiningRecommender.OPERATING_CANTEENS) {
                            XPeachFilterPill(
                                label = canteen.shortName,
                                selected = canteenId == canteen.buildingId,
                                compact = true,
                                onClick = { canteenId = canteen.buildingId }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = dishName,
                        onValueChange = { dishName = it },
                        label = { Text("菜品名称（如：二楼黄焖鸡米饭）") },
                        singleLine = true,
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isLargeFont) {
                        OutlinedTextField(
                            value = stallLocation,
                            onValueChange = { stallLocation = it },
                            label = { Text("楼层/档口") },
                            singleLine = true,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it },
                            label = { Text("价格(元)") },
                            singleLine = true,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                            OutlinedTextField(
                                value = stallLocation,
                                onValueChange = { stallLocation = it },
                                label = { Text("楼层/档口") },
                                singleLine = true,
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = priceText,
                                onValueChange = { priceText = it },
                                label = { Text("价格(元)") },
                                singleLine = true,
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 1-5 星选择器
                XPeachWell {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                        ) {
                            for (s in 1..5) {
                                val selectStarA11y = stringResource(R.string.cis_today_dining_select_star_a11y, s)
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = TouchTargetTokens.MinInteractive,
                                            minHeight = TouchTargetTokens.MinInteractive
                                        )
                                        .clip(RoundedCornerShape(RadiusTokens.Xs))
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = selectStarA11y
                                        }
                                        .clickable(role = Role.Button) { stars = s },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (s <= stars) "★" else "☆",
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = if (s <= stars) {
                                            if (stars <= 2) MaterialTheme.colorScheme.error else XPeachTheme.readablePrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                        Text(
                            text = starMeaning,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (stars <= 2) MaterialTheme.colorScheme.error else XPeachTheme.readablePrimary
                        )
                    }
                }

                // 快捷标签
                Text(
                    text = "快捷标签",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (tag in CampusDiningRecommender.QUICK_REVIEW_TAGS) {
                        val isTagSelected = tag in selectedTags
                        XPeachFilterPill(
                            label = tag,
                            selected = isTagSelected,
                            compact = true,
                            onClick = {
                                selectedTags = if (isTagSelected) selectedTags - tag else selectedTags + tag
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("简短评价（选填，如：肉量足、微辣刚好）") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusTextButton(
                label = "保存评价",
                onClick = {
                    val finalName = dishName.trim()
                    if (finalName.isNotEmpty()) {
                        onConfirm(
                            canteenId,
                            finalName,
                            stallLocation.trim(),
                            priceText.trim().toIntOrNull(),
                            stars,
                            selectedTags.toList(),
                            comment.trim()
                        )
                    }
                }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = "取消",
                onClick = onDismiss
            )
        }
    )
}
