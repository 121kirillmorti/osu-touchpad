package dev.kotik.osutouchpad.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException

data class FoundBridge(
    val name: String,
    val host: String,
    val port: Int,
) {
    val address: String get() = "$host:$port"
}

/**
 * Автопоиск моста в локальной сети. Два способа, друг за другом:
 *
 * 1. UDP-broadcast на 8766 — быстро (мост отвечает JSON-ом).
 * 2. Если UDP не прошёл (фаервол, изоляция клиентов на роутере, старый мост
 *    без автопоиска) — TCP-скан своей /24 по портам 8765…8769. Мост опознаётся
 *    по полю "app" в /api/info, поэтому чужой сервер на 8765 не спутать с нашим.
 */
object Discovery {

    private const val PORT = 8766
    private val MAGIC = "OSU_TOUCHPAD_DISCOVER_V1".toByteArray(Charsets.UTF_8)
    private val PROBE_PORTS = intArrayOf(8765, 8766, 8767, 8768, 8769)

    suspend fun scan(timeoutMs: Long = 1_800L): List<FoundBridge> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, FoundBridge>()
        scanUdp(found, timeoutMs)
        if (found.isEmpty()) scanTcp(found)
        found.values.toList()
    }

    // ---------------------------------------------------------------- UDP

    private fun scanUdp(found: MutableMap<String, FoundBridge>, timeoutMs: Long) {
        val socket = DatagramSocket()
        socket.broadcast = true
        socket.soTimeout = 120
        try {
            for (target in broadcastTargets()) {
                try {
                    socket.send(DatagramPacket(MAGIC, MAGIC.size, target, PORT))
                } catch (_: Throwable) {
                    // один интерфейс может запрещать broadcast — идём дальше
                }
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(1024)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: Throwable) {
                    break
                }
                val host = packet.address?.hostAddress ?: continue
                val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                parse(text, host, PORT)?.let { found[it.address] = it }
            }
        } finally {
            socket.close()
        }
    }

    // ---------------------------------------------------------------- TCP

    private suspend fun scanTcp(found: MutableMap<String, FoundBridge>) = coroutineScope {
        val hosts = localPrefixes().flatMap { prefix -> (1..254).map { "$prefix.$it" } }.distinct()
        val gate = Semaphore(64)
        for (host in hosts) {
            for (port in PROBE_PORTS) {
                launch(Dispatchers.IO) {
                    gate.withPermit {
                        probeTcp(host, port)?.let { bridge ->
                            synchronized(found) { found[bridge.address] = bridge }
                        }
                    }
                }
            }
        }
    }

    private fun probeTcp(host: String, port: Int): FoundBridge? = try {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 170)
            socket.soTimeout = 400
            val request = "GET /api/info HTTP/1.0\r\nHost: $host:$port\r\n" +
                "Connection: close\r\n\r\n"
            socket.getOutputStream().apply {
                write(request.toByteArray(Charsets.UTF_8))
                flush()
            }
            val response = readLimited(socket.getInputStream(), 2048)
            val body = response.substringAfter("\r\n\r\n", "")
            parse(body, host, port)
        }
    } catch (_: Throwable) {
        null
    }

    private fun readLimited(input: InputStream, limit: Int): String {
        val buffer = ByteArray(512)
        val out = StringBuilder()
        var total = 0
        while (total < limit) {
            val read = input.read(buffer)
            if (read <= 0) break
            out.append(String(buffer, 0, read, Charsets.UTF_8))
            total += read
        }
        return out.toString()
    }

    // ---------------------------------------------------------------- общее

    private fun parse(text: String, host: String, port: Int): FoundBridge? = try {
        val json = JSONObject(text)
        val ours = json.optString("app") == "osu-touchpad" || json.has("version") && json.has("keys")
        if (!ours) {
            null
        } else {
            FoundBridge(
                name = json.optString("name", "ПК"),
                host = host,
                port = json.optInt("port", port),
            )
        }
    } catch (_: Throwable) {
        null
    }

    private fun broadcastTargets(): Set<InetAddress> {
        val targets = LinkedHashSet<InetAddress>()
        runCatching { targets.add(InetAddress.getByName("255.255.255.255")) }
        runCatching {
            for (nif in NetworkInterface.getNetworkInterfaces()) {
                if (!nif.isUp || nif.isLoopback) continue
                for (address in nif.interfaceAddresses) {
                    address.broadcast?.let { targets.add(it) }
                }
            }
        }
        return targets
    }

    /** Первые три октета всех локальных IPv4 — сканируем свою /24. */
    private fun localPrefixes(): List<String> {
        val prefixes = LinkedHashSet<String>()
        runCatching {
            for (nif in NetworkInterface.getNetworkInterfaces()) {
                if (!nif.isUp || nif.isLoopback) continue
                for (address in nif.interfaceAddresses) {
                    val ip = address.address
                    if (ip is java.net.Inet4Address && !ip.isLoopbackAddress && !ip.isLinkLocalAddress) {
                        val parts = ip.hostAddress?.split(".") ?: continue
                        if (parts.size == 4) prefixes.add("${parts[0]}.${parts[1]}.${parts[2]}")
                    }
                }
            }
        }
        return prefixes.toList()
    }
}
