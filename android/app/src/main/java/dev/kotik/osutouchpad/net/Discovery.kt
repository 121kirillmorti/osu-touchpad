package dev.kotik.osutouchpad.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

data class FoundBridge(
    val name: String,
    val host: String,
    val port: Int,
) {
    val address: String get() = "$host:$port"
}

/**
 * Автопоиск моста в локальной сети.
 *
 * Мост слушает UDP 8766 и отвечает JSON-ом на широковещательный запрос.
 * Шлём и на 255.255.255.255, и на broadcast-адреса каждого интерфейса —
 * на части телефонов/роутеров работает только один из вариантов.
 */
object Discovery {

    private const val PORT = 8766
    private val MAGIC = "OSU_TOUCHPAD_DISCOVER_V1".toByteArray(Charsets.UTF_8)

    suspend fun scan(timeoutMs: Long = 1_800L): List<FoundBridge> = withContext(Dispatchers.IO) {
        val found = LinkedHashMap<String, FoundBridge>()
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
                parse(text, host)?.let { found[it.address] = it }
            }
        } finally {
            socket.close()
        }

        found.values.toList()
    }

    private fun parse(text: String, host: String): FoundBridge? = try {
        val json = JSONObject(text)
        if (json.optString("app") != "osu-touchpad") {
            null
        } else {
            FoundBridge(
                name = json.optString("name", "ПК"),
                host = host,
                port = json.optInt("port", 8765),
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
}
