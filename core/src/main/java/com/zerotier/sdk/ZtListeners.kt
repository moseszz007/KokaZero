package com.zerotier.sdk

import java.net.InetSocketAddress

/*
 * Callback interfaces. Every method is invoked from a native thread, so
 * implementations must not block and must be thread safe.
 */

interface DataStoreGetListener {
    /** @return bytes copied into [outBuffer], -1 when missing, -2 on error. */
    fun onDataStoreGet(name: String, outBuffer: ByteArray): Long
}

interface DataStorePutListener {
    /** @return 0 on success. */
    fun onDataStorePut(name: String, data: ByteArray, secure: Boolean): Int

    /** @return 0 on success. */
    fun onDelete(name: String): Int
}

interface EventListener {
    fun onEvent(event: Event)
    fun onTrace(trace: String)
}

interface PacketSender {
    /**
     * @return 0 when the packet was handed to the OS, -1 if it could not be sent.
     */
    fun onSendPacketRequested(
        socket: Long,
        remoteAddress: InetSocketAddress,
        packetData: ByteArray,
        ttl: Int,
    ): Int
}

interface PathChecker {
    fun onPathCheck(
        address: Long,
        localSocket: Long,
        remoteAddress: InetSocketAddress?,
    ): Boolean

    fun onPathLookup(address: Long, localSocket: Int): InetSocketAddress?
}

interface VirtualNetworkFrameListener {
    fun onVirtualNetworkFrame(
        now: Long,
        nwid: Long,
        sourceMac: Long,
        destMac: Long,
        etherType: Long,
        vlanId: Long,
        frameData: ByteArray,
    )
}

interface VirtualNetworkConfigListener {
    fun onNetworkConfigurationUpdated(
        nwid: Long,
        operation: VirtualNetworkConfigOperation,
        config: VirtualNetworkConfig?,
    ): Int
}
