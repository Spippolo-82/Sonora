package io.sonora.source.youtube

import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.dynamicengine.yt.ytLoginStatus
import kmpcommon.log.Logger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The signed-in account's YouTube Music library: the landing's playlists, albums and artists, and the
 * Liked music songs. Empty while signed out. Kept briefly, so paging through it does not re-scrape.
 */
internal class YouTubeAccountLibrary(
    private val engines: DynamicEngineManager,
    private val links: YouTubeLinks,
    private val logger: Logger?,
) {
    private class Snapshot(val at: TimeMark, val items: List<YtFeedItem>)

    private val lock = Mutex()
    private var landing: Snapshot? = null
    private var liked: Snapshot? = null

    suspend fun landingItems(): List<YtFeedItem> = cached({ landing }, { landing = it }) {
        val log = logger?.fork("youtube-library")
        val pages = mutableListOf<YtFeedItem>()
        var continuation: String? = null
        for (i in 0 until MAX_PAGES) {
            val page = engines.extractMusicLibrary(continuation, log)
            pages += page.sections.flatMap { it.items }
            continuation = page.continuation ?: break
        }
        pages.distinctBy { it.kind + ":" + it.id }.onEach(links::remember)
    }

    /** The Liked music playlist's songs, which stand for the account's own tracks. */
    suspend fun likedSongs(): List<YtFeedItem> = cached({ liked }, { liked = it }) {
        val likedUri = YouTubeSource.uri(MediaEntityType.Playlist, LIKED_PLAYLIST)
        links.detailPages(likedUri, logger?.fork("youtube-liked"), MAX_LIKED_PAGES).items().filter { it.kind == YtFeedItem.KIND_VIDEO }
    }

    private suspend fun cached(
        read: () -> Snapshot?,
        write: (Snapshot) -> Unit,
        load: suspend () -> List<YtFeedItem>,
    ): List<YtFeedItem> = lock.withLock {
        read()?.takeIf { it.at.elapsedNow() < TTL }?.let { return@withLock it.items }
        val items = if (engines.ytLoginStatus()) load() else emptyList()
        write(Snapshot(TimeSource.Monotonic.markNow(), items))
        items
    }

    private companion object {
        const val LIKED_PLAYLIST = "VLLM"
        const val MAX_PAGES = 10
        const val MAX_LIKED_PAGES = 40
        val TTL = 60.seconds
    }
}
