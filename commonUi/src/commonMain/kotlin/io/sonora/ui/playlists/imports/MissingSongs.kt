package io.sonora.ui.playlists.imports

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.sonora.core.spi.playlists.WantedSong
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental
import kotlin.time.Duration.Companion.hours
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** Looks again for the songs of Sonora playlists no source had, in the process scope: leaving the page does not stop it. */
@Stable
internal class MissingSongs(private val graph: AppGraph) {
    private val log = graph.logger?.fork("missing-songs")
    private val lastLook = mutableMapOf<Long, TimeMark>()

    /** The playlist being looked through. */
    var looking by mutableStateOf<Long?>(null)
        private set

    /** What a look found: how many songs took their place, and the places that did not answer. */
    class Outcome(val filled: Int, val failures: Map<String, Throwable>)

    /** On opening playlist [id]: a look at most once an hour, unless the user switched it off. */
    fun lookOnOpen(id: Long, songs: List<WantedSong>) {
        if (songs.isEmpty() || looking != null || !graph.settings.flow(AppSettings.retryMissingSongs).value) return
        if (lastLook[id]?.let { it.elapsedNow() < 1.hours } == true) return
        graph.processScope.launch {
            try {
                look(id, songs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.captureUnlessEnvironmental(TechnicalException("E60100", "a playlist's missing songs could not be looked for again", cause = e))
            }
        }
    }

    /** Looks for [songs] and puts the sure matches in their places in playlist [id]. */
    suspend fun lookNow(id: Long, songs: List<WantedSong>): Outcome = graph.processScope.async { look(id, songs) }.await()

    private suspend fun look(id: Long, songs: List<WantedSong>): Outcome {
        looking = id
        lastLook[id] = TimeSource.Monotonic.markNow()
        try {
            val finder = SongFinder(graph, searchPlaces(graph).filter { it.on }.map { it.key }, log)
            val found = mutableMapOf<WantedSong, FoundSong>()
            finder.find(songs.toSet()) { song, answer -> if (answer?.sure == true) found[song] = answer }
            if (found.isNotEmpty()) graph.mixedPlaylists?.fill(id, found.mapValues { it.value.entry() })
            return Outcome(songs.count { it in found }, finder.failures)
        } finally {
            looking = null
        }
    }
}
