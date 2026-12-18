package io.ymusic.ui.server

import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerSong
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
 * A server song as `<server id>/<song id>` (the download queue's ref), so a saved queue outlives the stream address,
 * which carries the server's address and the signed-in credentials.
 */
class ServerRefs(directory: MusicServers, scope: CoroutineScope, private val log: Logger?) {
    /** The added servers, each on the address it is reached at now. */
    val servers: StateFlow<List<MusicServer>> = directory.accountsFlow()
        .map { accounts -> accounts.map { directory.create(it) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The added server [accountId] names, null once it is removed. */
    fun server(accountId: String): MusicServer? = servers.value.firstOrNull { it.account.id == accountId }

    /** The ref of [item] when it streams from one of the added servers, else null. */
    fun refOf(item: PlayableItem): String? {
        val uri = (item as? PlayableItem.LocalMedia)?.uri ?: return null
        return servers.value.firstNotNullOfOrNull { server -> server.songIdOf(uri)?.let { "${server.account.id}/$it" } }
    }

    /** [url] on the address its server is reached at now, when it was saved on another one the server answers on. */
    fun urlNow(url: String?): String? {
        url ?: return null
        for (server in servers.value) {
            val account = server.account
            val saved = account.addresses.firstOrNull { url.startsWith("$it/") } ?: continue
            return account.baseUrl.trimEnd('/') + url.substring(saved.length)
        }
        return url
    }

    /** [item] streamed, and its cover fetched, from the address its server is reached at now. */
    fun onAddressNow(item: PlayableItem): PlayableItem {
        if (item !is PlayableItem.LocalMedia) return item
        val uri = urlNow(item.uri) ?: item.uri
        val art = urlNow(item.thumbnailUrl)
        return if (uri == item.uri && art == item.thumbnailUrl) item else item.copy(uri = uri, thumbnailUrl = art)
    }

    fun artNow(session: PlayAgainSession): PlayAgainSession =
        session.copy(thumbnailUrl = urlNow(session.thumbnailUrl), stripThumbs = session.stripThumbs.map(::urlNow))

    /**
     * [items] with each one [refs] names streamed again from its server as it is set up now; an item whose server
     * was removed stays as saved. A server that doesn't answer throws: the saved address may be one it has left.
     */
    suspend fun refreshed(items: List<PlayableItem>, refs: List<String?>): List<PlayableItem> {
        val out = items.toMutableList()
        val byServer = items.indices.filter { refs.getOrNull(it) != null && items[it] is PlayableItem.LocalMedia }
            .groupBy { refs[it]!!.substringBefore('/') }
        for ((accountId, indices) in byServer) {
            val server = servers.value.firstOrNull { it.account.id == accountId } ?: continue
            val songs = indices.map { index ->
                val item = items[index] as PlayableItem.LocalMedia
                ServerSong(
                    id = refs[index]!!.substringAfter('/'),
                    title = item.title.orEmpty(),
                    artist = item.artist,
                    album = item.album,
                    albumId = null,
                    durationMs = item.durationMs,
                    track = null,
                    disc = null,
                    coverId = null,
                    gainDb = item.loudnessGainDb,
                    albumGainDb = item.albumGainDb,
                    trackPeak = item.trackPeak,
                    albumPeak = item.albumPeak,
                )
            }
            val fresh = try {
                server.playable(songs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "saved server songs could not be streamed again", e)
                throw e
            }
            indices.zip(fresh).forEach { (index, item) ->
                val saved = items[index] as PlayableItem.LocalMedia
                out[index] = item.copy(thumbnailUrl = item.thumbnailUrl ?: urlNow(saved.thumbnailUrl))
            }
        }
        return out
    }
}
