package com.iknalos.warpgo.vpn

enum class NodeHealth {
    UNKNOWN,
    AVAILABLE,
    UNAVAILABLE,
    CONNECTING,
    CONNECTED,
    TESTING,
}

enum class NodeFilter {
    ALL,
    AVAILABLE,
    UNAVAILABLE,
    FAVORITES,
    LOW_LATENCY,
    BACKUPS,
}

enum class NodeSort { LATENCY, COUNTRY, NAME }

data class VpnNode(
    val id: String,
    val providerId: String,
    val providerNodeId: String,
    val name: String,
    val countryCode: String,
    val regionCode: String,
    val regionName: String?,
    val city: String,
    val protocol: String,
    val endpoint: String,
    val backupNodeIds: List<String> = emptyList(),
    val favorite: Boolean = false,
    val isBackup: Boolean = false,
    val health: NodeHealth = NodeHealth.UNKNOWN,
    val latencyMs: Long? = null,
    val healthCheckedAt: Long? = null,
)

data class NodeConfig(
    val nodeId: String,
    val protocol: String,
    val endpoint: String,
    val sensitiveJson: String?,
)

data class NodeHealthInfo(
    val health: NodeHealth,
    val latencyMs: Long? = null,
    val checkedAt: Long? = null,
)

data class ProviderResult(
    val ok: Boolean,
    val message: String? = null,
    val alreadyConnected: Boolean = false,
)

data class ImportSummary(
    val providerId: String,
    val providerName: String,
    val nodeCount: Int,
)

data class CityView(
    val name: String,
    val population: Int,
    val totalNodes: Int,
    val availableNodes: Int,
)

data class RegionView(
    val countryCode: String,
    val code: String,
    val name: String,
    val cities: List<CityView>,
    val totalNodes: Int,
    val availableNodes: Int,
)
