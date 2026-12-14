package io.sonora.source.youtube

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.ShareLinkOffer
import io.sonora.core.spi.ShareLinkOptions
import io.sonora.core.spi.ShareableCapability
import io.sonora.core.spi.YouTubeSource

/** YouTube's public pages: a video's, a playlist's, a channel's, or an album's on YouTube Music. */
internal object YouTubeShareLinks : ShareableCapability {
    override fun shareOffer(uri: MediaUri): ShareLinkOffer? = if (link(uri) != null) ShareLinkOffer.Page else null

    override suspend fun shareLink(uri: MediaUri, options: ShareLinkOptions): String =
        requireNotNull(link(uri)) { "no YouTube page for this item" }

    private fun link(uri: MediaUri): String? {
        if (!YouTubeSource.isYouTube(uri)) return null
        val id = uri.entityId
        return when (uri.entityType) {
            MediaEntityType.Track -> "https://www.youtube.com/watch?v=$id"
            MediaEntityType.Album -> "https://music.youtube.com/browse/$id"
            MediaEntityType.Artist -> id.takeIf { it.startsWith("UC") }?.let { "https://music.youtube.com/channel/$it" }
            MediaEntityType.Playlist -> if (id.startsWith("MPRE") || id.startsWith("FE")) {
                "https://music.youtube.com/browse/$id"
            } else {
                "https://music.youtube.com/playlist?list=${id.removePrefix("VL")}"
            }
        }
    }
}
