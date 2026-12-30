package dev.cwd.accountpal.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

internal enum class ThemePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    fun useDarkTheme(systemDark: Boolean) = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> systemDark
    }

    companion object {
        fun fromStored(value: String?) = entries.firstOrNull { it.label == value } ?: SYSTEM
    }
}

internal class Appearance(context: Context) {
    private val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    var selected by mutableStateOf(ThemePreference.fromStored(preferences.getString("theme", null)))
        private set

    fun select(preference: ThemePreference) {
        selected = preference
        preferences.edit { putString("theme", preference.label) }
    }
}
