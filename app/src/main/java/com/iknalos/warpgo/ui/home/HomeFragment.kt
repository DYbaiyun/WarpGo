package com.iknalos.warpgo.ui.home

import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.iknalos.warpgo.AppPrefs
import com.iknalos.warpgo.Mode
import com.iknalos.warpgo.R
import com.iknalos.warpgo.core.TunnelController
import com.iknalos.warpgo.ui.ButtonVariant
import com.iknalos.warpgo.ui.ConnectionOrbView
import com.iknalos.warpgo.ui.DynamicIslandView
import com.iknalos.warpgo.ui.GlassButton
import com.iknalos.warpgo.ui.GlassCardView
import com.iknalos.warpgo.MainActivity
import com.iknalos.warpgo.ui.OrbState
import com.iknalos.warpgo.ui.Palette
import com.iknalos.warpgo.ui.color
import com.iknalos.warpgo.ui.dp
import com.iknalos.warpgo.ui.glassRow
import com.iknalos.warpgo.ui.pillLabel
import com.iknalos.warpgo.ui.textView
import com.iknalos.warpgo.vpn.NodeRepository
import com.iknalos.warpgo.vpn.ProviderRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeFragment : Fragment(), TunnelController.Listener {
    private var orb: ConnectionOrbView? = null
    private var toggle: GlassButton? = null
    private var status: TextView? = null
    private var detail: TextView? = null
    private var permissionHint: TextView? = null
    private var protocolPill: TextView? = null
    private var locationValue: TextView? = null
    private var nodeValue: TextView? = null
    private var protocolValue: TextView? = null
    private var trafficValue: TextView? = null
    private var nodesRowSub: TextView? = null
    private var routeModeLabel: TextView? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        val p = Palette(context)
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(20), context.dp(2), context.dp(20), context.dp(16))
        }
        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(header(p, context))

        // Hero connection card
        val hero = GlassCardView(context, radiusDp = 34f, strong = true)
        hero.setPadding(context.dp(18), context.dp(20), context.dp(18), context.dp(18))
        val heroLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        heroLp.topMargin = context.dp(18)
        root.addView(hero, heroLp)

        val orb = ConnectionOrbView(context).also { this.orb = it }
        orb.setOrbState(OrbState.DISCONNECTED, context.getString(R.string.home_status_disconnected))
        orb.setOnClickListener { (activity as? MainActivity)?.toggleTunnel() }
        hero.addView(orb, LinearLayout.LayoutParams(context.dp(170), context.dp(170)).apply { gravity = Gravity.CENTER_HORIZONTAL })

        val status = context.textView("", 22f, p.textPrimary, bold = true).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(0, context.dp(10), 0, 0)
        }.also { this.status = it }
        hero.addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val detail = context.textView("", 12.5f, p.textSecondary).apply {
            gravity = Gravity.CENTER
            maxLines = 3
            setLineSpacing(0f, 1.08f)
            setPadding(context.dp(4), context.dp(6), context.dp(4), 0)
        }.also { this.detail = it }
        hero.addView(detail, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val toggle = GlassButton(context, variant = ButtonVariant.PRIMARY).also { this.toggle = it }
        toggle.setOnClickListener { (activity as? MainActivity)?.toggleTunnel() }
        hero.addView(toggle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(54)).apply {
            topMargin = context.dp(16)
        })

        val hint = context.textView(getString(R.string.home_permission_hint), 11f, p.textTertiary).apply {
            gravity = Gravity.CENTER
            setPadding(context.dp(4), context.dp(9), context.dp(4), 0)
        }.also { permissionHint = it }
        hero.addView(hint, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Quick node switch entry, kept above the fold where possible.
        val nodesRow = context.glassRow(
            R.drawable.ic_globe,
            getString(R.string.home_open_nodes),
            getString(R.string.home_open_nodes_sub_empty),
        ) { (activity as? MainActivity)?.showPage(1) }
        nodesRow.findSubtitle()?.let { nodesRowSub = it }
        (nodesRow.layoutParams as LinearLayout.LayoutParams).apply {
            topMargin = context.dp(16)
        }
        root.addView(nodesRow)

        // Current route card
        val route = GlassCardView(context, radiusDp = 28f)
        val routeLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        routeLp.topMargin = context.dp(6)
        root.addView(route, routeLp)

        val routeHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val routeTitle = context.textView(getString(R.string.home_current_route), 13.5f, p.textPrimary, medium = true)
        routeHeader.addView(routeTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val pill = context.pillLabel("WARP", p.accentSoft, p.accent, 10.5f).also { protocolPill = it }
        routeHeader.addView(pill)
        route.addView(routeHeader)

        locationValue = context.textView("", 13.5f, p.textPrimary, medium = true).apply {
            gravity = Gravity.END
            maxLines = 2
            setLineSpacing(0f, 1.05f)
        }
        nodeValue = context.textView("", 13.5f, p.textPrimary, medium = true).apply {
            gravity = Gravity.END
            maxLines = 2
            setLineSpacing(0f, 1.05f)
        }
        protocolValue = context.textView("", 13.5f, p.textPrimary, medium = true).apply {
            gravity = Gravity.END
            maxLines = 2
        }
        trafficValue = context.textView("", 13.5f, p.textPrimary, medium = true).apply {
            gravity = Gravity.END
            maxLines = 2
        }
        route.addView(infoRow(context, p, getString(R.string.home_location), locationValue!!))
        route.addView(divider(context, p))
        route.addView(infoRow(context, p, getString(R.string.home_node), nodeValue!!))
        route.addView(divider(context, p))
        route.addView(infoRow(context, p, getString(R.string.home_protocol), protocolValue!!))
        route.addView(divider(context, p))
        route.addView(infoRow(context, p, getString(R.string.home_traffic), trafficValue!!))

        val note = context.textView(getString(R.string.home_warp_note), 11f, p.textTertiary).apply {
            maxLines = 4
            setLineSpacing(0f, 1.1f)
            setPadding(0, context.dp(9), 0, 0)
        }
        route.addView(note)

        // Diagnostics shortcut
        val networkRow = context.glassRow(
            R.drawable.ic_network,
            getString(R.string.home_open_diagnostics),
            getString(R.string.home_open_diagnostics_sub),
        ) { (activity as? MainActivity)?.showPage(2) }
        root.addView(networkRow)

        return scroll
    }

    private fun header(p: Palette, context: android.content.Context): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = android.widget.ImageView(context).apply {
            setImageResource(R.drawable.ic_warpgo_logo)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(logo, LinearLayout.LayoutParams(context.dp(46), context.dp(46)))
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(12), 0, 0, 0)
        }
        col.addView(context.textView(getString(R.string.app_name), 27f, p.textPrimary, bold = true), LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        col.addView(context.textView(getString(R.string.brand_subtitle), 11.5f, p.textSecondary).apply {
            setLineSpacing(0f, 1.05f)
            maxLines = 2
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        row.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return row
    }

    private fun infoRow(context: android.content.Context, p: Palette, labelText: String, value: TextView): View =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(11), 0, context.dp(11))
            addView(context.textView(labelText, 12f, p.textSecondary), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(value, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.25f))
        }

    private fun divider(context: android.content.Context, p: Palette): View =
        View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.dp(1))
            setBackgroundColor(p.divider)
        }

    private fun LinearLayout.findSubtitle(): TextView? {
        if (childCount < 2) return null
        val texts = getChildAt(1) as? LinearLayout ?: return null
        return if (texts.childCount > 1) texts.getChildAt(1) as? TextView else null
    }

    override fun onResume() {
        super.onResume()
        TunnelController.addListener(this)
        render(TunnelController.snapshot)
        refreshProviderCounts()
    }

    override fun onPause() {
        TunnelController.removeListener(this)
        super.onPause()
    }

    override fun onTunnelChanged(snapshot: TunnelController.Snapshot) {
        if (!isAdded) return
        render(snapshot)
    }

    fun refreshData() {
        render(TunnelController.snapshot)
        refreshProviderCounts()
    }

    private fun refreshProviderCounts() {
        val ctx = context ?: return
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { runCatching { ProviderRegistry.load(ctx.applicationContext) } }
            nodesRowSub?.text = providerSummary(ctx)
        }
    }

    private fun providerSummary(ctx: android.content.Context): String {
        val imported = NodeRepository.nodeCount()
        return if (imported > 0) {
            ctx.getString(R.string.nodes_provider_banner_connected, NodeRepository.providerCount(), imported)
        } else {
            ctx.getString(R.string.home_open_nodes_sub_empty)
        }
    }

    private fun render(s: TunnelController.Snapshot) {
        val ctx = context ?: return
        if (!isAdded || view == null) return
        val p = Palette(ctx)
        val selected = AppPrefs.selectedMode(ctx)
        val mode = s.mode ?: selected
        val modeLabel = if (mode == null) ctx.getString(R.string.mode_auto_label) else ctx.getString(mode.titleRes)
        val nodeText = if (mode == null) ctx.getString(R.string.home_node_auto) else "Cloudflare WARP · $modeLabel"
        val orbState: OrbState
        val statusRes: Int
        val canToggle: Boolean
        val buttonTextRes: Int
        val detailText: String

        when {
            s.testing || s.phase == TunnelController.Phase.TESTING -> {
                orbState = OrbState.TESTING
                statusRes = R.string.home_status_testing
                detailText = ctx.getString(R.string.home_status_sub_auto)
                canToggle = false
                buttonTextRes = R.string.home_connect
            }
            s.phase == TunnelController.Phase.CONNECTED -> {
                orbState = OrbState.CONNECTED
                statusRes = R.string.home_status_connected
                detailText = ctx.getString(R.string.home_status_sub_connected, modeLabel)
                canToggle = true
                buttonTextRes = R.string.home_disconnect
            }
            s.phase == TunnelController.Phase.DEGRADED -> {
                orbState = OrbState.DEGRADED
                statusRes = R.string.home_status_degraded
                detailText = ctx.getString(R.string.home_status_sub_degraded)
                canToggle = true
                buttonTextRes = R.string.home_disconnect
            }
            s.phase == TunnelController.Phase.CONNECTING -> {
                orbState = OrbState.CONNECTING
                statusRes = R.string.home_status_connecting
                detailText = ctx.getString(R.string.home_status_sub_connecting, modeLabel)
                canToggle = s.running
                buttonTextRes = if (s.running) R.string.home_disconnect else R.string.home_connecting
            }
            s.phase == TunnelController.Phase.FAILED -> {
                orbState = OrbState.FAILED
                statusRes = R.string.home_status_failed
                detailText = s.lastError?.let { ctx.getString(R.string.home_status_sub_failed, it) }
                    ?: if (s.noRouteFound) ctx.getString(R.string.network_no_route) else ctx.getString(R.string.home_status_failed)
                canToggle = !s.busy
                buttonTextRes = R.string.home_connect
            }
            s.noRouteFound -> {
                orbState = OrbState.FAILED
                statusRes = R.string.home_status_failed
                detailText = ctx.getString(R.string.network_no_route)
                canToggle = true
                buttonTextRes = R.string.home_connect
            }
            else -> {
                orbState = OrbState.DISCONNECTED
                statusRes = R.string.home_status_disconnected
                detailText = ctx.getString(R.string.home_status_sub_disconnected)
                canToggle = true
                buttonTextRes = R.string.home_connect
            }
        }

        val finalStatus = ctx.getString(statusRes)
        status?.text = finalStatus
        detail?.text = detailText
        orb?.setOrbState(orbState, finalStatus)
        toggle?.apply {
            text = ctx.getString(buttonTextRes)
            isEnabled = canToggle
        }
        permissionHint?.visibility = if (orbState == OrbState.DISCONNECTED || orbState == OrbState.FAILED) View.VISIBLE else View.GONE

        locationValue?.text = ctx.getString(R.string.home_location_auto)
        nodeValue?.text = nodeText
        protocolValue?.text = modeLabel
        trafficValue?.text = if (s.running && (s.rx > 0 || s.tx > 0)) {
            ctx.getString(R.string.home_traffic_live, bytes(s.rx), bytes(s.tx))
        } else {
            ctx.getString(R.string.home_traffic_off)
        }
        protocolPill?.text = if (mode == null) "AUTO" else if (mode.isMasque) "MASQUE" else "WIREGUARD"
        nodesRowSub?.text = providerSummary(ctx)
    }

    private fun bytes(n: Long): String = when {
        n >= 1L shl 30 -> "%.1f GB".format(n / (1L shl 30).toDouble())
        n >= 1L shl 20 -> "%.1f MB".format(n / (1L shl 20).toDouble())
        n >= 1L shl 10 -> "%.0f KB".format(n / (1L shl 10).toDouble())
        else -> "$n B"
    }
}
