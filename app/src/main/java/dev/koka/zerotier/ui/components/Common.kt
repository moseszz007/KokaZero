package dev.koka.zerotier.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.koka.zerotier.R
import dev.koka.zerotier.ui.theme.Koka
import dev.koka.zerotier.ui.theme.MonoStyle

/** The KokaZero mark: three mesh nodes joined by links. */
@Composable
fun MeshMark(
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 28.dp,
    nodeColor: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = Koka.mint,
) {
    val leftColor = Koka.mint
    val rightColor = Koka.periwinkle

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val top = Offset(w * 0.5f, h * 0.18f)
        val left = Offset(w * 0.16f, h * 0.80f)
        val right = Offset(w * 0.84f, h * 0.80f)
        val r = w * 0.13f

        drawLine(linkColor, top, left, strokeWidth = w * 0.08f)
        drawLine(linkColor, top, right, strokeWidth = w * 0.08f)
        drawLine(linkColor.copy(alpha = 0.7f), left, right, strokeWidth = w * 0.08f)

        drawCircle(nodeColor, radius = r, center = top)
        drawCircle(leftColor, radius = r * 0.9f, center = left)
        drawCircle(rightColor, radius = r * 0.9f, center = right)
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Koka.muted,
        )
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(Koka.outline),
        )
        if (action != null) {
            Spacer(Modifier.width(12.dp))
            action()
        }
    }
}

@Composable
fun KokaTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.action_back),
                    tint = Koka.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
        } else {
            MeshMark(size = 30.dp)
            Spacer(Modifier.width(12.dp))
        }

        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = Koka.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Koka.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Composable
fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Koka.muted,
            modifier = Modifier.width(120.dp),
        )
        Text(
            text = value,
            style = if (mono) MonoStyle else MaterialTheme.typography.bodyLarge,
            color = Koka.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Card with a soft gradient border, used for the hero panels. */
@Composable
fun GlowPanel(
    modifier: Modifier = Modifier,
    brush: Brush = Brush.linearGradient(
        listOf(Koka.mint.copy(alpha = 0.55f), Koka.periwinkle.copy(alpha = 0.45f)),
    ),
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = Koka.surface,
        border = BorderStroke(1.dp, brush),
    ) {
        Column(
            Modifier.background(
                Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f), Color.Transparent),
                ),
            ),
        ) {
            content()
        }
    }
}

@Composable
fun PowerOrb(
    connected: Boolean,
    connecting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val accent by animateColorAsState(
        targetValue = when {
            connected -> Koka.mint
            connecting -> Koka.warning
            else -> Koka.muted
        },
        label = "orbColor",
    )

    val infinite = rememberInfiniteTransition(label = "orb")
    val pulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (connected) 1.06f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orbPulse",
    )

    Box(
        modifier = modifier.size(196.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(196.dp)
                .scale(pulse)
                .background(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .size(140.dp)
                .clip(CircleShape)
                .background(
                    if (connected) {
                        Brush.linearGradient(listOf(Koka.mint, Color(0xFF63D6FF), Koka.periwinkle))
                    } else {
                        Brush.linearGradient(listOf(Koka.surfaceHigh, Koka.surface))
                    },
                )
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_power),
                contentDescription = stringResource(R.string.action_connect),
                tint = when {
                    connected -> MaterialTheme.colorScheme.onPrimary
                    enabled -> accent
                    else -> Koka.outline
                },
                modifier = Modifier.size(56.dp),
            )
        }
    }
}

@Composable
fun ValueChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = Koka.muted)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Koka.onSurface,
        )
    }
}
