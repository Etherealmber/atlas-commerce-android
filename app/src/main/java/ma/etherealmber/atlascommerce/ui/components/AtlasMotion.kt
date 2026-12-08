package ma.etherealmber.atlascommerce.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * A small, app-wide motion language for Atlas. Spatial changes use interruptible springs;
 * fades and colour changes use short, non-overshooting effects. Business screens use a calm
 * spring rather than the highly bouncy expressive preset. Every preset snaps when the user has
 * disabled animation in Atlas settings or in Android accessibility settings.
 */
internal object AtlasMotion {
    fun <T> interaction(enabled: Boolean): FiniteAnimationSpec<T> =
        spatial(enabled = enabled, dampingRatio = 0.86f, stiffness = 620f)

    fun <T> navigation(enabled: Boolean): FiniteAnimationSpec<T> =
        spatial(enabled = enabled, dampingRatio = 0.92f, stiffness = 460f)

    fun <T> emphasis(enabled: Boolean): FiniteAnimationSpec<T> =
        spatial(enabled = enabled, dampingRatio = 0.84f, stiffness = 360f)

    fun <T> effects(enabled: Boolean, durationMillis: Int = 180): FiniteAnimationSpec<T> =
        tween(
            durationMillis = if (enabled) durationMillis.coerceAtLeast(0) else 0,
            easing = FastOutSlowInEasing,
        )

    private fun <T> spatial(
        enabled: Boolean,
        dampingRatio: Float,
        stiffness: Float,
    ): FiniteAnimationSpec<T> = if (enabled) {
        spring(dampingRatio = dampingRatio, stiffness = stiffness)
    } else {
        tween(durationMillis = 0)
    }
}
