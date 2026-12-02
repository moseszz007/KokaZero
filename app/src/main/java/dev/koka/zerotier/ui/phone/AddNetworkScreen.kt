package dev.koka.zerotier.ui.phone

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import dev.koka.zerotier.core.formatNwid
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import dev.koka.zerotier.R
import dev.koka.zerotier.core.parseNwid
import dev.koka.zerotier.ui.AddNetworkResult
import dev.koka.zerotier.ui.components.KokaTopBar
import dev.koka.zerotier.ui.components.MeshMark
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

@Composable
fun AddNetworkScreen(
    recent: List<Long>,
    onBack: () -> Unit,
    onAdd: (String) -> AddNetworkResult,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var isError by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current

    val formatError = stringResource(R.string.network_add_error_format)
    val existsError = stringResource(R.string.network_add_error_exists)

    Box(
        Modifier
            .fillMaxSize()
            .background(Koka.background),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            KokaTopBar(
                title = stringResource(R.string.network_add_title),
                onBack = onBack,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MeshMark(size = 58.dp)
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stringResource(R.string.network_add_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Koka.muted,
                    textAlign = TextAlign.Center,
                )
                if (recent.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = stringResource(R.string.add_recent),
                        style = MaterialTheme.typography.labelMedium,
                        color = Koka.muted,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recent.take(3).forEach { id ->
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        input = formatNwid(id)
                                        message = null
                                        isError = false
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = Koka.surface,
                                border = BorderStroke(1.dp, Koka.outline),
                            ) {
                                Text(
                                    text = formatNwid(id).takeLast(8),
                                    style = MonoStyle,
                                    color = Koka.mint,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it.take(32)
                        message = null
                        isError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MonoStyle.copy(fontSize = 18.sp),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.network_add_placeholder),
                            style = MonoStyle.copy(fontSize = 18.sp),
                            color = Koka.muted,
                        )
                    },
                    supportingText = {
                        Text(
                            text = stringResource(R.string.network_add_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Koka.muted,
                        )
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                    ),
                    isError = isError,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Koka.mint,
                        unfocusedBorderColor = Koka.outline,
                        errorBorderColor = Koka.danger,
                        cursorColor = Koka.mint,
                        focusedTextColor = Koka.onSurface,
                        unfocusedTextColor = Koka.onSurface,
                    ),
                )

                if (message != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isError) Koka.danger else Koka.mint,
                    )
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text?.trim().orEmpty()
                            if (clip.isNotEmpty()) {
                                input = clip.take(32)
                                message = null
                                isError = false
                            }
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Koka.outline),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Koka.onSurface),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_copy),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_paste))
                    }

                    Button(
                        onClick = {
                            if (parseNwid(input) == null) {
                                message = formatError
                                isError = true
                                return@Button
                            }
                            when (onAdd(input)) {
                                AddNetworkResult.ADDED -> {
                                    focus.clearFocus()
                                    onBack()
                                }

                                AddNetworkResult.DUPLICATE -> {
                                    message = existsError
                                    isError = true
                                }

                                AddNetworkResult.INVALID -> {
                                    message = formatError
                                    isError = true
                                }
                            }
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Koka.mint,
                            contentColor = Color(0xFF00261A),
                        ),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_add_network))
                    }
                }
            }
        }
    }
}

