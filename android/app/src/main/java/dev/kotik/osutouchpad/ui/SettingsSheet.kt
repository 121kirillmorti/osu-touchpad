package dev.kotik.osutouchpad.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.kotik.osutouchpad.data.HoldMode
import dev.kotik.osutouchpad.net.LinkState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    onDismiss: () -> Unit,
    address: String,
    onAddressChange: (String) -> Unit,
    onReconnect: () -> Unit,
    state: LinkState,
    rtt: Int?,
    swapped: Boolean,
    onSwappedChange: (Boolean) -> Unit,
    haptics: Boolean,
    onHapticsChange: (Boolean) -> Unit,
    counter: Boolean,
    onCounterChange: (Boolean) -> Unit,
    amoled: Boolean,
    onAmoledChange: (Boolean) -> Unit,
    holdMode: HoldMode,
    onHoldModeChange: (HoldMode) -> Unit,
    rttAvg: Int,
    rttJitter: Int,
    onDisconnect: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surfaceContainerLow,
        contentColor = scheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Настройки", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = when (state) {
                            LinkState.Online -> buildString {
                                append("на связи")
                                rtt?.let { append(" · $it мс") }
                                if (rttAvg > 0) append(" · средний $rttAvg мс")
                                if (rttJitter > 0) append(" · джиттер $rttJitter мс")
                            }

                            LinkState.Connecting -> "подключение…"
                            LinkState.Offline -> "нет связи с ПК"
                            LinkState.Idle -> "не подключено"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state == LinkState.Online) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                }
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = address,
                onValueChange = onAddressChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("Адрес ПК") },
                placeholder = { Text("192.168.0.16:8765") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        focus.clearFocus()
                        onReconnect()
                    },
                ),
            )

            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        focus.clearFocus()
                        onReconnect()
                    },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Переподключиться")
                }
                Spacer(Modifier.width(10.dp))
                TextButton(onClick = onDisconnect) {
                    Text("Отключиться", color = scheme.error)
                }
            }

            Spacer(Modifier.height(8.dp))
            ToggleRow(
                title = "Поменять кнопки местами",
                subtitle = "Z справа, X слева — с перелётом",
                checked = swapped,
                onCheckedChange = onSwappedChange,
            )
            ToggleRow(
                title = "Вибрация",
                subtitle = "Короткий отклик на нажатие",
                checked = haptics,
                onCheckedChange = onHapticsChange,
            )
            ToggleRow(
                title = "Счётчик нажатий",
                subtitle = "Показывать в верхней панели",
                checked = counter,
                onCheckedChange = onCounterChange,
            )
            ToggleRow(
                title = "AMOLED-чёрный",
                subtitle = "Чистый чёрный фон вместо тёмно-серого",
                checked = amoled,
                onCheckedChange = onAmoledChange,
            )

            Spacer(Modifier.height(16.dp))
            Text("Удержание клавиши", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(2.dp))
            Text(
                text = holdMode.hint,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                HoldMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = holdMode == mode,
                        onClick = { onHoldModeChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = HoldMode.entries.size,
                        ),
                        label = { Text(mode.label, maxLines = 1) },
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("Подсказки", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "• Держи телефон как геймпад — двумя большими пальцами.\n" +
                    "• Если ПК не отвечает, разреши Python в брандмауэре Windows.\n" +
                    "• Задержка меньше по USB: adb reverse tcp:8765 tcp:8765,\n" +
                    "   адрес в приложении — 127.0.0.1:8765.\n" +
                    "• На Wayland мост сам переключается на uinput (pip install evdev).",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(14.dp))
            Text(
                text = "osu! touchpad · протокол z1/z0/x1/x0 · Material You",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(start = 2.dp),
            )
            Spacer(Modifier.size(4.dp))
        }
    }
}
