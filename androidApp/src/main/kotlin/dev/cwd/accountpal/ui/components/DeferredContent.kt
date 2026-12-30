package dev.cwd.accountpal.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
