package dev.cwd.accountpal.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

private val slideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

// The screen underneath moves just a fraction of the foreground screen's distance.
private fun backgroundOffset(distance: Int) = (distance * 0.16f).roundToInt()

internal fun AnimatedContentTransitionScope<*>.slideForward(): ContentTransform {
    val motion = tween<IntOffset>(durationMillis = 210, easing = slideEasing)
    return slideIntoContainer(SlideDirection.Start, motion) togetherWith
        slideOutOfContainer(SlideDirection.Start, motion, ::backgroundOffset)
}

internal fun AnimatedContentTransitionScope<*>.slideBack(): ContentTransform {
    val motion = tween<IntOffset>(durationMillis = 180, easing = slideEasing)
    return slideIntoContainer(SlideDirection.End, motion, ::backgroundOffset) togetherWith
        slideOutOfContainer(SlideDirection.End, motion)
}
