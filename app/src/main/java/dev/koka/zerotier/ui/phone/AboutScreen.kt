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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.koka.zerotier.BuildConfig
import dev.koka.zerotier.R
import dev.koka.zerotier.ui.components.KokaTopBar
import dev.koka.zerotier.ui.components.MeshMark
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val uri = LocalUriHandler.current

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
            KokaTopBar(title = stringResource(R.string.about_title), onBack = onBack)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(20.dp))
                MeshMark(size = 72.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Koka.onSurface,
                )
                Text(
                    text = BuildConfig.VERSION_NAME,
                    style = MonoStyle,
                    color = Koka.muted,
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.about_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Koka.muted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(24.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = Koka.surface,
                    border = BorderStroke(1.dp, Koka.outline),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_shield),
                                contentDescription = null,
                                tint = Koka.mint,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.about_license),
                                style = MaterialTheme.typography.titleMedium,
                                color = Koka.onSurface,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.about_disclaimer),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Koka.muted,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { uri.openUri("https://www.zerotier.com/") },
                    shape = RoundedCornerShape(20.dp),
                    color = Koka.surface,
                    border = BorderStroke(1.dp, Koka.outline),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_globe),
                            contentDescription = null,
                            tint = Koka.periwinkle,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "zerotier.com",
                            style = MaterialTheme.typography.titleMedium,
                            color = Koka.onSurface,
                        )
                    }
                }

                Spacer(Modifier.height(32.dp))
            }
        }
    }
}
