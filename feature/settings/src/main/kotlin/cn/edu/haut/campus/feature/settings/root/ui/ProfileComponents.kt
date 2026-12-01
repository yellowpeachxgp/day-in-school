package cn.edu.haut.campus.feature.settings.root.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.ImportAudit
import cn.edu.haut.campus.core.model.StudentProfile
import cn.edu.haut.campus.feature.settings.R
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val AUDIT_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.of("Asia/Shanghai"))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudentDigitalIdHeader(
    profile: StudentProfile?,
    schoolLabel: String,
    privacyMasked: Boolean,
    lastAudit: ImportAudit?,
    onSwitchSchool: () -> Unit,
    onEditProfile: () -> Unit,
    onSyncNow: () -> Unit
) {
    val isSingleColumn = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val displayName = profile?.displayName?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.settings_home_unset_name)
    val rawSchoolId = profile?.schoolId?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.settings_home_unbound_school_id)
    val displaySchoolId = if (privacyMasked && rawSchoolId.length >= 8) {
        rawSchoolId.take(4) + "****" + rawSchoolId.takeLast(3)
    } else {
        rawSchoolId
    }
    val enrollmentSuffix = profile?.enrollmentYear?.let {
        stringResource(R.string.settings_home_enrollment_year_fmt, it)
    }.orEmpty()
    val majorText = (profile?.major?.takeIf { it.isNotBlank() } ?: schoolLabel) + enrollmentSuffix
    val statusText = stringResource(
        if (profile != null) R.string.settings_home_status_bound else R.string.settings_home_status_unsynced
    )
    val statusColor = if (profile != null) {
        XPeachTheme.readablePrimary
    } else {
        MaterialTheme.colorScheme.outline
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_home_profile_header")
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
    ) {
        if (isSingleColumn) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    StudentAvatarBadge(initial = displayName.take(1))
                    XPeachStatusDotText(
                        text = statusText,
                        dotColor = statusColor,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
                StudentIdentityTextBlock(
                    displayName = displayName,
                    displaySchoolId = displaySchoolId,
                    majorText = majorText,
                    lastAudit = lastAudit,
                    statusText = null,
                    statusColor = statusColor
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_home_profile_actions_stacked"),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusOutlinedButton(
                    label = stringResource(R.string.settings_home_school_switch_fmt, schoolLabel),
                    contentDescription = stringResource(R.string.settings_home_school_switch_cd_fmt, schoolLabel),
                    onClick = onSwitchSchool,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_home_switch_school_button")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.settings_home_edit_profile),
                    leadingIcon = Icons.Default.Edit,
                    onClick = onEditProfile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_home_edit_profile_button")
                )
                CampusTonalButton(
                    label = stringResource(R.string.settings_home_sync_academic),
                    leadingIcon = Icons.Default.CloudSync,
                    onClick = onSyncNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_home_sync_button")
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Lg),
                    modifier = Modifier.weight(1f)
                ) {
                    StudentAvatarBadge(initial = displayName.take(1))
                    StudentIdentityTextBlock(
                        displayName = displayName,
                        displaySchoolId = displaySchoolId,
                        majorText = majorText,
                        lastAudit = lastAudit,
                        statusText = statusText,
                        statusColor = statusColor,
                        modifier = Modifier.weight(1f)
                    )
                }
                XPeachIconButton(
                    icon = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.settings_home_edit_profile),
                    onClick = onEditProfile,
                    modifier = Modifier
                        .sizeIn(
                            minWidth = TouchTargetTokens.MinInteractive,
                            minHeight = TouchTargetTokens.MinInteractive
                        )
                        .testTag("settings_home_edit_profile_button")
                )
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_home_profile_actions_row"),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusOutlinedButton(
                    label = stringResource(R.string.settings_home_school_switch_fmt, schoolLabel),
                    contentDescription = stringResource(R.string.settings_home_school_switch_cd_fmt, schoolLabel),
                    onClick = onSwitchSchool,
                    modifier = Modifier.testTag("settings_home_switch_school_button")
                )
                CampusTonalButton(
                    label = stringResource(R.string.settings_home_sync_academic),
                    leadingIcon = Icons.Default.CloudSync,
                    onClick = onSyncNow,
                    modifier = Modifier.testTag("settings_home_sync_button")
                )
            }
        }
    }
}

@Composable
private fun StudentAvatarBadge(initial: String) {
    Box(
        modifier = Modifier
            .size(SizeTokens.AvatarLg)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(
                width = BorderTokens.Strong,
                color = XPeachTheme.readablePrimary.copy(alpha = 0.25f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = XPeachTheme.readablePrimary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentIdentityTextBlock(
    displayName: String,
    displaySchoolId: String,
    majorText: String,
    lastAudit: ImportAudit?,
    statusText: String?,
    statusColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .semantics { heading() }
            )
            if (!statusText.isNullOrBlank()) {
                XPeachStatusDotText(
                    text = statusText,
                    dotColor = statusColor,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }
        Text(
            text = stringResource(R.string.settings_home_id_major_fmt, displaySchoolId, majorText),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (lastAudit != null) {
            Text(
                text = stringResource(
                    R.string.settings_home_last_sync_fmt,
                    AUDIT_TIME_FMT.format(lastAudit.importedAt)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileDisclaimerSection() {
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_home_disclaimer_card")
            .semantics { isTraversalGroup = true }
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = stringResource(R.string.settings_home_disclaimer_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .semantics { heading() }
            )
            XPeachStatusBadge(
                text = stringResource(R.string.settings_home_disclaimer_badge),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            Text(
                text = stringResource(R.string.settings_home_disclaimer_item_1),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.settings_home_disclaimer_item_2),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.settings_home_disclaimer_item_3),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.settings_home_disclaimer_item_4),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ProfileMetricItem(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val metricA11y = stringResource(R.string.settings_home_metric_a11y_fmt, label, value)
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = metricA11y
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = if (highlight) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
