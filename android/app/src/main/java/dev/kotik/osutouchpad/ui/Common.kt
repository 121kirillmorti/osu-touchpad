package dev.kotik.osutouchpad.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kotik.osutouchpad.net.LinkState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Медленно дышащие цветные пятна на фоне. Рисуются в drawBehind,
 * поэтому анимация не вызывает рекомпозицию.
 */
@Composable
fun BlobBackdrop(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "backdrop")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(34_000, easing = LinearEasing), RepeatMode.Restart),
        label = "t",
    )

    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(scheme.background, scheme.surfaceContainerLowest),
                ),
            )
            .drawBehind {
                val w = size.width
                val h = size.height
                val a = t * 2f * PI.toFloat()

                fun blob(cx: Float, cy: Float, radius: Float, color: Color) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(color, Color.Transparent),
                            center = Offset(cx, cy),
                            radius = radius,
                        ),
                        radius = radius,
                        center = Offset(cx, cy),
                    )
                }

                blob(
                    cx = w * (0.16f + 0.05f * cos(a)),
                    cy = h * (0.12f + 0.05f * sin(a)),
                    radius = w * 0.55f,
                    color = scheme.primary.copy(alpha = 0.18f),
                )
                blob(
                    cx = w * (0.86f + 0.04f * sin(a + 1.1f)),
                    cy = h * (0.92f + 0.04f * cos(a * 0.9f)),
                    radius = w * 0.52f,
                    color = scheme.tertiary.copy(alpha = 0.16f),
                )
                blob(
                    cx = w * (0.55f + 0.07f * cos(a * 0.6f)),
                    cy = h * (0.52f + 0.06f * sin(a * 0.7f)),
                    radius = w * 0.34f,
                    color = scheme.secondary.copy(alpha = 0.10f),
                )
            },
    )
}

@Composable
fun StatusPill(
    state: LinkState,
    rtt: Int?,
    address: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val online = state == LinkState.Online
    val pulse by rememberInfiniteTransition(label = "pill").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )

    val dotColor = when (state) {
        LinkState.Online -> scheme.primary
        LinkState.Connecting -> scheme.tertiary
        LinkState.Offline -> scheme.error
        LinkState.Idle -> scheme.outline
    }

    val label = when (state) {
        LinkState.Online -> buildString {
            append(address.ifBlank { "на связи" })
            if (rtt != null) append(" · $rtt мс")
        }

        LinkState.Connecting -> "подключение…"
        LinkState.Offline -> "нет связи · нажми"
        LinkState.Idle -> "не подключено"
    }

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = scheme.surfaceContainerHigh.copy(alpha = 0.72f),
        border = BorderStroke(
            1.dp,
            if (online) scheme.primary.copy(alpha = 0.38f) else scheme.outlineVariant.copy(alpha = 0.45f),
        ),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        alpha = if (online || state == LinkState.Connecting) pulse else 1f
                        val boost = if (online) 1f + (pulse - 0.35f) * 0.4f else 1f
                        scaleX = boost
                        scaleY = boost
                    }
                    .background(dotColor, CircleShape),
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (online) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun PadIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .size(46.dp)
            .clip(shape)
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.72f))
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.45f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = scheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.3f))
}

/** Маленький «кейкап» с буквой — для оформления экрана подключения. */
@Composable
fun KeyBadge(label: String, accent: Color, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.30f), scheme.surfaceContainerHigh),
                ),
            )
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.headlineSmall,
            color = accent,
        )
    }
}

@Composable
fun HintRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(4.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), CircleShape),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SpacerH(height: androidx.compose.ui.unit.Dp) {
    Spacer(Modifier.height(height))
}
