package dev.koka.zerotier.ui.phone

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import android.widget.Toast
import android.content.Intent
import dev.koka.zerotier.BuildConfig
import dev.koka.zerotier.R
import dev.koka.zerotier.ui.isAlwaysOnVpn
import dev.koka.zerotier.ui.ADB_ALWAYS_ON
import dev.koka.zerotier.core.KokaSettings
import dev.koka.zerotier.ui.UiState
import dev.koka.zerotier.ui.components.KokaTopBar
import dev.koka.zerotier.ui.components.SectionHeader
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onChange: ((KokaSettings) -> KokaSettings) -> Unit,
    onWipe: () -> Unit,
    onAbout: () -> Unit,
    onDiagnostics: () -> Unit,
) {
    var showWipe by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copiedText = stringResource(R.string.copied)

    val vpnSettingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val vpnSettingsIntent = remember(context) {
        val intent = Intent("android.settings.VPN_SETTINGS")
        if (context.packageManager.resolveActivity(intent, 0) != null) intent else null
    }

    var alwaysOnVpn by remember { mutableStateOf(isAlwaysOnVpn(context)) }

    LaunchedEffect(Unit) { alwaysOnVpn = isAlwaysOnVpn(context) }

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
            KokaTopBar(title = stringResource(R.string.settings_title), onBack = onBack)

            SectionHeader(
                title = stringResource(R.string.settings_general),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )

            Panel {
                ToggleRow(
                    title = stringResource(R.string.settings_start_boot),
                    subtitle = stringResource(R.string.settings_start_boot_desc),
                    checked = state.settings.startOnBoot,
                    onCheckedChange = { value -> onChange { it.copy(startOnBoot = value) } },
                )
                ToggleRow(
                    title = stringResource(R.string.settings_notification),
                    subtitle = stringResource(R.string.settings_notification_desc),
                    checked = state.settings.showNotificationDetails,
                    onCheckedChange = { value -> onChange { it.copy(showNotificationDetails = value) } },
                )
                ToggleRow(
                    title = stringResource(R.string.settings_single_network),
                    subtitle = stringResource(R.string.settings_single_network_desc),
                    checked = state.settings.singleNetwork,
                    onCheckedChange = { value -> onChange { it.copy(singleNetwork = value) } },
                )
            }

            SectionHeader(
                title = stringResource(R.string.settings_theme),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ThemeChip(
                    label = stringResource(R.string.theme_dark),
                    selected = state.settings.themeMode == "dark",
                    onClick = { onChange { it.copy(themeMode = "dark") } },
                    modifier = Modifier.weight(1f),
                )
                ThemeChip(
                    label = stringResource(R.string.theme_light),
                    selected = state.settings.themeMode == "light",
                    onClick = { onChange { it.copy(themeMode = "light") } },
                    modifier = Modifier.weight(1f),
                )
                ThemeChip(
                    label = stringResource(R.string.theme_system),
                    selected = state.settings.themeMode == "system",
                    onClick = { onChange { it.copy(themeMode = "system") } },
                    modifier = Modifier.weight(1f),
                )
            }

            SectionHeader(
                title = stringResource(R.string.settings_reliability),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )

            Panel {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_always_on),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Koka.onSurface,
                        )
                        Text(
                            text = stringResource(
                                if (alwaysOnVpn) R.string.settings_always_on_on else R.string.settings_always_on_off,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (alwaysOnVpn) Koka.mint else Koka.muted,
                        )
                    }
                    if (!alwaysOnVpn && vpnSettingsIntent != null) {
                        TextButton(onClick = { vpnSettingsLauncher.launch(vpnSettingsIntent) }) {
                            Text(stringResource(R.string.action_open), color = Koka.mint)
                        }
                    }
                }

                if (!alwaysOnVpn && vpnSettingsIntent == null) {
                    Text(
                        text = stringResource(R.string.settings_always_on_adb),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Koka.muted,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = ADB_ALWAYS_ON,
                            style = MonoStyle,
                            color = Koka.mint,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(ADB_ALWAYS_ON))
                                Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_copy),
                                contentDescription = stringResource(R.string.action_copy),
                                tint = Koka.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            SectionHeader(
                title = stringResource(R.string.settings_node),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )

            Panel {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.node_address),
                            style = MaterialTheme.typography.labelMedium,
                            color = Koka.muted,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = state.nodeAddress.ifBlank { "—" },
                            style = MonoStyle,
                            color = Koka.onSurface,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (state.nodeAddress.isNotBlank()) {
                                clipboard.setText(AnnotatedString(state.nodeAddress))
                                Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = stringResource(R.string.action_copy),
                            tint = Koka.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onDiagnostics)
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_diagnostics),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Koka.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.settings_diagnostics_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Koka.muted,
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron),
                        contentDescription = null,
                        tint = Koka.outline,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_wipe),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Koka.danger,
                        )
                        Text(
                            text = stringResource(R.string.settings_wipe_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Koka.muted,
                        )
                    }
                    IconButton(onClick = { showWipe = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                            tint = Koka.danger,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            SectionHeader(
                title = stringResource(R.string.settings_about),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )

            Panel {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onAbout)
                        .padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.about_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Koka.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.settings_version) + " " + BuildConfig.VERSION_NAME,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Koka.muted,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron),
                        contentDescription = null,
                        tint = Koka.outline,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    if (showWipe) {
        AlertDialog(
            onDismissRequest = { showWipe = false },
            confirmButton = {
                TextButton(onClick = {
                    showWipe = false
                    onWipe()
                }) { Text(stringResource(R.string.settings_wipe), color = Koka.danger) }
            },
            dismissButton = {
                TextButton(onClick = { showWipe = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            title = { Text(stringResource(R.string.settings_wipe_confirm)) },
            text = { Text(stringResource(R.string.settings_wipe_confirm_body)) },
        )
    }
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
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { content() }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = Koka.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Koka.muted,
            )
        }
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

@Composable
private fun ThemeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) Koka.mint.copy(alpha = 0.16f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) Koka.mint else Koka.outline),
    ) {
        Box(
            modifier = Modifier.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Koka.mint else Koka.muted,
            )
        }
    }
}

