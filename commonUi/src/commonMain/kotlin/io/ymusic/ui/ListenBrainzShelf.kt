package io.ymusic.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ListenBrainzLogo
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.spi.LbPlaylist
import io.sonora.core.spi.LbTrack
import io.sonora.core.spi.ScrobbleService
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.sonora.ui.widgets.ArtShelfCard
import io.sonora.ui.widgets.HomeShelfHeader
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.search
import io.ymusic.player.PlayableItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.lb_finding
import io.ymusic.ui.resources.lb_found
import io.ymusic.ui.resources.lb_none_found
import io.ymusic.ui.resources.lb_playlists
import io.ymusic.ui.resources.lb_playlists_none
import io.ymusic.ui.resources.lb_playlists_none_hint
import io.ymusic.ui.resources.lb_save
import io.ymusic.ui.resources.lb_saved
import io.ymusic.ui.resources.lb_songs
import io.ymusic.ui.resources.scrobble_network
import io.ymusic.ui.server.playable
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.IOException
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode
import projectcommon.log.captureUnlessEnvironmental

/** The playlists ListenBrainz made for the connected account, newest of each kind; nothing without an account. */
@Composable
internal fun ListenBrainzShelf(graph: AppGraph, coordinator: PlaybackCoordinator, sources: LbSources, onReconnect: () -> Unit) {
    val accounts by rememberScrobbleAccounts(graph)
    val account = accounts[ScrobbleService.ListenBrainz] ?: return
    val scrobble = graph.scrobble ?: return
    val log = remember { graph.logger?.fork("listenbrainz-playlists") }
    var attempt by remember { mutableIntStateOf(0) }
    var playlists by remember(account) { mutableStateOf<List<LbPlaylist>?>(null) }
    var failure by remember(account) { mutableStateOf<Throwable?>(null) }
    var read by remember(account) { mutableStateOf(false) }
    val tracks = remember(account) { mutableStateMapOf<String, List<LbTrack>>() }
    LaunchedEffect(account, attempt) {
        val api = scrobble.listenBrainz(account.secret)
        val listed = try {
            newestPerKind(api.playlistsCreatedFor(account.user))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the ListenBrainz playlists could not be listed", e)
            failure = e
            return@LaunchedEffect
        }
        playlists = listed
        coroutineScope {
            listed.forEach { playlist ->
                launch {
                    try {
                        tracks[playlist.id] = api.playlistTracks(playlist.id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.fork("tracks", mapOf("playlist" to playlist.id))?.log(Logger.Level.WARN, "a ListenBrainz playlist could not be read", e)
                        if (failure == null) failure = e
                    }
                }
            }
        }
        read = true
    }
    val shown = playlists?.filter { !tracks[it.id].isNullOrEmpty() }.orEmpty()
    val error = failure.takeIf { shown.isEmpty() }
    if (shown.isEmpty() && error == null && !read) return
    if (shown.isEmpty()) {
        HomeShelfHeader(stringResource(Res.string.lb_playlists), ListenBrainzLogo.mono, null)
        LbShelfNotice(error, PLAYLISTS_FAILED, Res.string.lb_playlists_none, Res.string.lb_playlists_none_hint, {
            playlists = null
            failure = null
            read = false
            tracks.clear()
            attempt++
        }, onReconnect)
        return
    }
    var open by remember { mutableStateOf<LbPlaylist?>(null) }
    HomeShelfHeader(stringResource(Res.string.lb_playlists), ListenBrainzLogo.mono, null)
    ShelfItems(shown, key = { it.id }) { playlist ->
        val list = tracks[playlist.id].orEmpty()
        ArtShelfCard(
            list.firstNotNullOfOrNull { it.coverUrl },
            playlist.shortTitle,
            listOfNotNull(playlist.createdMs?.let { formatShortDate(it) }, pluralStringResource(Res.plurals.lb_songs, list.size, list.size)).joinToString(" · "),
            Symbols.AutoMirrored.Outlined.QueueMusic,
        ) { open = playlist }
    }
    open?.let { playlist ->
        LbPlaylistSheet(graph, coordinator, sources, playlist, tracks[playlist.id].orEmpty()) { open = null }
    }
}

/** Where a recommended song may be found, in this order: the server, the device, then YouTube. */
internal class LbSources(val server: MusicServer?, val local: Boolean, val youtube: Boolean)

private const val PLAYLISTS_FAILED = "E97004"

@Composable
private fun LbPlaylistSheet(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    sources: LbSources,
    playlist: LbPlaylist,
    tracks: List<LbTrack>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val log = remember { graph.logger?.fork("listenbrainz-playlists", mapOf("playlist" to playlist.id)) }
    var progress by remember { mutableStateOf<Int?>(null) }
    val mixed = graph.mixedPlaylists
    fun findThen(then: suspend (List<PlayableItem>) -> Unit) {
        if (progress != null) return
        progress = 0
        scope.launch {
            try {
                val found = LbTrackFinder(graph, sources).find(tracks) { done -> progress = done }.filterNotNull()
                if (found.isEmpty()) {
                    snackbar(getString(Res.string.lb_none_found))
                } else {
                    then(found)
                    snackbar(getPluralString(Res.plurals.lb_found, found.size, found.size, tracks.size))
                    onDismiss()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                log?.log(Logger.Level.INFO, "the recommended songs could not be looked up", e)
                snackbar(getString(Res.string.scrobble_network))
            } catch (e: Exception) {
                log?.captureUnlessEnvironmental(TechnicalException("E97002", "a ListenBrainz playlist could not be matched to the sources", cause = e))
                snackbar(errorText(e.errorCode() ?: "E97002").load())
            } finally {
                progress = null
            }
        }
    }
    AppSheet(
        title = playlist.title,
        onDismiss = onDismiss,
        buttons = {
            val busy = progress
            if (busy != null) {
                Text(
                    stringResource(Res.string.lb_finding, busy, tracks.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DesignColors.InkSecondary,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
            }
            if (mixed != null) {
                TextButton(enabled = busy == null, onClick = {
                    findThen { found ->
                        mixed.create(playlist.title, found, found.map { graph.serverRefs.refOf(it) })
                        snackbar(getString(Res.string.lb_saved))
                    }
                }) { Text(stringResource(Res.string.lb_save)) }
            }
            Button(enabled = busy == null, onClick = { findThen { found -> coordinator.playItems(found, from = playlist.shortTitle) } }) {
                Icon(Symbols.Default.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.cd_play))
            }
        },
    ) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
            items(tracks) { track -> LbTrackRow(track) }
        }
    }
}

@Composable
private fun LbTrackRow(track: LbTrack) {
    MediaRow(
        title = track.title,
        subtitle = listOfNotNull(track.artist, track.album).joinToString(" · "),
        lead = MediaRowLead.Art { shape -> ArtImage(track.coverUrl, shape) { ThumbPlaceholder(Symbols.Default.MusicNote, 22.dp) } },
    )
}

/** Looks each recommended song up in the user's sources; null where none has it. */
internal class LbTrackFinder(private val graph: AppGraph, private val sources: LbSources) {
    suspend fun find(tracks: List<LbTrack>, onProgress: (Int) -> Unit): List<PlayableItem?> = coroutineScope {
        val local = if (sources.local) graph.mediaStore?.let { store -> withContext(Dispatchers.IO) { store.allItems() } }.orEmpty() else emptyList()
        val localByKey = local.groupBy { matchKey(it.title) }
        val gate = Semaphore(LOOKUPS_AT_ONCE)
        var done = 0
        val serverHits = arrayOfNulls<ServerSong>(tracks.size)
        val items = tracks.mapIndexed { index, track ->
            async {
                gate.withPermit {
                    val server = sources.server
                    val fromServer = server?.let { findOnServer(it, track) }
                    val item = when {
                        fromServer != null -> {
                            serverHits[index] = fromServer
                            null
                        }
                        else -> localByKey[matchKey(track.title)]?.firstOrNull { sameArtist(it.artist, track) }?.toLocalMedia()
                            ?: if (sources.youtube) findOnYouTube(track) else null
                    }
                    done++
                    onProgress(done)
                    item
                }
            }
        }.awaitAll().toMutableList<PlayableItem?>()
        val server = sources.server
        val hitIndices = serverHits.indices.filter { serverHits[it] != null }
        if (server != null && hitIndices.isNotEmpty()) {
            val streams = server.playable(hitIndices.map { serverHits[it]!! })
            hitIndices.zip(streams).forEach { (index, item) -> items[index] = item }
        }
        items
    }

    private suspend fun findOnServer(server: MusicServer, track: LbTrack): ServerSong? {
        val wanted = matchKey(track.title)
        suspend fun look(query: String) = server.search(query).songs.firstOrNull { matchKey(it.title) == wanted && sameArtist(it.artist, track) }
        return look(track.title) ?: look("${track.mainArtist} ${track.title}")
    }

    private suspend fun findOnYouTube(track: LbTrack): PlayableItem? {
        val page = graph.engines.search(query = "${track.mainArtist} ${track.title}", logger = graph.logger?.fork("listenbrainz-playlists"))
        return page.sections.flatMap { it.items }.firstOrNull { it.kind == YtFeedItem.KIND_VIDEO && !it.live }?.toYtMedia()
    }

    private fun sameArtist(artist: String?, track: LbTrack): Boolean {
        val have = matchKey(artist.orEmpty())
        if (have.isEmpty()) return false
        val main = matchKey(track.mainArtist)
        val full = matchKey(track.artist)
        return have == main || have == full || have.contains(main) || main.contains(have) || full.contains(have)
    }

    private companion object {
        const val LOOKUPS_AT_ONCE = 4
    }
}

/** Title or artist reduced to its letters and digits, without bracketed parts or a "feat." tail, for matching. */
internal fun matchKey(text: String): String {
    val plain = text.lowercase()
        .replace(Regex("""\([^)]*\)|\[[^]]*]"""), " ")
        .replace(Regex("""\s(feat\.?|ft\.?|featuring)\s.*$"""), " ")
    // Any script's letters count here: titles are not limited to ASCII.
    return plain.filter { it.isLetterOrDigit() }
}
