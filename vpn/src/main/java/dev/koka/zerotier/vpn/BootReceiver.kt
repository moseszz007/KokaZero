package dev.koka.zerotier.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.util.Log
import androidx.core.app.NotificationCompat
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
        if (!prefs.settings().startOnBoot) {
            Log.i(TAG, "autostart disabled in settings")
            return
        }
        if (prefs.networks().none { it.enabled }) {
            Log.i(TAG, "no enabled networks, nothing to start")
            return
        }
        if (VpnService.prepare(context) != null) {
            // Consent was revoked (factory reset of the VPN settings, restore to
            // another device...). Tell the user instead of failing silently.
            Log.w(TAG, "VPN consent missing, cannot autostart")
            notifyConsentNeeded(context)
            return
        }

        try {
            Log.i(TAG, "starting tunnel after boot")
            KokaVpnService.start(context)
        } catch (t: Throwable) {
            Log.w(TAG, "cannot start tunnel on boot", t)
        }
    }

    /** Shown when autostart is blocked by a missing VPN permission. */
    private fun notifyConsentNeeded(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "KokaZero",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(channel)

        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: return
        val content = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        runCatching {
            manager.notify(
                NOTIFICATION_ID,
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_koka)
                    .setContentTitle("KokaZero")
                    .setContentText(context.getString(R.string.koka_consent_needed))
                    .setContentIntent(content)
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }

    private companion object {
        const val TAG = "KokaBoot"
        const val CHANNEL_ID = "boot"
        const val NOTIFICATION_ID = 1002
    }
}
