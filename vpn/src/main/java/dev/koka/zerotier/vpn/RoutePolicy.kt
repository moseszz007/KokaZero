package dev.koka.zerotier.vpn

import com.zerotier.sdk.VirtualNetworkConfig
import dev.koka.zerotier.core.NetworkRecord
import dev.koka.zerotier.core.ipv4ToLong
import dev.koka.zerotier.core.prefixLength
import java.net.Inet4Address
import java.net.InetSocketAddress

/**
 * Where a managed route points:
 *  - [PRIVATE] inside one of the network's own subnets (a plain LAN route),
 *  - [GLOBAL] somewhere else (a LAN behind another member acting as a gateway),
 *  - [DEFAULT] 0.0.0.0/0, i.e. "send all traffic through ZeroTier".
 *
 * ZeroTier's own clients gate these separately: `allowManaged`, `allowGlobal`
 * and `allowDefault`. Treating "allow global" as "install a default route"
 * blackholes the whole device, which is exactly what happened in 0.1.9.
 */
internal enum class RouteScope { PRIVATE, GLOBAL, DEFAULT }

internal data class PlannedRoute(
    val target: InetSocketAddress,
    val address: Inet4Address,
    val prefix: Int,
    val scope: RouteScope,
    val network: Long,
)

internal fun PlannedRoute.allowedBy(record: NetworkRecord): Boolean = when (scope) {
    RouteScope.PRIVATE -> true
    RouteScope.GLOBAL -> record.allowGlobal
    RouteScope.DEFAULT -> record.allowDefault
}

internal fun maskLong(prefix: Int): Long =
    if (prefix <= 0) 0L else (0xffffffffL shl (32 - prefix)) and 0xffffffffL

/**
 * Managed routes of one network, classified and ready to be filtered by the
 * user's toggles. Subnets of the assigned addresses are private by definition.
 */
internal fun planRoutes(
    record: NetworkRecord,
    config: VirtualNetworkConfig,
): List<PlannedRoute> {
    if (!record.allowManaged) return emptyList()

    val ownSubnets = config.assignedAddresses.orEmpty().mapNotNull { socket ->
        val address = socket.address as? Inet4Address ?: return@mapNotNull null
        val prefix = socket.prefixLength(24)
        (ipv4ToLong(address) and maskLong(prefix)) to prefix
    }

    return config.routes.orEmpty().mapNotNull { route ->
        if (!route.isActive || !route.viaZeroTier) return@mapNotNull null
        val target = route.target ?: return@mapNotNull null
        val address = target.address as? Inet4Address ?: return@mapNotNull null
        val prefix = target.prefixLength(24, allowZero = true)
        val network = ipv4ToLong(address) and maskLong(prefix)

        val scope = when {
            prefix == 0 -> RouteScope.DEFAULT
            ownSubnets.any { (subnet, subnetPrefix) ->
                prefix >= subnetPrefix && (network and maskLong(subnetPrefix)) == subnet
            } -> RouteScope.PRIVATE
            else -> RouteScope.GLOBAL
        }

        PlannedRoute(target, address, prefix, scope, network)
    }
}
