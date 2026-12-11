package dev.kotik.osutouchpad.net

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

enum class LinkState { Idle, Connecting, Online, Offline }

/**
 * WebSocket-клиент к ПК-мосту.
 *
 * Протокол максимально короткий, чтобы не тратить время на JSON в горячем пути:
 *   "z1" / "z0" / "x1" / "x0"  — нажал / отпустил
 *   "p<uptimeMillis>"          — пинг, сервер возвращает тот же кадр
 *   "hi"                       — поздороваться и получить конфиг
 */
class BridgeClient {

    private val main = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    var onState: ((LinkState, String) -> Unit)? = null
    var onRtt: ((Int) -> Unit)? = null
    var onHello: ((String) -> Unit)? = null

    @Volatile
    private var socket: WebSocket? = null

    private var host: String = ""
    private var port: Int = DEFAULT_PORT
    private var want = false
    private var retry = 0
    private val pressed = HashSet<String>()

    private val pingRunnable = object : Runnable {
        override fun run() {
            if (!want) return
            socket?.send("p" + SystemClock.elapsedRealtime())
            main.postDelayed(this, PING_MS)
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            retry = 0
            post { onState?.invoke(LinkState.Online, "") }
            webSocket.send("hi")
            main.removeCallbacks(pingRunnable)
            main.postDelayed(pingRunnable, PING_MS)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            when {
                text.startsWith("p") -> {
                    val sent = text.drop(1).toLongOrNull() ?: return
                    val rtt = (SystemClock.elapsedRealtime() - sent).toInt().coerceAtLeast(0)
                    post { onRtt?.invoke(rtt) }
                }

                text.startsWith("{") -> post { onHello?.invoke(text) }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (socket === webSocket) socket = null
            post { onState?.invoke(LinkState.Offline, t.message ?: "нет связи с ПК") }
            scheduleRetry()
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (socket === webSocket) socket = null
            post { onState?.invoke(LinkState.Offline, reason.ifBlank { "соединение закрыто" }) }
            scheduleRetry()
        }
    }

    private fun post(block: () -> Unit) {
        main.post(block)
    }

    /** Подключиться к адресу вида "192.168.0.16", "192.168.0.16:8765" или "ws://…/ws". */
    fun connect(address: String) {
        var value = address.trim()
        for (prefix in listOf("ws://", "wss://", "http://", "https://")) {
            value = value.removePrefix(prefix)
        }
        value = value.trimEnd('/')
        if (value.endsWith("/ws")) value = value.removeSuffix("/ws")
        if (value.isBlank()) return

        var parsedHost = value
        var parsedPort = DEFAULT_PORT
        val colon = value.lastIndexOf(':')
        if (colon > 0 && value.indexOf(':') == colon) {
            parsedHost = value.substring(0, colon)
            parsedPort = value.substring(colon + 1).toIntOrNull() ?: DEFAULT_PORT
        }

        releaseAll()
        closeSocket()
        host = parsedHost
        port = parsedPort
        want = true
        retry = 0
        open()
    }

    private fun open() {
        if (!want || socket != null) return
        post { onState?.invoke(LinkState.Connecting, "") }
        val request = Request.Builder()
            .url("ws://$host:$port/ws")
            .build()
        socket = http.newWebSocket(request, listener)
    }

    private fun scheduleRetry() {
        if (!want) return
        val delay = (350.0 * Math.pow(1.6, retry.toDouble())).toLong().coerceAtMost(4_000L)
        retry++
        main.postDelayed({
            if (want && socket == null) {
                post { onState?.invoke(LinkState.Connecting, "") }
                open()
            }
        }, delay)
    }

    /** Нажатие/отпускание логической кнопки: "z" или "x". */
    @Synchronized
    fun key(name: String, down: Boolean) {
        val ws = socket ?: return
        if (down) pressed.add(name) else pressed.remove(name)
        ws.send(name + if (down) "1" else "0")
    }

    /** Аварийно отпустить всё (ушли в фон, свернули, потеряли связь). */
    @Synchronized
    fun releaseAll() {
        val ws = socket
        if (ws != null && pressed.isNotEmpty()) {
            for (name in pressed.toList()) {
                ws.send(name + "0")
            }
        }
        pressed.clear()
    }

    /** Вызывать при возвращении приложения на экран. */
    fun resume() {
        if (want && socket == null) {
            retry = 0
            open()
        }
    }

    /** Полное отключение. */
    fun stop() {
        want = false
        main.removeCallbacks(pingRunnable)
        releaseAll()
        closeSocket()
        post { onState?.invoke(LinkState.Idle, "") }
    }

    private fun closeSocket() {
        val ws = socket ?: return
        socket = null
        try {
            ws.close(1000, "bye")
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val DEFAULT_PORT = 8765
        private const val PING_MS = 1_500L
    }
}
