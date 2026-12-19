package io.sonora.feature.connect

import io.sonora.feature.connect.ConnectWire.BEACON_LABEL
import io.sonora.feature.connect.ConnectWire.BEACON_MAX_TAGS
import io.sonora.feature.connect.ConnectWire.BEACON_TAG_BYTES
import io.sonora.feature.connect.ConnectWire.MAX_CLOCK_SKEW_MS
import io.sonora.feature.connect.ConnectWire.b64
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import projectcommon.json.longOrNull
import projectcommon.json.stringOrNull
import java.net.InetAddress
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * What a beacon carries for the devices paired with its sender: the time, the sender's own addresses and one short
 * HMAC per pairing key over all it announces. A paired device believes the address a beacon came from only when its
 * own tag is there, the time is near and the address is one of those the sender named.
 */
internal object BeaconProof {
    /** [round] turns through [peers] when they are more than one beacon takes. */
    fun JsonObjectBuilder.prove(peers: Collection<PairedDevice>, id: String, port: Int, every: Long, addresses: List<String>, nowMs: Long, round: Int) {
        if (peers.isEmpty()) return
        val named = addresses.joinToString(",")
        val turn = peers.sortedBy { it.id }.let { all ->
            if (all.size <= BEACON_MAX_TAGS) all else List(BEACON_MAX_TAGS) { all[(round * BEACON_MAX_TAGS + it) % all.size] }
        }
        put("ts", nowMs)
        put("addrs", named)
        putJsonArray("tags") { turn.forEach { add(JsonPrimitive(tag(it.key, id, port, every, nowMs, named))) } }
    }

    /** The beacon's time when it is proven for [peer] and came from [from], else null. */
    fun proven(beacon: JsonObject, peer: PairedDevice, port: Int, from: InetAddress, nowMs: Long): Long? {
        val ts = beacon.longOrNull("ts")?.takeIf { abs(nowMs - it) <= MAX_CLOCK_SKEW_MS } ?: return null
        val named = beacon.stringOrNull("addrs") ?: return null
        if (from.hostAddress !in named.split(',')) return null
        val every = beacon.longOrNull("every") ?: return null
        val mine = tag(peer.key, peer.id, port, every, ts, named)
        val tags = (beacon["tags"] as? JsonArray).orEmpty().take(BEACON_MAX_TAGS)
        return ts.takeIf { tags.any { (it as? JsonPrimitive)?.content == mine } }
    }

    private fun tag(key: ByteArray, senderId: String, port: Int, every: Long, ts: Long, addresses: String): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }
        return b64(mac.doFinal("$BEACON_LABEL|$senderId|$port|$every|$ts|$addresses".toByteArray()).copyOf(BEACON_TAG_BYTES))
    }
}
