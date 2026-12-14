package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectException.Reason
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** A paired device and the key both devices agreed when pairing. */
internal data class PairedDevice(val id: String, val name: String, val key: ByteArray)

/** The constants of Connect's wire protocol and of the settings it keeps. */
@OptIn(ExperimentalEncodingApi::class)
internal object ConnectWire {
    const val APP = "sonora"
    const val PROTOCOL = 1
    const val ENABLED = "connect.enabled"
    const val NAME = "connect.name"
    const val ID = "connect.id"
    const val PEERS = "connect.peers"
    const val BEACON_PORT = 45819

    /** The TCP port links are taken on, fixed so a firewall rule can let them in; any free one when it is taken. */
    const val LINK_PORT = 45819
    const val BEACON_INTERVAL_MS = 4_000L
    const val IDLE_BEACON_INTERVAL_MS = 60_000L
    const val BEACON_MAX = 1024
    const val PEER_ONLINE_MS = 13_000L
    const val PEER_TICK_MS = 3_000L
    const val CONNECT_TIMEOUT_MS = 4_000
    const val READ_TIMEOUT_MS = 20_000
    const val PAIRING_TIMEOUT_MS = 120_000
    const val MAX_CLOCK_SKEW_MS = 300_000L
    const val FRAME_MAX = 4 * 1024 * 1024
    const val NAME_MAX = 40
    const val ID_BYTES = 12
    const val KEY_BYTES = 32
    const val IV_BYTES = 12
    const val TAG_BITS = 128
    const val SAS_LENGTH = 6
    const val KDF_LABEL = "sonora-connect-v1"
    const val SAS_LABEL = "sonora-connect-sas"
    val ID_PATTERN = Regex("[0-9a-f]{24}")
    const val INTERNET = "connect.internet"
    const val RELAY = "connect.relay"
    const val RELAY_ONLINE_MS = 10 * 60_000L
    const val RELAY_TIMEOUT_MS = 20_000L
    const val RELAY_CHUNK = 3_000
    const val LINK_WAIT_MS = 10 * 60_000L
    const val LINK_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LINK_LENGTH = 8
    const val RELAY_MAX_PARTS = 24
    const val RELAY_DONE_MAX = 500
    const val HERE_EVERY_MS = 60_000L
    const val QR_PREFIX = "sonora-pair:"
    const val QR_LABEL = "sonora-connect-qr"
    const val QR_TOKEN_BYTES = 16
    const val QR_PORT_WAIT_MS = 5_000L
    const val QR_MAX_ADDRESSES = 4

    val EMOJI = listOf(
        "🐶", "🐱", "🦁", "🐎", "🦄", "🐷", "🐘", "🐰", "🐼", "🐓", "🐧", "🐢", "🐟", "🐙", "🦋", "🌷",
        "🌳", "🌵", "🍄", "🌏", "🌙", "☁️", "🔥", "🍌", "🍎", "🍓", "🌽", "🍕", "🎂", "❤️", "😀", "🤖",
        "🎩", "👓", "🔧", "🎅", "👍", "☂️", "⌛", "⏰", "🎁", "💡", "📕", "✏️", "📎", "✂️", "🔒", "🔑",
        "🔨", "☎️", "🏁", "🚂", "🚲", "✈️", "🚀", "🏆", "⚽", "🎸", "🎺", "🔔", "⚓", "🎧", "📁", "📌",
    )

    fun b64(bytes: ByteArray): String = Base64.encode(bytes)

    fun unb64(text: String?): ByteArray = try {
        Base64.decode(text ?: "")
    } catch (e: IllegalArgumentException) {
        throw ConnectException(Reason.Failed, "bad base64", e)
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
