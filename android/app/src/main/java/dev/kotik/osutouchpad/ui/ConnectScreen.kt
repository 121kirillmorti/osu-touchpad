package dev.kotik.osutouchpad.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kotik.osutouchpad.net.Discovery
import dev.kotik.osutouchpad.net.FoundBridge
import dev.kotik.osutouchpad.net.LinkState

@Composable
fun ConnectScreen(
    initialAddress: String,
    state: LinkState,
    error: String,
    onConnect: (String) -> Unit,
) {
    var address by rememberSaveable(initialAddress) { mutableStateOf(initialAddress) }
    val connecting = state == LinkState.Connecting

    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableStateOf(false) }
    var bridges by remember { mutableStateOf<List<FoundBridge>>(emptyList()) }
    var scanRequest by remember { mutableIntStateOf(0) }

    LaunchedEffect(scanRequest) {
        scanning = true
        val found = runCatching { Discovery.scan() }.getOrDefault(emptyList())
        bridges = found
        scanning = false
        scanned = true
        // единственный найденный ПК — сразу подключаемся, без лишних тапов
        if (found.size == 1) {
            val only = found.first()
            if (address.isBlank()) address = only.address
            if (initialAddress.isBlank()) onConnect(only.address)
        }
    }

    Box(Modifier.fillMaxSize()) {
        BlobBackdrop()

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 26.dp, vertical = 18.dp),
        ) {
            if (maxWidth >= 760.dp) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(38.dp),
                ) {
                    Box(Modifier.weight(1f)) {
                        BrandingBlock()
                    }
                    FormCard(
                        address = address,
                        onAddressChange = { address = it },
                        connecting = connecting,
                        error = error,
                        onConnect = onConnect,
                        bridges = bridges,
                        scanning = scanning,
                        scanned = scanned,
                        onScan = { scanRequest++ },
                        modifier = Modifier.widthIn(min = 350.dp, max = 440.dp),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BrandingBlock()
                    Spacer(Modifier.height(22.dp))
                    FormCard(
                        address = address,
                        onAddressChange = { address = it },
                        connecting = connecting,
                        error = error,
                        onConnect = onConnect,
                        bridges = bridges,
                        scanning = scanning,
                        scanned = scanned,
                        onScan = { scanRequest++ },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun BrandingBlock() {
    val scheme = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            KeyBadge("Z", scheme.primary)
            KeyBadge("X", scheme.tertiary)
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Icon(
                imageVector = Icons.Rounded.Computer,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }

        Text(
            text = "osu! touchpad",
            style = MaterialTheme.typography.displaySmall,
            color = scheme.onSurface,
        )

        Text(
            text = "Телефон вместо двух клавиш. Касание — сразу нажатие.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(4.dp))

        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            HintRow("Z и X — дефолтные клавиши osu!lazer")
            HintRow("Своп кнопок и фиксация клавиши свайпом")
            HintRow("Палитра Material You из твоих обоев")
        }
    }
}

@Composable
private fun FormCard(
    address: String,
    onAddressChange: (String) -> Unit,
    connecting: Boolean,
    error: String,
    onConnect: (String) -> Unit,
    bridges: List<FoundBridge>,
    scanning: Boolean,
    scanned: Boolean,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(30.dp),
        color = scheme.surfaceContainer.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.4f)),
        tonalElevation = 3.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Адрес ПК",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (scanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "ищу…",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = address,
                onValueChange = onAddressChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text("192.168.0.16:8765") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        focus.clearFocus()
                        onConnect(address)
                    },
                ),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "ПК и телефон — в одной Wi-Fi сети. Порт по умолчанию 8765.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            if (error.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onScan,
                    shape = RoundedCornerShape(16.dp),
                    enabled = !scanning,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Найти ПК")
                }
                if (scanned && bridges.isEmpty() && !scanning) {
                    Text(
                        text = "не найден",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            if (bridges.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.heightIn(max = 132.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    bridges.forEach { bridge ->
                        FoundBridgeRow(
                            bridge = bridge,
                            onClick = {
                                focus.clearFocus()
                                onAddressChange(bridge.address)
                                onConnect(bridge.address)
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    focus.clearFocus()
                    onConnect(address)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp),
                enabled = !connecting,
            ) {
                if (connecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = scheme.onPrimary,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Подключаюсь…", style = MaterialTheme.typography.titleMedium)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Подключиться", style = MaterialTheme.typography.titleMedium)
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "USB без Wi-Fi: adb reverse tcp:8765 tcp:8765,\n" +
                    "затем адрес 127.0.0.1:8765",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FoundBridgeRow(bridge: FoundBridge, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = scheme.surfaceContainerHigh.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Computer,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = bridge.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = bridge.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Text(
                text = "→",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.primary,
            )
        }
    }
}
