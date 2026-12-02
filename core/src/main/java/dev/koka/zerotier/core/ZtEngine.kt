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
import java.net.DatagramPacket
import java.net.DatagramSocket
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
        _online.value = false
        _traffic.value = TrafficStats()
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

    private fun refreshStatus(n: Node) {
        val now = nowMs()
        if (now - lastNetworkPoll >= NETWORK_POLL_MS) {
            lastNetworkPoll = now
            val list = runCatching { n.networkList() }.getOrDefault(emptyList())
            _networks.value = list.associateBy { it.nwid }
            _online.value = runCatching { n.nodeStatus()?.online == true }.getOrDefault(false)
        }
        if (now - lastPeerPoll >= PEER_POLL_MS) {
            lastPeerPoll = now
            _peers.value = runCatching { n.peerList() }.getOrDefault(emptyList())
        }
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
            _events.tryEmit("event: $event")
        }

        override fun onTrace(trace: String) {
            // Emitted by the engine when built with ZT_TRACE (diagnostics builds).
            Log.d(TRACE_TAG, trace)
        }
    }

    private val frameListener = object : VirtualNetworkFrameListener {
        override fun onVirtualNetworkFrame(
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
        const val THREAD_JOIN_MS = 2_000L
        const val BROADCAST_MAC = 0xffffffffffffL

        private val ENGINE_SEQUENCE = java.util.concurrent.atomic.AtomicLong()
    }
}

