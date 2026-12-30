package dev.cwd.accountpal.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import kotlinx.coroutines.delay

internal enum class DeferredContent { WAITING, PLACEHOLDER, VISIBLE }

@Composable
internal fun rememberDeferredContent(loading: Boolean): DeferredContent {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var content by rememberSaveable { mutableStateOf(DeferredContent.WAITING) }

    // Navigation 3 resumes this entry when the slide settles. Keep revealed content on Back.
    LaunchedEffect(lifecycle, loading) {
        if (loading) {
            content = DeferredContent.WAITING
            delay(300)
            lifecycle.withResumed { content = DeferredContent.PLACEHOLDER }
        } else {
            lifecycle.withResumed { content = DeferredContent.VISIBLE }
        }
    }
    return content
}

@Composable
internal fun DeferredContent.revealModifier(): Modifier {
    val opacity = animateFloatAsState(if (this == DeferredContent.VISIBLE) 1f else 0f, tween(120), label = "Detail content reveal")
    val fullyVisible by remember { derivedStateOf { opacity.value == 1f } }
    if (fullyVisible) return Modifier
    return Modifier.graphicsLayer { alpha = opacity.value }
}
