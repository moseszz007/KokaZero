package dev.koka.zerotier.ui.phone

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import android.widget.Toast
import dev.koka.zerotier.R
import dev.koka.zerotier.core.NetworkView
import dev.koka.zerotier.core.PeerView
import dev.koka.zerotier.ui.UiState
import dev.koka.zerotier.ui.components.InfoRow
import dev.koka.zerotier.ui.components.KokaTopBar
import dev.koka.zerotier.ui.components.SectionHeader
import dev.koka.zerotier.ui.components.StatusPill
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

@Composable
fun DiagnosticsScreen(
    state: UiState,
    onBack: () -> Unit,
    onRefreshConfig: () -> Unit = {},
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copied = stringResource(R.string.diagnostics_report_copied)
    val report = buildReport(state)

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.background),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            KokaTopBar(title = stringResource(R.string.diagnostics_title), onBack = onBack)

            Text(
                text = stringResource(R.string.diagnostics_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            SectionHeader(
                title = stringResource(R.string.diagnostics_node),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            Panel {
                InfoRow(stringResource(R.string.node_address), state.nodeAddress.ifBlank { "—" }, mono = true)
                InfoRow(
                    stringResource(R.string.details_status),
                    if (state.online) stringResource(R.string.node_online) else stringResource(R.string.node_offline),
                )
                InfoRow(stringResource(R.string.node_peers), state.peers.toString())
                if (!state.coreAvailable) {
                    InfoRow(stringResource(R.string.core_missing_title), state.coreError ?: "—")
                }
            }

            SectionHeader(
                title = stringResource(R.string.diagnostics_networks),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            if (state.networks.isEmpty()) {
                EmptyLine(stringResource(R.string.home_no_networks))
            } else {
                state.networks.forEach { row ->
                    Panel {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = row.record.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Koka.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            StatusPill(
                                text = row.runtime?.statusText ?: "—",
                                color = if (row.online) Koka.mint else Koka.muted,
                            )
                        }
                        InfoRow(stringResource(R.string.details_ip), row.runtime?.ips?.joinToString(", ").orEmpty().ifBlank { "—" }, mono = true)
                        InfoRow(stringResource(R.string.details_routes), row.runtime?.routes?.joinToString(", ").orEmpty().ifBlank { "—" }, mono = true)
                        InfoRow(stringResource(R.string.details_dns), row.runtime?.dns?.joinToString(", ").orEmpty().ifBlank { "—" }, mono = true)
                        InfoRow(stringResource(R.string.details_mtu), row.runtime?.mtu?.takeIf { it > 0 }?.toString() ?: "—")
                        InfoRow(
                            "broadcast / bridge / dhcp",
                            listOf(
                                row.runtime?.broadcastEnabled == true,
                                row.runtime?.bridgeEnabled == true,
                                row.runtime?.dhcpEnabled == true,
                            ).joinToString(" / ") { if (it) "on" else "off" },
                        )
                    }
                }
            }

            SectionHeader(
                title = stringResource(R.string.diagnostics_peers),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            if (state.peerList.isEmpty()) {
                EmptyLine(stringResource(R.string.diagnostics_no_peers))
            } else {
                state.peerList.forEach { peer -> PeerCard(peer) }
            }

            OutlinedButton(
                onClick = onRefreshConfig,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Koka.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Koka.onSurface),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text("Обновить конфигурацию сети")
            }

            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(report))
                    Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Koka.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Koka.mint),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_copy),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.diagnostics_copy))
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PeerCard(peer: PeerView) {
    Panel {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(peer.address, style = MonoStyle, color = Koka.onSurface, modifier = Modifier.weight(1f))
            Text(peer.role, style = MaterialTheme.typography.labelMedium, color = Koka.muted)
            Spacer(Modifier.width(10.dp))
            Text(
                if (peer.latency > 0) "${peer.latency} ms" else "—",
                style = MaterialTheme.typography.bodyMedium,
                color = if (peer.latency in 1..150) Koka.mint else Koka.warning,
            )
        }
        if (peer.paths.isEmpty()) {
            Text(
                text = stringResource(R.string.diagnostics_no_peers),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        } else {
            peer.paths.forEach { path ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = (if (path.preferred) "★ " else "  ") + path.endpoint,
                        style = MonoStyle,
                        color = if (path.preferred) Koka.mint else Koka.muted,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = when {
                            path.lastReceiveAgoMs < 0 -> "rx —"
                            path.lastReceiveAgoMs < 60_000 -> "rx ${path.lastReceiveAgoMs / 1000}s"
                            else -> "rx ${path.lastReceiveAgoMs / 60_000}m"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Koka.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
        color = Koka.surface,
        border = BorderStroke(1.dp, Koka.outline),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { content() }
    }
}

@Composable
private fun EmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Koka.muted,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

/** Plain-text dump the user can paste into a chat when asking for help. */
fun buildReport(state: UiState): String = buildString {
    appendLine("KokaZero diagnostics")
    appendLine("node: ${state.nodeAddress.ifBlank { "—" }}  online=${state.online}  peers=${state.peers}")
    appendLine("core: available=${state.coreAvailable}${state.coreError?.let { " err=$it" } ?: ""}")
    appendLine("phase: ${state.phase}${state.error?.let { " err=$it" } ?: ""}")
    state.networks.forEach { row ->
        appendLine(
            "network ${row.record.nwid.toString(16)} enabled=${row.record.enabled} " +
                "global=${row.record.allowGlobal} default=${row.record.allowDefault} " +
                "status=${row.runtime?.statusText ?: "—"}",
        )
        appendLine("  ips=${row.runtime?.ips ?: emptyList<String>()}")
        appendLine("  routes=${row.runtime?.routes ?: emptyList<String>()}")
        appendLine("  dns=${row.runtime?.dns ?: emptyList<String>()} mtu=${row.runtime?.mtu ?: 0}")
        appendLine(
            "  flags: broadcast=${row.runtime?.broadcastEnabled} bridge=${row.runtime?.bridgeEnabled} " +
                "dhcp=${row.runtime?.dhcpEnabled} private=${row.runtime?.isPrivate}",
        )
    }
    state.peerList.forEach { peer ->
        appendLine("peer ${peer.address} role=${peer.role} latency=${peer.latency}")
        peer.paths.forEach { path ->
            appendLine(
                "  path ${path.endpoint} preferred=${path.preferred} " +
                    "rxAgo=${path.lastReceiveAgoMs} txAgo=${path.lastSendAgoMs}",
            )
        }
    }
}
