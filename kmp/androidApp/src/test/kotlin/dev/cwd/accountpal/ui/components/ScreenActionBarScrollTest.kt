package dev.cwd.accountpal.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScreenActionBarScrollTest {
    private val actions = ScreenActionBarScroll(threshold = 8f)

    private fun drag(y: Float) {
        val consumed = actions.onPostScroll(Offset(0f, y), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, consumed)
    }

    @Test
    fun smallReversalsDoNotToggleControls() {
        drag(-5f)
        assertTrue(actions.visible)
        drag(-3f)
        assertFalse(actions.visible)
        drag(4f)
        drag(-4f)
        drag(5f)
        assertFalse(actions.visible)
        drag(3f)
        assertTrue(actions.visible)
    }

    @Test
    fun separateDragsAndFlingDoNotAccumulate() = runBlocking {
        drag(-6f)
        assertEquals(Velocity.Zero, actions.onPreFling(Velocity.Zero))
        actions.onPostScroll(Offset(0f, -30f), Offset.Zero, NestedScrollSource.SideEffect)
        drag(-4f)
        assertTrue(actions.visible)
    }

    @Test
    fun overscrollWithoutListMovementKeepsControlsVisible() {
        actions.onPostScroll(Offset.Zero, Offset(0f, -50f), NestedScrollSource.UserInput)
        assertTrue(actions.visible)
    }
}
