package dev.cwd.accountpal.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

internal val LocalTabMessages = staticCompositionLocalOf<SnackbarHostState?> { null }

@Composable
internal fun ScreenWithActionBar(
    listState: LazyListState,
    actions: (@Composable RowScope.() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (actions == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { content() }
        return
    }
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val scroll = rememberSaveable(
        listState, touchSlop,
        saver = Saver(
            save = { it.visible },
            restore = { ScreenActionBarScroll(touchSlop, initiallyVisible = it) },
        ),
    ) { ScreenActionBarScroll(touchSlop) }
    var screenHeight by remember { mutableIntStateOf(0) }
    // If hiding the bar removes all scroll range, the list snaps back to the top.
    val keepVisible by remember(listState) {
        derivedStateOf {
            // The saved position is available before the first layout computes canScrollBackward.
            val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            atTop || listState.layoutInfo.fitsWithin(screenHeight)
        }
    }
    Column(modifier.fillMaxSize().onSizeChanged { screenHeight = it.height }) {
        Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(scroll), contentAlignment = Alignment.TopCenter) {
            content()
        }
        LocalTabMessages.current?.let { SnackbarHost(it) }
        AnimatedVisibility(
            visible = scroll.visible || keepVisible,
            enter = expandVertically(tween(160), expandFrom = Alignment.Top),
            exit = shrinkVertically(tween(140), shrinkTowards = Alignment.Top),
        ) {
            ScreenActionBar(actions)
        }
    }
}

private fun LazyListLayoutInfo.fitsWithin(height: Int): Boolean {
    if (visibleItemsInfo.size != totalItemsCount) return false
    // Before the first measurement, keep the restored visibility.
    val first = visibleItemsInfo.firstOrNull() ?: return false
    val last = visibleItemsInfo.last()
    val contentHeight = last.offset + last.size - first.offset
    return beforeContentPadding + contentHeight + afterContentPadding <= height
}

@Composable
private fun ScreenActionBar(content: @Composable RowScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalDivider()
        Row(
            modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

internal class ScreenActionBarScroll(
    private val threshold: Float,
    initiallyVisible: Boolean = true,
) : NestedScrollConnection {
    var visible by mutableStateOf(initiallyVisible)
        private set
    private var distance = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Follow the user's drag, ignoring fling, overscroll and layout changes.
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        val movement = if (visible) -consumed.y else consumed.y
        distance = (distance + movement).coerceAtLeast(0f)
        if (distance >= threshold) {
            visible = !visible
            distance = 0f
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        distance = 0f
        return Velocity.Zero
    }
}
