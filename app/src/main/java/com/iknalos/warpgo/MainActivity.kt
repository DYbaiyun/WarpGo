package com.iknalos.warpgo

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.iknalos.warpgo.core.TunnelController
import com.iknalos.warpgo.ui.BottomNavView
import com.iknalos.warpgo.ui.DynamicIslandView
import com.iknalos.warpgo.ui.IslandState
import com.iknalos.warpgo.ui.LiquidBackgroundView
import com.iknalos.warpgo.ui.Palette
import com.iknalos.warpgo.ui.dp
import com.iknalos.warpgo.ui.home.HomeFragment
import com.iknalos.warpgo.ui.network.NetworkFragment
import com.iknalos.warpgo.ui.nodes.NodesFragment
import com.iknalos.warpgo.ui.settings.SettingsFragment
import com.iknalos.warpgo.vpn.NodeSwitchController
import com.iknalos.warpgo.vpn.ProviderRegistry
import com.iknalos.warpgo.vpn.VpnNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var pageContainer: FrameLayout
    private lateinit var island: DynamicIslandView
    private lateinit var nav: BottomNavView
    private var selectedPage = 0
    private var pendingVpnAction: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())
    private var pulsing = false

    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val action = pendingVpnAction
        pendingVpnAction = null
        if (result.resultCode == RESULT_OK && action != null) {
            action()
        } else {
            Toast.makeText(this, R.string.vpn_permission_required, Toast.LENGTH_LONG).show()
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!pulsing) return
            TunnelController.refresh(applicationContext)
            updateChrome()
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        selectedPage = savedInstanceState?.getInt(KEY_PAGE, AppPrefs.lastPage(this))
            ?: AppPrefs.lastPage(this)
        if (selectedPage !in 0..3) selectedPage = 0

        setContentView(buildContent())
        val p = Palette(this)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !p.dark
        controller.isAppearanceLightNavigationBars = !p.dark
        setupFragments()
        nav.setSelected(selectedPage, false)
        window.decorView.layoutDirection = resources.configuration.layoutDirection

        ShortcutHelper.ensurePinned(this)

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { ProviderRegistry.load(applicationContext) }
            }
        }
        lifecycleScope.launch { UpdateRepository.check(manual = false) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (selectedPage != 0) showPage(0) else finish()
            }
        })
    }

    private fun buildContent(): View {
        val root = FrameLayout(this)
        root.addView(LiquidBackgroundView(this), FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        pageContainer = FrameLayout(this).apply { id = R.id.page_container }
        root.addView(pageContainer, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))

        island = DynamicIslandView(this)
        root.addView(island, FrameLayout.LayoutParams(dp(242), dp(48), Gravity.TOP or Gravity.CENTER_HORIZONTAL))

        nav = BottomNavView(this).apply {
            onSelected = { index -> showPage(index) }
        }
        root.addView(nav, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(68), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            marginStart = dp(14)
            marginEnd = dp(14)
            bottomMargin = dp(12)
        })

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            val top = bars.top + dp(66)
            val bottom = if (ime > 0) ime + dp(8) else bars.bottom + dp(94)
            pageContainer.setPadding(0, top, 0, bottom)

            val islandLp = island.layoutParams as FrameLayout.LayoutParams
            islandLp.topMargin = bars.top + dp(8)
            island.layoutParams = islandLp
            val screen = resources.displayMetrics.widthPixels
            island.setWidths(
                minOf(screen - dp(48), dp(260)).coerceAtLeast(dp(190)),
                (screen - dp(32)).coerceAtLeast(dp(240)),
            )

            val navLp = nav.layoutParams as FrameLayout.LayoutParams
            navLp.bottomMargin = bars.bottom + dp(12)
            nav.layoutParams = navLp
            nav.visibility = if (ime > 0) View.INVISIBLE else View.VISIBLE
            insets
        }
        ViewCompat.requestApplyInsets(root)
        return root
    }

    private fun setupFragments() {
        val fm = supportFragmentManager
        val tx = fm.beginTransaction().setReorderingAllowed(true)
        TAGS.forEachIndexed { index, tag ->
            var fragment = fm.findFragmentByTag(tag)
            if (fragment == null) {
                fragment = when (index) {
                    0 -> HomeFragment()
                    1 -> NodesFragment()
                    2 -> NetworkFragment()
                    else -> SettingsFragment()
                }
                tx.add(R.id.page_container, fragment, tag)
            }
            if (index == selectedPage) tx.show(fragment) else tx.hide(fragment)
        }
        tx.commitNow()
    }

    fun showPage(index: Int) {
        if (index !in 0..3) return
        if (index == selectedPage) {
            refreshPage(index)
            return
        }
        val fm = supportFragmentManager
        val current = fm.findFragmentByTag(TAGS[selectedPage])
        val target = fm.findFragmentByTag(TAGS[index])
        if (target != null) {
            fm.beginTransaction()
                .setReorderingAllowed(true)
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                .hide(current ?: return)
                .show(target)
                .commit()
        }
        selectedPage = index
        nav.setSelected(index, true)
        AppPrefs.setLastPage(this, index)
        refreshPage(index)
    }

    private fun refreshPage(index: Int) {
        val tag = TAGS.getOrNull(index) ?: return
        val fragment = supportFragmentManager.findFragmentByTag(tag) ?: return
        handler.post {
            when (fragment) {
                is HomeFragment -> fragment.refreshData()
                is SettingsFragment -> fragment.refreshData()
                is NodesFragment -> fragment.refreshData()
            }
        }
    }

    fun showFavorites() {
        showPage(1)
        handler.post {
            (supportFragmentManager.findFragmentByTag(TAG_NODES) as? NodesFragment)?.showFavoritesFilter()
        }
    }

    fun openNodeImport() {
        showPage(1)
        handler.post {
            (supportFragmentManager.findFragmentByTag(TAG_NODES) as? NodesFragment)?.launchImport()
        }
    }

    fun toggleTunnel() {
        if (pendingVpnAction != null) return
        val s = TunnelController.snapshot
        if (s.busy || s.testing) {
            Toast.makeText(this, R.string.network_busy, Toast.LENGTH_SHORT).show()
            return
        }
        val running = runCatching { WarpManager.stats().running }.getOrDefault(false)
        if (running) {
            TunnelController.disconnect(applicationContext)
            return
        }
        if (s.phase == TunnelController.Phase.CONNECTING && !s.running) return
        startSelectedMode()
    }

    /** The built-in WARP row always means Auto; geographic nodes are separate. */
    fun toggleBuiltInWarp() {
        if (pendingVpnAction != null) return
        val running = runCatching { WarpManager.stats().running }.getOrDefault(false)
        if (running) {
            TunnelController.disconnect(applicationContext)
        } else {
            requestTunnel(null)
        }
    }

    private fun startSelectedMode() {
        requestTunnel(AppPrefs.selectedMode(this))
    }

    private fun requestTunnel(mode: Mode?) {
        val action = {
            val started = if (mode == null) TunnelController.startAuto(applicationContext)
            else TunnelController.connectMode(applicationContext, mode)
            if (!started) Toast.makeText(this, R.string.network_busy, Toast.LENGTH_SHORT).show()
        }
        withVpnPermission(action)
    }

    fun requestNodeSwitch(node: VpnNode) {
        if (!ProviderRegistry.canSwitch(node)) {
            Toast.makeText(this, R.string.nodes_provider_switch_unsupported, Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.nodes_detail_confirm_title)
            .setMessage(R.string.nodes_detail_switch_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.nodes_switch_confirm) { _, _ ->
                withVpnPermission { performNodeSwitch(node) }
            }
            .show()
    }

    private fun performNodeSwitch(node: VpnNode) {
        Toast.makeText(this, R.string.island_switching, Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val result = NodeSwitchController.switcher.switchTo(
                applicationContext, node, AppPrefs.autoFailover(applicationContext),
            )
            val shownNode = result.nodeId?.let { id -> com.iknalos.warpgo.vpn.NodeRepository.node(id)?.name ?: node.name } ?: node.name
            if (result.ok) {
                Toast.makeText(this@MainActivity, getString(R.string.nodes_switch_success, shownNode), Toast.LENGTH_LONG).show()
            } else {
                val suffix = result.message?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                Toast.makeText(this@MainActivity, getString(R.string.nodes_switch_failed, suffix), Toast.LENGTH_LONG).show()
            }
            refreshPage(selectedPage)
            TunnelController.refresh(applicationContext)
            updateChrome()
        }
    }

    private fun withVpnPermission(action: () -> Unit) {
        if (pendingVpnAction != null) return
        try {
            val prepare = VpnService.prepare(this)
            if (prepare == null) action() else {
                pendingVpnAction = action
                vpnPermission.launch(prepare)
            }
        } catch (e: Exception) {
            Toast.makeText(this, getString(R.string.warp_error, e.message ?: e.toString()), Toast.LENGTH_LONG).show()
        }
    }

    private fun updateChrome() {
        val s = TunnelController.snapshot
        val ctx = this
        val isAuto = (s.mode ?: AppPrefs.selectedMode(ctx)) == null
        val mode = s.mode ?: AppPrefs.selectedMode(ctx)
        val modeLabel = if (mode == null) getString(R.string.mode_auto_label) else getString(mode.titleRes)
        val node = if (isAuto) getString(R.string.home_node_auto) else "Cloudflare WARP · $modeLabel"
        val status: String
        val tone: Int
        val p = Palette(ctx)
        when {
            s.testing || s.phase == TunnelController.Phase.TESTING -> {
                status = getString(R.string.island_testing); tone = p.accent
            }
            s.phase == TunnelController.Phase.CONNECTED -> {
                status = getString(R.string.island_connected); tone = p.success
            }
            s.phase == TunnelController.Phase.DEGRADED -> {
                status = getString(R.string.island_degraded); tone = p.warning
            }
            s.phase == TunnelController.Phase.FAILED || s.noRouteFound -> {
                status = getString(R.string.island_failed); tone = p.danger
            }
            s.phase == TunnelController.Phase.CONNECTING -> {
                status = getString(R.string.island_connecting); tone = p.accent
            }
            s.phase == TunnelController.Phase.SWITCHING -> {
                status = getString(R.string.island_switching); tone = p.accent
            }
            else -> {
                status = getString(R.string.island_disconnected); tone = p.textSecondary
            }
        }
        val traffic = if (s.running) {
            getString(R.string.home_traffic_live, bytes(s.rx), bytes(s.tx))
        } else {
            getString(R.string.home_traffic_off)
        }
        island.update(IslandState(status, node, getString(R.string.home_location_auto), traffic, tone))
    }

    private fun bytes(n: Long): String = when {
        n >= 1L shl 30 -> "%.1f GB".format(n / (1L shl 30).toDouble())
        n >= 1L shl 20 -> "%.1f MB".format(n / (1L shl 20).toDouble())
        n >= 1L shl 10 -> "%.0f KB".format(n / (1L shl 10).toDouble())
        else -> "$n B"
    }

    override fun onResume() {
        super.onResume()
        pulsing = true
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        pulsing = false
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_PAGE, selectedPage)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val KEY_PAGE = "selected_page"
        private const val TAG_HOME = "page_home"
        private const val TAG_NODES = "page_nodes"
        private const val TAG_NETWORK = "page_network"
        private const val TAG_SETTINGS = "page_settings"
        private val TAGS = arrayOf(TAG_HOME, TAG_NODES, TAG_NETWORK, TAG_SETTINGS)
    }
}
