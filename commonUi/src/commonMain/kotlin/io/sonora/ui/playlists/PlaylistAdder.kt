package io.sonora.ui.playlists

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.sonora.ui.sources.menuKeyOf
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.errorText
import io.ymusic.ui.load
import io.ymusic.ui.playlistsChanged
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.playlist_added_to
import io.ymusic.ui.resources.playlist_already_in
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.getString
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

/** The one "Add to playlist" of every song menu; null where the app keeps no playlists at all. */
internal val LocalPlaylistAdder = compositionLocalOf<PlaylistAdder?> { null }

/**
 * Adds songs to any playlist they can go in: a Sonora one (any source) or one their own source keeps.
 * A menu only requests [open] or [quickAdd]; the picker is drawn once by [PlaylistPickerHost].
 */
@Stable
internal class PlaylistAdder(
    val graph: AppGraph,
    private val scope: CoroutineScope,
    private val snackbar: (String) -> Unit,
) {
    /** The songs the picker is open for. */
    var picking by mutableStateOf<PlaylistSongs?>(null)
        private set

    /** Shows an "Undo" snackbar; set by the host, which reads it from the composition. */
    var undoSnackbar: (String, () -> Unit) -> Unit = { message, _ -> snackbar(message) }

    private val log get() = graph.logger?.fork("playlist-add")

    /** The playlist songs were last added to, for a one-tap add. */
    fun last(): PlaylistTarget? = recentTargets(graph).firstOrNull()

    fun open(load: suspend () -> List<PlayableItem>) {
        scope.launch {
            val items = load().filter { !(it is PlayableItem.YtMedia && it.live) }
            if (items.isNotEmpty()) picking = playlistSongs(graph, items)
        }
    }

    /** Adds to the last used playlist, or opens the picker when there is none or the songs cannot go there. */
    fun quickAdd(load: suspend () -> List<PlayableItem>) {
        scope.launch {
            val items = load()
            if (items.isEmpty()) return@launch
            val songs = playlistSongs(graph, items)
            val target = last()?.takeIf { it is PlaylistTarget.Sonora || (it is PlaylistTarget.Source && songs.fits(it.playlist)) }
            if (target == null) picking = songs else add(target, songs)
        }
    }

    fun dismiss() {
        picking = null
    }

    fun pick(target: PlaylistTarget, songs: PlaylistSongs) {
        picking = null
        scope.launch { add(target, songs) }
    }

    suspend fun add(target: PlaylistTarget, songs: PlaylistSongs) {
        try {
            val added = when (target) {
                is PlaylistTarget.Sonora -> addToSonora(target, songs)
                is PlaylistTarget.Source -> addToSource(target, songs)
            }
            rememberUsed(graph, target)
            val undo = added?.undo
            when {
                added == null -> snackbar(getString(Res.string.playlist_already_in, target.name))
                undo == null -> snackbar(getString(Res.string.playlist_added_to, target.name))
                else -> undoSnackbar(getString(Res.string.playlist_added_to, target.name), undo)
            }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            log?.captureUnlessEnvironmental(TechnicalException("E60089", "songs failed to join a playlist from the picker", cause = e))
            snackbar(errorText("E60089").load())
        }
    }

    private class Added(val undo: (() -> Unit)?)

    /** Adds the songs the playlist lacks; null when it already held them all. */
    private suspend fun addToSonora(target: PlaylistTarget.Sonora, songs: PlaylistSongs): Added? {
        val store = requireNotNull(graph.mixedPlaylists) { "no Sonora playlists" }
        val before = requireNotNull(store.load(target.id)) { "playlist gone" }
        val held = before.items.indices.map { keyOf(before.items[it], before.serverRefs.getOrNull(it)) }.toMutableSet()
        val fresh = songs.items.indices.filter { held.add(keyOf(songs.items[it], songs.serverRefs[it])) }
        if (fresh.isEmpty()) return null
        store.append(target.id, fresh.map { songs.items[it] }, fresh.map { songs.serverRefs[it] })
        return Added { scope.launch { restore(target, before.rows.map { it.entry }) } }
    }

    private suspend fun restore(target: PlaylistTarget.Sonora, entries: List<JsonObject>) {
        try {
            graph.mixedPlaylists?.setEntries(target.id, entries)
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            log?.captureUnlessEnvironmental(TechnicalException("E60090", "a song added to a playlist failed to come out again on undo", cause = e))
            snackbar(errorText("E60090").load())
        }
    }

    /** A source's playlist cannot take songs back out from here, so it has no undo. */
    private suspend fun addToSource(target: PlaylistTarget.Source, songs: PlaylistSongs): Added? {
        val held = graph.playlists.sources.tracks(target.playlist.uri).map { it.uri }.toMutableSet()
        val fresh = songs.uris.filterNotNull().filter(held::add)
        if (fresh.isEmpty()) return null
        graph.playlists.sources.addTracks(target.playlist, fresh)
        listChanged(target)
        return Added(undo = null)
    }

    private fun listChanged(target: PlaylistTarget.Source) {
        menuKeyOf(target.playlist.uri, graph.servers.accounts())?.let(graph::playlistsChanged)
    }

    /** Creates a playlist at [home] holding [songs] (none for an empty one); null when that failed, as the user is told. */
    suspend fun create(home: PlaylistHome, name: String, songs: PlaylistSongs?): PlaylistTarget? = try {
        val target = when (home) {
            is PlaylistHome.Sonora -> {
                val store = requireNotNull(graph.mixedPlaylists) { "no Sonora playlists" }
                PlaylistTarget.Sonora(store.create(name, songs?.items.orEmpty(), songs?.serverRefs.orEmpty()), name)
            }
            is PlaylistHome.Source -> PlaylistTarget.Source(
                graph.playlists.sources.create(home.sourceType, home.instanceId, name, songs?.uris?.filterNotNull().orEmpty()),
            ).also(::listChanged)
        }
        if (songs != null) {
            rememberUsed(graph, target)
            snackbar(getString(Res.string.playlist_added_to, name))
        }
        target
    } catch (c: CancellationException) {
        throw c
    } catch (e: Exception) {
        log?.captureUnlessEnvironmental(TechnicalException("E60091", "a new playlist failed to be made", cause = e))
        snackbar(errorText("E60091").load())
        null
    }
}

private fun keyOf(item: PlayableItem, serverRef: String?): String = serverRef?.let { "server:$it" }
    ?: item.videoId?.let { "yt:$it" }
    ?: (item as? PlayableItem.LocalMedia)?.let { "file:${it.uri}" }
    ?: item.displayTitle
