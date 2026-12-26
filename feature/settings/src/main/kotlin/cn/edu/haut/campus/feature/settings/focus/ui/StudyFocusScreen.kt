/*
 * Adapted in part from HAUTPocket (https://github.com/rainthink-vanilla/HAUTPocket)
 * Commit: aa83d6f7200ebde4a816e91191f19d9990563362
 * Copyright (c) 2026 HAUTPocket contributors
 * Licensed under the MIT License (see licenses/HAUTPocket-MIT.txt).
 */
package cn.edu.haut.campus.feature.settings.focus.ui

import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.MotionSlot
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.FocusSessionEngine
import cn.edu.haut.campus.core.domain.ScheduleEngine
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.ReminderAccuracyMode
import cn.edu.haut.campus.core.model.todayFocusMinutes
import cn.edu.haut.campus.core.model.totalFocusMinutes
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.focus.state.StudyFocusUiAction
import cn.edu.haut.campus.feature.settings.focus.state.StudyFocusUiState
import cn.edu.haut.campus.feature.settings.root.data.ui.isSecondaryLargeFontScale
import cn.edu.haut.campus.feature.settings.root.data.ui.toSecondaryCampusViewState
import java.time.Instant
import java.time.format.DateTimeFormatter

private val FOCUS_DATE_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudyFocusScreenContent(
    state: StudyFocusUiState,
    onBack: () -> Unit,
    onAction: (StudyFocusUiAction) -> Unit = {}
) {
    val largeFont = isSecondaryLargeFontScale()
    val prefs = state.prefs
    val activeSession = state.activeSession
    val completedSessions = state.completedSessions
    val currentTerm = state.currentTerm
    val courses = state.courses
    val rules = state.rules
    val periodTimes = state.periodTimes
    val calendarOverrides = state.calendarOverrides
    val occurrenceOverrides = state.occurrenceOverrides
    val buildings = state.buildings
    val nowMs = state.nowMs
    val customMinutesInput = state.customMinutesInput
    val statusBanner = state.statusBanner
    val diagnosticSummary = state.diagnosticSummary

    val plannedMinutes = customMinutesInput.trim().toIntOrNull()?.coerceIn(1, 180)
        ?: prefs.selectedFocusMinutes

    val preClassAdvisory = remember(
        currentTerm,
        courses,
        rules,
        periodTimes,
        calendarOverrides,
        occurrenceOverrides,
        buildings,
        plannedMinutes,
        nowMs / 30_000L
    ) {
        val term = currentTerm ?: return@remember null
        val today = Instant.ofEpochMilli(nowMs).atZone(HAUT_ZONE_ID).toLocalDate()
        val todayOccurrences = ScheduleEngine.resolveOccurrencesForDate(
            date = today,
            term = term,
            courses = courses,
            rules = rules,
            periodTimes = periodTimes,
            calendarOverrides = calendarOverrides,
            occurrenceOverrides = occurrenceOverrides,
            buildings = buildings
        )
        FocusSessionEngine.evaluatePreClassAdvisory(
            occurrences = todayOccurrences,
            now = Instant.ofEpochMilli(nowMs),
            plannedFocusMinutes = plannedMinutes
        )
    }

    val todayDate = Instant.ofEpochMilli(nowMs).atZone(HAUT_ZONE_ID).toLocalDate()
    val todayCompletedMinutes = remember(completedSessions, todayDate) {
        completedSessions.todayFocusMinutes(todayDate)
    }
    val totalCompletedMinutes = remember(completedSessions) {
        completedSessions.totalFocusMinutes()
    }

    val viewState = state.matrix.toSecondaryCampusViewState(
        loadingTitle = stringResource(R.string.settings_sec_focus_loading_title),
        loadingDescription = stringResource(R.string.settings_sec_focus_loading_desc),
        offlineHasCachedContent = true
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
    ) {
        XPeachTopBar(
            title = stringResource(R.string.settings_sec_focus_title),
            subtitle = stringResource(R.string.settings_sec_focus_subtitle),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.settings_sec_nav_back),
                    onClick = onBack,
                    modifier = Modifier.sizeIn(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            CampusStateContainer(
                state = viewState,
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = true
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                ) {
                    if (statusBanner != null) {
                        XPeachCard(containerColor = XPeachTheme.secondaryAccentCardColor) {
                            Text(
                                text = statusBanner,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // 1. 课前 20 分钟非强制提示卡
                    if (preClassAdvisory != null) {
                        XPeachCard(containerColor = XPeachTheme.tertiaryAccentCardColor) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_sec_focus_preclass_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .align(Alignment.CenterVertically)
                                        .semantics { heading() }
                                )
                                val recMin = preClassAdvisory.recommendedMaxFocusMinutes
                                if (recMin != null) {
                                    TextButton(
                                        onClick = {
                                            onAction(StudyFocusUiAction.SetSelectedFocusMinutes(recMin))
                                        },
                                        modifier = Modifier.defaultMinSize(
                                            minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                            minHeight = TouchTargetTokens.MinTouchTarget
                                        )
                                    ) {
                                        Text(stringResource(R.string.settings_sec_focus_set_minutes, recMin))
                                    }
                                }
                            }
                            Text(
                                text = preClassAdvisory.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 2. 专注计时主卡片
                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                        val running = activeSession
                        if (running != null) {
                            val remSeconds = (running.remainingMillis(nowMs) / 1_000L).coerceAtLeast(0L)
                            val mm = remSeconds / 60L
                            val ss = remSeconds % 60L

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.settings_sec_focus_running_title,
                                        running.durationMinutes
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() }
                                )
                                XPeachStatusDotText(
                                    text = if (running.scheduleMode == ReminderAccuracyMode.EXACT) {
                                        stringResource(R.string.settings_sec_focus_alarm_exact)
                                    } else {
                                        stringResource(R.string.settings_sec_focus_alarm_saver)
                                    },
                                    dotColor = XPeachTheme.readablePrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(SpacingTokens.CardInnerHorizontal))

                            Text(
                                text = "%02d:%02d".format(mm, ss),
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                ),
                                color = XPeachTheme.readablePrimary,
                                modifier = Modifier.align(Alignment.CenterHorizontally).xiaxiaChange(MotionSlot.CLOCK, remSeconds)
                            )

                            Spacer(modifier = Modifier.height(SpacingTokens.CardInnerHorizontal))

                            OutlinedButton(
                                onClick = {
                                    onAction(StudyFocusUiAction.StopActiveFocusSession)
                                },
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                            ) {
                                Text(stringResource(R.string.settings_sec_focus_stop_btn))
                            }
                        } else {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_sec_focus_set_duration_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() }
                                )
                                XPeachStatusDotText(
                                    text = stringResource(
                                        R.string.settings_sec_focus_today_minutes,
                                        todayCompletedMinutes
                                    ),
                                    dotColor = XPeachTheme.readablePrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                for (preset in listOf(15, 25, 45)) {
                                    XPeachFilterPill(
                                        label = stringResource(R.string.settings_sec_focus_preset_minutes, preset),
                                        selected = plannedMinutes == preset,
                                        onClick = {
                                            onAction(StudyFocusUiAction.SetSelectedFocusMinutes(preset))
                                        },
                                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

                            if (LocalXiaxia.current.effect(MotionSlot.COUNT) != null) {
                                val draft = customMinutesInput.trim().toIntOrNull()
                                if (draft != null && draft in 1..180) {
                                    XiaxiaStepper(draft, 1..180, "分钟") { next ->
                                        onAction(StudyFocusUiAction.UpdateCustomMinutesInput(next.toString()))
                                    }
                                    Spacer(Modifier.height(SpacingTokens.Md))
                                }
                            }
                            val minutesField: @Composable (Modifier) -> Unit = { mod ->
                                OutlinedTextField(
                                    value = customMinutesInput,
                                    onValueChange = { onAction(StudyFocusUiAction.UpdateCustomMinutesInput(it)) },
                                    label = { Text(stringResource(R.string.settings_sec_focus_custom_label)) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(RadiusTokens.Control),
                                    modifier = mod
                                )
                            }
                            val startButton: @Composable (Modifier) -> Unit = { mod ->
                                Button(
                                    onClick = {
                                        val mins = customMinutesInput.trim().toIntOrNull()
                                        if (mins == null || mins !in 1..180) {
                                            onAction(StudyFocusUiAction.ShowInvalidMinutesError)
                                            return@Button
                                        }
                                        onAction(StudyFocusUiAction.StartFocusSession(mins))
                                    },
                                    shape = RoundedCornerShape(RadiusTokens.Control),
                                    modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                ) {
                                    Text(stringResource(R.string.settings_sec_focus_start_btn))
                                }
                            }

                            if (largeFont) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                                ) {
                                    minutesField(Modifier.fillMaxWidth())
                                    startButton(Modifier.fillMaxWidth())
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    minutesField(Modifier.weight(1f))
                                    startButton(Modifier)
                                }
                            }
                        }
                    }

                    // 3. 10 秒后台送达诊断卡
                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_sec_focus_diag_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .semantics { heading() }
                            )
                            FilledTonalButton(
                                onClick = {
                                    onAction(StudyFocusUiAction.TriggerTenSecondTestAlarm)
                                },
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                            ) {
                                Text(stringResource(R.string.settings_sec_focus_diag_btn))
                            }
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                        Text(
                            text = diagnosticSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 4. 专注统计与最近完成记录
                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.settings_sec_focus_history_title,
                                    totalCompletedMinutes,
                                    completedSessions.size
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .semantics { heading() }
                            )
                            if (completedSessions.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        onAction(StudyFocusUiAction.ClearAllFocusData)
                                    },
                                    modifier = Modifier.defaultMinSize(
                                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                        minHeight = TouchTargetTokens.MinTouchTarget
                                    )
                                ) {
                                    Text(stringResource(R.string.settings_sec_action_clear))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

                        if (completedSessions.isEmpty()) {
                            Text(
                                text = stringResource(R.string.settings_sec_focus_history_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                completedSessions.take(10).forEachIndexed { idx, item ->
                                    val endMs = item.completedAtEpochMs ?: item.expectedEndAtEpochMs
                                    val timeText = Instant.ofEpochMilli(endMs)
                                        .atZone(HAUT_ZONE_ID)
                                        .format(FOCUS_DATE_TIME_FMT)
                                    if (idx > 0) {
                                        XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
                                    }
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.settings_sec_focus_history_item,
                                                item.durationMinutes
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = timeText,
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
            Spacer(modifier = Modifier.height(SpacingTokens.Xl))
        }
    }
}
