package com.iknalos.warpgo.vpn

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/** Keeps one independent adapter per provider id. */
object ProviderRegistry {
    private val adapters = ConcurrentHashMap<String, NodeProviderAdapter>()
    private val builtIn = CloudflareWarpProviderAdapter()

    fun load(context: Context) {
        NodeRepository.load(context)
        adapters.clear()
        adapters.putIfAbsent(builtIn.id, builtIn)
        synchronizeWithRepository()
    }

    fun synchronizeWithRepository() {
        val known = NodeRepository.providers().map { it.id }.toSet()
        adapters.keys.filter { it != builtIn.id && it !in known }.forEach { adapters.remove(it) }
        NodeRepository.providers().forEach { record ->
            adapters.computeIfAbsent(record.id) { ImportedCatalogProviderAdapter(record.id, record.name) }
        }
    }

    fun builtInWarp(): NodeProviderAdapter = builtIn

    fun adapter(providerId: String): NodeProviderAdapter? {
        if (providerId == builtIn.id) return builtIn
        return adapters[providerId]
    }

    fun adapterFor(node: VpnNode): NodeProviderAdapter? = adapter(node.providerId)

    fun canSwitch(node: VpnNode): Boolean {
        val adapter = adapterFor(node) ?: return false
        return adapter.canConnect && adapter.supportsGeographicNodes
    }

    fun importedProviderCount(): Int = adapters.keys.count { it != builtIn.id }
}
