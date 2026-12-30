package dev.cwd.accountpal

import androidx.compose.ui.test.junit4.ComposeTestRule

internal fun ComposeTestRule.withPausedClock(block: () -> Unit) {
    waitForIdle()
    mainClock.autoAdvance = false
    try {
        block()
    } finally {
        mainClock.autoAdvance = true
    }
}
