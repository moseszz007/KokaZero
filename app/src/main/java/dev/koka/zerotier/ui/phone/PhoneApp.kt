package dev.koka.zerotier.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.koka.zerotier.ui.KokaViewModel
import dev.koka.zerotier.ui.rememberTunnelController
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.KokaTheme

private object Route {
    const val HOME = "home"
    const val DETAILS = "details"
    const val ADD = "add"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val DIAGNOSTICS = "diagnostics"
}

@Composable
fun PhoneApp(viewModel: KokaViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val controller = rememberTunnelController()

    var route by rememberSaveable { mutableStateOf(Route.HOME) }
    var selected by rememberSaveable { mutableStateOf(0L) }

    val darkTheme = when (state.settings.themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    BackHandler(enabled = route != Route.HOME) {
        route = when (route) {
            Route.ABOUT -> Route.SETTINGS
            else -> Route.HOME
        }
    }

    // A network can disappear while its details screen is open (removed from the
    // TV remote, restored process, ...). Never leave the user on a blank screen.
    LaunchedEffect(route, state.networks) {
        if (route == Route.DETAILS && state.networks.none { it.record.nwid == selected }) {
            route = Route.HOME
        }
    }

    KokaTheme(darkTheme = darkTheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = Koka.background) {
            Box(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            AnimatedContent(
                targetState = route,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "phone-nav",
            ) { current ->
                when (current) {
                    Route.DETAILS -> DetailsScreen(
                        state = state,
                        nwid = selected,
                        onBack = { route = Route.HOME },
                        onRename = { label -> viewModel.rename(selected, label) },
                        onUpdateRecord = { transform -> viewModel.updateOptions(selected, transform) },
                        onRemove = {
                            viewModel.removeNetwork(selected)
                            route = Route.HOME
                        },
                        onRescan = viewModel::rescanMembers,
                    )

                    Route.ADD -> AddNetworkScreen(
                        recent = state.recent,
                        onBack = { route = Route.HOME },
                        onAdd = { raw -> viewModel.addNetwork(raw) },
                    )

                    Route.SETTINGS -> SettingsScreen(
                        state = state,
                        onBack = { route = Route.HOME },
                        onChange = viewModel::changeSettings,
                        onWipe = viewModel::wipeIdentity,
                        onAbout = { route = Route.ABOUT },
                        onDiagnostics = { route = Route.DIAGNOSTICS },
                    )

                    Route.ABOUT -> AboutScreen(onBack = { route = Route.SETTINGS })

                    Route.DIAGNOSTICS -> DiagnosticsScreen(
                        state = state,
                        onBack = { route = Route.SETTINGS },
                        onRefreshConfig = viewModel::refreshNetworkConfig,
                    )

                    else -> HomeScreen(
                        state = state,
                        onConnect = {
                            viewModel.refreshIdentity()
                            controller.start()
                        },
                        onDisconnect = controller::stop,
                        onOpenNetwork = { nwid ->
                            selected = nwid
                            route = Route.DETAILS
                        },
                        onToggleNetwork = viewModel::setEnabled,
                        onAddNetwork = { route = Route.ADD },
                        onSettings = { route = Route.SETTINGS },
                        onReconnect = viewModel::reconnect,
                        onActivateNetwork = viewModel::activate,
                    )
                }
            }
            }
        }
    }
}
