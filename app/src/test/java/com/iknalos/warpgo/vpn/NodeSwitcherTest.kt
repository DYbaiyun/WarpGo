package com.iknalos.warpgo.vpn

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class NodeSwitcherTest {
    private val context: Context = mock(Context::class.java)
    private fun node(id: String, provider: String = "p") = VpnNode(
        id = "$provider:$id", providerId = provider, providerNodeId = id, name = id,
        countryCode = "US", regionCode = "CA", regionName = "California", city = "Los Angeles",
        protocol = "wireguard", endpoint = "vpn.example:51820",
    )

    private class FakeAdapter(
        override val id: String = "p",
        override val canConnect: Boolean = true,
        private val outcomes: MutableMap<String, Boolean>,
        private val onConnected: (String) -> Unit,
    ) : NodeProviderAdapter {
        override val displayName: String = "Fake"
        override val supportsGeographicNodes: Boolean = true
        var calls = 0
        var started: CompletableDeferred<Unit>? = null
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun fetchCatalog(): List<VpnNode> = emptyList()
        override suspend fun fetchConfig(nodeId: String): NodeConfig? = null
        override suspend fun queryStatus(nodeIds: List<String>): Map<String, NodeHealthInfo> = emptyMap()
        override suspend fun measureLatency(nodeId: String): Long? = null
        override suspend fun connect(context: Context, node: VpnNode): ProviderResult {
            calls++
            started?.complete(Unit)
            gate?.await()
            val ok = outcomes[node.id] ?: false
            if (ok) onConnected(node.id)
            return ProviderResult(ok, if (ok) null else "failed")
        }
        override suspend fun disconnect(context: Context): ProviderResult = ProviderResult(true)
        override suspend fun switchNode(context: Context, node: VpnNode): ProviderResult = connect(context, node)
    }

    @Test
    fun switchToPrimarySuccessUpdatesCurrentNode() = runBlocking {
        val p = node("a")
        var running = false
        val adapter = FakeAdapter(outcomes = mutableMapOf(p.id to true)) { running = true }
        val switcher = NodeSwitcher({ adapter }, { emptyList() }, { null }, { running }, { })
        val result = switcher.switchTo(context, p, false)
        assertTrue(result.ok)
        assertEquals(p.id, switcher.currentNodeId)
        assertEquals(1, adapter.calls)
    }

    @Test
    fun triesBackupAfterPrimaryFailureWhenEnabled() = runBlocking {
        val p = node("a")
        val backup = node("b")
        var running = false
        val adapter = FakeAdapter(outcomes = mutableMapOf(p.id to false, backup.id to true)) { running = true }
        val switcher = NodeSwitcher({ adapter }, { listOf(backup) }, { null }, { running }, { })
        val result = switcher.switchTo(context, p, true)
        assertTrue(result.ok)
        assertEquals(backup.id, result.nodeId)
        assertEquals(backup.id, switcher.currentNodeId)
        assertEquals(2, adapter.calls)
        assertEquals(2, result.attempts.size)
    }

    @Test
    fun doesNotTryBackupWhenDisabledAndReportsDisconnectedState() = runBlocking {
        val p = node("a")
        val backup = node("b")
        var running = false
        val adapter = FakeAdapter(outcomes = mutableMapOf(p.id to false, backup.id to true)) { running = true }
        val switcher = NodeSwitcher({ adapter }, { listOf(backup) }, { null }, { running }, { })
        val result = switcher.switchTo(context, p, false)
        assertFalse(result.ok)
        assertTrue(result.disconnected)
        assertEquals(1, adapter.calls)
        assertEquals(null, switcher.currentNodeId)
    }

    @Test
    fun refusesProviderWithoutLiveAdapter() = runBlocking {
        val p = node("a")
        val adapter = FakeAdapter(canConnect = false, outcomes = mutableMapOf(p.id to true)) { }
        val switcher = NodeSwitcher({ adapter }, { emptyList() }, { null }, { false }, { })
        val result = switcher.switchTo(context, p, true)
        assertFalse(result.ok)
        assertEquals(0, adapter.calls)
        assertTrue(result.message.orEmpty().contains("not connected", ignoreCase = true))
    }

    @Test
    fun secondSwitchIsRejectedWhileFirstIsInFlight() = runBlocking {
        val p = node("a")
        var running = false
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val adapter = FakeAdapter(outcomes = mutableMapOf(p.id to true)) { running = true }
        adapter.started = started
        adapter.gate = release
        val switcher = NodeSwitcher({ adapter }, { emptyList() }, { null }, { running }, { })
        val first = launch(Dispatchers.Default) { switcher.switchTo(context, p, false) }
        started.await()
        val second = switcher.switchTo(context, p, false)
        assertFalse(second.ok)
        assertTrue(second.message.orEmpty().contains("already", ignoreCase = true))
        release.complete(Unit)
        first.join()
        assertEquals(1, adapter.calls)
    }
}
