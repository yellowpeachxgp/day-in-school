package cn.edu.haut.campus.feature.importer.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.components.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedContent
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.importer.R

/**
 * 导入器纯 UI 内容壳：
 * - 根容器使用 [XPeachTheme.pageContainerBackground]，在柔光底幕、Liquid Glass 与自定义壁纸下透传背景；
 * - 接入 [CampusStateContainer] 完整承接 10 态矩阵；
 * - 全面遵守减少动画模式（[ReducedAnimatedVisibility] / [ReducedAnimatedContent]）与 200% 字号自适应布局。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImporterScreenContent(
    snapshot: ImporterUiSnapshot,
    viewState: CampusViewState = CampusViewState.Content,
    actions: ImporterUiActions = ImporterUiActions(),
    modifier: Modifier = Modifier,
    webViewSlot: (@Composable (Modifier) -> Unit)? = null
) {
    val tabLabels = ImporterTab.entries.map { stringResource(it.labelRes) }
    val useFlowTabs = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .testTag("importer_screen_root")
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(R.string.importer_title),
            subtitle = snapshot.termSubtitle,
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.importer_back),
                    onClick = actions.onBack
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(
                    horizontal = SpacingTokens.PageHorizontal,
                    vertical = SpacingTokens.SectionGap
                )
                .padding(bottom = SpacingTokens.Xl),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            CampusStateContainer(
                state = viewState,
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = false
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                ) {
                    if (snapshot.offlineOnly) {
                        Text(
                            text = "当前学校使用离线导入。请选择课表文件或粘贴课程内容，核对差异后再保存。",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("importer_offline_only")
                        )
                    } else if (useFlowTabs) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("importer_tab_switcher")
                                .semantics { isTraversalGroup = true },
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            ImporterTab.entries.forEach { tab ->
                                XPeachFilterPill(
                                    label = stringResource(tab.labelRes),
                                    selected = snapshot.selectedTab == tab,
                                    compact = false,
                                    onClick = { actions.onSelectTab(tab) },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                        .testTag("importer_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    } else {
                        XPeachSegmentedTabs(
                            items = tabLabels,
                            selectedIndex = snapshot.selectedTab.index,
                            onSelect = { idx -> actions.onSelectTab(ImporterTab.fromIndex(idx)) },
                            modifier = Modifier.testTag("importer_tab_switcher")
                        )
                    }

                    ReducedAnimatedVisibility(
                        visible = !snapshot.statusBanner.isNullOrBlank(),
                        enter = expandVertically(tween(MotionTokens.MediumMs)) + fadeIn(tween(MotionTokens.ToggleMs)),
                        exit = shrinkVertically(tween(MotionTokens.ToggleMs)) + fadeOut(tween(MotionTokens.FastMs)),
                        label = "importerStatusBannerVisibility"
                    ) {
                        snapshot.statusBanner?.takeIf { it.isNotBlank() }?.let { bannerMsg ->
                            ImporterStatusBannerCard(
                                message = bannerMsg,
                                tone = snapshot.statusBannerTone,
                                pendingPracticeCourseCount = snapshot.pendingPracticeCourseCount,
                                onNavigateToTimetable = actions.onNavigateToTimetable
                            )
                        }
                    }

                    ReducedAnimatedContent(
                        targetState = if (snapshot.offlineOnly) ImporterTab.FILE_IMPORT else snapshot.selectedTab,
                        transitionSpec = {
                            val direction = if (targetState.index >= initialState.index) {
                                AnimatedContentTransitionScope.SlideDirection.Start
                            } else {
                                AnimatedContentTransitionScope.SlideDirection.End
                            }
                            (slideIntoContainer(
                                towards = direction,
                                animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
                            ) { it / 8 } + fadeIn(tween(MotionTokens.TrackMs))) togetherWith
                                (slideOutOfContainer(
                                    towards = direction,
                                    animationSpec = tween(MotionTokens.ToggleMs, easing = FastOutSlowInEasing)
                                ) { it / 10 } + fadeOut(tween(MotionTokens.FastMs)))
                        },
                        label = "importerTabTransition",
                        modifier = Modifier.fillMaxWidth()
                    ) { targetTab ->
                        when (targetTab) {
                            ImporterTab.ACCOUNT_LOGIN -> ImporterAccountLoginCard(
                                snapshot = snapshot,
                                actions = actions
                            )
                            ImporterTab.WEB_LOGIN -> ImporterWebLoginCard(
                                snapshot = snapshot,
                                actions = actions,
                                webViewSlot = webViewSlot
                            )
                            ImporterTab.FILE_IMPORT -> ImporterFileAndTextCard(
                                snapshot = snapshot,
                                actions = actions
                            )
                        }
                    }

                    val preview = snapshot.diffPreview
                    if (preview != null) {
                        ImporterPreviewAndConfirmCard(
                            preview = preview,
                            hasCalendarMetadata = snapshot.hasCalendarMetadata,
                            applyInterchangeCalendar = snapshot.applyInterchangeCalendar,
                            overwriteUserEdits = snapshot.overwriteUserEdits,
                            onApplyInterchangeCalendarChange = actions.onApplyInterchangeCalendarChange,
                            onKeepLocalEditsChange = actions.onKeepLocalEditsChange,
                            onCommitImport = actions.onCommitDiffImport,
                            onCancelPreview = actions.onCancelDiffPreview
                        )
                    }

                    if (snapshot.audits.isNotEmpty()) {
                        ImporterAuditHistoryCard(audits = snapshot.audits)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImporterStatusBannerCard(
    message: String,
    tone: ImporterBannerTone,
    pendingPracticeCourseCount: Int,
    onNavigateToTimetable: () -> Unit
) {
    val containerColor = when (tone) {
        ImporterBannerTone.INFO -> XPeachTheme.primaryAccentCardColor
        ImporterBannerTone.SUCCESS -> XPeachTheme.successContainer
        ImporterBannerTone.WARNING -> XPeachTheme.warnContainer
        ImporterBannerTone.ERROR -> XPeachTheme.errorAccentCardColor
    }
    val borderColor = when (tone) {
        ImporterBannerTone.INFO -> XPeachTheme.readablePrimary.copy(alpha = AlphaTokens.Disabled)
        ImporterBannerTone.SUCCESS -> XPeachTheme.onSuccessContainer.copy(alpha = AlphaTokens.Disabled)
        ImporterBannerTone.WARNING -> XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.Disabled)
        ImporterBannerTone.ERROR -> XPeachTheme.onDangerContainer.copy(alpha = AlphaTokens.Disabled)
    }
    val textColor = when (tone) {
        ImporterBannerTone.INFO -> MaterialTheme.colorScheme.onSurface
        ImporterBannerTone.SUCCESS -> XPeachTheme.onSuccessContainer
        ImporterBannerTone.WARNING -> XPeachTheme.onWarnContainer
        ImporterBannerTone.ERROR -> XPeachTheme.onDangerContainer
    }
    val bannerA11y = stringResource(R.string.importer_status_banner_a11y, message)

    XPeachCard(
        containerColor = containerColor,
        borderColor = borderColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("importer_status_banner")
            .semantics(mergeDescendants = false) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = bannerA11y
            }
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor
        )
        if (pendingPracticeCourseCount > 0) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            CampusTonalButton(
                label = stringResource(
                    R.string.importer_action_go_practice_courses,
                    pendingPracticeCourseCount
                ),
                onClick = onNavigateToTimetable,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("importer_btn_go_practice_courses")
            )
        }
    }
}
