package app.aaps.kusi.calmhome.ui

import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * Motion and the reading aids of Calm home (facts compact, FINAL_SPEC §4.3): the phone's "Remove animations"
 * (ANIMATOR_DURATION_SCALE 0) makes every reveal instant with no fade; TalkBack (touch exploration) turns the auto-fold
 * off; the auto-fold honours "Time to take action" (getRecommendedTimeoutMillis). Read by the screen and provided to
 * all of it ([rememberCalmMotion]); tests set them with [LocalCalmMotion].
 */
@Immutable
data class CalmMotion(
    /** the phone's animator scale is 0: instant, no fade */
    val reduced: Boolean = false,
    /** TalkBack or another touch-exploration service is on: no auto-fold */
    val touchExploration: Boolean = false,
    /** the phone's recommended time for [base] ms of content with controls, null = the base time */
    val recommendedMs: ((Long) -> Long)? = null
) {

    /** [ms] as a tween with [easing], or a snap when reduced */
    fun <T> tween(ms: Int, easing: Easing = LinearEasing, delay: Int = 0): FiniteAnimationSpec<T> =
        if (reduced) snap() else tween(ms, delay, easing)

    /** The recommended time for [base] ms (FLAG_CONTENT_TEXT or FLAG_CONTENT_CONTROLS) */
    fun recommended(base: Long): Long = recommendedMs?.invoke(base) ?: base

    companion object {

        /** EaseOutCubic (the card grows), EaseInCubic (it folds) */
        val EASE_OUT_CUBIC: Easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
        val EASE_IN_CUBIC: Easing = CubicBezierEasing(0.32f, 0f, 0.67f, 0f)

        /** The card grows (§4.3) */
        const val GROW_MS = 180

        /** The card folds */
        const val FOLD_MS = 150

        /** The pill's tint to lit; the card's content fades in after [CONTENT_DELAY_MS] */
        const val TINT_MS = 120
        const val CONTENT_DELAY_MS = 60
        const val CONTENT_OUT_MS = 100

        /** Read from the phone: the animator scale, touch exploration and the recommended timeout */
        fun of(context: Context): CalmMotion {
            val scale = try {
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            } catch (_: Exception) {
                1f
            }
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            return CalmMotion(
                reduced = scale == 0f,
                touchExploration = am?.isTouchExplorationEnabled == true,
                recommendedMs = am?.let { m ->
                    { base: Long ->
                        m.getRecommendedTimeoutMillis(
                            base.toInt(), AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS
                        ).toLong()
                    }
                }
            )
        }
    }
}

/** null = read from the phone ([rememberCalmMotion]); tests provide their own */
val LocalCalmMotion = compositionLocalOf<CalmMotion?> { null }

/**
 * The motion settings for this screen: [LocalCalmMotion] when provided, else read from the phone. Review 1610 F4: the
 * screen reads them once and provides them to everything in it ([LocalCalmMotion]); they are read again when the app
 * comes back (the animator scale or "Time to take action" changed in the phone's settings) and when TalkBack turns on
 * or off (touch exploration), so the auto-fold follows without a restart.
 */
@Composable
fun rememberCalmMotion(): CalmMotion {
    LocalCalmMotion.current?.let { return it }
    val context = LocalContext.current
    var motion by remember(context) { mutableStateOf(CalmMotion.of(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { motion = CalmMotion.of(context) }
    DisposableEffect(context) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { motion = CalmMotion.of(context) }
        am?.addTouchExplorationStateChangeListener(listener)
        onDispose { am?.removeTouchExplorationStateChangeListener(listener) }
    }
    return motion
}
