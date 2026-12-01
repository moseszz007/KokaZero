package dev.koka.zerotier.ui

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import dev.koka.zerotier.R
import dev.koka.zerotier.vpn.KokaVpnService

interface TunnelController {
    fun start()
    fun stop()
}

/**
 * Asks for the one-time VPN consent, then hands control to KokaVpnService.
 * Works from any Compose screen, phone or TV.
 */
@Composable
fun rememberTunnelController(): TunnelController {
    val context = LocalContext.current

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            KokaVpnService.start(context)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.consent_denied),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    return remember(context, launcher) {
        object : TunnelController {
            override fun start() {
                val consent = VpnService.prepare(context)
                if (consent != null) launcher.launch(consent) else KokaVpnService.start(context)
            }

            override fun stop() {
                KokaVpnService.stop(context)
            }
        }
    }
}
