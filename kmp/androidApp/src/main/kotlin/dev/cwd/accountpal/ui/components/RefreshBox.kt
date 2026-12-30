package dev.cwd.accountpal.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val pull = rememberPullToRefreshState()
    val haptics = LocalAppHaptics.current
    LaunchedEffect(pull, isRefreshing, haptics) {
        if (isRefreshing) return@LaunchedEffect
        var armed = pull.distanceFraction == 0f
        snapshotFlow { pull.distanceFraction }.collect { distance ->
            if (distance == 0f) armed = true
            if (armed && distance >= 1f && !pull.isAnimating) {
                armed = false
                haptics.gestureThreshold()
            }
        }
    }
    PullToRefreshBox(isRefreshing, onRefresh, state = pull, content = content)
}
