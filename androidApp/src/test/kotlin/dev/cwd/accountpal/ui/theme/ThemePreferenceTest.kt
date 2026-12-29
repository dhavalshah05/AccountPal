package dev.cwd.accountpal.ui.theme

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemePreferenceTest {
    @Test
    fun systemAndMissingOrUnknownPreferencesFollowTheDevice() {
        for (preference in listOf("System", null, "unknown")) {
            assertFalse(useDarkTheme(preference, systemDark = false))
            assertTrue(useDarkTheme(preference, systemDark = true))
        }
    }

    @Test
    fun savedLightOverridesDarkSystem() {
        assertFalse(useDarkTheme("Light", systemDark = true))
    }

    @Test
    fun savedDarkOverridesLightSystem() {
        assertTrue(useDarkTheme("Dark", systemDark = false))
    }
}
