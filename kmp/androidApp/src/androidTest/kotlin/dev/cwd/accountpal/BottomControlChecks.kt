package dev.cwd.accountpal

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

internal fun SemanticsNodeInteractionsProvider.checkBottomControls(
    tab: SemanticsNodeInteraction?,
    vararg controls: SemanticsNodeInteraction,
    whileHidden: () -> Unit = {},
) {
    val list = onNode(hasScrollToIndexAction())
    val original = list.fetchSemanticsNode().boundsInRoot
    val navigation = tab?.fetchSemanticsNode()?.boundsInRoot
    val positions = controls.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
    for (position in positions) {
        assertTrue(position.top >= original.bottom)
        if (navigation != null) assertTrue(position.bottom <= navigation.top)
    }

    list.performTouchInput { swipeUp() }
    controls.forEach { it.assertDoesNotExist() }
    assertTrue(list.fetchSemanticsNode().boundsInRoot.bottom > original.bottom)
    assertEquals(navigation, tab?.fetchSemanticsNode()?.boundsInRoot)

    whileHidden()
    controls.forEach { it.assertDoesNotExist() }

    list.performTouchInput { swipeDown(startY = centerY, endY = centerY + height * 0.15f, durationMillis = 400) }
    assertEquals(positions, controls.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot })
    assertEquals(navigation, tab?.fetchSemanticsNode()?.boundsInRoot)
}
