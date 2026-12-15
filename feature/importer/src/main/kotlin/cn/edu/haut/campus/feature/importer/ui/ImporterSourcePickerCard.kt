package cn.edu.haut.campus.feature.importer.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.feature.importer.R

private val WebViewFrameHeight = TouchTargetTokens.DialogMinWidth + SizeTokens.Size80

/**
 * 卡片标准标题行：大字号下通过 `FlowRow` 自动折行，避免标题、来源徽章与副标签互相挤压。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImporterCardHeader(
    title: String,
    provenanceKind: ProvenanceBadgeKind,
    provenanceLabel: String,
    provenanceDetail: String,
    statusDotText: String? = null,
    badgeTestTag: String? = null
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .semantics { heading() }
            )
            ProvenanceBadge(
                kind = provenanceKind,
                compact = true,
                customLabel = provenanceLabel,
                detailHint = provenanceDetail,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .then(if (badgeTestTag != null) Modifier.testTag(badgeTestTag) else Modifier)
            )
        }
        if (!statusDotText.isNullOrBlank()) {
            XPeachStatusDotText(
                text = statusDotText,
                dotColor = XPeachTheme.readablePrimary
            )
        }
    }
}

/**
 * 学年与学期选择器：采用 `FlowRow` 自然折行，全部选项满足 >= 48dp 无障碍触控热区。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImporterTermSelector(
    selectedXnm: String,
    selectedXqm: String,
    academicYears: List<String>,
    onSelectAcademicYear: (String) -> Unit,
    onSelectSemester: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            Text(
                text = stringResource(R.string.importer_label_academic_year),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (year in academicYears) {
                    val endYear = (year.toIntOrNull() ?: 2025) + 1
                    XPeachFilterPill(
                        label = "$year-$endYear",
                        selected = selectedXnm == year,
                        compact = false,
                        onClick = { onSelectAcademicYear(year) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                            .testTag("importer_year_$year")
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            Text(
                text = stringResource(R.string.importer_label_semester),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = stringResource(R.string.importer_semester_first),
                    selected = selectedXqm == AcademicTermResolver.AUTUMN_SEMESTER_CODE,
                    compact = false,
                    onClick = { onSelectSemester(AcademicTermResolver.AUTUMN_SEMESTER_CODE) },
                    modifier = Modifier
                        .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                        .testTag("importer_semester_1")
                )
                XPeachFilterPill(
                    label = stringResource(R.string.importer_semester_second),
                    selected = selectedXqm == AcademicTermResolver.SPRING_SEMESTER_CODE,
                    compact = false,
                    onClick = { onSelectSemester(AcademicTermResolver.SPRING_SEMESTER_CODE) },
                    modifier = Modifier
                        .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                        .testTag("importer_semester_2")
                )
            }
        }
    }
}

/**
 * Tab 1：校方网页登录与只读抽取卡片。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImporterWebLoginCard(
    snapshot: ImporterUiSnapshot,
    actions: ImporterUiActions,
    webViewSlot: (@Composable (Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val frameShape = RoundedCornerShape(RadiusTokens.Control)
    val webViewA11y = stringResource(R.string.importer_webview_a11y)

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("importer_web_login_card")
            .semantics { isTraversalGroup = true }
    ) {
        ImporterCardHeader(
            title = stringResource(R.string.importer_tab_web_login),
            provenanceKind = ProvenanceBadgeKind.OFFICIAL,
            provenanceLabel = stringResource(R.string.importer_provenance_official_sync),
            provenanceDetail = stringResource(R.string.importer_provenance_official_detail),
            statusDotText = stringResource(R.string.importer_scope_summary),
            badgeTestTag = "importer_web_provenance_badge"
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        ImporterTermSelector(
            selectedXnm = snapshot.selectedXnm,
            selectedXqm = snapshot.selectedXqm,
            academicYears = snapshot.academicYears,
            onSelectAcademicYear = actions.onSelectAcademicYear,
            onSelectSemester = actions.onSelectSemester
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        if (stackActions) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusPrimaryButton(
                    label = stringResource(R.string.importer_action_sync_academic),
                    onClick = actions.onSyncFromWebView,
                    enabled = !snapshot.isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("importer_btn_web_sync")
                )
                CampusTonalButton(
                    label = stringResource(R.string.importer_action_refresh_web),
                    onClick = actions.onRefreshWebView,
                    enabled = !snapshot.isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("importer_btn_web_refresh")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.importer_action_clear_session),
                    contentDescription = stringResource(R.string.importer_action_clear_session_a11y),
                    onClick = actions.onClearWebSession,
                    enabled = !snapshot.isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("importer_btn_web_clear")
                )
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusTonalButton(
                    label = stringResource(R.string.importer_action_refresh_web),
                    onClick = actions.onRefreshWebView,
                    enabled = !snapshot.isSyncing,
                    modifier = Modifier.testTag("importer_btn_web_refresh")
                )
                CampusPrimaryButton(
                    label = stringResource(R.string.importer_action_sync_academic),
                    onClick = actions.onSyncFromWebView,
                    enabled = !snapshot.isSyncing,
                    modifier = Modifier.testTag("importer_btn_web_sync")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.importer_action_clear_session),
                    contentDescription = stringResource(R.string.importer_action_clear_session_a11y),
                    onClick = actions.onClearWebSession,
                    enabled = !snapshot.isSyncing,
                    modifier = Modifier.testTag("importer_btn_web_clear")
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        val frameModifier = Modifier
            .fillMaxWidth()
            .height(WebViewFrameHeight)
            .clip(frameShape)
            .border(BorderTokens.Strong, MaterialTheme.colorScheme.outlineVariant, frameShape)
            .semantics { contentDescription = webViewA11y }

        if (webViewSlot != null) {
            webViewSlot(frameModifier)
        } else {
            XPeachWell(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SizeTokens.Size96)
                    .border(BorderTokens.Strong, MaterialTheme.colorScheme.outlineVariant, frameShape)
                    .testTag("importer_webview_preview_placeholder")
            ) {
                Text(
                    text = stringResource(R.string.importer_webview_placeholder_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                Text(
                    text = stringResource(R.string.importer_webview_placeholder_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Tab 2：课表文件导入/导出与文本粘贴解析卡片。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImporterFileAndTextCard(
    snapshot: ImporterUiSnapshot,
    actions: ImporterUiActions,
    modifier: Modifier = Modifier
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val controlShape = RoundedCornerShape(RadiusTokens.Control)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        if (snapshot.timetableInterchangeEnabled) {
            XPeachCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("importer_file_interchange_card")
                    .semantics { isTraversalGroup = true }
            ) {
                ImporterCardHeader(
                    title = stringResource(R.string.importer_card_timetable_file),
                    provenanceKind = ProvenanceBadgeKind.USER_REPORTED,
                    provenanceLabel = stringResource(R.string.importer_provenance_user_import),
                    provenanceDetail = stringResource(R.string.importer_provenance_user_detail),
                    statusDotText = stringResource(R.string.importer_card_timetable_file_formats),
                    badgeTestTag = "importer_file_provenance_badge"
                )

                Spacer(modifier = Modifier.height(SpacingTokens.Sm))

                Text(
                    text = stringResource(R.string.importer_card_timetable_file_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(SpacingTokens.Regular))

                if (stackActions) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        CampusPrimaryButton(
                            label = stringResource(R.string.importer_action_pick_file),
                            onClick = actions.onPickTimetableFile,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("importer_btn_pick_file")
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.importer_action_export_md),
                            onClick = actions.onExportMarkdown,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("importer_btn_export_md")
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.importer_action_export_json),
                            onClick = actions.onExportJson,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("importer_btn_export_json")
                        )
                    }
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        CampusPrimaryButton(
                            label = stringResource(R.string.importer_action_pick_file),
                            onClick = actions.onPickTimetableFile,
                            modifier = Modifier.testTag("importer_btn_pick_file")
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.importer_action_export_md),
                            onClick = actions.onExportMarkdown,
                            modifier = Modifier.testTag("importer_btn_export_md")
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.importer_action_export_json),
                            onClick = actions.onExportJson,
                            modifier = Modifier.testTag("importer_btn_export_json")
                        )
                    }
                }
            }
        }

        XPeachCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("importer_paste_text_card")
                .semantics { isTraversalGroup = true }
        ) {
            ImporterCardHeader(
                title = stringResource(R.string.importer_card_paste_text),
                provenanceKind = ProvenanceBadgeKind.USER_REPORTED,
                provenanceLabel = stringResource(R.string.importer_provenance_user_import),
                provenanceDetail = stringResource(R.string.importer_provenance_user_detail),
                badgeTestTag = "importer_paste_provenance_badge"
            )

            Spacer(modifier = Modifier.height(SpacingTokens.Sm))

            Text(
                text = stringResource(R.string.importer_card_paste_text_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(SpacingTokens.Lg))

            OutlinedTextField(
                value = snapshot.csvInputText,
                onValueChange = actions.onCsvInputChange,
                label = { Text(text = stringResource(R.string.importer_field_paste_label)) },
                minLines = 5,
                shape = controlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("importer_input_csv_text")
            )

            Spacer(modifier = Modifier.height(SpacingTokens.Md))

            CampusPrimaryButton(
                label = stringResource(R.string.importer_action_parse_text),
                onClick = actions.onParseText,
                modifier = if (stackActions) {
                    Modifier
                        .fillMaxWidth()
                        .testTag("importer_btn_parse_text")
                } else {
                    Modifier.testTag("importer_btn_parse_text")
                }
            )
        }
    }
}
