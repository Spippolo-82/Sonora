package io.sonora.ui.server

import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSmartPlaylists
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.ymusic.download.DownloadService
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.UiText
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.resources.nd_download_none
import io.ymusic.ui.resources.nd_download_queued
import io.ymusic.ui.resources.smart_server_foreign
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.ServerPlaylists
import io.ymusic.ui.server.SmartMix
import io.ymusic.ui.server.SmartRules
import io.ymusic.ui.server.errorText
import io.ymusic.ui.server.mixSongs
import kmpcommon.log.Logger
import kmpcommon.log.info
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import kotlin.time.TimeSource

/**
 * A server's browsing state and commands with no Compose in it: the error the screen shows, the mix being started,
 * the songs kept offline, the playlist dialogs, and play / queue / star / mix / download over [server]. [scope]
 * lives as long as the screen; [playlistEdits] is the app's shared playlist editing, null where playlists are
 * read-only.
 */
internal class ServerStateHolder(
    val server: MusicServer,
    private val coordinator: PlaybackCoordinator,
    private val downloads: DownloadService?,
    private val logger: Logger?,
    val playlistEdits: ServerPlaylists?,
    private val scope: CoroutineScope,
) {
    /** The server's smart playlists, where it has them and playlists can be edited. */
    val smartPlaylists: ServerSmartPlaylists? = server.smartPlaylists.takeIf { playlistEdits != null }

    private val error = MutableStateFlow<UiText?>(null)
    val playError: StateFlow<UiText?> = error.asStateFlow()

    private val startingMix = MutableStateFlow<SmartMix?>(null)
    val mixing: StateFlow<SmartMix?> = startingMix.asStateFlow()

    private val offlineIds = MutableStateFlow(emptySet<String>())

    /** The ids of the server's songs kept on the device. */
    val offline: StateFlow<Set<String>> = offlineIds.asStateFlow()

    private val renamingPlaylist = MutableStateFlow<ServerPlaylist?>(null)
    val renaming: StateFlow<ServerPlaylist?> = renamingPlaylist.asStateFlow()

    private val deletingPlaylist = MutableStateFlow<ServerPlaylist?>(null)
    val deleting: StateFlow<ServerPlaylist?> = deletingPlaylist.asStateFlow()

    private val creatingPlaylist = MutableStateFlow(false)
    val creating: StateFlow<Boolean> = creatingPlaylist.asStateFlow()

    private val editingSmartPlaylist = MutableStateFlow<Pair<ServerPlaylist?, SmartRules>?>(null)

    /** The smart playlist being edited (null: a new one) with its rules. */
    val editingSmart: StateFlow<Pair<ServerPlaylist?, SmartRules>?> = editingSmartPlaylist.asStateFlow()

    init {
        downloads?.let { service ->
            scope.launch {
                offlineIds.value = ServerOffline.downloaded(service, server).keys
                service.changes.collect { offlineIds.value = ServerOffline.downloaded(service, server).keys }
            }
        }
    }

    fun rename(playlist: ServerPlaylist?) {
        renamingPlaylist.value = playlist
    }

    fun delete(playlist: ServerPlaylist?) {
        deletingPlaylist.value = playlist
    }

    fun create(open: Boolean) {
        creatingPlaylist.value = open
    }

    fun newSmart() {
        editingSmartPlaylist.value = null to SmartRules.NEW
    }

    fun closeSmartEditor() {
        editingSmartPlaylist.value = null
    }

    fun fail(error: Throwable) {
        this.error.value = errorText(error)
    }

    fun play(songs: List<ServerSong>, index: Int, shuffle: Boolean?, from: String?) = attempt {
        val tapped = TimeSource.Monotonic.markNow()
        val (items, start) = ServerOffline.queue(server, songs, index.coerceIn(0, songs.lastIndex), downloads)
        logger?.fork("server-play")?.info("queue ready in ${tapped.elapsedNow().inWholeMilliseconds} ms")
        coordinator.playServer(items, start, shuffle, from)
    }

    fun queue(song: ServerSong, next: Boolean) = attempt {
        val (items, _) = ServerOffline.queue(server, listOf(song), 0, downloads)
        if (next) coordinator.player.addToPlayNext(items) else coordinator.player.add(items)
    }

    /** Makes [song] a favorite, or no longer one when it is. */
    fun toggleStar(song: ServerSong) = attempt {
        val uri = ServerSource.uri(server.account, MediaEntityType.Track, song.id)
        coordinator.setLiked(uri, !(coordinator.graph.marks.likedNow(uri) ?: song.starred), ::fail)
    }

    fun radio(song: ServerSong) = attempt {
        if (!coordinator.startRadio(ServerSource.uri(server.account, MediaEntityType.Track, song.id))) error.value = UiText.Resource(Res.string.mix_empty)
    }

    fun editSmart(playlist: ServerPlaylist) = attempt {
        val rules = smartPlaylists?.rules(playlist.id)?.let(SmartRules::parse)
        if (rules == null) error.value = UiText.Resource(Res.string.smart_server_foreign) else editingSmartPlaylist.value = playlist to rules
    }

    /** Saves the edited smart playlist, then hands the saved one to [onSaved]. */
    fun saveSmart(playlist: ServerPlaylist?, name: String, rules: SmartRules, onSaved: (ServerPlaylist) -> Unit) {
        editingSmartPlaylist.value = null
        val smart = smartPlaylists ?: return
        scope.launch {
            var saved: ServerPlaylist? = null
            playlistEdits?.run("smart", ::fail) { saved = smart.save(playlist?.id, name, rules.toJson()) }
            saved?.let(onSaved)
        }
    }

    /** Takes the song at [index] out of the playlist, then hands [onRemoved] what puts it back in its place. */
    fun removeFromPlaylist(playlistId: String, index: Int, songId: String, onRemoved: (undo: () -> Unit) -> Unit) {
        val edits = playlistEdits ?: return
        scope.launch {
            val removed = edits.run("remove", ::fail) { server.removeFromPlaylist(playlistId, listOf(index)) }
            if (removed) onRemoved { scope.launch { edits.run("undo-remove", ::fail) { reinsert(playlistId, index, songId) } } }
        }
    }

    private suspend fun reinsert(playlistId: String, index: Int, songId: String) {
        val tail = server.playlistSongs(playlistId).drop(index)
        if (tail.isNotEmpty()) server.removeFromPlaylist(playlistId, tail.indices.map { index + it })
        server.addToPlaylist(playlistId, listOf(songId) + tail.map { it.id })
    }

    /** Starts [mix]: the radio of [seed] when it is the radio and a song plays, else the mix's songs. */
    fun playMix(mix: SmartMix, seed: String?, from: () -> String?) {
        scope.launch {
            startingMix.value = mix
            error.value = null
            try {
                if (mix == SmartMix.Radio && seed != null) {
                    if (!coordinator.startRadio(ServerSource.uri(server.account, MediaEntityType.Track, seed))) error.value = UiText.Resource(Res.string.mix_empty)
                } else {
                    val songs = server.mixSongs(mix, seed)
                    if (songs.isEmpty()) error.value = UiText.Resource(Res.string.mix_empty) else play(songs, 0, false, from())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            } finally {
                startingMix.value = null
            }
        }
    }

    /** Queues [songs] for download once [ensureLocation] has a folder for them, and tells [notify] how many went. */
    fun download(songs: List<ServerSong>, ensureLocation: suspend () -> Boolean, notify: (String) -> Unit) {
        val service = downloads ?: return
        scope.launch {
            if (!ensureLocation()) return@launch
            val queued = try {
                ServerOffline.download(service, server, songs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
                return@launch
            }
            notify(if (queued > 0) getString(Res.string.nd_download_queued, queued) else getString(Res.string.nd_download_none))
        }
    }

    private fun attempt(action: suspend () -> Unit) {
        scope.launch {
            error.value = null
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }
}
