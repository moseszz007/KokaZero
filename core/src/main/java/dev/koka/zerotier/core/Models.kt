package dev.koka.zerotier.core

/** High level tunnel state shown in the UI. */
enum class TunnelPhase { OFF, CONNECTING, ON, ERROR }

/** Persisted, user editable network entry. */
data class NetworkRecord(
    val nwid: Long,
    val label: String = "",
    val enabled: Boolean = true,
    val allowManaged: Boolean = true,
    val allowGlobal: Boolean = false,
    val allowDefault: Boolean = false,
    val allowDns: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val displayName: String get() = label.ifBlank { formatNwid(nwid) }
}

data class KokaSettings(
    val startOnBoot: Boolean = true,
    val showNotificationDetails: Boolean = true,
    val themeMode: String = "dark",
    val customPlanet: String = "",
    /**
     * When true only one network is joined at a time: picking a network in the
     * list switches the tunnel to it. False joins every enabled network.
     */
    val singleNetwork: Boolean = true,
)

/** Snapshot of one network, merged from the node config and local preferences. */
data class NetworkView(
    val nwid: Long,
    val name: String,
    val enabled: Boolean,
    val statusCode: Int,
    val statusText: String,
    val ok: Boolean,
    val ips: List<String>,
    val routes: List<String>,
    val dns: List<String>,
    val mtu: Int,
    val mac: String,
    val isPrivate: Boolean,
    val netconfRevision: Long,
    val detail: String? = null,
    /** Controller-side flags, shown on the diagnostics screen. */
    val broadcastEnabled: Boolean = false,
    val bridgeEnabled: Boolean = false,
    val dhcpEnabled: Boolean = false,
)

data class NodeView(
    val available: Boolean,
    val error: String?,
    val address: String,
    val online: Boolean,
    val version: String,
    val peers: Int,
    /** Peer details for the diagnostics screen; empty unless connected. */
    val peerList: List<PeerView> = emptyList(),
)

/** One ZeroTier peer as shown on the diagnostics screen. */
data class PeerView(
    val address: String,
    val role: String,
    val latency: Int,
    val paths: List<PeerPath>,
)

data class PeerPath(
    val endpoint: String,
    val preferred: Boolean,
    val lastSendAgoMs: Long,
    val lastReceiveAgoMs: Long,
)

data class TrafficStats(
    val rxBytes: Long = 0,
    val txBytes: Long = 0,
    val rxPackets: Long = 0,
    val txPackets: Long = 0,
)

data class KokaState(
    val node: NodeView,
    val networks: List<NetworkView> = emptyList(),
    val phase: TunnelPhase = TunnelPhase.OFF,
    val error: String? = null,
    val traffic: TrafficStats = TrafficStats(),
) {
    val connected: Boolean get() = phase == TunnelPhase.ON
    val hasNetworks: Boolean get() = networks.isNotEmpty()
}
