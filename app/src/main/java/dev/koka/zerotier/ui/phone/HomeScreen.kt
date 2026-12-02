package dev.koka.zerotier.ui.phone

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.koka.zerotier.R
import dev.koka.zerotier.core.TunnelPhase
import dev.koka.zerotier.core.formatBytes
import dev.koka.zerotier.core.formatNwid
import dev.koka.zerotier.ui.NetworkRow
import dev.koka.zerotier.ui.UiState
import dev.koka.zerotier.ui.components.GlowPanel
import dev.koka.zerotier.ui.components.KokaTopBar
import dev.koka.zerotier.ui.components.MeshMark
import dev.koka.zerotier.ui.components.PowerOrb
import dev.koka.zerotier.ui.components.SectionHeader
import dev.koka.zerotier.ui.components.StatusPill
import dev.koka.zerotier.ui.components.ValueChip
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

@Composable
fun HomeScreen(
    state: UiState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenNetwork: (Long) -> Unit,
    onToggleNetwork: (Long, Boolean) -> Unit,
    onAddNetwork: () -> Unit,
    onSettings: () -> Unit,
    onReconnect: () -> Unit,
    onActivateNetwork: (Long) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Koka.background),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(360.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Koka.mint.copy(alpha = 0.10f), Color.Transparent),
                    ),
                ),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            item {
                KokaTopBar(
                    title = stringResource(R.string.app_name),
                    subtitle = if (state.nodeAddress.isNotBlank()) {
                        "${stringResource(R.string.node_address)} · ${state.nodeAddress}"
                    } else {
                        stringResource(R.string.tagline)
                    },
                    actions = {
                        IconButton(onClick = onSettings) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = stringResource(R.string.action_settings),
                                tint = Koka.muted,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    },
                )
            }

            item {
                HeroPanel(
                    state = state,
                    onToggle = { if (state.connected || state.connecting) onDisconnect() else onConnect() },
                    onReconnect = onReconnect,
                )
            }

            if (!state.coreAvailable) {
                item {
                    CoreMissingCard(error = state.coreError)
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.home_networks),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    action = {
                        Text(
                            text = state.networks.size.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = Koka.muted,
                        )
                    },
                )
            }

            if (state.settings.singleNetwork && state.networks.size > 1) {
                item {
                    Text(
                        text = stringResource(R.string.networks_single_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Koka.muted,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }

            if (state.networks.isEmpty()) {
                item { EmptyNetworksCard(onAddNetwork) }
            } else {
                items(state.networks, key = { it.record.nwid }) { row ->
                    NetworkCard(
                        row = row,
                        singleMode = state.settings.singleNetwork,
                        onClick = { onOpenNetwork(row.record.nwid) },
                        onToggle = { enabled -> onToggleNetwork(row.record.nwid, enabled) },
                        onActivate = { onActivateNetwork(row.record.nwid) },
                    )
                }
            }

            item {
                OutlinedButton(
                    onClick = onAddNetwork,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Koka.outline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Koka.mint),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.action_add_network))
                }
            }
        }
    }
}

@Composable
private fun HeroPanel(state: UiState, onToggle: () -> Unit, onReconnect: () -> Unit) {
    val statusText = when (state.phase) {
        TunnelPhase.ON -> stringResource(R.string.status_connected)
        TunnelPhase.CONNECTING -> stringResource(R.string.status_connecting)
        TunnelPhase.ERROR -> stringResource(R.string.status_error)
        TunnelPhase.OFF -> stringResource(R.string.status_off)
    }
    val activeNetworks = state.networks.count { it.online }

    GlowPanel(modifier = Modifier.padding(horizontal = 20.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.displaySmall,
                color = Koka.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(
                    text = if (state.online) {
                        stringResource(R.string.node_online)
                    } else {
                        stringResource(R.string.node_offline)
                    },
                    color = if (state.online) Koka.mint else Koka.muted,
                )

            }

            Spacer(Modifier.height(8.dp))
            PowerOrb(
                connected = state.connected,
                connecting = state.connecting,
                onClick = onToggle,
                enabled = state.coreAvailable,
            )
            Spacer(Modifier.height(4.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ValueChip(
                    label = stringResource(R.string.node_peers),
                    value = state.peers.toString(),
                )
                ValueChip(
                    label = stringResource(R.string.node_traffic_up),
                    value = formatBytes(state.traffic.txBytes),
                )
                ValueChip(
                    label = stringResource(R.string.node_traffic_down),
                    value = formatBytes(state.traffic.rxBytes),
                )
            }

            if (state.error != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Koka.danger,
                )
                TextButton(onClick = onReconnect) {
                    Text(stringResource(R.string.action_reconnect), color = Koka.mint)
                }
            }

            if (activeNetworks > 0) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.home_routed_networks, activeNetworks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Koka.muted,
                )
            }
        }
    }
}

@Composable
private fun NetworkCard(
    row: NetworkRow,
    singleMode: Boolean,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onActivate: () -> Unit,
) {
    val runtime = row.runtime
    val healthy = runtime?.ok == true
    val accent = when {
        healthy -> Koka.mint
        runtime != null && runtime.statusCode == 0 -> Koka.warning
        runtime != null -> Koka.danger
        else -> Koka.muted
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = Koka.surface,
        border = BorderStroke(
            1.dp,
            if (healthy) Koka.mint.copy(alpha = 0.35f) else Koka.outline,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
            }
            Spacer(Modifier.width(14.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = row.record.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = Koka.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.record.label.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = formatNwid(row.record.nwid),
                        style = MonoStyle,
                        color = Koka.muted,
                    )
                }
                val ip = row.address
                if (ip.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = ip,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Koka.mint,
                    )
                }
            }

            if (singleMode) {
                SelectionDot(selected = row.record.enabled, onClick = onActivate)
            } else {
                Switch(
                    checked = row.record.enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Koka.background,
                        checkedTrackColor = Koka.mint,
                        uncheckedThumbColor = Koka.muted,
                        uncheckedTrackColor = Koka.surfaceHigh,
                    ),
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_chevron),
                contentDescription = null,
                tint = Koka.outline,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EmptyNetworksCard(onAdd: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(22.dp),
        color = Koka.surface,
        border = BorderStroke(1.dp, Koka.outline),
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MeshMark(size = 44.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.home_no_networks),
                style = MaterialTheme.typography.titleLarge,
                color = Koka.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.home_no_networks_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAdd,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Koka.mint,
                    contentColor = Color(0xFF00261A),
                ),
            ) {
                Text(stringResource(R.string.action_add_network))
            }
        }
    }
}

@Composable
private fun CoreMissingCard(error: String?) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        shape = RoundedCornerShape(18.dp),
        color = Koka.warning.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, Koka.warning.copy(alpha = 0.35f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.core_missing_title),
                style = MaterialTheme.typography.titleMedium,
                color = Koka.warning,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.core_missing_body),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
            )
            if (error != null) {
                Spacer(Modifier.height(6.dp))
                Text(text = error, style = MonoStyle, color = Koka.muted)
            }
        }
    }
}

/** Radio-style selector used when only one network can be active at a time. */
@Composable
private fun SelectionDot(selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .border(2.dp, if (selected) Koka.mint else Koka.outline, CircleShape),
        )
        if (selected) {
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Koka.mint),
            )
        }
    }
}
