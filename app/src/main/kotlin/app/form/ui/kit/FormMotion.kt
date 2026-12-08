package app.form.ui.kit

import android.provider.Settings
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

object FormMotion {
    val EaseOutStrong: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    const val DURATION_PRESS_DOWN_MS = 100
    const val DURATION_PRESS_RELEASE_MS = 150
    const val DURATION_TOGGLE_MS = 160
    const val DURATION_ENTER_MS = 200
    const val DURATION_EXIT_MS = 140
    const val DURATION_SCORE_REVEAL_MS = 550

    fun pressSpec(reduceMotion: Boolean, pressed: Boolean): FiniteAnimationSpec<Float> = when {
        reduceMotion -> snap()
        pressed -> tween(DURATION_PRESS_DOWN_MS, easing = EaseOutStrong)
        else -> tween(DURATION_PRESS_RELEASE_MS, easing = EaseOutStrong)
    }

    fun directionalSlideSpec(
        reduceMotion: Boolean,
        forward: Boolean,
        slideDivisor: Int = 10,
    ): ContentTransform = if (reduceMotion) {
        fadeIn(tween(120)) togetherWith fadeOut(tween(100))
    } else {
        val enterOffset: (Int) -> Int = { if (forward) it / slideDivisor else -it / slideDivisor }
        val exitOffset: (Int) -> Int = { if (forward) -it / (slideDivisor + 4) else it / (slideDivisor + 4) }
        (fadeIn(tween(DURATION_ENTER_MS, easing = EaseOutStrong)) +
            slideInHorizontally(tween(DURATION_ENTER_MS, easing = EaseOutStrong), enterOffset)) togetherWith
            (fadeOut(tween(DURATION_EXIT_MS, easing = EaseOutStrong)) +
                slideOutHorizontally(tween(DURATION_EXIT_MS, easing = EaseOutStrong), exitOffset))
    }
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}
