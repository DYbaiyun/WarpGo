package com.iknalos.warpgo.vpn

import org.json.JSONObject
import java.util.Locale

class NodeCatalogFormatException(message: String) : Exception(message)

data class ParsedNode(
    val providerNodeId: String,
    val name: String,
    val countryCode: String,
    val regionCode: String,
    val regionName: String?,
    val city: String,
    val protocol: String,
    val endpoint: String,
    val backupNodeIds: List<String>,
    val sensitiveJson: String?,
)

data class ParsedCatalog(
    val providerId: String,
    val providerName: String,
    val nodes: List<ParsedNode>,
)

/**
 * Strict parser for warpgo.nodes.v1. It never invents nodes and never accepts
 * status/latency claims from the file as "verified" runtime data. Secrets are
 * separated from the returned metadata and later encrypted by CredentialVault.
 */
object NodeCatalogParser {
    const val SCHEMA = "warpgo.nodes.v1"
    const val MAX_FILE_CHARS = 16 * 1024 * 1024
    const val MAX_NODES = 20_000

    private val providerIdRegex = Regex("[a-z0-9][a-z0-9-]{1,31}")
    private val nodeIdRegex = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
    private val protocolRegex = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,23}")
    private val countryRegex = Regex("[A-Za-z]{2}")

    @Throws(NodeCatalogFormatException::class)
    fun parse(jsonText: String, knownCountries: Set<String>): ParsedCatalog {
        if (jsonText.length > MAX_FILE_CHARS) throw NodeCatalogFormatException("Catalog is larger than 16 MB")
        val root = try {
            JSONObject(jsonText)
        } catch (e: Exception) {
            throw NodeCatalogFormatException("Malformed JSON: ${e.message}")
        }
        if (root.optString("schema") != SCHEMA) throw NodeCatalogFormatException("Expected schema $SCHEMA")
        val provider = root.optJSONObject("provider")
            ?: throw NodeCatalogFormatException("provider is required")
        val providerId = provider.optString("id").trim().lowercase(Locale.ROOT)
        if (!providerIdRegex.matches(providerId)) throw NodeCatalogFormatException("provider.id is invalid")
        if (providerId == "cloudflare-warp") throw NodeCatalogFormatException("cloudflare-warp is reserved for the built-in provider")
        val providerName = cleanText(provider.optString("name"), 80, "provider.name")
        val array = root.optJSONArray("nodes")
            ?: throw NodeCatalogFormatException("nodes is required")
        if (array.length() == 0) throw NodeCatalogFormatException("The catalog has no nodes")
        if (array.length() > MAX_NODES) throw NodeCatalogFormatException("The catalog exceeds $MAX_NODES nodes")

        val known = knownCountries.map { it.uppercase(Locale.ROOT) }.toSet()
        val seen = HashSet<String>()
        val nodes = ArrayList<ParsedNode>(array.length())
        for (i in 0 until array.length()) {
            val node = array.optJSONObject(i) ?: throw NodeCatalogFormatException("nodes[$i] is not an object")
            val nodeId = node.optString("id").trim()
            if (!nodeIdRegex.matches(nodeId)) throw NodeCatalogFormatException("nodes[$i].id is invalid")
            if (!seen.add(nodeId.lowercase(Locale.ROOT))) throw NodeCatalogFormatException("Duplicate node id: $nodeId")
            val name = cleanText(node.optString("name"), 80, "nodes[$i].name")
            val country = node.optString("countryCode").trim().uppercase(Locale.ROOT)
            if (!countryRegex.matches(country)) throw NodeCatalogFormatException("nodes[$i].countryCode is invalid")
            if (country !in known) throw NodeCatalogFormatException("Unknown country code: $country")
            val rawRegion = node.optString("regionCode").trim().uppercase(Locale.ROOT)
            val regionCode = normalizeRegion(country, rawRegion)
            val regionName = node.optString("regionName").trim().takeIf { it.isNotEmpty() }?.let { cleanText(it, 80, "nodes[$i].regionName") }
            val city = cleanText(node.optString("city"), 80, "nodes[$i].city")
            val protocol = cleanText(node.optString("protocol"), 24, "nodes[$i].protocol")
            if (!protocolRegex.matches(protocol)) throw NodeCatalogFormatException("nodes[$i].protocol is invalid")
            val endpoint = cleanText(node.optString("endpoint"), 255, "nodes[$i].endpoint")
            validateEndpoint(endpoint, i)
            val backups = ArrayList<String>()
            node.optJSONArray("backupNodeIds")?.let { arr ->
                if (arr.length() > 64) throw NodeCatalogFormatException("nodes[$i] has too many backups")
                for (j in 0 until arr.length()) {
                    val b = arr.optString(j).trim()
                    if (!nodeIdRegex.matches(b)) throw NodeCatalogFormatException("nodes[$i].backupNodeIds[$j] is invalid")
                    if (b != nodeId && b !in backups) backups += b
                }
            }
            val sensitive = JSONObject()
            node.optJSONObject("config")?.let {
                if (it.toString().length > 8192) throw NodeCatalogFormatException("nodes[$i].config is too large")
                sensitive.put("config", it)
            }
            node.optString("authToken").trim().takeIf { it.isNotEmpty() }?.let {
                if (it.length > 4096) throw NodeCatalogFormatException("nodes[$i].authToken is too large")
                sensitive.put("authToken", it)
            }
            nodes += ParsedNode(
                providerNodeId = nodeId,
                name = name,
                countryCode = country,
                regionCode = regionCode,
                regionName = regionName,
                city = city,
                protocol = protocol,
                endpoint = endpoint,
                backupNodeIds = backups,
                sensitiveJson = if (sensitive.length() == 0) null else sensitive.toString(),
            )
        }
        return ParsedCatalog(providerId, providerName, nodes)
    }

    private fun normalizeRegion(country: String, raw: String): String {
        if (raw.isEmpty()) return "00"
        if (!raw.matches(Regex("[A-Za-z0-9-]{1,20}"))) throw NodeCatalogFormatException("regionCode is invalid")
        val prefix = "$country-"
        return if (raw.startsWith(prefix)) raw.substring(prefix.length) else raw
    }

    private fun validateEndpoint(endpoint: String, index: Int) {
        if (endpoint.any { it.isWhitespace() } || endpoint.contains('/') || endpoint.contains('@')) {
            throw NodeCatalogFormatException("nodes[$index].endpoint is invalid")
        }
        val host: String
        val port: Int
        if (endpoint.startsWith("[")) {
            val end = endpoint.indexOf(']')
            if (end <= 1 || end + 1 >= endpoint.length || endpoint[end + 1] != ':') {
                throw NodeCatalogFormatException("nodes[$index].endpoint is invalid")
            }
            host = endpoint.substring(1, end)
            port = endpoint.substring(end + 2).toIntOrNull() ?: -1
            if (!host.contains(':')) throw NodeCatalogFormatException("nodes[$index].endpoint is invalid")
        } else {
            val colon = endpoint.lastIndexOf(':')
            if (colon <= 0) throw NodeCatalogFormatException("nodes[$index].endpoint must be host:port")
            host = endpoint.substring(0, colon)
            if (host.contains(':')) throw NodeCatalogFormatException("nodes[$index].endpoint is invalid")
            port = endpoint.substring(colon + 1).toIntOrNull() ?: -1
        }
        if (host.isBlank() || host.any { !(it.isLetterOrDigit() || it == '.' || it == '-' || it == ':' || it == '_') }) {
            throw NodeCatalogFormatException("nodes[$index].endpoint is invalid")
        }
        if (port !in 1..65535) throw NodeCatalogFormatException("nodes[$index].endpoint port is invalid")
    }

    private fun cleanText(value: String, max: Int, field: String): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) throw NodeCatalogFormatException("$field is required")
        if (trimmed.length > max) throw NodeCatalogFormatException("$field is too long")
        return trimmed
    }
}
