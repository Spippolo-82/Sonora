package io.ymusic.ui.server

import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerSong
import io.ymusic.player.PlayableItem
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
    private val servers: StateFlow<List<MusicServer>> = directory.accountsFlow()
        .map { accounts -> accounts.map { directory.create(it) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The added server [accountId] names, null once it is removed. */
    fun server(accountId: String): MusicServer? = servers.value.firstOrNull { it.account.id == accountId }

    /** The ref of [item] when it streams from one of the added servers, else null. */
    fun refOf(item: PlayableItem): String? {
        val uri = (item as? PlayableItem.LocalMedia)?.uri ?: return null
        return servers.value.firstNotNullOfOrNull { server -> server.songIdOf(uri)?.let { "${server.account.id}/$it" } }
    }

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
                out[index] = item.copy(thumbnailUrl = item.thumbnailUrl ?: saved.thumbnailUrl)
            }
        }
        return out
    }
}
