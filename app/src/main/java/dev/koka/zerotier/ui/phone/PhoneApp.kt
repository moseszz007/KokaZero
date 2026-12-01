package dev.koka.zerotier.ui.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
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
import dev.koka.zerotier.ui.theme.KokaTheme

private object Route {
    const val HOME = "home"
    const val DETAILS = "details"
    const val ADD = "add"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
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
        route = Route.HOME
    }

    KokaTheme(darkTheme = darkTheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = Koka.Background) {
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
                    )

                    Route.ADD -> AddNetworkScreen(
                        onBack = { route = Route.HOME },
                        onAdd = { raw -> viewModel.addNetwork(raw) },
                    )

                    Route.SETTINGS -> SettingsScreen(
                        state = state,
                        onBack = { route = Route.HOME },
                        onSave = viewModel::saveSettings,
                        onWipe = viewModel::wipeIdentity,
                        onAbout = { route = Route.ABOUT },
                    )

                    Route.ABOUT -> AboutScreen(onBack = { route = Route.SETTINGS })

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
                    )
                }
            }
        }
    }
}
