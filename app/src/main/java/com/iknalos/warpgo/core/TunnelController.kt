package com.iknalos.warpgo.core

import android.content.Context
import com.iknalos.warpgo.Mode
import com.iknalos.warpgo.WarpManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Serialises tunnel starts, Auto probing and UI snapshots. All network work
 * runs off the main thread; the UI only observes immutable snapshots.
 */
object TunnelController {
    enum class Phase { DISCONNECTED, CONNECTING, CONNECTED, DEGRADED, FAILED, TESTING, SWITCHING }

    data class Outcome(val mode: Mode, val ok: Boolean, val ms: Long, val detail: String)

    data class Snapshot(
        val phase: Phase = Phase.DISCONNECTED,
        val running: Boolean = false,
        val mode: Mode? = null,
        /** True only after real data has come back through the tunnel. */
        val connected: Boolean = false,
        val handshake: Boolean = false,
        val rx: Long = 0,
        val tx: Long = 0,
        val seconds: Int = 0,
        val lastError: String? = null,
        val busy: Boolean = false,
        val testing: Boolean = false,
        val currentTestMode: Mode? = null,
        val outcomes: List<Outcome> = emptyList(),
        val noRouteFound: Boolean = false,
        val updatedAt: Long = System.currentTimeMillis(),
    )

    fun interface Listener { fun onTunnelChanged(snapshot: Snapshot) }

    @Volatile var snapshot: Snapshot = Snapshot()
        private set

    private val listeners = CopyOnWriteArraySet<Listener>()
    private val operation = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wasRunning = false
    private var connectStartedAt = 0L
    private var disconnectRequestedAt = 0L

    /** Only used by instrumentation tests between isolated cases. */
    fun resetForTests() {
        operation.set(false)
        wasRunning = false
        connectStartedAt = 0L
        disconnectRequestedAt = 0L
        snapshot = Snapshot()
    }

    fun addListener(listener: Listener) { listeners.add(listener) }
    fun removeListener(listener: Listener) { listeners.remove(listener) }

    private fun publish(value: Snapshot) {
        snapshot = value.copy(updatedAt = System.currentTimeMillis())
        val current = snapshot
        listeners.forEach { runCatching { it.onTunnelChanged(current) } }
    }

    /** Called by MainActivity on a light timer. Cheap and main-thread safe. */
    fun refresh(context: Context) {
        if (snapshot.testing || operation.get() && snapshot.busy) return
        val now = System.currentTimeMillis()
        val stats = runCatching { WarpManager.stats() }.getOrNull()
        val error = WarpManager.lastError
        val base = snapshot
        if (stats == null) {
            publish(base.copy(lastError = error))
            return
        }
        if (stats.running && now - disconnectRequestedAt in 0..3_000) {
            // A stop request has been sent; don't flash "Connecting" while the
            // service is still tearing the interface down.
            publish(base.copy(phase = Phase.DISCONNECTED, running = false, connected = false, lastError = null))
            return
        }
        val phase: Phase
        val connected: Boolean
        when {
            stats.running && stats.rx > 0 -> {
                phase = Phase.CONNECTED
                connected = true
            }
            stats.running && stats.seconds >= 10 && stats.tx > 0 -> {
                phase = Phase.DEGRADED
                connected = false
            }
            stats.running -> {
                phase = Phase.CONNECTING
                connected = false
            }
            error != null -> {
                phase = Phase.FAILED
                connected = false
            }
            wasRunning -> {
                phase = Phase.DISCONNECTED
                connected = false
            }
            base.phase == Phase.CONNECTING && now - connectStartedAt in 0..10_000 -> {
                phase = Phase.CONNECTING
                connected = false
            }
            base.phase == Phase.CONNECTING -> {
                phase = Phase.FAILED
                connected = false
            }
            else -> {
                phase = Phase.DISCONNECTED
                connected = false
            }
        }
        if (stats.running) {
            wasRunning = true
            connectStartedAt = 0L
        } else if (wasRunning) {
            wasRunning = false
        }
        val mode = stats.mode ?: if (phase == Phase.CONNECTING) base.mode else null
        publish(
            base.copy(
                phase = phase,
                running = stats.running,
                mode = mode,
                connected = connected,
                handshake = stats.connected,
                rx = stats.rx,
                tx = stats.tx,
                seconds = stats.seconds,
                lastError = if (phase == Phase.FAILED) error else null,
                noRouteFound = if (phase == Phase.DISCONNECTED || phase == Phase.FAILED) base.noRouteFound else false,
            )
        )
    }

    fun connectMode(context: Context, mode: Mode): Boolean {
        if (operation.get() || runCatching { WarpManager.stats().running }.getOrDefault(false)) return false
        WarpManager.lastError = null
        connectStartedAt = System.currentTimeMillis()
        disconnectRequestedAt = 0L
        publish(snapshot.copy(phase = Phase.CONNECTING, mode = mode, connected = false, lastError = null, noRouteFound = false))
        WarpManager.connect(context, mode)
        return true
    }

    fun disconnect(context: Context): Boolean {
        if (operation.get()) return false
        disconnectRequestedAt = System.currentTimeMillis()
        publish(snapshot.copy(phase = Phase.DISCONNECTED, connected = false, lastError = null, noRouteFound = false))
        WarpManager.disconnect(context)
        return true
    }

    fun resetRegistration(context: Context) {
        if (operation.get() || runCatching { WarpManager.stats().running }.getOrDefault(false)) return
        WarpManager.resetRegistration(context)
        WarpManager.lastError = null
        publish(snapshot.copy(phase = Phase.DISCONNECTED, lastError = null))
    }

    fun startAuto(context: Context): Boolean = startSuite(context, connect = true)
    fun startAllTests(context: Context): Boolean = startSuite(context, connect = false)

    private fun startSuite(context: Context, connect: Boolean): Boolean {
        if (!operation.compareAndSet(false, true)) return false
        publish(
            snapshot.copy(
                phase = Phase.TESTING, busy = true, testing = true, currentTestMode = null,
                outcomes = emptyList(), noRouteFound = false, lastError = null, connected = false,
            )
        )
        scope.launch {
            runSuite(context.applicationContext, connect)
        }
        return true
    }

    private suspend fun runSuite(context: Context, connect: Boolean) {
        var cleanup = true
        try {
            if (runCatching { WarpManager.stats().running }.getOrDefault(false)) {
                WarpManager.disconnect(context)
                withContext(Dispatchers.IO) { waitUntilStopped() }
            }
            val key = WarpManager.networkKey(context)
            val order = if (connect) {
                Mode.autoOrder(WarpManager.remembered(context, key))
            } else {
                Mode.entries.toList()
            }
            val results = mutableListOf<Outcome>()
            var winner: Mode? = null
            for (mode in order) {
                publish(snapshot.copy(currentTestMode = mode, outcomes = results.toList()))
                val probe = withContext(Dispatchers.IO) { WarpManager.probe(context, mode) }
                results += Outcome(mode, probe.ok, probe.ms, probe.detail)
                publish(snapshot.copy(outcomes = results.toList()))
                if (probe.ok) {
                    winner = mode
                    if (connect) break
                }
            }
            if (winner != null) {
                WarpManager.remember(context, key, winner)
                if (connect) {
                    WarpManager.lastError = null
                    connectStartedAt = System.currentTimeMillis()
                    disconnectRequestedAt = 0L
                    wasRunning = false
                    publish(
                        snapshot.copy(
                            phase = Phase.CONNECTING, mode = winner, connected = false, busy = false,
                            testing = false, currentTestMode = null, outcomes = results.toList(),
                            noRouteFound = false, lastError = null,
                        )
                    )
                    WarpManager.connect(context, winner)
                    cleanup = false
                }
            }
            if (cleanup) {
                wasRunning = false
                publish(
                    snapshot.copy(
                        phase = Phase.DISCONNECTED, running = false, mode = null, connected = false,
                        busy = false, testing = false, currentTestMode = null, outcomes = results.toList(),
                        noRouteFound = winner == null,
                        lastError = if (winner == null) null else WarpManager.lastError,
                    )
                )
            }
        } catch (e: Exception) {
            wasRunning = false
            publish(
                snapshot.copy(
                    phase = Phase.FAILED, running = false, busy = false, testing = false,
                    currentTestMode = null, connected = false, lastError = e.message ?: e.toString(),
                )
            )
        } finally {
            if (cleanup) operation.set(false)
            else operation.set(false)
        }
    }

    private suspend fun waitUntilStopped() {
        repeat(40) {
            if (!WarpManager.stats().running) return
            delay(100)
        }
    }
}
