package cn.edu.haut.campus.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.PrimaryBottomTab
import cn.edu.haut.campus.R
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.CampusHospitalPharmacyDialog
import kotlin.math.roundToInt

/**
 * 账号会话初始化/切换/失败态占位界面：
 * 统一委托给 [CampusStateView]，自动遵循 [cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion]
 * 与 `>= 48dp` 恢复按钮规范。
 */
@Composable
fun AccountSessionStatusScreen(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state = if (onRetry != null) {
        CampusViewState.Error(
            title = message,
            retryable = true,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_shell_retry),
                onClick = onRetry
            )
        )
    } else {
        CampusViewState.Loading(title = message)
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xxxl),
        contentAlignment = Alignment.Center
    ) {
        CampusStateView(state = state)
    }
}

/**
 * 课表页悬浮「选课沙盘」快捷入口：
 * 悬浮在底部悬浮 Dock 上方右下角，避免在 `TimetableScreen` 外层包裹 `.statusBarsPadding()`
 * 造成双倍状态栏留白；触控区严格满足 `>= 48dp`。
 */
@Composable
fun TimetableCourseSandboxChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = XPeachTheme.readablePrimary.copy(alpha = if (XPeachTheme.isDark) 0.36f else 0.24f)
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(RadiusTokens.Pill),
        border = BorderStroke(BorderTokens.Strong, borderColor),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = XPeachTheme.hudSurfaceColor,
            contentColor = XPeachTheme.readablePrimary
        ),
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.Xl,
            vertical = SpacingTokens.Regular
        ),
        modifier = modifier.defaultMinSize(
            minWidth = TouchTargetTokens.MinInteractive,
            minHeight = TouchTargetTokens.MinInteractive
        )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                modifier = Modifier.size(SizeTokens.IconMd)
            )
            Text(
                text = stringResource(R.string.cis_shell_course_sandbox_entry),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 宿主底部悬浮 Dock 显隐容器：软键盘弹出时自动收起，同时遵守减少动画模式。
 */
@Composable
fun CampusShellBottomDockHost(
    visible: Boolean,
    currentTab: PrimaryBottomTab,
    onSelectTab: (PrimaryBottomTab) -> Unit,
    modifier: Modifier = Modifier
) {
    ReducedAnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(MotionTokens.ToggleMs)) + slideInVertically(tween(MotionTokens.MediumMs)) { it },
        exit = fadeOut(tween(MotionTokens.FastMs)) + slideOutVertically(tween(MotionTokens.ToggleMs)) { it },
        label = "bottomDockVisibility",
        modifier = modifier
    ) {
        XPeachBottomDock(
            currentTab = currentTab,
            onSelectTab = onSelectTab
        )
    }
}

/**
 * App 宿主级全局浮层弹窗托管器（校医院与药房信息弹窗 + 启动版本更新弹窗）。
 */
@Composable
fun CampusShellOverlayHost(
    showMapHospitalPharmacyDialog: Boolean,
    onDismissMapHospitalPharmacyDialog: () -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    detectedUpdateRelease: GitHubReleaseInfo?,
    isDownloadingStartupApk: Boolean,
    startupDownloadProgress: Float,
    startupDownloadStatusText: String?,
    hasDownloadedApk: Boolean,
    onDismissUpdateDialog: () -> Unit,
    onConfirmUpdateAction: () -> Unit
) {
    if (showMapHospitalPharmacyDialog) {
        CampusHospitalPharmacyDialog(
            onDismiss = onDismissMapHospitalPharmacyDialog,
            onOpenUrl = { _, url -> onOpenExternalUrl(url) }
        )
    }

    if (detectedUpdateRelease != null) {
        CampusShellUpdateDialog(
            release = detectedUpdateRelease,
            isDownloading = isDownloadingStartupApk,
            downloadProgress = startupDownloadProgress,
            statusText = startupDownloadStatusText,
            hasDownloadedApk = hasDownloadedApk,
            onDismiss = onDismissUpdateDialog,
            onConfirm = onConfirmUpdateAction
        )
    }
}

/**
 * 启动 GitHub Release 更新提示弹窗（全 Token 化、支持 200% 字号与无障碍播报）。
 */
@Composable
fun CampusShellUpdateDialog(
    release: GitHubReleaseInfo,
    isDownloading: Boolean,
    downloadProgress: Float,
    statusText: String?,
    hasDownloadedApk: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val progressPercent = (downloadProgress.coerceIn(0f, 1f) * 100f).roundToInt()
    val progressA11y = stringResource(R.string.cis_shell_update_progress_a11y, progressPercent)

    XPeachAlertDialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        title = {
            Text(
                text = stringResource(R.string.cis_shell_update_dialog_title, release.tagName),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                Text(
                    text = stringResource(
                        R.string.cis_shell_update_version_transition,
                        release.currentVersionNormalized,
                        release.tagName
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = XPeachTheme.readablePrimary
                )
                Text(
                    text = stringResource(R.string.cis_shell_update_changelog_heading),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                XPeachWell(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = TouchTargetTokens.DialogMinWidth)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = release.changelog.ifBlank {
                            stringResource(R.string.cis_shell_update_changelog_fallback)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isDownloading || statusText != null) {
                    if (isDownloading) {
                        LinearProgressIndicator(
                            progress = { downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(SizeTokens.ProgressTrackDefault)
                                .clip(CircleShape)
                                .semantics { contentDescription = progressA11y }
                        )
                    }
                    statusText?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = when {
                    isDownloading -> stringResource(R.string.cis_shell_update_action_downloading)
                    hasDownloadedApk -> stringResource(R.string.cis_shell_update_action_install)
                    else -> stringResource(R.string.cis_shell_update_action_now)
                },
                enabled = !isDownloading,
                onClick = onConfirm
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_shell_update_action_later),
                enabled = !isDownloading,
                onClick = onDismiss
            )
        }
    )
}

/**
 * 宿主根路由过渡规格：支持减少动画模式即时切换。
 */
fun AnimatedContentTransitionScope<String>.campusRootTransitionSpec(
    reducedMotion: Boolean
): ContentTransform {
    if (reducedMotion) {
        return EnterTransition.None togetherWith ExitTransition.None using null
    }
    val isOpeningOverlay = targetState != "main_tabs" && targetState != "onboarding"
    val isClosingOverlay = initialState != "main_tabs" && initialState != "onboarding" &&
        (targetState == "main_tabs" || targetState == "onboarding")
    return when {
        isOpeningOverlay -> {
            (slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(MotionTokens.SlowMs, easing = FastOutSlowInEasing)
            ) { it / 6 } + fadeIn(tween(MotionTokens.MediumMs)) + scaleIn(
                initialScale = 0.96f,
                animationSpec = tween(MotionTokens.SlowMs, easing = FastOutSlowInEasing)
            )) togetherWith (slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
            ) { it / 10 } + fadeOut(tween(MotionTokens.FastMs)) + scaleOut(
                targetScale = 0.96f,
                animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
            ))
        }
        isClosingOverlay -> {
            (slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
            ) { it / 10 } + fadeIn(tween(MotionTokens.TrackMs)) + scaleIn(
                initialScale = 0.96f,
                animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
            )) togetherWith (slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
            ) { it / 6 } + fadeOut(tween(MotionTokens.FastMs)) + scaleOut(
                targetScale = 0.96f,
                animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
            ))
        }
        else -> {
            (fadeIn(tween(MotionTokens.MediumMs)) + scaleIn(
                initialScale = 0.97f,
                animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
            )) togetherWith fadeOut(tween(MotionTokens.ToggleMs))
        }
    }.using(SizeTransform(clip = false))
}

/**
 * 5 主 Tab 切换过渡规格：支持减少动画模式即时切换。
 */
fun AnimatedContentTransitionScope<PrimaryBottomTab>.campusTabTransitionSpec(
    reducedMotion: Boolean
): ContentTransform {
    if (reducedMotion) {
        return EnterTransition.None togetherWith ExitTransition.None using null
    }
    val direction = if (targetState.ordinal >= initialState.ordinal) {
        AnimatedContentTransitionScope.SlideDirection.Start
    } else {
        AnimatedContentTransitionScope.SlideDirection.End
    }
    return (slideIntoContainer(
        towards = direction,
        animationSpec = tween(MotionTokens.MediumMs, easing = FastOutSlowInEasing)
    ) { it / 12 } + fadeIn(animationSpec = tween(MotionTokens.TrackMs))) togetherWith
        (slideOutOfContainer(
            towards = direction,
            animationSpec = tween(MotionTokens.TrackMs, easing = FastOutSlowInEasing)
        ) { it / 14 } + fadeOut(animationSpec = tween(MotionTokens.FastMs)))
}
