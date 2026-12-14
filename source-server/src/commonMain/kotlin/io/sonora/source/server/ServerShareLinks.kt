package io.sonora.source.server

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.ShareLinkOffer
import io.sonora.core.spi.ShareLinkOptions
import io.sonora.core.spi.ShareableCapability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerProtocol
import io.sonora.core.spi.server.ServerSource
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import projectcommon.json.objectOrNull
import projectcommon.json.stringOrNull
import kotlin.time.Clock

/**
 * The links of one server's items. Navidrome and Subsonic servers make public links on request (Navidrome's
 * only while its sharing is switched on); Jellyfin, Emby and Plex link to the item in their web client, which
 * needs a login there. Other kinds have nothing to link to.
 */
internal class ServerShareCapability(private val server: MusicServer) : ShareableCapability {
    override fun shareOffer(uri: MediaUri): ShareLinkOffer? {
        if (!ownsUri(uri)) return null
        return when (server) {
            is NavidromeClient, is NavidromeServer -> ShareLinkOffer.ServerMade(downloadable = server.protocol != ServerProtocol.OpenSubsonic)
            is SubsonicServer -> ShareLinkOffer.ServerMade(downloadable = false)
            is JellyfinServer, is PlexServer -> ShareLinkOffer.Page
            else -> null
        }
    }

    override suspend fun shareLink(uri: MediaUri, options: ShareLinkOptions): String {
        require(ownsUri(uri)) { "not an item of this server" }
        return publicLink(linkOf(server, uri.entityType, uri.entityId, options), server.account)
    }

    private fun ownsUri(uri: MediaUri): Boolean =
        uri.sourceType == ServerSource.SOURCE_TYPE && uri.instanceId == ServerSource.instanceId(server.account)

    private suspend fun linkOf(server: MusicServer, type: MediaEntityType, id: String, options: ShareLinkOptions): String =
        when (server) {
            is NavidromeClient -> linkOf(server.settled(), type, id, options)
            is NavidromeServer -> server.createShare(id, options)
            is SubsonicServer -> server.call("createShare", subsonicShareQuery(id, options)).createdShare().url
            is JellyfinServer -> jellyfinPage(server.account.linkBase, id)
            is PlexServer -> plexPage(server.account.linkBase, server.machineId(), type, id)
            else -> error("${server.account.kind.key} has no links to share")
        }
}

/**
 * [link] on the account's [ServerAccount.linkBase] where the server made it on an address the app knows it by;
 * a link the server put on an address of its own (Navidrome's ShareURL) is left as it is.
 */
internal fun publicLink(link: String, account: ServerAccount): String {
    val base = account.addresses.firstOrNull { link.startsWith("$it/") } ?: return link
    return account.linkBase + link.substring(base.length)
}

internal class CreatedShare(val id: String, val url: String)

/** Subsonic's `createShare` query: a missing description lets the server name the share; no expiry keeps its default. */
@OptIn(kotlin.time.ExperimentalTime::class)
internal fun subsonicShareQuery(id: String, options: ShareLinkOptions): Map<String, String?> = mapOf(
    "id" to id,
    "description" to options.description.trim().ifEmpty { null },
    "expires" to options.expiry.days?.let { Clock.System.now().toEpochMilliseconds() + it * DAY_MS }?.toString(),
)

internal fun Map<String, String?>.filterNotNullValues(): Map<String, String> =
    mapNotNull { (key, value) -> value?.let { key to it } }.toMap()

/** The share a `createShare` response holds. */
internal fun JsonObject.createdShare(): CreatedShare {
    val share = (objectOrNull("shares")?.get("share") as? JsonArray)?.firstOrNull() as? JsonObject
        ?: error("createShare: no share in the response")
    val url = share.stringOrNull("url")?.takeIf { it.isNotEmpty() } ?: error("createShare: the share has no url")
    return CreatedShare(share.stringOrNull("id") ?: error("createShare: the share has no id"), url)
}

internal fun jellyfinPage(baseUrl: String, id: String): String =
    "${baseUrl.trimEnd('/')}/web/index.html#!/details?id=${encodeComponent(id)}"

internal fun plexPage(baseUrl: String, machineId: String, type: MediaEntityType, id: String): String {
    val (route, key) = if (type == MediaEntityType.Playlist) "playlist" to "/playlists/$id" else "details" to "/library/metadata/$id"
    return "${baseUrl.trimEnd('/')}/web/index.html#!/server/${encodeComponent(machineId)}/$route?key=${encodeComponent(key)}"
}

private const val DAY_MS = 86_400_000L

/** Percent-encodes everything but RFC 3986's unreserved characters, as UTF-8. */
private fun encodeComponent(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val c = byte.toInt().toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") {
            append(c)
        } else {
            val b = byte.toInt() and 0xFF
            append('%').append(HEX[b shr 4]).append(HEX[b and 0xF])
        }
    }
}

private const val HEX = "0123456789ABCDEF"
