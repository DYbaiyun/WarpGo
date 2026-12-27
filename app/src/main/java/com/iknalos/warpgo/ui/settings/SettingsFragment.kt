package com.iknalos.warpgo.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.iknalos.warpgo.AppPrefs
import com.iknalos.warpgo.BuildConfig
import com.iknalos.warpgo.R
import com.iknalos.warpgo.ThemeManager
import com.iknalos.warpgo.UpdateRepository
import com.iknalos.warpgo.WarpManager
import com.iknalos.warpgo.core.TunnelController
import com.iknalos.warpgo.ui.ButtonVariant
import com.iknalos.warpgo.ui.GlassButton
import com.iknalos.warpgo.ui.GlassCardView
import com.iknalos.warpgo.MainActivity
import com.iknalos.warpgo.ui.Palette
import com.iknalos.warpgo.ui.color
import com.iknalos.warpgo.ui.dividerView
import com.iknalos.warpgo.ui.dp
import com.iknalos.warpgo.ui.glassRow
import com.iknalos.warpgo.ui.iconBadge
import com.iknalos.warpgo.ui.iconView
import com.iknalos.warpgo.ui.ripple
import com.iknalos.warpgo.ui.roundOutline
import com.iknalos.warpgo.ui.sectionTitle
import com.iknalos.warpgo.ui.textView
import com.iknalos.warpgo.ui.themedSwitch
import com.iknalos.warpgo.update.UpdateInfo
import com.iknalos.warpgo.update.Updater
import com.iknalos.warpgo.vpn.NodeRepository
import com.iknalos.warpgo.vpn.ProviderRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class LangOption(val tag: String?, val label: String)

class SettingsFragment : Fragment() {
    private val languages = listOf(
        LangOption(null, ""),
        LangOption("zh-CN", "简体中文"),
        LangOption("zh-TW", "繁體中文"),
        LangOption("en", "English"),
        LangOption("ja", "日本語"),
        LangOption("ko", "한국어"),
        LangOption("fr", "Français"),
        LangOption("de", "Deutsch"),
        LangOption("es", "Español"),
        LangOption("pt", "Português"),
        LangOption("ru", "Русский"),
        LangOption("ar", "العربية"),
        LangOption("hi", "हिन्दी"),
        LangOption("id", "Bahasa Indonesia"),
        LangOption("tr", "Türkçe"),
        LangOption("it", "Italiano"),
        LangOption("nl", "Nederlands"),
        LangOption("th", "ไทย"),
        LangOption("vi", "Tiếng Việt"),
    )

    private var themeButtons: LinkedHashMap<String, TextView> = LinkedHashMap()
    private var languageSubtitle: TextView? = null
    private var failoverSwitch: SwitchCompat? = null
    private var favoritesSubtitle: TextView? = null
    private var providersSubtitle: TextView? = null
    private var updatesSubtitle: TextView? = null
    private var pendingApk: File? = null
    private val mainHandler = Handler(Looper.getMainLooper())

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

        root.addView(ctx.textView(getString(R.string.page_settings), 30f, p.textPrimary, bold = true))
        root.addView(ctx.textView(getString(R.string.page_settings_sub), 12.5f, p.textSecondary).apply {
            maxLines = 2
            setLineSpacing(0f, 1.08f)
            setPadding(0, ctx.dp(5), 0, 0)
        })

        // Appearance
        root.addView(ctx.sectionTitle(getString(R.string.settings_appearance), 20))
        val appearance = GlassCardView(ctx, radiusDp = 26f)
        appearance.setPadding(ctx.dp(16), ctx.dp(16), ctx.dp(16), ctx.dp(12))
        root.addView(appearance, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        appearance.addView(ctx.textView(getString(R.string.settings_theme), 13.5f, p.textPrimary, medium = true))
        val themeRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, ctx.dp(10), 0, ctx.dp(6))
        }
        val defs = listOf(
            AppPrefs.THEME_LIGHT to R.string.settings_theme_light,
            AppPrefs.THEME_DARK to R.string.settings_theme_dark,
            AppPrefs.THEME_SYSTEM to R.string.settings_theme_system,
        )
        defs.forEachIndexed { index, (value, res) ->
            val segment = ctx.textView(getString(res), 12f, p.textSecondary, medium = true).apply {
                gravity = Gravity.CENTER
                minHeight = ctx.dp(54)
                maxLines = 2
                setPadding(ctx.dp(6), ctx.dp(8), ctx.dp(6), ctx.dp(8))
                background = p.chipDrawable(false)
                roundOutline(ctx.dp(18))
                isClickable = true
                isFocusable = true
                setOnClickListener { chooseTheme(value) }
            }
            themeButtons[value] = segment
            themeRow.addView(segment, LinearLayout.LayoutParams(0, ctx.dp(54), 1f).apply {
                if (index > 0) marginStart = ctx.dp(6)
            })
        }
        appearance.addView(themeRow)
        appearance.addView(ctx.dividerView())
        languageSubtitle = ctx.textView("", 11.5f, p.textSecondary)
        appearance.addView(
            inlineRow(
                ctx, p, R.drawable.ic_translate, getString(R.string.settings_language),
                null, languageSubtitle,
            ) { showLanguageDialog() }
        )

        // Nodes
        root.addView(ctx.sectionTitle(getString(R.string.settings_nodes_section), 18))
        val failoverRow = buildSwitchRow(ctx, p)
        failoverSwitch = failoverRow.second
        root.addView(failoverRow.first)

        val favRow = ctx.glassRow(R.drawable.ic_star, getString(R.string.settings_favorites), "") {
            (activity as? MainActivity)?.showFavorites()
        }
        favoritesSubtitle = favRow.findSubtitle()
        root.addView(favRow)

        val providerRow = ctx.glassRow(R.drawable.ic_upload, getString(R.string.settings_providers), "") {
            (activity as? MainActivity)?.openNodeImport()
        }
        providersSubtitle = providerRow.findSubtitle()
        root.addView(providerRow)

        // WARP
        root.addView(ctx.sectionTitle(getString(R.string.settings_warp_section), 18))
        root.addView(ctx.glassRow(R.drawable.ic_refresh, getString(R.string.settings_reset), getString(R.string.settings_reset_sub)) {
            confirmReset()
        })
        root.addView(ctx.glassRow(R.drawable.ic_copy, getString(R.string.settings_log), getString(R.string.settings_log_sub)) {
            showLog()
        })

        // App
        root.addView(ctx.sectionTitle(getString(R.string.settings_about), 18))
        val updateRow = ctx.glassRow(R.drawable.ic_download, getString(R.string.settings_updates), "") {
            onUpdateRowClicked()
        }
        updatesSubtitle = updateRow.findSubtitle()
        root.addView(updateRow)
        root.addView(ctx.glassRow(R.drawable.ic_bolt, getString(R.string.settings_shortcuts), getString(R.string.settings_shortcuts_sub), chevron = false))
        root.addView(ctx.glassRow(R.drawable.ic_info, getString(R.string.settings_about), getString(R.string.settings_about_sub)) {
            showAbout()
        })

        return scroll
    }

    private fun inlineRow(
        ctx: Context,
        p: Palette,
        iconRes: Int,
        title: String,
        subtitle: String?,
        subtitleView: TextView?,
        onClick: () -> Unit,
    ): LinearLayout {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(0), ctx.dp(12), ctx.dp(0), ctx.dp(12))
            minimumHeight = ctx.dp(64)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            background = p.ripple(ColorDrawable(android.graphics.Color.TRANSPARENT), 18f)
        }
        row.addView(ctx.iconBadge(iconRes, p.accent, p.accentSoft, 40, 20))
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(13), 0, ctx.dp(6), 0)
        }
        texts.addView(ctx.textView(title, 14f, p.textPrimary, medium = true))
        val sub = subtitleView ?: ctx.textView(subtitle.orEmpty(), 11.5f, p.textSecondary)
        if (subtitleView == null) {
            sub.setPadding(0, ctx.dp(3), 0, 0)
            sub.maxLines = 2
            if (subtitle.isNullOrBlank()) sub.visibility = View.GONE
        }
        texts.addView(sub, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(ctx.iconView(R.drawable.ic_chevron_right, p.textTertiary, 18))
        return row
    }

    private fun buildSwitchRow(ctx: Context, p: Palette): Pair<LinearLayout, SwitchCompat> {
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(12), ctx.dp(12))
            minimumHeight = ctx.dp(64)
            background = p.ripple(p.cardDrawable(22f), 22f)
            roundOutline(ctx.dp(22))
            elevation = ctx.dp(1.5).toFloat()
        }
        row.addView(ctx.iconBadge(R.drawable.ic_shield, p.accent, p.accentSoft, 42, 21))
        val texts = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(14), 0, ctx.dp(8), 0)
        }
        texts.addView(ctx.textView(getString(R.string.settings_failover), 14.5f, p.textPrimary, medium = true).apply { maxLines = 2 })
        texts.addView(ctx.textView(getString(R.string.settings_failover_sub), 11.5f, p.textSecondary).apply {
            setPadding(0, ctx.dp(3), 0, 0)
            maxLines = 3
        })
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val switch = ctx.themedSwitch(AppPrefs.autoFailover(ctx))
        switch.contentDescription = getString(R.string.settings_failover)
        switch.setOnCheckedChangeListener { _, checked ->
            AppPrefs.setAutoFailover(ctx, checked)
            Toast.makeText(ctx, if (checked) R.string.settings_failover_on else R.string.settings_failover_off, Toast.LENGTH_SHORT).show()
        }
        row.addView(switch)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ctx.dp(10) }
        row.layoutParams = lp
        row.setOnClickListener { switch.toggle() }
        return row to switch
    }

    private fun chooseTheme(value: String) {
        val ctx = context ?: return
        if (AppPrefs.theme(ctx) == value) return
        ThemeManager.set(ctx.applicationContext, value)
    }

    private fun refreshThemeButtons(p: Palette) {
        val current = AppPrefs.theme(context ?: return)
        themeButtons.forEach { (value, view) ->
            val selected = value == current
            view.background = p.chipDrawable(selected)
            view.setTextColor(if (selected) p.chipSelectedText else p.textSecondary)
            view.isSelected = selected
        }
    }

    private fun currentLanguageTag(): String? {
        val list = AppCompatDelegate.getApplicationLocales()
        if (list.isEmpty) return null
        val loc = list[0] ?: return null
        val tag = loc.toLanguageTag()
        return when {
            tag.startsWith("zh-Hans") -> "zh-CN"
            tag.startsWith("zh-Hant") -> "zh-TW"
            tag.startsWith("in") -> "id"
            else -> tag
        }
    }

    private fun languageLabel(tag: String?): String {
        if (tag == null) return getString(R.string.settings_language_system)
        return languages.firstOrNull { it.tag != null && (it.tag.equals(tag, true) || Localeish.sameLanguage(it.tag!!, tag)) }?.label ?: tag
    }

    private fun showLanguageDialog() {
        val ctx = context ?: return
        val titles = arrayOf(getString(R.string.settings_language_system)) + languages.drop(1).map { it.label }.toTypedArray()
        val current = currentLanguageTag()
        val selected = if (current == null) 0 else languages.indexOfFirst {
            it.tag != null && (it.tag.equals(current, true) || Localeish.sameLanguage(it.tag, current))
        }.coerceAtLeast(0)
        AlertDialog.Builder(ctx)
            .setTitle(R.string.settings_language_title)
            .setSingleChoiceItems(titles, selected) { dialog, which ->
                dialog.dismiss()
                val tag = languages[which].tag
                if (tag == null) {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
                } else {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                }
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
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
        val p = Palette(ctx)
        val log = WarpManager.logs().ifBlank { getString(R.string.network_log_empty) }
        val view = TextView(ctx).apply {
            text = log
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(p.textPrimary)
            setPadding(ctx.dp(18), ctx.dp(12), ctx.dp(18), ctx.dp(12))
            setLineSpacing(0f, 1.1f)
        }
        val scroll = ScrollView(ctx).apply { addView(view) }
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

    // ---- update flow ----------------------------------------------------------

    private fun onUpdateRowClicked() {
        val ctx = context ?: return
        val info = UpdateRepository.available(ctx)
        if (info != null) showUpdateDialog(info) else manualCheck()
    }

    private fun refreshUpdateRow() {
        val ctx = context ?: return
        val info = UpdateRepository.available(ctx)
        updatesSubtitle?.text = if (info != null) {
            getString(R.string.settings_updates_available, info.version.ifBlank { info.build.toString() })
        } else {
            getString(R.string.settings_updates_sub)
        }
        updatesSubtitle?.setTextColor(if (info != null) Palette(ctx).accent else Palette(ctx).textSecondary)
    }

    private fun manualCheck() {
        val ctx = context ?: return
        lifecycleScope.launch {
            UpdateRepository.check(manual = true)
            refreshUpdateRow()
            val info = UpdateRepository.available(ctx)
            if (info != null) {
                showUpdateDialog(info)
            } else {
                val err = UpdateRepository.lastError
                if (err != null) {
                    Toast.makeText(ctx, getString(R.string.update_check_failed, err), Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(ctx, R.string.update_uptodate, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showUpdateDialog(info: UpdateInfo) {
        val ctx = context ?: return
        val message = buildString {
            append(getString(R.string.update_available_title, info.version.ifBlank { info.build.toString() }))
            if (info.notes.isNotBlank()) {
                append("\n\n")
                append(getString(R.string.update_notes, info.notes))
            }
        }
        AlertDialog.Builder(ctx)
            .setTitle(R.string.settings_updates)
            .setMessage(message)
            .setNegativeButton(R.string.update_later, null)
            .setPositiveButton(R.string.update_now) { _, _ -> startUpdate(info) }
            .show()
    }

    private fun startUpdate(info: UpdateInfo) {
        val ctx = context ?: return
        val p = Palette(ctx)
        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(22), ctx.dp(10), ctx.dp(22), ctx.dp(4))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val text = ctx.textView(getString(R.string.update_progress, 0), 12.5f, p.textSecondary).apply { gravity = Gravity.CENTER }
        val bar = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            max = 1000
            progressTintList = android.content.res.ColorStateList.valueOf(p.accent)
            indeterminateTintList = android.content.res.ColorStateList.valueOf(p.accent)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.dp(12)).apply {
                topMargin = ctx.dp(14)
            }
        }
        column.addView(text, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        column.addView(bar)
        val dialog = AlertDialog.Builder(ctx)
            .setTitle(R.string.settings_updates)
            .setView(column)
            .setCancelable(false)
            .create()
        dialog.show()
        lifecycleScope.launch {
            try {
                val apk = withContext(Dispatchers.IO) {
                    Updater.download(ctx.applicationContext, info) { progress ->
                        mainHandler.post {
                            bar.isIndeterminate = progress < 0
                            if (progress >= 0) {
                                bar.progress = (progress * 1000).toInt()
                                text.text = getString(R.string.update_progress, (progress * 100).toInt())
                            }
                        }
                    }
                }
                dialog.dismiss()
                if (Updater.canInstall(ctx)) {
                    Updater.install(ctx, apk)
                } else {
                    pendingApk = apk
                    Toast.makeText(ctx, R.string.update_permission, Toast.LENGTH_LONG).show()
                    Updater.openInstallPermission(ctx)
                }
            } catch (e: Exception) {
                dialog.dismiss()
                Toast.makeText(ctx, getString(R.string.update_failed, e.message ?: getString(R.string.common_unknown_error)), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showAbout() {
        val ctx = context ?: return
        val body = buildString {
            append(getString(R.string.settings_about_body)).append("\n\n")
            append(getString(R.string.settings_about_core)).append("\n\n")
            append(getString(R.string.settings_about_geo)).append("\n\n")
            append(getString(R.string.settings_about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
        }
        AlertDialog.Builder(ctx)
            .setTitle(R.string.settings_about_title)
            .setIcon(R.drawable.ic_warpgo_logo)
            .setMessage(body)
            .setPositiveButton(R.string.settings_close, null)
            .show()
    }

    private fun LinearLayout.findSubtitle(): TextView? {
        val texts = getChildAt(1) as? LinearLayout ?: return null
        return if (texts.childCount > 1) texts.getChildAt(1) as? TextView else null
    }

    fun refreshData() {
        val ctx = context ?: return
        val p = Palette(ctx)
        refreshThemeButtons(p)
        languageSubtitle?.text = getString(R.string.settings_language_current, languageLabel(currentLanguageTag()))
        failoverSwitch?.isChecked = AppPrefs.autoFailover(ctx)
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { ProviderRegistry.load(ctx.applicationContext) }
            }
            if (!isAdded) return@launch
            favoritesSubtitle?.text = getString(R.string.settings_favorites_sub, NodeRepository.favoriteNodeCount())
            val providers = NodeRepository.providerCount()
            providersSubtitle?.text = if (providers > 0) {
                getString(R.string.nodes_provider_banner_connected, providers, NodeRepository.nodeCount())
            } else {
                getString(R.string.settings_providers_sub, 0)
            }
            refreshUpdateRow()
        }
        lifecycleScope.launch {
            UpdateRepository.check(manual = false)
            if (isAdded) refreshUpdateRow()
        }
        refreshUpdateRow()
    }

    override fun onResume() {
        super.onResume()
        val ctx = context ?: return
        refreshData()
        pendingApk?.let { apk ->
            if (Updater.canInstall(ctx)) {
                pendingApk = null
                Updater.install(ctx, apk)
            }
        }
    }
}

private object Localeish {
    fun sameLanguage(a: String, b: String): Boolean {
        val la = java.util.Locale.forLanguageTag(a)
        val lb = java.util.Locale.forLanguageTag(b)
        return la.language == lb.language && (la.country == lb.country || lb.country.isEmpty())
    }
}
