package io.sonora.core.spi.cast

import kotlinx.coroutines.flow.Flow

enum class CastKind { Chromecast, Dlna, Sonos }

/**
 * A renderer on the local network: [host] and [port] reach it, [id] stays the same across scans. [rooms] counts the
 * rooms of a multi-room group that play as one.
 */
data class CastDevice(val id: String, val name: String, val kind: CastKind, val host: String, val port: Int = 0, val rooms: Int = 1)

/** A room of a multi-room system: [joined] while it plays with the session's group, [volume] 0..1 when it does. */
data class CastRoom(val id: String, val name: String, val joined: Boolean, val volume: Float?)

data class CastMedia(
    val url: String,
    val mimeType: String,
    val title: String,
    val artist: String,
    val album: String,
    val artUrl: String?,
    val durationMs: Long?,
)

/** [Failed]: the device stopped the item because it could not fetch or decode it. */
enum class CastState { Idle, Buffering, Playing, Paused, Ended, Failed }

/** [volume] is 0..1 and [mediaUrl] the address of what plays; each is null when the device does not report it. */
data class CastStatus(
    val state: CastState,
    val positionMs: Long,
    val durationMs: Long,
    val volume: Float?,
    val mediaUrl: String? = null,
)

/** A connection to one device. Its calls do network I/O and throw on failure. */
interface CastSession {
    val device: CastDevice

    suspend fun load(media: CastMedia, startMs: Long, play: Boolean)

    /** Plays YouTube video [videoId] in the device's own YouTube app; false when the device has none. */
    suspend fun loadYoutube(videoId: String, startMs: Long, play: Boolean, durationMs: Long?): Boolean = false

    /** Lines [media] up to follow the loaded item without a gap, null for nothing; false when the device can't. */
    suspend fun preload(media: CastMedia?): Boolean = false

    suspend fun play()

    suspend fun pause()

    suspend fun seek(positionMs: Long)

    suspend fun setVolume(level: Float)

    suspend fun status(): CastStatus

    /** The rooms that can play with this session's device, its own included; empty when it is no multi-room system. */
    suspend fun rooms(): List<CastRoom> = emptyList()

    /** Adds room [id] to what this session plays, or takes it out; the last room stays. */
    suspend fun setRoomJoined(id: String, joined: Boolean) {}

    suspend fun setRoomVolume(id: String, level: Float) {}

    /** Stops playback on the device and disconnects. */
    suspend fun close()

    /** Disconnects and leaves the device playing what it plays. */
    suspend fun leave() = close()
}

/** The platform's network side of casting: discovery, the device protocols and serving local files. */
interface CastPlatform {
    /** Devices found on the local network; scanning runs while this is collected. */
    fun discover(): Flow<List<CastDevice>>

    suspend fun connect(device: CastDevice): CastSession

    /** A URL [device] can fetch that serves the local [uri], or null when this platform cannot open it. */
    suspend fun publish(uri: String, mimeType: String, device: CastDevice): String?
}

/** Chromecast discovery and sessions, which a [CastPlatform] is handed by its shell. */
interface ChromecastProtocol {
    /** Blocks for [timeoutMs] while devices answer: call it off the main thread. Throws an I/O error when it cannot scan. */
    fun scan(timeoutMs: Int): List<CastDevice>

    suspend fun connect(device: CastDevice): CastSession
}
