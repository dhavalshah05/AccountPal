package dev.cwd.accountpal.ui.theme

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemePreferenceTest {
    @Test
    fun systemAndMissingOrUnknownPreferencesFollowTheDevice() {
        for (preference in listOf("System", null, "unknown")) {
            assertFalse(ThemePreference.fromStored(preference).useDarkTheme(systemDark = false))
            assertTrue(ThemePreference.fromStored(preference).useDarkTheme(systemDark = true))
        }
    }

    @Test
    fun savedLightOverridesDarkSystem() {
        assertFalse(ThemePreference.fromStored("Light").useDarkTheme(systemDark = true))
    }

    @Test
    fun savedDarkOverridesLightSystem() {
        assertTrue(ThemePreference.fromStored("Dark").useDarkTheme(systemDark = false))
    }
}
