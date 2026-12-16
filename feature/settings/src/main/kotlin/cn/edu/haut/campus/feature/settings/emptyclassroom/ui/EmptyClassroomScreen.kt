package cn.edu.haut.campus.feature.settings.emptyclassroom.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.CampusStudyRoomCatalog
import cn.edu.haut.campus.core.domain.ChineseLabel
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.emptyclassroom.state.EmptyClassroomSlotController
import cn.edu.haut.campus.feature.settings.emptyclassroom.state.EmptyClassroomUiState
import cn.edu.haut.campus.feature.settings.library.seat.ui.CampusServicesMatrixBody
import cn.edu.haut.campus.feature.settings.library.seat.ui.toCampusServicesViewState
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EmptyClassroomScreenContent(
    state: EmptyClassroomUiState,
    onNavigateToMapWithRoom: (String) -> Unit,
    onBack: () -> Unit,
    nowProvider: () -> ZonedDateTime = { ZonedDateTime.now(HAUT_ZONE_ID) }
) {
    val currentTerm = state.currentTerm
    val courses = state.courses
    val rules = state.rules
    val periodTimes = state.periodTimes
    val calendarOverrides = state.calendarOverrides
    val occurrenceOverrides = state.occurrenceOverrides
    val prefs = state.prefs
    val lifecycleOwner = LocalLifecycleOwner.current

    val slotController = remember(nowProvider) { EmptyClassroomSlotController(nowProvider) }
    val today = slotController.today
    val weekMonday = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
    val currentTeachingWeek = remember(today, currentTerm, calendarOverrides) {
        currentTerm?.let { TeachingWeekCalculator.resolveDate(today, it, calendarOverrides).teachingWeek } ?: 1
    }

    var pickedCampus by remember(prefs.selectedCampusId) { mutableStateOf<String?>(null) }
    val selectedCampusKey = pickedCampus ?: when {
        CampusStudyRoomCatalog.isSongshanCampus(prefs.selectedCampusId) -> "songshanlu"
        (prefs.selectedCampusId.isBlank() || prefs.selectedCampusId == "auto") &&
            rules.any { it.rawRoom.contains("嵩山") || it.rawRoom.contains("齐礼阎") } -> "songshanlu"
        else -> "lianhuajie"
    }
    val source = CampusStudyRoomCatalog.catalogProvenanceForCampus(selectedCampusKey)
    val campusDisplayName = if (selectedCampusKey == "songshanlu") "嵩山路校区" else "莲花街校区"

    val selectedDate = slotController.selectedDate
    val selectedDayOfWeek = selectedDate.dayOfWeek
    val selectedWeekOffset = remember(weekMonday, selectedDate) {
        ChronoUnit.WEEKS.between(
            weekMonday,
            selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        ).toInt()
    }
    val selectedDateInCurrentWeek = selectedDate
    val selectedTeachingWeek = remember(
        selectedDateInCurrentWeek,
        currentTerm,
        calendarOverrides,
        currentTeachingWeek,
        selectedWeekOffset
    ) {
        currentTerm?.let {
            TeachingWeekCalculator.resolveDate(selectedDateInCurrentWeek, it, calendarOverrides).teachingWeek
        } ?: (currentTeachingWeek + selectedWeekOffset)
    }
    val selectedDateShortLabel = remember(selectedDateInCurrentWeek) {
        String.format("%02d-%02d", selectedDateInCurrentWeek.monthValue, selectedDateInCurrentWeek.dayOfMonth)
    }
    val autoSlotResolution = slotController.autoSlotResolution
    val scheduleBasisEvaluation = remember(currentTerm, courses, rules, periodTimes, occurrenceOverrides) {
        CampusStudyRoomCatalog.evaluateCurrentTermScheduleBasis(
            term = currentTerm,
            courses = courses,
            rules = rules,
            periodTimes = periodTimes,
            occurrenceOverrides = occurrenceOverrides
        )
    }
    val outsideTerm = currentTerm != null && (selectedTeachingWeek !in 1..currentTerm.weekCount ||
        selectedDateInCurrentWeek.isBefore(currentTerm.startDate))
    val hasScheduleBasis = scheduleBasisEvaluation.hasBasis && !outsideTerm
    val basisReasonLabel = if (outsideTerm) "所选日期不在当前学期" else scheduleBasisEvaluation.reasonLabel ?: "尚无课表依据"
    val selectedSlotIndex = slotController.selectedSlotIndex
    val slotManuallyPicked = slotController.slotManuallyPicked

    val latestPeriodTimes by rememberUpdatedState(periodTimes)
    val latestTimeTableId by rememberUpdatedState(currentTerm?.timeTableId)

    LaunchedEffect(periodTimes, currentTerm?.timeTableId) {
        slotController.refreshNow(periodTimes, currentTerm?.timeTableId)
    }
    LaunchedEffect(slotController) {
        while (true) {
            delay(60_000L)
            slotController.refreshNow(latestPeriodTimes, latestTimeTableId)
        }
    }
    DisposableEffect(lifecycleOwner, slotController) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                slotController.refreshNow(latestPeriodTimes, latestTimeTableId)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val campusRoomsMap = remember(selectedCampusKey) {
        CampusStudyRoomCatalog.studyRoomsMapForCampus(selectedCampusKey)
    }
    val totalCampusCandidateCount = remember(campusRoomsMap) { campusRoomsMap.values.sumOf { it.size } }
    val buildingKeys = remember(campusRoomsMap) { campusRoomsMap.keys.toList() }
    var selectedBuildingFilter by remember(selectedCampusKey) { mutableStateOf<String?>(null) }

    val activeSlot = CampusStudyRoomCatalog.STUDY_PERIOD_SLOTS[selectedSlotIndex]
    val busyRoomsInSlot = remember(
        selectedDateInCurrentWeek,
        currentTerm,
        courses,
        rules,
        periodTimes,
        calendarOverrides,
        occurrenceOverrides,
        activeSlot
    ) {
        CampusStudyRoomCatalog.findBusyRawRoomsForDate(
            date = selectedDateInCurrentWeek,
            term = currentTerm,
            courses = courses,
            rules = rules,
            periodTimes = periodTimes,
            calendarOverrides = calendarOverrides,
            occurrenceOverrides = occurrenceOverrides,
            slot = activeSlot
        )
    }
    val freeCampusRoomCount = remember(campusRoomsMap, busyRoomsInSlot) {
        campusRoomsMap.values.flatten().count { code -> CampusStudyRoomCatalog.isRoomFree(code, busyRoomsInSlot) }
    }

    val provenanceKind = if (hasScheduleBasis) {
        ProvenanceBadgeKind.DERIVED
    } else {
        ProvenanceBadgeKind.UNVERIFIED
    }
    val provenanceDetailHint = if (hasScheduleBasis) {
        stringResource(R.string.settings_libtools_classroom_derived_detail)
    } else {
        stringResource(R.string.settings_libtools_classroom_unverified_detail)
    }

    val matrixViewState = state.matrix.toCampusServicesViewState(
        loadingTitle = "正在计算自习教室参考名录…",
        emptyTitle = "暂无可用自习教室名录",
        emptyDescription = "请切换校区或稍后刷新教学楼教室数据。",
        partialProvenance = provenanceKind,
        onRefresh = { slotController.refreshNow(latestPeriodTimes, latestTimeTableId) }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
    ) {
        XPeachTopBar(
            title = stringResource(R.string.settings_libtools_classroom_title),
            subtitle = if (hasScheduleBasis) {
                "$campusDisplayName · 名录 $freeCampusRoomCount/$totalCampusCandidateCount 间个人无冲突参考"
            } else {
                "$campusDisplayName · 名录 $totalCampusCandidateCount 间自习教室 · $basisReasonLabel"
            },
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.settings_libtools_nav_back),
                    onClick = onBack
                )
            }
        )

        CampusServicesMatrixBody(
            viewState = matrixViewState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val roomChipShape = RoundedCornerShape(RadiusTokens.Md)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Lg),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
            ) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_libtools_classroom_source_header),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            ProvenanceBadge(
                                kind = provenanceKind,
                                compact = true,
                                detailHint = provenanceDetailHint
                            )
                        }
                        Text(
                            text = (source.sourceReference ?: "校区参考名录") + " · " +
                                (source.verifiedAt?.toString() ?: "核实日期未知"),
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text("开放时间未核实，暂无近期现场报告或实时占用信息。楼层按教室编号推测。")
                        if (hasScheduleBasis) Text(
                            if (busyRoomsInSlot.isEmpty()) "个人课表未查到该时段的上课教室。"
                            else "该时段本人有排课，已排除对应教室。"
                        )
                        Text(
                            text = if (hasScheduleBasis) {
                                "数据来源说明：当前展示为校区公共教学楼自习教室名录 + 个人课表无冲突推算（已自动排除您本人在所选节次有课的教室），非全校教务实时排课占用数据，现场请以教室实际使用情况为准。"
                            } else {
                                "$basisReasonLabel：以下为校区公共教学楼自习教室完整名录（未做个人无冲突过滤），非全校教务实时排课占用数据，现场请以教室实际使用情况为准。"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = "选择校区、周次、星期与节次",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() }
                            )
                            Text(
                                text = "第${selectedTeachingWeek}周 · $selectedDateShortLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            XPeachFilterPill(
                                label = "莲花街校区",
                                selected = selectedCampusKey == "lianhuajie",
                                onClick = { pickedCampus = "lianhuajie" }
                            )
                            XPeachFilterPill(
                                label = "嵩山路校区",
                                selected = selectedCampusKey == "songshanlu",
                                onClick = { pickedCampus = "songshanlu" }
                            )
                            XPeachFilterPill(
                                label = "本周",
                                selected = selectedWeekOffset == 0,
                                onClick = {
                                    slotController.pickDate(
                                        weekMonday.plusDays((selectedDayOfWeek.value - 1).toLong())
                                    )
                                }
                            )
                            XPeachFilterPill(
                                label = "下周",
                                selected = selectedWeekOffset == 1,
                                onClick = {
                                    slotController.pickDate(
                                        weekMonday.plusWeeks(1)
                                            .plusDays((selectedDayOfWeek.value - 1).toLong())
                                    )
                                }
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            for (day in DayOfWeek.entries) {
                                val isExactToday = selectedWeekOffset == 0 && day == today.dayOfWeek
                                XPeachFilterPill(
                                    label = if (isExactToday) "${day.ChineseLabel}(今)" else day.ChineseLabel,
                                    selected = selectedDayOfWeek == day,
                                    onClick = {
                                        slotController.pickDate(
                                            weekMonday.plusWeeks(selectedWeekOffset.toLong())
                                                .plusDays((day.value - 1).toLong())
                                        )
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            CampusStudyRoomCatalog.STUDY_PERIOD_SLOTS.forEachIndexed { idx, slot ->
                                XPeachFilterPill(
                                    label = slot.label,
                                    selected = selectedSlotIndex == idx,
                                    onClick = { slotController.pickSlot(idx) }
                                )
                            }
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = CampusStudyRoomCatalog.studySlotStatusLabel(
                                    manuallyPickedSlotLabel = if (slotManuallyPicked) {
                                        CampusStudyRoomCatalog.STUDY_PERIOD_SLOTS[selectedSlotIndex].label
                                    } else {
                                        null
                                    },
                                    resolution = autoSlotResolution
                                ) + if (slotController.manualDateExpired) " · 所选日期已过期" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (slotManuallyPicked) {
                                CampusTextButton(
                                    label = "恢复自动定位",
                                    onClick = { slotController.restoreAuto(latestPeriodTimes, latestTimeTableId) }
                                )
                            }
                            if (slotController.manualSelectedDate != null) {
                                CampusTextButton(
                                    label = "回到今天",
                                    onClick = { slotController.restoreAutoDate() }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            XPeachFilterPill(
                                label = "全部教学楼",
                                selected = selectedBuildingFilter == null,
                                onClick = { selectedBuildingFilter = null }
                            )
                            for (bName in buildingKeys) {
                                XPeachFilterPill(
                                    label = bName.removeSuffix("教学楼"),
                                    selected = selectedBuildingFilter == bName,
                                    onClick = { selectedBuildingFilter = bName }
                                )
                            }
                        }
                    }
                }

                val buildingsToShow = if (selectedBuildingFilter != null) {
                    listOf(selectedBuildingFilter!!)
                } else {
                    buildingKeys
                }

                for (buildingName in buildingsToShow) {
                    val candidateRooms = campusRoomsMap[buildingName].orEmpty()
                    val freeRooms = if (hasScheduleBasis) {
                        candidateRooms.filter { code -> CampusStudyRoomCatalog.isRoomFree(code, busyRoomsInSlot) }
                    } else {
                        candidateRooms
                    }
                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = buildingName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() }
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    XPeachStatusDotText(
                                        text = if (hasScheduleBasis) {
                                            "个人无冲突 ${freeRooms.size}/${candidateRooms.size} 间"
                                        } else {
                                            basisReasonLabel
                                        },
                                        dotColor = XPeachTheme.readablePrimary
                                    )
                                    ProvenanceBadge(
                                        kind = provenanceKind,
                                        compact = true,
                                        detailHint = provenanceDetailHint
                                    )
                                }
                            }

                            if (freeRooms.isEmpty()) Text("当前筛选没有候选教室，请调整楼栋或节次。")
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                            ) {
                                for (roomCode in freeRooms) {
                                    val floor = CampusStudyRoomCatalog.estimatedFloor(selectedCampusKey, roomCode)
                                    val floorNote = floor?.let { " · 约 " + it + " 层" }.orEmpty()
                                    val roomA11y = stringResource(
                                        R.string.settings_libtools_classroom_nav_room_a11y,
                                        buildingName,
                                        roomCode
                                    )
                                    Row(
                                        modifier = Modifier
                                            .defaultMinSize(
                                                minWidth = TouchTargetTokens.MinInteractive,
                                                minHeight = TouchTargetTokens.MinInteractive
                                            )
                                            .clip(roomChipShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                            .border(
                                                width = BorderTokens.Fresh,
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                                shape = roomChipShape
                                            )
                                            .semantics(mergeDescendants = true) {
                                                contentDescription = roomA11y + floorNote
                                            }
                                            .clickable(role = Role.Button) {
                                                val navTarget = if (roomCode.contains("嵩山")) {
                                                    roomCode
                                                } else {
                                                    "${buildingName.removeSuffix("教学楼")}-$roomCode"
                                                }
                                                onNavigateToMapWithRoom(navTarget)
                                            }
                                            .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                    ) {
                                        Text(
                                            text = roomCode + floorNote,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Navigation,
                                            contentDescription = null,
                                            tint = XPeachTheme.readablePrimary,
                                            modifier = Modifier.size(SizeTokens.IconXs)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(SpacingTokens.SectionLg))
            }
        }
    }
}
