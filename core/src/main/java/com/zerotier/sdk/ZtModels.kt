/*
 * KokaZero — plain data carriers for the com.zerotier.sdk JNI bridge.
 *
 * The JNI code allocates these objects with GetMethodID() lookups, so the
 * constructor parameter order and the JVM types below must stay exactly in
 * sync with ZeroTierOne/java/jni/ZT_jnicache.cpp.
 */
package com.zerotier.sdk

import java.net.InetSocketAddress

class Version(val major: Int, val minor: Int, val revision: Int) {
    val full: String get() = "$major.$minor.$revision"
    override fun toString(): String = "Version($full)"
}

class NodeStatus(
    val address: Long,
    val publicIdentity: String?,
    val secretIdentity: String?,
    val online: Boolean,
) {
    override fun toString(): String = "NodeStatus(${addressToString(address)}, online=$online)"
}

class Peer(
    val address: Long,
    val versionMajor: Int,
    val versionMinor: Int,
    val versionRev: Int,
    val latency: Int,
    val role: PeerRole,
    val paths: Array<PeerPhysicalPath>,
) {
    val preferredPath: PeerPhysicalPath?
        get() = paths.firstOrNull { it.preferred } ?: paths.firstOrNull()

    override fun toString(): String {
        return "Peer(${addressToString(address)}, latency=$latency, role=$role, paths=${paths.size})"
    }
}

class PeerPhysicalPath(
    val address: InetSocketAddress?,
    val lastSend: Long,
    val lastReceive: Long,
    val preferred: Boolean,
) {
    override fun toString(): String = "Path($address, preferred=$preferred)"
}

class VirtualNetworkRoute(
    val target: InetSocketAddress?,
    val via: InetSocketAddress?,
    val flags: Int,
    val metric: Int,
) {
    /** ZT_VIRTUAL_NETWORK_ROUTE_FLAG_ACTIVE */
    val isActive: Boolean get() = flags and 0x01 != 0

    /** ZT_VIRTUAL_NETWORK_ROUTE_FLAG_VIA_ZERO_TIER */
    val viaZeroTier: Boolean get() = flags and 0x02 != 0

    override fun toString(): String = "Route($target via $via, flags=$flags, metric=$metric)"
}

class VirtualNetworkDNS(
    val domain: String?,
    val servers: ArrayList<InetSocketAddress>?,
) {
    override fun toString(): String = "DNS($domain -> $servers)"
}

class VirtualNetworkConfig(
    val nwid: Long,
    val mac: Long,
    val name: String?,
    val status: VirtualNetworkStatus,
    val type: VirtualNetworkType,
    val mtu: Int,
    val dhcp: Boolean,
    val bridge: Boolean,
    val broadcastEnabled: Boolean,
    val portError: Int,
    val netconfRevision: Long,
    val assignedAddresses: Array<InetSocketAddress>?,
    val routes: Array<VirtualNetworkRoute>?,
    val dns: VirtualNetworkDNS?,
) {
    val isReady: Boolean get() = status == VirtualNetworkStatus.NETWORK_STATUS_OK

    override fun toString(): String {
        return "Network(${addressToString(nwid)}, name=$name, status=$status, mtu=$mtu)"
    }
}

/** Formats a 64-bit node or network id as the usual 16 character hex string. */
fun addressToString(address: Long): String = "%016x".format(address)

/** Formats a 48-bit MAC address. */
fun macToString(mac: Long): String = "%012x".format(mac and 0x0000ffffffffffffL)
