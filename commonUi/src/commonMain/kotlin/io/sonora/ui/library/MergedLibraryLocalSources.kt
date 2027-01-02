package io.sonora.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.sonora.core.design.LibraryPage
import io.sonora.core.design.LibraryTabSlot
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.Episode
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadTask
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibraryExtra
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.LibraryLoad
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.playhistory.MixedSongPlaylists
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_extra_downloaded
import io.ymusic.ui.resources.library_extra_episodes
import io.ymusic.ui.resources.library_extra_in_progress
import io.ymusic.ui.resources.library_tab_folders
import io.ymusic.ui.resources.library_tab_genres
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.n_albums
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.search_kind_videos
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.ServerRefs
import io.ymusic.ui.toLocalMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** A kind read from this device, quick enough to need nothing saved. */
internal fun liveLibrary(fresh: Flow<List<SearchHit>>) = LibraryLoad({ null }, fresh.flowOn(Dispatchers.Default))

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
    smartSongs: suspend (Long) -> List<PlayableItem>,
    onSmart: (Long) -> Unit,
    onPlaylist: (Long, String) -> Unit,
    onGroup: (LibraryGroupKind, MediaStoreItem) -> Unit,
    onFolder: (Long) -> Unit,
    edits: LibraryPlaylistEdits,
    serverRefs: ServerRefs,
    /** How long each song was listened to, by [MediaStoreItem.playlistCode]. */
    listened: suspend () -> Map<String, Long> = { emptyMap() },
    /** Whether the library holds a video, which gives the device its Videos list. */
    videos: Boolean = false,
): LibrarySource = LibrarySource(
    AppSource.Local.key,
    AppSource.Local.icon,
    label,
    setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs),
    extras = localLibraryExtras(store, onGroup, onFolder) + listOfNotNull(localVideos(store, coordinator).takeIf { videos }),
    edits = edits,
) { kind ->
    liveLibrary(flow {
        if (kind == SearchKind.Playlists) {
            val device = withContext(Dispatchers.IO) { store.playlists() }.map { playlist ->
                val menu = HitMenu(
                    items = { store.playlistItemDetails(playlist.id).map { it.mediaItem.toLocalMedia() } },
                    entries = edits.entries(PlaylistEdit(playlist.name, { store.renamePlaylist(playlist.id, it) }) { store.deletePlaylist(playlist.id) }),
                )
                SearchHit("l:p:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, songCount(store.playlistItemDetails(playlist.id).size), null, menu = menu) { onPlaylist(playlist.id, playlist.name) }
            }
            val mixedHits = mixed?.playlists().orEmpty().map { playlist ->
                val menu = HitMenu(
                    items = { mixed?.load(playlist.id)?.let { serverRefs.refreshed(it.items, it.serverRefs) }.orEmpty() },
                    entries = edits.entries(PlaylistEdit(playlist.name, { mixed?.rename(playlist.id, it) }) { mixed?.delete(playlist.id) }),
                )
                SearchHit("l:x:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, mixedLabel, playlist.thumbnailUrl, menu = menu) { onMixed(playlist.id) }
            }
            val smartHits = smart.all().map { playlist ->
                val menu = HitMenu(
                    items = { smartSongs(playlist.id) },
                    entries = edits.entries(PlaylistEdit(playlist.name, null) { smart.delete(playlist.id) }),
                )
                SearchHit("l:sm:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, smartLabel, null, menu = menu) { onSmart(playlist.id) }
            }
            val system = smartPlaylists.map { entry ->
                val name = getString(entry.labelRes)
                SearchHit("l:sys:${entry.id}", SearchKind.Playlists, AppSource.Local.key, name, getString(entry.descRes), null, icon = entry.icon) { onPlaylist(entry.id, name) }
            }
            emit(system + smartHits + mixedHits + device)
            return@flow
        }
        val all = withContext(Dispatchers.IO) { store.allItems() }
        val times = if (kind == SearchKind.Albums || kind == SearchKind.Songs) listened() else emptyMap()
        // A song's plays are its listening time over its length, as the history keeps no count.
        fun plays(song: MediaStoreItem): Int = ((times[song.playlistCode] ?: 0L) / (song.durationMs?.takeIf { it > 0 } ?: return 0)).toInt()
        emit(
            when (kind) {
                SearchKind.Albums -> all.filter { !it.album.isNullOrBlank() }.groupBy { it.album!!.lowercase() }.values.map { songs ->
                    val song = songs.first()
                    val menu = HitMenu(
                        items = { all.filter { it.album.equals(song.album, ignoreCase = true) }.sortedBy { it.trackNumber ?: Int.MAX_VALUE }.map { it.toLocalMedia() } },
                        entries = listOfNotNull(
                            HitMenuEntry(Res.string.menu_go_to_artist, MenuIcons.GoToArtist) {
                                onGroup(LibraryGroupKind.Artist, song)
                                null
                            }.takeIf { !song.artist.isNullOrBlank() },
                        ),
                    )
                    SearchHit(
                        "l:a:${song.album}",
                        SearchKind.Albums,
                        AppSource.Local.key,
                        song.album!!,
                        song.artist,
                        localArtUrl(song),
                        menu = menu,
                        addedAt = songs.maxOf { it.createdAt },
                        year = songs.firstNotNullOfOrNull { it.year },
                        plays = songs.sumOf { plays(it) },
                        rated = LocalSource.markUri(MediaEntityType.Album, song.album),
                    ) { onGroup(LibraryGroupKind.Album, song) }
                }
                SearchKind.Artists -> all.filter { !it.artist.isNullOrBlank() }.groupBy { it.artist!!.lowercase() }.values.map { songs ->
                    val song = songs.first()
                    val albums = songs.mapNotNull { it.album?.takeIf(String::isNotBlank)?.lowercase() }.distinct().size
                    val count = if (albums > 0) getPluralString(Res.plurals.n_albums, albums, albums) else songCount(songs.size)
                    val menu = HitMenu(items = { all.filter { it.artist.equals(song.artist, ignoreCase = true) }.map { it.toLocalMedia() } })
                    val marked = LocalSource.markUri(MediaEntityType.Artist, song.artist)
                    SearchHit("l:r:${song.artist}", SearchKind.Artists, AppSource.Local.key, song.artist!!, count, localArtUrl(song), round = true, menu = menu, rated = marked) {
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
                            artist = song.artist,
                            album = song.album,
                            durationMs = song.durationMs,
                            addedAt = song.createdAt,
                            year = song.year,
                            plays = plays(song),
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

/** The device's files that hold a video track, by name. */
private fun localVideos(store: BetterMediaStore, coordinator: PlaybackCoordinator) = LibraryExtra(LOCAL_VIDEOS, Res.string.search_kind_videos, SearchKind.Videos, marked = true) {
    liveLibrary(flow {
        val videos = withContext(Dispatchers.IO) { store.allItems() }.filter { it.videoCodec != null }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        emit(
            videos.mapIndexed { index, video ->
                SearchHit(
                    "l:v:${video.id}",
                    SearchKind.Videos,
                    AppSource.Local.key,
                    video.title,
                    listOfNotNull(video.artist, video.album).joinToString(" · "),
                    localArtUrl(video),
                    track = LibraryTrack.Local(video),
                    durationMs = video.durationMs,
                    addedAt = video.createdAt,
                ) { coordinator.playLocal(videos, index) }
            },
        )
    })
}

internal const val LOCAL_VIDEOS = "local.videos"

/** The device's genres and its scanned folders; each opens in the device's Library. */
private fun localLibraryExtras(store: BetterMediaStore, onGroup: (LibraryGroupKind, MediaStoreItem) -> Unit, onFolder: (Long) -> Unit) = listOf(
    LibraryExtra("local.genres", Res.string.library_tab_genres, SearchKind.Albums) {
        liveLibrary(flow {
            val byGenre = withContext(Dispatchers.IO) { store.allItems() }.filter { !it.genre.isNullOrBlank() }.groupBy { it.genre!! }
            emit(
                byGenre.map { (genre, songs) ->
                    SearchHit(
                        "l:g:$genre",
                        SearchKind.Albums,
                        AppSource.Local.key,
                        genre,
                        songCount(songs.size),
                        null,
                        icon = Symbols.Default.Category,
                    ) { onGroup(LibraryGroupKind.Genre, songs.first()) }
                },
            )
        })
    },
    LibraryExtra("local.folders", Res.string.library_tab_folders, SearchKind.Playlists) {
        liveLibrary(flow {
            val songs = withContext(Dispatchers.IO) { filesByRootBucket(store) }
            emit(
                withContext(Dispatchers.IO) { store.childBuckets(null) }.map { bucket ->
                    SearchHit("l:f:${bucket.id}", SearchKind.Playlists, AppSource.Local.key, bucket.displayName, songCount(songs[bucket.id] ?: 0), null, icon = Symbols.Outlined.Folder) {
                        onFolder(bucket.id)
                    }
                },
            )
        })
    },
)

private suspend fun songCount(count: Int): String = getPluralString(Res.plurals.n_songs, count, count)

/** How many files each root folder holds, its subfolders and the podcast episodes among them included, as opening it shows. */
private suspend fun filesByRootBucket(store: BetterMediaStore): Map<Long, Int> {
    val buckets = store.allBuckets()
    val parents = buckets.associate { it.id to it.parentId }
    fun root(id: Long): Long = generateSequence(id) { parents[it] }.last()
    return buckets.groupBy { root(it.id) }.mapValues { (_, inside) -> inside.sumOf { store.itemsInBucket(it.id).size } }
}

/** The podcasts followed, their newest episodes and the ones left unfinished; a tap opens a podcast or plays an episode. */
internal fun podcastLibrarySource(
    label: String,
    podcasts: PodcastFeature,
    tab: LibraryTabSlot?,
    onPage: (LibraryPage) -> Unit,
    onOpen: (Podcast) -> Unit,
    downloads: DownloadService?,
    playDownloads: (List<DownloadTask>, String) -> Unit,
): LibrarySource =
    LibrarySource(
        AppSource.Podcasts.key,
        AppSource.Podcasts.icon,
        label,
        setOf(SearchKind.Podcasts),
        actions = { kind -> if (kind == SearchKind.Podcasts) tab?.Actions(onPage) },
        extras = listOfNotNull(
            downloads?.let { service ->
                LibraryExtra("podcasts.downloaded", Res.string.library_extra_downloaded, SearchKind.Podcasts, ordered = true) {
                    liveLibrary(flow {
                        // Episodes are the only streams the app downloads as they are.
                        emit(downloadedEpisodeHits(ServerOffline.downloadedStreams(service).map { it.second }, playDownloads))
                    })
                }
            },
            LibraryExtra("podcasts.latest", Res.string.library_extra_episodes, SearchKind.Podcasts, ordered = true) {
                liveLibrary(flow { emit(episodeHits(podcasts, latestEpisodes(podcasts))) })
            },
            LibraryExtra("podcasts.started", Res.string.library_extra_in_progress, SearchKind.Podcasts, ordered = true) {
                liveLibrary(flow {
                    val started = latestEpisodes(podcasts).filter { (_, episode) ->
                        podcasts.stateOf(episode.audioUrl)?.let { !it.played && it.positionMs > 0 } == true
                    }
                    emit(episodeHits(podcasts, started))
                })
            },
        ),
    ) {
        liveLibrary(flow {
            emit(
                podcasts.subscriptionsNow().map { podcast ->
                    SearchHit("p:${podcast.feedUrl}", SearchKind.Podcasts, AppSource.Podcasts.key, podcast.title, podcast.author, podcast.imageUrl) { onOpen(podcast) }
                },
            )
        })
    }

/** The downloaded episodes [tasks] as rows; a tap plays them from that one on. */
internal fun downloadedEpisodeHits(tasks: List<DownloadTask>, play: (List<DownloadTask>, String) -> Unit): List<SearchHit> = tasks.map { task ->
    SearchHit("p:d:${task.id}", SearchKind.Podcasts, AppSource.Podcasts.key, task.title, task.artist, task.thumbnailUrl) { play(tasks, task.id) }
}

/** [episodes] as rows; a tap plays the list from that episode on. */
private fun episodeHits(podcasts: PodcastFeature, episodes: List<Pair<Podcast, Episode>>): List<SearchHit> =
    episodes.mapIndexed { index, (podcast, episode) ->
        SearchHit(
            "p:e:${episode.audioUrl}",
            SearchKind.Podcasts,
            AppSource.Podcasts.key,
            episode.title,
            podcast.title,
            episode.imageUrl ?: podcast.imageUrl,
        ) { podcasts.play(episodes, index) }
    }

/** The newest episodes of the podcasts followed; a feed's failure is thrown when it leaves nothing to list. */
private suspend fun latestEpisodes(podcasts: PodcastFeature): List<Pair<Podcast, Episode>> {
    val latest = podcasts.latest()
    if (latest.episodes.isEmpty()) latest.error?.let { throw it }
    return latest.episodes
}
