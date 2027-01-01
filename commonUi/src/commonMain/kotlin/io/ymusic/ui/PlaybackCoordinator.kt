package io.ymusic.ui

import io.ymusic.download.DownloadState
import io.ymusic.download.DownloadTask
import io.ymusic.download.youtubeVideoId
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.YtThumb
import io.ymusic.dynamicengine.yt.musicSearch
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackConfig
import io.ymusic.player.PlaybackState
import io.ymusic.player.PlaybackStatus
import io.ymusic.player.Player
import io.ymusic.player.PlayerError
import io.ymusic.player.QueueOrigin
import io.ymusic.player.QueueSource
import io.ymusic.player.QueueState
import io.ymusic.player.isEnded
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.playhistory.PlayAgainSession
import io.ymusic.ui.server.AutoDj
import io.ymusic.ui.server.ServerScrobbler
import kmpcommon.log.Logger
import kmpcommon.log.info
import kmpcommon.uri.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import projectcommon.error.TechnicalException
import kotlin.time.TimeSource

/**
 * UI-side playback glue over the [Player] facade. Every queue item is self-describing — a
 * [PlayableItem.LocalMedia] / [PlayableItem.YtMedia] carries its own id + display metadata — so the
 * coordinator holds NO side map: Now Playing reads the item's `display*` accessors straight off the
 * item. Watch-time ranking (when [AppGraph.playHistory] is set) credits elapsed play while Prepared.
 * Queues that keep growing (a video's radio, a playlist past its loaded page) carry a
 * [NextQueueSource].
 */
class PlaybackCoordinator(
    internal val graph: AppGraph,
    private val scope: CoroutineScope,
) {
    val player: Player get() = graph.player

    private val log = graph.logger?.fork("player")
    private val playHistory = graph.playHistory
    private val mediaStore = graph.mediaStore

    /** Extends a queue that would end with songs like its last one. */
    val autoDj = AutoDj(graph, scope, log)

    private val queueKeeper = io.sonora.core.playback.QueueKeeper(player, graph.settings, graph.engines, scope, log)

    private val streamRecovery = io.ymusic.ui.server.StreamRecovery(player, autoDj.server, scope, log)

    private val unplayableSkip = UnplayableSkip(player, graph.settings, autoDj.server, scope, log)

    /** The queue kept on the music server, for any of the user's devices to pick up. */
    val serverQueue = io.ymusic.ui.server.ServerQueueSync(player, graph.settings, autoDj.server, scope, log)

    private val scrobbler = ServerScrobbler(player, graph.settings, autoDj.server, graph.downloads, scope, log)

    /** Podcasts, when the shell installed them. */
    val podcasts: io.sonora.core.spi.PodcastFeature? get() = graph.core.features.get<io.sonora.core.spi.PodcastFeature>()

    private fun isEpisode(uri: String): Boolean = podcasts?.isEpisode(uri) == true

    private val listenRecorder = playHistory?.let {
        io.ymusic.ui.playhistory.ListenRecorder(player, it.listens, scope, graph.guest, log) { uri -> isEpisode(uri) }
    }

    internal val goTo = io.sonora.ui.navigation.GoToRouter()

    private val canonicalEvents = io.sonora.core.playback.PlaybackEventEmitter(player, graph.core.mutablePlaybackEvents, graph.core.sources, graph.tracks::uriOf, scope, ::isEpisode)

    init {
        graph.core.features.install<io.sonora.core.spi.PlaybackControl>(
            io.sonora.core.playback.AppPlaybackControl(player, graph.core.sources, graph.tracks::uriOf, scope, ::isEpisode) { items, index -> playServer(items, index) },
        )
    }

    /** The canonical events of this playback, for the v3 sources and features. */
    val events: io.sonora.core.spi.PlaybackEventStream get() = graph.core.playbackEvents

    /** Keeps the heart of [uri] and tells its source and the features; [onRefused] as in [io.sonora.core.marks.SourceMarks.setLiked]. */
    fun setLiked(uri: io.sonora.core.model.MediaUri, liked: Boolean, onRefused: suspend (Throwable) -> Unit = {}) {
        graph.marks.setLiked(uri, liked, onRefused)
        if (uri.entityType == io.sonora.core.model.MediaEntityType.Track) canonicalEvents.liked(uri, liked)
    }

    /** Gives [uri] a heart or takes it away, a downloaded copy's being its song's; [onRefused] as in [setLiked]. */
    fun toggleLiked(uri: io.sonora.core.model.MediaUri, onRefused: suspend (Throwable) -> Unit = {}) {
        scope.launch {
            val origin = graph.tracks.originOf(uri)
            if (origin != uri) graph.marks.move(uri, origin)
            setLiked(origin, graph.marks.likedNow(origin) != true, onRefused)
        }
    }

    /** [setLiked] of the song [item] plays, for controls outside the app's screens. */
    suspend fun setLiked(item: PlayableItem, liked: Boolean) {
        graph.tracks.originOf(item)?.let { setLiked(it, liked) }
    }

    /** Set by the shell, consumed by the server page. */
    /** What each queue plays from (a playlist's, album's or artist's name), by queue id, for "Playing from". */
    val queueLabels = MutableStateFlow<Map<String, String>>(emptyMap())

    internal val serverReveal = MutableStateFlow<ServerReveal?>(null)

    /** Saves accounts a linked device sent, leaving the active server as it was when there is one. */
    internal suspend fun importAccounts(accounts: io.ymusic.ui.accounts.SharedAccounts) {
        val settings = graph.settings
        val servers = graph.servers
        val active = servers.account()
        val stored = servers.storedAccounts()
        accounts.servers.forEach { incoming ->
            val same = stored.firstOrNull { it.kind == incoming.kind && it.baseUrl == incoming.baseUrl && it.username == incoming.username }
            val merged = if (same != null && incoming.localUrl.isEmpty() && !incoming.autoLocal) {
                incoming.copy(localUrl = same.localUrl, homeWifi = same.homeWifi, autoLocal = same.autoLocal)
            } else {
                incoming
            }
            servers.save(merged.copy(id = ""))
        }
        active?.let { servers.setActive(it.id) }
        graph.scrobble?.let { scrobble -> accounts.scrobbles.forEach { scrobble.adopt(it) } }
        if (accounts.podcasts.isNotEmpty()) podcasts?.subscribeAll(accounts.podcasts)
        io.ymusic.ui.accounts.importMarks(graph, accounts.marks, accounts.servers)
        io.ymusic.ui.accounts.SettingsTransfer.apply(settings, accounts.settings)
    }

    /** Listening rooms, over Sonora Connect while it is installed. */
    val rooms = io.ymusic.ui.rooms.ListeningRooms(graph.core.features, player, graph.settings, graph.servers, autoDj.server, ::findOnYoutube, scope, log)

    private suspend fun findOnYoutube(query: String): PlayableItem.YtMedia? =
        graph.engines.musicSearch(query = query, logger = log?.fork("room-match")).sections
            .flatMap { it.items }.firstOrNull { it.kind == YtFeedItem.KIND_VIDEO }?.toYtMedia()

    val cast = graph.castPlatform?.let {
        io.ymusic.ui.cast.CastController(
            it,
            player,
            scope,
            log,
            yieldsToOthers = { graph.settings.flow(AppSettings.castYields).value },
            matchesRoomVolume = { graph.settings.flow(AppSettings.sonosMatchVolume).value },
        )
    }

    init {
        // The player surfaces failure as state, not a throw — this transition IS the job-death
        // frame, so the one crash record per technical playback failure is captured here. A
        // playability verdict is the user's to act on: a warning, not a crash.
        if (log != null) {
            scope.launch {
                combine(player.status, player.queue, player.config) { status, queue, config ->
                    playTrail(status, queue, config)
                }.distinctUntilChanged().collect { log.info(it) }
            }
            scope.launch {
                player.queue.filter { it.queueId != null }.distinctUntilChangedBy { it.queueId }.collect { queue ->
                    log.info("queue origin=${queue.origin.name.lowercase()} size=${queue.items.size} index=${queue.currentIndex}")
                }
            }
            scope.launch {
                player.status.map { it.error }.distinctUntilChanged().collect { err ->
                    val id = itemId(player.queue.value.currentItem)
                    if (err != null && err.playability() != null) {
                        log.log(Logger.Level.WARN, "playability ${err.code} id=$id: ${err.message}")
                    } else if (err != null && err.code == PlayerError.FILE_MISSING) {
                        log.log(Logger.Level.WARN, "file missing id=$id: ${err.message}", err.cause)
                    } else if (err != null && err.code == PlayerError.FOLDER_ACCESS_LOST) {
                        log.log(Logger.Level.WARN, "folder access lost id=$id: ${err.message}", err.cause)
                    } else if (err != null && err.code == "network") {
                        log.log(Logger.Level.WARN, "network id=$id: ${err.message}", err.cause)
                    } else if (err != null && err.code == PlayerError.PLAYBACK_UNAVAILABLE) {
                        log.log(Logger.Level.WARN, "playback unavailable id=$id: ${err.message}")
                    } else if (err != null) {
                        log.captureError(
                            TechnicalException(err.code, err.message ?: "player error", cause = err.cause),
                            prop = mapOf("id" to id, "canRetry" to err.canRetry, "needReset" to err.needReset),
                        )
                    }
                }
            }
        }
        val pruneUngrantedFolders = graph.pruneUngrantedFolders
        if (pruneUngrantedFolders != null) {
            scope.launch {
                player.status.map { it.error?.code == PlayerError.FOLDER_ACCESS_LOST }.distinctUntilChanged().collect { lost ->
                    if (lost) pruneUngrantedFolders()
                }
            }
        }
        // Watch-time ranking: credit elapsedRealtime only while Prepared + playing, not buffering.
        // Same item staying playing (volume/size ticks) keeps the mark — resetting it would drop time.
        if (playHistory != null) {
            scope.launch {
                var trackingItem: PlayableItem? = null
                var trackedAt: TimeSource.Monotonic.ValueTimeMark? = null
                suspend fun flush() {
                    val item = trackingItem
                    val mark = trackedAt
                    trackingItem = null
                    trackedAt = null
                    if (item == null || mark == null) return
                    val watchTimeMs = mark.elapsedNow().inWholeMilliseconds
                    if (watchTimeMs <= 0L) return
                    try {
                        addWatchTime(item, watchTimeMs)
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        log?.log(Logger.Level.WARN, "addWatchTime failed", e)
                    }
                }
                try {
                    combine(player.status, player.queue) { status, queue -> status to queue }
                        .collect { (status, queue) ->
                            val item = queue.currentItem
                            val prepared = status.state as? PlaybackState.Prepared
                            val playing = prepared != null &&
                                prepared.playWhenReady &&
                                !prepared.buffering &&
                                !prepared.ended &&
                                item != null
                            if (!playing) {
                                flush()
                            } else if (item != trackingItem) {
                                flush()
                                trackingItem = item
                                trackedAt = TimeSource.Monotonic.markNow()
                            }
                        }
                } finally {
                    withContext(NonCancellable) { flush() }
                }
            }
        }
    }

    /** The video to hand the download launcher — only a non-live YouTube item is downloadable (local or
     *  live → null).
     *  The one place a queue item is rebuilt into a [YtFeedItem], for the launcher's API. */
    fun downloadable(item: PlayableItem?): YtFeedItem? = (item as? PlayableItem.YtMedia)?.takeIf { !it.live }?.let {
        YtFeedItem(
            kind = YtFeedItem.KIND_VIDEO,
            id = it.videoId,
            title = it.title ?: it.videoId,
            subtitleLine1 = it.artist,
            channelTitle = it.artist,
            channelUrl = it.channelUrl,
            duration = it.duration,
            thumbs = it.thumbnailUrl?.let { url -> listOf(YtThumb(url)) } ?: emptyList(),
        )
    }

    private var lastRequest: QueueRequest? = null
    private var lastRequestQueueId: String? = null

    /** Play [video] now with its radio (a YouTube Mix) as the rest of the queue, loading as it plays;
     *  its related videos when YouTube has no radio for it. The video playing now plays on; paused, it resumes. */
    fun playNow(video: YtFeedItem) {
        val items = listOf(video.toYtMedia())
        startOnce(queueRequest(QueueOrigin.Radio, items, 0, "radio:${video.id}")) {
            val source = NextQueueSource.radio(graph.engines, video.id, log?.fork("queue-source"))
            if ((player.queue.value.currentItem as? PlayableItem.YtMedia)?.videoId == video.id) {
                player.setQueueAround(items, 0, source = source, origin = QueueOrigin.Radio)
                if (!player.status.value.playWhenReady) player.play()
            } else {
                player.setQueue(items, source = source, origin = QueueOrigin.Radio)
            }
        }
    }

    /** Play [video] alone — no radio. */
    fun playSingle(video: YtFeedItem) {
        val items = listOf(video.toYtMedia())
        startOnce(queueRequest(QueueOrigin.Single, items, 0, null)) {
            player.setQueue(items, origin = QueueOrigin.Single)
        }
    }

    /** Play [videos] as the queue (a playlist page), starting at [startIndex]; [source] loads the rest of
     *  the list as the queue goes. [shuffle] null keeps the user's shuffle mode. */
    fun playAll(videos: List<YtFeedItem>, startIndex: Int = 0, shuffle: Boolean? = null, source: QueueSource? = null, from: String? = null) {
        val playable = videos.filter { it.kind == YtFeedItem.KIND_VIDEO }
        if (playable.isEmpty()) return
        val items = playable.map { it.toYtMedia() }
        val index = startIndex.coerceIn(0, playable.size - 1)
        startOnce(queueRequest(QueueOrigin.Playlist, items, index, source?.let { "playlist" }, shuffle), from) {
            shuffle?.let(player::setShuffle)
            player.setQueue(items, playIndex = index, source = source, origin = QueueOrigin.Playlist)
        }
    }

    /** Play the playlist at [url] from [videoId], [page] being its loaded first page; the rest of the list
     *  loads as the queue goes. False when [videoId] isn't on [page]. */
    fun playPlaylist(url: String, page: YtFeedPage, videoId: String, from: String? = null): Boolean {
        val videos = page.sections.flatMap { it.items }.filter { it.kind == YtFeedItem.KIND_VIDEO }
        val index = videos.indexOfFirst { it.id == videoId }
        if (index < 0) return false
        playAll(
            videos,
            startIndex = index,
            source = NextQueueSource.playlist(graph.engines, url, videos, page.pageHeader?.itemCount, log?.fork("queue-source")),
            from = from ?: page.pageHeader?.title,
        )
        return true
    }

    /** Play local library [songs] as the queue, starting at [index]. [shuffle] null keeps the user's shuffle mode. */
    fun playLocal(songs: List<MediaStoreItem>, index: Int, shuffle: Boolean? = null, from: String? = null) {
        val items = songs.map { it.toLocalMedia() }
        startOnce(queueRequest(QueueOrigin.Library, items, index, null, shuffle), from) {
            shuffle?.let(player::setShuffle)
            player.setQueue(items, playIndex = index, origin = QueueOrigin.Library)
        }
    }

    /** Play a source's [items] as the queue, starting at [index]. */
    fun playServer(items: List<PlayableItem>, index: Int, shuffle: Boolean? = null, from: String? = null) {
        if (items.isEmpty()) return
        startOnce(queueRequest(QueueOrigin.Playlist, items, index, null, shuffle), from) {
            shuffle?.let(player::setShuffle)
            player.setQueue(items, playIndex = index, origin = QueueOrigin.Playlist)
        }
    }

    /** Play [tracks] of any source as the queue, starting at [index]; false when none of them can play now. */
    suspend fun playTracks(tracks: List<io.sonora.core.model.CanonicalTrack>, index: Int = 0): Boolean {
        val (items, start) = graph.tracks.queue(tracks, index)
        if (items.isEmpty()) return false
        startOnce(queueRequest(QueueOrigin.Playlist, items, start, null)) {
            player.setQueue(items, playIndex = start, origin = QueueOrigin.Playlist)
        }
        return true
    }

    /** Play a mixed playlist's [songs] from [index], its server songs first matched to the current server account. */
    suspend fun playMixed(songs: MixedPlaylistSongs, index: Int, shuffle: Boolean? = null) {
        if (songs.items.isEmpty()) return
        val items = graph.serverRefs.refreshed(songs.items, songs.serverRefs)
        val start = index.coerceIn(0, items.lastIndex)
        startOnce(queueRequest(QueueOrigin.Playlist, items, start, null, shuffle), from = songs.name) {
            shuffle?.let(player::setShuffle)
            player.setQueue(items, playIndex = start, origin = QueueOrigin.Playlist)
        }
    }

    /** Stops and empties the queue; the returned block puts it back where it was. */
    fun clearQueueUndoable(): () -> Unit {
        val queue = player.queue.value
        val positionMs = player.progress.value.positionMs
        val playing = player.status.value.playWhenReady
        player.stop()
        player.clearQueue()
        return {
            if (queue.items.isNotEmpty() && player.queue.value.items.isEmpty()) {
                player.setQueue(
                    queue.items,
                    playIndex = queue.currentIndex.coerceAtLeast(0),
                    startPositionMs = positionMs,
                    playWhenReady = playing,
                    queueId = queue.queueId,
                    origin = queue.origin,
                )
            }
        }
    }

    /** Takes the item at [index] out of the queue; the returned block puts it back in its place. */
    fun removeFromQueueUndoable(index: Int): (() -> Unit)? {
        val queue = player.queue.value
        val item = queue.items.getOrNull(index) ?: return null
        player.removeAt(index)
        return {
            if (player.queue.value.queueId == queue.queueId) {
                player.add(listOf(item), at = index.coerceAtMost(player.queue.value.items.size))
            }
        }
    }

    /** Play [items], of any source, as the queue: from the first, or from any of them with [shuffle] on. */
    fun playItems(items: List<PlayableItem>, from: String? = null, shuffle: Boolean? = null) {
        if (items.isEmpty()) return
        val start = if (shuffle == true) items.indices.random() else 0
        startOnce(queueRequest(QueueOrigin.Playlist, items, start, null, shuffle), from, reload = shuffle == true) {
            shuffle?.let(player::setShuffle)
            player.setQueue(items, playIndex = start, origin = QueueOrigin.Playlist)
        }
    }

    /** A radio from [seed]: [seed], then [songs]. */
    fun playLocalRadio(seed: MediaStoreItem, songs: List<MediaStoreItem>) {
        val items = (listOf(seed) + songs).map { it.toLocalMedia() }
        startOnce(queueRequest(QueueOrigin.Radio, items, 0, "radio:local:${seed.id}"), from = seed.title) {
            player.setQueue(items, origin = QueueOrigin.Radio)
        }
    }

    /** The playing song goes on and [songs] replace what was queued after it. */
    fun continueWithRadio(songs: List<MediaStoreItem>) = continueWith(songs.map { it.toLocalMedia() })

    /**
     * Radio from [seed]: the song playing now goes on, the rest of the queue becomes songs like it from its own
     * source. False when the source has none.
     */
    suspend fun startRadio(seed: io.sonora.core.model.MediaUri): Boolean {
        val songs = io.sonora.core.playback.similarTracks(graph, seed, LocalRadio.SIZE)
        val (items, _) = graph.tracks.queue(songs)
        if (items.isEmpty()) return false
        withContext(Dispatchers.Main) { continueWith(items) }
        return true
    }

    private fun continueWith(items: List<PlayableItem>) {
        val queue = player.queue.value
        if (queue.currentIndex + 1 < queue.items.size) player.remove(queue.currentIndex + 1, queue.items.size)
        player.add(items, null)
    }

    /** Play just [song] now (queue of one). */
    fun playLocalSingle(song: MediaStoreItem) {
        val items = listOf(song.toLocalMedia())
        startOnce(queueRequest(QueueOrigin.Single, items, 0, null)) {
            player.setQueue(items, origin = QueueOrigin.Single)
        }
    }

    /** What the finished [task] plays, its file being at [uri]: its library item where there is one. */
    internal suspend fun downloadedItem(task: DownloadTask, uri: String): PlayableItem.LocalMedia {
        val libraryItem = try {
            withContext(Dispatchers.IO) { mediaStore?.findItemByUri(Uri.parse(uri)) }
        } catch (c: kotlinx.coroutines.CancellationException) {
            throw c
        } catch (e: Exception) {
            log?.fork("play-downloads")?.log(Logger.Level.WARN, "library lookup failed", e)
            null
        }
        return libraryItem?.toLocalMedia() ?: downloadedFile(task, uri)
    }

    /** The finished [task]'s file at [uri], as the player queues it before the library knows it. */
    internal fun downloadedFile(task: DownloadTask, uri: String) = PlayableItem.LocalMedia(
        uri = uri,
        title = task.title,
        artist = task.artist,
        thumbnailUrl = task.youtubeVideoId?.let { if (mediaStore != null) youtubeArtUrl(it) else youtubeThumbUrl(it) } ?: task.thumbnailUrl,
        loudnessGainDb = task.loudnessGainDb,
        videoId = task.youtubeVideoId,
    )

    /**
     * Play the finished [downloads] as the queue, in order, starting at the one with [startId]. Each is its
     * library item when the store has indexed it — same id, tags and embedded-cover art as the Library;
     * else the file by uri with its video's thumbnail, resolved at the view size by the `art:` fetcher.
     */
    suspend fun playDownloads(downloads: List<DownloadTask>, startId: String) {
        val finished = downloads.mapNotNull { task -> task.fileUri?.takeIf { task.state == DownloadState.COMPLETED }?.let { task to it } }
        val startIndex = finished.indexOfFirst { (task, _) -> task.id == startId }
        if (startIndex < 0) return
        val items = withContext(Dispatchers.IO) { finished.map { (task, uri) -> downloadedItem(task, uri) } }
        startOnce(queueRequest(QueueOrigin.Downloads, items, startIndex, null)) {
            player.setQueue(items, playIndex = startIndex, origin = QueueOrigin.Downloads)
        }
    }

    init {
        scope.launch { graph.core.sources.activeSources.collect { followServerAddresses() } }
    }

    /** Reloads the queue where it stands when a server it streams from is now reached at another address. */
    private fun followServerAddresses() {
        val queue = player.queue.value
        val items = queue.items.map(graph.serverRefs::onAddressNow)
        if (items.indices.all { items[it] === queue.items[it] }) return
        player.setQueue(
            items,
            playIndex = queue.currentIndex.coerceAtLeast(0),
            startPositionMs = player.progress.value.positionMs.coerceAtLeast(0L),
            playWhenReady = player.status.value.playWhenReady,
            queueId = queue.queueId,
            source = queue.more?.resumeToken?.let { NextQueueSource.resume(it, graph.engines, items, log?.fork("queue-source")) },
            origin = queue.origin,
        )
    }

    /**
     * Resume a "Play again" queue as the same queue (its session keeps updating), its playlist
     * continuing from where the queue had loaded to. Mid-item only for long content
     * ([PlayAgainSession.resumesMidItem]) unless [fromBeginning]. False when the session is gone.
     */
    suspend fun playAgain(session: PlayAgainSession, fromBeginning: Boolean = false): Boolean {
        val store = playHistory?.playAgain ?: return false
        val queue = store.load(session.queueId) ?: return false
        val saved = queue.session
        if (queue.items.isEmpty()) return false
        val items = graph.serverRefs.refreshed(queue.items, queue.serverRefs)
        val index = saved.queueIndex.coerceIn(0, items.lastIndex)
        val loaded = player.queue.value
        val playing = loaded.currentItem as? PlayableItem.LocalMedia
        val now = items.getOrNull(loaded.currentIndex) as? PlayableItem.LocalMedia
        // The queue still in the player may stream from an address the server has left (home, then away).
        val moved = loaded.queueId == saved.queueId && playing != null && now != null &&
            playing.uri.substringBefore('?') != now.uri.substringBefore('?')
        startOnce(queueRequest(QueueOrigin.Resume, items, index, "resume:${saved.queueId}:$fromBeginning"), from = saved.label, reload = moved) {
            player.setQueue(
                items,
                playIndex = index,
                startPositionMs = if (fromBeginning || !saved.resumesMidItem) 0L else saved.positionMs,
                origin = QueueOrigin.Resume,
                queueId = saved.queueId,
                source = saved.sourceToken?.let { NextQueueSource.resume(it, graph.engines, items, log?.fork("queue-source")) },
            )
        }
        return true
    }

    /**
     * Child-proofing: runs [start] unless [request] repeats the last one while the queue it made is
     * still on its item. A repeat tap then reloads nothing; a paused item resumes. An ended or failed
     * item, a different item or a queue replaced since all start again.
     */
    private inline fun startOnce(request: QueueRequest, from: String? = null, reload: Boolean = false, start: () -> Unit) {
        // A TV goes straight to the full-screen video, as TV apps do.
        if (platformIsTelevision) {
            graph.nowPlayingQueueShown.value = false
            graph.pip.fullscreenRequested.value = true
            graph.pip.nowPlayingOpen.value = true
        }
        val queue = player.queue.value
        val status = player.status.value
        val repeat = !reload &&
            request == lastRequest &&
            queue.queueId != null &&
            queue.queueId == lastRequestQueueId &&
            itemId(queue.currentItem) == request.itemIds.getOrNull(request.index) &&
            !status.state.isEnded() &&
            status.error == null
        if (repeat) {
            if (!status.playWhenReady) player.play()
            return
        }
        start()
        lastRequest = request
        lastRequestQueueId = player.queue.value.queueId
        val id = lastRequestQueueId
        if (from != null && id != null) queueLabels.value += id to from
    }

    /** Queue [songs], in order, right after the current item. */
    fun queueLocalNext(songs: List<MediaStoreItem>) {
        player.addToPlayNext(songs.map { it.toLocalMedia() })
    }

    /** Append [songs], in order, to the end of the queue. */
    fun queueLocalLast(songs: List<MediaStoreItem>) {
        player.add(songs.map { it.toLocalMedia() })
    }

    fun playNext(video: YtFeedItem) {
        player.addToPlayNext(listOf(video.toYtMedia()))
    }

    fun playLater(video: YtFeedItem) {
        player.add(listOf(video.toYtMedia()))
    }

    private suspend fun addWatchTime(item: PlayableItem, watchTimeMs: Long) {
        val history = playHistory ?: return
        when (item) {
            is PlayableItem.LocalMedia -> {
                val id = item.mediaId ?: return
                val row = mediaStore?.findItem(id) ?: return
                history.trackLocal(row.playlistCode, watchTimeMs)
                val vid = row.youtubeVid
                if (vid != null && !graph.guest) history.trackYoutube(vid, watchTimeMs)
            }
            is PlayableItem.YtMedia -> {
                if (graph.guest) return
                history.saveYoutubeMetadata(
                    videoId = item.videoId,
                    title = item.title ?: item.videoId,
                    artist = item.artist,
                    thumbnailUrl = item.thumbnailUrl ?: youtubeThumbUrl(item.videoId),
                    duration = item.duration,
                    durationMs = item.durationMs,
                    live = item.live,
                )
                history.trackYoutube(item.videoId, watchTimeMs)
            }
        }
    }
}

/** What a play tap asked for, compared by value to spot a repeat tap ([PlaybackCoordinator.startOnce]). */
private data class QueueRequest(
    val origin: QueueOrigin,
    val itemIds: List<String>,
    val index: Int,
    val source: String?,
    val shuffle: Boolean? = null,
)

private fun queueRequest(origin: QueueOrigin, items: List<PlayableItem>, index: Int, source: String?, shuffle: Boolean? = null) =
    QueueRequest(origin, items.map(::itemId), index, source, shuffle)

/** One line per playback-state change — what a report needs for buffering / black screen / stuck. */
private fun itemId(item: PlayableItem?): String = when (item) {
    is PlayableItem.YtMedia -> item.videoId
    is PlayableItem.LocalMedia -> item.uri.substringBefore('?').split('/').takeLast(2).joinToString("/") + streamedSongId(item.uri)
    null -> "-"
}

private fun playTrail(status: PlaybackStatus, queue: QueueState, config: PlaybackConfig): String {
    val id = itemId(queue.currentItem)
    val phase = when (val st = status.state) {
        is PlaybackState.Uninitialized -> if (st.isInitializing) "init" else "uninit"
        is PlaybackState.Idle -> "idle"
        is PlaybackState.Error -> "error ${st.error.code}"
        is PlaybackState.Prepared -> when {
            st.ended -> "ended"
            st.buffering -> "buffering"
            st.playWhenReady -> "playing"
            else -> "paused"
        }
    }
    val size = status.videoSize?.let { "${it.width}x${it.height}" } ?: "-"
    return buildString {
        append(phase)
        append(" id=")
        append(id)
        if (status.live) append(" live")
        append(" ao=")
        append(if (config.audioOnly) "1" else "0")
        append(" q=")
        append(config.preferVideoQuality.first)
        append(" vol=${config.volume}")
        append(" speed=${config.speed} pitch=${config.pitchFactor}")
        append(' ')
        append(size)
        append(" queue=${queue.currentIndex + 1}/${queue.items.size}")
        append(" via=${queue.lastChange.name.lowercase()}")
    }
}

// ---- self-describing queue items ----
// Shared with the platform shells (the Android session service converts controller MediaItems
// back through these), so the queue-item mapping never forks.

/** A library item as a self-describing queue item (id + display metadata travel with it). */
fun MediaStoreItem.toLocalMedia() = PlayableItem.LocalMedia(
    uri = uri.toString(),
    mediaId = id,
    title = title,
    artist = artist,
    album = album,
    thumbnailUrl = localArtUrl(this),
    durationMs = durationMs,
    loudnessGainDb = loudnessGainDb,
    videoId = youtubeVid,
)

/** A scraped video as a self-describing queue item — keeps just what the UI + downloads need. */
fun YtFeedItem.toYtMedia() = PlayableItem.YtMedia(
    videoId = id,
    title = title,
    artist = channelTitle,
    channelUrl = channelUrl,
    thumbnailUrl = thumbs.firstOrNull()?.url,
    duration = duration,
    durationMs = durationMs,
    live = live,
)

/** The `id` a server's stream address names its song with, so two songs of one server are told apart; empty without one. */
private fun streamedSongId(uri: String): String {
    val query = uri.substringAfter('?', "")
    return query.split('&').firstOrNull { it.startsWith("id=") }?.let { ":" + it.removePrefix("id=") }.orEmpty()
}
