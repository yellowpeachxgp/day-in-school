package cn.edu.haut.campus.feature.settings.library.seat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.LibraryRegionSeatsSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingRecord
import cn.edu.haut.campus.core.campusservices.LibrarySeatItem
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.LibraryStudyRegionItem
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import java.time.LocalDate

/**
 * 第二步：自习室选择卡片（支持楼层筛选、历史偏好一键带入与手动指定已知座位）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatRegionPickerCard(
    targetDate: LocalDate,
    seatSnapshot: LibraryRegionSeatsSnapshot?,
    recentRecord: LibrarySeatBookingRecord?,
    bookingPlans: List<LibraryBookingPlanEntity>,
    regions: List<LibraryStudyRegionItem>,
    filteredRegions: List<LibraryStudyRegionItem>,
    floorOptions: List<String>,
    selectedFloorFilter: String,
    selectedRegion: LibraryStudyRegionItem?,
    isLoadingRegions: Boolean,
    regionsLoadError: String?,
    onSelectFloor: (String) -> Unit,
    onRefreshRegions: () -> Unit,
    onOpenKnownSeatEditor: () -> Unit,
    onApplySavedPreference: (area: String, seats: String) -> Unit,
    onApplyRecentRecord: (LibrarySeatBookingRecord) -> Unit,
    onSelectRegion: (LibraryStudyRegionItem) -> Unit,
    onRequireLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val regionItemShape = RoundedCornerShape(RadiusTokens.Control)
    XPeachCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "2. 选择自习室",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                CampusTextButton(
                    label = if (isLoadingRegions) "刷新中…" else "刷新目录",
                    enabled = !isLoadingRegions,
                    onClick = onRefreshRegions
                )
            }

            Text(
                text = "选好座位后按时提醒。目录仅提供座位名称，不代表 $targetDate 的空闲情况。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            seatSnapshot?.let { snapshot ->
                Text(
                    text = "目录来源：${snapshot.bookingDate}${if (snapshot.isCachedLayout) "（已保存）" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                CampusOutlinedButton(
                    label = "指定已知座位",
                    onClick = onOpenKnownSeatEditor
                )
                val savedPreferences = bookingPlans
                    .map { it.preferredAreaName to it.preferredSeatLabel }
                    .filter { it.first.isNotBlank() && it.second.isNotBlank() }
                    .distinct()
                    .take(3)
                savedPreferences.forEach { (area, seats) ->
                    CampusTextButton(
                        label = "已保存：$area · $seats",
                        onClick = { onApplySavedPreference(area, seats) }
                    )
                }
            }

            if (recentRecord != null && recentRecord.regionName.isNotBlank()) {
                CampusTonalButton(
                    label = "使用上次座位：${recentRecord.regionName} · ${recentRecord.seatName}号",
                    onClick = { onApplyRecentRecord(recentRecord) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (floorOptions.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (floor in floorOptions) {
                        XPeachFilterPill(
                            label = floor,
                            selected = selectedFloorFilter == floor,
                            onClick = { onSelectFloor(floor) }
                        )
                    }
                }
            }

            when {
                isLoadingRegions && regions.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpacingTokens.Sm),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CampusServicesInlineProgress()
                        Text(
                            text = "正在加载自习室列表…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                regionsLoadError != null && regions.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Text(
                            text = "暂时无法更新目录，可使用已保存座位或指定已知座位，不影响提前建计划。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CampusServicesAdaptiveActionPair(
                            primary = { btnMod ->
                                CampusTonalButton(
                                    label = "重新加载",
                                    onClick = onRefreshRegions,
                                    modifier = btnMod
                                )
                            },
                            secondary = { btnMod ->
                                CampusOutlinedButton(
                                    label = "登录学号",
                                    onClick = onRequireLogin,
                                    modifier = btnMod
                                )
                            }
                        )
                    }
                }
                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for (region in filteredRegions) {
                            val isSelected = selectedRegion?.regionName == region.regionName
                            val bgColor = if (isSelected) {
                                XPeachTheme.primaryAccentCardColor
                            } else {
                                XPeachTheme.elevatedWellColor
                            }
                            val cleanRegionName = region.regionName.cleanNullLiteral("自习室")
                            val cleanLayerName = region.layerName.cleanNullLiteral("图书馆")
                            val cleanOpenTime = region.openTime.cleanNullLiteral("07:30")
                            val cleanCloseTime = region.closeTime.cleanNullLiteral("22:00")
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = TouchTargetTokens.MinInteractive)
                                    .clip(regionItemShape)
                                    .background(bgColor, regionItemShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                width = BorderTokens.Strong,
                                                color = XPeachTheme.readablePrimary.copy(alpha = 0.55f),
                                                shape = regionItemShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .semantics(mergeDescendants = true) { selected = isSelected }
                                    .clickable(role = Role.RadioButton) { onSelectRegion(region) }
                                    .padding(
                                        horizontal = SpacingTokens.Lg,
                                        vertical = SpacingTokens.Regular
                                    ),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs),
                                    itemVerticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isSelected) "✓ $cleanRegionName" else cleanRegionName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            XPeachTheme.readablePrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = "${region.totalSeats} 个座位",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "$cleanLayerName · 参考开放时间 $cleanOpenTime-$cleanCloseTime",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 第三步：座位号选择卡片（支持最多 3 个首选/备选座位、分页浏览与随机选座）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatNumberPickerCard(
    selectedRegion: LibraryStudyRegionItem?,
    sessionState: LibrarySeatSessionState,
    selectedSeatNames: List<String>,
    allSeats: List<LibrarySeatItem>,
    seatChunks: List<List<LibrarySeatItem>>,
    selectedSeatPage: Int,
    currentSeatPageItems: List<LibrarySeatItem>,
    isLoadingSeats: Boolean,
    seatsLoadError: String?,
    onRefreshSeats: () -> Unit,
    onClearSelectedSeats: () -> Unit,
    onRemoveSelectedSeat: (String) -> Unit,
    onRandomPickThree: () -> Unit,
    onSelectSeatPage: (Int) -> Unit,
    onToggleSeat: (LibrarySeatItem) -> Unit,
    onReloadFallback: () -> Unit,
    onRequireLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    XPeachCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "3. 选择座位（最多 3 个）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = if (selectedRegion != null) {
                            "${selectedRegion.regionName} · 官方页面可按此顺序检查备选座位"
                        } else {
                            "请先在上方选择自习室"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedRegion != null) {
                    CampusTextButton(
                        label = if (isLoadingSeats) "读取中…" else "刷新座位",
                        enabled = !isLoadingSeats,
                        onClick = onRefreshSeats
                    )
                }
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

            if (selectedSeatNames.isEmpty()) {
                Text(
                    text = "请在下方点击选择座位号（最多 3 个）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已选座位（点击取消）：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    CampusTextButton(
                        label = "清空",
                        onClick = onClearSelectedSeats
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    selectedSeatNames.forEachIndexed { idx, seatNo ->
                        val rankLabel = when (idx) {
                            0 -> "首选"
                            1 -> "备选1"
                            else -> "备选2"
                        }
                        XPeachFilterPill(
                            label = "$rankLabel: ${seatNo}号 ✕",
                            selected = true,
                            compact = true,
                            onClick = { onRemoveSelectedSeat(seatNo) }
                        )
                    }
                }
            }

            when {
                isLoadingSeats -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpacingTokens.Sm),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CampusServicesInlineProgress()
                        Text(
                            text = "正在加载座位列表…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                seatsLoadError != null && allSeats.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Text(
                            text = "暂时无法更新座位表，已选座位保留；也可以指定已知座位。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CampusServicesAdaptiveActionPair(
                            primary = { btnMod ->
                                CampusTonalButton(
                                    label = "重新加载",
                                    onClick = onReloadFallback,
                                    modifier = btnMod
                                )
                            },
                            secondary = if (sessionState !is LibrarySeatSessionState.Authenticated) {
                                { btnMod ->
                                    CampusOutlinedButton(
                                        label = "登录学号",
                                        onClick = onRequireLogin,
                                        modifier = btnMod
                                    )
                                }
                            } else {
                                null
                            }
                        )
                    }
                }
                allSeats.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        Text(
                            text = "还没有座位表，可在上方指定已知座位，或更新目录后点选。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CampusTonalButton(
                            label = "重新加载座位表",
                            onClick = onReloadFallback,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        XPeachFilterPill(
                            label = "随机选 3 个",
                            selected = false,
                            onClick = onRandomPickThree
                        )
                    }

                    if (seatChunks.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            seatChunks.forEachIndexed { pageIndex, chunk ->
                                val firstSeat = chunk.firstOrNull()?.seatName.orEmpty()
                                val lastSeat = chunk.lastOrNull()?.seatName.orEmpty()
                                XPeachFilterPill(
                                    label = "$firstSeat-${lastSeat}号",
                                    selected = selectedSeatPage == pageIndex,
                                    onClick = { onSelectSeatPage(pageIndex) }
                                )
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        for (seat in currentSeatPageItems) {
                            val isPicked = seat.seatName in selectedSeatNames
                            val pickIndex = selectedSeatNames.indexOf(seat.seatName)
                            val seatLabel = when {
                                isPicked && pickIndex == 0 -> "★${seat.seatName}"
                                isPicked -> "✓${seat.seatName}"
                                else -> seat.seatName
                            }
                            XPeachFilterPill(
                                label = seatLabel,
                                selected = isPicked,
                                onClick = { onToggleSeat(seat) }
                            )
                        }
                    }
                }
            }
        }
    }
}
