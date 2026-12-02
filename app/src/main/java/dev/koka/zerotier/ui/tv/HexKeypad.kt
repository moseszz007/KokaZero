package dev.koka.zerotier.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

private val HEX_ROWS = listOf(
    listOf('1', '2', '3', '4'),
    listOf('5', '6', '7', '8'),
    listOf('9', '0', 'a', 'b'),
    listOf('c', 'd', 'e', 'f'),
)

/**
 * 4x4 hex keypad: entering a 16 character id is 16 predictable OK presses
 * instead of hunting letters on the system TV keyboard.
 */
@Composable
fun HexKeypad(
    value: String,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
    length: Int = 16,
) {
    val firstKey = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HEX_ROWS.forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { colIndex, digit ->
                    val modifier = if (rowIndex == 0 && colIndex == 0) {
                        Modifier.focusRequester(firstKey)
                    } else {
                        Modifier
                    }
                    HexKey(
                        label = digit.toString(),
                        enabled = value.length < length,
                        onSelect = { onDigit(digit) },
                        modifier = modifier,
                        width = 72.dp,
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HexKey(label = "⌫", onSelect = onBackspace, width = 118.dp)
            HexKey(
                label = "Стереть",
                enabled = value.isNotEmpty(),
                onSelect = { repeat(value.length) { onBackspace() } },
                width = 118.dp,
            )
        }
    }
}

@Composable
private fun HexKey(
    label: String,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = 72.dp,
    enabled: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "keyScale")
    val border by animateColorAsState(
        if (focused) Koka.onSurface else Koka.outline,
        label = "keyBorder",
    )
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .width(width)
            .height(64.dp)
            .scale(scale)
            .clip(shape)
            .background(if (focused) Koka.surfaceHigh else Koka.surface)
            .border(if (focused) 2.dp else 1.dp, border, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onSelect),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = if (label.length > 1) MaterialTheme.typography.labelLarge else MonoStyle.copy(fontSize = 22.sp),
            color = when {
                !enabled -> Koka.outline
                focused -> Koka.mint
                else -> Koka.onSurface
            },
        )
    }
}
