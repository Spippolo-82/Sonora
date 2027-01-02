package io.ymusic.ui.server

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.playback.SourceTracks
import io.sonora.core.playback.canonicalTrack
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.TrackAddressCapability
import io.sonora.core.spi.capability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.ymusic.player.PlayableItem
import io.ymusic.ui.playhistory.PlayAgainSession
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * A source's song by its ref ([SourceTracks.refOf], the download queue's too), so a saved queue outlives the stream
 * address, which carries the server's address and the signed-in credentials.
 */
class ServerRefs(
    directory: MusicServers,
    private val sources: SourceRegistry,
    private val tracks: SourceTracks,
    scope: CoroutineScope,
    private val log: Logger?,
) {
    /** The added servers, each on the address it is reached at now. */
    val servers: StateFlow<List<MusicServer>> = directory.accountsFlow()
        .map { accounts -> accounts.map { directory.create(it) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The added server [accountId] names, null once it is removed. */
    fun server(accountId: String): MusicServer? = servers.value.firstOrNull { it.account.id == accountId }

    /** The ref of [item] when it streams from one of the sources, else null. */
    fun refOf(item: PlayableItem): String? =
        (item as? PlayableItem.LocalMedia)?.let { tracks.trackAt(it.uri) }?.let(SourceTracks::refOf)

    /** [url] on the address its source is reached at now, when it was saved on another one the source answers on. */
    fun urlNow(url: String?): String? = url?.let { saved ->
        sources.activeSources.value.firstNotNullOfOrNull { it.capability<TrackAddressCapability>()?.addressNow(saved) } ?: saved
    }

    /** [item] streamed, and its cover fetched, from the address its source is reached at now. */
    fun onAddressNow(item: PlayableItem): PlayableItem {
        if (item !is PlayableItem.LocalMedia) return item
        val uri = urlNow(item.uri) ?: item.uri
        val art = urlNow(item.thumbnailUrl)
        return if (uri == item.uri && art == item.thumbnailUrl) item else item.copy(uri = uri, thumbnailUrl = art)
    }

    fun artNow(session: PlayAgainSession): PlayAgainSession =
        session.copy(thumbnailUrl = urlNow(session.thumbnailUrl), stripThumbs = session.stripThumbs.map(::urlNow))

    /**
     * [items] with each one [refs] names streamed again from its source as it is set up now; an item whose source
     * was removed or does not answer stays as saved; when none of [items] is left to play, that throws.
     */
    suspend fun refreshed(items: List<PlayableItem>, refs: List<String?>): List<PlayableItem> {
        val named = HashMap<Int, CanonicalTrack>()
        items.forEachIndexed { index, item ->
            val uri = refs.getOrNull(index)?.let(SourceTracks::uriOfRef)
            if (uri == null || item !is PlayableItem.LocalMedia) return@forEachIndexed
            named[index] = item.canonicalTrack(uri, episode = false).copy(artworkUrl = urlNow(item.thumbnailUrl))
        }
        if (named.isEmpty()) return items
        val positions = named.keys.sorted()
        val fresh = try {
            tracks.items(positions.map(named::getValue), tracks.copies())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "saved songs could not be streamed again", e)
            if (named.size == items.size) throw e
            return items
        }
        val out = items.toMutableList()
        positions.zip(fresh).forEach { (index, item) -> if (item != null) out[index] = item }
        return out
    }
}
