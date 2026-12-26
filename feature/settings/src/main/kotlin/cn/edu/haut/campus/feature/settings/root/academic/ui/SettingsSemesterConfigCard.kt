package cn.edu.haut.campus.feature.settings.root.academic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CalendarOverride
import cn.edu.haut.campus.core.model.CalendarOverrideType
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.feature.settings.R
import java.time.LocalDate
import java.util.UUID

/**
 * #24 教务设置项拆分：学期切换、校历调休与停课管理 + 课表导入导出入口。
 * 全部交互控件 >= 48dp 无障碍触控区，200% 字号下自动折行无溢出。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSemesterConfigCard(
    terms: List<Term>,
    currentTerm: Term?,
    rules: List<CourseScheduleRule>,
    calendarOverrides: List<CalendarOverride>,
    timetableInterchangeEnabled: Boolean,
    today: LocalDate,
    onSelectTerm: (term: Term, ruleCount: Int) -> Unit,
    onNavigateToImporter: () -> Unit,
    onDeleteOverride: (String) -> Unit,
    onSaveOverride: (CalendarOverride) -> Unit,
    modifier: Modifier = Modifier
) {
    val stackHeader = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var showAddOverrideDialog by remember { mutableStateOf(false) }

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_academic_semester_card")
            .semantics { isTraversalGroup = true }
    ) {
        val interchangeA11y = stringResource(R.string.cis_settings_academic_a11y_interchange)
        AcademicAdaptiveHeader(
            title = stringResource(R.string.cis_settings_academic_semester_title),
            subtitle = stringResource(R.string.cis_settings_academic_semester_subtitle),
            stackVertically = stackHeader,
            trailing = if (timetableInterchangeEnabled) {
                {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_settings_academic_action_interchange),
                        selected = false,
                        onClick = onNavigateToImporter,
                        modifier = Modifier
                            .heightIn(min = TouchTargetTokens.MinInteractive)
                            .testTag("settings_academic_interchange_button")
                            .semantics { contentDescription = interchangeA11y }
                    )
                }
            } else null
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Lg))
        Text(
            text = stringResource(R.string.cis_settings_academic_current_term_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_academic_term_list"),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            for (term in terms) {
                val count = rules.count { it.termId == term.id }
                val pillA11y = stringResource(R.string.cis_settings_academic_a11y_term_pill_fmt, term.displayName, count)
                XPeachFilterPill(
                    label = stringResource(R.string.cis_settings_academic_term_pill_fmt, term.displayName, count),
                    selected = term.id == currentTerm?.id,
                    onClick = { onSelectTerm(term, count) },
                    modifier = Modifier
                        .heightIn(min = TouchTargetTokens.MinInteractive)
                        .testTag("settings_academic_term_${term.id}")
                        .semantics { contentDescription = pillA11y }
                )
            }
        }

        XPeachInsetDivider(verticalPadding = SpacingTokens.Lg)

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                modifier = Modifier.padding(vertical = SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_settings_academic_overrides_title_fmt, calendarOverrides.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.semantics { heading() }
                )
                if (calendarOverrides.isNotEmpty()) {
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.USER_REPORTED,
                        compact = true,
                        customLabel = stringResource(R.string.cis_settings_academic_badge_custom_calendar)
                    )
                }
            }
            val addA11y = stringResource(R.string.cis_settings_academic_a11y_add_override)
            XPeachFilterPill(
                label = stringResource(R.string.cis_settings_academic_action_add_override),
                selected = false,
                onClick = { showAddOverrideDialog = true },
                modifier = Modifier
                    .heightIn(min = TouchTargetTokens.MinInteractive)
                    .testTag("settings_academic_add_override_button")
                    .semantics { contentDescription = addA11y }
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        if (calendarOverrides.isEmpty()) {
            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.cis_settings_academic_overrides_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val sortedOverrides = remember(calendarOverrides) { calendarOverrides.sortedBy { it.date } }
            Column(modifier = Modifier.fillMaxWidth()) {
                sortedOverrides.forEachIndexed { index, override ->
                    if (index > 0) XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
                    CalendarOverrideRow(override = override, onDelete = { onDeleteOverride(override.id) })
                }
            }
        }
    }

    if (showAddOverrideDialog) {
        AddCalendarOverrideDialog(
            today = today,
            currentTermId = currentTerm?.id ?: DEFAULT_FALLBACK_TERM_ID,
            onDismiss = { showAddOverrideDialog = false },
            onSave = { created ->
                onSaveOverride(created)
                showAddOverrideDialog = false
            }
        )
    }
}

@Composable
private fun CalendarOverrideRow(
    override: CalendarOverride,
    onDelete: () -> Unit
) {
    val deleteA11y = stringResource(R.string.cis_settings_academic_a11y_delete_override_fmt, override.title)
    val detailText = when (override.overrideType) {
        CalendarOverrideType.HOLIDAY_NO_CLASS -> stringResource(R.string.cis_settings_academic_override_holiday)
        CalendarOverrideType.MAKEUP_FOLLOW_DATE -> stringResource(
            R.string.cis_settings_academic_override_makeup_fmt,
            override.followDate?.toString() ?: stringResource(R.string.cis_settings_academic_override_makeup_fallback)
        )
        CalendarOverrideType.CUSTOM_TEACHING_WEEK -> stringResource(R.string.cis_settings_academic_override_custom_week)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .padding(vertical = SpacingTokens.Xxs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = stringResource(R.string.cis_settings_academic_override_item_title_fmt, override.date.toString(), override.title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detailText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .sizeIn(minWidth = TouchTargetTokens.MinInteractive, minHeight = TouchTargetTokens.MinInteractive)
                .testTag("settings_academic_delete_override_${override.id}")
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = deleteA11y,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SizeTokens.IconLg)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCalendarOverrideDialog(
    today: LocalDate,
    currentTermId: String,
    onDismiss: () -> Unit,
    onSave: (CalendarOverride) -> Unit
) {
    var dateIso by remember { mutableStateOf(today.toString()) }
    var titleInput by remember { mutableStateOf("") }
    var isMakeup by remember { mutableStateOf(false) }
    var followDateIso by remember { mutableStateOf(today.minusDays(2).toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val invalidInputMessage = stringResource(R.string.cis_settings_academic_override_error_invalid)
    val invalidFollowMessage = stringResource(R.string.cis_settings_academic_override_error_follow_invalid)
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("settings_academic_add_override_dialog"),
        title = {
            Text(
                text = stringResource(R.string.cis_settings_academic_override_dialog_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it; validationError = null },
                    label = { Text(stringResource(R.string.cis_settings_academic_override_field_date)) },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it; validationError = null },
                    label = { Text(stringResource(R.string.cis_settings_academic_override_field_title)) },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_settings_academic_override_type_holiday),
                        selected = !isMakeup,
                        onClick = { isMakeup = false },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                    )
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_settings_academic_override_type_makeup),
                        selected = isMakeup,
                        onClick = { isMakeup = true },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                    )
                }
                if (isMakeup) {
                    OutlinedTextField(
                        value = followDateIso,
                        onValueChange = { followDateIso = it; validationError = null },
                        label = { Text(stringResource(R.string.cis_settings_academic_override_field_follow_date)) },
                        singleLine = true,
                        shape = fieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                validationError?.let { message ->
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
                    val parsedDate = runCatching { LocalDate.parse(dateIso.trim()) }.getOrNull()
                    if (parsedDate == null || titleInput.isBlank()) {
                        validationError = invalidInputMessage
                        return@CampusPrimaryButton
                    }
                    val parsedFollow = if (isMakeup) runCatching { LocalDate.parse(followDateIso.trim()) }.getOrNull() else null
                    if (isMakeup && parsedFollow == null) {
                        validationError = invalidFollowMessage
                        return@CampusPrimaryButton
                    }
                    validationError = null
                    onSave(
                        CalendarOverride(
                            id = "cal_${UUID.randomUUID().toString().take(8)}",
                            termId = currentTermId,
                            date = parsedDate,
                            overrideType = if (isMakeup) CalendarOverrideType.MAKEUP_FOLLOW_DATE else CalendarOverrideType.HOLIDAY_NO_CLASS,
                            followDate = parsedFollow,
                            title = titleInput.trim()
                        )
                    )
                },
                modifier = Modifier.testTag("settings_academic_override_save_button")
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_settings_academic_action_cancel),
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_academic_override_cancel_button")
            )
        }
    )
}

/** 教务设置区复用的大字号自适应区块标题。 */
@Composable
internal fun AcademicAdaptiveHeader(
    title: String,
    subtitle: String,
    stackVertically: Boolean,
    trailing: (@Composable () -> Unit)? = null
) {
    if (stackVertically && trailing != null) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            XPeachSectionHeader(title = title, subtitle = subtitle)
            trailing()
        }
    } else {
        XPeachSectionHeader(
            title = title,
            subtitle = subtitle,
            trailing = trailing?.let { slot -> { slot() } }
        )
    }
}

/** 教务设置区复用的大字号自适应双按钮容器（100% 横排等宽，>=150% 竖排全宽）。 */
@Composable
internal fun AcademicAdaptiveActionPair(
    stackVertically: Boolean,
    rowTag: String,
    stackedTag: String,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit
) {
    if (stackVertically) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(stackedTag),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(rowTag),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}

private const val DEFAULT_FALLBACK_TERM_ID = "2025-2026-2"
