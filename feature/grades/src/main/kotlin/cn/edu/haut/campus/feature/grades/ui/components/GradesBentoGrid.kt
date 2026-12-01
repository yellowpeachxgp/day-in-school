package cn.edu.haut.campus.feature.grades.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.grades.R

/**
 * 学业页学习与图书馆服务 Bento 矩阵。
 *
 * 在 `fontScale >= 1.5f`（含 200% 大字号）下自动由双列网格降维为单列全宽卡片，避免中文挤压竖排。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GradesBentoGrid(
    focusSubtitle: String,
    isFocusRunning: Boolean,
    competitionsCount: Int,
    onOpenLibrarySeats: () -> Unit,
    onOpenLibraryCatalog: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenEmptyClassrooms: () -> Unit,
    onOpenCompetitions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stackSingleColumn = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    val seatTile: @Composable (Modifier) -> Unit = { cardMod ->
        GradesBentoEntryCard(
            title = stringResource(R.string.cis_grades_bento_library_seat_title),
            badge = stringResource(R.string.cis_grades_bento_library_seat_badge),
            subtitle = stringResource(R.string.cis_grades_bento_library_seat_sub),
            onClick = onOpenLibrarySeats,
            stackHeader = stackSingleColumn,
            modifier = cardMod.testTag("grades_bento_library_seats")
        )
    }
    val catalogTile: @Composable (Modifier) -> Unit = { cardMod ->
        GradesBentoEntryCard(
            title = stringResource(R.string.cis_grades_bento_library_catalog_title),
            badge = stringResource(R.string.cis_grades_bento_library_catalog_badge),
            subtitle = stringResource(R.string.cis_grades_bento_library_catalog_sub),
            onClick = onOpenLibraryCatalog,
            stackHeader = stackSingleColumn,
            modifier = cardMod.testTag("grades_bento_library_catalog")
        )
    }
    val focusTile: @Composable (Modifier) -> Unit = { cardMod ->
        GradesBentoEntryCard(
            title = stringResource(R.string.cis_grades_bento_focus_title),
            badge = stringResource(
                if (isFocusRunning) R.string.cis_grades_bento_focus_badge_active
                else R.string.cis_grades_bento_focus_badge_idle
            ),
            subtitle = focusSubtitle,
            highlighted = isFocusRunning,
            onClick = onOpenFocus,
            stackHeader = stackSingleColumn,
            modifier = cardMod.testTag("grades_bento_focus")
        )
    }
    val emptyRoomTile: @Composable (Modifier) -> Unit = { cardMod ->
        GradesBentoEntryCard(
            title = stringResource(R.string.cis_grades_bento_empty_classroom_title),
            badge = stringResource(R.string.cis_grades_bento_empty_classroom_badge),
            subtitle = stringResource(R.string.cis_grades_bento_empty_classroom_sub),
            onClick = onOpenEmptyClassrooms,
            stackHeader = stackSingleColumn,
            modifier = cardMod.testTag("grades_bento_empty_classrooms")
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("grades_bento_grid"),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
    ) {
        if (stackSingleColumn) {
            seatTile(Modifier.fillMaxWidth())
            catalogTile(Modifier.fillMaxWidth())
            focusTile(Modifier.fillMaxWidth())
            emptyRoomTile(Modifier.fillMaxWidth())
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                seatTile(Modifier.weight(1f))
                catalogTile(Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                focusTile(Modifier.weight(1f))
                emptyRoomTile(Modifier.weight(1f))
            }
        }

        val compTitle = stringResource(R.string.cis_grades_bento_competitions_title)
        val compBadge = stringResource(R.string.cis_grades_bento_competitions_badge, competitionsCount)
        val compSub = stringResource(R.string.cis_grades_bento_competitions_sub)
        val compA11y = stringResource(R.string.cis_grades_a11y_bento_item, compTitle, compBadge, compSub)

        XPeachCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = TouchTargetTokens.MinInteractive)
                .testTag("grades_bento_competitions")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = compA11y
                },
            containerColor = XPeachTheme.secondaryAccentCardColor,
            contentPadding = PaddingValues(
                horizontal = SpacingTokens.CardInnerHorizontal,
                vertical = SpacingTokens.Lg
            ),
            onClick = onOpenCompetitions
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = compTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                XPeachStatusBadge(
                    text = compBadge,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary
                )
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            if (stackSingleColumn) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Text(
                        text = compSub,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_grades_action_view),
                        selected = true,
                        compact = true,
                        onClick = onOpenCompetitions
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = compSub,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = SpacingTokens.Regular)
                    )
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_grades_action_view),
                        selected = true,
                        compact = true,
                        onClick = onOpenCompetitions
                    )
                }
            }
        }
    }
}

@Composable
private fun GradesBentoEntryCard(
    title: String,
    badge: String,
    subtitle: String,
    onClick: () -> Unit,
    stackHeader: Boolean,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val a11y = stringResource(R.string.cis_grades_a11y_bento_item, title, badge, subtitle)
    val containerColor: Color = if (highlighted) {
        XPeachTheme.primaryAccentCardColor
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor: Color = if (highlighted) {
        MaterialTheme.colorScheme.primary.copy(alpha = AlphaTokens.ContainerSoft)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
    }

    XPeachCard(
        modifier = modifier
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11y
            },
        containerColor = containerColor,
        borderColor = borderColor,
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.CardInnerHorizontal,
            vertical = SpacingTokens.Lg
        ),
        onClick = onClick
    ) {
        if (stackHeader) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (highlighted) {
                    XPeachStatusBadge(
                        text = badge,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    XPeachStatusDotText(text = badge)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Xs)
                )
                if (highlighted) {
                    XPeachStatusBadge(
                        text = badge,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    XPeachStatusDotText(text = badge)
                }
            }
        }
        Spacer(modifier = Modifier.height(SpacingTokens.Xs))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
