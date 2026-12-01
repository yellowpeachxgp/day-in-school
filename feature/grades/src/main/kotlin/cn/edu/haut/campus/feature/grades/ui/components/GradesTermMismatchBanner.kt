package cn.edu.haut.campus.feature.grades.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.grades.R
import cn.edu.haut.campus.feature.grades.state.TermMismatchBanner

/**
 * `#12` 学期不一致提示条独立组件（供 Wave 2 N-03 在零冲突边界下继续精修）。
 *
 * 满足最小 48dp 无障碍触控热区，在 `fontScale >= 1.5f` 下自动切换纵向排布避免正文与动作挤压。
 */
@Composable
internal fun GradesTermMismatchBanner(
    banner: TermMismatchBanner,
    onSwitchToNaturalTerm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stackVertically = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val naturalDesc = stringResource(R.string.cis_grades_term_mismatch_natural_prefix, banner.naturalTermId) +
        if (banner.isLockedByUser) stringResource(R.string.cis_grades_term_mismatch_locked_suffix) else ""
    val a11yDescription = stringResource(
        R.string.cis_grades_a11y_term_mismatch_banner,
        banner.text,
        banner.naturalTermId
    )
    val actionText = stringResource(R.string.cis_grades_action_tap_to_switch)

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .testTag("grades_term_mismatch_banner")
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11yDescription
            },
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.CardInnerHorizontal,
            vertical = SpacingTokens.Lg
        ),
        onClick = onSwitchToNaturalTerm
    ) {
        if (stackVertically) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = banner.text,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = naturalDesc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                XPeachStatusDotText(
                    text = actionText,
                    textColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Regular),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = banner.text,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = naturalDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                XPeachStatusDotText(
                    text = actionText,
                    textColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}
