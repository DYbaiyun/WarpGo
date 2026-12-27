package com.iknalos.warpgo

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

object ThemeManager {
    fun applySaved(context: Context) {
        AppCompatDelegate.setDefaultNightMode(nightMode(AppPrefs.theme(context)))
    }

    fun set(context: Context, value: String) {
        AppPrefs.setTheme(context, value)
        AppCompatDelegate.setDefaultNightMode(nightMode(value))
    }

    private fun nightMode(value: String): Int = when (value) {
        AppPrefs.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        AppPrefs.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }
}
