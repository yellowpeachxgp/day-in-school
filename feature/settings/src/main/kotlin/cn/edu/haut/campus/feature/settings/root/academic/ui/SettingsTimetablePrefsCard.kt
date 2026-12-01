package cn.edu.haut.campus.feature.settings.root.academic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachSwitch
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import java.time.LocalTime

/**
 * #24 教务设置项拆分：桌面小组件预览中心与作息时间表配置卡片。
 * 200% 字号下自动降级为单列全宽卡片与纵向按钮排布，零硬编码尺寸。
 */
@Composable
internal fun SettingsTimetablePrefsCard(
    prefs: AppPreferencesState,
    periodTimes: List<PeriodTime>,
    onRequestPinWidget: (label: String, providerClass: String) -> Unit,
    onRefreshAllWidgets: () -> Unit,
    onToggleWidgetCompact: (Boolean) -> Unit,
    onToggleWidgetPrivacy: (Boolean) -> Unit,
    onUpdatePeriodTime: (updated: PeriodTime, onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val stackLayout = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var expandPeriodTable by remember { mutableStateOf(false) }
    var editingPeriod by remember { mutableStateOf<PeriodTime?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        SettingsWidgetGalleryCard(
            prefs = prefs,
            stackLayout = stackLayout,
            onRequestPinWidget = onRequestPinWidget,
            onRefreshAllWidgets = onRefreshAllWidgets,
            onToggleWidgetCompact = onToggleWidgetCompact,
            onToggleWidgetPrivacy = onToggleWidgetPrivacy
        )
        SettingsPeriodTableCard(
            periodTimes = periodTimes,
            expanded = expandPeriodTable,
            stackHeader = stackLayout,
            onToggleExpand = { expandPeriodTable = !expandPeriodTable },
            onEditPeriod = { editingPeriod = it }
        )
    }

    editingPeriod?.let { targetPeriod ->
        EditSinglePeriodDialog(
            period = targetPeriod,
            onDismiss = { editingPeriod = null },
            onSave = { updated, onError -> onUpdatePeriodTime(updated, { editingPeriod = null }, onError) }
        )
    }
}

@Composable
private fun SettingsWidgetGalleryCard(
    prefs: AppPreferencesState,
    stackLayout: Boolean,
    onRequestPinWidget: (label: String, providerClass: String) -> Unit,
    onRefreshAllWidgets: () -> Unit,
    onToggleWidgetCompact: (Boolean) -> Unit,
    onToggleWidgetPrivacy: (Boolean) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth().testTag("settings_academic_widget_card")) {
        AcademicAdaptiveHeader(
            title = stringResource(R.string.cis_settings_academic_widget_title),
            subtitle = stringResource(R.string.cis_settings_academic_widget_subtitle),
            stackVertically = stackLayout,
            trailing = {
                CampusTextButton(
                    label = stringResource(R.string.cis_settings_academic_widget_refresh_all),
                    onClick = onRefreshAllWidgets,
                    modifier = Modifier.testTag("settings_academic_widget_refresh_button")
                )
            }
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        val nextLabel = stringResource(R.string.cis_settings_academic_widget_next_label)
        val todayLabel = stringResource(R.string.cis_settings_academic_widget_today_label)
        val parcelLabel = stringResource(R.string.cis_settings_academic_widget_parcel_label)
        val tiles: @Composable () -> Unit = {
            WidgetNextClassPreviewTile(stackLayout) { onRequestPinWidget(nextLabel, WidgetRefreshCoordinator.PROVIDER_NEXT_CLASS_2X2) }
            WidgetTodayDualPreviewTile(stackLayout) { onRequestPinWidget(todayLabel, WidgetRefreshCoordinator.PROVIDER_TODAY_4X2) }
            WidgetParcelPreviewTile(stackLayout) { onRequestPinWidget(parcelLabel, WidgetRefreshCoordinator.PROVIDER_PARCEL_4X2) }
        }
        if (stackLayout) {
            Column(
                modifier = Modifier.fillMaxWidth().testTag("settings_academic_widget_gallery_stacked"),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) { tiles() }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("settings_academic_widget_gallery_row"),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) { tiles() }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))
        val timelineLabel = stringResource(R.string.cis_settings_academic_widget_timeline_label)
        val weekLabel = stringResource(R.string.cis_settings_academic_widget_week_label)
        AcademicAdaptiveActionPair(
            stackVertically = stackLayout,
            rowTag = "settings_academic_widget_actions_row",
            stackedTag = "settings_academic_widget_actions_stacked",
            first = { mod ->
                CampusTonalButton(
                    label = stringResource(R.string.cis_settings_academic_widget_add_timeline),
                    onClick = { onRequestPinWidget(timelineLabel, WidgetRefreshCoordinator.PROVIDER_TIMELINE_4X4) },
                    modifier = mod.testTag("settings_academic_add_timeline_widget")
                )
            },
            second = { mod ->
                CampusTonalButton(
                    label = stringResource(R.string.cis_settings_academic_widget_add_week),
                    onClick = { onRequestPinWidget(weekLabel, WidgetRefreshCoordinator.PROVIDER_WEEK_4X4) },
                    modifier = mod.testTag("settings_academic_add_week_widget")
                )
            }
        )

        XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
        AcademicSettingSwitchRow(
            title = stringResource(R.string.cis_settings_academic_widget_compact_title),
            checked = prefs.widgetDefaultCompact,
            onCheckedChange = onToggleWidgetCompact,
            testTag = "settings_academic_switch_widget_compact"
        )
        AcademicSettingSwitchRow(
            title = stringResource(R.string.cis_settings_academic_widget_privacy_title),
            checked = prefs.widgetDefaultPrivacyMode,
            onCheckedChange = onToggleWidgetPrivacy,
            testTag = "settings_academic_switch_widget_privacy"
        )
    }
}

@Composable
private fun WidgetPreviewTileFrame(
    label: String,
    fullWidth: Boolean,
    fixedWidth: Dp,
    testTag: String,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val tileA11y = stringResource(R.string.cis_settings_academic_a11y_pin_widget_fmt, label)
    XPeachWell(
        modifier = (if (fullWidth) Modifier.fillMaxWidth() else Modifier.width(fixedWidth))
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = tileA11y }
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = AlphaTokens.ContainerSoft),
        contentPadding = PaddingValues(SpacingTokens.Regular)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm), content = content)
    }
}

@Composable
private fun WidgetHighlightBlock(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(RadiusTokens.Md))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = AlphaTokens.ContainerSoft))
            .padding(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs),
        content = content
    )
}

@Composable
private fun WidgetNextClassPreviewTile(fullWidth: Boolean, onClick: () -> Unit) {
    WidgetPreviewTileFrame(
        label = stringResource(R.string.cis_settings_academic_widget_next_label),
        fullWidth = fullWidth,
        fixedWidth = SizeTokens.Size96 + SizeTokens.Size72,
        testTag = "settings_academic_widget_tile_next",
        onClick = onClick
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            XPeachStatusBadge(
                text = stringResource(R.string.cis_settings_academic_widget_next_badge),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = XPeachTheme.readablePrimary
            )
            Text(stringResource(R.string.cis_settings_academic_widget_next_size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        WidgetHighlightBlock(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.cis_settings_academic_widget_next_course), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.cis_settings_academic_widget_next_time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cis_settings_academic_widget_next_room), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = XPeachTheme.readablePrimary)
            Text(stringResource(R.string.cis_settings_academic_widget_add_arrow), style = MaterialTheme.typography.labelSmall, color = XPeachTheme.readablePrimary)
        }
    }
}

@Composable
private fun WidgetTodayDualPreviewTile(fullWidth: Boolean, onClick: () -> Unit) {
    WidgetPreviewTileFrame(
        label = stringResource(R.string.cis_settings_academic_widget_today_label),
        fullWidth = fullWidth,
        fixedWidth = SizeTokens.Size96 + SizeTokens.Size96 + SizeTokens.Size24,
        testTag = "settings_academic_widget_tile_today",
        onClick = onClick
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cis_settings_academic_widget_today_title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.cis_settings_academic_widget_today_size_add), style = MaterialTheme.typography.labelSmall, color = XPeachTheme.readablePrimary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            WidgetHighlightBlock(Modifier.weight(1.1f)) {
                Text(stringResource(R.string.cis_settings_academic_widget_today_course_primary), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(R.string.cis_settings_academic_widget_today_room_primary), style = MaterialTheme.typography.labelSmall, color = XPeachTheme.readablePrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                for (resId in listOf(R.string.cis_settings_academic_widget_today_course_sub1, R.string.cis_settings_academic_widget_today_course_sub2)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(RadiusTokens.Sm))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = SpacingTokens.Sm, vertical = SpacingTokens.Xs)
                    ) { Text(stringResource(resId), style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

@Composable
private fun WidgetParcelPreviewTile(fullWidth: Boolean, onClick: () -> Unit) {
    WidgetPreviewTileFrame(
        label = stringResource(R.string.cis_settings_academic_widget_parcel_label),
        fullWidth = fullWidth,
        fixedWidth = SizeTokens.Size96 + SizeTokens.Size96 + SizeTokens.Size12,
        testTag = "settings_academic_widget_tile_parcel",
        onClick = onClick
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cis_settings_academic_widget_parcel_title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.cis_settings_academic_widget_today_size_add), style = MaterialTheme.typography.labelSmall, color = XPeachTheme.readablePrimary)
        }
        WidgetHighlightBlock(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.cis_settings_academic_widget_parcel_code), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = XPeachTheme.readablePrimary)
            Text(stringResource(R.string.cis_settings_academic_widget_parcel_station), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SettingsPeriodTableCard(
    periodTimes: List<PeriodTime>,
    expanded: Boolean,
    stackHeader: Boolean,
    onToggleExpand: () -> Unit,
    onEditPeriod: (PeriodTime) -> Unit
) {
    val ordered = remember(periodTimes) { periodTimes.sortedBy { it.periodNo } }
    val subtitle = if (ordered.isNotEmpty()) {
        stringResource(
            R.string.cis_settings_academic_period_subtitle_fmt,
            ordered.first().startLocalTime.toString().take(5),
            ordered.last().endLocalTime.toString().take(5),
            ordered.size
        )
    } else stringResource(R.string.cis_settings_academic_period_subtitle_empty)

    XPeachCard(modifier = Modifier.fillMaxWidth().testTag("settings_academic_period_card")) {
        AcademicAdaptiveHeader(
            title = stringResource(R.string.cis_settings_academic_period_title),
            subtitle = subtitle,
            stackVertically = stackHeader,
            trailing = {
                XPeachFilterPill(
                    label = stringResource(if (expanded) R.string.cis_settings_academic_action_collapse else R.string.cis_settings_academic_action_expand),
                    selected = expanded,
                    onClick = onToggleExpand,
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("settings_academic_period_toggle")
                )
            }
        )

        ReducedAnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth().padding(top = SpacingTokens.Md), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                for (period in ordered) {
                    val startText = period.startLocalTime.toString().take(5)
                    val endText = period.endLocalTime.toString().take(5)
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTargetTokens.MinInteractive),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cis_settings_academic_period_row_fmt, period.periodNo, period.sectionLabel),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f).padding(end = SpacingTokens.Md)
                        )
                        CampusTextButton(
                            label = stringResource(R.string.cis_settings_academic_period_range_fmt, startText, endText),
                            onClick = { onEditPeriod(period) },
                            contentDescription = stringResource(R.string.cis_settings_academic_a11y_edit_period_fmt, period.periodNo, startText, endText),
                            modifier = Modifier.testTag("settings_academic_period_edit_${period.periodNo}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditSinglePeriodDialog(
    period: PeriodTime,
    onDismiss: () -> Unit,
    onSave: (updated: PeriodTime, onError: (String) -> Unit) -> Unit
) {
    var startIso by remember(period) { mutableStateOf(period.startLocalTime.toString().take(5)) }
    var endIso by remember(period) { mutableStateOf(period.endLocalTime.toString().take(5)) }
    var periodEditError by remember(period) { mutableStateOf<String?>(null) }
    val invalidTimeMsg = stringResource(R.string.cis_settings_academic_period_error_invalid)
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("settings_academic_edit_period_dialog"),
        title = {
            Text(
                text = stringResource(R.string.cis_settings_academic_period_dialog_title_fmt, period.periodNo),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                OutlinedTextField(
                    value = startIso,
                    onValueChange = { startIso = it; periodEditError = null },
                    label = { Text(stringResource(R.string.cis_settings_academic_period_field_start)) },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = endIso,
                    onValueChange = { endIso = it; periodEditError = null },
                    label = { Text(stringResource(R.string.cis_settings_academic_period_field_end)) },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                periodEditError?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_settings_academic_action_save),
                onClick = {
                    val parsedStart = runCatching { LocalTime.parse(startIso.trim()) }.getOrNull()
                    val parsedEnd = runCatching { LocalTime.parse(endIso.trim()) }.getOrNull()
                    if (parsedStart == null || parsedEnd == null || !parsedStart.isBefore(parsedEnd)) {
                        periodEditError = invalidTimeMsg
                        return@CampusPrimaryButton
                    }
                    periodEditError = null
                    onSave(period.copy(startLocalTime = parsedStart, endLocalTime = parsedEnd)) { periodEditError = it }
                },
                modifier = Modifier.testTag("settings_academic_edit_period_save")
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_settings_academic_action_cancel),
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_academic_edit_period_cancel")
            )
        }
    )
}

/** 教务设置项复用开关行：保证 >= 48dp 无障碍触控区与中文状态语义。 */
@Composable
internal fun AcademicSettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    subtitle: String? = null
) {
    val stateLabel = stringResource(
        if (checked) R.string.cis_settings_academic_a11y_switch_on else R.string.cis_settings_academic_a11y_switch_off
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .padding(vertical = SpacingTokens.Xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = SpacingTokens.Md), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            if (!subtitle.isNullOrBlank()) {
                Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(
            modifier = Modifier
                .sizeIn(minWidth = TouchTargetTokens.MinInteractive, minHeight = TouchTargetTokens.MinInteractive)
                .testTag(testTag)
                .semantics { contentDescription = title; stateDescription = stateLabel },
            contentAlignment = Alignment.CenterEnd
        ) {
            XPeachSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
