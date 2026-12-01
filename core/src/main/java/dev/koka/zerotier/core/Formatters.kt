package dev.koka.zerotier.core

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress

private val NWID_CHARS = "0123456789abcdef".toSet()

/** Formats a node/network id as 16 lowercase hex characters. */
fun formatNwid(value: Long): String = "%016x".format(value)

/** ZeroTier node addresses are 40-bit, always shown as 10 hex characters. */
fun formatNodeAddress(value: Long): String = "%010x".format(value and 0xFFFFFFFFFFL)

/**
 * Accepts `8056c2e21c000001`, `8056C2E2-1C00-0001`, with or without dots, colons
 * and spaces. Returns null for anything that is not a plausible network id.
 */
fun parseNwid(raw: String): Long? {
    val cleaned = raw.lowercase().filter { it in NWID_CHARS }
    if (cleaned.length != 16) return null
    if (cleaned.all { it == '0' }) return null
    return cleaned.toLongOrNull(16)
}

fun formatMac(mac: Long): String = (0 until 6)
    .map { ((mac shr (8 * (5 - it))) and 0xff).toString(16).padStart(2, '0') }
    .joinToString(":")

fun InetSocketAddress?.ipOrEmpty(): String = this?.address?.hostAddress?.substringBefore('%') ?: ""

fun InetAddress.maxBits(): Int = when (this) {
    is Inet4Address -> 32
    is Inet6Address -> 128
    else -> 0
}

/**
 * ZeroTier carries the prefix length in the port field of route and address
 * sockets. Falls back to /24 (v4) and /64 (v6) when the value looks bogus.
 */
fun InetSocketAddress?.prefixLength(default: Int = -1): Int {
    val addr = this ?: return if (default > 0) default else 24
    val max = addr.address.maxBits()
    if (max == 0) return if (default > 0) default else 24
    val bits = addr.port
    if (bits in 1..max) return bits
    return if (default > 0) default else if (max == 32) 24 else 64
}

fun InetSocketAddress?.toCidr(): String {
    val addr = this ?: return ""
    val host = addr.address?.hostAddress?.substringBefore('%') ?: return ""
    return "$host/${addr.prefixLength()}"
}

/** Small IPv4 helper: converts a dotted quad into a 32-bit unsigned value. */
fun ipv4ToLong(address: InetAddress): Long {
    val b = address.address
    if (b.size != 4) return 0
    return ((b[0].toLong() and 0xff) shl 24) or
        ((b[1].toLong() and 0xff) shl 16) or
        ((b[2].toLong() and 0xff) shl 8) or
        (b[3].toLong() and 0xff)
}

fun longToIpv4(value: Long): String = listOf(24, 16, 8, 0)
    .joinToString(".") { ((value shr it) and 0xff).toString() }

/** Human readable byte count, `1.2 MB` style. */
fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    while (value >= 1024.0 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return "%.1f %s".format(value, units[unit])
}
