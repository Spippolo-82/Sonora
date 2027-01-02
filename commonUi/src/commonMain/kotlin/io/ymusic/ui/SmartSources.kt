package io.ymusic.ui

import io.sonora.core.marks.SourceMarks
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.SourceTracks
import io.sonora.core.spi.LibraryTracksCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.capability
import io.sonora.core.spi.has
import io.sonora.core.spi.playlists.SmartField
import io.sonora.core.spi.playlists.SmartMark
import io.sonora.core.spi.playlists.SmartPlayStat
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartSong
import io.sonora.core.spi.playlists.SmartSongStats
import io.sonora.core.spi.server.ServerSource
import io.ymusic.player.PlayableItem
import io.ymusic.ui.playhistory.ItemMark
import io.ymusic.ui.playhistory.ListenKind
import io.ymusic.ui.playhistory.LocalPlayStat
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.playhistory.titleKey
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.IOException
import kotlin.time.Clock
import io.ymusic.ui.server.errorText as serverErrorText

/** The listening a smart playlist's rules read: device songs by their play-history code, the other sources' by artist and title. */
internal class SmartStats(
    val device: Map<String, LocalPlayStat>,
    val server: Map<String, LocalPlayStat>,
    val youtube: Map<String, LocalPlayStat> = emptyMap(),
    private val marks: Map<String, ItemMark> = emptyMap(),
    /** The files downloaded from a source, by address, each with the song it is a copy of. */
    private val copies: Map<String, MediaUri> = emptyMap(),
) : SmartSongStats {
    override fun playOf(song: SmartSong): SmartPlayStat? = when (val s = song as AppSmartSong) {
        is AppSmartSong.Device -> device[s.item.playlistCode]
        is AppSmartSong.Source -> (if (s.uri.sourceType == YouTubeSource.SOURCE_TYPE) youtube else server)[titleKey(s.artist, s.title)]
    }?.let { SmartPlayStat(it.watchTimeMs, it.lastPlayedAt) }

    /** The heart and stars as the song's menu shows them; what the source listed counts until a mark kept here says else. */
    override fun markOf(song: SmartSong): SmartMark = when (val s = song as AppSmartSong) {
        is AppSmartSong.Device -> deviceMark(s)?.let { SmartMark(it.liked, it.rating) } ?: SmartMark()
        is AppSmartSong.Source -> {
            val kept = marks[SourceMarks.keyOf(s.uri)]
            SmartMark(
                liked = if (kept?.likeWaiting == true) kept.liked else s.song.of.favorite == true || kept?.liked == true,
                rating = kept.starsOr(s.song.of.rating),
            )
        }
    }

    private fun deviceMark(song: AppSmartSong.Device): ItemMark? {
        val address = song.item.uri.toString()
        val origin = copies[address] ?: song.item.youtubeVid?.takeIf { it.isNotEmpty() }?.let(YouTubeSource::trackUri)
        return origin?.let { marks[SourceMarks.keyOf(it)] } ?: LocalSource.fileUri(address)?.let { marks[SourceMarks.keyOf(it)] }
    }

    companion object {
        val None = SmartStats(emptyMap(), emptyMap())

        suspend fun load(graph: AppGraph): SmartStats {
            val history = graph.playHistory ?: return None
            return SmartStats(
                history.localStats(),
                history.listens.titleStats(ListenKind.Server),
                history.listens.titleStats(ListenKind.YouTube),
                graph.songMarks(graph.marks.all()),
                graph.tracks.copies().entries.associate { (track, file) -> file to track },
            )
        }
    }
}

/** The stars kept here, else the ones its source [listed]; taking them away counts until the source is told. */
internal fun ItemMark?.starsOr(listed: Int?): Int = this?.rating?.takeIf { it > 0 || ratingWaiting } ?: listed ?: 0

/** The stored key of [source] in [SmartPlaylist.sources]: fixed, never changed. */
internal fun smartKeyOf(source: MusicSourceExtension): String = when (source.sourceType) {
    LocalSource.SOURCE_TYPE -> SmartPlaylist.DEVICE
    YouTubeSource.SOURCE_TYPE -> SmartPlaylist.YOUTUBE
    ServerSource.SOURCE_TYPE -> source.id
    else -> "${source.sourceType}/${source.id}"
}

private fun SourceRegistry.bySmartKey(key: String): MusicSourceExtension? = activeSources.value.firstOrNull { smartKeyOf(it) == key }

/** The sources with a library of their own that is neither the device, YouTube nor a music server's, for smart playlists. */
internal fun SourceRegistry.otherLibraries(): List<MusicSourceExtension> = otherSources().filter { it.has<LibraryTracksCapability>() }

/** The sources that are neither the device, YouTube nor a music server, which have pages and settings of their own; the common pages show these. */
fun SourceRegistry.otherSources(): List<MusicSourceExtension> =
    activeSources.value.filter { it.sourceType !in setOf(LocalSource.SOURCE_TYPE, YouTubeSource.SOURCE_TYPE, ServerSource.SOURCE_TYPE) }

/** The rule fields source [key] tells nothing of. */
internal fun SourceRegistry.smartUnknown(key: String): Set<SmartField> = bySmartKey(key)?.capability<LibraryTracksCapability>()?.unknownFields.orEmpty()

private suspend fun sourceSongs(graph: AppGraph, key: String): List<AppSmartSong> =
    graph.core.sources.bySmartKey(key)?.let { source -> graph.collections.songs(source).map { AppSmartSong.Source(it) } }.orEmpty()

/** The songs of [playlist]'s sources its rules pick from; a source that is gone or out of reach adds nothing, unless there is no other. */
internal suspend fun smartCandidates(graph: AppGraph, playlist: SmartPlaylist): List<AppSmartSong> {
    val songs = mutableListOf<AppSmartSong>()
    if (SmartPlaylist.DEVICE in playlist.sources) graph.mediaStore?.allItems()?.forEach { songs += AppSmartSong.Device(it) }
    var failure: Exception? = null
    for (key in playlist.sources - SmartPlaylist.DEVICE) {
        try {
            songs += sourceSongs(graph, key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("smart-playlist", mapOf("source" to key))?.log(Logger.Level.WARN, "a source's songs could not be read, picking from the others", e)
            failure = e
        }
    }
    return songs.ifEmpty { failure?.let { throw it } ?: songs }
}

/** [playlist]'s songs right now, ready to play from any of its sources. */
internal suspend fun smartPlaylistMixed(graph: AppGraph, playlist: SmartPlaylist): MixedPlaylistSongs {
    val candidates = smartCandidates(graph, playlist)
    val stats = SmartStats.load(graph)
    val picked = withContext(Dispatchers.Default) { graph.smartPlaylists.pick(playlist, candidates, stats, Clock.System.now().toEpochMilliseconds()) }
    val listed = picked.filterIsInstance<AppSmartSong.Source>().filter { it.song.item == null }
    val streams = try {
        graph.tracks.items(listed.map { it.song.of.track }, graph.tracks.copies())
    } catch (e: IOException) {
        if (picked.size == listed.size) throw e
        graph.logger?.fork("smart-playlist")?.log(Logger.Level.WARN, "the sources gave no addresses, playing the songs that need none", e)
        listed.map { null }
    }
    val playable = listed.zip(streams).toMap()
    val items = mutableListOf<PlayableItem>()
    val refs = mutableListOf<String?>()
    for (song in picked) {
        when (song) {
            is AppSmartSong.Device -> {
                items += song.item.toLocalMedia()
                refs += null
            }
            is AppSmartSong.Source -> (song.song.item ?: playable[song])?.let {
                items += it
                refs += SourceTracks.refOf(song.uri)
            }
        }
    }
    return MixedPlaylistSongs(playlist.name, items, refs)
}

/** Source [key]'s songs for the editor; a failure is told through [notice] and reads as no songs. */
internal suspend fun smartEditorSourceSongs(graph: AppGraph, key: String, log: Logger?, notice: suspend (String) -> Unit): List<AppSmartSong> = try {
    sourceSongs(graph, key)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log?.log(Logger.Level.WARN, "smart playlist editor could not read a source's songs", e)
    notice(serverErrorText(e).load())
    emptyList()
}
