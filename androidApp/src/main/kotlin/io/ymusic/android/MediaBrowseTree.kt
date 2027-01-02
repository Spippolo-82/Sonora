package io.ymusic.android

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import io.sonora.core.marks.downloadedEpisodes
import io.sonora.core.marks.episodesOf
import io.sonora.core.marks.favoriteAlbumsBeside
import io.sonora.core.marks.favoriteArtistsBeside
import io.sonora.core.marks.favoriteList
import io.sonora.core.marks.latestEpisodes
import io.sonora.core.marks.startedEpisodes
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.Episode
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.search.keepRecentSearch
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.extractAccountLibrary
import io.ymusic.dynamicengine.yt.extractChannelDetail
import io.ymusic.dynamicengine.yt.extractHomeFeed
import io.ymusic.dynamicengine.yt.extractMusicBrowse
import io.ymusic.dynamicengine.yt.extractMusicCharts
import io.ymusic.dynamicengine.yt.extractMusicExplore
import io.ymusic.dynamicengine.yt.extractMusicHome
import io.ymusic.dynamicengine.yt.extractMusicNewReleases
import io.ymusic.dynamicengine.yt.extractPlaylistDetail
import io.ymusic.dynamicengine.yt.extractTrendingMusicFeed
import io.ymusic.dynamicengine.yt.search
import io.ymusic.dynamicengine.yt.ytLoginStatus
import io.ymusic.mediastore.model.MediaStoreBucket
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.MusicBrowsePrefix
import io.ymusic.ui.auto.AutoConfig
import io.ymusic.ui.auto.AutoHomeSection
import io.ymusic.ui.auto.AutoSources
import io.ymusic.ui.auto.AutoTab
import io.ymusic.ui.auto.AutoView
import io.ymusic.ui.auto.VoiceSource
import io.ymusic.ui.isSmartPlaylistId
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.playhistory.mediaItemsByPlayHistoryCodes
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.account_liked_videos
import io.ymusic.ui.resources.account_subscriptions
import io.ymusic.ui.resources.account_watch_history
import io.ymusic.ui.resources.account_watch_later
import io.ymusic.ui.resources.auto_downloaded_episodes
import io.ymusic.ui.resources.auto_favorite_albums
import io.ymusic.ui.resources.auto_home_for_you
import io.ymusic.ui.resources.auto_home_unavailable
import io.ymusic.ui.resources.auto_home_unavailable_hint
import io.ymusic.ui.resources.auto_smart_playlists
import io.ymusic.ui.resources.auto_tab_smart
import io.ymusic.ui.resources.discover_for_you
import io.ymusic.ui.resources.home_favorite_artists
import io.ymusic.ui.resources.lib_album_artists
import io.ymusic.ui.resources.library_extra_downloaded
import io.ymusic.ui.resources.library_extra_in_progress
import io.ymusic.ui.resources.library_tab_folders
import io.ymusic.ui.resources.library_tab_playlists
import io.ymusic.ui.resources.library_tab_songs
import io.ymusic.ui.resources.mixed_playlist_label
import io.ymusic.ui.resources.nd_songs
import io.ymusic.ui.resources.nd_sort_most_played
import io.ymusic.ui.resources.nd_sort_random
import io.ymusic.ui.resources.nd_sort_recent
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.resources.nd_tab_artists
import io.ymusic.ui.resources.nd_tab_playlists
import io.ymusic.ui.resources.playlist_recent_play
import io.ymusic.ui.resources.playlist_top_tracks
import io.ymusic.ui.resources.podcast_latest
import io.ymusic.ui.resources.quick_mix_starred
import io.ymusic.ui.resources.search_top_result
import io.ymusic.ui.resources.section_library
import io.ymusic.ui.resources.section_podcasts
import io.ymusic.ui.resources.section_server
import io.ymusic.ui.resources.section_yt_music
import io.ymusic.ui.resources.server_mixes
import io.ymusic.ui.resources.shell_more
import io.ymusic.ui.resources.source_local
import io.ymusic.ui.resources.source_youtube
import io.ymusic.ui.resources.tab_account_library
import io.ymusic.ui.resources.tab_home
import io.ymusic.ui.resources.tab_music
import io.ymusic.ui.resources.ytmusic_tab_charts
import io.ymusic.ui.resources.ytmusic_tab_explore
import io.ymusic.ui.resources.ytmusic_tab_home
import io.ymusic.ui.resources.ytmusic_tab_new_releases
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.SmartMix
import io.ymusic.ui.server.mixSongs
import io.ymusic.ui.server.offers
import io.ymusic.ui.server.playable
import io.ymusic.ui.smartPlaylistNames
import io.ymusic.ui.smartPlaylistSongs
import io.ymusic.ui.toLocalMedia
import io.ymusic.ui.toYtMedia
import io.ymusic.ui.youtubeThumbUrl
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * The Android Auto browse hierarchy over the [AppGraph], laid out like Rufin's: root tabs (the host renders root
 * children as tabs, four max), cover-led pages as grids, the rest as lists. Which tabs show, their order and the
 * Home shelves come from [AutoConfig]; tabs beyond the host's limit go under More.
 *
 *  - **Home** → the shelves switched on: server albums (recently added, most played, random), server mixes,
 *    YouTube's For you, smart playlists, Recent-play, the YT Music home.
 *  - **Music server** (when signed in) → Albums / Artists / Playlists / Favorites, browsed live from the server.
 *  - **Podcasts** → In progress, Downloaded, Latest episodes, then one folder per subscription; episodes resume where they were left.
 *  - **YT Music** → Home / Explore / New releases / Charts.
 *  - **YouTube** → For you / Trending music and the signed-in account library.
 *  - **On this device** → Albums / Artists / Folders / Songs / Playlists from the local media store: always available, offline and logged-out.
 *  - A source without a tab of its own → what it declares, one tab each ([AutoSourcePages]).
 *  - **Mixes and smart playlists** → the server's mixes, the phone's smart playlists, Recent-play and Top tracks.
 *
 * Feed shelves flatten into ONE list per folder, each item tagged with its shelf title via the
 * group-title content style, so playable content sits one level down instead of two. Engine
 * playlist/album entries are browsable nodes whose mediaId carries the engine-composed app link
 * VERBATIM (the engine-url contract); their children come from [extractPlaylistDetail].
 *
 * Every yt item served is remembered in [ytItems] (bounded, insertion-evicting) so a later
 * play request can rebuild the full [YtFeedItem] — the controller round-trips only the mediaId. Server song
 * lists are remembered per container in [serverLists] the same way, and re-fetched after a process death.
 */
class MediaBrowseTree(private val context: Context, private val graph: AppGraph) {

    private val ytItems = object : LinkedHashMap<String, YtFeedItem>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, YtFeedItem>?) = size > YT_CACHE_MAX
    }

    /** The last full list served for a local container — play context for [localContext]. */
    private var lastLocal: Pair<String, List<MediaStoreItem>>? = null

    /** The last engine playlist page served — play context for [ytListContext]. */
    private var lastYtList: Pair<String, YtFeedPage>? = null

    private var cachedServer: MusicServer? = null

    /** The favorites or smart playlist listed last: both may pick other songs when read again. */
    @Volatile private var lastPicked: Pair<Long, MixedPlaylistSongs>? = null

    private val serverLists = object : LinkedHashMap<String, List<ServerSong>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<ServerSong>>?) = size > SERVER_LISTS_MAX
    }

    private val podcasts: PodcastFeature? get() = graph.core.features.get<PodcastFeature>()

    private val sources = AutoSources(graph)

    private val sourcePages = AutoSourcePages(
        graph,
        sources,
        object : AutoRows {
            override fun page(id: String, title: String, subtitle: String?, artUrl: String?, group: String?, grid: Boolean) =
                browsable(id, title, subtitle, artUrl, group, style = if (grid) GRID else LIST, playableStyle = LIST)

            override fun song(id: String, track: CanonicalTrack, group: String?) = sourceSongItem(id, track, group)
        },
    )

    private val favoriteAlbums = AutoFavorites(
        graph,
        { server() },
        listed = { server -> favoriteAlbumsOf(server).map { albumItem(server, it, null) } },
        beside = { server -> sourcePages.albums(favoriteAlbumsBeside(graph, server)) },
    )

    private val favoriteArtists = AutoFavorites(
        graph,
        { server() },
        listed = { server -> if (server.starsArtists) server.starredArtists().map { artistItem(server, it) } else emptyList() },
        beside = { server -> sourcePages.artists(favoriteArtistsBeside(graph, server)) },
    )

    /** The tab each page served was reached from, so a tab's [AutoView] reaches every page inside it. */
    private val tabOfPage = object : LinkedHashMap<String, AutoTab>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AutoTab>?) = size > TAB_OF_PAGE_MAX
    }

    private val podcastLists = object : LinkedHashMap<String, List<Pair<Podcast, Episode>>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Pair<Podcast, Episode>>>?) =
            size > SERVER_LISTS_MAX
    }

    fun rootItem(): MediaItem = ROOT_ITEM

    /** The remembered feed item behind a "yt:" playable id, for queue building. */
    @Synchronized
    fun ytItem(videoId: String): YtFeedItem? = ytItems[videoId]

    /** The local songs list [containerId] last served (or re-queried), for context queueing. */
    suspend fun localContext(containerId: String): List<MediaStoreItem> {
        lastLocal?.let { (id, songs) -> if (id == containerId) return songs }
        return localSongs(containerId)
    }

    /** The engine playlist page [url] last served (or re-fetched), for context queueing. */
    suspend fun ytListContext(url: String): YtFeedPage {
        lastYtList?.let { (listUrl, page) -> if (listUrl == url) return page }
        return ytList(url)
    }

    private suspend fun ytList(url: String): YtFeedPage = if (url.startsWith(MusicBrowsePrefix)) {
        graph.engines.extractMusicBrowse(url)
    } else {
        graph.engines.extractPlaylistDetail(url)
    }

    /** [rootLimit] is the most root children the host shows as tabs (the root hints' children limit). */
    suspend fun children(parentId: String, page: Int, pageSize: Int, rootLimit: Int): List<MediaItem> {
        var paged = false
        val all = when {
            parentId == ROOT -> rootTabs(rootLimit).map { tabItem(it) }
            parentId == TAB_MORE -> overflowTabs(rootLimit).map { tabItem(it) }
            parentId == TAB_HOME -> homeChildren()
            parentId.startsWith(AutoSourcePages.PREFIX) -> sourcePages.children(parentId, page, pageSize).also { paged = true }
            parentId == TAB_DEVICE -> sourcePages.devicePages().zip(listOf(R.drawable.ic_auto_album, R.drawable.ic_auto_artist)) { page, icon -> page.withIcon(icon) } + listOf(
                browsable(LIB_FOLDERS, getString(Res.string.library_tab_folders)).withIcon(R.drawable.ic_auto_folder),
                browsable(LIB_SONGS, getString(Res.string.library_tab_songs)),
                browsable(LIB_PLAYLISTS, getString(Res.string.library_tab_playlists)),
                favoriteAlbumsItem(),
                favoriteArtistsItem(),
            )
            parentId == TAB_SMART -> listOf(favoritesItem(), favoriteAlbumsItem(), favoriteArtistsItem()) + serverMixItems(getString(Res.string.server_mixes)) +
                mixedPlaylistItems() +
                smartPlaylistItems(getString(Res.string.auto_smart_playlists), withComputed = true)
            parentId == TAB_PODCASTS -> podcastChildren()
            parentId == POD_LATEST || parentId == POD_STARTED || parentId == POD_DOWNLOADED || parentId.startsWith(POD_FEED_PREFIX) ->
                podcastEpisodes(parentId, fresh = true).map { (podcast, episode) ->
                    episodeItem(parentId, podcast, episode, showPodcast = !parentId.startsWith(POD_FEED_PREFIX))
                }
            parentId == TAB_SERVER -> listOfNotNull(
                browsable(SRV_ALBUMS, getString(Res.string.nd_tab_albums), style = GRID),
                browsable(SRV_ARTISTS, getString(Res.string.nd_tab_artists), style = GRID),
                browsable(SRV_ALBUM_ARTISTS, getString(Res.string.lib_album_artists), style = GRID)
                    .takeIf { server()?.listsAlbumArtists == true },
                browsable(SRV_PLAYLISTS, getString(Res.string.nd_tab_playlists), style = LIST),
                favoritesItem(),
                favoriteAlbumsItem(),
                favoriteArtistsItem(),
            )
            parentId == SRV_STARRED -> favoriteAlbums.rows(fresh = page <= 0)
            parentId == STARRED_ARTISTS -> favoriteArtists.rows(fresh = page <= 0)
            parentId == SRV_ALBUMS -> {
                val server = server() ?: return emptyList()
                val (start, count) = if (pageSize > 0 && page >= 0) page * pageSize to pageSize else 0 to SERVER_PAGE_MAX
                paged = true
                server.albums(AlbumSort.Name, start, count.coerceAtMost(SERVER_PAGE_MAX)).map { albumItem(server, it, null) }
            }
            // Whole, in one page: the car builds its A–Z index only from the items it has loaded.
            parentId == SRV_ARTISTS || parentId == SRV_ALBUM_ARTISTS -> {
                paged = true
                val server = server()
                if (server == null || (pageSize > 0 && page > 0)) {
                    emptyList()
                } else {
                    (if (parentId == SRV_ALBUM_ARTISTS) server.albumArtists() else server.artists()).map { artistItem(server, it) }
                }
            }
            parentId == SRV_PLAYLISTS -> server()?.let { server ->
                server.playlists().map { pl ->
                    browsable(
                        SERVER_PLAYLIST_PREFIX + pl.id,
                        pl.name,
                        artUrl = pl.coverId?.let { server.coverUrl(it, ART_SIZE) },
                        style = LIST,
                        playableStyle = LIST,
                    )
                }
            }.orEmpty()
            parentId.startsWith(SERVER_ARTIST_PREFIX) -> server()?.let { server ->
                server.artistAlbums(parentId.removePrefix(SERVER_ARTIST_PREFIX)).map { albumItem(server, it, null) }
            }.orEmpty()
            parentId.startsWith(SERVER_ALBUM_PREFIX) || parentId.startsWith(SERVER_PLAYLIST_PREFIX) ||
                parentId.startsWith(SMART_MIX_PREFIX) -> server()?.let { server ->
                serverSongs(parentId, fresh = true).map { serverSongItem(server, parentId, it, group = null) }
            }.orEmpty()
            parentId == TAB_YOUTUBE -> buildList {
                add(browsable(DISC_HOME, getString(Res.string.discover_for_you)))
                add(browsable(DISC_TRENDING, getString(Res.string.tab_music)))
                if (!graph.guest && graph.engines.ytLoginStatus()) {
                    add(browsable(DISC_ACCOUNT, getString(Res.string.tab_account_library)))
                }
            }
            // The nav links are the app's own (same as the phone's AccountLibraryScreen).
            parentId == DISC_ACCOUNT -> listOf(
                browsable(YT_FEED_PREFIX + "/feed/history", getString(Res.string.account_watch_history)),
                browsable(YT_LIST_PREFIX + "/playlist?list=WL", getString(Res.string.account_watch_later)),
                browsable(YT_LIST_PREFIX + "/playlist?list=LL", getString(Res.string.account_liked_videos)),
                browsable(YT_FEED_PREFIX + "/feed/subscriptions", getString(Res.string.account_subscriptions)),
            ) + feedChildren(graph.engines.extractAccountLibrary())
            parentId == TAB_YTMUSIC -> listOf(
                browsable(YTM_HOME, getString(Res.string.ytmusic_tab_home)),
                browsable(YTM_EXPLORE, getString(Res.string.ytmusic_tab_explore)),
                browsable(YTM_NEW, getString(Res.string.ytmusic_tab_new_releases)),
                browsable(YTM_CHARTS, getString(Res.string.ytmusic_tab_charts)),
            )
            parentId == LIB_PLAYLISTS -> listOf(favoritesItem()) + mixedPlaylistItems() + localPlaylists()
            parentId == LIB_FOLDERS || parentId.startsWith(FOLDER_PREFIX) ->
                folders(parentId) + localSongs(parentId).also { lastLocal = parentId to it }.map { song -> song.toMediaItem(parentId) }
            parentId.startsWith(MIXED_LIST_PREFIX) -> mixedSongItems(parentId, fresh = page <= 0)
            parentId == LIB_SONGS || parentId.startsWith(LOCAL_LIST_PREFIX) ->
                localSongs(parentId).also { lastLocal = parentId to it }
                    .map { song -> song.toMediaItem(parentId) }
            parentId == DISC_TRENDING -> feedChildren(graph.engines.extractTrendingMusicFeed())
            parentId == DISC_HOME -> feedChildren(graph.engines.extractHomeFeed())
            parentId == YTM_HOME -> feedChildren(graph.engines.extractMusicHome())
            parentId == YTM_EXPLORE -> feedChildren(graph.engines.extractMusicExplore())
            parentId == YTM_NEW -> feedChildren(graph.engines.extractMusicNewReleases())
            parentId == YTM_CHARTS -> feedChildren(graph.engines.extractMusicCharts())
            parentId.startsWith(YT_LIST_PREFIX) -> {
                val url = parentId.removePrefix(YT_LIST_PREFIX)
                feedChildren(ytList(url).also { lastYtList = url to it }, listUrl = url)
            }
            parentId.startsWith(YT_FEED_PREFIX) ->
                feedChildren(graph.engines.extractChannelDetail(parentId.removePrefix(YT_FEED_PREFIX)))
            else -> emptyList()
        }
        val shown = if (paged || pageSize <= 0 || page < 0) all else all.drop(page * pageSize).take(pageSize)
        val tab = tabOf(parentId) ?: return shown
        val view = AutoConfig.views(graph.settings)[tab] ?: AutoView.Automatic
        return shown.map { item ->
            if (item.mediaMetadata.isBrowsable == true) rememberTab(item.mediaId, tab)
            item.withView(view)
        }
    }

    @Synchronized
    private fun tabOf(pageId: String): AutoTab? = AutoTab.entries.firstOrNull { tabId(it) == pageId } ?: tabOfPage[pageId]

    @Synchronized
    private fun rememberTab(pageId: String, tab: AutoTab) {
        tabOfPage[pageId] = tab
    }

    /** A page's layout of its own rows, as [view] sets it; [AutoView.Automatic] keeps the page's own. */
    private fun MediaItem.withIcon(@DrawableRes icon: Int): MediaItem =
        buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setArtworkUri(context.drawableUri(icon)).build()).build()

    private fun MediaItem.withView(view: AutoView): MediaItem {
        if (mediaMetadata.isBrowsable != true || view == AutoView.Automatic) return this
        val style = if (view == AutoView.Grid) GRID else LIST
        val extras = Bundle(mediaMetadata.extras ?: Bundle()).apply {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, style)
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, style)
        }
        return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
    }

    suspend fun item(mediaId: String): MediaItem? = when {
        mediaId == ROOT -> rootItem()
        mediaId.startsWith(YT_SONG_PREFIX) -> {
            val videoId = mediaId.removePrefix(YT_SONG_PREFIX)
            ytItem(videoId)?.toMediaItem(groupTitle = null)
        }
        mediaId.startsWith(YT_LIST_SONG_PREFIX) -> {
            val (videoId, listUrl) = parseYtListSongId(mediaId) ?: return null
            ytItem(videoId)?.toMediaItem(groupTitle = null, listUrl = listUrl)
        }
        mediaId.startsWith(LOCAL_SONG_PREFIX) -> {
            val (containerId, rowId) = parseLocalSongId(mediaId) ?: return null
            graph.mediaStore?.findItem(rowId)?.toMediaItem(containerId)
        }
        mediaId.startsWith(MIXED_SONG_PREFIX) -> {
            val (playlistId, index) = parseMixedSongId(mediaId) ?: return null
            mixedContext(playlistId)?.items?.getOrNull(index)?.let { mixedSongItem(playlistId, index, it) }
        }
        mediaId.startsWith(SERVER_SONG_PREFIX) -> {
            val (container, songId) = parseServerSongId(mediaId) ?: return null
            val server = server() ?: return null
            serverSongs(container, fresh = false).firstOrNull { it.id == songId }?.let { serverSongItem(server, container, it, null) }
        }
        mediaId.startsWith(AutoSourcePages.SONG_PREFIX) -> sourcePages.item(mediaId)
        mediaId.startsWith(POD_EPISODE_PREFIX) -> {
            val (container, audioUrl) = parseEpisodeId(mediaId) ?: return null
            podcastEpisodes(container, fresh = false).firstOrNull { it.second.audioUrl == audioUrl }
                ?.let { (podcast, episode) -> episodeItem(container, podcast, episode, showPodcast = !container.startsWith(POD_FEED_PREFIX)) }
        }
        else -> null
    }

    /** The Auto search surface: each source the settings switch on, in their order, its groups titled with the
     *  source's name. A source that fails is left out. */
    suspend fun searchItems(query: String): List<MediaItem> =
        arrangeSearchResults(sourceSearchItems(query) + sourcePages.search(sources.others(), query), query, getString(Res.string.search_top_result))

    /** A search spoken or typed in Auto joins the app's recent searches. */
    suspend fun keepSearch(query: String) = keepRecentSearch(graph.settings, query)

    private suspend fun sourceSearchItems(query: String): List<MediaItem> =
        AutoConfig.searchSources(graph.settings).filter { it.on && sources.offers(it.item) }.flatMap { (source) ->
            try {
                when (source) {
                    VoiceSource.Server -> serverSearchItems(query) + sourcePages.search(sources.otherServers(), query)
                    VoiceSource.Device -> sourcePages.search(listOfNotNull(sources.device()), query)
                    VoiceSource.Podcasts -> podcastSearchItems(query)
                    VoiceSource.YtMusic -> feedChildren(graph.engines.search(query = query), groupPrefix = YOUTUBE)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("auto-search", mapOf("source" to source.key))
                    ?.log(Logger.Level.WARN, "a search source failed, showing the others", e)
                emptyList()
            }
        }

    /** A controller-supplied [MediaItem] (one this tree built — mediaIds round-trip) back as a
     *  facade queue item; null for ids that aren't playable rows. The yt path prefers the
     *  remembered feed item and falls back to the metadata the MediaItem itself carries (the
     *  artworkUri is our wrapped content:// form — unwrap it back to the raw url). */
    suspend fun toPlayableItem(mediaItem: MediaItem): PlayableItem? {
        val id = mediaItem.mediaId
        val ytVideoId = when {
            id.startsWith(YT_SONG_PREFIX) -> id.removePrefix(YT_SONG_PREFIX)
            id.startsWith(YT_LIST_SONG_PREFIX) -> parseYtListSongId(id)?.first
            else -> null
        }
        return when {
            ytVideoId != null -> {
                val videoId = ytVideoId
                ytItem(videoId)?.toYtMedia() ?: PlayableItem.YtMedia(
                    videoId = videoId,
                    title = mediaItem.mediaMetadata.title?.toString(),
                    artist = mediaItem.mediaMetadata.artist?.toString(),
                    thumbnailUrl = mediaItem.mediaMetadata.artworkUri?.let { artworkTarget(context, it) },
                )
            }
            id.startsWith(LOCAL_SONG_PREFIX) -> {
                val (_, rowId) = parseLocalSongId(id) ?: return null
                graph.mediaStore?.findItem(rowId)?.toLocalMedia()
            }
            id.startsWith(MIXED_SONG_PREFIX) -> {
                val (playlistId, index) = parseMixedSongId(id) ?: return null
                mixedContext(playlistId)?.let { songs -> graph.serverRefs.refreshed(songs.items, songs.serverRefs).getOrNull(index) }
            }
            id.startsWith(SERVER_SONG_PREFIX) -> {
                val (container, songId) = parseServerSongId(id) ?: return null
                val server = server() ?: return null
                serverSongs(container, fresh = false).firstOrNull { it.id == songId }?.let { server.playable(listOf(it)).single() }
            }
            id.startsWith(AutoSourcePages.SONG_PREFIX) -> sourcePages.playable(id)
            id.startsWith(POD_EPISODE_PREFIX) -> {
                val (container, audioUrl) = parseEpisodeId(id) ?: return null
                podcastEpisodes(container, fresh = false).firstOrNull { it.second.audioUrl == audioUrl }
                    ?.let { (podcast, episode) -> graph.episodes.fromCopy(episode.toLocalMedia(podcast)) }
            }
            else -> null
        }
    }

    /** The tabs switched on in the settings, in their order, of the sources and features there are now. */
    private fun enabledTabs(): List<String> = AutoConfig.tabs(graph.settings)
        .filter { it.on && sources.offers(it.item) }
        .map { tabId(it.item) }
        .plus(sourcePages.tabs())
        .ifEmpty { listOf(TAB_HOME) }

    /** The root tabs: when the enabled ones outnumber [limit], the last slot becomes More, holding the rest. */
    private fun rootTabs(limit: Int): List<String> {
        val tabs = enabledTabs()
        val max = limit.coerceAtLeast(2)
        return if (tabs.size <= max) tabs else tabs.take(max - 1) + TAB_MORE
    }

    private fun overflowTabs(limit: Int): List<String> {
        val tabs = enabledTabs()
        val max = limit.coerceAtLeast(2)
        return if (tabs.size <= max) emptyList() else tabs.drop(max - 1)
    }

    fun tabId(tab: AutoTab): String = when (tab) {
        AutoTab.Home -> TAB_HOME
        AutoTab.Server -> TAB_SERVER
        AutoTab.Podcasts -> TAB_PODCASTS
        AutoTab.YtMusic -> TAB_YTMUSIC
        AutoTab.YouTube -> TAB_YOUTUBE
        AutoTab.Device -> TAB_DEVICE
        AutoTab.Smart -> TAB_SMART
    }

    private suspend fun tabItem(id: String): MediaItem {
        val tab = AutoTab.entries.firstOrNull { tabId(it) == id } ?: return plainTabItem(id)
        return plainTabItem(id).withIcon(tab.icon(graph.servers.account()?.kind)).withView(AutoConfig.views(graph.settings)[tab] ?: AutoView.Automatic)
    }

    private suspend fun plainTabItem(id: String): MediaItem = sourcePages.tab(id) ?: when (id) {
        TAB_HOME -> browsable(id, getString(Res.string.tab_home), style = GRID, playableStyle = LIST)
        TAB_SERVER -> browsable(id, getString(Res.string.section_server))
        TAB_PODCASTS -> browsable(id, getString(Res.string.section_podcasts), style = LIST, playableStyle = LIST)
        TAB_YTMUSIC -> browsable(id, getString(Res.string.section_yt_music))
        TAB_YOUTUBE -> browsable(id, getString(Res.string.source_youtube))
        TAB_DEVICE -> browsable(id, getString(Res.string.source_local))
        TAB_SMART -> browsable(id, getString(Res.string.auto_tab_smart), style = LIST, playableStyle = LIST)
        else -> browsable(TAB_MORE, getString(Res.string.shell_more), style = LIST)
    }

    fun rootChildCount(limit: Int): Int = rootTabs(limit).size

    // ---- podcasts ----

    suspend fun podcastChildCount(): Int {
        val followed = podcasts?.subscriptionsNow().orEmpty().size.let { if (it == 0) 0 else it + 1 }
        return followed + (if (graph.downloadedEpisodes().isEmpty()) 0 else 1) + (if (anyStarted()) 1 else 0)
    }

    private suspend fun podcastChildren(): List<MediaItem> {
        val subscriptions = podcasts?.subscriptionsNow().orEmpty()
        val downloaded = listOfNotNull(startedEpisodesItem(), downloadedEpisodesItem())
        if (subscriptions.isEmpty()) return downloaded
        val group = getString(Res.string.section_podcasts)
        return downloaded + listOf(browsable(POD_LATEST, getString(Res.string.podcast_latest), style = LIST, playableStyle = LIST)) +
            subscriptions.map { podcastItem(it, group) }
    }

    private suspend fun anyStarted(): Boolean = podcasts?.progress?.first().orEmpty().values.any { !it.played && it.positionMs > 0 }

    /** The page of the episodes left halfway, null without any; feeds slow to answer, or out of reach, leave its count out. */
    private suspend fun startedEpisodesItem(): MediaItem? {
        val podcasts = podcasts ?: return null
        if (!anyStarted()) return null
        val started = try {
            withTimeoutOrNull(STARTED_WAIT_MS) { graph.startedEpisodes(podcasts).size }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("auto-podcasts")?.log(Logger.Level.WARN, "the episodes left halfway could not be counted", e)
            null
        }
        if (started == 0) return null
        val episodes = started?.let { getPluralString(Res.plurals.auto_downloaded_episodes, it, it) }
        return browsable(POD_STARTED, getString(Res.string.library_extra_in_progress), subtitle = episodes, style = LIST, playableStyle = LIST)
            .withIcon(R.drawable.ic_auto_started)
    }

    /** The downloaded episodes' page, which opens without the network; null without any. */
    private suspend fun downloadedEpisodesItem(): MediaItem? {
        val count = graph.downloadedEpisodes().size
        if (podcasts == null || count == 0) return null
        val episodes = getPluralString(Res.plurals.auto_downloaded_episodes, count, count)
        return browsable(POD_DOWNLOADED, getString(Res.string.library_extra_downloaded), subtitle = episodes, style = LIST, playableStyle = LIST)
            .withIcon(R.drawable.ic_auto_downloaded)
    }

    private suspend fun podcastSearchItems(query: String): List<MediaItem> {
        val words = query.trim()
        if (words.isEmpty()) return emptyList()
        val group = getString(Res.string.section_podcasts)
        val podcasts = podcasts ?: return emptyList()
        val episodes = graph.downloadedEpisodes()
            .filter { (_, episode) -> episode.title.contains(words, ignoreCase = true) }
            .map { (podcast, episode) -> episodeItem(POD_DOWNLOADED, podcast, episode, showPodcast = true, group = group) }
        return episodes + podcasts.subscriptionsNow()
            .filter { it.title.contains(words, ignoreCase = true) || it.author.contains(words, ignoreCase = true) }
            .map { podcastItem(it, group) }
    }

    private fun podcastItem(podcast: Podcast, group: String?): MediaItem = browsable(
        POD_FEED_PREFIX + podcast.feedUrl,
        podcast.title,
        subtitle = podcast.author.ifEmpty { null },
        artUrl = podcast.imageUrl,
        group = group,
        style = LIST,
        playableStyle = LIST,
        mediaType = MediaMetadata.MEDIA_TYPE_PODCAST,
    )

    /** The episodes of a subscription, of Latest or the downloaded ones ([container]); the first two from the last time browsed unless
     *  [fresh] or it is no longer remembered. */
    private suspend fun podcastEpisodes(container: String, fresh: Boolean): List<Pair<Podcast, Episode>> {
        if (container == POD_DOWNLOADED) return if (podcasts == null) emptyList() else graph.downloadedEpisodes()
        if (!fresh) synchronized(this) { podcastLists[container] }?.let { return it }
        val podcasts = podcasts ?: return emptyList()
        val episodes = if (container == POD_LATEST) {
            graph.latestEpisodes(podcasts)
        } else if (container == POD_STARTED) {
            graph.startedEpisodes(podcasts)
        } else {
            val url = container.removePrefix(POD_FEED_PREFIX)
            try {
                graph.episodesOf(podcasts, url, PODCAST_FEED_MAX)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val title = podcasts.subscriptionsNow().firstOrNull { it.feedUrl == url }?.title
                graph.logger?.fork("auto-podcasts")?.log(Logger.Level.WARN, "the feed of the podcast \"$title\" could not be read", e)
                throw e
            }
        }
        synchronized(this) { podcastLists[container] = episodes }
        return episodes
    }

    /** The queue a tap on [audioUrl] in [container] plays — that episode and the older ones after it, like the
     *  phone's podcast screen — or null when it is no longer in the list. */
    suspend fun podcastQueue(container: String, audioUrl: String): List<Pair<Podcast, Episode>>? {
        val episodes = podcastEpisodes(container, fresh = false)
        val index = episodes.indexOfFirst { it.second.audioUrl == audioUrl }.takeIf { it >= 0 } ?: return null
        return episodes.drop(index).take(PODCAST_QUEUE_MAX)
    }

    @OptIn(UnstableApi::class)
    private fun episodeItem(container: String, podcast: Podcast, episode: Episode, showPodcast: Boolean, group: String? = null): MediaItem {
        val state = podcasts?.stateOf(episode.audioUrl)
        val duration = episode.durationMs
        val extras = styleExtras(group, style = null).apply {
            when {
                state?.played == true -> putInt(MediaConstants.EXTRAS_KEY_COMPLETION_STATUS, MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED)
                state != null && state.positionMs > 0 -> {
                    putInt(MediaConstants.EXTRAS_KEY_COMPLETION_STATUS, MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED)
                    if (duration != null && duration > 0) {
                        putDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE, (state.positionMs.toDouble() / duration).coerceIn(0.0, 1.0))
                    }
                }
                else -> putInt(MediaConstants.EXTRAS_KEY_COMPLETION_STATUS, MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED)
            }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(episode.title)
            .setArtist(if (showPodcast) podcast.title else podcast.author.ifEmpty { podcast.title })
            .setAlbumTitle(podcast.title)
            .setDurationMs(duration)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(extras)
        (episode.imageUrl ?: podcast.imageUrl)?.let { metadata.setArtworkUri(artworkContentUri(context, it)) }
        return MediaItem.Builder()
            .setMediaId(POD_EPISODE_PREFIX + Uri.encode(container) + "/" + Uri.encode(episode.audioUrl))
            .setMediaMetadata(metadata.build())
            .build()
    }

    /** "pep:<container>/<audioUrl>", both parts encoded → container + episode audio url; the container is the
     *  play context. */
    private fun Episode.toLocalMedia(podcast: Podcast) = PlayableItem.LocalMedia(
        uri = audioUrl,
        title = title,
        artist = podcast.title,
        album = podcast.author.ifEmpty { null },
        thumbnailUrl = imageUrl ?: podcast.imageUrl,
        durationMs = durationMs,
    )

    fun parseEpisodeId(mediaId: String): Pair<String, String>? {
        val body = mediaId.removePrefix(POD_EPISODE_PREFIX)
        val slash = body.indexOf('/')
        if (slash <= 0) return null
        return Uri.decode(body.substring(0, slash)) to Uri.decode(body.substring(slash + 1))
    }

    // ---- music server ----

    /** The signed-in server and the song id behind [item] when it streams from that server. */
    fun serverSongOf(item: PlayableItem?): Pair<MusicServer, String>? {
        val media = item as? PlayableItem.LocalMedia ?: return null
        val server = server() ?: return null
        return server.songIdOf(media.uri)?.let { server to it }
    }

    /** The signed-in server, rebuilt when the account changes; null when signed out or switched off. */
    @Synchronized
    private fun server(): MusicServer? {
        val account = sources.server() ?: return null.also { cachedServer = null }
        cachedServer?.takeIf { it.account == account }?.let { return it }
        if (cachedServer?.account?.id != account.id) serverLists.clear()
        return graph.servers.create(account).also { cachedServer = it }
    }

    /** The Home shelves the settings switch on, loaded together; one that fails is left out, and when none has
     *  anything the YT Music home stands in. */
    private suspend fun homeChildren(): List<MediaItem> = coroutineScope {
        val sections = AutoConfig.homeSections(graph.settings).filter { it.on && sources.offers(it.item) }.map { it.item }
        val shelves = sections.map { section ->
            async {
                try {
                    homeSection(section)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    graph.logger?.fork("auto-home", mapOf("section" to section.key))
                        ?.log(Logger.Level.WARN, "an Auto Home shelf failed to load, leaving it out", e)
                    emptyList()
                }
            }
        }.awaitAll().flatten()
        shelves.ifEmpty { musicHomeOrNotice() }
    }

    private suspend fun musicHomeOrNotice(): List<MediaItem> {
        if (!sources.offers(AutoTab.YtMusic)) return listOf(homeUnavailableItem())
        val home = try {
            feedChildren(graph.engines.extractMusicHome())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("auto-home")?.log(Logger.Level.WARN, "the YT Music home standing in for Auto's Home failed to load", e)
            emptyList()
        }
        return home.ifEmpty { listOf(homeUnavailableItem()) }
    }

    /** Neither browsable nor playable: says why Auto's Home is empty. */
    private suspend fun homeUnavailableItem(): MediaItem = MediaItem.Builder()
        .setMediaId(HOME_UNAVAILABLE_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(getString(Res.string.auto_home_unavailable))
                .setArtist(getString(Res.string.auto_home_unavailable_hint))
                .setIsBrowsable(false)
                .setIsPlayable(false)
                .build(),
        )
        .build()

    private suspend fun homeSection(section: AutoHomeSection): List<MediaItem> = when (section) {
        AutoHomeSection.ServerRecent -> serverAlbumShelf(AlbumSort.Recent, Res.string.nd_sort_recent)
        AutoHomeSection.ServerMostPlayed -> serverAlbumShelf(AlbumSort.MostPlayed, Res.string.nd_sort_most_played)
        AutoHomeSection.ServerRandom -> serverAlbumShelf(AlbumSort.Random, Res.string.nd_sort_random)
        AutoHomeSection.ServerMixes -> serverMixItems(getString(Res.string.server_mixes))
        AutoHomeSection.YtForYou ->
            feedChildren(graph.engines.extractHomeFeed(), group = getString(Res.string.auto_home_for_you)).take(HOME_FOR_YOU_SIZE)
        AutoHomeSection.SmartPlaylists -> smartPlaylistItems(getString(Res.string.auto_smart_playlists), withComputed = false)
        AutoHomeSection.RecentPlay -> listOf(
            browsable(
                LOCAL_LIST_PREFIX + LIST_RECENT,
                getString(Res.string.playlist_recent_play),
                group = getString(Res.string.section_library),
                style = LIST,
            ),
        )
        AutoHomeSection.YtMusicHome -> feedChildren(graph.engines.extractMusicHome())
    }

    private suspend fun serverAlbumShelf(sort: AlbumSort, title: StringResource): List<MediaItem> {
        val server = server()?.takeIf { sort in it.albumSorts } ?: return emptyList()
        val group = getString(title)
        return server.albums(sort, 0, HOME_SHELF_SIZE).map { albumItem(server, it, group) }
    }

    /**
     * The server's mixes, each pictured by an album it draws from (Android Auto shows a blank triangle for none);
     * with a server song playing, a radio from it comes first, pictured by that song.
     */
    private suspend fun serverMixItems(group: String): List<MediaItem> {
        val server = server() ?: return emptyList()
        val current = graph.player.queue.value.currentItem
        val seed = serverSongOf(current)?.second
        val radio = seed?.let {
            browsable(
                SMART_MIX_PREFIX + SmartMix.Radio.name + RADIO_SEED + it,
                getString(SmartMix.Radio.title),
                artUrl = (current as? PlayableItem.LocalMedia)?.thumbnailUrl,
                group = group,
                style = LIST,
                playableStyle = LIST,
            )
        }
        val hearts = graph.marks.hearts().first()
        val mixes = SmartMix.entries.filter { it != SmartMix.Radio && server.offers(it, hearts) }
        val covers = coroutineScope { mixes.map { async { mixCover(server, it) } }.awaitAll() }
        return listOfNotNull(radio) + mixes.zip(covers) { mix, cover ->
            browsable(SMART_MIX_PREFIX + mix.name, getString(mix.title), artUrl = cover, group = group, style = LIST, playableStyle = LIST)
        }
    }

    /** A cover from the albums [mix] picks its songs from; null when the server has none or fails to list them. */
    private suspend fun mixCover(server: MusicServer, mix: SmartMix): String? {
        val sort = mix.needs ?: return null
        val offset = if (mix == SmartMix.Rediscover) MIX_REDISCOVER_OFFSET else 0
        val coverId = try {
            val song = if (mix == SmartMix.Favorites && server.listsFavoriteSongs) server.songs(SongSort.Recent, LibraryFilter(starred = true), 0, 1).firstOrNull() else null
            song?.coverId ?: if (sort in server.albumSorts) server.albums(sort, offset, 1).firstOrNull()?.coverId else null
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            graph.logger?.fork("auto-mix-cover", mapOf("mix" to mix.name))
                ?.log(Logger.Level.WARN, "a mix cover failed to load, showing the mix without one", e)
            null
        }
        return coverId?.let { server.coverUrl(it, ART_SIZE) }
    }

    /** The phone's smart playlists, and with [withComputed] the Recent-play and Top-tracks lists after them. */
    private suspend fun smartPlaylistItems(group: String, withComputed: Boolean): List<MediaItem> {
        val smart = smartPlaylistNames(graph).map { (id, name) ->
            browsable(MIXED_LIST_PREFIX + id, name, group = group, style = LIST, playableStyle = LIST)
        }
        if (!withComputed || graph.mediaStore == null) return smart
        return smart + listOf(LIST_RECENT to Res.string.playlist_recent_play, LIST_TOP to Res.string.playlist_top_tracks).map { (list, title) ->
            browsable(LOCAL_LIST_PREFIX + list, getString(title), group = group, style = LIST, playableStyle = LIST)
        }
    }

    private suspend fun serverSearchItems(query: String): List<MediaItem> {
        val server = server() ?: return emptyList()
        val found = server.search(query)
        val container = SERVER_SEARCH_PREFIX + query
        synchronized(this) { serverLists[container] = found.songs }
        val name = server.account.kind.label
        val songs = sourceGroup(name, getString(Res.string.nd_songs))
        val albums = sourceGroup(name, getString(Res.string.nd_tab_albums))
        val artists = sourceGroup(name, getString(Res.string.nd_tab_artists))
        return found.songs.map { serverSongItem(server, container, it, songs) } +
            found.albums.map { albumItem(server, it, albums) } +
            found.artists.map { artist ->
                browsable(
                    SERVER_ARTIST_PREFIX + artist.id,
                    artist.name,
                    artUrl = artist.coverId?.let { server.coverUrl(it, ART_SIZE) },
                    group = artists,
                    style = GRID,
                )
            }
    }

    /** The songs of a server album, playlist or search ([container]), from the last time it was browsed unless
     *  [fresh] or it is no longer remembered. */
    private suspend fun serverSongs(container: String, fresh: Boolean): List<ServerSong> {
        if (!fresh) synchronized(this) { serverLists[container] }?.let { return it }
        val server = server() ?: return emptyList()
        val songs = when {
            container.startsWith(SERVER_ALBUM_PREFIX) -> server.albumSongs(container.removePrefix(SERVER_ALBUM_PREFIX))
            container.startsWith(SERVER_PLAYLIST_PREFIX) -> server.playlistSongs(container.removePrefix(SERVER_PLAYLIST_PREFIX))
            container.startsWith(SERVER_SEARCH_PREFIX) -> server.search(container.removePrefix(SERVER_SEARCH_PREFIX)).songs
            container.startsWith(SMART_MIX_PREFIX) -> {
                val mix = container.removePrefix(SMART_MIX_PREFIX)
                val seed = mix.substringAfter(RADIO_SEED, "").ifEmpty { null }
                SmartMix.entries.firstOrNull { it.name == mix.substringBefore(RADIO_SEED) }?.let { server.mixSongs(it, graph.marks, seed) }.orEmpty()
            }
            else -> emptyList()
        }
        synchronized(this) { serverLists[container] = songs }
        return songs
    }

    /** The queue a tap on [songId] in [container] plays — the whole list from that song — or null when the
     *  server is gone or the song no longer in the list. */
    suspend fun serverQueue(container: String, songId: String): Pair<List<PlayableItem.LocalMedia>, Int>? {
        val server = server() ?: return null
        val songs = serverSongs(container, fresh = false)
        val index = songs.indexOfFirst { it.id == songId }.takeIf { it >= 0 } ?: return null
        return ServerOffline.queue(server, songs, index, graph.downloads)
    }

    /** The songs behind a source page's song and where it is in them, null when it is no longer there. */
    suspend fun sourceQueue(mediaId: String): Pair<List<CanonicalTrack>, Int>? = sourcePages.queue(mediaId)

    private fun sourceSongItem(id: String, track: CanonicalTrack, group: String?): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(listOfNotNull(track.artists.firstOrNull()?.name, track.album?.title).joinToString(" · ").ifEmpty { null })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(styleExtras(group = group, style = null))
        track.artworkUrl?.let { metadata.setArtworkUri(artworkContentUri(context, it)) }
        return MediaItem.Builder().setMediaId(id).setMediaMetadata(metadata.build()).build()
    }

    private suspend fun albumItem(server: MusicServer, album: ServerAlbum, group: String?): MediaItem = browsable(
        SERVER_ALBUM_PREFIX + album.id,
        album.name,
        subtitle = album.artist,
        artUrl = album.coverId?.let { server.coverUrl(it, ART_SIZE) },
        group = group,
        style = LIST,
        playableStyle = LIST,
    )

    private suspend fun serverSongItem(server: MusicServer, container: String, song: ServerSong, group: String?): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(listOfNotNull(song.artist, song.album).joinToString(" · ").ifEmpty { null })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(styleExtras(group = group, style = null))
        song.coverId?.let { metadata.setArtworkUri(artworkContentUri(context, server.coverUrl(it, ART_SIZE))) }
        return MediaItem.Builder()
            .setMediaId(SERVER_SONG_PREFIX + Uri.encode(container) + "/" + Uri.encode(song.id))
            .setMediaMetadata(metadata.build())
            .build()
    }

    /** "ssong:<container>/<songId>", both parts encoded → container + song id; the container is the play context. */
    fun parseServerSongId(mediaId: String): Pair<String, String>? {
        val body = mediaId.removePrefix(SERVER_SONG_PREFIX)
        val slash = body.indexOf('/')
        if (slash <= 0) return null
        return Uri.decode(body.substring(0, slash)) to Uri.decode(body.substring(slash + 1))
    }

    // ---- mixed playlists ----

    private suspend fun mixedPlaylistItems(): List<MediaItem> {
        val store = graph.mixedPlaylists ?: return emptyList()
        val group = getString(Res.string.mixed_playlist_label)
        return store.playlists().map { playlist ->
            browsable(MIXED_LIST_PREFIX + playlist.id, playlist.name, artUrl = playlist.thumbnailUrl, group = group, style = LIST, playableStyle = LIST)
        }
    }

    /** The songs with a heart of every source, listed as a mixed playlist is. */
    private suspend fun favoritesItem(): MediaItem =
        browsable(MIXED_LIST_PREFIX + FAVORITES_ID, getString(Res.string.quick_mix_starred), style = LIST, playableStyle = LIST)

    private suspend fun favoriteArtistsItem(): MediaItem = browsable(STARRED_ARTISTS, getString(Res.string.home_favorite_artists), style = GRID)

    private suspend fun artistItem(server: MusicServer, artist: ServerArtist): MediaItem =
        browsable(SERVER_ARTIST_PREFIX + artist.id, artist.name, artUrl = artist.coverId?.let { server.coverUrl(it, ART_SIZE) }, style = GRID)

    private suspend fun favoriteAlbumsItem(): MediaItem = browsable(SRV_STARRED, getString(Res.string.auto_favorite_albums), style = GRID)

    private suspend fun mixedSongItems(containerId: String, fresh: Boolean): List<MediaItem> {
        val id = containerId.removePrefix(MIXED_LIST_PREFIX).toLongOrNull() ?: return emptyList()
        val songs = mixedContext(id, fresh) ?: return emptyList()
        return songs.items.mapIndexed { index, item -> mixedSongItem(id, index, item) }
    }

    private fun mixedSongItem(playlistId: Long, index: Int, item: PlayableItem): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(item.displayTitle)
            .setArtist(item.displaySubtitle)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(styleExtras(group = null, style = null))
        item.displayThumbnailUrl?.let { metadata.setArtworkUri(artworkContentUri(context, it)) }
        return MediaItem.Builder()
            .setMediaId("$MIXED_SONG_PREFIX$playlistId/$index")
            .setMediaMetadata(metadata.build())
            .build()
    }

    /** A mixed playlist's songs, as a tap on one of them plays them; the favorites and smart playlists as last listed unless [fresh]. */
    suspend fun mixedContext(playlistId: Long, fresh: Boolean = false): MixedPlaylistSongs? {
        if (playlistId != FAVORITES_ID && !isSmartPlaylistId(playlistId)) return graph.mixedPlaylists?.load(playlistId)
        lastPicked?.takeIf { !fresh && it.first == playlistId }?.let { return it.second }
        val songs = if (playlistId == FAVORITES_ID) favoriteList(graph) else smartPlaylistSongs(graph, playlistId)
        return songs?.also { lastPicked = playlistId to it }
    }

    /** "msong:<playlistId>/<index>" → playlist id + the song's index in it. */
    fun parseMixedSongId(mediaId: String): Pair<Long, Int>? {
        val body = mediaId.removePrefix(MIXED_SONG_PREFIX)
        val id = body.substringBefore('/').toLongOrNull() ?: return null
        val index = body.substringAfter('/', "").toIntOrNull() ?: return null
        return id to index
    }

    // ---- local ----

    private suspend fun localPlaylists(): List<MediaItem> {
        val store = graph.mediaStore ?: return emptyList()
        val computed = listOf(
            browsable(
                LOCAL_LIST_PREFIX + LIST_RECENT,
                getString(Res.string.playlist_recent_play),
                group = getString(Res.string.library_tab_playlists),
            ),
            browsable(
                LOCAL_LIST_PREFIX + LIST_TOP,
                getString(Res.string.playlist_top_tracks),
                group = getString(Res.string.library_tab_playlists),
            ),
        )
        val smart = smartPlaylistItems(getString(Res.string.auto_smart_playlists), withComputed = false)
        val user = store.playlists().map { pl ->
            browsable(LOCAL_LIST_PREFIX + pl.id, pl.name, group = getString(Res.string.library_tab_playlists))
        }
        return computed + smart + user
    }

    /** The folders inside [containerId], the scanned ones at the top; one left out of the library is left out here too. */
    private suspend fun folders(containerId: String): List<MediaItem> =
        graph.mediaStore?.childBuckets(folderId(containerId)).orEmpty().filter { !it.excluded }.sortedBy { nameOf(it).lowercase() }
            .map { browsable(FOLDER_PREFIX + it.id, nameOf(it)).withIcon(R.drawable.ic_auto_folder) }

    private fun nameOf(folder: MediaStoreBucket): String = folder.aliasName?.takeIf(String::isNotBlank) ?: folder.name

    private fun folderId(containerId: String): Long? = containerId.removePrefix(FOLDER_PREFIX).toLongOrNull()

    private suspend fun localSongs(containerId: String): List<MediaStoreItem> {
        val store = graph.mediaStore ?: return emptyList()
        if (containerId == LIB_FOLDERS || containerId.startsWith(FOLDER_PREFIX)) {
            return store.itemsInBucket(folderId(containerId)).sortedBy { it.title.lowercase() }
        }
        val list = containerId.removePrefix(LOCAL_LIST_PREFIX)
        return when (list) {
            LIB_SONGS -> store.allItems()
            LIST_RECENT, LIST_TOP -> {
                val history = graph.playHistory ?: return emptyList()
                val codes = if (list == LIST_RECENT) history.localRecent() else history.localTopChart()
                mediaItemsByPlayHistoryCodes(store.allItems(), codes)
            }
            else -> list.toLongOrNull()?.let { id -> store.playlistItemDetails(id).map { it.mediaItem } }.orEmpty()
        }
    }

    private fun MediaStoreItem.toMediaItem(containerId: String, group: String? = null): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(listOfNotNull(artist, album).joinToString(" · ").ifEmpty { null })
            .setIsBrowsable(false)
            .setIsPlayable(true)
        metadata.setArtworkUri(artworkContentUri(context, localArtUrl(this)))
        return MediaItem.Builder()
            .setMediaId("$LOCAL_SONG_PREFIX$containerId/$id")
            .setMediaMetadata(metadata.setExtras(styleExtras(group = group, style = null)).build())
            .build()
    }

    /** "song:<containerId>/<rowId>" → containerId + rowId; the container is the play context. */
    fun parseLocalSongId(mediaId: String): Pair<String, Long>? {
        val body = mediaId.removePrefix(LOCAL_SONG_PREFIX)
        val rowId = body.substringAfterLast('/').toLongOrNull() ?: return null
        return body.substringBeforeLast('/') to rowId
    }

    /** "ytlistsong:<videoId>/<list app link>" → videoId + link; the list is the play context. */
    fun parseYtListSongId(mediaId: String): Pair<String, String>? {
        val body = mediaId.removePrefix(YT_LIST_SONG_PREFIX)
        val slash = body.indexOf('/')
        if (slash <= 0) return null
        return body.substring(0, slash) to body.substring(slash + 1)
    }

    // ---- engine feeds ----

    /** Shelves flattened into one list: videos playable, playlists/albums browsable, each tagged
     *  with its shelf title as a group heading; channels and nav tags have no Auto surface. */
    private fun feedChildren(
        feed: YtFeedPage,
        listUrl: String? = null,
        group: String? = null,
        groupPrefix: String? = null,
    ): List<MediaItem> = feed.sections.flatMap { section ->
        val group = group ?: section.header?.title.let { title -> if (groupPrefix == null) title else sourceGroup(groupPrefix, title) }
        section.items.mapNotNull { item ->
            when (item.kind) {
                YtFeedItem.KIND_VIDEO -> {
                    remember(item)
                    item.toMediaItem(group, listUrl)
                }
                YtFeedItem.KIND_PLAYLIST -> item.url?.let { url ->
                    browsable(
                        YT_LIST_PREFIX + url,
                        item.title,
                        subtitle = item.subtitleLine1,
                        artUrl = item.thumbs.lastOrNull()?.url,
                        group = group,
                        style = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM,
                    )
                }
                else -> null
            }
        }
    }

    @Synchronized
    private fun remember(item: YtFeedItem) {
        ytItems[item.id] = item
    }

    private fun YtFeedItem.toMediaItem(groupTitle: String?, listUrl: String? = null): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(channelTitle)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(styleExtras(group = groupTitle, style = null))
        // The stable mqdefault url derived from the video id, NOT a feed thumb url — those carry
        // rotating signature params and expire inside long-lived browse/session uris.
        metadata.setArtworkUri(artworkContentUri(context, youtubeThumbUrl(id)))
        return MediaItem.Builder()
            .setMediaId(if (listUrl == null) YT_SONG_PREFIX + id else "$YT_LIST_SONG_PREFIX$id/$listUrl")
            .setMediaMetadata(metadata.build())
            .build()
    }

    // ---- item builders ----

    private fun browsable(
        id: String,
        title: String,
        subtitle: String? = null,
        artUrl: String? = null,
        group: String? = null,
        style: Int? = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_CATEGORY_LIST_ITEM,
        playableStyle: Int? = null,
        mediaType: Int? = null,
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(subtitle)
            .setMediaType(mediaType)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setExtras(styleExtras(group, style, playableStyle))
        artUrl?.let { metadata.setArtworkUri(artworkContentUri(context, it)) }
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata.build())
            .build()
    }

    private fun sourceGroup(source: String, title: String?): String = listOfNotNull(source, title).joinToString(" · ")

    private fun styleExtras(group: String?, style: Int?, playableStyle: Int? = null): Bundle = Bundle().apply {
        group?.let { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, it) }
        style?.let { putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, it) }
        playableStyle?.let { putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, it) }
    }

    companion object {
        const val ROOT = "root"

        /** Built without the graph: the root query is answered before the graph exists. */
        val ROOT_ITEM: MediaItem = MediaItem.Builder()
            .setMediaId(ROOT)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("Sonora")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setExtras(Bundle())
                    .build(),
            )
            .build()

        const val TAB_HOME = "tab_home"
        const val TAB_SERVER = "tab_server"
        const val TAB_DEVICE = "tab_library"
        const val TAB_YOUTUBE = "tab_discover"
        const val TAB_SMART = "tab_smart"
        const val TAB_MORE = "tab_more"
        const val TAB_YTMUSIC = "tab_ytmusic"
        const val TAB_PODCASTS = "tab_podcasts"
        const val POD_LATEST = "pod_latest"
        const val POD_STARTED = "pod_started"
        const val POD_DOWNLOADED = "pod_downloaded"

        /** The item Auto's Home shows when none of its shelves could load. */
        const val HOME_UNAVAILABLE_ID = "info:home_unavailable"

        /** Most root children Android Auto shows as tabs when the root hints don't say. */
        const val DEFAULT_ROOT_LIMIT = 4

        /** Browsable subscribed podcast: `pod:<feed url, verbatim>`. */
        const val POD_FEED_PREFIX = "pod:"

        /** Playable podcast episode: `pep:<container>/<audio url>`, both encoded — the container is the play context. */
        const val POD_EPISODE_PREFIX = "pep:"
        const val LIB_FOLDERS = "lib_folders"

        /** A folder of the device's library, by its id. */
        const val FOLDER_PREFIX = "folder:"
        const val LIB_SONGS = "lib_songs"

        /** A local list holding the device songs a search found: `list:search:<query>`. */
        const val LIB_PLAYLISTS = "lib_playlists"
        const val DISC_TRENDING = "disc_trending"
        const val DISC_HOME = "disc_home"
        const val DISC_ACCOUNT = "disc_account"
        const val YTM_HOME = "ytm_home"
        const val YTM_EXPLORE = "ytm_explore"
        const val YTM_NEW = "ytm_new"
        const val YTM_CHARTS = "ytm_charts"
        const val SRV_ALBUMS = "srv_albums"
        const val SRV_ARTISTS = "srv_artists"
        const val SRV_ALBUM_ARTISTS = "srv_album_artists"
        const val SRV_PLAYLISTS = "srv_playlists"
        const val SRV_STARRED = "srv_starred"
        const val STARRED_ARTISTS = "starred_artists"

        /** Browsable server album / artist / playlist: `sal:<id>`, `sar:<id>`, `spl:<id>`. */
        const val SERVER_ALBUM_PREFIX = "sal:"
        const val SERVER_ARTIST_PREFIX = "sar:"
        const val SERVER_PLAYLIST_PREFIX = "spl:"

        /** Browsable server mix: `smix:<SmartMix name>`; also the play context of its songs. */
        const val SMART_MIX_PREFIX = "smix:"

        /** In place of a mixed playlist's id: the favorites of every source. */
        private const val FAVORITES_ID = -1L

        /** Browsable mixed playlist: `mixed:<id>`. */
        const val MIXED_LIST_PREFIX = "mixed:"

        /** A mixed playlist's song: `msong:<playlistId>/<index>`. */
        const val MIXED_SONG_PREFIX = "msong:"
        private const val MIX_REDISCOVER_OFFSET = 12

        /** Between a radio mix and the song it grows from: `smix:Radio@<songId>`. */
        private const val RADIO_SEED = "@"

        /** The play context of a server search's songs: `ssearch:<query>`. */
        const val SERVER_SEARCH_PREFIX = "ssearch:"

        /** Playable server song: `ssong:<container>/<songId>`, both encoded — the container is the play context. */
        const val SERVER_SONG_PREFIX = "ssong:"

        /** Playable YouTube video: `yt:<videoId>`. */
        const val YT_SONG_PREFIX = "yt:"

        /** Playable YouTube video inside an engine playlist: `ytlistsong:<videoId>/<list app link>` —
         *  the list is the play context. */
        const val YT_LIST_SONG_PREFIX = "ytlistsong:"

        /** Browsable engine playlist/album: `ytlist:<engine app link, verbatim>`. */
        const val YT_LIST_PREFIX = "ytlist:"

        /** Browsable engine feed page (`/feed/…` app link, verbatim): `ytfeed:<link>`. */
        const val YT_FEED_PREFIX = "ytfeed:"

        /** Playable local song: `song:<containerId>/<rowId>` — the container is the play context. */
        const val LOCAL_SONG_PREFIX = "song:"

        /** Browsable local list: `list:<playlistId | recent | top>`. */
        const val LOCAL_LIST_PREFIX = "list:"

        const val LIST_RECENT = "recent"
        const val LIST_TOP = "top"

        private const val YT_CACHE_MAX = 1000
        private const val SEARCH_MAX = 50
        private const val YOUTUBE = "YouTube"
        private const val SERVER_LISTS_MAX = 8
        private const val TAB_OF_PAGE_MAX = 500
        private const val SERVER_PAGE_MAX = 500
        private const val HOME_SHELF_SIZE = 12
        private const val HOME_FOR_YOU_SIZE = 15
        private const val PODCAST_QUEUE_MAX = 50
        private const val STARTED_WAIT_MS = 4_000L
        private const val PODCAST_FEED_MAX = 200
        private const val ART_SIZE = 512
        private const val GRID = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
        private const val LIST = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
    }
}
