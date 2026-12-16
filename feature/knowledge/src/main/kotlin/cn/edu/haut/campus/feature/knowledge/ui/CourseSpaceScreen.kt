package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachSearchField
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.knowledge.R
import cn.edu.haut.campus.feature.knowledge.state.CourseDeadlineUi
import cn.edu.haut.campus.feature.knowledge.state.CourseReviewTaskUi
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceStatus
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceUiAction
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceUiState

@Composable
internal fun CourseSpaceUiState.toCampusViewState(
    onAction: (CourseSpaceUiAction) -> Unit
): CampusViewState = when (status) {
    CourseSpaceStatus.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.cis_knowledge_space_loading_title),
        description = stringResource(R.string.cis_knowledge_space_loading_desc)
    )
    CourseSpaceStatus.EMPTY -> CampusViewState.Empty(
        title = stringResource(R.string.cis_knowledge_space_empty_title),
        description = stringResource(R.string.cis_knowledge_space_empty_desc)
    )
    CourseSpaceStatus.CONTENT -> CampusViewState.Content
    CourseSpaceStatus.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.cis_knowledge_space_partial_title),
        description = stringResource(R.string.cis_knowledge_space_partial_desc),
        provenanceKind = ProvenanceBadgeKind.UNVERIFIED
    )
    CourseSpaceStatus.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.cis_knowledge_space_stale_title),
        description = stringResource(R.string.cis_knowledge_space_stale_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_knowledge_space_action_retry),
            onClick = { onAction(CourseSpaceUiAction.RetryClicked) }
        )
    )
    CourseSpaceStatus.ERROR_RETRYABLE -> CampusViewState.Error(
        title = stringResource(R.string.cis_knowledge_space_error_retryable_title),
        description = errorMessage ?: stringResource(R.string.cis_knowledge_space_error_retryable_desc),
        retryable = true,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_knowledge_space_action_retry),
            onClick = { onAction(CourseSpaceUiAction.RetryClicked) }
        )
    )
    CourseSpaceStatus.ERROR_TERMINAL -> CampusViewState.Error(
        title = stringResource(R.string.cis_knowledge_space_error_terminal_title),
        description = errorMessage ?: stringResource(R.string.cis_knowledge_space_error_terminal_desc),
        retryable = false
    )
    CourseSpaceStatus.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.cis_knowledge_space_permission_title),
        description = stringResource(R.string.cis_knowledge_space_permission_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_knowledge_space_permission_action),
            onClick = { onAction(CourseSpaceUiAction.PermissionRequested) }
        )
    )
    CourseSpaceStatus.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.cis_knowledge_space_login_title),
        description = stringResource(R.string.cis_knowledge_space_login_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_knowledge_space_login_action),
            onClick = { onAction(CourseSpaceUiAction.LoginRequested) }
        )
    )
    CourseSpaceStatus.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.cis_knowledge_space_offline_title),
        description = stringResource(R.string.cis_knowledge_space_offline_desc),
        hasCachedContent = true
    )
    CourseSpaceStatus.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.cis_knowledge_space_unsupported_title),
        description = stringResource(R.string.cis_knowledge_space_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED
    )
}

/** 课程空间页面：统一设计系统、11 态矩阵、复习计划与本机资料溯源展示。 */
@Composable
fun CourseSpaceScreen(
    state: CourseSpaceUiState,
    onAction: (CourseSpaceUiAction) -> Unit,
    onBack: (() -> Unit)? = null,
    controls: (@Composable () -> Unit)? = null
) {
    val resolvedViewState = state.toCampusViewState(onAction)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .navigationBarsPadding()
            .imePadding()
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_knowledge_space_title),
            subtitle = "${state.courseName} · ${state.termLabel}",
            badgeText = stringResource(R.string.cis_knowledge_space_badge),
            navigationIcon = {
                if (onBack != null) CampusTextButton(
                    label = "返回", onClick = onBack, modifier = Modifier.testTag("course_space_back")
                )
            },
            actions = {
                CampusTextButton(
                    label = stringResource(R.string.cis_knowledge_space_action_export),
                    enabled = state.exportEnabled && state.status != CourseSpaceStatus.LOADING,
                    onClick = { onAction(CourseSpaceUiAction.ExportClicked) },
                    modifier = Modifier.testTag("course_space_export_button")
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            controls?.invoke()
            state.notice?.let { notice ->
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = AlphaTokens.DefaultCardBorder)
                ) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            CampusStateContainer(
                state = resolvedViewState,
                modifier = Modifier.fillMaxWidth(),
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = true
            ) {
                CourseContent(state = state, onAction = onAction)
            }

            StorageTruthBlock()
        }
    }
}

@Composable
private fun CourseContent(
    state: CourseSpaceUiState,
    onAction: (CourseSpaceUiAction) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        XPeachSearchField(
            value = state.query,
            onValueChange = { onAction(CourseSpaceUiAction.QueryChanged(it)) },
            placeholder = stringResource(R.string.cis_knowledge_space_search_placeholder),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            XPeachFilterPill(
                label = stringResource(R.string.cis_knowledge_space_week_all),
                selected = state.selectedWeek == null,
                onClick = { onAction(CourseSpaceUiAction.WeekSelected(null)) },
                modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
            )
            state.availableWeeks.forEach { week ->
                XPeachFilterPill(
                    label = stringResource(R.string.cis_knowledge_space_week_format, week),
                    selected = state.selectedWeek == week,
                    onClick = { onAction(CourseSpaceUiAction.WeekSelected(week)) },
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                )
            }
        }

        if (state.deadlines.isNotEmpty()) {
            DeadlineCard(deadlines = state.deadlines)
        }
        if (state.reviewTasks.isNotEmpty()) {
            ReviewTaskCard(tasks = state.reviewTasks, onAction = onAction)
        }
        if (state.query.isNotBlank()) {
            SearchResultsBlock(state = state, onAction = onAction)
        } else {
            MaterialListBlock(state = state, onAction = onAction)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeadlineCard(deadlines: List<CourseDeadlineUi>) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_knowledge_space_deadlines_title),
                subtitle = stringResource(R.string.cis_knowledge_space_deadlines_subtitle)
            )
            deadlines.forEach { deadline ->
                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = deadline.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            if (deadline.inTimeline) {
                                XPeachStatusBadge(
                                    text = stringResource(R.string.cis_knowledge_space_in_timeline),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = XPeachTheme.readablePrimary
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(TouchTargetTokens.IconXs)
                            )
                            Text(
                                text = deadline.dueLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun ReviewTaskCard(tasks: List<CourseReviewTaskUi>, onAction: (CourseSpaceUiAction) -> Unit) {
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("course_space_review_plan_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(TouchTargetTokens.IconRegular)
                    )
                    Text(
                        text = stringResource(R.string.cis_knowledge_space_review_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.USER_REPORTED,
                    compact = true
                )
            }
            Text(
                text = stringResource(R.string.cis_knowledge_space_review_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            tasks.forEach { task ->
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = XPeachTheme.elevatedWellColor
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            XPeachStatusBadge(
                                text = task.stateLabel,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(TouchTargetTokens.IconXs)
                                )
                                Text(
                                    text = task.dueLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(TouchTargetTokens.IconXs)
                                )
                                Text(
                                    text = task.estimatedLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        task.detail?.let { Text(it) }
                        task.materialId?.let { id ->
                            CampusTextButton(label = "回看资料", onClick = { onAction(CourseSpaceUiAction.MaterialOpened(id, task.pageIndex, task.lineIndex)) })
                        }
                        task.blocks.forEach { block ->
                            Text(block.label, style = MaterialTheme.typography.bodySmall)
                            if (task.pending && block.canComplete) {
                                CampusTextButton(label = "记录本次复习", onClick = {
                                    onAction(CourseSpaceUiAction.Complete(task.id, block.id))
                                })
                            }
                        }
                        if (task.pending) {
                            Text("掌握度 ${task.mastery}%")
                            FlowRow {
                                CampusTextButton(label = "重新安排", onClick = { onAction(CourseSpaceUiAction.Reschedule(task.id)) })
                                CampusTextButton(label = "完成整项", onClick = { onAction(CourseSpaceUiAction.Complete(task.id, null)) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialListBlock(
    state: CourseSpaceUiState,
    onAction: (CourseSpaceUiAction) -> Unit
) {
    XPeachSectionHeader(
        title = stringResource(R.string.cis_knowledge_space_materials_title),
        subtitle = stringResource(R.string.cis_knowledge_space_materials_subtitle)
    )
    if (state.materials.isEmpty()) {
        CampusStateView(
            state = CampusViewState.Empty(
                title = stringResource(R.string.cis_knowledge_space_materials_empty_title),
                description = stringResource(R.string.cis_knowledge_space_materials_empty_desc)
            ),
            compact = true,
            modifier = Modifier.fillMaxWidth()
        )
        return
    }
    state.materials.forEach { material ->
        XPeachCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = { onAction(CourseSpaceUiAction.MaterialOpened(material.id)) }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = material.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    XPeachStatusBadge(
                        text = material.kindLabel,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary
                    )
                }
                Text(
                    text = "第 ${material.teachingWeek} 周 · ${material.fileLabel} · ${material.updatedLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ProvenanceBadge(
                    kind = if (material.extractionNeedsConfirmation) {
                        ProvenanceBadgeKind.UNVERIFIED
                    } else {
                        ProvenanceBadgeKind.USER_REPORTED
                    },
                    compact = true,
                    customLabel = material.extractionLabel
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchResultsBlock(
    state: CourseSpaceUiState,
    onAction: (CourseSpaceUiAction) -> Unit
) {
    XPeachSectionHeader(title = stringResource(R.string.cis_knowledge_space_search_title))
    if (state.searchHits.isEmpty()) {
        CampusStateView(
            state = CampusViewState.Empty(
                title = stringResource(R.string.cis_knowledge_space_search_empty_title),
                description = stringResource(R.string.cis_knowledge_space_search_empty_desc)
            ),
            compact = true,
            modifier = Modifier.fillMaxWidth()
        )
        return
    }
    state.searchHits.forEach { hit ->
        XPeachCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = { onAction(CourseSpaceUiAction.MaterialOpened(hit.materialId, hit.pageIndex, hit.lineIndex, hit.id)) }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = hit.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    XPeachStatusBadge(
                        text = hit.locationLabel,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    ProvenanceBadge(
                        kind = if (hit.needsConfirmation) {
                            ProvenanceBadgeKind.UNVERIFIED
                        } else {
                            ProvenanceBadgeKind.USER_REPORTED
                        },
                        compact = true
                    )
                }
                Text(
                    text = hit.snippet,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                if (hit.needsConfirmation) {
                    Text(
                        text = stringResource(R.string.cis_knowledge_space_hit_needs_confirm),
                        style = MaterialTheme.typography.bodySmall,
                        color = XPeachTheme.onWarnContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageTruthBlock() {
    Text(
        text = stringResource(R.string.cis_knowledge_space_storage_truth),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = SpacingTokens.Lg)
    )
}
