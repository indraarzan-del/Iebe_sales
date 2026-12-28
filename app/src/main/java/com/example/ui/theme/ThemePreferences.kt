package com.example.ui.theme

import android.content.Context

enum class ThemeMode(val label: String) {
    DARK("Gelap"),
    LIGHT("Terang");

    companion object {
        fun fromRaw(raw: String?): ThemeMode = when (raw?.uppercase()) {
            LIGHT.name -> LIGHT
            else -> DARK
        }
    }
}

object ThemePreferences {
    private const val PREFS_NAME = "iebe_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"

    fun load(context: Context): ThemeMode {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME_MODE, ThemeMode.DARK.name)
        return ThemeMode.fromRaw(raw)
    }

    fun save(context: Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
    }
}
