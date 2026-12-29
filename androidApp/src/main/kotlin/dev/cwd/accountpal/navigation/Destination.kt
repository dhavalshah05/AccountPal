package dev.cwd.accountpal.navigation

import androidx.navigation3.runtime.NavKey

internal sealed interface Destination : NavKey {
    data object Tabs : Destination
    data object Profile : Destination
}
