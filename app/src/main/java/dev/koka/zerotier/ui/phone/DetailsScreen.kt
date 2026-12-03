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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.koka.zerotier.R
import dev.koka.zerotier.core.MemberView
import dev.koka.zerotier.core.NetworkRecord
import dev.koka.zerotier.core.formatNwid
import dev.koka.zerotier.ui.NetworkRow
import dev.koka.zerotier.ui.UiState
import dev.koka.zerotier.ui.components.InfoRow
import dev.koka.zerotier.ui.components.KokaTopBar
import dev.koka.zerotier.ui.components.SectionHeader
import dev.koka.zerotier.ui.components.StatusPill
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

@Composable
fun DetailsScreen(
    state: UiState,
    nwid: Long,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    onUpdateRecord: ((NetworkRecord) -> NetworkRecord) -> Unit,
    onRemove: () -> Unit,
    onRescan: () -> Unit,
) {
    val row: NetworkRow? = state.networks.firstOrNull { it.record.nwid == nwid }
    if (row == null) {
        // Removed while this screen is on top: leave instead of rendering a blank page.
        LaunchedEffect(nwid) { onBack() }
        Box(Modifier.fillMaxSize().background(Koka.background))
        return
    }
    var showRename by rememberSaveable { mutableStateOf(false) }
    var showRemove by rememberSaveable { mutableStateOf(false) }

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
            KokaTopBar(
                title = row.record.displayName,
                subtitle = formatNwid(row.record.nwid),
                onBack = onBack,
            )

            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatusPill(
                    text = row.runtime?.statusText ?: stringResource(R.string.state_offline),
                    color = if (row.online) Koka.mint else Koka.muted,
                )
                StatusPill(
                    text = stringResource(if (row.record.enabled) R.string.state_enabled else R.string.state_disabled),
                    color = if (row.record.enabled) Koka.periwinkle else Koka.muted,
                )
            }

            Spacer(Modifier.height(16.dp))

            Panel {
                InfoRow(stringResource(R.string.details_ip), row.runtime?.ips?.joinToString(", ").orEmpty().ifBlank { "—" }, mono = true)
                InfoRow(stringResource(R.string.details_routes), row.runtime?.routes?.joinToString(", ").orEmpty().ifBlank { "—" }, mono = true)
                InfoRow(stringResource(R.string.details_dns), row.runtime?.dns?.joinToString(", ").orEmpty().ifBlank { "—" }, mono = true)
                InfoRow(
                    stringResource(R.string.details_mtu),
                    row.runtime?.mtu?.takeIf { it > 0 }?.toString() ?: "—",
                )
                InfoRow(stringResource(R.string.details_mac), row.runtime?.mac.orEmpty().ifBlank { "—" }, mono = true)
                InfoRow(
                    stringResource(R.string.details_type),
                    row.runtime?.let {
                        stringResource(
                            if (it.isPrivate) R.string.details_private else R.string.details_public,
                        )
                    } ?: "—",
                )
                InfoRow(
                    stringResource(R.string.details_revision),
                    row.runtime?.let { it.netconfRevision.toString() } ?: "—",
                )
            }

            SectionHeader(
                title = stringResource(R.string.members_title),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                action = {
                    TextButton(onClick = onRescan) {
                        Text(stringResource(R.string.members_refresh), color = Koka.mint)
                    }
                },
            )

            Text(
                text = stringResource(R.string.members_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = Koka.muted,
                modifier = Modifier.padding(horizontal = 20.dp),
            )

            Spacer(Modifier.height(8.dp))

            Panel {
                val members = state.members.filter { it.nwid == nwid }
                if (members.isEmpty()) {
                    Column(Modifier.padding(vertical = 12.dp)) {
                        Text(
                            text = stringResource(R.string.members_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Koka.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.members_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = Koka.muted,
                        )
                    }
                } else {
                    members.forEach { member -> MemberRow(member) }
                }
            }

            SectionHeader(
                title = stringResource(R.string.details_options),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
            Panel {
                OptionRow(
                    title = stringResource(R.string.details_allow_managed),
                    checked = row.record.allowManaged,
                    onCheckedChange = { value -> onUpdateRecord { it.copy(allowManaged = value) } },
                )
                OptionRow(
                    title = stringResource(R.string.details_allow_dns),
                    checked = row.record.allowDns,
                    onCheckedChange = { value -> onUpdateRecord { it.copy(allowDns = value) } },
                )
                OptionRow(
                    title = stringResource(R.string.details_allow_global),
                    checked = row.record.allowGlobal,
                    onCheckedChange = { value ->
                        onUpdateRecord { it.copy(allowGlobal = value, allowDefault = it.allowDefault && value) }
                    },
                )
                OptionRow(
                    title = stringResource(R.string.details_allow_default),
                    checked = row.record.allowDefault,
                    onCheckedChange = { value ->
                        onUpdateRecord { it.copy(allowDefault = value, allowGlobal = it.allowGlobal || value) }
                    },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { showRename = true },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Koka.outline),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Koka.onSurface),
                ) { Text(stringResource(R.string.details_rename)) }

                OutlinedButton(
                    onClick = { showRemove = true },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Koka.danger.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Koka.danger),
                ) { Text(stringResource(R.string.action_remove)) }
            }
        }
    }

    if (showRename) {
        var text by rememberSaveable { mutableStateOf(row.record.label) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            confirmButton = {
                TextButton(onClick = {
                    onRename(text)
                    showRename = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            title = { Text(stringResource(R.string.details_rename)) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.details_name_hint)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Koka.mint,
                        unfocusedBorderColor = Koka.outline,
                    ),
                )
            },
        )
    }

    if (showRemove) {
        AlertDialog(
            onDismissRequest = { showRemove = false },
            confirmButton = {
                TextButton(onClick = {
                    showRemove = false
                    onRemove()
                }) { Text(stringResource(R.string.action_remove), color = Koka.danger) }
            },
            dismissButton = {
                TextButton(onClick = { showRemove = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            title = { Text(row.record.displayName) },
            text = { Text(stringResource(R.string.details_remove_body)) },
        )
    }
}

@Composable
private fun MemberRow(member: MemberView) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = member.ip,
                    style = MonoStyle,
                    color = Koka.onSurface,
                )
                if (member.isSelf) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.members_self),
                        style = MaterialTheme.typography.labelSmall,
                        color = Koka.mint,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.members_peer, member.nodeAddress),
                style = MaterialTheme.typography.bodySmall,
                color = Koka.muted,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            if (member.latency > 0) {
                Text(
                    text = stringResource(R.string.members_latency, member.latency),
                    style = MonoStyle,
                    color = Koka.mint,
                )
            } else if (!member.isSelf) {
                Text(
                    text = stringResource(R.string.members_offline),
                    style = MaterialTheme.typography.bodySmall,
                    color = Koka.muted,
                )
            }
            if (!member.isSelf) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = seenAgo(member.lastSeenAgoMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = Koka.muted,
                )
            }
        }
    }
}

@Composable
private fun seenAgo(ms: Long): String = when {
    ms < 0L -> ""
    ms < 60_000L -> stringResource(R.string.members_seen_now)
    ms < 3_600_000L -> stringResource(R.string.members_seen_minutes, (ms / 60_000L).toInt())
    else -> stringResource(R.string.members_seen_hours, (ms / 3_600_000L).toInt())
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(20.dp),
        color = Koka.surface,
        border = BorderStroke(1.dp, Koka.outline),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { content() }
    }
}

@Composable
private fun OptionRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = Koka.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Koka.background,
                checkedTrackColor = Koka.mint,
                uncheckedThumbColor = Koka.muted,
                uncheckedTrackColor = Koka.surfaceHigh,
            ),
        )
    }
}

