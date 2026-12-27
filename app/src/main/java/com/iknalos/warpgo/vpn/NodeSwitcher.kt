package com.iknalos.warpgo.vpn

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.atomic.AtomicBoolean

data class SwitchAttempt(
    val nodeId: String,
    val providerId: String,
    val ok: Boolean,
    val message: String? = null,
)

data class SwitchResult(
    val ok: Boolean,
    val nodeId: String? = null,
    val message: String? = null,
    val alreadyConnected: Boolean = false,
    val disconnected: Boolean = false,
    val attempts: List<SwitchAttempt> = emptyList(),
)

/**
 * Exactly one switch may run at a time. Success is only recorded after the
 * provider adapter confirms a verified connection. On failure the caller shows
 * a real disconnected/failed state instead of retaining a fake old success.
 */
class NodeSwitcher(
    private val adapterFor: (VpnNode) -> NodeProviderAdapter?,
    private val backupsFor: (VpnNode) -> List<VpnNode>,
    private val nodeForId: (String) -> VpnNode?,
    private val isRunning: () -> Boolean,
    private val disconnectCurrent: suspend (Context) -> Unit,
) {
    private val mutex = Mutex()
    private val running = AtomicBoolean(false)

    @Volatile
    var currentNodeId: String? = null
        private set

    suspend fun switchTo(
        context: Context,
        node: VpnNode,
        autoFailover: Boolean,
        onAttempt: (SwitchAttempt) -> Unit = {},
    ): SwitchResult {
        if (!mutex.tryLock()) return SwitchResult(false, message = "A node switch is already running.", disconnected = isRunning())
        running.set(true)
        val attempts = ArrayList<SwitchAttempt>()
        try {
            if (currentNodeId == node.id && isRunning()) {
                return SwitchResult(true, node.id, alreadyConnected = true, disconnected = false)
            }
            val adapter = adapterFor(node)
            if (adapter == null || !adapter.canConnect || !adapter.supportsGeographicNodes) {
                return SwitchResult(false, message = "Provider adapter is not connected", disconnected = isRunning(), attempts = attempts)
            }
            val previousNode = currentNodeId?.let(nodeForId)
            var result: ProviderResult
            if (isRunning()) {
                if (previousNode != null && adapterFor(previousNode)?.id == adapter.id) {
                    result = adapter.switchNode(context, node)
                } else {
                    disconnectCurrent(context)
                    result = adapter.connect(context, node)
                }
            } else {
                result = adapter.connect(context, node)
            }
            val first = SwitchAttempt(node.id, node.providerId, result.ok, result.message)
            attempts += first
            onAttempt(first)
            if (result.ok) {
                currentNodeId = node.id
                return SwitchResult(true, node.id)
            }
            if (autoFailover) {
                for (backup in backupsFor(node)) {
                    if (backup.id == node.id) continue
                    val backupAdapter = adapterFor(backup)
                    if (backupAdapter == null || !backupAdapter.canConnect || !backupAdapter.supportsGeographicNodes) continue
                    val r = backupAdapter.connect(context, backup)
                    val attempt = SwitchAttempt(backup.id, backup.providerId, r.ok, r.message)
                    attempts += attempt
                    onAttempt(attempt)
                    if (r.ok) {
                        currentNodeId = backup.id
                        return SwitchResult(true, backup.id, message = "Primary failed; switched to a backup node.", attempts = attempts)
                    }
                }
            }
            return SwitchResult(false, message = "Switch failed", disconnected = !isRunning(), attempts = attempts)
        } catch (e: Exception) {
            val attempt = SwitchAttempt(node.id, node.providerId, false, e.message ?: e.toString())
            attempts += attempt
            onAttempt(attempt)
            val down = !isRunning()
            return SwitchResult(false, message = e.message ?: e.toString(), disconnected = down, attempts = attempts)
        } finally {
            running.set(false)
            mutex.unlock()
        }
    }

    companion object {
        fun default(): NodeSwitcher = NodeSwitcher(
            adapterFor = { ProviderRegistry.adapterFor(it) },
            backupsFor = { NodeRepository.backupsFor(it) },
            nodeForId = { NodeRepository.node(it) },
            isRunning = { runCatching { com.iknalos.warpgo.WarpManager.stats().running }.getOrDefault(false) },
            disconnectCurrent = { context ->
                com.iknalos.warpgo.core.TunnelController.disconnect(context)
                for (i in 0 until 30) {
                    if (!runCatching { com.iknalos.warpgo.WarpManager.stats().running }.getOrDefault(false)) break
                    kotlinx.coroutines.delay(100)
                }
            },
        )
    }
}
