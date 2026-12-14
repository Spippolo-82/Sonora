package io.sonora.source.youtube

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.extractChannelDetail
import io.ymusic.dynamicengine.yt.extractMusicBrowse
import io.ymusic.dynamicengine.yt.extractPlaylistDetail
import kmpcommon.log.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The engine's own detail links for the entities this source has listed. A [MediaUri] carries the bare
 * YouTube id; the link the engine composed for it (and may have packed private state into) is replayed
 * verbatim when known, and composed from the id in the engine's app-link scheme otherwise.
 */
internal class YouTubeLinks(private val engines: DynamicEngineManager) {
    private val known = MutableStateFlow<Map<String, String>>(emptyMap())

    fun remember(item: YtFeedItem) {
        val type = item.entityType() ?: return
        val url = item.url ?: return
        if (type == MediaEntityType.Track || item.id.isEmpty()) return
        val key = YouTubeSource.uri(type, item.id).toString()
        known.update { map -> (if (map.size >= MAX_LINKS) map.entries.drop(map.size / 2).associate { it.key to it.value } else map) + (key to url) }
    }

    fun linkFor(uri: MediaUri): String? {
        if (!YouTubeSource.isYouTube(uri) || uri.entityType == MediaEntityType.Track) return null
        known.value[uri.toString()]?.let { return it }
        val id = uri.entityId
        return when {
            uri.entityType != MediaEntityType.Playlist -> MUSIC_BROWSE + id
            id.startsWith("VL") || id.startsWith("MP") -> MUSIC_BROWSE + id
            else -> "/playlist?list=$id"
        }
    }

    /** Every page of [uri]'s detail surface, up to [maxPages]; empty for an address this source cannot open. */
    suspend fun detailPages(uri: MediaUri, logger: Logger?, maxPages: Int = MAX_PAGES): List<YtFeedPage> {
        val url = linkFor(uri) ?: return emptyList()
        val pages = mutableListOf<YtFeedPage>()
        var continuation: String? = null
        repeat(maxPages) {
            val page = when {
                url.startsWith("/ytmusic/") -> engines.extractMusicBrowse(url, continuation, logger)
                url.startsWith("/channel/") -> engines.extractChannelDetail(url, continuation, logger)
                else -> engines.extractPlaylistDetail(url, continuation, logger)
            }
            pages += page
            continuation = page.continuation ?: return pages
        }
        return pages
    }

    private companion object {
        const val MUSIC_BROWSE = "/ytmusic/browse?id="
        const val MAX_LINKS = 2_000
        const val MAX_PAGES = 20
    }
}

internal fun List<YtFeedPage>.items(): List<YtFeedItem> = flatMap { page -> page.sections.flatMap { it.items } }.distinctBy { it.kind + ":" + it.id }
