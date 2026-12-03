package dev.koka.zerotier.vpn

import android.os.ParcelFileDescriptor
import android.util.Log
import com.zerotier.sdk.VirtualNetworkConfig
import dev.koka.zerotier.core.NetworkRecord
import dev.koka.zerotier.core.ZtEngine
import dev.koka.zerotier.core.ZtLog
import dev.koka.zerotier.core.ZtFrame
import dev.koka.zerotier.core.ipv4ToLong
import dev.koka.zerotier.core.longToIpv4
import dev.koka.zerotier.core.prefixLength
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Bridges the Android TUN device and the ZeroTier node.
 *
 * Android gives us a layer-3 device, ZeroTier speaks layer 2, so:
 *  - outgoing IP packets are matched against the managed routes (longest
 *    prefix wins) to pick the owning network, then ARP-resolved to a peer MAC;
 *  - incoming frames are stripped of their L2 header and written to the TUN;
 *  - ARP requests for our own addresses are answered on behalf of the kernel,
 *    because a VpnService TUN interface does not do ARP itself.
 *
 * IPv6 is intentionally not routed yet: it needs NDP proxying, see docs/ROADMAP.md.
 */
class TunBridge(
    private val engine: ZtEngine,
    private val tun: ParcelFileDescriptor,
    private val mtu: Int,
    networks: List<Pair<NetworkRecord, VirtualNetworkConfig>>,
) : AutoCloseable {

    private class NetState(
        val nwid: Long,
        val mac: Long,
        val ips: List<Long>,
    )

    private data class RouteEntry(
        val nwid: Long,
        val mac: Long,
        val network: Long,
        val prefix: Int,
    )

    private val input = FileInputStream(tun.fileDescriptor)
    private val output = FileOutputStream(tun.fileDescriptor)
    private val writeLock = Any()

    private val running = AtomicBoolean(true)
    private val readThread = Thread(::readLoop, "koka-tun-read")

    /** Set by [scan] to run a sweep without waiting for the next scheduled one. */
    private val scanPending = AtomicBoolean(false)
    private val scanThread = Thread(::scanLoop, "koka-arp-scan")

    private val nets: List<NetState> = networks.map { (_, config) ->
        NetState(
            nwid = config.nwid,
            mac = config.mac,
            ips = config.assignedAddresses.orEmpty()
                .mapNotNull { it.address }
                .filterIsInstance<Inet4Address>()
                .map { ipv4ToLong(it) },
        )
    }

    private val netsByNwid: Map<Long, NetState> = nets.associateBy { it.nwid }

    /**
     * Longest-prefix table built from managed routes, the subnets of the assigned
     * addresses, and the default route when the user opted into full tunnelling.
     *
     * Without the explicit /0 entry every packet outside a managed subnet would
     * find no route and be dropped even though the Builder installed 0.0.0.0/0.
     */
    private val routes: List<RouteEntry> = networks
        .flatMap { (record, config) ->
            if (!record.allowManaged) return@flatMap emptyList()

            val managed = planRoutes(record, config)
                .filter { it.allowedBy(record) }
                .map { planned ->
                    RouteEntry(
                        nwid = config.nwid,
                        mac = config.mac,
                        network = planned.network,
                        prefix = planned.prefix,
                    )
                }

            val implicit = config.assignedAddresses.orEmpty()
                .mapNotNull { socket ->
                    val address = socket.address as? Inet4Address ?: return@mapNotNull null
                    val prefix = socket.prefixLength(24)
                    RouteEntry(
                        nwid = config.nwid,
                        mac = config.mac,
                        network = ipv4ToLong(address) and mask(prefix),
                        prefix = prefix,
                    )
                }

            managed + implicit
        }
        .distinctBy { it.nwid to (it.network to it.prefix) }
        .sortedByDescending { it.prefix }

    private data class ArpKey(val nwid: Long, val ip: Long)

    private data class ArpEntry(val mac: Long, val learnedAt: Long)

    private val arpCache = ConcurrentHashMap<ArpKey, ArpEntry>()
    private val arpRequestedAt = ConcurrentHashMap<ArpKey, Long>()
    private val droppedPackets = AtomicLong()

    init {
        readThread.isDaemon = true
        readThread.start()
        scanThread.isDaemon = true
        scanThread.start()
    }

    /**
     * Asks every member of the joined subnets to introduce itself.
     *
     * ZeroTier's own member list only carries node addresses, so the IPs are
     * learned from traffic. A sweep of ARP requests makes every live member
     * answer, which fills the list within a couple of seconds even when the
     * user has not sent anything to it yet.
     */
    fun scan() {
        scanPending.set(true)
        runCatching { scanThread.interrupt() }
    }

    private fun scanLoop() {
        try {
            Thread.sleep(SCAN_FIRST_DELAY_MS)
        } catch (e: InterruptedException) {
            if (!running.get()) return
        }
        while (running.get()) {
            try {
                sweep()
            } catch (t: Throwable) {
                Log.w(TAG, "ARP sweep failed", t)
            }
            scanPending.set(false)
            try {
                var waited = 0L
                while (waiting() && waited < SCAN_INTERVAL_MS) {
                    Thread.sleep(SCAN_POLL_MS)
                    waited += SCAN_POLL_MS
                }
            } catch (e: InterruptedException) {
                // scan() or close(): loop again immediately (or exit).
            }
        }
    }

    private fun waiting(): Boolean = running.get() && !scanPending.get()

    /**
     * ARP requests for every host in the joined subnets. Only /24 and smaller
     * are swept: a /16 would be 65k frames and is not worth it.
     *
     * Two passes: the first one makes the node gather subscribers for the
     * per-address multicast groups, the second (a moment later) actually
     * delivers the requests. Otherwise the first sweep after connect is lost.
     */
    private fun sweep() {
        val targets = routes
            .filter { it.prefix in 24..30 }
            .distinctBy { it.nwid to (it.network to it.prefix) }
        if (targets.isEmpty()) return
        Log.d(TAG, "ARP sweep over ${targets.size} subnet(s)")
        for (pass in 0 until SCAN_PASSES) {
            if (pass > 0) Thread.sleep(SCAN_PASS_GAP_MS)
            for (route in targets) {
                val hostBits = 32 - route.prefix
                val count = 1 shl hostBits
                for (i in 1 until count - 1) {
                    if (!running.get()) return
                    requestArp(route, route.network or i.toLong())
                    Thread.sleep(ARP_SWEEP_GAP_MS)
                }
            }
        }
    }

    /** Invoked when the TUN disappears underneath us (fd closed by the system). */
    @Volatile
    var onClosed: (() -> Unit)? = null

    /** Called from a ZeroTier native thread for every frame received from a peer. */
    fun onFrame(frame: ZtFrame) {
        if (!running.get()) return
        if (frame.etherType == ETH_IPV4 && frame.data.size >= 20) {
            Log.v(TAG, "frame ipv4 ${frame.data.size}B from ${longToIpv4(readInt(frame.data, 12))}")
        }
        when (frame.etherType) {
            ETH_IPV4 -> writeToTun(frame.data)
            ETH_IPV6 -> Unit // not routed yet
            ETH_ARP -> handleArp(frame)
            else -> Unit
        }
    }

    private fun readLoop() {
        val buffer = ByteArray(mtu.coerceAtLeast(1280) + 64)
        while (running.get()) {
            val read = try {
                input.read(buffer)
            } catch (e: IOException) {
                if (running.getAndSet(false)) {
                    Log.w(TAG, "TUN read failed", e)
                    onClosed?.invoke()
                }
                return
            }
            if (read <= 0) continue
            val packet = buffer.copyOf(read)
            try {
                handleTunPacket(packet)
            } catch (t: Throwable) {
                Log.w(TAG, "dropping malformed TUN packet", t)
            }
        }
    }

    private fun handleTunPacket(packet: ByteArray) {
        if (packet.size < 20) return
        val version = (packet[0].toInt() shr 4) and 0x0f
        if (version != 4) return
        val dst = readInt(packet, 16)
        val route = lookup(dst) ?: run {
            // No managed route covers this destination: the packet cannot be
            // delivered through any joined network.
            if (droppedPackets.getAndIncrement() % DROP_LOG_EVERY == 0L) {
                Log.d(TAG, "no route for ${longToIpv4(dst)}, dropping")
            }
            return
        }

        val cached = arpCache[ArpKey(route.nwid, dst)]
        val now = System.currentTimeMillis()
        if (cached == null || now - cached.learnedAt > ARP_TTL_MS) {
            arpCache.remove(ArpKey(route.nwid, dst))
            requestArp(route, dst)
            return
        }
        if (route.mac == 0L) return
        engine.injectFrame(route.nwid, route.mac, cached.mac, ETH_IPV4, 0, packet)
    }

    private fun lookup(address: Long): RouteEntry? {
        for (entry in routes) {
            if (address and mask(entry.prefix) == entry.network) return entry
        }
        return null
    }

    private fun requestArp(route: RouteEntry, target: Long) {
        val key = ArpKey(route.nwid, target)
        val now = System.currentTimeMillis()
        val last = arpRequestedAt[key]
        if (last != null && now - last < ARP_RETRY_MS) return
        arpRequestedAt[key] = now

        val net = netsByNwid[route.nwid] ?: return
        val sourceIp = net.ips.firstOrNull() ?: return
        val payload = buildArp(ARP_REQUEST, net.mac, sourceIp, BROADCAST_MAC, target)
        Log.d(TAG, "ARP who-has ${longToIpv4(target)} tell ${longToIpv4(sourceIp)} (nwid ${route.nwid.toString(16)})")
        ZtLog.write("arp", "who-has ${longToIpv4(target)} tell ${longToIpv4(sourceIp)}")
        engine.injectFrame(route.nwid, net.mac, BROADCAST_MAC, ETH_ARP, 0, payload)
    }

    private fun handleArp(frame: ZtFrame) {
        val data = frame.data
        if (data.size < ARP_LENGTH) return
        val operation = readShort(data, 6)
        val senderMac = readMac(data, 8)
        val senderIp = readInt(data, 14)
        val targetIp = readInt(data, 24)
        val net = netsByNwid[frame.nwid] ?: return

        Log.d(TAG, "ARP ${if (operation == ARP_REQUEST) "request" else "reply"} from ${longToIpv4(senderIp)} for ${longToIpv4(targetIp)}")
        ZtLog.write("arp", "${if (operation == ARP_REQUEST) "request" else "reply"} from ${longToIpv4(senderIp)} for ${longToIpv4(targetIp)}")

        when (operation) {
            ARP_REPLY -> {
                if (net.ips.contains(targetIp)) {
                    arpCache[ArpKey(frame.nwid, senderIp)] =
                        ArpEntry(senderMac, System.currentTimeMillis())
                }
            }

            ARP_REQUEST -> {
                if (net.ips.contains(targetIp)) {
                    val reply = buildArp(ARP_REPLY, net.mac, targetIp, senderMac, senderIp)
                    engine.injectFrame(frame.nwid, net.mac, senderMac, ETH_ARP, 0, reply)
                }
            }
        }
    }

    private fun writeToTun(packet: ByteArray) {
        synchronized(writeLock) {
            try {
                output.write(packet)
            } catch (e: IOException) {
                if (running.get()) Log.w(TAG, "TUN write failed", e)
            }
        }
    }

    override fun close() {
        if (!running.getAndSet(false)) return
        runCatching { readThread.interrupt() }
        runCatching { scanThread.interrupt() }
        runCatching { input.close() }
        runCatching { output.close() }
        runCatching { tun.close() }
        // The reader may be parked in read(2); joining with a timeout keeps the
        // thread from surviving into the next bridge instance.
        runCatching { readThread.join(READER_JOIN_MS) }
        arpCache.clear()
        arpRequestedAt.clear()
    }

    private companion object {
        const val TAG = "KokaTun"

        const val ETH_IPV4 = 0x0800
        const val ETH_ARP = 0x0806
        const val ETH_IPV6 = 0x86dd

        const val ARP_REQUEST = 1
        const val ARP_REPLY = 2
        const val ARP_LENGTH = 28
        const val BROADCAST_MAC = 0xffffffffffffL

        const val ARP_RETRY_MS = 1_000L
        const val ARP_TTL_MS = 5 * 60 * 1_000L
        const val ARP_SWEEP_GAP_MS = 8L
        const val SCAN_PASSES = 2
        const val SCAN_PASS_GAP_MS = 1_500L
        const val SCAN_FIRST_DELAY_MS = 5_000L
        const val SCAN_INTERVAL_MS = 120_000L
        const val SCAN_POLL_MS = 500L
        const val READER_JOIN_MS = 500L
        const val DROP_LOG_EVERY = 500L

        fun mask(prefix: Int): Long =
            if (prefix <= 0) 0L else (0xffffffffL shl (32 - prefix)) and 0xffffffffL

        fun readInt(data: ByteArray, offset: Int): Long =
            ((data[offset].toLong() and 0xff) shl 24) or
                ((data[offset + 1].toLong() and 0xff) shl 16) or
                ((data[offset + 2].toLong() and 0xff) shl 8) or
                (data[offset + 3].toLong() and 0xff)

        fun readShort(data: ByteArray, offset: Int): Int =
            ((data[offset].toInt() and 0xff) shl 8) or (data[offset + 1].toInt() and 0xff)

        fun readMac(data: ByteArray, offset: Int): Long {
            var value = 0L
            for (i in 0 until 6) {
                value = (value shl 8) or (data[offset + i].toLong() and 0xff)
            }
            return value
        }

        fun buildArp(
            operation: Int,
            sourceMac: Long,
            sourceIp: Long,
            destMac: Long,
            destIp: Long,
        ): ByteArray {
            val out = ByteArray(ARP_LENGTH)
            out[0] = 0
            out[1] = 1 // Ethernet
            out[2] = 0x08
            out[3] = 0x00 // IPv4
            out[4] = 6
            out[5] = 4
            out[6] = ((operation shr 8) and 0xff).toByte()
            out[7] = (operation and 0xff).toByte()
            writeMac(out, 8, sourceMac)
            writeInt(out, 14, sourceIp)
            writeMac(out, 18, destMac)
            writeInt(out, 24, destIp)
            return out
        }

        fun writeMac(out: ByteArray, offset: Int, mac: Long) {
            for (i in 0 until 6) {
                out[offset + i] = ((mac shr (8 * (5 - i))) and 0xff).toByte()
            }
        }

        fun writeInt(out: ByteArray, offset: Int, value: Long) {
            out[offset] = ((value shr 24) and 0xff).toByte()
            out[offset + 1] = ((value shr 16) and 0xff).toByte()
            out[offset + 2] = ((value shr 8) and 0xff).toByte()
            out[offset + 3] = (value and 0xff).toByte()
        }
    }
}
