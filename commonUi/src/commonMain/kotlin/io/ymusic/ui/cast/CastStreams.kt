package io.ymusic.ui.cast

import io.ymusic.player.PlayableItem
import io.ymusic.ui.mediaHttp
import kmpcommon.log.Logger
import kmphttp.RequestBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.use
import projectcommon.net.HostCredentials

/** The streams of a queue item a cast device is offered, in the order they are tried. */
internal class CastStreams(private val platform: CastPlatform, private val log: Logger?) {
    /**
     * Stream [index] of [item] for [device], or null past the last. A server stream is offered as is, then transcoded
     * to MP3 (for a codec the device lacks), then relayed through this device (for an address the device can't reach).
     * An address that carries its server's credentials is only ever relayed, and so is such a cover: the device is
     * not one the app can trust with them.
     */
    suspend fun media(item: PlayableItem, device: CastDevice, index: Int): CastMedia? {
        val local = item as? PlayableItem.LocalMedia ?: return null
        val remote = local.uri.startsWith("http://") || local.uri.startsWith("https://")
        val mp3 = if (remote) transcoded(local.uri) else null
        val offers = when {
            !remote -> listOf(Offer(local.uri, relayed = true))
            carriesCredentials(local.uri) -> listOfNotNull(Offer(local.uri, relayed = true), mp3?.let { Offer(it, relayed = true, mp3 = true) })
            else -> listOfNotNull(Offer(local.uri, relayed = false), mp3?.let { Offer(it, relayed = false, mp3 = true) }, Offer(local.uri, relayed = true))
        }
        val offer = offers.getOrNull(index) ?: return null
        val mime = when {
            offer.mp3 -> "audio/mpeg"
            remote -> probeMime(offer.url)
            else -> mimeOf(offer.url)
        }
        val url = if (offer.relayed) relayed(offer.url, mime, device, required = !remote) ?: return null else offer.url
        val art = local.thumbnailUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        return CastMedia(
            url = url,
            mimeType = mime,
            title = local.displayTitle,
            artist = local.artist.orEmpty(),
            album = local.album.orEmpty(),
            artUrl = art?.let { if (carriesCredentials(it)) relayed(it, "image/jpeg", device, required = false) else it },
            durationMs = local.durationMs,
        )
    }

    /** [uri] served by this device for [device]; null when a server's address can't be relayed, unless [required]. */
    private suspend fun relayed(uri: String, mime: String, device: CastDevice, required: Boolean): String? = try {
        platform.publish(uri, mime, device)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (required) throw e
        log?.log(Logger.Level.INFO, "relaying a server address to the cast device failed", e)
        null
    }

    private class Offer(val url: String, val relayed: Boolean, val mp3: Boolean = false)

    /** In its user part, in a token the servers sign addresses with, or in the header the app adds for its host. */
    private fun carriesCredentials(url: String): Boolean =
        userPart.containsMatchIn(url) ||
            tokenParam.containsMatchIn(url) ||
            (subsonicUser.containsMatchIn(url) && subsonicSecret.containsMatchIn(url)) ||
            HostCredentials.authorizationFor(url) != null

    /** A Subsonic stream asking the server for MP3, or null when [url] is no untranscoded Subsonic stream. */
    private fun transcoded(url: String): String? {
        if (!url.contains("/rest/stream") || url.contains("format=")) return null
        return url + (if ('?' in url) "&" else "?") + "format=mp3&maxBitRate=320"
    }

    /** A server stream's type as it answers, falling back to its address's extension. */
    private suspend fun probeMime(url: String): String {
        val request = RequestBuilder().url(url).header("Range", "bytes=0-0").get().build()
        val type = try {
            withContext(Dispatchers.IO) { mediaHttp.execute(request).use { it.headers["Content-Type"] } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.INFO, "probing a stream's type failed; guessing from its address", e)
            null
        }
        return type?.substringBefore(';')?.trim()?.takeIf { it.startsWith("audio/") || it.startsWith("video/") } ?: mimeOf(url)
    }

    private companion object {
        val userPart = Regex("""^https?://[^/?#]*@""", RegexOption.IGNORE_CASE)
        val tokenParam = Regex("""[?&](token|access_token|api_key|apikey|x-plex-token|x-emby-token)=""", RegexOption.IGNORE_CASE)
        val subsonicUser = Regex("""[?&]u=""")
        val subsonicSecret = Regex("""[?&][tp]=""")
    }
}

internal fun mimeOf(uri: String): String = when (uri.substringBefore('?').substringAfterLast('.').lowercase()) {
    "flac" -> "audio/flac"
    "m4a", "aac", "alac" -> "audio/mp4"
    "ogg", "oga", "opus" -> "audio/ogg"
    "wav" -> "audio/wav"
    "webm" -> "audio/webm"
    "mp4", "m4v" -> "video/mp4"
    "mkv" -> "video/x-matroska"
    else -> "audio/mpeg"
}
