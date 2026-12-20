package io.ymusic.ui.cast

import io.sonora.core.spi.cast.ChromecastProtocol
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Casting over plain JVM sockets, shared by Android and desktop: Chromecast through the shell's [chromecast], DLNA by
 * SSDP + UPnP AVTransport, Sonos groups by the same with Sonos' group services, and local files and relayed streams served by [MediaServer]. [onScanning] lets Android
 * hold a multicast lock while devices are searched for; [onCasting] gets the device while a session is open and null
 * at its close, so the shell stays awake: the device fetches the music from here.
 */
class JvmCastPlatform(
    opener: (uri: String) -> LocalMediaSource?,
    log: Logger?,
    private val chromecast: ChromecastProtocol,
    private val onScanning: (Boolean) -> Unit = {},
    private val onCasting: (CastDevice?) -> Unit = {},
) : CastPlatform {
    private val log = log?.fork("cast")
    private val server = MediaServer(opener, this.log)
    private val dlna = DlnaDiscovery(this.log)
    private val renderers = mutableMapOf<String, DlnaRenderer>()
    private val sonos = mutableMapOf<String, SonosGroup>()

    override fun discover(): Flow<List<CastDevice>> = channelFlow {
        onScanning(true)
        try {
            var seen = emptyMap<String, Pair<CastDevice, Int>>()
            var round = 0
            while (true) {
                round++
                val casts = async { scanQuietly("mDNS") { chromecast.scan(SCAN_MS) } }
                val upnp = async { scanQuietly("SSDP") { dlna.scan(SCAN_MS) } }
                val (players, others) = upnp.await().partition { it.device.kind == CastKind.Sonos }
                others.forEach { r -> synchronized(renderers) { renderers[r.device.id] = r } }
                val found = casts.await() + others.map { it.device } + sonosGroups(players).map { it.device }
                // A device stays listed through one missed scan; multicast answers get lost.
                seen = (seen.filterValues { it.second >= round - 1 } + found.associate { it.id to (it to round) })
                send(seen.values.map { it.first }.sortedBy { it.name.lowercase() })
                delay(if (round < 3) 1_000 else 10_000)
            }
        } finally {
            onScanning(false)
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun connect(device: CastDevice): CastSession {
        val session = when (device.kind) {
            CastKind.Chromecast -> chromecast.connect(device)
            CastKind.Dlna -> DlnaSession(
                synchronized(renderers) { renderers[device.id] } ?: error("unknown renderer ${device.id}"),
                log,
            )
            CastKind.Sonos -> SonosSession(
                synchronized(sonos) { sonos[device.id] } ?: error("unknown Sonos group ${device.id}"),
                log,
            )
        }
        onCasting(device)
        return object : CastSession by session {
            override suspend fun close() = try {
                session.close()
            } finally {
                onCasting(null)
            }

            override suspend fun leave() = try {
                session.leave()
            } finally {
                onCasting(null)
            }
        }
    }

    override suspend fun publish(uri: String, mimeType: String, device: CastDevice): String? =
        withContext(Dispatchers.IO) { server.publish(uri, mimeType, device.host) }

    /** The household's groups, asked of the first of [players] that answers. */
    private suspend fun sonosGroups(players: List<DlnaRenderer>): List<SonosGroup> {
        for (player in players) {
            try {
                val groups = sonosGroups("http://${player.device.host}:${player.device.port}", log)
                synchronized(sonos) {
                    sonos.clear()
                    groups.forEach { sonos[it.device.id] = it }
                }
                return groups
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.INFO, "reading the Sonos groups from a player failed", e)
            }
        }
        return emptyList()
    }

    private fun <T> scanQuietly(what: String, scan: () -> List<T>): List<T> = try {
        scan()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.INFO, "a $what scan failed", e)
        emptyList()
    }

    private companion object {
        const val SCAN_MS = 2_500
    }
}
