package com.iknalos.warpgo.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.iknalos.warpgo.R
import com.iknalos.warpgo.core.TunnelController
import com.iknalos.warpgo.vpn.GeoCatalog
import com.iknalos.warpgo.vpn.GeoCountry
import com.iknalos.warpgo.vpn.NodeHealth
import com.iknalos.warpgo.vpn.NodeRepository
import com.iknalos.warpgo.vpn.VpnNode
import java.util.Locale

interface NodeActions {
    fun currentNodeId(): String?
    fun toggleCountry(code: String)
    fun toggleRegion(countryCode: String, regionCode: String)
    fun toggleCity(countryCode: String, regionCode: String, city: String)
    fun toggleCountryFavorite(code: String)
    fun searchOpenCountry(country: GeoCountry)
    fun searchOpenRegion(country: GeoCountry, regionCode: String)
    fun searchOpenCity(country: GeoCountry, regionCode: String, city: String)
    fun toggleNodeFavorite(node: VpnNode)
    fun openNode(node: VpnNode)
    fun toggleBuiltInWarp()
}

class NodesAdapter(
    private val context: Context,
    private val geo: GeoCatalog,
    private val actions: NodeActions,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private val p = Palette(context)
    private val items = ArrayList<NodeRow>()

    fun submit(rows: List<NodeRow>) {
        items.clear()
        items.addAll(rows)
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun getItemViewType(position: Int): Int = when (items[position]) {
        is NodeRow.BuiltInWarp -> T_BUILTIN
        is NodeRow.Country -> T_COUNTRY
        is NodeRow.Region -> T_REGION
        is NodeRow.City -> T_CITY
        is NodeRow.Node -> T_NODE
        is NodeRow.SearchCountry -> T_SEARCH_COUNTRY
        is NodeRow.SearchRegion -> T_SEARCH_REGION
        is NodeRow.SearchCity -> T_SEARCH_CITY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        when (viewType) {
            T_BUILTIN -> BuiltInVH()
            T_COUNTRY -> CountryVH()
            T_REGION -> RegionVH()
            T_CITY -> CityVH()
            T_NODE -> NodeVH()
            T_SEARCH_COUNTRY -> SearchCountryVH()
            T_SEARCH_REGION -> SearchRegionVH()
            T_SEARCH_CITY -> SearchCityVH()
            else -> throw IllegalArgumentException("Unknown row type")
        }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is BuiltInVH -> holder.bind()
            is CountryVH -> holder.bind(items[position] as NodeRow.Country)
            is RegionVH -> holder.bind(items[position] as NodeRow.Region)
            is CityVH -> holder.bind(items[position] as NodeRow.City)
            is NodeVH -> holder.bind(items[position] as NodeRow.Node)
            is SearchCountryVH -> holder.bind(items[position] as NodeRow.SearchCountry)
            is SearchRegionVH -> holder.bind(items[position] as NodeRow.SearchRegion)
            is SearchCityVH -> holder.bind(items[position] as NodeRow.SearchCity)
        }
    }

    private fun newRow(startDp: Int = 12, endDp: Int = 8, topDp: Int = 11, bottomDp: Int = 11, strong: Boolean = false): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(context.dp(startDp), context.dp(topDp), context.dp(endDp), context.dp(bottomDp))
            minimumHeight = context.dp(60)
            background = p.ripple(p.cardDrawable(18f, strong = strong), 18f)
            elevation = context.dpf(if (strong) 2.4f else 1.3f)
            roundOutline(context.dp(18))
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = context.dp(6)
            }
        }

    private fun flag(code: String): String {
        val cc = code.uppercase(Locale.ROOT)
        if (cc.length != 2 || cc.any { it !in 'A'..'Z' }) return "🌐"
        val first = Character.toChars(0x1F1E6 + (cc[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (cc[1] - 'A'))
        return String(first) + String(second)
    }

    private fun displayCountry(country: GeoCountry): String =
        geo.displayCountryName(country, context.resources.configuration.locales[0])

    private fun countryLine(country: GeoCountry, available: Int, total: Int, includeCounts: Boolean): String {
        val localized = displayCountry(country)
        val parts = ArrayList<String>(3)
        if (!localized.equals(country.englishName, ignoreCase = true)) parts += country.englishName
        parts += country.code
        if (includeCounts) parts += context.getString(R.string.nodes_country_count, available, total)
        return parts.joinToString(" · ")
    }

    private fun starIcon(favorite: Boolean): Int = if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline

    private fun bindStar(star: ImageView, favorite: Boolean) {
        star.setImageResource(starIcon(favorite))
        star.setColorFilter(if (favorite) p.accent else p.textTertiary)
        star.contentDescription = context.getString(R.string.nodes_filter_favorites)
    }

    private fun chevron(expanded: Boolean): ImageView = context.iconView(R.drawable.ic_chevron_down, p.textTertiary, 18).apply {
        rotation = if (expanded) 180f else 0f
    }

    inner class BuiltInVH : RecyclerView.ViewHolder(newRow(12, 10, 12, 12, strong = true)) {
        private val root = itemView as LinearLayout
        private val badge = context.iconBadge(R.drawable.ic_bolt, p.accent, p.accentSoft, 42)
        private val title = context.textView("", 14.5f, p.textPrimary, medium = true)
        private val line1 = context.textView("", 11.5f, p.textSecondary).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        private val status = context.pillLabel("", p.accentSoft, p.accent, 10.5f)

        init {
            root.addView(badge)
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(context.dp(12), 0, context.dp(8), 0)
            }
            texts.addView(title)
            texts.addView(line1)
            root.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(status, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.setOnClickListener { actions.toggleBuiltInWarp() }
            root.isClickable = true
            root.isFocusable = true
        }

        fun bind() {
            val s = TunnelController.snapshot
            val running = s.running
            val connected = s.phase == TunnelController.Phase.CONNECTED
            val connecting = s.phase == TunnelController.Phase.CONNECTING || s.testing
            val modeLabel = if (s.mode == null) context.getString(R.string.mode_auto_label) else context.getString(s.mode.titleRes)
            title.text = context.getString(R.string.nodes_cloudflare_title)
            line1.text = if (running) {
                context.getString(R.string.nodes_cloudflare_current_mode, modeLabel)
            } else {
                context.getString(R.string.nodes_cloudflare_sub)
            }
            status.text = when {
                connected -> context.getString(R.string.nodes_node_connected)
                connecting -> context.getString(R.string.island_connecting)
                else -> context.getString(R.string.island_disconnected)
            }
            status.setTextColor(if (connected) p.success else if (connecting) p.accent else p.textSecondary)
            status.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = context.dpf(20f)
                setColor(
                    if (connected) p.successSoft
                    else if (connecting) p.accentSoft
                    else p.withAlpha(p.textSecondary, if (p.dark) 0.14f else 0.10f)
                )
            }
            root.contentDescription = "${title.text} · ${line1.text} · ${status.text}"
        }
    }

    inner class CountryVH : RecyclerView.ViewHolder(newRow()) {
        private val root = itemView as LinearLayout
        private val flagView = context.textView("", 22f, p.textPrimary).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, context.dp(8), 0)
        }
        private val title = context.textView("", 14.5f, p.textPrimary, medium = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        private val subtitle = context.textView("", 10.8f, p.textSecondary).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, context.dp(3), 0, 0)
        }
        private val star = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
            isClickable = true
            isFocusable = true
        }
        private val chevronView = context.iconView(R.drawable.ic_chevron_down, p.textTertiary, 18)

        init {
            flagView.width = context.dp(34)
            root.addView(flagView, LinearLayout.LayoutParams(context.dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            val texts = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(context.dp(4), 0, context.dp(4), 0)
            }
            texts.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            texts.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(star, LinearLayout.LayoutParams(context.dp(46), context.dp(46)))
            root.addView(chevronView)
        }

        fun bind(row: NodeRow.Country) {
            flagView.text = flag(row.country.code)
            title.text = displayCountry(row.country)
            subtitle.text = countryLine(row.country, row.available, row.total, true)
            bindStar(star, row.favorite)
            chevronView.rotation = if (row.expanded) 180f else 0f
            star.setOnClickListener { actions.toggleCountryFavorite(row.country.code) }
            val toggle = View.OnClickListener { actions.toggleCountry(row.country.code) }
            root.setOnClickListener(toggle)
            flagView.setOnClickListener(toggle)
            title.setOnClickListener(toggle)
            root.contentDescription = "${title.text} · ${subtitle.text}"
        }
    }

    inner class SearchCountryVH : RecyclerView.ViewHolder(newRow()) {
        private val root = itemView as LinearLayout
        private val flagView = context.textView("", 22f, p.textPrimary).apply { gravity = Gravity.CENTER; width = context.dp(34); setPadding(0, 0, context.dp(8), 0) }
        private val title = context.textView("", 14.5f, p.textPrimary, medium = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        private val subtitle = context.textView("", 10.8f, p.textSecondary).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, context.dp(3), 0, 0) }
        private val star = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
            isClickable = true
            isFocusable = true
        }

        init {
            root.addView(flagView, LinearLayout.LayoutParams(context.dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(context.dp(4), 0, context.dp(4), 0) }
            texts.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            texts.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(star, LinearLayout.LayoutParams(context.dp(46), context.dp(46)))
            root.addView(context.iconView(R.drawable.ic_chevron_right, p.textTertiary, 18))
        }

        fun bind(row: NodeRow.SearchCountry) {
            flagView.text = flag(row.country.code)
            title.text = displayCountry(row.country)
            subtitle.text = countryLine(row.country, row.available, row.total, true)
            bindStar(star, row.favorite)
            star.setOnClickListener { actions.toggleCountryFavorite(row.country.code) }
            root.setOnClickListener { actions.searchOpenCountry(row.country) }
            root.contentDescription = "${title.text} · ${subtitle.text}"
        }
    }

    inner class RegionVH : RecyclerView.ViewHolder(newRow(32, 8)) {
        private val root = itemView as LinearLayout
        private val bar = View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; cornerRadius = context.dpf(2f); setColor(p.withAlpha(p.accent, 0.55f)) }
        }
        private val title = context.textView("", 13.5f, p.textPrimary, medium = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        private val subtitle = context.textView("", 10.8f, p.textSecondary).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, context.dp(2), 0, 0) }
        private val chevronView = context.iconView(R.drawable.ic_chevron_down, p.textTertiary, 18)

        init {
            root.addView(bar, LinearLayout.LayoutParams(context.dp(2), context.dp(26)).apply { marginEnd = context.dp(10) })
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(context.dp(2), 0, context.dp(4), 0) }
            texts.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            texts.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(chevronView)
        }

        fun bind(row: NodeRow.Region) {
            title.text = row.region.name
            subtitle.text = context.getString(R.string.nodes_region_count, row.region.cities.size) + " · " +
                    context.getString(R.string.nodes_total_nodes, row.total)
            chevronView.rotation = if (row.expanded) 180f else 0f
            root.setOnClickListener { actions.toggleRegion(row.country.code, row.region.code) }
            root.contentDescription = "${title.text} · ${subtitle.text}"
        }
    }

    inner class SearchRegionVH : RecyclerView.ViewHolder(newRow()) {
        private val root = itemView as LinearLayout
        private val flagView = context.textView("", 20f, p.textPrimary).apply { gravity = Gravity.CENTER; width = context.dp(34); setPadding(0, 0, context.dp(8), 0) }
        private val title = context.textView("", 14f, p.textPrimary, medium = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        private val subtitle = context.textView("", 10.8f, p.textSecondary).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, context.dp(2), 0, 0) }

        init {
            root.addView(flagView, LinearLayout.LayoutParams(context.dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(context.dp(4), 0, context.dp(4), 0) }
            texts.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            texts.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(context.iconView(R.drawable.ic_chevron_right, p.textTertiary, 18))
        }

        fun bind(row: NodeRow.SearchRegion) {
            flagView.text = flag(row.country.code)
            title.text = row.regionName
            subtitle.text = displayCountry(row.country) + " · " + context.getString(R.string.nodes_total_nodes, row.total)
            root.setOnClickListener { actions.searchOpenRegion(row.country, row.regionCode) }
            root.contentDescription = "${title.text} · ${subtitle.text}"
        }
    }

    inner class CityVH : RecyclerView.ViewHolder(newRow(48, 8)) {
        private val root = itemView as LinearLayout
        private val dot = View(context)
        private val title = context.textView("", 13f, p.textPrimary, medium = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        private val subtitle = context.textView("", 10.6f, p.textSecondary).apply { maxLines = 1; setPadding(0, context.dp(2), 0, 0) }
        private val chevronView = context.iconView(R.drawable.ic_chevron_down, p.textTertiary, 17)

        init {
            dot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(p.withAlpha(p.textTertiary, 0.5f))
            }
            root.addView(dot, LinearLayout.LayoutParams(context.dp(5), context.dp(5)).apply { marginEnd = context.dp(10) })
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(context.dp(2), 0, context.dp(4), 0) }
            texts.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            texts.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(chevronView)
        }

        fun bind(row: NodeRow.City) {
            title.text = row.city
            subtitle.text = context.getString(R.string.nodes_city_count, row.total)
            chevronView.visibility = if (row.total > 0) View.VISIBLE else View.INVISIBLE
            chevronView.rotation = if (row.expanded) 180f else 0f
            root.alpha = if (row.total > 0) 1f else 0.82f
            root.setOnClickListener { if (row.total > 0) actions.toggleCity(row.country.code, row.regionCode, row.city) }
            root.contentDescription = "${title.text} · ${subtitle.text}"
        }
    }

    inner class SearchCityVH : RecyclerView.ViewHolder(newRow()) {
        private val root = itemView as LinearLayout
        private val flagView = context.textView("", 20f, p.textPrimary).apply { gravity = Gravity.CENTER; width = context.dp(34); setPadding(0, 0, context.dp(8), 0) }
        private val title = context.textView("", 14f, p.textPrimary, medium = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }
        private val subtitle = context.textView("", 10.8f, p.textSecondary).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, context.dp(2), 0, 0) }

        init {
            root.addView(flagView, LinearLayout.LayoutParams(context.dp(34), ViewGroup.LayoutParams.WRAP_CONTENT))
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(context.dp(4), 0, context.dp(4), 0) }
            texts.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            texts.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            root.addView(context.iconView(R.drawable.ic_chevron_right, p.textTertiary, 18))
        }

        fun bind(row: NodeRow.SearchCity) {
            flagView.text = flag(row.country.code)
            title.text = row.city
            subtitle.text = row.regionName + " · " + displayCountry(row.country) + " · " + context.getString(R.string.nodes_total_nodes, row.total)
            root.setOnClickListener { actions.searchOpenCity(row.country, row.regionCode, row.city) }
            root.contentDescription = "${title.text} · ${subtitle.text}"
        }
    }

    inner class NodeVH : RecyclerView.ViewHolder(newRow(44, 6)) {
        private val root = itemView as LinearLayout
        private val dot = View(context)
        private val title = context.textView("", 13.5f, p.textPrimary, medium = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        private val subtitle = context.textView("", 10.5f, p.textSecondary).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(0, context.dp(2), 0, 0) }
        private val statusLabel = context.textView("", 10.5f, p.textSecondary, medium = true).apply { gravity = Gravity.END; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        private val latency = context.textView("", 10.5f, p.textTertiary).apply { gravity = Gravity.END; maxLines = 1; setPadding(0, context.dp(2), 0, 0) }
        private val star = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(context.dp(7), context.dp(7), context.dp(7), context.dp(7))
            isClickable = true
            isFocusable = true
        }

        init {
            dot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(p.textTertiary)
            }
            root.addView(dot, LinearLayout.LayoutParams(context.dp(8), context.dp(8)).apply { marginEnd = context.dp(9) })
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, context.dp(4), 0) }
            texts.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            texts.addView(subtitle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val stats = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
            stats.addView(statusLabel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            stats.addView(latency, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(stats, LinearLayout.LayoutParams(context.dp(74), ViewGroup.LayoutParams.WRAP_CONTENT))
            root.addView(star, LinearLayout.LayoutParams(context.dp(44), context.dp(44)))
        }

        fun bind(row: NodeRow.Node) {
            val node = row.node
            title.text = node.name
            val parts = ArrayList<String>(3)
            parts += node.city
            parts += node.protocol
            if (node.isBackup) parts += context.getString(R.string.nodes_node_backup)
            val current = actions.currentNodeId() == node.id && TunnelController.snapshot.running
            if (current) parts += context.getString(R.string.nodes_node_current)
            subtitle.text = parts.joinToString(" · ")
            val (labelRes, color) = when (node.health) {
                NodeHealth.AVAILABLE -> R.string.nodes_node_available to p.success
                NodeHealth.UNAVAILABLE -> R.string.nodes_node_unavailable to p.danger
                NodeHealth.CONNECTING -> R.string.nodes_node_connecting to p.accent
                NodeHealth.CONNECTED -> R.string.nodes_node_connected to p.success
                NodeHealth.TESTING -> R.string.nodes_node_testing to p.accent
                NodeHealth.UNKNOWN -> R.string.nodes_node_unknown to p.textTertiary
            }
            statusLabel.text = context.getString(labelRes)
            statusLabel.setTextColor(color)
            latency.text = node.latencyMs?.let { context.getString(R.string.nodes_latency_ms, it) }
                ?: context.getString(R.string.nodes_untested)
            dot.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
                setStroke(context.dp(1), p.withAlpha(Color.WHITE, 0.45f))
            }
            bindStar(star, node.favorite)
            star.setOnClickListener { actions.toggleNodeFavorite(node) }
            root.setOnClickListener { actions.openNode(node) }
            root.contentDescription = "${node.name} · ${subtitle.text} · ${statusLabel.text} · ${latency.text}"
        }
    }

    companion object {
        private const val T_BUILTIN = 0
        private const val T_COUNTRY = 1
        private const val T_REGION = 2
        private const val T_CITY = 3
        private const val T_NODE = 4
        private const val T_SEARCH_COUNTRY = 5
        private const val T_SEARCH_REGION = 6
        private const val T_SEARCH_CITY = 7
    }
}
