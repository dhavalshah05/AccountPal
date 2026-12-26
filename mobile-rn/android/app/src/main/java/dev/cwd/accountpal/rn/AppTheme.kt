package dev.cwd.accountpal.rn

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

class AppTheme(context: Context) {
    private val preferences = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    fun preference(): String = preferences.getString("theme", null) ?: "System"

    fun save(preference: String) {
        preferences.edit().putString("theme", preference).apply()
        applyPreference()
    }

    fun applyPreference() {
        val mode = when (preference()) {
            "Light" -> AppCompatDelegate.MODE_NIGHT_NO
            "Dark" -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }
}
