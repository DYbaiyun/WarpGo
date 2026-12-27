package com.iknalos.warpgo.ui

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.iknalos.warpgo.AppPrefs
import com.iknalos.warpgo.MainActivity
import com.iknalos.warpgo.R
import com.iknalos.warpgo.ThemeManager
import com.iknalos.warpgo.vpn.NodeRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h804dp-xxhdpi")
class UiPreferencesTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun reset() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        NodeRepository.load(app)
        NodeRepository.removeAllProviders(app)
        AppPrefs.setTheme(app, AppPrefs.THEME_SYSTEM)
        ThemeManager.set(app, AppPrefs.THEME_SYSTEM)
    }

    @After
    fun cleanup() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        AppPrefs.setTheme(app, AppPrefs.THEME_SYSTEM)
        ThemeManager.set(app, AppPrefs.THEME_SYSTEM)
    }

    @Test
    @Config(sdk = [32])
    fun appCompatLanguageSwitchChangesTheRunningActivityResources() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ja"))
        assertEquals("ja", AppCompatDelegate.getApplicationLocales().toLanguageTags())
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertEquals("設定", activity.getString(R.string.page_settings))
        assertEquals("ホーム", activity.getString(R.string.nav_home))
        controller.pause().stop().destroy()
    }

    @Test
    fun darkThemeChoicePersistsAndChangesUiMode() {
        AppPrefs.setTheme(app, AppPrefs.THEME_DARK)
        ThemeManager.set(app, AppPrefs.THEME_DARK)
        assertEquals(AppPrefs.THEME_DARK, AppPrefs.theme(app))
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        assertEquals(Configuration.UI_MODE_NIGHT_YES, night)
        controller.pause().stop().destroy()
    }
}
