package dev.koka.zerotier.ui.tv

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
import dev.koka.zerotier.ui.theme.KokaTvTheme

private object TvRoute {
    const val HOME = "home"
    const val DETAILS = "details"
    const val MEMBERS = "members"
    const val ADD = "add"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
    const val DIAGNOSTICS = "diagnostics"
}

@Composable
fun TvApp(viewModel: KokaViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val controller = rememberTunnelController()

    var route by rememberSaveable { mutableStateOf(TvRoute.HOME) }
    var selected by rememberSaveable { mutableStateOf(0L) }

    BackHandler(enabled = route != TvRoute.HOME) {
        route = when (route) {
            TvRoute.ABOUT -> TvRoute.SETTINGS
            TvRoute.MEMBERS -> TvRoute.DETAILS
            else -> TvRoute.HOME
        }
    }

    val darkTheme = when (state.settings.themeMode) {
        "light" -> false
        "system" -> isSystemInDarkTheme()
        else -> true
    }

    KokaTvTheme(darkTheme = darkTheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = Koka.background) {
            Box(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
            AnimatedContent(
                targetState = route,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "tv-nav",
            ) { current ->
                when (current) {
                    TvRoute.DETAILS -> TvDetailsScreen(
                        state = state,
                        nwid = selected,
                        onBack = { route = TvRoute.HOME },
                        onToggleEnabled = { enabled -> viewModel.setEnabled(selected, enabled) },
                        onToggleDefault = { value ->
                            viewModel.updateOptions(selected) { it.copy(allowDefault = value, allowGlobal = it.allowGlobal || value) }
                        },
                        onRemove = {
                            viewModel.removeNetwork(selected)
                            route = TvRoute.HOME
                        },
                        onMembers = { route = TvRoute.MEMBERS },
                    )

                    TvRoute.MEMBERS -> TvMembersScreen(
                        state = state,
                        nwid = selected,
                        onBack = { route = TvRoute.DETAILS },
                        onRescan = viewModel::rescanMembers,
                    )

                    TvRoute.ADD -> TvAddScreen(
                        state = state,
                        onBack = { route = TvRoute.HOME },
                        onAdd = { raw -> viewModel.addNetwork(raw) },
                        onPaired = viewModel::onExternalNetworkAdded,
                    )

                    TvRoute.SETTINGS -> TvSettingsScreen(
                        state = state,
                        onBack = { route = TvRoute.HOME },
                        onChange = viewModel::changeSettings,
                        onWipe = viewModel::wipeIdentity,
                        onAbout = { route = TvRoute.ABOUT },
                        onDiagnostics = { route = TvRoute.DIAGNOSTICS },
                    )

                    TvRoute.ABOUT -> TvAboutScreen(onBack = { route = TvRoute.SETTINGS })

                    TvRoute.DIAGNOSTICS -> dev.koka.zerotier.ui.phone.DiagnosticsScreen(
                        state = state,
                        onBack = { route = TvRoute.SETTINGS },
                        onRefreshConfig = viewModel::refreshNetworkConfig,
                    )

                    else -> TvHomeScreen(
                        state = state,
                        onConnect = {
                            viewModel.refreshIdentity()
                            controller.start()
                        },
                        onDisconnect = controller::stop,
                        onOpenNetwork = { nwid ->
                            selected = nwid
                            route = TvRoute.DETAILS
                        },
                        onAddNetwork = { route = TvRoute.ADD },
                        onSettings = { route = TvRoute.SETTINGS },
                        onReconnect = viewModel::reconnect,
                    )
                }
            }
            }
        }
    }
}
