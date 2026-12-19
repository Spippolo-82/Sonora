package io.sonora.feature.connect.cast

import io.sonora.core.spi.cast.CastDevice
import io.sonora.core.spi.cast.CastKind
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

/** mDNS one-shot query for `_googlecast._tcp`; devices answer the query's own port directly. */
internal object CastMdns {
    private const val SERVICE = "_googlecast._tcp.local"

    fun scan(timeoutMs: Int): List<CastDevice> {
        val found = mutableMapOf<String, CastDevice>()
        DatagramSocket().use { socket ->
            socket.soTimeout = 400
            val query = query()
            val group = InetAddress.getByName("224.0.0.251")
            repeat(2) { socket.send(DatagramPacket(query, query.size, group, 5353)) }
            val deadline = System.currentTimeMillis() + timeoutMs
            val buffer = ByteArray(9000)
            while (System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (e: SocketTimeoutException) {
                    continue
                }
                parse(packet.data.copyOf(packet.length), packet.address.hostAddress)?.let { found[it.id] = it }
            }
        }
        return found.values.toList()
    }

    private fun query(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        SERVICE.split('.').forEach { label ->
            out.write(label.length)
            out.write(label.toByteArray())
        }
        out.write(byteArrayOf(0, 0, 12, 0, 1))
        return out.toByteArray()
    }

    /** The device a response describes, or null when it describes no cast device. */
    private fun parse(data: ByteArray, source: String): CastDevice? {
        if (data.size < 12) return null
        fun u16(at: Int) = ((data[at].toInt() and 0xff) shl 8) or (data[at + 1].toInt() and 0xff)
        val questions = u16(4)
        val records = u16(6) + u16(8) + u16(10)
        var at = 12
        repeat(questions) {
            if (at >= data.size) return null
            at = readName(data, at).second + 4
        }
        var txt: Map<String, String>? = null
        var port = 8009
        var instance: String? = null
        repeat(records) {
            if (at + 10 > data.size) return@repeat
            val (owner, next) = readName(data, at)
            if (next + 10 > data.size) return null
            val type = u16(next)
            val length = u16(next + 8)
            val rdata = next + 10
            if (rdata + length > data.size) return@repeat
            when (type) {
                16 -> if (owner.endsWith(SERVICE, ignoreCase = true)) {
                    instance = owner
                    txt = readTxt(data, rdata, length)
                }
                33 -> if (length >= 6 && owner.endsWith(SERVICE, ignoreCase = true)) port = u16(rdata + 4)
            }
            at = rdata + length
        }
        val values = txt ?: return null
        val id = values["id"] ?: instance ?: return null
        val name = values["fn"] ?: instance?.substringBefore("._googlecast") ?: return null
        return CastDevice("cast:$id", name, CastKind.Chromecast, source, port)
    }

    private fun readTxt(data: ByteArray, from: Int, length: Int): Map<String, String> {
        val map = mutableMapOf<String, String>()
        var at = from
        while (at < from + length) {
            val n = data[at].toInt() and 0xff
            val entry = String(data, at + 1, minOf(n, from + length - at - 1))
            val eq = entry.indexOf('=')
            if (eq > 0) map[entry.substring(0, eq)] = entry.substring(eq + 1)
            at += n + 1
        }
        return map
    }

    /** A (possibly compressed) name and the offset just past it. */
    private fun readName(data: ByteArray, from: Int): Pair<String, Int> {
        val labels = mutableListOf<String>()
        var at = from
        var end = -1
        var jumps = 0
        while (at < data.size) {
            val n = data[at].toInt() and 0xff
            when {
                n == 0 -> {
                    at++
                    break
                }
                n and 0xc0 == 0xc0 -> {
                    if (end < 0) end = at + 2
                    if (++jumps > 20 || at + 1 >= data.size) break
                    at = ((n and 0x3f) shl 8) or (data[at + 1].toInt() and 0xff)
                }
                else -> {
                    labels += String(data, at + 1, minOf(n, data.size - at - 1))
                    at += n + 1
                }
            }
        }
        return labels.joinToString(".") to (if (end >= 0) end else at)
    }
}
