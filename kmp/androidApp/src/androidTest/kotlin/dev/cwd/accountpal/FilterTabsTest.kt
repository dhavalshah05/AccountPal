package dev.cwd.accountpal

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.ui.components.FilterTab
import dev.cwd.accountpal.ui.components.FilterTabs
import dev.cwd.accountpal.ui.theme.AccountPalTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

internal fun SemanticsNodeInteractionsProvider.onFilterTab(label: String, count: Int) =
    onNode(hasClickAction() and hasText(label) and hasText(count.toString()))

class FilterTabsTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun countsAreVisuallySeparateAndPartOfTheSameTab() {
        ui.setContent {
            AccountPalTheme(dark = true) {
                Box(Modifier.width(320.dp)) {
                    FilterTabs {
                        FilterTab("Credit", 12, true) {}
                        FilterTab("Debit", 0, false) {}
                        FilterTab("Settled", 123, false) {}
                    }
                }
            }
        }
        ui.onFilterTab("Credit", 12).assertIsSelected()
        checkGap("Credit", "12")
        checkGap("Debit", "0")
        checkGap("Settled", "123")
    }

    private fun checkGap(label: String, count: String) {
        val title = ui.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val badge = ui.onNodeWithText(count, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(badge.left > title.right || badge.top > title.bottom)
    }
}
