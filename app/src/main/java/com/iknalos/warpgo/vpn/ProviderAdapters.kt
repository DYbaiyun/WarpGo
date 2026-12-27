package com.iknalos.warpgo.vpn

import android.content.Context
import com.iknalos.warpgo.core.TunnelController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeps the built-in Cloudflare WARP capability clearly separate from geo nodes. */
class CloudflareWarpProviderAdapter : NodeProviderAdapter {
    override val id: String = "cloudflare-warp"
    override val displayName: String = "Cloudflare WARP"
    override val supportsGeographicNodes: Boolean = false
    override val canConnect: Boolean = false

    override suspend fun fetchCatalog(): List<VpnNode> = emptyList()
    override suspend fun fetchConfig(nodeId: String): NodeConfig? = null
    override suspend fun queryStatus(nodeIds: List<String>): Map<String, NodeHealthInfo> = emptyMap()
    override suspend fun measureLatency(nodeId: String): Long? = null
    override suspend fun connect(context: Context, node: VpnNode): ProviderResult =
        ProviderResult(false, "Built-in WARP is controlled from the Home page; it has no geographic nodes.")
    override suspend fun disconnect(context: Context): ProviderResult =
        ProviderResult(TunnelController.disconnect(context))
    override suspend fun switchNode(context: Context, node: VpnNode): ProviderResult = connect(context, node)
}

/**
 * Adapter for imported warpgo.nodes.v1 catalogs. It is honest about its limits:
 * metadata and encrypted credentials can be stored, but without a live provider
 * endpoint/auth implementation it cannot verify or switch nodes.
 */
class ImportedCatalogProviderAdapter(
    private val providerId: String,
    displayLabel: String,
) : NodeProviderAdapter {
    override val id: String = providerId
    override val displayName: String = displayLabel
    override val supportsGeographicNodes: Boolean = true
    override val canConnect: Boolean = false

    override suspend fun fetchCatalog(): List<VpnNode> =
        withContext(Dispatchers.IO) { NodeRepository.nodesForProvider(providerId) }

    override suspend fun fetchConfig(nodeId: String): NodeConfig? =
        withContext(Dispatchers.IO) { NodeRepository.configFor(nodeId) }

    override suspend fun queryStatus(nodeIds: List<String>): Map<String, NodeHealthInfo> =
        NodeRepository.nodesForProvider(providerId).associate { it.id to NodeHealthInfo(it.health, it.latencyMs, it.healthCheckedAt) }

    override suspend fun measureLatency(nodeId: String): Long? = null

    override suspend fun connect(context: Context, node: VpnNode): ProviderResult =
        ProviderResult(false, "This provider has no live adapter yet.")

    override suspend fun disconnect(context: Context): ProviderResult =
        ProviderResult(false, "This provider has no live adapter yet.")

    override suspend fun switchNode(context: Context, node: VpnNode): ProviderResult = connect(context, node)
}
