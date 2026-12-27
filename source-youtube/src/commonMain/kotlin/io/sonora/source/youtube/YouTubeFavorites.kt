package io.sonora.source.youtube

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.FavoriteCapability
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.yt.YtVideoDetails
import io.ymusic.dynamicengine.yt.extractVideoDetails
import io.ymusic.dynamicengine.yt.rateVideo
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode

/** The signed-in account's like on a video. YouTube takes a like only with the tokens the video's page carries. */
internal class YouTubeFavorites(private val engines: DynamicEngineManager, private val logger: Logger?) : FavoriteCapability {
    private val tokens = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())

    override val favoriteTypes: Set<MediaEntityType> = setOf(MediaEntityType.Track)

    override val mayKeepNone: Boolean get() = true

    /** Null while signed out, and when the video's page could not be read, so the heart stays on the device. */
    override suspend fun isFavorite(uri: MediaUri): Boolean? {
        if (!YouTubeSource.isYouTube(uri) || uri.entityType != MediaEntityType.Track) return null
        val log = logger?.fork("youtube-like", mapOf("video" to uri.entityId))
        val details = try {
            engines.extractVideoDetails(uri.entityId, log)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "video details for the heart failed; the heart stays on this device", e)
            return null
        }
        if (details.rateTokens.isEmpty()) return null
        keep(uri.entityId, details.rateTokens)
        return details.likeStatus == YtVideoDetails.LIKE
    }

    override suspend fun setFavorite(uri: MediaUri, favorite: Boolean) {
        require(YouTubeSource.isYouTube(uri) && uri.entityType == MediaEntityType.Track) { "not a YouTube track" }
        val videoId = uri.entityId
        val log = logger?.fork("youtube-like", mapOf("video" to videoId))
        val target = if (favorite) YtVideoDetails.LIKE else YtVideoDetails.INDIFFERENT
        try {
            val known = tokens.value[videoId]
                ?: engines.extractVideoDetails(videoId, log).rateTokens.also { if (it.isNotEmpty()) keep(videoId, it) }
            val token = checkNotNull(known[target]) { "the video takes no $target" }
            engines.rateVideo(videoId, target, token, log)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.errorCode() != null) throw e
            throw TechnicalException("E20167", "liking or unliking a video failed", cause = e)
        }
    }

    private fun keep(videoId: String, rateTokens: Map<String, String>) = tokens.update { held ->
        (if (held.size >= MAX_KEPT) held.entries.drop(held.size / 2).associate { it.key to it.value } else held) + (videoId to rateTokens)
    }

    private companion object {
        const val MAX_KEPT = 200
    }
}
