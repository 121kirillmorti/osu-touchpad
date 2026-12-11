package dev.kotik.osutouchpad.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.kotik.osutouchpad.data.HoldMode
import dev.kotik.osutouchpad.net.LinkState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun PadScreen(
    state: LinkState,
    rtt: Int?,
    address: String,
    hits: Int,
    swapped: Boolean,
    hapticsEnabled: Boolean,
    showCounter: Boolean,
    holdMode: HoldMode,
    resetToken: Int,
    onReconnect: () -> Unit,
    onSwap: () -> Unit,
    onSettings: () -> Unit,
    onDown: (String) -> Unit,
    onUp: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val online = state == LinkState.Online

    Box(Modifier.fillMaxSize()) {
        BlobBackdrop()

        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    state = state,
                    rtt = rtt,
                    address = address,
                    onClick = onReconnect,
                )

                Spacer(Modifier.weight(1f))

                if (showCounter && hits > 0) {
                    Surface(
                        shape = CircleShape,
                        color = scheme.surfaceContainerHigh.copy(alpha = 0.62f),
                    ) {
                        Text(
                            text = "$hits",
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }

                PadIconButton(
                    icon = Icons.Rounded.SwapHoriz,
                    description = "Поменять кнопки местами",
                    onClick = onSwap,
                )
                Spacer(Modifier.width(8.dp))
                PadIconButton(
                    icon = Icons.Rounded.Tune,
                    description = "Настройки",
                    onClick = onSettings,
                )
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 12.dp),
            ) {
                val gap = 14.dp
                val keyWidth = (maxWidth - gap) / 2
                val travel = keyWidth + gap

                // 0 — Z слева, 1 — Z справа
                val progress by animateFloatAsState(
                    targetValue = if (swapped) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.66f, stiffness = 220f),
                    label = "swap",
                )

                // на середине пути кнопки немного взлетают: Z вверх, X вниз
                val lift = 20.dp * sin(progress * PI).toFloat()

                PadKey(
                    label = "Z",
                    accent = scheme.primary,
                    accent2 = scheme.tertiary,
                    enabled = online,
                    hapticsEnabled = hapticsEnabled,
                    holdMode = holdMode,
                    resetToken = resetToken,
                    haptics = haptics,
                    onDown = { onDown("z") },
                    onUp = { onUp("z") },
                    modifier = Modifier
                        .zIndex(if (swapped) 0f else 1f)
                        .offset { IntOffset((travel * progress).roundToPx(), (-lift).roundToPx()) }
                        .width(keyWidth)
                        .fillMaxHeight(),
                )

                PadKey(
                    label = "X",
                    accent = scheme.tertiary,
                    accent2 = scheme.primary,
                    enabled = online,
                    hapticsEnabled = hapticsEnabled,
                    holdMode = holdMode,
                    resetToken = resetToken,
                    haptics = haptics,
                    onDown = { onDown("x") },
                    onUp = { onUp("x") },
                    modifier = Modifier
                        .zIndex(if (swapped) 1f else 0f)
                        .offset { IntOffset((travel * (1f - progress)).roundToPx(), lift.roundToPx()) }
                        .width(keyWidth)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun PadKey(
    label: String,
    accent: Color,
    accent2: Color,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    holdMode: HoldMode,
    resetToken: Int,
    haptics: Haptics,
    onDown: () -> Unit,
    onUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(36.dp)

    var activeCount by remember { mutableIntStateOf(0) }
    var latched by remember { mutableStateOf(false) }
    val active = remember { mutableSetOf<Long>() }
    val ignored = remember { mutableSetOf<Long>() }
    val downY = remember { mutableMapOf<Long, Float>() }

    val isDown = activeCount > 0 || latched

    val scale by animateFloatAsState(
        targetValue = if (isDown) 0.955f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 700f),
        label = "scale",
    )
    val glow by animateFloatAsState(
        targetValue = if (isDown) 1f else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "glow",
    )
    val glyphScale by animateFloatAsState(
        targetValue = if (isDown) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.4f, stiffness = 600f),
        label = "glyph",
    )

    val holdPulse by rememberInfiniteTransition(label = "hold").animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "holdPulse",
    )

    val currentDown by rememberUpdatedState(onDown)
    val currentUp by rememberUpdatedState(onUp)
    val holdModeState = rememberUpdatedState(holdMode)
    val hapticsState = rememberUpdatedState(hapticsEnabled)
    val density = LocalDensity.current
    val swipeThreshold = with(density) { 64.dp.toPx() }

    /** Зафиксировать клавишу: она остаётся зажатой, пока по ней не тапнут снова. */
    fun latchNow() {
        if (!enabled || latched || active.isEmpty()) return
        latched = true
        ignored.addAll(active)
        active.clear()
        downY.clear()
        activeCount = 0
        if (hapticsState.value) {
            haptics.tap()
            haptics.tap()
        }
    }

    fun unlatch() {
        if (!latched) return
        latched = false
        ignored.clear()
        currentUp()
    }

    // ушли в фон / потеряли связь / открыли настройки — снимаем фиксацию
    LaunchedEffect(enabled) {
        if (!enabled) {
            latched = false
            active.clear()
            ignored.clear()
            downY.clear()
            activeCount = 0
        }
    }

    LaunchedEffect(resetToken) {
        latched = false
    }

    // удержание долгим нажатием
    LaunchedEffect(activeCount, holdMode, latched) {
        if (!latched && activeCount > 0 && holdMode == HoldMode.LongPress) {
            delay(420)
            if (!latched && activeCount > 0) latchNow()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.shape = shape
                clip = true
                shadowElevation = (8f + 26f * glow).dp.toPx()
                ambientShadowColor = accent
                spotShadowColor = accent
                alpha = if (enabled) 1f else 0.42f
            }
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.20f),
                        scheme.surfaceContainerHigh,
                        scheme.surfaceContainerLow,
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        accent.copy(
                            alpha = 0.32f + 0.38f * glow + (if (latched) 0.30f * holdPulse else 0f),
                        ),
                        accent2.copy(alpha = if (latched) 0.25f * holdPulse else 0f),
                    ),
                ),
                shape = shape,
            )
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            for (change in event.changes) {
                                val id = change.id.value
                                val inside = change.position.x >= 0f &&
                                    change.position.y >= 0f &&
                                    change.position.x <= size.width.toFloat() &&
                                    change.position.y <= size.height.toFloat()

                                // клавиша зафиксирована: любой тап по ней отпускает
                                if (latched) {
                                    if (change.pressed && inside && id !in ignored) {
                                        ignored.add(id)
                                        latched = false
                                        currentUp()
                                        if (hapticsState.value) haptics.tap()
                                    }
                                    if (!change.pressed) ignored.remove(id)
                                    change.consume()
                                    continue
                                }

                                val mine = id in active
                                if (!mine && change.pressed && inside) {
                                    active.add(id)
                                    downY[id] = change.position.y
                                    activeCount = active.size
                                    if (hapticsState.value) haptics.tap()
                                    currentDown()
                                } else if (mine) {
                                    if (!change.pressed || !inside) {
                                        active.remove(id)
                                        downY.remove(id)
                                        activeCount = active.size
                                        currentUp()
                                    } else if (holdModeState.value == HoldMode.Swipe) {
                                        val start = downY[id] ?: change.position.y
                                        if (change.position.y - start > swipeThreshold) {
                                            latchNow()
                                        }
                                    }
                                }

                                if (change.pressed) change.consume()
                            }
                        }
                    }
                } finally {
                    if (active.isNotEmpty()) {
                        active.clear()
                        activeCount = 0
                        currentUp()
                    }
                    if (latched) {
                        latched = false
                        currentUp()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val glyphSize = with(LocalDensity.current) {
            (this@BoxWithConstraints.maxHeight * 0.40f).toSp()
        }

        // мягкий верхний блик
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.055f), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.5f,
                        ),
                    )
                },
        )

        // радиальная вспышка при нажатии
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    if (glow <= 0.01f) return@drawBehind
                    val radius = maxOf(size.width, size.height) * 0.9f
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.55f * glow), Color.Transparent),
                            center = Offset(size.width / 2f, size.height * 0.3f),
                            radius = radius,
                        ),
                    )
                },
        )

        // нижнее свечение вторым цветом
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val radius = maxOf(size.width, size.height) * 0.75f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent2.copy(alpha = 0.18f + 0.12f * glow),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.5f, size.height * 1.02f),
                            radius = radius,
                        ),
                        radius = radius,
                        center = Offset(size.width * 0.5f, size.height * 1.02f),
                    )
                },
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                fontSize = glyphSize,
                fontWeight = FontWeight.Black,
                letterSpacing = (-5).sp,
                color = if (isDown) Color.White else accent.copy(alpha = 0.95f),
                modifier = Modifier.graphicsLayer {
                    scaleX = glyphScale
                    scaleY = glyphScale
                },
            )
            Text(
                text = when {
                    latched -> "удержание"
                    enabled -> "клавиша"
                    else -> "нет связи"
                },
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    latched -> accent.copy(alpha = 0.95f)
                    isDown -> Color.White.copy(alpha = 0.85f)
                    else -> accent.copy(alpha = 0.55f)
                },
                letterSpacing = 4.sp,
            )
        }
    }
}
