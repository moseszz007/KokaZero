package dev.koka.zerotier.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.koka.zerotier.core.KokaPrefs
import dev.koka.zerotier.core.KokaSettings
import dev.koka.zerotier.core.MemberView
import dev.koka.zerotier.core.NetworkRecord
import dev.koka.zerotier.core.NetworkView
import dev.koka.zerotier.core.PeerView
import dev.koka.zerotier.core.TrafficStats
import dev.koka.zerotier.core.TunnelPhase
import dev.koka.zerotier.core.ZtDataStore
import dev.koka.zerotier.core.parseNwid
import dev.koka.zerotier.vpn.KokaVpnService
import dev.koka.zerotier.vpn.TunnelBus
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

data class NetworkRow(
    val record: NetworkRecord,
    val runtime: NetworkView?,
) {
    val online: Boolean get() = record.enabled && runtime?.ok == true
    val address: String get() = runtime?.ips?.firstOrNull().orEmpty()
}

data class UiState(
    val phase: TunnelPhase = TunnelPhase.OFF,
    val error: String? = null,
    val nodeAddress: String = "",
    val online: Boolean = false,
    val peers: Int = 0,
    val traffic: TrafficStats = TrafficStats(),
    val networks: List<NetworkRow> = emptyList(),
    val settings: KokaSettings = KokaSettings(),
    val coreAvailable: Boolean = true,
    val coreError: String? = null,
    /** Recently used network ids, newest first. */
    val recent: List<Long> = emptyList(),
    /** Peers with their physical paths, for diagnostics. */
    val peerList: List<PeerView> = emptyList(),
    /** Members of the joined networks with their assigned addresses. */
    val members: List<MemberView> = emptyList(),
) {
    val connecting: Boolean get() = phase == TunnelPhase.CONNECTING
    val connected: Boolean get() = phase == TunnelPhase.ON
}

enum class AddNetworkResult { ADDED, INVALID, DUPLICATE }

class KokaViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = KokaPrefs(application)
    private val store = ZtDataStore(File(application.filesDir, "zerotier"))

    private val records = MutableStateFlow(prefs.networks())
    private val settings = MutableStateFlow(prefs.settings())
    private val identity = MutableStateFlow(store.nodeAddress().orEmpty())
    private val recent = MutableStateFlow(prefs.recentNetworks())

    val state: StateFlow<UiState> = combine(
        TunnelBus.state,
        records,
        settings,
        identity,
        recent,
    ) { tunnel, saved, config, nodeId, recentIds ->
        UiState(
            phase = tunnel.phase,
            error = tunnel.error,
            nodeAddress = tunnel.node.address.ifBlank { nodeId },
            online = tunnel.node.online,
            peers = tunnel.node.peers,
            traffic = tunnel.traffic,
            networks = saved
                .map { record -> NetworkRow(record, tunnel.networks.firstOrNull { it.nwid == record.nwid }) }
                .sortedBy { it.record.addedAt },
            settings = config,
            coreAvailable = tunnel.node.available,
            coreError = tunnel.node.error,
            recent = recentIds,
            peerList = tunnel.node.peerList,
            members = tunnel.node.members,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UiState(
            phase = TunnelBus.phase.value,
            networks = prefs.networks().map { NetworkRow(it, null) },
            settings = prefs.settings(),
            nodeAddress = store.nodeAddress().orEmpty(),
            coreAvailable = com.zerotier.sdk.Node.isAvailable,
            coreError = com.zerotier.sdk.Node.loadError,
        ),
    )

    fun addNetwork(raw: String): AddNetworkResult {
        val nwid = parseNwid(raw) ?: return AddNetworkResult.INVALID
        if (prefs.networks().any { it.nwid == nwid }) return AddNetworkResult.DUPLICATE
        prefs.addNetwork(nwid)
        if (prefs.settings().singleNetwork) {
            prefs.saveNetworks(prefs.networks().map { it.copy(enabled = it.nwid == nwid) })
        }
        refresh()
        restartIfRunning()
        return AddNetworkResult.ADDED
    }

    fun removeNetwork(nwid: Long) {
        prefs.removeNetwork(nwid)
        refresh()
        restartIfRunning()
    }

    fun setEnabled(nwid: Long, enabled: Boolean) {
        if (enabled && prefs.settings().singleNetwork) {
            // Single-network mode: enabling a network switches to it, so the
            // others are disabled instead of joining everything at once.
            val selected = prefs.networks().map { it.copy(enabled = it.nwid == nwid) }
            prefs.saveNetworks(selected)
        } else {
            prefs.updateNetwork(nwid) { it.copy(enabled = enabled) }
        }
        refresh()
        restartIfRunning()
    }

    /** Makes [nwid] the network the tunnel uses. */
    fun activate(nwid: Long) = setEnabled(nwid, true)

    fun rename(nwid: Long, label: String) {
        prefs.updateNetwork(nwid) { it.copy(label = label.trim()) }
        refresh()
    }

    fun updateOptions(nwid: Long, transform: (NetworkRecord) -> NetworkRecord) {
        prefs.updateNetwork(nwid, transform)
        refresh()
        restartIfRunning()
    }

    fun saveSettings(settings: KokaSettings) {
        this.settings.value = settings
        prefs.saveSettings(settings)
    }

    /**
     * Applies a change to the *stored* settings instead of the snapshot the UI
     * rendered, so two quick taps cannot drop one of them.
     */
    fun changeSettings(transform: (KokaSettings) -> KokaSettings) {
        val next = transform(prefs.settings())
        settings.value = next
        prefs.saveSettings(next)
    }

    fun wipeIdentity() {
        viewModelScope.launch {
            if (TunnelBus.serviceRunning.value) {
                runCatching { KokaVpnService.stop(getApplication()) }
                // The node keeps its identity in native memory and rewrites the
                // files on shutdown, so wait until the service is really gone.
                withTimeoutOrNull(4_000) {
                    while (TunnelBus.serviceRunning.value) delay(50)
                }
            }
            store.wipe()
            identity.value = ""
            Log.i(TAG, "identity wiped")
        }
    }

    /** Restarts the tunnel: the escape hatch for a stuck node. */
    fun reconnect() {
        if (!TunnelBus.serviceRunning.value) return
        runCatching { KokaVpnService.restart(getApplication()) }
    }

    fun refreshIdentity() {
        identity.value = store.nodeAddress().orEmpty()
    }

    /**
     * Drops the cached network configurations and restarts the tunnel.
     *
     * The node stores the last netconf per network in `networks.d/` and may keep
     * serving a stale copy (for example one saved before "enable broadcast" was
     * turned on), which breaks multicast discovery while looking perfectly
     * connected otherwise.
     */
    fun refreshNetworkConfig() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            runCatching { File(app.filesDir, "zerotier/networks.d").deleteRecursively() }
            if (TunnelBus.serviceRunning.value) {
                runCatching { KokaVpnService.restart(app) }
            }
            refresh()
        }
    }

    /** Sweeps the joined subnets so the member list fills up without waiting. */
    fun rescanMembers() {
        KokaVpnService.scanMembers(getApplication())
    }

    /** A network was added from outside the UI (phone pairing page). */
    fun onExternalNetworkAdded() {
        refresh()
        refreshIdentity()
        restartIfRunning()
    }

    private fun refresh() {
        records.value = prefs.networks()
        recent.value = prefs.recentNetworks()
    }

    private fun restartIfRunning() {
        val app = getApplication<Application>()
        if (TunnelBus.serviceRunning.value) {
            runCatching { KokaVpnService.sync(app) }
        }
    }

    private companion object {
        const val TAG = "KokaViewModel"
    }
}
