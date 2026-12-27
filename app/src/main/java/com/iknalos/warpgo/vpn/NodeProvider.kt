package com.iknalos.warpgo.vpn

import android.content.Context

/**
 * Every third-party node source implements this contract. [connect],
 * [disconnect], [switchNode] and [measureLatency] may only report success after
 * a real provider/tunnel operation; adapters must not invent results.
 */
interface NodeProviderAdapter {
    val id: String
    val displayName: String
    val supportsGeographicNodes: Boolean
    val canConnect: Boolean

    suspend fun fetchCatalog(): List<VpnNode>
    suspend fun fetchConfig(nodeId: String): NodeConfig?
    suspend fun queryStatus(nodeIds: List<String>): Map<String, NodeHealthInfo>
    suspend fun measureLatency(nodeId: String): Long?
    suspend fun connect(context: Context, node: VpnNode): ProviderResult
    suspend fun disconnect(context: Context): ProviderResult
    suspend fun switchNode(context: Context, node: VpnNode): ProviderResult
}
