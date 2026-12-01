package dev.koka.zerotier.ui.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.koka.zerotier.R
import dev.koka.zerotier.core.KokaSettings
import dev.koka.zerotier.core.TunnelPhase
import dev.koka.zerotier.core.formatBytes
import dev.koka.zerotier.core.formatNwid
import dev.koka.zerotier.core.parseNwid
import dev.koka.zerotier.ui.AddNetworkResult
import dev.koka.zerotier.ui.NetworkRow
import dev.koka.zerotier.ui.UiState
import dev.koka.zerotier.ui.components.InfoRow
import dev.koka.zerotier.ui.components.MeshMark
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

@Composable
fun TvHomeScreen(
    state: UiState,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenNetwork: (Long) -> Unit,
    onAddNetwork: () -> Unit,
    onSettings: () -> Unit,
) {
    val connectFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { connectFocus.requestFocus() } }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Koka.Background)
            .padding(horizontal = 56.dp, vertical = 40.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MeshMark(size = 36.dp)
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Koka.OnSurface,
                )
            }

            Spacer(Modifier.height(36.dp))

            Text(
                text = when (state.phase) {
                    TunnelPhase.ON -> stringResource(R.string.status_connected)
                    TunnelPhase.CONNECTING -> stringResource(R.string.status_connecting)
                    TunnelPhase.ERROR -> stringResource(R.string.status_error)
                    TunnelPhase.OFF -> stringResource(R.string.status_off)
                },
                style = MaterialTheme.typography.displaySmall,
                color = Koka.OnSurface,
            )

            Spacer(Modifier.height(10.dp))
            Text(
                text = state.nodeAddress.ifBlank { stringResource(R.string.node_address) },
                style = MonoStyle.copy(fontSize = MonoStyle.fontSize * 1.15f),
                color = Koka.Muted,
            )

            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvPill(
                    text = if (state.online) {
                        stringResource(R.string.node_online)
                    } else {
                        stringResource(R.string.node_offline)
                    },
                    color = if (state.online) Koka.Mint else Koka.Muted,
                )
                TvPill(
                    text = "${stringResource(R.string.node_peers)}: ${state.peers}",
                    color = Koka.Periwinkle,
                )
                TvPill(
                    text = "↑${formatBytes(state.traffic.txBytes)}",
                    color = Koka.Muted,
                )
                TvPill(
                    text = "↓${formatBytes(state.traffic.rxBytes)}",
                    color = Koka.Muted,
                )
            }

            if (state.error != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Koka.Danger,
                )
            }

            Spacer(Modifier.weight(1f))

            TvButton(
                label = if (state.connected || state.connecting) {
                    stringResource(R.string.tv_disconnect)
                } else {
                    stringResource(R.string.tv_connect)
                },
                onClick = { if (state.connected || state.connecting) onDisconnect() else onConnect() },
                modifier = Modifier.focusRequester(connectFocus),
                primary = !(state.connected || state.connecting),
                iconRes = R.drawable.ic_power,
            )

            Spacer(Modifier.height(18.dp))
            TvHint(stringResource(R.string.tv_hint))
        }

        Spacer(Modifier.width(48.dp))

        Column(modifier = Modifier.weight(0.58f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.home_networks),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Koka.OnSurface,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = state.networks.size.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = Koka.Muted,
                )
                Spacer(Modifier.weight(1f))
                TvIconButton(
                    iconRes = R.drawable.ic_settings,
                    contentDescription = stringResource(R.string.action_settings),
                    onClick = onSettings,
                )
            }

            Spacer(Modifier.height(18.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(state.networks, key = { it.record.nwid }) { row ->
                    TvNetworkCard(row = row, onClick = { onOpenNetwork(row.record.nwid) })
                }
                item {
                    TvFocusCard(
                        onClick = onAddNetwork,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                    ) { focused ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = null,
                                tint = if (focused) Koka.Mint else Koka.Muted,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(16.dp))
                            Text(
                                text = stringResource(R.string.action_add_network),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (focused) Color.White else Koka.OnSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvNetworkCard(row: NetworkRow, onClick: () -> Unit) {
    val healthy = row.runtime?.ok == true
    val accent = when {
        healthy -> Koka.Mint
        row.runtime != null -> Koka.Warning
        else -> Koka.Muted
    }

    TvFocusCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .background(accent.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .background(accent, CircleShape),
                )
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = row.record.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = Koka.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatNwid(row.record.nwid),
                    style = MonoStyle,
                    color = Koka.Muted,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                TvPill(
                    text = row.runtime?.statusText ?: stringResource(if (row.record.enabled) R.string.state_enabled else R.string.state_disabled),
                    color = accent,
                )
                if (row.address.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = row.address,
                        style = MonoStyle,
                        color = Koka.Mint,
                    )
                }
            }
        }
    }
}

@Composable
fun TvDetailsScreen(
    state: UiState,
    nwid: Long,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleDefault: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val row = state.networks.firstOrNull { it.record.nwid == nwid } ?: return
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { backFocus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.Background)
            .padding(horizontal = 56.dp, vertical = 40.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.record.displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Koka.OnSurface,
                )
                Spacer(Modifier.width(16.dp))
                TvPill(
                    text = row.runtime?.statusText ?: stringResource(R.string.state_offline),
                    color = if (row.online) Koka.Mint else Koka.Muted,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(formatNwid(row.record.nwid), style = MonoStyle, color = Koka.Muted)

            Spacer(Modifier.height(24.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                InfoColumn(
                    modifier = Modifier.weight(1f),
                    rows = listOf(
                        stringResource(R.string.details_ip) to
                            row.runtime?.ips?.joinToString(", ").orEmpty().ifBlank { "—" },
                        stringResource(R.string.details_routes) to
                            row.runtime?.routes?.joinToString(", ").orEmpty().ifBlank { "—" },
                        stringResource(R.string.details_dns) to
                            row.runtime?.dns?.joinToString(", ").orEmpty().ifBlank { "—" },
                        stringResource(R.string.details_mtu) to (row.runtime?.mtu ?: 0).toString(),
                    ),
                )
                InfoColumn(
                    modifier = Modifier.weight(1f),
                    rows = listOf(
                        stringResource(R.string.details_mac) to row.runtime?.mac.orEmpty().ifBlank { "—" },
                        stringResource(R.string.details_type) to stringResource(
                            if (row.runtime?.isPrivate == false) R.string.details_public else R.string.details_private,
                        ),
                        stringResource(R.string.details_revision) to (row.runtime?.netconfRevision ?: 0L).toString(),
                        stringResource(R.string.details_status) to (row.runtime?.statusText ?: "—"),
                    ),
                )
            }

            Spacer(Modifier.height(24.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TvButton(
                    label = if (row.record.enabled) {
                        stringResource(R.string.tv_disconnect)
                    } else {
                        stringResource(R.string.tv_connect)
                    },
                    onClick = { onToggleEnabled(!row.record.enabled) },
                    primary = false,
                )
                TvButton(
                    label = stringResource(R.string.details_allow_default),
                    onClick = { onToggleDefault(!row.record.allowDefault) },
                    primary = false,
                    iconRes = if (!row.record.allowDefault) R.drawable.ic_shield else R.drawable.ic_check,
                )
                TvButton(
                    label = stringResource(R.string.action_remove),
                    onClick = onRemove,
                    primary = false,
                    iconRes = R.drawable.ic_delete,
                )
            }

            Spacer(Modifier.weight(1f))

            TvButton(
                label = stringResource(R.string.action_back),
                onClick = onBack,
                modifier = Modifier.focusRequester(backFocus),
                primary = false,
                iconRes = R.drawable.ic_back,
            )
        }
    }
}

@Composable
private fun InfoColumn(modifier: Modifier, rows: List<Pair<String, String>>) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = Koka.Surface,
        border = BorderStroke(1.dp, Koka.Outline),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            rows.forEach { (label, value) ->
                InfoRow(label = label, value = value, mono = value.any { it == ':' || it == '.' })
            }
        }
    }
}

@Composable
fun TvAddScreen(
    onBack: () -> Unit,
    onAdd: (String) -> AddNetworkResult,
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fieldFocus.requestFocus() } }

    val formatError = stringResource(R.string.network_add_error_format)
    val existsError = stringResource(R.string.network_add_error_exists)

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.Background),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Koka.Surface,
            border = BorderStroke(1.dp, Koka.Outline),
        ) {
            Column(
                modifier = Modifier
                    .width(720.dp)
                    .padding(36.dp),
            ) {
                Text(
                    text = stringResource(R.string.network_add_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Koka.OnSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.network_add_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Koka.Muted,
                )
                Spacer(Modifier.height(22.dp))

                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it.take(32)
                        error = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(fieldFocus),
                    singleLine = true,
                    textStyle = MonoStyle.copy(fontSize = MonoStyle.fontSize * 1.3f),
                    placeholder = {
                        Text(
                            text = "8056c2e21c000001",
                            style = MonoStyle.copy(fontSize = MonoStyle.fontSize * 1.3f),
                            color = Koka.Outline,
                        )
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Koka.Mint,
                        unfocusedBorderColor = Koka.Outline,
                        focusedTextColor = Koka.OnSurface,
                        unfocusedTextColor = Koka.OnSurface,
                    ),
                )

                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(text = error!!, color = Koka.Danger, style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(Modifier.height(26.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TvButton(
                        label = stringResource(R.string.action_add_network),
                        onClick = {
                            if (parseNwid(input) == null) {
                                error = formatError
                            } else {
                                when (onAdd(input)) {
                                    AddNetworkResult.ADDED -> onBack()
                                    AddNetworkResult.DUPLICATE -> error = existsError
                                    AddNetworkResult.INVALID -> error = formatError
                                }
                            }
                        },
                        iconRes = R.drawable.ic_add,
                    )
                    TvButton(
                        label = stringResource(R.string.action_back),
                        onClick = onBack,
                        primary = false,
                    )
                }
            }
        }
    }
}

@Composable
fun TvSettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onSave: (KokaSettings) -> Unit,
    onWipe: () -> Unit,
    onAbout: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.Background)
            .padding(horizontal = 56.dp, vertical = 40.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Koka.OnSurface,
            )
            Spacer(Modifier.height(20.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_start_boot),
                        value = if (state.settings.startOnBoot) "ON" else "OFF",
                        onClick = { onSave(state.settings.copy(startOnBoot = !state.settings.startOnBoot)) },
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_notification),
                        value = if (state.settings.showNotificationDetails) "ON" else "OFF",
                        onClick = {
                            onSave(
                                state.settings.copy(
                                    showNotificationDetails = !state.settings.showNotificationDetails,
                                ),
                            )
                        },
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_theme),
                        value = when (state.settings.themeMode) {
                            "light" -> stringResource(R.string.theme_light)
                            "system" -> stringResource(R.string.theme_system)
                            else -> stringResource(R.string.theme_dark)
                        },
                        onClick = {
                            val next = when (state.settings.themeMode) {
                                "dark" -> "light"
                                "light" -> "system"
                                else -> "dark"
                            }
                            onSave(state.settings.copy(themeMode = next))
                        },
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.node_address),
                        value = state.nodeAddress.ifBlank { "—" },
                        mono = true,
                        onClick = {},
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.about_title),
                        value = stringResource(R.string.settings_version),
                        onClick = onAbout,
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_wipe),
                        value = "⚠",
                        danger = true,
                        onClick = onWipe,
                    )
                }
            }

            Spacer(Modifier.weight(1f))
            TvButton(
                label = stringResource(R.string.action_back),
                onClick = onBack,
                primary = false,
                iconRes = R.drawable.ic_back,
            )
        }
    }
}

@Composable
private fun TvSettingRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    mono: Boolean = false,
    danger: Boolean = false,
) {
    TvFocusCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (danger) Koka.Danger else Koka.OnSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = if (mono) MonoStyle else MaterialTheme.typography.bodyLarge,
                color = if (danger) Koka.Danger else Koka.Muted,
            )
        }
    }
}

@Composable
fun TvAboutScreen(onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.Background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(820.dp)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MeshMark(size = 72.dp)
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.about_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Koka.OnSurface,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.about_body),
                style = MaterialTheme.typography.bodyLarge,
                color = Koka.Muted,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.about_license),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.Mint,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.about_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.Muted,
            )
            Spacer(Modifier.height(28.dp))
            TvButton(
                label = stringResource(R.string.action_back),
                onClick = onBack,
                primary = false,
                iconRes = R.drawable.ic_back,
            )
        }
    }
}


