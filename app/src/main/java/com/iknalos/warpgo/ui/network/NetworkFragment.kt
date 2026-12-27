package com.iknalos.warpgo.ui.network

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.iknalos.warpgo.AppPrefs
import com.iknalos.warpgo.Mode
import com.iknalos.warpgo.R
import com.iknalos.warpgo.WarpManager
import com.iknalos.warpgo.core.TunnelController
import com.iknalos.warpgo.ui.ButtonVariant
import com.iknalos.warpgo.ui.GlassButton
import com.iknalos.warpgo.ui.GlassCardView
import com.iknalos.warpgo.ui.Palette
import com.iknalos.warpgo.ui.color
import com.iknalos.warpgo.ui.iconView
import com.iknalos.warpgo.ui.dp
import com.iknalos.warpgo.ui.dpf
import com.iknalos.warpgo.ui.glassRow
import com.iknalos.warpgo.ui.ripple
import com.iknalos.warpgo.ui.roundOutline
import com.iknalos.warpgo.ui.textView
import com.iknalos.warpgo.vpn.NodeRepository

class NetworkFragment : Fragment(), TunnelController.Listener {
    private class ModeRow(
        val dot: FrameLayout,
        val inner: View,
        val container: LinearLayout,
    )

    private val modeRows = LinkedHashMap<Mode?, ModeRow>()
    private var selectedModeLoaded = false
    private var btnTest: GlassButton? = null
    private var btnReset: GlassButton? = null
    private var testProgress: View? = null
    private var currentTest: TextView? = null
    private var resultsContainer: LinearLayout? = null
    private var resultsEmpty: TextView? = null
    private var resultSignature: String? = null
    private var diagMode: TextView? = null
    private var diagState: TextView? = null
    private var diagRx: TextView? = null
    private var diagTx: TextView? = null
    private var diagUptime: TextView? = null
    private var diagSession: TextView? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val p = Palette(ctx)
        val scroll = ScrollView(ctx).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(20), ctx.dp(2), ctx.dp(20), ctx.dp(20))
        }
        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        root.addView(ctx.textView(getString(R.string.page_network), 30f, p.textPrimary, bold = true))
        root.addView(ctx.textView(getString(R.string.page_network_sub), 12.5f, p.textSecondary).apply {
            setLineSpacing(0f, 1.08f)
            setPadding(0, ctx.dp(5), 0, 0)
        })

        // Connection modes
        val connectionCard = GlassCardView(ctx, radiusDp = 28f)
        connectionCard.setPadding(ctx.dp(16), ctx.dp(16), ctx.dp(16), ctx.dp(16))
        val connectionLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        connectionLp.topMargin = ctx.dp(18)
        root.addView(connectionCard, connectionLp)
        connectionCard.addView(ctx.textView(getString(R.string.network_connection_desc), 12f, p.textSecondary).apply {
            setLineSpacing(0f, 1.1f)
            setPadding(0, 0, 0, ctx.dp(10))
        })
        addModeRow(connectionCard, ctx, p, null, getString(R.string.network_mode_auto), getString(R.string.network_mode_auto_sub))
        Mode.entries.forEach { mode ->
            val sub = mode.subtitleRes?.let { getString(it) }
            addModeRow(connectionCard, ctx, p, mode, getString(mode.titleRes), sub)
        }
        selectedModeLoaded = true

        // Test + reset
        val testButton = GlassButton(ctx, variant = ButtonVariant.SECONDARY).also { btnTest = it }
        testButton.text = getString(R.string.network_test_all)
        testButton.setOnClickListener { startTests() }
        root.addView(testButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(52)).apply { topMargin = ctx.dp(6) })

        val resetButton = GlassButton(ctx, variant = ButtonVariant.GHOST).also { btnReset = it }
        resetButton.text = getString(R.string.network_reset)
        resetButton.setOnClickListener { confirmReset() }
        root.addView(resetButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(48)).apply { topMargin = ctx.dp(4) })

        val modeNote = ctx.textView(getString(R.string.network_mode_switch_note), 11f, p.textTertiary).apply {
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.05f)
            setPadding(ctx.dp(6), ctx.dp(8), ctx.dp(6), 0)
        }
        root.addView(modeNote)

        // Diagnostics
        val diagCard = GlassCardView(ctx, radiusDp = 28f)
        val diagLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        diagLp.topMargin = ctx.dp(18)
        root.addView(diagCard, diagLp)
        diagCard.addView(ctx.textView(getString(R.string.network_diagnostics), 14.5f, p.textPrimary, medium = true))
        diagMode = addDiagRow(diagCard, ctx, p, getString(R.string.network_diag_mode))
        diagState = addDiagRow(diagCard, ctx, p, getString(R.string.network_diag_state))
        diagRx = addDiagRow(diagCard, ctx, p, getString(R.string.network_diag_rx))
        diagTx = addDiagRow(diagCard, ctx, p, getString(R.string.network_diag_tx))
        diagUptime = addDiagRow(diagCard, ctx, p, getString(R.string.network_diag_uptime))
        diagSession = addDiagRow(diagCard, ctx, p, getString(R.string.network_diag_session))

        // Results
        val resultCard = GlassCardView(ctx, radiusDp = 28f)
        val resultLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        resultLp.topMargin = ctx.dp(18)
        root.addView(resultCard, resultLp)
        resultCard.addView(ctx.textView(getString(R.string.network_results), 14.5f, p.textPrimary, medium = true))

        val progressRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ctx.dp(9), 0, ctx.dp(2))
            visibility = View.GONE
        }
        val progress = ProgressBar(ctx).apply {
            isIndeterminate = true
            indeterminateTintList = ColorStateList.valueOf(p.accent)
            layoutParams = LinearLayout.LayoutParams(ctx.dp(20), ctx.dp(20)).apply { marginEnd = ctx.dp(9) }
        }
        progressRow.addView(progress)
        currentTest = ctx.textView("", 12f, p.accent, medium = true)
        progressRow.addView(currentTest, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        resultCard.addView(progressRow)
        testProgress = progressRow

        val results = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, ctx.dp(8), 0, 0)
        }
        resultsContainer = results
        resultCard.addView(results)
        resultsEmpty = ctx.textView(getString(R.string.network_results_empty), 12f, p.textSecondary).apply {
            setLineSpacing(0f, 1.1f)
            setPadding(0, ctx.dp(8), 0, 0)
        }
        resultCard.addView(resultsEmpty)

        // Engine log
        val logRow = ctx.glassRow(R.drawable.ic_copy, getString(R.string.network_log), getString(R.string.settings_log_sub)) { showLog() }
        val logLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        logLp.topMargin = ctx.dp(14)
        logRow.layoutParams = logLp
        root.addView(logRow)

        return scroll
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        render(TunnelController.snapshot)
    }

    private fun addModeRow(card: GlassCardView, ctx: Context, p: Palette, mode: Mode?, title: String, subtitle: String?) {
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(12), ctx.dp(7), ctx.dp(12), ctx.dp(7))
            minimumHeight = ctx.dp(52)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                if (AppPrefs.selectedMode(ctx) != mode) {
                    AppPrefs.setSelectedMode(ctx, mode)
                    refreshModeRows(p)
                }
            }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ctx.dp(4)
            }
        }
        val dot = FrameLayout(ctx)
        val ring = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(ctx.dp(2), p.textTertiary)
            }
        }
        val inner = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(p.accent)
            }
        }
        dot.addView(ring, FrameLayout.LayoutParams(ctx.dp(22), ctx.dp(22), Gravity.CENTER))
        dot.addView(inner, FrameLayout.LayoutParams(ctx.dp(11), ctx.dp(11), Gravity.CENTER))
        container.addView(dot, LinearLayout.LayoutParams(ctx.dp(24), ctx.dp(24)).apply { marginEnd = ctx.dp(12) })

        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        col.addView(ctx.textView(title, 13f, p.textPrimary, medium = true).apply { maxLines = 2 })
        if (!subtitle.isNullOrBlank()) {
            col.addView(ctx.textView(subtitle, 10.8f, p.textSecondary).apply {
                setPadding(0, ctx.dp(3), 0, 0)
                maxLines = 2
            })
        }
        container.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(container)
        modeRows[mode] = ModeRow(dot, inner, container)
    }

    private fun refreshModeRows(p: Palette) {
        val selected = AppPrefs.selectedMode(context ?: return)
        modeRows.forEach { (mode, row) ->
            val isSelected = mode == selected
            row.inner.visibility = if (isSelected) View.VISIBLE else View.INVISIBLE
            (row.dot.getChildAt(0).background as? GradientDrawable)?.setStroke(context!!.dp(2), if (isSelected) p.accent else p.textTertiary)
            row.dot.getChildAt(0).background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(context!!.dp(2), if (isSelected) p.accent else p.textTertiary)
            }
            row.container.background = if (isSelected) p.chipDrawable(true) else p.ripple(ColorDrawable(Color.TRANSPARENT), 18f)
            row.container.roundOutline(context!!.dp(18))
            row.container.isSelected = isSelected
        }
    }

    private fun addDiagRow(card: GlassCardView, ctx: Context, p: Palette, labelText: String): TextView {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ctx.dp(9), 0, ctx.dp(9))
        }
        row.addView(ctx.textView(labelText, 12f, p.textSecondary), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val value = ctx.textView("", 12.5f, p.textPrimary, medium = true).apply {
            gravity = Gravity.END
            maxLines = 2
        }
        row.addView(value, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(row)
        return value
    }

    private fun startTests() {
        val ctx = context ?: return
        if (!TunnelController.startAllTests(ctx.applicationContext)) {
            Toast.makeText(ctx, R.string.network_busy, Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmReset() {
        val ctx = context ?: return
        if (runCatching { WarpManager.stats().running }.getOrDefault(false)) {
            Toast.makeText(ctx, R.string.network_disconnect_first, Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(ctx)
            .setTitle(R.string.network_reset_title)
            .setMessage(R.string.network_reset_sub)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.network_reset_action) { _, _ ->
                TunnelController.resetRegistration(ctx.applicationContext)
                Toast.makeText(ctx, R.string.network_reset_done, Toast.LENGTH_LONG).show()
            }
            .show()
    }

    private fun showLog() {
        val ctx = context ?: return
        val log = WarpManager.logs().ifBlank { getString(R.string.network_log_empty) }
        val p = Palette(ctx)
        val view = TextView(ctx).apply {
            text = log
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(p.textPrimary)
            setPadding(ctx.dp(18), ctx.dp(12), ctx.dp(18), ctx.dp(12))
            setLineSpacing(0f, 1.1f)
        }
        val scroll = ScrollView(ctx).apply {
            addView(view)
            setPadding(0, ctx.dp(8), 0, ctx.dp(8))
        }
        AlertDialog.Builder(ctx)
            .setTitle(R.string.network_log_title)
            .setView(scroll)
            .setNeutralButton(R.string.network_log_copy) { _, _ ->
                ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("WarpGo log", log))
                Toast.makeText(ctx, R.string.network_log_copied, Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton(R.string.network_log_close, null)
            .show()
    }

    private fun render(s: TunnelController.Snapshot) {
        val ctx = context ?: return
        if (view == null) return
        val p = Palette(ctx)
        if (!selectedModeLoaded) return

        val busy = s.testing || s.busy
        btnTest?.isEnabled = !busy
        btnTest?.text = if (busy) getString(R.string.network_test_running) else getString(R.string.network_test_all)
        btnReset?.isEnabled = !busy
        btnReset?.alpha = if (!busy) 1f else 0.45f

        testProgress?.visibility = if (busy) View.VISIBLE else View.GONE
        currentTest?.text = when {
            s.currentTestMode != null -> getString(R.string.network_testing_mode, getString(s.currentTestMode.titleRes))
            busy -> getString(R.string.network_test_running)
            else -> ""
        }

        val modeLabel = if (s.mode == null) getString(R.string.mode_auto_label) else getString(s.mode.titleRes)
        diagMode?.text = if (s.running) modeLabel else {
            val selected = AppPrefs.selectedMode(ctx)
            if (selected == null) getString(R.string.mode_auto_label) else getString(selected.titleRes)
        }
        diagState?.text = when (s.phase) {
            TunnelController.Phase.CONNECTED -> getString(R.string.home_status_connected)
            TunnelController.Phase.CONNECTING -> getString(R.string.home_status_connecting)
            TunnelController.Phase.DEGRADED -> getString(R.string.home_status_degraded)
            TunnelController.Phase.FAILED -> getString(R.string.home_status_failed)
            TunnelController.Phase.TESTING -> getString(R.string.home_status_testing)
            TunnelController.Phase.SWITCHING -> getString(R.string.island_switching)
            TunnelController.Phase.DISCONNECTED -> getString(R.string.home_status_disconnected)
        }
        diagRx?.text = bytes(s.rx)
        diagTx?.text = bytes(s.tx)
        diagUptime?.text = if (s.running && s.seconds > 0) uptime(s.seconds) else getString(R.string.network_diag_none)
        diagSession?.text = if (s.running) getString(if (s.handshake) R.string.network_diag_up else R.string.network_diag_waiting) else getString(R.string.network_diag_none)

        val sig = s.outcomes.joinToString("|") { "${it.mode.id}:${it.ok}:${it.ms}" } + "|" + s.testing + "|" + s.noRouteFound
        if (sig != resultSignature) {
            resultSignature = sig
            renderResults(s, ctx, p)
        } else {
            resultsEmpty?.visibility = if (s.outcomes.isEmpty() && !busy) View.VISIBLE else View.GONE
        }
    }

    private fun renderResults(s: TunnelController.Snapshot, ctx: Context, p: Palette) {
        val container = resultsContainer ?: return
        container.removeAllViews()
        resultsEmpty?.visibility = if (s.outcomes.isEmpty() && !s.testing && !s.busy) View.VISIBLE else View.GONE
        if (s.outcomes.isEmpty()) return
        for (outcome in s.outcomes) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, ctx.dp(7), 0, ctx.dp(7))
            }
            val top = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            top.addView(ctx.iconView(if (outcome.ok) R.drawable.ic_check else R.drawable.ic_close, if (outcome.ok) p.success else p.danger, 18).apply {
                layoutParams = LinearLayout.LayoutParams(ctx.dp(18), ctx.dp(18)).apply { marginEnd = ctx.dp(8) }
            })
            top.addView(ctx.textView(getString(outcome.mode.titleRes), 12.5f, p.textPrimary, medium = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val ms = if (outcome.ok && outcome.ms > 0) getString(R.string.nodes_latency_ms, outcome.ms) else ""
            top.addView(ctx.textView(ms, 11f, if (outcome.ok) p.success else p.textTertiary))
            row.addView(top)
            if (!outcome.ok && outcome.detail.isNotBlank()) {
                row.addView(ctx.textView(outcome.detail, 10.8f, p.textSecondary).apply {
                    setLineSpacing(0f, 1.05f)
                    setPadding(ctx.dp(26), ctx.dp(3), 0, 0)
                    maxLines = 3
                })
            }
            container.addView(row)
        }
        if (s.noRouteFound) {
            container.addView(ctx.textView(getString(R.string.network_no_route), 11.5f, p.danger, medium = true).apply {
                setPadding(0, ctx.dp(8), 0, 0)
            })
        }
        resultsEmpty?.visibility = View.GONE
    }

    private fun bytes(n: Long): String = when {
        n >= 1L shl 30 -> "%.1f GB".format(n / (1L shl 30).toDouble())
        n >= 1L shl 20 -> "%.1f MB".format(n / (1L shl 20).toDouble())
        n >= 1L shl 10 -> "%.0f KB".format(n / (1L shl 10).toDouble())
        else -> "$n B"
    }

    private fun uptime(seconds: Int): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    override fun onResume() {
        super.onResume()
        context?.let { refreshModeRows(Palette(it)) }
        TunnelController.addListener(this)
        render(TunnelController.snapshot)
    }

    override fun onPause() {
        TunnelController.removeListener(this)
        super.onPause()
    }

    override fun onTunnelChanged(snapshot: TunnelController.Snapshot) {
        if (!isAdded) return
        render(snapshot)
    }
}
