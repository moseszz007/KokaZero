package dev.koka.zerotier.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import dev.koka.zerotier.core.KokaPrefs

/**
 * Brings the tunnel back after a reboot when the user enabled "start on boot".
 * If Android still requires VPN consent the receiver stays silent — the UI will
 * ask for it the next time the app is opened.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val prefs = KokaPrefs(context)
        if (!prefs.settings().startOnBoot) return
        if (prefs.networks().none { it.enabled }) return
        if (VpnService.prepare(context) != null) return

        try {
            KokaVpnService.start(context)
        } catch (t: Throwable) {
            Log.w(TAG, "cannot start tunnel on boot", t)
        }
    }

    private companion object {
        const val TAG = "KokaBoot"
    }
}
