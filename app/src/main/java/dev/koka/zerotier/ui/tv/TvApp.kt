package dev.koka.zerotier.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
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
    const val ADD = "add"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

@Composable
fun TvApp(viewModel: KokaViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val controller = rememberTunnelController()

    var route by rememberSaveable { mutableStateOf(TvRoute.HOME) }
    var selected by rememberSaveable { mutableStateOf(0L) }

    BackHandler(enabled = route != TvRoute.HOME) {
        route = TvRoute.HOME
    }

    KokaTvTheme(darkTheme = state.settings.themeMode != "light") {
        Surface(modifier = Modifier.fillMaxSize(), color = Koka.Background) {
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
                    )

                    TvRoute.ADD -> TvAddScreen(
                        onBack = { route = TvRoute.HOME },
                        onAdd = { raw -> viewModel.addNetwork(raw) },
                    )

                    TvRoute.SETTINGS -> TvSettingsScreen(
                        state = state,
                        onBack = { route = TvRoute.HOME },
                        onSave = viewModel::saveSettings,
                        onWipe = viewModel::wipeIdentity,
                        onAbout = { route = TvRoute.ABOUT },
                    )

                    TvRoute.ABOUT -> TvAboutScreen(onBack = { route = TvRoute.SETTINGS })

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
                    )
                }
            }
        }
    }
}
