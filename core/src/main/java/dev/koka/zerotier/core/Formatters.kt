package dev.koka.zerotier.core

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Locale

private val NWID_CHARS = "0123456789abcdef".toSet()

/** Formats a node/network id as 16 lowercase hex characters. */
fun formatNwid(value: Long): String = String.format(Locale.ROOT, "%016x", value)

/** ZeroTier node addresses are 40-bit, always shown as 10 hex characters. */
fun formatNodeAddress(value: Long): String =
    String.format(Locale.ROOT, "%010x", value and 0xFFFFFFFFFFL)

/**
 * Accepts `8056c2e21c000001`, `8056C2E2-1C00-0001`, a join URL
 * (`https://joinzt.com/addnetwork?nwid=8056c2e21c000001`) and anything with
 * stray spaces or non-breaking spaces from a copy-paste.
 *
 * Returns null when the input is not a plausible network id: exactly 16 hex
 * digits, leading byte not reserved (0x00 / 0xff).
 *
 * Note the ULong conversion: network ids routinely start with 8..f and do not
 * fit into a signed Long, which is why a plain toLongOrNull(16) rejected most
 * real ids.
 */
fun parseNwid(raw: String): Long? {
    val source = raw.substringAfter("nwid=", raw)

    val cleaned = StringBuilder(16)
    for (ch in source.lowercase(Locale.ROOT)) {
        when {
            ch in NWID_CHARS -> cleaned.append(ch)
            ch.isWhitespace() -> Unit
            ch == '\u00A0' || ch == '\u200B' || ch == '\uFEFF' -> Unit
            ch == '-' || ch == ':' || ch == '.' || ch == '_' -> Unit
            else -> return null // a typo, not a separator
        }
    }

    if (cleaned.length != 16) return null

    val firstByte = cleaned.substring(0, 2).toInt(16)
    if (firstByte == 0x00 || firstByte == 0xff) return null

    return cleaned.toString().toULongOrNull(16)?.toLong()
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
 *
 * [allowZero] must stay false for *assigned addresses*: `Builder.addAddress`
 * rejects a /0 prefix, and a zero port there just means "not set". Only routes
 * may legitimately be 0.0.0.0/0.
 */
fun InetSocketAddress?.prefixLength(default: Int = -1, allowZero: Boolean = false): Int {
    val addr = this ?: return if (default > 0) default else 24
    val max = addr.address.maxBits()
    if (max == 0) return if (default > 0) default else 24
    val bits = addr.port
    val lowest = if (allowZero) 0 else 1
    if (bits in lowest..max) return bits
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

/**
 * `Builder.addRoute` rejects targets with non-zero host bits ("non-zero prefix
 * bytes"), while assigned addresses are host addresses (10.0.0.5/24). Mask the
 * address before installing a route for its subnet.
 */
fun maskIpv4(address: InetAddress, prefix: Int): String {
    val value = ipv4ToLong(address)
    val mask = if (prefix <= 0) 0L else (0xffffffffL shl (32 - prefix)) and 0xffffffffL
    return longToIpv4(value and mask)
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
    return String.format(Locale.ROOT, "%.1f %s", value, units[unit])
}
