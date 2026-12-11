package dev.kotik.osutouchpad

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.kotik.osutouchpad.data.Prefs
import dev.kotik.osutouchpad.net.BridgeClient
import dev.kotik.osutouchpad.net.LinkState
import dev.kotik.osutouchpad.ui.ConnectScreen
import dev.kotik.osutouchpad.ui.OsuPadTheme
import dev.kotik.osutouchpad.ui.PadScreen
import dev.kotik.osutouchpad.ui.SettingsSheet
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        hideSystemBars()
        setContent { OsuPadApp() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}

private enum class Screen { Connect, Pad }

@Composable
private fun OsuPadApp() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val client = remember { BridgeClient() }

    var screen by remember {
        mutableStateOf(if (prefs.address.isBlank()) Screen.Connect else Screen.Pad)
    }
    var link by remember { mutableStateOf(LinkState.Idle) }
    var rtt by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf("") }
    var hits by remember { mutableIntStateOf(0) }

    var address by remember { mutableStateOf(prefs.address) }
    var swapped by remember { mutableStateOf(prefs.swapped) }
    var hapticsOn by remember { mutableStateOf(prefs.haptics) }
    var counter by remember { mutableStateOf(prefs.counter) }
    var amoled by remember { mutableStateOf(prefs.amoled) }
    var holdMode by remember { mutableStateOf(prefs.holdMode) }
    var settingsOpen by remember { mutableStateOf(false) }

    // сбрасывает «залипшие» клавиши на кнопках, когда мост уже всё отпустил
    var resetToken by remember { mutableIntStateOf(0) }

    val rttSamples = remember { ArrayDeque<Int>() }
    var rttAvg by remember { mutableIntStateOf(0) }
    var rttJitter by remember { mutableIntStateOf(0) }

    DisposableEffect(client) {
        client.onState = { state, detail ->
            link = state
            if (state == LinkState.Online) error = ""
            if (state == LinkState.Offline) error = detail
        }
        client.onRtt = { value ->
            rtt = value
            rttSamples.addLast(value)
            while (rttSamples.size > 24) rttSamples.removeFirst()
            rttAvg = rttSamples.average().roundToInt()
            rttJitter = rttSamples
                .zipWithNext { a, b -> abs(a - b) }
                .average()
                .takeIf { !it.isNaN() }
                ?.roundToInt() ?: 0
        }
        onDispose { client.stop() }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                // уходя в фон — обязательно отпускаем всё, чтобы не залипла нота
                Lifecycle.Event.ON_STOP -> client.releaseAll()
                Lifecycle.Event.ON_START -> client.resume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (prefs.address.isNotBlank()) client.connect(prefs.address)
    }

    LaunchedEffect(link) {
        if (link == LinkState.Offline) resetToken++
    }

    fun connectTo(value: String) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            error = "Сначала введи адрес ПК"
            return
        }
        address = trimmed
        prefs.address = trimmed
        error = ""
        client.connect(trimmed)
        screen = Screen.Pad
    }

    OsuPadTheme(amoled = amoled) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            AnimatedContent(
                targetState = screen,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInHorizontally(tween(320)) { it / 10 }) togetherWith
                        fadeOut(tween(160))
                },
                label = "screens",
            ) { current ->
                when (current) {
                    Screen.Connect -> ConnectScreen(
                        initialAddress = address,
                        state = link,
                        error = error,
                        onConnect = { connectTo(it) },
                    )

                    Screen.Pad -> PadScreen(
                        state = link,
                        rtt = rtt,
                        address = address,
                        hits = hits,
                        swapped = swapped,
                        hapticsEnabled = hapticsOn,
                        showCounter = counter,
                        holdMode = holdMode,
                        resetToken = resetToken,
                        onReconnect = { client.connect(address) },
                        onSwap = {
                            client.releaseAll()
                            resetToken++
                            swapped = !swapped
                            prefs.swapped = swapped
                        },
                        onSettings = {
                            client.releaseAll()
                            resetToken++
                            settingsOpen = true
                        },
                        onDown = { key ->
                            client.key(key, true)
                            hits++
                        },
                        onUp = { key -> client.key(key, false) },
                    )
                }
            }

            if (settingsOpen) {
                SettingsSheet(
                    onDismiss = { settingsOpen = false },
                    address = address,
                    onAddressChange = { address = it },
                    onReconnect = {
                        settingsOpen = false
                        connectTo(address)
                    },
                    state = link,
                    rtt = rtt,
                    swapped = swapped,
                    onSwappedChange = {
                        swapped = it
                        prefs.swapped = it
                    },
                    haptics = hapticsOn,
                    onHapticsChange = {
                        hapticsOn = it
                        prefs.haptics = it
                    },
                    counter = counter,
                    onCounterChange = {
                        counter = it
                        prefs.counter = it
                    },
                    amoled = amoled,
                    onAmoledChange = {
                        amoled = it
                        prefs.amoled = it
                    },
                    holdMode = holdMode,
                    onHoldModeChange = {
                        holdMode = it
                        prefs.holdMode = it
                        client.releaseAll()
                        resetToken++
                    },
                    rttAvg = rttAvg,
                    rttJitter = rttJitter,
                    onDisconnect = {
                        settingsOpen = false
                        client.stop()
                        screen = Screen.Connect
                    },
                )
            }
        }
    }
}
