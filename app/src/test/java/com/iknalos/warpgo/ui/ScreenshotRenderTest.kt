package com.iknalos.warpgo.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.Insets
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.RecyclerView
import com.iknalos.warpgo.AppPrefs
import com.iknalos.warpgo.MainActivity
import com.iknalos.warpgo.ThemeManager
import com.iknalos.warpgo.vpn.NodeRepository
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the real Activity with Robolectric's native Android graphics backend
 * (Skia + real Android resources). The output is not a hand-built mock page:
 * it is the application's own view tree after measure/layout/draw.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h804dp-xxhdpi")
class ScreenshotRenderTest {
    private val outDir: File
        get() {
            val local = File("build/screenshots").absoluteFile
            return local
        }

    @Before
    fun resetLocale() {
        runCatching { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }
        NodeRepository.load(RuntimeEnvironment.getApplication())
        NodeRepository.removeAllProviders(RuntimeEnvironment.getApplication())
    }

    private val fixture = """
    {"schema":"warpgo.nodes.v1","provider":{"id":"acme","name":"Acme VPN"},"nodes":[
      {"id":"ad-01","name":"Andorra-01","countryCode":"AD","regionCode":"AD-07","regionName":"Andorra la Vella","city":"Andorra la Vella","protocol":"wireguard","endpoint":"ad1.acme.example:51820","backupNodeIds":["ad-02"]},
      {"id":"ad-02","name":"Andorra-02","countryCode":"AD","regionCode":"07","city":"Andorra la Vella","protocol":"wireguard","endpoint":"ad2.acme.example:51820"},
      {"id":"af-01","name":"Kabul-01","countryCode":"AF","regionCode":"03","regionName":"Baghlan","city":"Pul-e Khumri","protocol":"masque-h3","endpoint":"af1.acme.example:443"}
    ]}
    """.trimIndent()

    @Test
    fun homeLight() = capture("home_light", page = 0, theme = AppPrefs.THEME_LIGHT)

    @Test
    fun homeDark() = capture("home_dark", page = 0, theme = AppPrefs.THEME_DARK)

    @Test
    fun nodesLight() = capture("nodes_light", page = 1, theme = AppPrefs.THEME_LIGHT, waitMs = 2200)

    @Test
    fun networkLight() = capture("network_light", page = 2, theme = AppPrefs.THEME_LIGHT)

    @Test
    fun settingsLight() = capture("settings_light", page = 3, theme = AppPrefs.THEME_LIGHT)

    @Test
    fun settingsDark() = capture("settings_dark", page = 3, theme = AppPrefs.THEME_DARK)

    @Test
    @Config(qualifiers = "zh-rCN-w360dp-h804dp-xxhdpi")
    fun homeChinese() = capture("home_zh_CN", page = 0, theme = AppPrefs.THEME_LIGHT)

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h804dp-xxhdpi")
    fun homeArabicRtl() = capture("home_ar_rtl", page = 0, theme = AppPrefs.THEME_LIGHT)

    @Test
    @Config(qualifiers = "de-w360dp-h804dp-xxhdpi")
    fun settingsGerman() = capture("settings_de", page = 3, theme = AppPrefs.THEME_LIGHT)

    @Test
    @Config(qualifiers = "ja-w360dp-h804dp-xxhdpi")
    fun nodesJapanese() = capture("nodes_ja", page = 1, theme = AppPrefs.THEME_LIGHT, waitMs = 2200)

    @Test
    fun nodesImportedSearch() {
        val app = RuntimeEnvironment.getApplication() as Context
        NodeRepository.importJson(app, fixture)
        capture("nodes_imported_search", page = 1, theme = AppPrefs.THEME_LIGHT, waitMs = 2200, search = "Andorra")
    }

    @Test
    fun expandedIsland() {
        val app = RuntimeEnvironment.getApplication() as Context
        AppPrefs.setTheme(app, AppPrefs.THEME_LIGHT)
        AppPrefs.setLastPage(app, 0)
        ThemeManager.set(app, AppPrefs.THEME_LIGHT)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        layoutRoot(activity, root)
        val island = findView(root, DynamicIslandView::class.java)
        island?.setExpanded(true, false)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        layoutRoot(activity, root)
        savePng(root, "island_expanded_light")
        controller.pause().stop().destroy()
    }

    private fun capture(name: String, page: Int, theme: String, waitMs: Long = 250, search: String? = null) {
        val app = RuntimeEnvironment.getApplication() as Context
        AppPrefs.setTheme(app, theme)
        AppPrefs.setLastPage(app, page)
        ThemeManager.set(app, theme)
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        val root = content.getChildAt(0)

        val dm = activity.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        // Simulate status/navigation bar insets, matching the real edge-to-edge layout.
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, px(activity, 24), 0, px(activity, 24)))
            .build()
        ViewCompat.dispatchApplyWindowInsets(root, insets)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        if (waitMs > 0) {
            Thread.sleep(waitMs)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
        if (search != null) {
            val edit = findView(root, EditText::class.java)
            edit?.setText(search)
            Thread.sleep(450)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
        // Let pending fragment transactions/animations settle.
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        layoutRoot(activity, root)
        savePng(root, name)
        controller.pause().stop().destroy()
    }

    private fun layoutRoot(activity: android.app.Activity, root: View) {
        val dm = activity.resources.displayMetrics
        val w = dm.widthPixels
        val h = dm.heightPixels
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.systemBars(), Insets.of(0, px(activity, 24), 0, px(activity, 24)))
            .build()
        ViewCompat.dispatchApplyWindowInsets(root, insets)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
    }

    private fun savePng(root: View, name: String) {
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        root.draw(canvas)
        outDir.mkdirs()
        File(outDir, "$name.png").outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun <T : View> findView(root: View, type: Class<T>): T? {
        if (type.isInstance(root)) return root as T
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) findView(root.getChildAt(i), type)?.let { return it }
        }
        return null
    }

    private fun px(context: Context, dp: Int): Int = (dp * context.resources.displayMetrics.density + 0.5f).toInt()
}
