package dev.koka.zerotier.vpn

import com.zerotier.sdk.Node
import dev.koka.zerotier.core.KokaState
import dev.koka.zerotier.core.NetworkView
import dev.koka.zerotier.core.NodeView
import dev.koka.zerotier.core.TrafficStats
import dev.koka.zerotier.core.TunnelPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Process wide bridge between the VpnService (which owns the tunnel) and the
 * UI (which only observes). Everything here is a StateFlow so Compose can
 * re-render without polling.
 */
object TunnelBus {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val initialNode = NodeView(
        available = Node.isAvailable,
        error = Node.loadError,
        address = "",
        online = false,
        version = "",
        peers = 0,
    )

    val phase = MutableStateFlow(TunnelPhase.OFF)
    val error = MutableStateFlow<String?>(null)
    val networks = MutableStateFlow<List<NetworkView>>(emptyList())
    val traffic = MutableStateFlow(TrafficStats())
    val node = MutableStateFlow(initialNode)
    val serviceRunning = MutableStateFlow(false)

    val state: StateFlow<KokaState> = combine(
        phase,
        networks,
        node,
        error,
        traffic,
    ) { p, n, nd, e, t ->
        KokaState(node = nd, networks = n, phase = p, error = e, traffic = t)
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = KokaState(node = initialNode),
    )

    fun reset() {
        phase.value = TunnelPhase.OFF
        networks.value = emptyList()
        traffic.value = TrafficStats()
        error.value = null
        serviceRunning.value = false
        node.value = node.value.copy(online = false, peers = 0)
    }
}
