package com.iknalos.warpgo.ui

import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import com.iknalos.warpgo.AppPrefs
import com.iknalos.warpgo.MainActivity
import com.iknalos.warpgo.ThemeManager
import com.iknalos.warpgo.ui.nodes.NodesFragment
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h804dp-xxhdpi")
class NodesInteractionTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Before
    fun setup() {
        runCatching { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }
        NodeRepository.load(app)
        NodeRepository.removeAllProviders(app)
        NodeRepository.importJson(app, catalog)
        AppPrefs.setTheme(app, AppPrefs.THEME_LIGHT)
        AppPrefs.setLastPage(app, 1)
        ThemeManager.set(app, AppPrefs.THEME_LIGHT)
    }

    @After
    fun teardown() {
        NodeRepository.removeAllProviders(app)
    }

    private val catalog = """
    {"schema":"warpgo.nodes.v1","provider":{"id":"acme","name":"Acme VPN"},"nodes":[
      {"id":"ad-01","name":"Andorra-01","countryCode":"AD","regionCode":"AD-07","regionName":"Andorra la Vella","city":"Andorra la Vella","protocol":"wireguard","endpoint":"ad1.acme.example:51820","backupNodeIds":["ad-02"]},
      {"id":"ad-02","name":"Andorra-02","countryCode":"AD","regionCode":"07","city":"Andorra la Vella","protocol":"wireguard","endpoint":"ad2.acme.example:51820"}
    ]}
    """.trimIndent()

    @Test
    fun countryRegionCityNodeExpansionIsLazyAndReversible() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        layout(activity)
        Thread.sleep(2200)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val fragment = activity.supportFragmentManager.findFragmentByTag("page_nodes") as NodesFragment
        val recycler = findView(activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0), RecyclerView::class.java)!!
        val adapter = recycler.adapter!!
        val base = adapter.itemCount
        assertTrue(base > 200) // 252-country catalog + built-in WARP row

        fragment.toggleCountry("AD")
        val afterCountry = adapter.itemCount
        assertTrue(afterCountry > base) // two real AD regions
        fragment.toggleRegion("AD", "07")
        val afterRegion = adapter.itemCount
        assertTrue(afterRegion > afterCountry) // Adorra la Vella city row
        fragment.toggleCity("AD", "07", "Andorra la Vella")
        val afterCity = adapter.itemCount
        assertTrue(afterCity > afterRegion) // two imported nodes

        fragment.toggleCity("AD", "07", "Andorra la Vella")
        fragment.toggleRegion("AD", "07")
        fragment.toggleCountry("AD")
        assertEquals(base, adapter.itemCount)
        controller.pause().stop().destroy()
    }

    @Test
    fun searchByNodeNameFindsOnlyMatchingNodeRow() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        layout(activity)
        Thread.sleep(2200)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        val edit = findView(root, EditText::class.java)!!
        edit.setText("Andorra-01")
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        val recycler = findView(root, RecyclerView::class.java)!!
        assertEquals(1, recycler.adapter!!.itemCount)
        controller.pause().stop().destroy()
    }

    private fun layout(activity: FragmentActivity) {
        val dm = activity.resources.displayMetrics
        val root = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, dm.widthPixels, dm.heightPixels)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun <T : View> findView(root: View, type: Class<T>): T? {
        if (type.isInstance(root)) return root as T
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) findView(root.getChildAt(i), type)?.let { return it }
        }
        return null
    }
}
