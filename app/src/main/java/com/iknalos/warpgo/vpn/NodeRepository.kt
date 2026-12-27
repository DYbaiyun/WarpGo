package com.iknalos.warpgo.vpn

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ProviderRecord(
    val id: String,
    val name: String,
    val importedAt: Long,
    val nodeCount: Int,
)

/**
 * Single source of truth for imported provider metadata, favorites and backup
 * links. Secrets live only in CredentialVault. No node is generated here.
 */
object NodeRepository {
    private const val META_FILE = "imported_nodes.json"
    private const val DATA_PREFS = "node_data"
    private const val K_FAVORITE_NODES = "favorite_nodes"
    private const val K_FAVORITE_COUNTRIES = "favorite_countries"
    private const val K_USER_BACKUPS = "user_backups"
    private const val VAULT_PREFIX = "node:"

    private val lock = Any()
    @Volatile private var loaded = false
    @Volatile private var appContext: Context? = null
    @Volatile private var nodes: List<VpnNode> = emptyList()
    @Volatile private var providers: List<ProviderRecord> = emptyList()
    private val favoriteNodes = ConcurrentHashMap.newKeySet<String>()
    private val favoriteCountries = ConcurrentHashMap.newKeySet<String>()
    private val userBackups = ConcurrentHashMap<String, MutableSet<String>>()
    @Volatile private var regionCountCache: Map<String, IntArray> = emptyMap()
    @Volatile private var cityCountCache: Map<String, IntArray> = emptyMap()

    fun load(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            appContext = context.applicationContext
            restoreMetadata(context.applicationContext)
            restoreUserData(context.applicationContext)
            rebuildDerived()
            loaded = true
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(DATA_PREFS, Context.MODE_PRIVATE)

    private fun metaFile(context: Context) = File(context.filesDir, META_FILE)

    @Synchronized
    private fun restoreMetadata(context: Context) {
        val file = metaFile(context)
        if (!file.exists()) {
            nodes = emptyList()
            providers = emptyList()
            return
        }
        val root = runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrNull()
        if (root == null) {
            nodes = emptyList()
            providers = emptyList()
            return
        }
        val result = ArrayList<VpnNode>()
        val records = ArrayList<ProviderRecord>()
        val arr = root.optJSONArray("providers") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val providerId = p.optString("id")
            if (providerId.isBlank()) continue
            val nArr = p.optJSONArray("nodes") ?: JSONArray()
            var count = 0
            for (j in 0 until nArr.length()) {
                val n = nArr.optJSONObject(j) ?: continue
                val id = n.optString("id")
                if (id.isBlank()) continue
                val backups = ArrayList<String>()
                n.optJSONArray("backupNodeIds")?.let { b ->
                    for (k in 0 until b.length()) b.optString(k).takeIf { it.isNotBlank() }?.let { backups += it }
                }
                result += VpnNode(
                    id = id,
                    providerId = providerId,
                    providerNodeId = n.optString("providerNodeId"),
                    name = n.optString("name"),
                    countryCode = n.optString("countryCode").uppercase(Locale.ROOT),
                    regionCode = n.optString("regionCode").uppercase(Locale.ROOT),
                    regionName = n.optString("regionName").takeIf { it.isNotBlank() },
                    city = n.optString("city"),
                    protocol = n.optString("protocol"),
                    endpoint = n.optString("endpoint"),
                    backupNodeIds = backups,
                    health = NodeHealth.UNKNOWN,
                )
                count++
            }
            records += ProviderRecord(providerId, p.optString("name"), p.optLong("importedAt"), count)
        }
        nodes = result
        providers = records.toList()
    }

    @Synchronized
    private fun restoreUserData(context: Context) {
        val p = prefs(context)
        favoriteNodes.clear()
        favoriteCountries.clear()
        userBackups.clear()
        runCatching {
            JSONArray(p.getString(K_FAVORITE_NODES, "[]") ?: "[]").let { arr ->
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { favoriteNodes += it }
            }
        }
        runCatching {
            JSONArray(p.getString(K_FAVORITE_COUNTRIES, "[]") ?: "[]").let { arr ->
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { favoriteCountries += it.uppercase(Locale.ROOT) }
            }
        }
        runCatching {
            JSONObject(p.getString(K_USER_BACKUPS, "{}") ?: "{}").let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val set = ConcurrentHashMap.newKeySet<String>()
                    obj.optJSONArray(key)?.let { arr ->
                        for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let { set += it }
                    }
                    if (set.isNotEmpty()) userBackups[key] = set
                }
            }
        }
    }

    private fun rebuildDerived() {
        val backupIds = HashSet<String>()
        nodes.forEach { backupIds += it.backupNodeIds }
        userBackups.values.forEach { backupIds += it }
        nodes = nodes.map { node ->
            node.copy(
                favorite = favoriteNodes.contains(node.id),
                isBackup = backupIds.contains(node.id),
            )
        }
        invalidateCounts()
    }

    private fun invalidateCounts() {
        regionCountCache = emptyMap()
        cityCountCache = emptyMap()
    }

    private fun ensureCounts() {
        if (regionCountCache.isNotEmpty() || nodes.isEmpty()) return
        val regions = HashMap<String, IntArray>()
        val cities = HashMap<String, IntArray>()
        for (n in nodes) {
            val available = if (n.health == NodeHealth.AVAILABLE) 1 else 0
            val rk = "${n.countryCode.uppercase(Locale.ROOT)}|${n.regionCode.uppercase(Locale.ROOT)}"
            val r = regions.getOrPut(rk) { IntArray(2) }
            r[0] += available
            r[1] += 1
            val ck = "$rk|${GeoCatalog.normalize(n.city)}"
            val c = cities.getOrPut(ck) { IntArray(2) }
            c[0] += available
            c[1] += 1
        }
        regionCountCache = regions
        cityCountCache = cities
    }

    fun regionCount(countryCode: String, regionCode: String): Pair<Int, Int> {
        ensureCounts()
        val arr = regionCountCache["${countryCode.uppercase(Locale.ROOT)}|${regionCode.uppercase(Locale.ROOT)}"] ?: return 0 to 0
        return arr[0] to arr[1]
    }

    fun cityCount(countryCode: String, regionCode: String, city: String): Pair<Int, Int> {
        ensureCounts()
        val key = "${countryCode.uppercase(Locale.ROOT)}|${regionCode.uppercase(Locale.ROOT)}|${GeoCatalog.normalize(city)}"
        val arr = cityCountCache[key] ?: return 0 to 0
        return arr[0] to arr[1]
    }

    private fun persistMetadata() {
        val context = appContext ?: return
        val root = JSONObject().put("version", 1)
        val pArr = JSONArray()
        providers.forEach { record ->
            val pObj = JSONObject()
                .put("id", record.id)
                .put("name", record.name)
                .put("importedAt", record.importedAt)
            val nArr = JSONArray()
            nodes.filter { it.providerId == record.id }.forEach { n ->
                val o = JSONObject()
                    .put("id", n.id)
                    .put("providerNodeId", n.providerNodeId)
                    .put("name", n.name)
                    .put("countryCode", n.countryCode)
                    .put("regionCode", n.regionCode)
                    .put("city", n.city)
                    .put("protocol", n.protocol)
                    .put("endpoint", n.endpoint)
                n.regionName?.let { o.put("regionName", it) }
                if (n.backupNodeIds.isNotEmpty()) o.put("backupNodeIds", JSONArray(n.backupNodeIds))
                nArr.put(o)
            }
            pObj.put("nodes", nArr)
            pArr.put(pObj)
        }
        root.put("providers", pArr)
        val file = metaFile(context)
        val tmp = File(file.parentFile, "$META_FILE.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    private fun persistUserData() {
        val context = appContext ?: return
        val backups = JSONObject()
        userBackups.forEach { (key, value) -> if (value.isNotEmpty()) backups.put(key, JSONArray(value)) }
        prefs(context).edit()
            .putString(K_FAVORITE_NODES, JSONArray(favoriteNodes).toString())
            .putString(K_FAVORITE_COUNTRIES, JSONArray(favoriteCountries).toString())
            .putString(K_USER_BACKUPS, backups.toString())
            .apply()
    }

    /** Removes imported providers/nodes and their encrypted secrets; country favorites stay. */
    @Synchronized
    fun removeAllProviders(context: Context) {
        load(context.applicationContext)
        val ctx = context.applicationContext
        nodes.forEach { CredentialVault.remove(ctx, VAULT_PREFIX + it.id) }
        CredentialVault.clear(ctx)
        nodes = emptyList()
        providers = emptyList()
        userBackups.clear()
        favoriteNodes.clear()
        invalidateCounts()
        val file = metaFile(ctx)
        if (file.exists()) file.delete()
        persistMetadata()
        persistUserData()
    }

    fun allNodes(): List<VpnNode> = nodes
    fun providers(): List<ProviderRecord> = providers
    fun providerCount(): Int = providers.size
    fun nodeCount(): Int = nodes.size
    fun nodesForProvider(providerId: String): List<VpnNode> = nodes.filter { it.providerId == providerId }
    fun node(nodeId: String): VpnNode? = nodes.firstOrNull { it.id == nodeId }
    fun totalForCountry(code: String): Int = nodes.count { it.countryCode.equals(code, true) }
    fun availableForCountry(code: String): Int = nodes.count { it.countryCode.equals(code, true) && it.health == NodeHealth.AVAILABLE }

    fun nodesForCountry(code: String): List<VpnNode> = nodes.filter { it.countryCode.equals(code, true) }

    fun nodesAt(countryCode: String, regionCode: String, city: String): List<VpnNode> =
        nodes.filter {
            it.countryCode.equals(countryCode, true) &&
                    it.regionCode.equals(regionCode, true) &&
                    GeoCatalog.normalize(it.city) == GeoCatalog.normalize(city)
        }

    fun isFavoriteNode(id: String): Boolean = favoriteNodes.contains(id)
    fun isFavoriteCountry(code: String): Boolean = favoriteCountries.contains(code.uppercase(Locale.ROOT))

    fun toggleFavoriteNode(id: String): Boolean {
        val now = if (favoriteNodes.remove(id)) false else favoriteNodes.add(id)
        rebuildDerived()
        persistUserData()
        return now
    }

    fun toggleFavoriteCountry(code: String): Boolean {
        val key = code.uppercase(Locale.ROOT)
        val now = if (favoriteCountries.remove(key)) false else favoriteCountries.add(key)
        persistUserData()
        return now
    }

    fun favoriteNodeCount(): Int = favoriteNodes.count { id -> nodes.any { it.id == id } }

    fun toggleNodeFavorite(node: VpnNode): Boolean = toggleFavoriteNode(node.id)

    fun backupsFor(node: VpnNode): List<VpnNode> {
        val ids = LinkedHashSet<String>()
        ids += node.backupNodeIds
        userBackups[node.id]?.let { ids += it }
        ids.remove(node.id)
        return ids.mapNotNull { id -> nodes.firstOrNull { it.id == id && it.providerId == node.providerId } }
    }

    fun setBackups(primary: VpnNode, backupIds: List<String>) {
        val valid = backupIds.filter { id ->
            id != primary.id && nodes.any { it.id == id && it.providerId == primary.providerId }
        }.distinct()
        if (valid.isEmpty()) userBackups.remove(primary.id) else userBackups[primary.id] = ConcurrentHashMap.newKeySet<String>().also { it += valid }
        rebuildDerived()
        persistUserData()
    }

    fun configFor(nodeId: String): NodeConfig? {
        val context = appContext ?: return null
        val node = node(nodeId) ?: return null
        return NodeConfig(
            nodeId = nodeId,
            protocol = node.protocol,
            endpoint = node.endpoint,
            sensitiveJson = CredentialVault.get(context, VAULT_PREFIX + nodeId),
        )
    }

    fun setHealth(nodeId: String, info: NodeHealthInfo) {
        nodes = nodes.map {
            if (it.id == nodeId) it.copy(health = info.health, latencyMs = info.latencyMs, healthCheckedAt = info.checkedAt)
            else it
        }
    }

    fun setAllHealth(updates: Map<String, NodeHealthInfo>) {
        if (updates.isEmpty()) return
        nodes = nodes.map { it.copy(health = updates[it.id]?.health ?: it.health, latencyMs = updates[it.id]?.latencyMs ?: it.latencyMs, healthCheckedAt = updates[it.id]?.checkedAt ?: it.healthCheckedAt) }
        invalidateCounts()
    }

    fun clearHealth() {
        nodes = nodes.map { it.copy(health = NodeHealth.UNKNOWN, latencyMs = null, healthCheckedAt = null) }
        invalidateCounts()
    }

    @Synchronized
    fun importJson(context: Context, jsonText: String): ImportSummary {
        load(context.applicationContext)
        val catalog = GeoCatalog.load(context.applicationContext)
        val parsed = NodeCatalogParser.parse(jsonText, catalog.countries.map { it.code }.toSet())
        val now = System.currentTimeMillis()
        val existingSameProvider = nodes.filter { it.providerId == parsed.providerId }
        existingSameProvider.forEach { CredentialVault.remove(context, VAULT_PREFIX + it.id) }
        val validLocal = parsed.nodes.map { it.providerNodeId }.toSet()
        val fullIds = parsed.nodes.map { "${parsed.providerId}:${it.providerNodeId}" }.toSet()
        val imported = parsed.nodes.map { pn ->
            val fullId = "${parsed.providerId}:${pn.providerNodeId}"
            pn.sensitiveJson?.let { CredentialVault.put(context, VAULT_PREFIX + fullId, it) }
            VpnNode(
                id = fullId,
                providerId = parsed.providerId,
                providerNodeId = pn.providerNodeId,
                name = pn.name,
                countryCode = pn.countryCode,
                regionCode = pn.regionCode,
                regionName = pn.regionName,
                city = pn.city,
                protocol = pn.protocol,
                endpoint = pn.endpoint,
                backupNodeIds = pn.backupNodeIds.filter { it in validLocal }
                    .map { "${parsed.providerId}:$it" }
                    .filter { it in fullIds },
                health = NodeHealth.UNKNOWN,
            )
        }
        // Drop user backup links that point into the replaced provider set.
        nodes.filter { it.providerId == parsed.providerId }.forEach { userBackups.remove(it.id) }
        nodes = nodes.filter { it.providerId != parsed.providerId } + imported
        providers = providers.filter { it.id != parsed.providerId } + ProviderRecord(parsed.providerId, parsed.providerName, now, imported.size)
        providers = providers.sortedBy { it.name.lowercase(Locale.ROOT) }
        nodes = nodes.sortedWith(compareBy({ it.providerId }, { it.name.lowercase(Locale.ROOT) }))
        rebuildDerived()
        persistMetadata()
        persistUserData()
        return ImportSummary(parsed.providerId, parsed.providerName, imported.size)
    }

    /** Adds provider-defined locations when GeoNames has no matching region/city. */
    fun regionsFor(countryCode: String): List<RegionView> {
        val context = appContext ?: return emptyList()
        val geoCountry = GeoCatalog.load(context).country(countryCode)
        class MutableCity(val name: String, var population: Int = 0, var total: Int = 0, var available: Int = 0)
        class MutableRegion(val code: String, val name: String) {
            val cities = LinkedHashMap<String, MutableCity>()
            var total = 0
            var available = 0
        }
        val regions = LinkedHashMap<String, MutableRegion>()
        geoCountry?.regions?.forEach { region ->
            val mr = MutableRegion(region.code.uppercase(Locale.ROOT), region.name)
            region.cities.forEach { city ->
                mr.cities[GeoCatalog.normalize(city.name)] = MutableCity(city.name, city.population)
            }
            regions[mr.code] = mr
        }
        for (n in nodes.filter { it.countryCode.equals(countryCode, true) }) {
            val rc = n.regionCode.uppercase(Locale.ROOT).ifBlank { "00" }
            val mr = regions.getOrPut(rc) { MutableRegion(rc, n.regionName?.takeIf { it.isNotBlank() } ?: rc) }
            mr.total++
            if (n.health == NodeHealth.AVAILABLE) mr.available++
            val c = mr.cities.getOrPut(GeoCatalog.normalize(n.city)) { MutableCity(n.city) }
            c.total++
            if (n.health == NodeHealth.AVAILABLE) c.available++
        }
        return regions.values.map { mr ->
            RegionView(
                countryCode = countryCode.uppercase(Locale.ROOT),
                code = mr.code,
                name = mr.name,
                cities = mr.cities.values.map { CityView(it.name, it.population, it.total, it.available) },
                totalNodes = mr.total,
                availableNodes = mr.available,
            )
        }
    }
}
