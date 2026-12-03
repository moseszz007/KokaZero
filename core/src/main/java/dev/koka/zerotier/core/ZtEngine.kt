package dev.koka.zerotier.core

import android.os.SystemClock
import android.util.Log
import com.zerotier.sdk.DataStoreGetListener
import com.zerotier.sdk.DataStorePutListener
import com.zerotier.sdk.Event
import com.zerotier.sdk.EventListener
import com.zerotier.sdk.Node
import com.zerotier.sdk.PacketSender
import com.zerotier.sdk.PathChecker
import com.zerotier.sdk.Peer
import com.zerotier.sdk.ResultCode
import com.zerotier.sdk.VirtualNetworkConfig
import com.zerotier.sdk.VirtualNetworkConfigListener
import com.zerotier.sdk.VirtualNetworkConfigOperation
import com.zerotier.sdk.VirtualNetworkFrameListener
import com.zerotier.sdk.VirtualNetworkStatus
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Ethernet frame travelling between the virtual network and the TUN device. */
class ZtFrame(
    val nwid: Long,
    val sourceMac: Long,
    val destMac: Long,
    val etherType: Int,
    val vlanId: Int,
    val data: ByteArray,
)

/** One discovered network member: node address plus the IP it uses on that network. */
class NetworkMember(
    val nwid: Long,
    val node: Long,
    val ip: String,
    var lastSeen: Long,
    val isSelf: Boolean = false,
)

/**
 * Owns one ZeroTier node: the UDP transport, the background task clock and the
 * frame bridge. All native callbacks arrive on threads owned by the node and
 * are re-published through StateFlows or forwarded to [onFrame].
 */
class ZtEngine(private val store: ZtDataStore) {

    private val nodeId: Long = SystemClock.elapsedRealtime() + ENGINE_SEQUENCE.incrementAndGet()

    private var node: Node? = null
    private var socket: DatagramSocket? = null

    private val running = AtomicBoolean(false)
    private var ticker: Thread? = null
    private var receiver: Thread? = null

    private val deadlineLock = Any()

    /** Serialises native calls that can race with node_delete(). */
    private val nativeLock = Any()
    private val deadline = longArrayOf(0L)

    private val _networks = MutableStateFlow<Map<Long, VirtualNetworkConfig>>(emptyMap())
    val networks: StateFlow<Map<Long, VirtualNetworkConfig>> = _networks.asStateFlow()

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    /**
     * Members discovered from traffic, keyed by network and ZeroTier address.
     *
     * The core never tells us another member's assigned address: it is only in
     * that member's own network config. Every frame we receive does carry the
     * sender's MAC (which encodes the node address for this network) plus an
     * IPv4 header or ARP body with the sender's IP, so the mapping can be
     * learned passively. An active scan (see TunBridge.scan) just makes the
     * members talk.
     */
    private val memberMap = HashMap<Pair<Long, Long>, NetworkMember>()
    private var lastMemberPublish = 0L

    private val _members = MutableStateFlow<List<NetworkMember>>(emptyList())
    val members: StateFlow<List<NetworkMember>> = _members.asStateFlow()

    private val _online = MutableStateFlow(false)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val _address = MutableStateFlow("")
    val address: StateFlow<String> = _address.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _traffic = MutableStateFlow(TrafficStats())
    val traffic: StateFlow<TrafficStats> = _traffic.asStateFlow()

    /** Set by the VPN service to react to a fatal engine error. */
    @Volatile
    var onFatal: ((String) -> Unit)? = null

    /** Set by the VPN service to push frames received from peers into the TUN. */
    @Volatile
    var onFrame: ((ZtFrame) -> Unit)? = null

    val isRunning: Boolean get() = running.get()

    fun networkConfig(nwid: Long): VirtualNetworkConfig? = synchronized(nativeLock) {
        node?.networkConfig(nwid)
    }

    fun nodeAddress(): String = _address.value.ifBlank { store.nodeAddress().orEmpty() }

    @Synchronized
    fun start(): ResultCode {
        if (running.get()) return ResultCode.RESULT_OK
        if (!Node.isAvailable) {
            _events.tryEmit("ZeroTier core is not available: ${Node.loadError}")
            return ResultCode.RESULT_FATAL_ERROR_INTERNAL
        }

        val fresh = Node(nodeId)
        val initResult = try {
            fresh.init(
                store,
                store,
                packetSender,
                eventListener,
                frameListener,
                configListener,
                pathChecker,
            )
        } catch (t: Throwable) {
            runCatching { fresh.close() }
            _events.tryEmit("Node init crashed: ${t.message}")
            return ResultCode.RESULT_FATAL_ERROR_INTERNAL
        }
        if (initResult != ResultCode.RESULT_OK) {
            runCatching { fresh.close() }
            _events.tryEmit("Node init failed: $initResult")
            return initResult
        }

        val udp = try {
            DatagramSocket(null).apply {
                reuseAddress = true
                soTimeout = SOCKET_TIMEOUT_MS
                bind(InetSocketAddress(0))
            }
        } catch (t: Throwable) {
            runCatching { fresh.close() }
            _events.tryEmit("Cannot open UDP socket: ${t.message}")
            return ResultCode.RESULT_FATAL_ERROR_INTERNAL
        }

        node = fresh
        socket = udp
        running.set(true)

        _address.value = formatNodeAddress(fresh.nodeAddress())

        ticker = Thread({ tickLoop(fresh) }, "zt-ticker").apply {
            isDaemon = true
            start()
        }
        receiver = Thread({ receiveLoop(fresh, udp) }, "zt-udp").apply {
            isDaemon = true
            start()
        }
        return ResultCode.RESULT_OK
    }

    @Synchronized
    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { socket?.close() }
        socket = null

        // Let the loops finish whatever native call they are inside before the
        // node is deleted: findNode() in the JNI dereferences the map entry.
        ticker?.interrupt()
        receiver?.interrupt()
        runCatching { ticker?.join(THREAD_JOIN_MS) }
        runCatching { receiver?.join(THREAD_JOIN_MS) }
        ticker = null
        receiver = null

        synchronized(nativeLock) {
            node?.let { runCatching { it.close() } }
            node = null
        }

        _networks.value = emptyMap()
        _peers.value = emptyList()
        synchronized(memberMap) { memberMap.clear() }
        _members.value = emptyList()
        _online.value = false
        _traffic.value = TrafficStats()
        subscribedGroups.clear()
        lastGroupSignature = ""
    }

    fun join(nwid: Long): ResultCode = synchronized(nativeLock) {
        val n = node ?: return ResultCode.RESULT_FATAL_ERROR_INTERNAL
        val result = n.joinNetwork(nwid)
        if (result != ResultCode.RESULT_OK) {
            _events.tryEmit("Join $nwid failed: $result")
        } else {
            // Subscribe to the all-ones multicast group (broadcast). Without an
            // explicit subscription some builds never announce the group, so
            // other members cannot deliver ARP frames to us.
            runCatching { n.multicastSubscribe(nwid, BROADCAST_MAC, 0L) }
                .onFailure { _events.tryEmit("multicastSubscribe failed: ${it.message}") }
        }
        result
    }

    fun leave(nwid: Long): ResultCode = synchronized(nativeLock) {
        node?.leaveNetwork(nwid) ?: ResultCode.RESULT_FATAL_ERROR_INTERNAL
    }

    /** Pushes an IP packet coming from the TUN device into the virtual network. */
    fun injectFrame(
        nwid: Long,
        sourceMac: Long,
        destMac: Long,
        etherType: Int,
        vlanId: Int,
        data: ByteArray,
    ): Boolean {
        if (!running.get()) return false
        val result = synchronized(nativeLock) {
            val n = node ?: return false
            synchronized(deadlineLock) {
                n.processVirtualNetworkFrame(
                    nowMs(), nwid, sourceMac, destMac, etherType, vlanId, data, deadline,
                )
            }
        }
        if (result.isFatal) {
            fail("Fatal frame error: $result")
            return false
        }
        _traffic.update { it.copy(txBytes = it.txBytes + data.size, txPackets = it.txPackets + 1) }
        return true
    }

    /** Called when the native engine reports a fatal problem. */
    private fun fail(message: String) {
        _events.tryEmit(message)
        running.set(false)
        onFatal?.invoke(message)
    }

    private fun tickLoop(n: Node) {
        while (running.get()) {
            try {
                val now = nowMs()
                val result = synchronized(deadlineLock) { n.processBackgroundTasks(now, deadline) }
                if (result.isFatal) {
                    fail("Fatal background error: $result")
                    break
                }
                refreshStatus(n)
                val next = synchronized(deadlineLock) { deadline[0] }
                val wait = (next - nowMs()).coerceIn(MIN_TICK_MS, MAX_TICK_MS)
                Thread.sleep(wait)
            } catch (t: InterruptedException) {
                break
            } catch (t: Throwable) {
                Log.w(TAG, "tick loop failure", t)
                Thread.sleep(MAX_TICK_MS)
            }
        }
    }

    private fun receiveLoop(n: Node, udp: DatagramSocket) {
        val buffer = ByteArray(65535)
        val packet = DatagramPacket(buffer, buffer.size)
        while (running.get()) {
            try {
                packet.setLength(buffer.size)
                udp.receive(packet)
                val data = buffer.copyOf(packet.length)
                val remote = packet.socketAddress as? InetSocketAddress ?: continue
                val result = synchronized(deadlineLock) {
                    n.processWirePacket(nowMs(), 0L, remote, data, deadline)
                }
                if (result.isFatal) {
                    fail("Fatal wire error: $result")
                    break
                }
                // Traffic counters are updated when frames cross the TUN bridge,
                // not here: UDP packets also include keepalives and are counted
                // twice otherwise.
            } catch (t: java.net.SocketTimeoutException) {
                continue
            } catch (t: Throwable) {
                if (!running.get()) break
                Log.w(TAG, "udp loop failure", t)
            }
        }
    }

    private var lastNetworkPoll = 0L
    private var lastPeerPoll = 0L

    /**
     * Multicast groups we have subscribed to, per network.
     *
     * ZeroTier turns IPv4 ARP broadcasts into multicasts and puts the queried
     * address into the group's ADI field (see
     * `MulticastGroup::deriveMulticastGroupForAddressResolution`). A node only
     * receives such a frame if it subscribed to the group for its own address,
     * which on desktop builds is done by the Ethernet tap implementation. We
     * have no tap, so nothing would subscribe and other members could never
     * reach us by IP: the node looks online, has an address, but ARP for it
     * goes unanswered.
     */
    private val subscribedGroups = HashMap<Long, MutableSet<Pair<Long, Long>>>()
    private var lastGroupSignature = ""

    private fun syncMulticastSubscriptions(n: Node, networks: List<VirtualNetworkConfig>) {
        val wanted = LinkedHashMap<Long, MutableSet<Pair<Long, Long>>>()
        for (config in networks) {
            if (config.status != VirtualNetworkStatus.NETWORK_STATUS_OK) continue
            val groups = LinkedHashSet<Pair<Long, Long>>()
            groups += BROADCAST_MAC to 0L
            val addresses = config.assignedAddresses ?: emptyArray()
            for (address in addresses) {
                groups += addressResolutionGroup(address) ?: continue
            }
            wanted[config.nwid] = groups
        }

        for ((nwid, have) in subscribedGroups.entries.toList()) {
            val want = wanted[nwid] ?: emptySet()
            for (group in have.toList()) {
                if (group in want) continue
                runCatching {
                    synchronized(nativeLock) {
                        synchronized(deadlineLock) { n.multicastUnsubscribe(nwid, group.first, group.second) }
                    }
                }
                have.remove(group)
            }
            if (have.isEmpty()) subscribedGroups.remove(nwid)
        }

        for ((nwid, want) in wanted) {
            val have = subscribedGroups.getOrPut(nwid) { LinkedHashSet() }
            for (group in want) {
                if (group in have) continue
                runCatching {
                    synchronized(nativeLock) {
                        synchronized(deadlineLock) { n.multicastSubscribe(nwid, group.first, group.second) }
                    }
                }
                have += group
            }
        }
        val signature = wanted.entries.joinToString(" ") { (nwid, groups) ->
            nwid.toString(16) + "=" + groups.joinToString(",") {
                "%012x@%08x".format(it.first and 0xffffffffffffL, it.second)
            }
        }
        if (signature != lastGroupSignature) {
            lastGroupSignature = signature
            ZtLog.write("mc", "subscribed groups: $signature")
        }
    }

    /** `MulticastGroup::deriveMulticastGroupForAddressResolution` from the core. */
    private fun addressResolutionGroup(address: InetSocketAddress): Pair<Long, Long>? {
        val inet = address.address ?: return null
        val raw = inet.address ?: return null
        return when (inet) {
            is Inet4Address -> if (raw.size == 4) {
                BROADCAST_MAC to (((raw[0].toLong() and 0xff) shl 24) or
                    ((raw[1].toLong() and 0xff) shl 16) or
                    ((raw[2].toLong() and 0xff) shl 8) or
                    (raw[3].toLong() and 0xff))
            } else {
                null
            }

            is Inet6Address -> if (raw.size == 16) {
                (0x3333ff000000L or
                    ((raw[13].toLong() and 0xff) shl 16) or
                    ((raw[14].toLong() and 0xff) shl 8) or
                    (raw[15].toLong() and 0xff)) to 0L
            } else {
                null
            }

            else -> null
        }
    }

    private fun refreshStatus(n: Node) {
        val now = nowMs()
        if (now - lastNetworkPoll >= NETWORK_POLL_MS) {
            lastNetworkPoll = now
            val list = runCatching { n.networkList() }.getOrDefault(emptyList())
            _networks.value = list.associateBy { it.nwid }
            _online.value = runCatching { n.nodeStatus()?.online == true }.getOrDefault(false)
            runCatching { syncMulticastSubscriptions(n, list) }
        }
        if (now - lastPeerPoll >= PEER_POLL_MS) {
            lastPeerPoll = now
            _peers.value = runCatching { n.peerList() }.getOrDefault(emptyList())
        }
        publishMembers(now)
    }

    private val packetSender = object : PacketSender {
        override fun onSendPacketRequested(
            socket: Long,
            remoteAddress: InetSocketAddress,
            packetData: ByteArray,
            ttl: Int,
        ): Int {
            val udp = this@ZtEngine.socket ?: return -1
            return try {
                udp.send(DatagramPacket(packetData, packetData.size, remoteAddress))
                0
            } catch (t: Throwable) {
                -1
            }
        }
    }

    private val eventListener = object : EventListener {
        override fun onEvent(event: Event) {
            when (event) {
                Event.EVENT_ONLINE -> _online.value = true
                Event.EVENT_OFFLINE -> _online.value = false
                Event.EVENT_FATAL_ERROR_IDENTITY_COLLISION ->
                    _events.tryEmit("Identity collision: delete app data and re-join")
                else -> Unit
            }
            ZtLog.write("event", event.name)
            _events.tryEmit("event: $event")
        }

        override fun onTrace(trace: String) {
            // Emitted by the engine when built with ZT_TRACE (diagnostics builds).
            Log.d(TRACE_TAG, trace)
            ZtLog.write("trace", trace)
        }
    }

    /**
     * Learns "which IP belongs to which node" from received frames.
     *
     * A ZeroTier MAC is the node address XORed with bytes of the network id
     * (see `MAC::fromAddress` in the core), so it can be decoded back even
     * though the JNI frame callback only exposes the MAC. The sender's IP comes
     * from the IPv4 header or from the ARP body.
     */
    private fun noteMember(nwid: Long, sourceMac: Long, etherType: Int, data: ByteArray) {
        val ownMac = _networks.value[nwid]?.mac
        if (ownMac != null && sourceMac == ownMac) return
        val node = addressFromMac(nwid, sourceMac)
        if (node <= 0L) return
        val ip = when (etherType) {
            0x0800 -> if (data.size >= 20) ipv4ToString(data, 12) else null
            0x0806 -> if (data.size >= 28) ipv4ToString(data, 14) else null
            else -> null
        } ?: return
        val now = nowMs()
        synchronized(memberMap) {
            val key = nwid to node
            val known = memberMap[key]
            if (known == null || known.ip != ip) {
                memberMap[key] = NetworkMember(nwid, node, ip, now)
                ZtLog.write("member", "${nwid.toString(16)} $ip node=${"%010x".format(node)}")
            } else {
                known.lastSeen = now
            }
        }
    }

    /** Inverse of `MAC::fromAddress`: recovers the 40-bit node address. */
    private fun addressFromMac(nwid: Long, mac: Long): Long {
        var a = mac and 0xffffffffffL
        a = a xor (((nwid shr 8) and 0xff) shl 32)
        a = a xor (((nwid shr 16) and 0xff) shl 24)
        a = a xor (((nwid shr 24) and 0xff) shl 16)
        a = a xor (((nwid shr 32) and 0xff) shl 8)
        a = a xor ((nwid shr 40) and 0xff)
        return a and 0xffffffffffL
    }

    private fun ipv4ToString(data: ByteArray, offset: Int): String? {
        if (offset + 4 > data.size) return null
        val a = data[offset].toInt() and 0xff
        val b = data[offset + 1].toInt() and 0xff
        val c = data[offset + 2].toInt() and 0xff
        val d = data[offset + 3].toInt() and 0xff
        if (a == 0 && b == 0 && c == 0 && d == 0) return null
        return "$a.$b.$c.$d"
    }

    private fun publishMembers(now: Long) {
        if (now - lastMemberPublish < MEMBER_PUBLISH_MS) return
        lastMemberPublish = now

        val entries = ArrayList<NetworkMember>()
        synchronized(memberMap) {
            memberMap.entries.removeAll { now - it.value.lastSeen > MEMBER_TTL_MS }
            for (m in memberMap.values) {
                entries += NetworkMember(m.nwid, m.node, m.ip, m.lastSeen, false)
            }
        }

        // Our own addresses are known from the network config, so keep ourselves
        // in the list as well: that is what makes "who is who" readable.
        val own = ownNodeAddress()
        if (own > 0L) {
            for (config in _networks.value.values) {
                for (socket in config.assignedAddresses.orEmpty()) {
                    val addr = socket.address as? Inet4Address ?: continue
                    val ip = addr.hostAddress ?: continue
                    entries += NetworkMember(config.nwid, own, ip, now, true)
                }
            }
        }

        _members.value = entries.sortedWith(compareBy({ it.nwid }, { ipToLong(it.ip) }))
    }

    private fun ownNodeAddress(): Long = _address.value.toLongOrNull(16) ?: 0L

    private fun ipToLong(ip: String): Long {
        var value = 0L
        for (part in ip.split('.')) {
            value = (value shl 8) or ((part.toIntOrNull() ?: 0).toLong() and 0xff)
        }
        return value
    }

    private val frameListener = object : VirtualNetworkFrameListener {        override fun onVirtualNetworkFrame(
            nwid: Long,
            sourceMac: Long,
            destMac: Long,
            etherType: Long,
            vlanId: Long,
            frameData: ByteArray,
        ) {
            // Never let an exception escape into native code: the engine treats
            // it as a fatal callback failure.
            runCatching {
                noteMember(nwid, sourceMac, etherType.toInt() and 0xffff, frameData)
                onFrame?.invoke(
                    ZtFrame(
                        nwid = nwid,
                        sourceMac = sourceMac,
                        destMac = destMac,
                        etherType = etherType.toInt() and 0xffff,
                        vlanId = vlanId.toInt(),
                        data = frameData,
                    ),
                )
            }.onFailure { Log.w(TAG, "frame handler failed", it) }
            _traffic.update { it.copy(rxBytes = it.rxBytes + frameData.size, rxPackets = it.rxPackets + 1) }
        }
    }

    private val configListener = object : VirtualNetworkConfigListener {
        override fun onNetworkConfigurationUpdated(
            nwid: Long,
            operation: VirtualNetworkConfigOperation,
            config: VirtualNetworkConfig?,
        ): Int {
            val current = _networks.value
            _networks.value = when (operation) {
                VirtualNetworkConfigOperation.VIRTUAL_NETWORK_CONFIG_OPERATION_DOWN,
                VirtualNetworkConfigOperation.VIRTUAL_NETWORK_CONFIG_OPERATION_DESTROY,
                -> current - nwid

                else -> if (config == null) current else current + (nwid to config)
            }
            return 0
        }
    }

    private val pathChecker = object : PathChecker {
        override fun onPathCheck(address: Long, localSocket: Long, remoteAddress: InetSocketAddress?): Boolean =
            true

        override fun onPathLookup(address: Long, localSocket: Int): InetSocketAddress? = null
    }

    private fun nowMs(): Long = SystemClock.elapsedRealtime()

    private companion object {
        const val TAG = "KokaZtEngine"
        const val TRACE_TAG = "KokaZtTrace"
        const val SOCKET_TIMEOUT_MS = 500
        const val MIN_TICK_MS = 20L
        const val MAX_TICK_MS = 250L
        const val NETWORK_POLL_MS = 1_000L
        const val PEER_POLL_MS = 2_000L
        const val MEMBER_PUBLISH_MS = 2_000L
        const val MEMBER_TTL_MS = 30 * 60_000L
        const val THREAD_JOIN_MS = 2_000L
        const val BROADCAST_MAC = 0xffffffffffffL

        private val ENGINE_SEQUENCE = java.util.concurrent.atomic.AtomicLong()
    }
}

