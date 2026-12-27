package com.iknalos.warpgo.ui.nodes

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.iknalos.warpgo.R
import com.iknalos.warpgo.core.TunnelController
import com.iknalos.warpgo.ui.ButtonVariant
import com.iknalos.warpgo.ui.GlassButton
import com.iknalos.warpgo.ui.GlassCardView
import com.iknalos.warpgo.ui.GlassEditText
import com.iknalos.warpgo.MainActivity
import com.iknalos.warpgo.ui.NodeActions
import com.iknalos.warpgo.ui.NodeRow
import com.iknalos.warpgo.ui.NodesAdapter
import com.iknalos.warpgo.ui.Palette
import com.iknalos.warpgo.ui.color
import com.iknalos.warpgo.ui.iconView
import com.iknalos.warpgo.ui.dividerView
import com.iknalos.warpgo.ui.dp
import com.iknalos.warpgo.ui.dpf
import com.iknalos.warpgo.ui.iconBadge
import com.iknalos.warpgo.ui.pillLabel
import com.iknalos.warpgo.ui.ripple
import com.iknalos.warpgo.ui.roundOutline
import com.iknalos.warpgo.ui.textView
import com.iknalos.warpgo.vpn.CityView
import com.iknalos.warpgo.vpn.GeoCatalog
import com.iknalos.warpgo.vpn.GeoCity
import com.iknalos.warpgo.vpn.GeoCountry
import com.iknalos.warpgo.vpn.GeoRegion
import com.iknalos.warpgo.vpn.NodeCatalogParser
import com.iknalos.warpgo.vpn.NodeFilter
import com.iknalos.warpgo.vpn.NodeHealth
import com.iknalos.warpgo.vpn.NodeHealthInfo
import com.iknalos.warpgo.vpn.NodeRepository
import com.iknalos.warpgo.vpn.NodeSort
import com.iknalos.warpgo.vpn.NodeSwitchController
import com.iknalos.warpgo.vpn.ProviderRegistry
import com.iknalos.warpgo.vpn.RegionView
import com.iknalos.warpgo.vpn.VpnNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.Collator
import java.util.Locale

class NodesFragment : Fragment(), NodeActions, TunnelController.Listener {
    private var geo: GeoCatalog? = null
    private var index: SearchIndex? = null
    private var adapter: NodesAdapter? = null
    private var recycler: RecyclerView? = null
    private var emptyView: View? = null
    private var summary: TextView? = null
    private var sortView: TextView? = null
    private var providerTitle: TextView? = null
    private var providerSub: TextView? = null
    private var importButton: GlassButton? = null
    private var emptyImportButton: GlassButton? = null
    private var searchEdit: GlassEditText? = null
    private var searchButton: FrameLayout? = null
    private var chips = HashMap<NodeFilter, TextView>()
    private val expandedCountries = HashSet<String>()
    private val expandedRegions = HashSet<String>()
    private val expandedCities = HashSet<String>()
    private var filter = NodeFilter.ALL
    private var sort = NodeSort.COUNTRY
    private var query = ""
    private var loading = true
    private var importing = false
    private var ignoreSearchText = false
    private var errorText: TextView? = null
    private var lastRows: List<NodeRow> = emptyList()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val searchRunnable = Runnable {
        query = searchEdit?.text?.toString().orEmpty()
        rebuildRows()
    }

    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri(uri)
    }

    private data class CountrySearch(val country: GeoCountry, val display: String, val normDisplay: String, val normEnglish: String, val code: String)
    private data class RegionSearch(val country: GeoCountry, val region: GeoRegion, val norm: String, val path: String)
    private data class CitySearch(val country: GeoCountry, val region: GeoRegion, val city: GeoCity, val norm: String)
    private data class SearchIndex(
        val countries: List<CountrySearch>,
        val regions: List<RegionSearch>,
        val cities: List<CitySearch>,
        val displayByCode: Map<String, String>,
        val normByCode: Map<String, String>,
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        val p = Palette(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(20), context.dp(2), context.dp(20), 0)
        }

        root.addView(context.textView(getString(R.string.page_nodes), 30f, p.textPrimary, bold = true))
        root.addView(context.textView(getString(R.string.page_nodes_sub), 12.5f, p.textSecondary).apply {
            maxLines = 3
            setLineSpacing(0f, 1.08f)
            setPadding(0, context.dp(5), 0, 0)
        })

        // Search field with an explicit search button.
        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = p.inputDrawable()
            setPadding(context.dp(14), context.dp(4), context.dp(6), context.dp(4))
            minimumHeight = context.dp(54)
            roundOutline(context.dp(24))
        }
        val edit = GlassEditText(context).apply {
            background = null
            hint = getString(R.string.nodes_search_hint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(0, 0, 0, 0)
            minHeight = context.dp(44)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    performImmediateSearch()
                    true
                } else false
            }
        }.also { searchEdit = it }
        searchRow.addView(edit, LinearLayout.LayoutParams(0, context.dp(44), 1f))
        val searchBtn = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            minimumWidth = context.dp(44)
            minimumHeight = context.dp(44)
            background = p.ripple(GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(p.accentSoft)
            }, 24f)
            addView(context.iconView(R.drawable.ic_search, p.accent, 20), FrameLayout.LayoutParams(context.dp(20), context.dp(20), Gravity.CENTER))
            setOnClickListener { performImmediateSearch() }
            contentDescription = context.getString(R.string.nodes_search_action)
        }.also { searchButton = it }
        searchRow.addView(searchBtn, LinearLayout.LayoutParams(context.dp(44), context.dp(44)))
        root.addView(searchRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(16)
        })

        // Filter chips.
        val hScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val chipRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(context.dp(2), context.dp(10), context.dp(2), context.dp(2))
        }
        val chipDefs = listOf(
            NodeFilter.ALL to R.string.nodes_filter_all,
            NodeFilter.AVAILABLE to R.string.nodes_filter_available,
            NodeFilter.UNAVAILABLE to R.string.nodes_filter_unavailable,
            NodeFilter.FAVORITES to R.string.nodes_filter_favorites,
            NodeFilter.LOW_LATENCY to R.string.nodes_filter_low_latency,
            NodeFilter.BACKUPS to R.string.nodes_filter_backups,
        )
        chipDefs.forEach { (f, res) ->
            val chip = context.textView(getString(res), 12f, p.textSecondary, medium = true).apply {
                gravity = Gravity.CENTER
                minHeight = context.dp(44)
                setPadding(context.dp(14), context.dp(9), context.dp(14), context.dp(9))
                background = p.chipDrawable(false)
                roundOutline(context.dp(20))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    filter = f
                    updateChips(p)
                    rebuildRows()
                }
            }
            chips[f] = chip
            chipRow.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = context.dp(8)
            })
        }
        hScroll.addView(chipRow)
        root.addView(hScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Summary + sort.
        val summaryRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(8), 0, context.dp(8))
        }
        val summaryView = context.textView(getString(R.string.common_loading), 11.5f, p.textSecondary)
        summary = summaryView
        summaryRow.addView(summaryView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sortView = context.textView("", 11.5f, p.accent, medium = true).apply {
            gravity = Gravity.CENTER
            setPadding(context.dp(12), context.dp(7), context.dp(12), context.dp(7))
            background = p.chipDrawable(false)
            roundOutline(context.dp(19))
            isClickable = true
            isFocusable = true
            setOnClickListener { cycleSort() }
            contentDescription = getString(R.string.nodes_sort_cycle)
        }.also { sortView = it }
        summaryRow.addView(sortView)
        root.addView(summaryRow)
        updateChips(p)
        updateSortLabel()

        // Provider / data-source banner.
        val providerCard = GlassCardView(context, radiusDp = 22f)
        providerCard.setPadding(context.dp(13), context.dp(12), context.dp(12), context.dp(12))
        val providerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        providerRow.addView(context.iconBadge(R.drawable.ic_upload, p.accent, p.accentSoft, 38, 19))
        val providerTitle = context.textView(getString(R.string.nodes_provider_banner_title), 13f, p.textPrimary, medium = true).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(context.dp(11), 0, context.dp(8), 0)
        }.also { providerTitle = it }
        providerRow.addView(providerTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val importBtn = GlassButton(context, variant = ButtonVariant.TONAL).apply {
            text = getString(R.string.common_import)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            minHeight = context.dp(44)
            minimumHeight = context.dp(44)
            setPadding(context.dp(12), context.dp(6), context.dp(12), context.dp(6))
            setOnClickListener { openImportPicker() }
        }.also { importButton = it }
        providerRow.addView(importBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        providerCard.addView(providerRow)
        val providerSub = context.textView(getString(R.string.nodes_provider_banner_sub), 10.8f, p.textSecondary).apply {
            maxLines = 4
            setLineSpacing(0f, 1.06f)
            setPadding(context.dp(49), context.dp(7), 0, 0)
        }.also { providerSub = it }
        providerCard.addView(providerSub)
        root.addView(providerCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(10)
        })

        // Virtual list + empty state.
        val listWrap = FrameLayout(context)
        val rv = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            clipToPadding = false
            setPadding(0, 0, 0, context.dp(10))
            overScrollMode = View.OVER_SCROLL_NEVER
            itemAnimator = null
        }.also { recycler = it }
        listWrap.addView(rv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val empty = buildEmptyState(context, p).also { emptyView = it; it.visibility = View.GONE }
        listWrap.addView(empty, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        root.addView(listWrap, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return root
    }

    private fun buildEmptyState(context: Context, p: Palette): View {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(context.dp(18), context.dp(18), context.dp(18), context.dp(24))
        }
        val badge = context.iconBadge(R.drawable.ic_globe, p.accent, p.accentSoft, 58, 28)
        col.addView(badge)
        col.addView(context.textView(getString(R.string.nodes_empty_title), 16f, p.textPrimary, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, context.dp(14), 0, 0)
        })
        col.addView(context.textView(getString(R.string.nodes_empty_sub), 12f, p.textSecondary).apply {
            gravity = Gravity.CENTER
            maxLines = 5
            setLineSpacing(0f, 1.1f)
            setPadding(context.dp(6), context.dp(8), context.dp(6), 0)
        })
        val button = GlassButton(context, variant = ButtonVariant.SECONDARY).apply {
            text = getString(R.string.nodes_import)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            minHeight = context.dp(48)
            minimumHeight = context.dp(48)
            setOnClickListener { openImportPicker() }
        }.also { emptyImportButton = it }
        col.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(16)
        })
        return col
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        searchEdit?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (ignoreSearchText) return
                handler.removeCallbacks(searchRunnable)
                handler.postDelayed(searchRunnable, 180)
            }
        })
        loadCatalog()
    }

    private fun loadCatalog() {
        val ctx = requireContext().applicationContext
        loading = true
        lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val g = GeoCatalog.load(ctx)
                    NodeRepository.load(ctx)
                    ProviderRegistry.load(ctx)
                    g
                }
            }
            loading = false
            loaded.onSuccess { g ->
                geo = g
                index = buildIndex(g)
                adapter = NodesAdapter(requireContext(), g, this@NodesFragment)
                recycler?.adapter = adapter
                rebuildRows()
            }.onFailure { e ->
                errorText = null
                summary?.text = getString(R.string.nodes_import_failed, e.message ?: getString(R.string.common_unknown_error))
                recycler?.visibility = View.GONE
                emptyView?.visibility = View.VISIBLE
            }
        }
    }

    private fun buildIndex(g: GeoCatalog): SearchIndex {
        val locale = resources.configuration.locales[0]
        val display = HashMap<String, String>()
        val norm = HashMap<String, String>()
        val countries = ArrayList<CountrySearch>()
        val regions = ArrayList<RegionSearch>()
        val cities = ArrayList<CitySearch>()
        for (c in g.countries) {
            val name = g.displayCountryName(c, locale)
            display[c.code] = name
            norm[c.code] = GeoCatalog.normalize(name)
            countries += CountrySearch(c, name, GeoCatalog.normalize(name), GeoCatalog.normalize(c.englishName), c.code.lowercase(Locale.ROOT))
            for (r in c.regions) {
                val rn = GeoCatalog.normalize(r.name)
                regions += RegionSearch(c, r, rn, "${c.code} ${r.code}".lowercase(Locale.ROOT))
                for (city in r.cities) cities += CitySearch(c, r, city, GeoCatalog.normalize(city.name))
            }
        }
        return SearchIndex(countries, regions, cities, display, norm)
    }

    private fun updateChips(p: Palette) {
        chips.forEach { (f, view) ->
            val selected = f == filter
            view.background = p.chipDrawable(selected)
            view.setTextColor(if (selected) p.chipSelectedText else p.textSecondary)
            view.isSelected = selected
        }
    }

    private fun updateSortLabel() {
        sortView?.text = when (sort) {
            NodeSort.LATENCY -> getString(R.string.nodes_sort_latency)
            NodeSort.COUNTRY -> getString(R.string.nodes_sort_country)
            NodeSort.NAME -> getString(R.string.nodes_sort_name)
        }
    }

    private fun cycleSort() {
        sort = when (sort) {
            NodeSort.COUNTRY -> NodeSort.LATENCY
            NodeSort.LATENCY -> NodeSort.NAME
            NodeSort.NAME -> NodeSort.COUNTRY
        }
        if (sort == NodeSort.LATENCY && NodeRepository.allNodes().none { it.latencyMs != null }) {
            Toast.makeText(requireContext(), R.string.nodes_sort_no_health, Toast.LENGTH_SHORT).show()
        }
        updateSortLabel()
        rebuildRows()
    }

    private fun performImmediateSearch() {
        handler.removeCallbacks(searchRunnable)
        query = searchEdit?.text?.toString().orEmpty()
        val imm = requireContext().getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(searchEdit?.windowToken, 0)
        searchEdit?.clearFocus()
        rebuildRows()
    }

    private fun rebuildRows() {
        val g = geo ?: return
        val idx = index ?: return
        val ctx = context ?: return
        val currentFilter = filter
        val q = GeoCatalog.normalize(query)
        val rows = if (query.isBlank() && currentFilter == NodeFilter.ALL) {
            buildTree(g, idx, ctx)
        } else {
            buildFlat(g, idx, ctx, q, currentFilter)
        }
        lastRows = rows
        adapter?.submit(rows)
        val empty = rows.isEmpty()
        recycler?.visibility = if (empty) View.GONE else View.VISIBLE
        emptyView?.visibility = if (empty) View.VISIBLE else View.GONE
        summary?.text = ctx.getString(
            R.string.nodes_catalog_summary,
            g.countries.size,
            NodeRepository.allNodes().count { it.health == NodeHealth.AVAILABLE },
        )
        val imported = NodeRepository.nodeCount()
        providerSub?.text = if (imported > 0) {
            ctx.getString(R.string.nodes_provider_banner_connected, NodeRepository.providerCount(), imported)
        } else {
            ctx.getString(R.string.nodes_provider_banner_sub)
        }
    }

    private fun buildTree(g: GeoCatalog, idx: SearchIndex, ctx: Context): List<NodeRow> {
        val out = ArrayList<NodeRow>()
        val s = TunnelController.snapshot
        val modeLabel = if (s.mode == null) ctx.getString(R.string.mode_auto_label) else ctx.getString(s.mode.titleRes)
        out += NodeRow.BuiltInWarp(
            connected = s.phase == TunnelController.Phase.CONNECTED,
            connecting = s.phase == TunnelController.Phase.CONNECTING || s.testing,
            modeLabel = modeLabel,
        )
        val locale = resources.configuration.locales[0]
        val collator = Collator.getInstance(locale)
        val countries = g.countries.sortedWith { a, b ->
            collator.compare(idx.displayByCode[a.code] ?: a.englishName, idx.displayByCode[b.code] ?: b.englishName)
        }
        for (country in countries) {
            val total = NodeRepository.totalForCountry(country.code)
            val available = NodeRepository.availableForCountry(country.code)
            val expanded = expandedCountries.contains(country.code)
            out += NodeRow.Country(country, total, available, NodeRepository.isFavoriteCountry(country.code), expanded)
            if (!expanded) continue
            var regions = NodeRepository.regionsFor(country.code)
            if (regions.isEmpty()) {
                // Countries/territories with no GeoNames admin1 entry still need an honest
                // expandable placeholder; it carries no node and is labelled as unknown.
                out += NodeRow.Region(
                    country,
                    GeoRegion("00", getString(R.string.nodes_unknown_location), emptyList()),
                    0, 0, false,
                )
                continue
            }
            for (region in regions) {
                val key = regionKey(country.code, region.code)
                val regionExpanded = expandedRegions.contains(key)
                val geoRegion = country.regions.firstOrNull { it.code.equals(region.code, true) }
                    ?: GeoRegion(region.code, region.name, region.cities.map { GeoCity(-1, it.name, it.population) })
                out += NodeRow.Region(country, geoRegion, region.totalNodes, region.availableNodes, regionExpanded)
                if (!regionExpanded) continue
                for (city in region.cities) {
                    val ckey = cityKey(country.code, region.code, city.name)
                    val cityExpanded = expandedCities.contains(ckey)
                    out += NodeRow.City(country, region.code, region.name, city.name, city.totalNodes, city.availableNodes, cityExpanded)
                    if (!cityExpanded || city.totalNodes == 0) continue
                    val nodes = sortedNodes(
                        NodeRepository.nodesAt(country.code, region.code, city.name),
                        idx, ctx, collator,
                    )
                    nodes.forEach { out += NodeRow.Node(it) }
                }
            }
        }
        return out
    }

    private fun buildFlat(g: GeoCatalog, idx: SearchIndex, ctx: Context, q: String, f: NodeFilter): List<NodeRow> {
        val out = ArrayList<NodeRow>()
        val locale = resources.configuration.locales[0]
        val collator = Collator.getInstance(locale)
        val hasQuery = q.isNotEmpty()
        val nodes = NodeRepository.allNodes()
        if (hasQuery && f == NodeFilter.ALL) {
            // Country matches
            idx.countries.filter {
                (hasQuery && (it.normDisplay.contains(q) || it.normEnglish.contains(q) || it.code.contains(q))) || !hasQuery
            }.sortedWith { a, b -> collator.compare(a.display, b.display) }.forEach { c ->
                out += NodeRow.SearchCountry(
                    c.country, NodeRepository.totalForCountry(c.country.code),
                    NodeRepository.availableForCountry(c.country.code), NodeRepository.isFavoriteCountry(c.country.code),
                )
            }
            // Region matches (single letters would return nearly every city).
            idx.regions.filter { q.length >= 2 && it.norm.contains(q) }.distinctBy { it.country.code + ":" + it.region.code }
                .sortedWith { a, b ->
                    val c = collator.compare(idx.displayByCode[a.country.code] ?: "", idx.displayByCode[b.country.code] ?: "")
                    if (c != 0) c else a.region.name.compareTo(b.region.name, ignoreCase = true)
                }.forEach { r ->
                    val count = NodeRepository.regionCount(r.country.code, r.region.code)
                    out += NodeRow.SearchRegion(r.country, r.region.code, r.region.name, count.second, count.first)
                }
            // City matches
            idx.cities.filter { q.length >= 2 && it.norm.contains(q) }.sortedWith { a, b ->
                val c = collator.compare(idx.displayByCode[a.country.code] ?: "", idx.displayByCode[b.country.code] ?: "")
                if (c != 0) c else a.city.name.compareTo(b.city.name, ignoreCase = true)
            }.forEach { c ->
                val count = NodeRepository.cityCount(c.country.code, c.region.code, c.city.name)
                out += NodeRow.SearchCity(c.country, c.region.code, c.region.name, c.city.name, count.second, count.first)
            }
        }
        val matchingNodes = nodes.filter { node ->
            matchesFilter(node, f) && (!hasQuery || nodeMatches(node, q, idx))
        }.distinctBy { it.id }
        sortedNodes(matchingNodes, idx, ctx, collator).forEach { out += NodeRow.Node(it) }
        return out
    }

    private fun nodeMatches(node: VpnNode, q: String, idx: SearchIndex): Boolean {
        if (q.isEmpty()) return true
        val countryDisplay = idx.normByCode[node.countryCode] ?: ""
        val countryEnglish = idx.countries.firstOrNull { it.country.code == node.countryCode }?.normEnglish ?: ""
        val fields = listOf(
            node.name, node.providerNodeId, node.city, node.regionName ?: "", node.regionCode,
            node.protocol, node.endpoint, node.countryCode.lowercase(Locale.ROOT), countryDisplay, countryEnglish,
        )
        return fields.any { GeoCatalog.normalize(it).contains(q) }
    }

    private fun matchesFilter(node: VpnNode, f: NodeFilter): Boolean = when (f) {
        NodeFilter.ALL -> true
        NodeFilter.AVAILABLE -> node.health == NodeHealth.AVAILABLE
        NodeFilter.UNAVAILABLE -> node.health == NodeHealth.UNAVAILABLE
        NodeFilter.FAVORITES -> node.favorite
        NodeFilter.LOW_LATENCY -> node.latencyMs != null && node.latencyMs <= 120
        NodeFilter.BACKUPS -> node.isBackup
    }

    private fun sortedNodes(nodes: List<VpnNode>, idx: SearchIndex, ctx: Context, collator: Collator): List<VpnNode> {
        val comparator: Comparator<VpnNode> = when (sort) {
            NodeSort.NAME -> compareBy<VpnNode> { it.name.lowercase(Locale.ROOT) }.thenBy { it.city }.thenBy { it.id }
            NodeSort.COUNTRY -> Comparator { a, b ->
                val ca = idx.displayByCode[a.countryCode] ?: a.countryCode
                val cb = idx.displayByCode[b.countryCode] ?: b.countryCode
                var c = collator.compare(ca, cb)
                if (c == 0) c = a.city.compareTo(b.city, true)
                if (c == 0) c = a.name.compareTo(b.name, true)
                c
            }
            NodeSort.LATENCY -> Comparator { a, b ->
                val la = a.latencyMs
                val lb = b.latencyMs
                when {
                    la == null && lb == null -> {
                        val ca = idx.displayByCode[a.countryCode] ?: a.countryCode
                        val cb = idx.displayByCode[b.countryCode] ?: b.countryCode
                        val c = collator.compare(ca, cb)
                        if (c != 0) c else a.name.compareTo(b.name, true)
                    }
                    la == null -> 1
                    lb == null -> -1
                    else -> la.compareTo(lb)
                }
            }
        }
        return nodes.sortedWith(comparator)
    }

    private fun regionKey(country: String, region: String) = "${country.uppercase(Locale.ROOT)}|${region.uppercase(Locale.ROOT)}"
    private fun cityKey(country: String, region: String, city: String) =
        "${country.uppercase(Locale.ROOT)}|${region.uppercase(Locale.ROOT)}|${GeoCatalog.normalize(city)}"

    private fun openImportPicker() {
        if (importing) return
        pickFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
    }

    /** Entry points used by MainActivity/Settings without duplicating the SAF flow. */
    fun launchImport() = openImportPicker()

    fun showFavoritesFilter() {
        clearSearch()
        filter = NodeFilter.FAVORITES
        context?.let { updateChips(Palette(it)) }
        rebuildRows()
        scrollTop()
    }

    fun refreshData() {
        if (!loading && geo != null) rebuildRows()
    }

    private fun importUri(uri: Uri) {
        if (importing) return
        importing = true
        setImportBusy(true)
        val ctx = requireContext().applicationContext
        lifecycleScope.launch {
            try {
                val text = withContext(Dispatchers.IO) { readCatalog(ctx, uri) }
                val summary = withContext(Dispatchers.IO) {
                    NodeRepository.load(ctx)
                    val result = NodeRepository.importJson(ctx, text)
                    ProviderRegistry.synchronizeWithRepository()
                    result
                }
                Toast.makeText(requireContext(), getString(R.string.nodes_import_ok, summary.nodeCount, summary.providerName), Toast.LENGTH_LONG).show()
                rebuildRows()
            } catch (e: Exception) {
                val detail = e.message ?: getString(R.string.common_unknown_error)
                Toast.makeText(requireContext(), getString(R.string.nodes_import_failed, detail), Toast.LENGTH_LONG).show()
            } finally {
                importing = false
                setImportBusy(false)
            }
        }
    }

    private fun setImportBusy(busy: Boolean) {
        val text = if (busy) getString(R.string.nodes_import_busy) else getString(R.string.common_import)
        importButton?.apply { isEnabled = !busy; this.text = text }
        emptyImportButton?.isEnabled = !busy
    }

    private fun readCatalog(ctx: Context, uri: Uri): String {
        val limit = 20 * 1024 * 1024
        val stream = ctx.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Cannot open the selected file")
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(32 * 1024)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > limit) throw IllegalArgumentException("The provider file is larger than 20 MB")
                out.write(buf, 0, n)
            }
            val text = out.toString("UTF-8")
            if (text.length > NodeCatalogParser.MAX_FILE_CHARS) throw IllegalArgumentException("The provider file is too large")
            return text
        }
    }

    // ---- NodeActions -----------------------------------------------------------

    override fun currentNodeId(): String? = NodeSwitchController.switcher.currentNodeId

    override fun toggleCountry(code: String) {
        if (!expandedCountries.remove(code)) expandedCountries.add(code)
        rebuildRows()
    }

    override fun toggleRegion(countryCode: String, regionCode: String) {
        val key = regionKey(countryCode, regionCode)
        if (!expandedRegions.remove(key)) expandedRegions.add(key)
        rebuildRows()
    }

    override fun toggleCity(countryCode: String, regionCode: String, city: String) {
        val key = cityKey(countryCode, regionCode, city)
        if (!expandedCities.remove(key)) expandedCities.add(key)
        rebuildRows()
    }

    override fun toggleCountryFavorite(code: String) {
        NodeRepository.toggleFavoriteCountry(code)
        rebuildRows()
    }

    override fun searchOpenCountry(country: GeoCountry) {
        clearSearch()
        expandedCountries.add(country.code)
        rebuildRows()
        scrollTop()
    }

    override fun searchOpenRegion(country: GeoCountry, regionCode: String) {
        clearSearch()
        expandedCountries.add(country.code)
        expandedRegions.add(regionKey(country.code, regionCode))
        rebuildRows()
        scrollTop()
    }

    override fun searchOpenCity(country: GeoCountry, regionCode: String, city: String) {
        clearSearch()
        expandedCountries.add(country.code)
        expandedRegions.add(regionKey(country.code, regionCode))
        expandedCities.add(cityKey(country.code, regionCode, city))
        rebuildRows()
        scrollTop()
    }

    override fun toggleNodeFavorite(node: VpnNode) {
        NodeRepository.toggleNodeFavorite(node)
        rebuildRows()
    }

    override fun openNode(node: VpnNode) {
        showNodeDetail(node)
    }

    override fun toggleBuiltInWarp() {
        (activity as? MainActivity)?.toggleBuiltInWarp()
    }

    private fun clearSearch() {
        ignoreSearchText = true
        searchEdit?.setText("")
        ignoreSearchText = false
        query = ""
        filter = NodeFilter.ALL
        context?.let { updateChips(Palette(it)) }
        val imm = requireContext().getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(searchEdit?.windowToken, 0)
        searchEdit?.clearFocus()
    }

    private fun scrollTop() {
        recycler?.scrollToPosition(0)
    }

    // ---- Node detail -----------------------------------------------------------

    private fun showNodeDetail(node: VpnNode) {
        val ctx = requireContext()
        val p = Palette(ctx)
        val adapter = ProviderRegistry.adapterFor(node)
        val canConnect = adapter?.canConnect == true
        val dialog = android.app.Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val wrap = ScrollView(ctx).apply {
            isFillViewport = false
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            setPadding(ctx.dp(18), ctx.dp(18), ctx.dp(18), ctx.dp(18))
        }
        val card = GlassCardView(ctx, radiusDp = 30f, strong = true)
        card.background = p.modalDrawable(30f)
        card.elevation = ctx.dpf(8f)
        card.roundOutline(ctx.dp(30))
        card.setPadding(ctx.dp(18), ctx.dp(16), ctx.dp(18), ctx.dp(18))
        wrap.addView(card, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER
        ))
        dialog.setContentView(wrap, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Title row.
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleCol.addView(ctx.textView(node.name, 19f, p.textPrimary, bold = true).apply {
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        val country = geo?.country(node.countryCode)
        val countryName = country?.let { geo?.displayCountryName(it, resources.configuration.locales[0]) } ?: node.countryCode
        val regionName = node.regionName ?: geo?.region(node.countryCode, node.regionCode)?.name ?: node.regionCode
        titleCol.addView(ctx.textView("$countryName · $regionName · ${node.city}", 11.5f, p.textSecondary).apply {
            maxLines = 2
            setPadding(0, ctx.dp(4), 0, 0)
        })
        header.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val favorite = ImageView(ctx).apply {
            setImageResource(if (node.favorite) R.drawable.ic_star else R.drawable.ic_star_outline)
            setColorFilter(if (node.favorite) p.accent else p.textTertiary)
            setPadding(ctx.dp(9), ctx.dp(9), ctx.dp(9), ctx.dp(9))
            background = p.ripple(ColorDrawable(Color.TRANSPARENT), 22f)
            isClickable = true
            isFocusable = true
            contentDescription = ctx.getString(if (node.favorite) R.string.nodes_detail_favorite_remove else R.string.nodes_detail_favorite_add)
            setOnClickListener {
                NodeRepository.toggleNodeFavorite(node)
                rebuildRows()
                val nowFav = NodeRepository.isFavoriteNode(node.id)
                setImageResource(if (nowFav) R.drawable.ic_star else R.drawable.ic_star_outline)
                setColorFilter(if (nowFav) p.accent else p.textTertiary)
                contentDescription = ctx.getString(if (nowFav) R.string.nodes_detail_favorite_remove else R.string.nodes_detail_favorite_add)
            }
        }
        header.addView(favorite, LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)))
        val close = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(p.textSecondary)
            setPadding(ctx.dp(9), ctx.dp(9), ctx.dp(9), ctx.dp(9))
            background = p.ripple(ColorDrawable(Color.TRANSPARENT), 20f)
            isClickable = true
            isFocusable = true
            contentDescription = ctx.getString(R.string.nodes_detail_close)
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(close, LinearLayout.LayoutParams(ctx.dp(44), ctx.dp(44)))
        card.addView(header)

        fun row(label: String, value: String, valueColor: Int? = null, maxLines: Int = 2) {
            val line = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, ctx.dp(10), 0, ctx.dp(10))
            }
            line.addView(ctx.textView(label, 11.5f, p.textSecondary), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f))
            line.addView(ctx.textView(value, 12.5f, valueColor ?: p.textPrimary, medium = true).apply {
                gravity = Gravity.END
                this.maxLines = maxLines
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f))
            card.addView(line)
        }
        card.addView(ctx.dividerView())
        row(getString(R.string.nodes_detail_provider), adapter?.displayName ?: node.providerId)
        row(getString(R.string.nodes_detail_status), statusText(ctx, node.health), statusColor(p, node.health))
        row(getString(R.string.nodes_detail_latency), node.latencyMs?.let { ctx.getString(R.string.nodes_latency_ms, it) } ?: ctx.getString(R.string.nodes_untested))
        row(getString(R.string.nodes_detail_endpoint), node.endpoint, maxLines = 2)
        card.addView(ctx.dividerView())

        val backups = NodeRepository.backupsFor(node)
        card.addView(ctx.textView(getString(R.string.nodes_detail_backups), 11.5f, p.textSecondary, medium = true).apply {
            letterSpacing = 0.08f
            setPadding(0, ctx.dp(12), 0, ctx.dp(5))
        })
        card.addView(ctx.textView(
            if (backups.isEmpty()) getString(R.string.nodes_detail_no_backups) else backups.joinToString(" · ") { it.name },
            12f, p.textPrimary,
        ).apply {
            maxLines = 3
            setLineSpacing(0f, 1.08f)
        })

        if (!canConnect) {
            val note = TextView(ctx).apply {
                text = getString(R.string.nodes_detail_adapter_unavailable)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setTextColor(p.textSecondary)
                setLineSpacing(0f, 1.1f)
                setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(10))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = ctx.dpf(16f)
                    setColor(p.accentSoft)
                    setStroke(ctx.dp(1), p.withAlpha(p.accent, 0.20f))
                }
                maxLines = 4
            }
            card.addView(note, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ctx.dp(12)
            })
        }

        val primary = GlassButton(ctx, variant = ButtonVariant.PRIMARY).apply {
            text = getString(if (canConnect) R.string.nodes_detail_connect else R.string.nodes_detail_connect)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            minHeight = ctx.dp(50)
            minimumHeight = ctx.dp(50)
            isEnabled = canConnect
            setOnClickListener {
                dialog.dismiss()
                (activity as? MainActivity)?.requestNodeSwitch(node)
            }
        }
        card.addView(primary, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(50)).apply {
            topMargin = ctx.dp(14)
        })

        val secondaryRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ctx.dp(10), 0, 0)
        }
        val testBtn = GlassButton(ctx, variant = ButtonVariant.SECONDARY).apply {
            text = getString(R.string.nodes_detail_test)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            minHeight = ctx.dp(46)
            minimumHeight = ctx.dp(46)
            setPadding(ctx.dp(10), ctx.dp(8), ctx.dp(10), ctx.dp(8))
            setOnClickListener { testLatency(node, adapter) }
        }
        val backupBtn = GlassButton(ctx, variant = ButtonVariant.SECONDARY).apply {
            text = getString(R.string.nodes_detail_manage_backups)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            minHeight = ctx.dp(46)
            minimumHeight = ctx.dp(46)
            setPadding(ctx.dp(10), ctx.dp(8), ctx.dp(10), ctx.dp(8))
            setOnClickListener {
                dialog.dismiss()
                pickBackups(node)
            }
        }
        secondaryRow.addView(testBtn, LinearLayout.LayoutParams(0, ctx.dp(46), 1f).apply { marginEnd = ctx.dp(6) })
        secondaryRow.addView(backupBtn, LinearLayout.LayoutParams(0, ctx.dp(46), 1f).apply { marginStart = ctx.dp(6) })
        card.addView(secondaryRow)

        wrap.setOnClickListener { dialog.dismiss() }
        card.setOnClickListener { }
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { dimAmount = 0.38f }
        }
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun statusText(ctx: Context, health: NodeHealth): String = ctx.getString(
        when (health) {
            NodeHealth.AVAILABLE -> R.string.nodes_node_available
            NodeHealth.UNAVAILABLE -> R.string.nodes_node_unavailable
            NodeHealth.CONNECTING -> R.string.nodes_node_connecting
            NodeHealth.CONNECTED -> R.string.nodes_node_connected
            NodeHealth.TESTING -> R.string.nodes_node_testing
            NodeHealth.UNKNOWN -> R.string.nodes_node_unknown
        }
    )

    private fun statusColor(p: Palette, health: NodeHealth): Int = when (health) {
        NodeHealth.AVAILABLE, NodeHealth.CONNECTED -> p.success
        NodeHealth.UNAVAILABLE -> p.danger
        NodeHealth.CONNECTING, NodeHealth.TESTING -> p.accent
        NodeHealth.UNKNOWN -> p.textTertiary
    }

    private fun testLatency(node: VpnNode, adapter: com.iknalos.warpgo.vpn.NodeProviderAdapter?) {
        if (adapter == null || !adapter.canConnect) {
            Toast.makeText(requireContext(), R.string.nodes_detail_test_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        lifecycleScope.launch {
            val latency = withContext(Dispatchers.IO) { runCatching { adapter.measureLatency(node.id) }.getOrNull() }
            if (latency != null) {
                NodeRepository.setHealth(node.id, NodeHealthInfo(NodeHealth.AVAILABLE, latency, System.currentTimeMillis()))
                rebuildRows()
                Toast.makeText(requireContext(), getString(R.string.nodes_detail_latency) + ": " + getString(R.string.nodes_latency_ms, latency), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), R.string.nodes_detail_test_unavailable, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun pickBackups(node: VpnNode) {
        val ctx = requireContext()
        val candidates = NodeRepository.nodesForProvider(node.providerId).filter { it.id != node.id }
        if (candidates.isEmpty()) {
            AlertDialog.Builder(ctx)
                .setTitle(getString(R.string.nodes_backup_picker_title, node.name))
                .setMessage(R.string.nodes_backup_picker_none)
                .setPositiveButton(R.string.common_ok, null)
                .show()
            return
        }
        val checked = BooleanArray(candidates.size) { NodeRepository.backupsFor(node).any { b -> b.id == candidates[it].id } }
        AlertDialog.Builder(ctx)
            .setTitle(getString(R.string.nodes_backup_picker_title, node.name))
            .setMessage(R.string.nodes_backup_picker_sub)
            .setMultiChoiceItems(candidates.map { it.name }.toTypedArray(), checked) { _, which, isChecked -> checked[which] = isChecked }
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_save) { _, _ ->
                NodeRepository.setBackups(node, candidates.filterIndexed { i, _ -> checked[i] }.map { it.id })
                rebuildRows()
                Toast.makeText(ctx, R.string.nodes_backup_saved, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    // ---- lifecycle & state ------------------------------------------------------

    override fun onResume() {
        super.onResume()
        TunnelController.addListener(this)
        if (!loading) rebuildRows()
    }

    override fun onPause() {
        TunnelController.removeListener(this)
        super.onPause()
    }

    override fun onDestroyView() {
        handler.removeCallbacks(searchRunnable)
        super.onDestroyView()
    }

    override fun onTunnelChanged(snapshot: TunnelController.Snapshot) {
        if (!isAdded) return
        if (filter == NodeFilter.ALL && query.isBlank() && lastRows.firstOrNull() is NodeRow.BuiltInWarp) {
            adapter?.notifyItemChanged(0)
        }
    }
}
