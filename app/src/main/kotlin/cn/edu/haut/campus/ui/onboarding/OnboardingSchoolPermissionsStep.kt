package cn.edu.haut.campus.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.R
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachSwitchRow
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.SchoolProfile

/**
 * 新手引导第 3 步：学校包与默认校区选择、按需权限授权、课前提醒与隐私边界说明。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingSchoolAndPermissionsStep(
    activeSchool: SchoolProfile,
    isHautSchool: Boolean,
    prefs: AppPreferencesState,
    hasLocationPermission: Boolean,
    canPostNotifications: Boolean,
    canScheduleExactAlarms: Boolean,
    onOpenSchoolCenter: () -> Unit,
    onSelectCampusId: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onToggleRemindersEnabled: (Boolean) -> Unit,
    onSelectClassLeadMinutes: (Int) -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    // 1. 学校与校区选择
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        val schoolHeader: @Composable () -> Unit = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Box(
                    modifier = Modifier
                        .size(TouchTargetTokens.LeadingIconBox)
                        .clip(RoundedCornerShape(RadiusTokens.IconBox))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.School,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(SizeTokens.IconLg)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                    Text(
                        text = stringResource(R.string.cis_onboarding_school_section_title, activeSchool.displayName),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(R.string.cis_onboarding_school_section_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (isLargeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                schoolHeader()
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_onboarding_school_switch_action),
                    onClick = onOpenSchoolCenter,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Regular)
                ) {
                    schoolHeader()
                }
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_onboarding_school_switch_action),
                    onClick = onOpenSchoolCenter
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        // D1 诚实标注：公开资料学校包明确标记未核验，不伪装校方官方授权
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            if (!isHautSchool) {
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.UNVERIFIED,
                    compact = true
                )
            }
            Text(
                text = stringResource(
                    if (isHautSchool) {
                        R.string.cis_onboarding_school_pack_haut_hint
                    } else {
                        R.string.cis_onboarding_school_pack_public_hint
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (isHautSchool) {
            XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)
            Text(
                text = stringResource(R.string.cis_onboarding_campus_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            val campusOptions = listOf(
                "auto" to stringResource(R.string.cis_onboarding_campus_auto),
                "lianhuajie" to stringResource(R.string.cis_onboarding_campus_lianhuajie),
                "songshanlu" to stringResource(R.string.cis_onboarding_campus_songshanlu)
            )
            val selectedPair = campusOptions.firstOrNull { it.first == prefs.selectedCampusId }
                ?: campusOptions.first()
            if (isLargeFont) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { selectableGroup() },
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    campusOptions.forEach { (id, label) ->
                        XPeachFilterPill(
                            label = label,
                            selected = selectedPair.first == id,
                            compact = false,
                            onClick = { onSelectCampusId(id) },
                            modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                        )
                    }
                }
            } else {
                XPeachSegmentedTabs(
                    options = campusOptions,
                    selectedOption = selectedPair,
                    labelProvider = { it.second },
                    onSelect = { onSelectCampusId(it.first) }
                )
            }
        }
    }

    // 2. 地图定位与通知提醒权限
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.cis_onboarding_permissions_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        PermissionOptionRow(
            icon = Icons.Rounded.LocationOn,
            title = stringResource(R.string.cis_onboarding_perm_location_title),
            description = stringResource(R.string.cis_onboarding_perm_location_desc),
            granted = hasLocationPermission,
            actionLabel = stringResource(R.string.cis_onboarding_perm_location_action),
            useOutlinedAction = false,
            isLargeFont = isLargeFont,
            onRequest = onRequestLocationPermission
        )

        XPeachInsetDivider(verticalPadding = SpacingTokens.Md)

        PermissionOptionRow(
            icon = Icons.Rounded.NotificationsActive,
            title = stringResource(R.string.cis_onboarding_perm_notification_title),
            description = stringResource(R.string.cis_onboarding_perm_notification_desc),
            granted = canPostNotifications,
            actionLabel = stringResource(R.string.cis_onboarding_perm_notification_action),
            useOutlinedAction = false,
            isLargeFont = isLargeFont,
            onRequest = onRequestNotificationPermission
        )

        if (!canScheduleExactAlarms) {
            XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
            PermissionOptionRow(
                icon = Icons.Rounded.Alarm,
                title = stringResource(R.string.cis_onboarding_perm_exact_alarm_title),
                description = stringResource(R.string.cis_onboarding_perm_exact_alarm_desc),
                granted = false,
                actionLabel = stringResource(R.string.cis_onboarding_perm_exact_alarm_action),
                useOutlinedAction = true,
                isLargeFont = isLargeFont,
                onRequest = onOpenExactAlarmSettings
            )
        }

        XPeachInsetDivider(verticalPadding = SpacingTokens.Md)

        XPeachSwitchRow(
            title = stringResource(R.string.cis_onboarding_reminder_switch_title),
            subtitle = stringResource(R.string.cis_onboarding_reminder_switch_subtitle),
            checked = prefs.reminderConfig.enabled,
            onCheckedChange = onToggleRemindersEnabled
        )

        if (prefs.reminderConfig.enabled) {
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.cis_onboarding_reminder_lead_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = SpacingTokens.Sm)
                )
                FlowRow(
                    modifier = Modifier.semantics { selectableGroup() },
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (lead in listOf(15, 20, 30)) {
                        XPeachFilterPill(
                            label = stringResource(R.string.cis_onboarding_reminder_lead_minutes, lead),
                            selected = prefs.reminderConfig.classLeadMinutes == lead,
                            compact = false,
                            onClick = { onSelectClassLeadMinutes(lead) },
                            modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                        )
                    }
                }
            }
        }
    }

    // 3. 完整隐私与数据使用边界说明（200% 字号完整可读，无截断）
    XPeachWell(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
        ) {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = XPeachTheme.onSuccessContainer,
                modifier = Modifier
                    .padding(top = SpacingTokens.Xxs)
                    .size(SizeTokens.IconLg)
            )
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                Text(
                    text = stringResource(R.string.cis_onboarding_privacy_boundary_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.cis_onboarding_privacy_boundary_item_permissions),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.cis_onboarding_privacy_boundary_item_isolation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.cis_onboarding_privacy_boundary_item_control),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionOptionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    useOutlinedAction: Boolean,
    isLargeFont: Boolean,
    onRequest: () -> Unit
) {
    val leadingInfo: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
        ) {
            Box(
                modifier = Modifier
                    .size(SizeTokens.Size36)
                    .clip(RoundedCornerShape(RadiusTokens.Md))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = XPeachTheme.readablePrimary,
                    modifier = Modifier.size(SizeTokens.IconMd)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    val trailingControl: @Composable (Modifier) -> Unit = { buttonModifier ->
        if (granted) {
            XPeachStatusDotText(
                text = stringResource(R.string.cis_onboarding_perm_granted),
                dotColor = MaterialTheme.colorScheme.tertiary,
                textColor = XPeachTheme.onSuccessContainer
            )
        } else if (useOutlinedAction) {
            CampusOutlinedButton(
                label = actionLabel,
                onClick = onRequest,
                modifier = buttonModifier
            )
        } else {
            CampusTonalButton(
                label = actionLabel,
                onClick = onRequest,
                modifier = buttonModifier
            )
        }
    }

    if (isLargeFont) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            leadingInfo()
            trailingControl(if (granted) Modifier else Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = SpacingTokens.Regular)
            ) {
                leadingInfo()
            }
            trailingControl(Modifier)
        }
    }
}
