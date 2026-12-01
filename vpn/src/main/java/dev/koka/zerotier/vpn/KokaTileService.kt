package dev.koka.zerotier.vpn

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.koka.zerotier.core.TunnelPhase

/**
 * Quick Settings tile: one tap to bring the mesh up or down, which is the
 * fastest way to toggle KokaZero on a TV box without a mouse.
 */
class KokaTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        render()
    }

    override fun onClick() {
        when (TunnelBus.phase.value) {
            TunnelPhase.ON, TunnelPhase.CONNECTING -> KokaVpnService.stop(this)
            else -> {
                val consent = VpnService.prepare(this)
                if (consent == null) KokaVpnService.start(this) else openApp()
            }
        }
        // Do not wait for the service round trip: flip the tile right away.
        val wasActive = TunnelBus.phase.value == TunnelPhase.ON ||
            TunnelBus.phase.value == TunnelPhase.CONNECTING
        qsTile?.apply {
            state = if (wasActive) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            updateTile()
        }
    }

    private fun render() {
        val tile = qsTile ?: return
        val active = TunnelBus.phase.value == TunnelPhase.ON ||
            TunnelBus.phase.value == TunnelPhase.CONNECTING
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "KokaZero"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_koka)
        tile.updateTile()
    }

    private fun openApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
