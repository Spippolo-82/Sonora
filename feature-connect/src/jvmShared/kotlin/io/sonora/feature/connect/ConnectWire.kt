package io.sonora.feature.connect

import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectException.Reason
import io.sonora.core.spi.ConnectFeature
import io.sonora.core.spi.DeviceKind
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * A paired device and the key both devices agreed when pairing. [signsBeacons] once it has proven a beacon with that
 * key: from then on an unproven beacon in its name is not believed.
 */
internal data class PairedDevice(
    val id: String,
    val name: String,
    val key: ByteArray,
    val signsBeacons: Boolean = false,
    val kind: DeviceKind = DeviceKind.Unknown,
)

internal fun DeviceKind.wire(): String = name.lowercase()

internal fun deviceKind(wire: String?): DeviceKind = DeviceKind.entries.firstOrNull { it.wire() == wire } ?: DeviceKind.Unknown

/** The constants of Connect's wire protocol and of the settings it keeps. */
@OptIn(ExperimentalEncodingApi::class)
internal object ConnectWire {
    const val APP = "sonora"
    /** 2: pairing commits to its key before the other side shows its own, and beacons carry a proof for paired devices. */
    const val PROTOCOL = 2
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
    const val MAX_OUTDATED_ASKS = 32
    const val FRAME_MAX = 4 * 1024 * 1024
    const val NAME_MAX = 40
    const val ID_BYTES = 12
    const val KEY_BYTES = 32
    const val IV_BYTES = 12
    const val TAG_BITS = 128
    const val SAS_LENGTH = 6
    const val KDF_LABEL = "sonora-connect-v2"
    const val COMMIT_LABEL = "sonora-connect-commit"
    const val COMMIT_NONCE_BYTES = 32
    const val BEACON_LABEL = "sonora-connect-beacon"
    const val BEACON_TAG_BYTES = 8
    const val BEACON_MAX_TAGS = 16
    const val BEACON_MAX_ADDRESSES = 8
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

    /** A little past the life a screen gives an invite, so its next one is there before this one ends. */
    const val QR_VALID_MS = ConnectFeature.QR_INVITE_LIFE_MS + 15_000L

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
