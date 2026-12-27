package com.iknalos.warpgo.vpn

import android.content.Context

/** Refreshes status only from provider adapters. Unknown stays unknown. */
class HealthChecker(
    private val adapterFor: (VpnNode) -> NodeProviderAdapter?,
) {
    suspend fun refresh(context: Context, nodes: List<VpnNode>): Map<String, NodeHealthInfo> {
        val updates = LinkedHashMap<String, NodeHealthInfo>()
        for ((provider, providerNodes) in nodes.groupBy { it.providerId }) {
            val adapter = adapterFor(providerNodes.first()) ?: continue
            if (!adapter.canConnect) continue
            val ids = providerNodes.map { it.id }
            updates += adapter.queryStatus(ids)
            for (node in providerNodes) {
                val info = updates[node.id] ?: continue
                if (info.health == NodeHealth.AVAILABLE && info.latencyMs == null) {
                    val latency = adapter.measureLatency(node.id)
                    if (latency != null) updates[node.id] = info.copy(latencyMs = latency, checkedAt = System.currentTimeMillis())
                }
            }
        }
        NodeRepository.setAllHealth(updates)
        return updates
    }
}
