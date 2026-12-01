package cn.edu.haut.campus.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.OnboardingWizardStep
import cn.edu.haut.campus.R
import cn.edu.haut.campus.core.designsystem.XPeachBentoTile
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.tokens.CategoryColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.SchoolProfile

private data class WelcomeFeatureCardModel(
    val testTag: String,
    val title: String,
    val badgeText: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentColor: Color,
    val targetStep: OnboardingWizardStep
)

/**
 * 新手引导第 1 步：欢迎与功能概览、桌面小组件引导与本地隐私边界总览。
 *
 * 在 `fontScale >= 1.5f` 时自动将 2x2 功能磁贴降维为单列全宽卡片，确保 200% 大字号下零截断、零挤压。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWelcomeFeaturesStep(
    activeSchool: SchoolProfile,
    onJumpToStep: (OnboardingWizardStep) -> Unit,
    onPinSampleWidget: () -> Unit
) {
    val isDark = XPeachTheme.isDark
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    // 顶部品牌欢迎卡
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.primaryAccentCardColor,
        borderColor = XPeachTheme.readablePrimary.copy(alpha = 0.28f)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_onboarding_brand_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                XPeachStatusBadge(
                    text = activeSchool.displayName,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = XPeachTheme.readablePrimary
                )
            }
            Text(
                text = stringResource(R.string.cis_onboarding_brand_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val features = listOf(
        WelcomeFeatureCardModel(
            testTag = "onboarding_welcome_feature_0",
            title = stringResource(R.string.cis_onboarding_feature_timetable_title),
            badgeText = stringResource(R.string.cis_onboarding_feature_timetable_badge),
            subtitle = stringResource(R.string.cis_onboarding_feature_timetable_desc),
            icon = Icons.Rounded.CalendarMonth,
            accentColor = XPeachTheme.readablePrimary,
            targetStep = OnboardingWizardStep.ACADEMIC_DATA_SETUP
        ),
        WelcomeFeatureCardModel(
            testTag = "onboarding_welcome_feature_1",
            title = stringResource(R.string.cis_onboarding_feature_map_title),
            badgeText = stringResource(R.string.cis_onboarding_feature_map_badge),
            subtitle = stringResource(R.string.cis_onboarding_feature_map_desc),
            icon = Icons.Rounded.Explore,
            accentColor = XPeachTheme.readableAccent(CategoryColorTokens.service(isDark)),
            targetStep = OnboardingWizardStep.SCHOOL_AND_PERMISSIONS
        ),
        WelcomeFeatureCardModel(
            testTag = "onboarding_welcome_feature_2",
            title = stringResource(R.string.cis_onboarding_feature_services_title),
            badgeText = stringResource(R.string.cis_onboarding_feature_services_badge),
            subtitle = stringResource(R.string.cis_onboarding_feature_services_desc),
            icon = Icons.Rounded.LocalLibrary,
            accentColor = XPeachTheme.readableAccent(CategoryColorTokens.academicPurple(isDark)),
            targetStep = OnboardingWizardStep.ACADEMIC_DATA_SETUP
        ),
        WelcomeFeatureCardModel(
            testTag = "onboarding_welcome_feature_3",
            title = stringResource(R.string.cis_onboarding_feature_theme_title),
            badgeText = stringResource(R.string.cis_onboarding_feature_theme_badge),
            subtitle = stringResource(R.string.cis_onboarding_feature_theme_desc),
            icon = Icons.Rounded.Palette,
            accentColor = XPeachTheme.readableAccent(CategoryColorTokens.sportsEmerald(isDark)),
            targetStep = OnboardingWizardStep.VISUAL_THEME_STUDIO
        )
    )

    // 功能概览：常规字号 2x2 磁贴，大字号（>= 1.5x）自动降维为单列全宽卡片
    if (isLargeFont) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
        ) {
            features.forEach { feature ->
                OnboardingLargeFontFeatureCard(
                    feature = feature,
                    onClick = { onJumpToStep(feature.targetStep) }
                )
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)) {
            features.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                ) {
                    rowItems.forEach { feature ->
                        XPeachBentoTile(
                            title = feature.title,
                            badgeText = feature.badgeText,
                            subtitle = feature.subtitle,
                            icon = feature.icon,
                            accentColor = feature.accentColor,
                            onClick = { onJumpToStep(feature.targetStep) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .testTag(feature.testTag)
                        )
                    }
                }
            }
        }
    }

    // 桌面小组件快捷添加卡片
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        if (isLargeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                WidgetPromoLeadingContent()
                CampusTonalButton(
                    label = stringResource(R.string.cis_onboarding_widget_action),
                    onClick = onPinSampleWidget,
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
                    WidgetPromoLeadingContent()
                }
                CampusTonalButton(
                    label = stringResource(R.string.cis_onboarding_widget_action),
                    onClick = onPinSampleWidget
                )
            }
        }
    }

    // 本地存储与隐私边界总览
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
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Text(
                    text = stringResource(R.string.cis_onboarding_privacy_summary_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.cis_onboarding_privacy_summary_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingLargeFontFeatureCard(
    feature: WelcomeFeatureCardModel,
    onClick: () -> Unit
) {
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
            .testTag(feature.testTag)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Icon(
                        imageVector = feature.icon,
                        contentDescription = null,
                        tint = feature.accentColor,
                        modifier = Modifier.size(SizeTokens.IconSm)
                    )
                    Text(
                        text = feature.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                XPeachStatusBadge(
                    text = feature.badgeText,
                    containerColor = feature.accentColor.copy(alpha = if (XPeachTheme.isDark) 0.20f else 0.12f),
                    contentColor = feature.accentColor
                )
            }
            Text(
                text = feature.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WidgetPromoLeadingContent() {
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
                imageVector = Icons.Rounded.Widgets,
                contentDescription = null,
                tint = XPeachTheme.readablePrimary,
                modifier = Modifier.size(SizeTokens.IconLg)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
            Text(
                text = stringResource(R.string.cis_onboarding_widget_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.cis_onboarding_widget_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
