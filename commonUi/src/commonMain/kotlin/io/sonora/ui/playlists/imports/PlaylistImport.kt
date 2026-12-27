package io.sonora.ui.playlists.imports

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.spi.playlists.ImportedPlaylist
import io.sonora.core.spi.playlists.UnknownPlaylistFileException
import io.sonora.core.spi.playlists.WantedSong
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.UiText
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.BrandIcons
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.missingEntry
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.import_apple
import io.ymusic.ui.resources.import_file
import io.ymusic.ui.resources.import_liked
import io.ymusic.ui.resources.import_spotify
import io.ymusic.ui.resources.import_unknown_file
import io.ymusic.ui.resources.import_unnamed
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import projectcommon.error.TechnicalException
import projectcommon.error.codedError
import projectcommon.log.captureUnlessEnvironmental

internal enum class ImportOrigin(val label: StringResource, val icon: ImageVector) {
    Spotify(Res.string.import_spotify, BrandIcons.Spotify.mono),
    AppleMusic(Res.string.import_apple, BrandIcons.AppleMusic.mono),
    File(Res.string.import_file, Symbols.Outlined.Folder),
}

/** One playlist being imported; [createdId] is the Sonora playlist made from it. */
@Stable
internal class ImportList(val name: String, val songs: List<WantedSong>) {
    var createdId by mutableStateOf<Long?>(null)
}

/**
 * The one import under way, in the process scope: its search goes on when its page is left. [answers] holds each song
 * looked for so far, null where no place has it; the same song in two playlists is looked for once.
 */
@Stable
internal class PlaylistImport(private val graph: AppGraph) {
    private val log = graph.logger?.fork("playlist-import")
    private var search: Job? = null

    var origin by mutableStateOf(ImportOrigin.File)
        private set
    var reading by mutableStateOf(false)
        private set

    /** The file's playlists while the user picks among them. */
    var offered by mutableStateOf<List<ImportList>?>(null)
        private set
    var lists by mutableStateOf<List<ImportList>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set

    /** The places that did not answer, and why. */
    var failures by mutableStateOf<Map<String, Throwable>>(emptyMap())
        private set
    val answers = mutableStateMapOf<WantedSong, FoundSong?>()

    val available: Boolean get() = graph.openDocument != null && graph.mixedPlaylists != null

    /** Opens the file picker and reads the file into [offered]; the text to show when it cannot be. */
    suspend fun readFile(from: ImportOrigin): UiText? {
        val open = graph.openDocument ?: return null
        return try {
            val source = open(listOf("*/*")) ?: return null
            reading = true
            origin = from
            offered = graph.playlists.files.read(source).map { ImportList(nameOf(it), it.songs) }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownPlaylistFileException) {
            log?.log(Logger.Level.INFO, "the picked file holds no playlist", e)
            UiText.Resource(Res.string.import_unknown_file)
        } catch (e: Exception) {
            val failure = TechnicalException("E60098", "a playlist file failed to be read", cause = e)
            log?.captureUnlessEnvironmental(failure)
            errorText(failure.codedError()?.code ?: failure.code)
        } finally {
            reading = false
        }
    }

    private suspend fun nameOf(playlist: ImportedPlaylist): String =
        if (playlist.liked) getString(Res.string.import_liked) else playlist.name ?: getString(Res.string.import_unnamed)

    fun dismissOffered() {
        offered = null
    }

    fun start(picked: List<ImportList>) {
        discard()
        lists = picked
        look()
    }

    /** Looks again for the songs no place had, in YouTube Music too when [withYouTube]. */
    fun retry(withYouTube: Boolean = false) {
        if (searching) return
        answers.keys.filter { answers[it] == null }.forEach(answers::remove)
        look(withYouTube)
    }

    private fun look(withYouTube: Boolean = false) {
        searching = true
        failures = emptyMap()
        val job = graph.processScope.launch(start = CoroutineStart.LAZY) {
            try {
                if (withYouTube) {
                    saveSearchPlaces(graph, searchPlaces(graph).map { if (it.key == AppSource.YouTubeMusic.key) it.copy(on = true) else it })
                }
                val finder = SongFinder(graph, searchPlaces(graph).filter { it.on }.map { it.key }, log)
                val wanted = lists.flatMap { it.songs }.toSet() - answers.keys
                finder.find(wanted) { song, found -> answers[song] = found }
                failures = finder.failures
            } finally {
                if (search === coroutineContext[Job]) searching = false
            }
        }
        // Assigned before it runs: the scope is immediate, and the end of the search compares itself with it.
        search = job
        job.start()
    }

    /** The song the user picked by hand for [song], in every playlist that has it. */
    fun answer(song: WantedSong, found: FoundSong) {
        answers[song] = found.picked()
    }

    /** Makes the Sonora playlist of [list], the songs not found in their places. */
    suspend fun create(list: ImportList): Long {
        list.createdId?.let { return it }
        val store = requireNotNull(graph.mixedPlaylists) { "no Sonora playlists" }
        val found = list.songs.map { it to answers[it] }
        val entries = withContext(Dispatchers.Default) { found.map { (song, answer) -> answer?.entry() ?: missingEntry(song) } }
        return store.createOf(list.name, entries).also { list.createdId = it }
    }

    fun discard() {
        search?.cancel()
        search = null
        searching = false
        offered = null
        lists = emptyList()
        failures = emptyMap()
        answers.clear()
    }
}
