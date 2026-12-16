package cn.edu.haut.campus.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusStateActions
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.vault.VaultCourseMaterialPreview
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface MaterialLoadState {
    data object Loading : MaterialLoadState
    data object Unavailable : MaterialLoadState
    data class Ready(val preview: VaultCourseMaterialPreview) : MaterialLoadState
}

/** 资料目标只由已发现的搜索项生成，打开后留在同一账号和搜索会话内。 */
@Composable
internal fun SearchMaterialRoute(
    target: GlobalSearchUiEffect.NavigateToKnowledge,
    read: suspend (String, Int?) -> VaultCourseMaterialPreview?,
    onBack: () -> Unit,
) {
    val state by produceState<MaterialLoadState>(MaterialLoadState.Loading, target) {
        value = try {
            val preview = withContext(Dispatchers.IO) { read(target.materialId, target.pageIndex) }
            if (preview == null || preview.material.id != target.materialId || preview.pageIndex != target.pageIndex ||
                (target.courseId != null && preview.material.courseId != target.courseId) ||
                ((target.courseId != null || target.termId != null) && preview.material.termId != target.termId) ||
                (target.pageIndex != null && preview.pageLines.isEmpty())
            ) {
                MaterialLoadState.Unavailable
            } else {
                MaterialLoadState.Ready(preview)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            MaterialLoadState.Unavailable
        }
    }
    BackHandler(onBack = onBack)

    val viewState: CampusViewState = when (state) {
        MaterialLoadState.Loading -> CampusViewState.Loading(
            title = stringResource(R.string.search_material_loading_title),
            description = stringResource(R.string.search_material_loading_desc),
        )
        MaterialLoadState.Unavailable -> CampusViewState.Empty(
            title = stringResource(R.string.search_material_unavailable_title),
            description = stringResource(R.string.search_material_unavailable_desc),
            primaryAction = CampusStateActions.back(onClick = onBack),
        )
        is MaterialLoadState.Ready -> CampusViewState.Content
    }

    SearchMaterialScreen(
        preview = (state as? MaterialLoadState.Ready)?.preview,
        viewState = viewState,
        onBack = onBack,
    )
}

/** 纯渲染课程资料详情页：支持统一 10 态矩阵预览与 ReducedMotion 静态加载。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchMaterialScreen(
    preview: VaultCourseMaterialPreview?,
    viewState: CampusViewState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .semantics { isTraversalGroup = true },
    ) {
        XPeachTopBar(
            title = stringResource(R.string.search_material_title),
            subtitle = stringResource(R.string.search_material_subtitle),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.search_material_back_cd),
                    onClick = onBack,
                    modifier = Modifier
                        .sizeIn(
                            minWidth = TouchTargetTokens.MinInteractive,
                            minHeight = TouchTargetTokens.MinInteractive,
                        )
                        .testTag("search-material-back-button"),
                )
            },
        )
        CampusStateContainer(
            state = viewState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap)
                .navigationBarsPadding(),
            overlayContentOnPartialAndStale = true,
            overlayContentOnOffline = true,
        ) {
            if (preview != null) {
                val material = preview.material
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = SpacingTokens.Xs),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap),
                ) {
                    item(key = "material-header") {
                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                                Text(
                                    text = material.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.semantics { heading() },
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                                ) {
                                    ProvenanceBadge(
                                        kind = ProvenanceBadgeKind.USER_REPORTED,
                                        compact = true,
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            material.courseName,
                                            material.termId,
                                            stringResource(R.string.search_material_week_format, material.teachingWeek),
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.search_material_file_label, material.fileName),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                material.note?.takeIf(String::isNotBlank)?.let { note ->
                                    XPeachWell(
                                        modifier = Modifier.fillMaxWidth(),
                                        containerColor = XPeachTheme.elevatedWellColor,
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                                            Text(
                                                text = stringResource(R.string.search_material_note_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Text(
                                                text = note,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val pageIndex = preview.pageIndex
                    if (pageIndex != null) {
                        item(key = "material-page-heading") {
                            Text(
                                text = stringResource(R.string.search_material_page_heading, pageIndex.toLong() + 1L),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        if (preview.pageLines.isEmpty()) {
                            item(key = "material-page-empty") {
                                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = stringResource(R.string.search_material_page_empty),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            items(preview.pageLines) { line ->
                                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                    SelectionContainer {
                                        Text(
                                            text = line,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "material-bottom-spacer") {
                        Spacer(modifier = Modifier.height(SpacingTokens.Xl))
                    }
                }
            }
        }
    }
}
