package com.iknalos.warpgo

import android.content.Context

/** Small, non-secret preferences. WARP accounts stay in the original "warp_reg" store. */
object AppPrefs {
    private const val APP = "app_settings"
    private const val UI = "ui"
    private const val NODES = "node_settings"

    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    const val THEME_SYSTEM = "system"

    private fun app(ctx: Context) = ctx.applicationContext.getSharedPreferences(APP, Context.MODE_PRIVATE)
    private fun ui(ctx: Context) = ctx.applicationContext.getSharedPreferences(UI, Context.MODE_PRIVATE)
    private fun nodes(ctx: Context) = ctx.applicationContext.getSharedPreferences(NODES, Context.MODE_PRIVATE)

    fun selectedMode(ctx: Context): Mode? = Mode.fromId(ui(ctx).getString("mode", "auto"))
    fun setSelectedMode(ctx: Context, mode: Mode?) {
        ui(ctx).edit().putString("mode", mode?.id ?: "auto").apply()
    }

    fun theme(ctx: Context): String = app(ctx).getString("theme", THEME_SYSTEM) ?: THEME_SYSTEM
    fun setTheme(ctx: Context, value: String) {
        app(ctx).edit().putString("theme", value).apply()
    }

    fun autoFailover(ctx: Context): Boolean = nodes(ctx).getBoolean("auto_failover", false)
    fun setAutoFailover(ctx: Context, value: Boolean) {
        nodes(ctx).edit().putBoolean("auto_failover", value).apply()
    }

    fun lastPage(ctx: Context): Int = ui(ctx).getInt("page", 0)
    fun setLastPage(ctx: Context, page: Int) {
        ui(ctx).edit().putInt("page", page).apply()
    }
}
