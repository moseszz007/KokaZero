/*
 * KokaZero — Kotlin mirror of ZeroTierOne/java/src/com/zerotier/sdk/Node.java
 *
 * The native library is built from upstream sources by scripts/build-native.ps1
 * (see native/CMakeLists.txt). When libZeroTierOneJNI.so is missing the app
 * still runs, it simply reports the core as unavailable instead of crashing.
 */
package com.zerotier.sdk

import java.net.InetSocketAddress

class Node(private val nodeId: Long) {

    /**
     * Runs first time the core is touched. A missing library is remembered so we
     * do not retry a failing System.loadLibrary on every frame.
     */
    fun isInitialized(): Boolean = ensureLoaded() && node_isInited(nodeId)

    fun init(
        getListener: DataStoreGetListener,
        putListener: DataStorePutListener,
        sender: PacketSender,
        eventListener: EventListener,
        frameListener: VirtualNetworkFrameListener,
        configListener: VirtualNetworkConfigListener,
        pathChecker: PathChecker?,
    ): ResultCode {
        requireLoaded()
        return node_init(
            nodeId,
            getListener,
            putListener,
            sender,
            eventListener,
            frameListener,
            configListener,
            pathChecker,
        )
    }

    fun close() {
        if (ensureLoaded()) node_delete(nodeId)
    }

    fun processVirtualNetworkFrame(
        now: Long,
        nwid: Long,
        sourceMac: Long,
        destMac: Long,
        etherType: Int,
        vlanId: Int,
        frameData: ByteArray,
        nextBackgroundTaskDeadline: LongArray,
    ): ResultCode = processVirtualNetworkFrame(
        nodeId, now, nwid, sourceMac, destMac, etherType, vlanId, frameData, nextBackgroundTaskDeadline,
    )

    fun processWirePacket(
        now: Long,
        localSocket: Long,
        remoteAddress: InetSocketAddress,
        packetData: ByteArray,
        nextBackgroundTaskDeadline: LongArray,
    ): ResultCode = processWirePacket(
        nodeId, now, localSocket, remoteAddress, packetData, nextBackgroundTaskDeadline,
    )

    fun processBackgroundTasks(now: Long, nextBackgroundTaskDeadline: LongArray): ResultCode =
        processBackgroundTasks(nodeId, now, nextBackgroundTaskDeadline)

    fun joinNetwork(nwid: Long): ResultCode = join(nodeId, nwid)

    fun leaveNetwork(nwid: Long): ResultCode = leave(nodeId, nwid)

    fun multicastSubscribe(nwid: Long, multicastGroup: Long, multicastAdi: Long): ResultCode =
        multicastSubscribe(nodeId, nwid, multicastGroup, multicastAdi)

    fun multicastUnsubscribe(nwid: Long, multicastGroup: Long, multicastAdi: Long): ResultCode =
        multicastUnsubscribe(nodeId, nwid, multicastGroup, multicastAdi)

    fun orbit(moonWorldId: Long, moonSeed: Long): ResultCode = orbit(nodeId, moonWorldId, moonSeed)

    fun deorbit(moonWorldId: Long): ResultCode = deorbit(nodeId, moonWorldId)

    fun nodeAddress(): Long = address(nodeId)

    fun nodeStatus(): NodeStatus? = status(nodeId)

    fun nodeVersion(): Version? = version()

    fun networkConfig(nwid: Long): VirtualNetworkConfig? = networkConfig(nodeId, nwid)

    fun peerList(): List<Peer> = peers(nodeId)?.toList().orEmpty()

    fun networkList(): List<VirtualNetworkConfig> = networkConfigs(nodeId)?.toList().orEmpty()

    private fun requireLoaded() {
        if (!ensureLoaded()) {
            error("ZeroTier core is not available: ${loadError ?: "unknown load failure"}")
        }
    }

    // --- native surface, names must match ZeroTierOne/java/jni ---

    private external fun node_init(
        nodeId: Long,
        getListener: DataStoreGetListener,
        putListener: DataStorePutListener,
        sender: PacketSender,
        eventListener: EventListener,
        frameListener: VirtualNetworkFrameListener,
        configListener: VirtualNetworkConfigListener,
        pathChecker: PathChecker?,
    ): ResultCode

    private external fun node_isInited(nodeId: Long): Boolean

    private external fun node_delete(nodeId: Long)

    private external fun processVirtualNetworkFrame(
        nodeId: Long,
        now: Long,
        nwid: Long,
        sourceMac: Long,
        destMac: Long,
        etherType: Int,
        vlanId: Int,
        frameData: ByteArray,
        nextBackgroundTaskDeadline: LongArray,
    ): ResultCode

    private external fun processWirePacket(
        nodeId: Long,
        now: Long,
        localSocket: Long,
        remoteAddress: InetSocketAddress,
        packetData: ByteArray,
        nextBackgroundTaskDeadline: LongArray,
    ): ResultCode

    private external fun processBackgroundTasks(
        nodeId: Long,
        now: Long,
        nextBackgroundTaskDeadline: LongArray,
    ): ResultCode

    private external fun join(nodeId: Long, nwid: Long): ResultCode

    private external fun leave(nodeId: Long, nwid: Long): ResultCode

    private external fun multicastSubscribe(
        nodeId: Long,
        nwid: Long,
        multicastGroup: Long,
        multicastAdi: Long,
    ): ResultCode

    private external fun multicastUnsubscribe(
        nodeId: Long,
        nwid: Long,
        multicastGroup: Long,
        multicastAdi: Long,
    ): ResultCode

    private external fun orbit(nodeId: Long, moonWorldId: Long, moonSeed: Long): ResultCode

    private external fun deorbit(nodeId: Long, moonWorldId: Long): ResultCode

    private external fun address(nodeId: Long): Long

    private external fun status(nodeId: Long): NodeStatus?

    private external fun networkConfig(nodeId: Long, nwid: Long): VirtualNetworkConfig?

    private external fun version(): Version?

    private external fun peers(nodeId: Long): Array<Peer>?

    private external fun networkConfigs(nodeId: Long): Array<VirtualNetworkConfig>?

    override fun toString(): String = "Node($nodeId)"

    companion object {
        const val LIBRARY_NAME: String = "ZeroTierOneJNI"

        @Volatile
        private var loadState: Int = 0 // 0 = unknown, 1 = loaded, -1 = failed

        private var loadErrorText: String? = null

        @Synchronized
        fun ensureLoaded(): Boolean {
            if (loadState != 0) return loadState == 1
            loadState = try {
                System.loadLibrary(LIBRARY_NAME)
                1
            } catch (t: Throwable) {
                loadErrorText = t.message ?: t.javaClass.name
                -1
            }
            return loadState == 1
        }

        val isAvailable: Boolean get() = ensureLoaded()

        val loadError: String?
            get() {
                ensureLoaded()
                return loadErrorText
            }
    }
}
