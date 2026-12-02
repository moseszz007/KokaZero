package dev.koka.zerotier.ui

import android.content.Context
import android.provider.Settings

/** Command that enables the system always-on VPN on devices without the UI. */
const val ADB_ALWAYS_ON =
    "adb shell settings put secure always_on_vpn_app dev.koka.zerotier"

/**
 * Whether this package is the system always-on VPN. The value lives in secure
 * settings, which any app may read (writing needs adb/root or the Settings UI).
 */
fun isAlwaysOnVpn(context: Context): Boolean = runCatching {
    Settings.Secure.getString(context.contentResolver, "always_on_vpn_app") ==
        context.packageName
}.getOrDefault(false)
