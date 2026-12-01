package cn.edu.haut.campus.core.designsystem.tokens

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.using
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * 减少动画模式（Reduced Motion）全局 CompositionLocal。
 *
 * `HautCampusTheme` 默认读取系统 `Settings.Global.ANIMATOR_DURATION_SCALE == 0f`，
 * 并支持 `userReducedMotion` 显式覆写。开启后组件动效自动降级为即时切换/静态指示。
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * 全局动效设计 Token：时长、缩放系数、弹簧规格与减少动画降级助手。
 */
object MotionTokens {
    const val InstantMs: Int = 0
    const val FastMs: Int = 160
    const val ToggleMs: Int = 180
    const val TrackMs: Int = 200
    const val MediumMs: Int = 220
    const val SlowMs: Int = 320

    const val PressScaleCard: Float = 0.985f
    const val PressScaleCardM3: Float = 0.984f
    const val PressScaleCardLiquid: Float = 1.018f
    const val PressScalePill: Float = 0.955f
    const val PressScalePillLiquid: Float = 1.055f
    const val PressScaleIcon: Float = 0.92f
    const val PressScaleIconLiquid: Float = 1.08f
    const val ScaleRest: Float = 1.0f

    const val CardCornerDamping: Float = 0.80f
    const val CardCornerStiffness: Float = 420f
    const val CardPressDamping: Float = 0.72f
    const val CardPressStiffness: Float = 520f
    const val IconPressDamping: Float = 0.65f
    const val IconPressStiffness: Float = 560f
    const val PillPressDamping: Float = 0.68f
    const val PillPressStiffness: Float = 540f
    const val SegmentedThumbDamping: Float = 0.78f
    const val SegmentedThumbStiffness: Float = 420f
    const val SegmentedScaleDamping: Float = 0.65f
    const val SegmentedScaleStiffness: Float = 450f

    /** 减少动画模式下静态加载弧的固定可见进度（确保清晰可辨且无连续旋转刺激）。 */
    const val ReducedMotionStaticLoadingProgress: Float = 0.72f

    fun <T> snappySpring(): SpringSpec<T> = spring(
        dampingRatio = CardPressDamping,
        stiffness = Spring.StiffnessMediumLow
    )

    fun durationMs(baseMs: Int, reducedMotion: Boolean): Int =
        if (reducedMotion) InstantMs else baseMs.coerceAtLeast(InstantMs)

    fun <T> tweenOrSnap(
        durationMillis: Int,
        reducedMotion: Boolean,
        easing: Easing = FastOutSlowInEasing
    ): AnimationSpec<T> = if (reducedMotion) {
        snap()
    } else {
        tween(durationMillis = durationMillis.coerceAtLeast(InstantMs), easing = easing)
    }

    fun <T> springOrSnap(
        reducedMotion: Boolean,
        dampingRatio: Float = Spring.DampingRatioNoBouncy,
        stiffness: Float = Spring.StiffnessMedium
    ): AnimationSpec<T> = if (reducedMotion) {
        snap()
    } else {
        spring(dampingRatio = dampingRatio, stiffness = stiffness)
    }

    fun <T> specOrSnap(
        reducedMotion: Boolean,
        normalSpec: () -> AnimationSpec<T>
    ): AnimationSpec<T> = if (reducedMotion) snap() else normalSpec()

    /**
     * 安全读取 Android 系统动画缩放设置；当用户开启「移除动画」时返回 `true`。
     */
    fun isSystemReducedMotion(context: Context): Boolean = runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f
    }.getOrDefault(false)
}

/**
 * 减少动画感知的 Composable 动效规格入口：
 * 在 `LocalReducedMotion.current == true` 时自动将 `spring` / `tween` 退化为 `snap()`。
 */
object HautMotion {

    @Composable
    fun <T> tween(
        durationMillis: Int = MotionTokens.MediumMs,
        easing: Easing = FastOutSlowInEasing
    ): AnimationSpec<T> = MotionTokens.tweenOrSnap(
        durationMillis = durationMillis,
        reducedMotion = LocalReducedMotion.current,
        easing = easing
    )

    @Composable
    fun <T> spring(
        dampingRatio: Float = Spring.DampingRatioNoBouncy,
        stiffness: Float = Spring.StiffnessMedium
    ): AnimationSpec<T> = MotionTokens.springOrSnap(
        reducedMotion = LocalReducedMotion.current,
        dampingRatio = dampingRatio,
        stiffness = stiffness
    )

    fun <T> tween(
        reducedMotion: Boolean,
        durationMillis: Int = MotionTokens.MediumMs,
        easing: Easing = FastOutSlowInEasing
    ): AnimationSpec<T> = MotionTokens.tweenOrSnap(
        durationMillis = durationMillis,
        reducedMotion = reducedMotion,
        easing = easing
    )

    fun <T> spring(
        reducedMotion: Boolean,
        dampingRatio: Float = Spring.DampingRatioNoBouncy,
        stiffness: Float = Spring.StiffnessMedium
    ): AnimationSpec<T> = MotionTokens.springOrSnap(
        reducedMotion = reducedMotion,
        dampingRatio = dampingRatio,
        stiffness = stiffness
    )
}

/**
 * 减少动画感知的 [AnimatedVisibility]：当开启减少动画时自动降级为无过渡即时切换。
 */
@Composable
fun ReducedAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn(tween(MotionTokens.MediumMs)),
    exit: ExitTransition = fadeOut(tween(MotionTokens.FastMs)),
    label: String = "ReducedAnimatedVisibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    val reduced = LocalReducedMotion.current
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) EnterTransition.None else enter,
        exit = if (reduced) ExitTransition.None else exit,
        label = label,
        content = content
    )
}

/**
 * 减少动画感知的 [AnimatedContent]：当开启减少动画时自动降级为 `EnterTransition.None togetherWith ExitTransition.None`。
 */
@Composable
fun <S> ReducedAnimatedContent(
    targetState: S,
    modifier: Modifier = Modifier,
    transitionSpec: AnimatedContentTransitionScope<S>.() -> ContentTransform = {
        fadeIn(tween(MotionTokens.MediumMs)) togetherWith fadeOut(tween(MotionTokens.FastMs))
    },
    contentAlignment: Alignment = Alignment.TopStart,
    label: String = "ReducedAnimatedContent",
    contentKey: (targetState: S) -> Any? = { it },
    content: @Composable AnimatedContentScope.(targetState: S) -> Unit
) {
    val reduced = LocalReducedMotion.current
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = if (reduced) {
            { EnterTransition.None togetherWith ExitTransition.None using null }
        } else {
            transitionSpec
        },
        contentAlignment = contentAlignment,
        label = label,
        contentKey = contentKey,
        content = content
    )
}
