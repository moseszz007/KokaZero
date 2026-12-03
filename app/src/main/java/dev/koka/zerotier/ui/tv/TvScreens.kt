package dev.koka.zerotier.ui.tv

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import dev.koka.zerotier.vpn.PairingServer
import dev.koka.zerotier.ui.components.QrCode
import dev.koka.zerotier.ui.isAlwaysOnVpn
import dev.koka.zerotier.core.KokaPrefs
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.koka.zerotier.BuildConfig
import dev.koka.zerotier.R
import dev.koka.zerotier.core.KokaSettings
import dev.koka.zerotier.core.MemberView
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
    onReconnect: () -> Unit,
) {
    val connectFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { connectFocus.requestFocus() } }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Koka.background)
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
                    color = Koka.onSurface,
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
                color = Koka.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(10.dp))
            Text(
                text = state.nodeAddress.ifBlank { "—" },
                style = MonoStyle.copy(fontSize = MonoStyle.fontSize * 1.15f),
                color = Koka.muted,
            )

            Spacer(Modifier.height(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvPill(
                        text = if (state.online) {
                            stringResource(R.string.node_online)
                        } else {
                            stringResource(R.string.node_offline)
                        },
                        color = if (state.online) Koka.mint else Koka.muted,
                    )
                    TvPill(
                        text = stringResource(R.string.node_peers_value, state.peers),
                        color = Koka.periwinkle,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvPill(
                        text = stringResource(R.string.traffic_up_value, formatBytes(state.traffic.txBytes)),
                        color = Koka.muted,
                    )
                    TvPill(
                        text = stringResource(R.string.traffic_down_value, formatBytes(state.traffic.rxBytes)),
                        color = Koka.muted,
                    )
                }
            }

            if (state.error != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = state.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Koka.danger,
                )
                Spacer(Modifier.height(10.dp))
                TvButton(
                    label = stringResource(R.string.action_reconnect),
                    onClick = onReconnect,
                    primary = false,
                    iconRes = R.drawable.ic_refresh,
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
                    color = Koka.onSurface,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = state.networks.size.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = Koka.muted,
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
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(state.networks, key = { it.record.nwid }) { row ->
                    TvNetworkCard(
                        row = row,
                        singleMode = state.settings.singleNetwork,
                        onClick = { onOpenNetwork(row.record.nwid) },
                    )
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
                                tint = if (focused) Koka.mint else Koka.muted,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(16.dp))
                            Text(
                                text = stringResource(R.string.action_add_network),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (focused) Koka.mint else Koka.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvNetworkCard(row: NetworkRow, singleMode: Boolean, onClick: () -> Unit) {
    val healthy = row.runtime?.ok == true
    val accent = when {
        healthy -> Koka.mint
        row.runtime != null -> Koka.warning
        else -> Koka.muted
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
                    color = Koka.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.record.label.isNotBlank()) {
                    Text(
                        text = formatNwid(row.record.nwid),
                        style = MonoStyle,
                        color = Koka.muted,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (singleMode && row.record.enabled) {
                    TvPill(text = stringResource(R.string.state_active), color = Koka.mint)
                    Spacer(Modifier.height(6.dp))
                }
                TvPill(
                    text = row.runtime?.statusText ?: stringResource(if (row.record.enabled) R.string.state_enabled else R.string.state_disabled),
                    color = accent,
                )
                if (row.address.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = row.address,
                        style = MonoStyle,
                        color = Koka.mint,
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
    onMembers: () -> Unit,
) {
    val row = state.networks.firstOrNull { it.record.nwid == nwid }
    if (row == null) {
        LaunchedEffect(nwid) { onBack() }
        Box(Modifier.fillMaxSize().background(Koka.background))
        return
    }
    val backFocus = remember { FocusRequester() }
    val firstActionFocus = remember { FocusRequester() }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    val confirmFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstActionFocus.requestFocus() } }
    LaunchedEffect(confirmRemove) {
        if (confirmRemove) runCatching { confirmFocus.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.background)
            .padding(horizontal = 56.dp, vertical = 40.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.record.displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Koka.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(12.dp))
                Spacer(Modifier.width(16.dp))
                TvPill(
                    text = row.runtime?.statusText ?: stringResource(R.string.state_offline),
                    color = if (row.online) Koka.mint else Koka.muted,
                )
                Spacer(Modifier.width(8.dp))
                TvPill(
                    text = stringResource(
                        if (row.record.enabled) R.string.state_enabled else R.string.state_disabled,
                    ),
                    color = if (row.record.enabled) Koka.periwinkle else Koka.muted,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(formatNwid(row.record.nwid), style = MonoStyle, color = Koka.muted)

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
                        stringResource(R.string.details_mtu) to
                            (row.runtime?.mtu?.takeIf { it > 0 }?.toString() ?: "—"),
                    ),
                )
                InfoColumn(
                    modifier = Modifier.weight(1f),
                    rows = listOf(
                        stringResource(R.string.details_mac) to row.runtime?.mac.orEmpty().ifBlank { "—" },
                        stringResource(R.string.details_type) to stringResource(
                            if (row.runtime?.isPrivate == false) R.string.details_public else R.string.details_private,
                        ),
                        stringResource(R.string.details_revision) to
                            (row.runtime?.let { it.netconfRevision.toString() } ?: "—"),
                        stringResource(R.string.details_status) to (row.runtime?.statusText ?: "—"),
                    ),
                )
            }

            Spacer(Modifier.height(24.dp))

            TvButton(
                label = stringResource(
                    R.string.members_title_count,
                    state.members.count { it.nwid == nwid },
                ),
                onClick = onMembers,
                primary = false,
                iconRes = R.drawable.ic_lan,
            )

            Spacer(Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TvButton(
                    label = if (row.record.enabled) {
                        stringResource(R.string.network_disable)
                    } else {
                        stringResource(R.string.network_enable)
                    },
                    onClick = { onToggleEnabled(!row.record.enabled) },
                    modifier = Modifier.focusRequester(firstActionFocus),
                    primary = false,
                )
                TvButton(
                    label = stringResource(R.string.details_default_route),
                    onClick = { onToggleDefault(!row.record.allowDefault) },
                    primary = false,
                    iconRes = if (!row.record.allowDefault) R.drawable.ic_shield else R.drawable.ic_check,
                )
                if (!confirmRemove) {
                    TvButton(
                        label = stringResource(R.string.action_remove),
                        onClick = { confirmRemove = true },
                        primary = false,
                        iconRes = R.drawable.ic_delete,
                    )
                } else {
                    TvButton(
                        label = stringResource(R.string.action_remove),
                        onClick = {
                            confirmRemove = false
                            onRemove()
                        },
                        modifier = Modifier.focusRequester(confirmFocus),
                        iconRes = R.drawable.ic_delete,
                    )
                    TvButton(
                        label = stringResource(R.string.action_cancel),
                        onClick = { confirmRemove = false },
                        primary = false,
                    )
                }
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
        color = Koka.surface,
        border = BorderStroke(1.dp, Koka.outline),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            rows.forEach { (label, value) ->
                InfoRow(label = label, value = value, mono = value.any { it == ':' || it == '.' })
            }
        }
    }
}

@Composable
fun TvMembersScreen(
    state: UiState,
    nwid: Long,
    onBack: () -> Unit,
    onRescan: () -> Unit,
) {
    val row = state.networks.firstOrNull { it.record.nwid == nwid }
    if (row == null) {
        LaunchedEffect(nwid) { onBack() }
        Box(Modifier.fillMaxSize().background(Koka.background))
        return
    }
    val rescanFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { rescanFocus.requestFocus() } }
    val members = state.members.filter { it.nwid == nwid }

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.background)
            .padding(horizontal = 56.dp, vertical = 40.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.record.displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Koka.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (row.record.label.isNotBlank()) {
                    Spacer(Modifier.width(16.dp))
                    Text(text = formatNwid(nwid), style = MonoStyle, color = Koka.muted)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.members_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
            )

            Spacer(Modifier.height(20.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvButton(
                            label = stringResource(R.string.members_refresh),
                            onClick = onRescan,
                            modifier = Modifier.focusRequester(rescanFocus),
                            iconRes = R.drawable.ic_refresh,
                        )
                        TvButton(
                            label = stringResource(R.string.action_back),
                            onClick = onBack,
                            primary = false,
                            iconRes = R.drawable.ic_back,
                        )
                    }
                }
                if (members.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.members_empty_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Koka.muted,
                        )
                    }
                } else {
                    items(members, key = { it.ip }) { member ->
                        TvMemberRow(member)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvMemberRow(member: MemberView) {
    val latency = if (member.latency > 0) {
        stringResource(R.string.members_latency, member.latency)
    } else {
        null
    }
    val seen = when {
        member.isSelf || member.lastSeenAgoMs < 0L -> null
        member.lastSeenAgoMs < 60_000L -> stringResource(R.string.members_seen_now)
        member.lastSeenAgoMs < 3_600_000L ->
            stringResource(R.string.members_seen_minutes, (member.lastSeenAgoMs / 60_000L).toInt())
        else ->
            stringResource(R.string.members_seen_hours, (member.lastSeenAgoMs / 3_600_000L).toInt())
    }
    val detail = if (member.isSelf) {
        stringResource(R.string.members_self)
    } else {
        listOfNotNull(
            stringResource(R.string.members_peer, member.nodeAddress),
            latency,
            seen,
        ).joinToString(" · ")
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Koka.surface,
        border = BorderStroke(1.dp, Koka.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = member.ip,
                    style = MonoStyle,
                    color = if (member.isSelf) Koka.mint else Koka.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Koka.muted,
                )
            }
            if (latency != null) {
                Text(text = latency, style = MonoStyle, color = Koka.mint)
            }
        }
    }
}

@Composable
fun TvAddScreen(
    state: UiState,
    onBack: () -> Unit,
    onAdd: (String) -> AddNetworkResult,
    onPaired: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { KokaPrefs(context.applicationContext) }
    val server = remember(prefs) { PairingServer(prefs) { onPaired() } }

    var mode by remember { mutableStateOf(MODE_PHONE) }
    var url by remember { mutableStateOf<String?>(null) }
    var pairingFailed by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val formatError = stringResource(R.string.network_add_error_format)
    val existsError = stringResource(R.string.network_add_error_exists)

    // The pairing server lives exactly as long as this screen is open.
    DisposableEffect(server) {
        pairingFailed = !server.start(state.nodeAddress)
        url = server.url
        if (pairingFailed) mode = MODE_KEYPAD
        onDispose { server.stop() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.background)
            .padding(horizontal = 56.dp, vertical = 36.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Text(
                text = stringResource(R.string.network_add_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Koka.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.network_add_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
            )

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(
                    label = stringResource(R.string.add_mode_phone),
                    onClick = { mode = MODE_PHONE },
                    primary = mode == MODE_PHONE,
                )
                TvButton(
                    label = stringResource(R.string.add_mode_remote),
                    onClick = { mode = MODE_KEYPAD },
                    primary = mode == MODE_KEYPAD,
                )
            }
            Spacer(Modifier.height(22.dp))

            if (mode == MODE_PHONE) {
                PhonePanel(
                    url = url,
                    nodeAddress = state.nodeAddress,
                    failed = pairingFailed,
                    modifier = Modifier.weight(1f),
                )
            } else {
                RemotePanel(
                    state = state,
                    input = input,
                    onInput = {
                        input = it.take(16).lowercase()
                        error = null
                    },
                    onDigit = { digit ->
                        if (input.length < 16) {
                            input = (input + digit).lowercase()
                            error = null
                        }
                    },
                    onBackspace = { input = input.dropLast(1) },
                    onPickRecent = {
                        input = it
                        error = null
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(text = error!!, color = Koka.danger, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (mode == MODE_KEYPAD) {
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
                }
                TvButton(
                    label = stringResource(R.string.action_back),
                    onClick = onBack,
                    primary = false,
                    iconRes = R.drawable.ic_back,
                )
            }
        }
    }
}

@Composable
private fun PhonePanel(
    url: String?,
    nodeAddress: String,
    failed: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Top) {
        if (url != null) {
            QrCode(text = url, size = 300.dp)
        } else {
            Box(
                Modifier
                    .size(300.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Koka.surface),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (failed) {
                        stringResource(R.string.pairing_failed)
                    } else {
                        stringResource(R.string.pairing_starting)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Koka.muted,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }

        Spacer(Modifier.width(36.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.pairing_step_scan),
                style = MaterialTheme.typography.titleLarge,
                color = Koka.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.pairing_step_open),
                style = MaterialTheme.typography.bodyLarge,
                color = Koka.muted,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = url ?: "—",
                style = MonoStyle.copy(fontSize = MonoStyle.fontSize * 1.2f),
                color = Koka.mint,
            )
            Spacer(Modifier.height(26.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (nodeAddress.isNotBlank()) {
                    QrCode(text = nodeAddress, size = 108.dp, padding = 8.dp)
                    Spacer(Modifier.width(16.dp))
                }
                Column {
                    Text(
                        text = stringResource(R.string.pairing_node_address),
                        style = MaterialTheme.typography.labelMedium,
                        color = Koka.muted,
                    )
                    Text(
                        text = nodeAddress.ifBlank { "—" },
                        style = MonoStyle,
                        color = Koka.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.pairing_node_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Koka.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun RemotePanel(
    state: UiState,
    input: String,
    onInput: (String) -> Unit,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onPickRecent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier) {
        Column(Modifier.weight(1f)) {
            // Deliberately not a TextField: on a TV a focused text field swallows
            // the D-pad and opens the system keyboard, which is exactly what the
            // hex keypad exists to avoid.
            Box(
                modifier = Modifier
                    .width(420.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Koka.surface)
                    .border(1.dp, Koka.outline, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = input.ifEmpty { stringResource(R.string.network_add_placeholder) },
                    style = MonoStyle.copy(fontSize = MonoStyle.fontSize * 1.4f),
                    color = if (input.isEmpty()) Koka.outline else Koka.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            if (state.recent.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.add_recent),
                    style = MaterialTheme.typography.labelMedium,
                    color = Koka.muted,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.recent.take(3).forEach { nwid ->
                        TvButton(
                            label = formatNwid(nwid).takeLast(8),
                            onClick = { onPickRecent(formatNwid(nwid)) },
                            primary = false,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.add_keypad_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
            )
        }

        Spacer(Modifier.width(32.dp))

        HexKeypad(
            value = input,
            onDigit = onDigit,
            onBackspace = onBackspace,
        )
    }
}

@Composable
fun TvSettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onChange: ((KokaSettings) -> KokaSettings) -> Unit,
    onWipe: () -> Unit,
    onAbout: () -> Unit,
    onDiagnostics: () -> Unit,
) {
    var confirmWipe by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    var alwaysOnVpn by remember { mutableStateOf(isAlwaysOnVpn(context)) }
    LaunchedEffect(Unit) { alwaysOnVpn = isAlwaysOnVpn(context) }
    val wipeConfirmFocus = remember { FocusRequester() }
    val firstRowFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { runCatching { firstRowFocus.requestFocus() } }
    LaunchedEffect(confirmWipe) {
        if (confirmWipe) {
            // The confirmation card grows past the last visible row, so bring it
            // into view before moving focus there - otherwise the buttons sit
            // off screen and look missing.
            runCatching { listState.animateScrollToItem(8) }
            runCatching { wipeConfirmFocus.requestFocus() }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.background)
            .padding(horizontal = 56.dp, vertical = 40.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Koka.onSurface,
            )
            Spacer(Modifier.height(20.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_start_boot),
                        value = stringResource(
                            if (state.settings.startOnBoot) R.string.state_on else R.string.state_off,
                        ),
                        focusRequester = firstRowFocus,
                        onClick = { onChange { it.copy(startOnBoot = !it.startOnBoot) } },
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_notification),
                        value = stringResource(
                            if (state.settings.showNotificationDetails) R.string.state_on else R.string.state_off,
                        ),
                        onClick = { onChange { it.copy(showNotificationDetails = !it.showNotificationDetails) } },
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_single_network),
                        value = stringResource(
                            if (state.settings.singleNetwork) R.string.state_on else R.string.state_off,
                        ),
                        onClick = { onChange { it.copy(singleNetwork = !it.singleNetwork) } },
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
                            onChange {
                                val next = when (it.themeMode) {
                                    "dark" -> "light"
                                    "light" -> "system"
                                    else -> "dark"
                                }
                                it.copy(themeMode = next)
                            }
                        },
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.node_address),
                        value = state.nodeAddress.ifBlank { stringResource(R.string.value_none) },
                        mono = true,
                        interactive = false,
                        onClick = {},
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_always_on),
                        value = stringResource(
                            if (alwaysOnVpn) R.string.settings_always_on_on
                            else R.string.settings_always_on_off,
                        ),
                        onClick = {
                            val intent = Intent("android.settings.VPN_SETTINGS")
                            if (packageManagerResolves(context, intent)) {
                                runCatching { context.startActivity(intent) }
                            }
                        },
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.settings_diagnostics),
                        value = stringResource(R.string.settings_diagnostics_desc),
                        onClick = onDiagnostics,
                    )
                }
                item {
                    TvSettingRow(
                        title = stringResource(R.string.about_title),
                        value = stringResource(R.string.settings_version) + " " + BuildConfig.VERSION_NAME,
                        onClick = onAbout,
                    )
                }
                item {
                    if (!confirmWipe) {
                        TvSettingRow(
                            title = stringResource(R.string.settings_wipe),
                            value = "⚠",
                            danger = true,
                            onClick = { confirmWipe = true },
                        )
                    } else {
                        TvFocusCard(onClick = { confirmWipe = false }, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_wipe_confirm),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Koka.danger,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.settings_wipe_confirm_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Koka.muted,
                                )
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TvButton(
                                        label = stringResource(R.string.action_remove),
                                        onClick = {
                                            confirmWipe = false
                                            onWipe()
                                        },
                                        modifier = Modifier.focusRequester(wipeConfirmFocus),
                                        iconRes = R.drawable.ic_delete,
                                    )
                                    TvButton(
                                        label = stringResource(R.string.action_cancel),
                                        onClick = { confirmWipe = false },
                                        primary = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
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
    interactive: Boolean = true,
    focusRequester: FocusRequester? = null,
) {
    val body: @Composable ColumnScope.(Boolean) -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (danger) Koka.danger else Koka.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(24.dp))
            Text(
                text = value,
                style = if (mono) MonoStyle else MaterialTheme.typography.bodyMedium,
                color = if (danger) Koka.danger else Koka.muted,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }

    if (interactive) {
        val modifier = if (focusRequester != null) {
            Modifier.fillMaxWidth().focusRequester(focusRequester)
        } else {
            Modifier.fillMaxWidth()
        }
        TvFocusCard(onClick = onClick, modifier = modifier) { focused -> body(focused) }
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Koka.surface,
            border = BorderStroke(1.dp, Koka.outline),
        ) {
            Column(Modifier.padding(22.dp)) { body(false) }
        }
    }
}

@Composable
fun TvAboutScreen(onBack: () -> Unit) {
    val aboutBackFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { aboutBackFocus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.background),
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
                color = Koka.onSurface,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.about_body),
                style = MaterialTheme.typography.bodyLarge,
                color = Koka.muted,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.about_license),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.mint,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.about_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
            )
            Spacer(Modifier.height(28.dp))
            TvButton(
                label = stringResource(R.string.action_back),
                onClick = onBack,
                modifier = Modifier.focusRequester(aboutBackFocus),
                primary = false,
                iconRes = R.drawable.ic_back,
            )
        }
    }
}

private const val MODE_PHONE = 0
private const val MODE_KEYPAD = 1

private fun packageManagerResolves(
    context: android.content.Context,
    intent: android.content.Intent,
): Boolean = runCatching {
    context.packageManager.resolveActivity(intent, 0) != null
}.getOrDefault(false)
