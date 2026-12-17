package io.sonora.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.sonora.core.design.LibraryPage
import io.sonora.core.design.LibraryTabSlot
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.LibraryLoad
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.playhistory.MixedSongPlaylists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A kind read from this device, quick enough to need nothing saved. */
internal fun liveLibrary(fresh: Flow<List<SearchHit>>) = LibraryLoad({ null }, fresh)

/** This device's playlists, albums, artists and songs; albums and artists open in the device's Library. */
internal fun localLibrarySource(
    label: String,
    store: BetterMediaStore,
    coordinator: PlaybackCoordinator,
    mixed: MixedSongPlaylists?,
    mixedLabel: String,
    onMixed: (Long) -> Unit,
    smart: SmartPlaylists,
    smartLabel: String,
    onSmart: (Long) -> Unit,
    onPlaylist: (Long, String) -> Unit,
    onGroup: (LibraryGroupKind, MediaStoreItem) -> Unit,
): LibrarySource = LibrarySource(AppSource.Local.key, AppSource.Local.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs)) { kind ->
    liveLibrary(flow {
        if (kind == SearchKind.Playlists) {
            val device = withContext(Dispatchers.IO) { store.playlists() }.map { playlist ->
                SearchHit("l:p:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, null, null) { onPlaylist(playlist.id, playlist.name) }
            }
            val mixedHits = mixed?.playlists().orEmpty().map { playlist ->
                SearchHit("l:x:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, mixedLabel, playlist.thumbnailUrl) { onMixed(playlist.id) }
            }
            val smartHits = smart.all().map { playlist ->
                SearchHit("l:sm:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, smartLabel, null) { onSmart(playlist.id) }
            }
            emit(smartHits + mixedHits + device)
            return@flow
        }
        val all = withContext(Dispatchers.IO) { store.allItems() }
        emit(
            when (kind) {
                SearchKind.Albums -> all.filter { !it.album.isNullOrBlank() }.distinctBy { it.album!!.lowercase() }.map { song ->
                    SearchHit("l:a:${song.album}", SearchKind.Albums, AppSource.Local.key, song.album!!, song.artist, localArtUrl(song)) { onGroup(LibraryGroupKind.Album, song) }
                }
                SearchKind.Artists -> all.filter { !it.artist.isNullOrBlank() }.distinctBy { it.artist!!.lowercase() }.map { song ->
                    SearchHit("l:r:${song.artist}", SearchKind.Artists, AppSource.Local.key, song.artist!!, null, localArtUrl(song), round = true) {
                        onGroup(LibraryGroupKind.Artist, song)
                    }
                }
                SearchKind.Songs -> {
                    val songs = all.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                    songs.mapIndexed { index, song ->
                        SearchHit(
                            "l:s:${song.id}",
                            SearchKind.Songs,
                            AppSource.Local.key,
                            song.title,
                            listOfNotNull(song.artist, song.album).joinToString(" · "),
                            localArtUrl(song),
                            track = LibraryTrack.Local(song),
                        ) {
                            coordinator.playLocal(songs, index)
                        }
                    }
                }
                else -> emptyList()
            },
        )
    })
}

/** The podcasts followed; a tap opens the podcast's episodes. */
internal fun podcastLibrarySource(
    label: String,
    podcasts: PodcastFeature,
    tab: LibraryTabSlot?,
    onPage: (LibraryPage) -> Unit,
    onOpen: (Podcast) -> Unit,
): LibrarySource =
    LibrarySource(
        AppSource.Podcasts.key,
        AppSource.Podcasts.icon,
        label,
        setOf(SearchKind.Podcasts),
        actions = { kind -> if (kind == SearchKind.Podcasts) tab?.Actions(onPage) },
    ) {
        liveLibrary(flow {
            emit(
                podcasts.subscriptionsNow().map { podcast ->
                    SearchHit("p:${podcast.feedUrl}", SearchKind.Podcasts, AppSource.Podcasts.key, podcast.title, podcast.author, podcast.imageUrl) { onOpen(podcast) }
                },
            )
        })
    }
