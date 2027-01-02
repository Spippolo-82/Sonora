package io.sonora.core.playback

import io.sonora.core.marks.markUri
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.EntityLinkCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.StreamSource
import io.sonora.core.spi.StreamableCapability
import io.sonora.core.spi.TrackAddressCapability
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.capability
import io.sonora.core.spi.server.ServerSource
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadState
import io.ymusic.download.DownloadTask
import io.ymusic.download.serverSongId
import io.ymusic.download.youtubeVideoId
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.player.PlayableItem
import io.ymusic.ui.formatMillis
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.toLocalMedia
import kmpcommon.log.Logger
import kmpcommon.uri.fileUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.IOException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val ORIGINS_KEPT = 1.seconds

/** What the player queues, told apart by source, and any source's tracks as what the player queues. */
class SourceTracks(
    private val sources: SourceRegistry,
    private val store: BetterMediaStore?,
    private val downloads: DownloadService?,
    /** The active music server's instance id, which songs downloaded before there could be several are of. */
    private val log: Logger? = null,
    private val activeServer: () -> String?,
) {
    /** The track [item] plays, by the address it plays from; null where nothing names it. */
    fun uriOf(item: PlayableItem): MediaUri? {
        val streamed = (item as? PlayableItem.LocalMedia)?.let { trackAt(it.uri) }
        return streamed ?: item.videoId?.takeIf { it.isNotEmpty() }?.let(YouTubeSource::trackUri) ?: (item as? PlayableItem.LocalMedia)?.let { LocalSource.fileUri(it.uri) }
    }

    /** [uriOf], a downloaded copy named by the track it is a copy of. */
    suspend fun originOf(item: PlayableItem): MediaUri? = uriOf(item)?.let { originOf(it) }

    /** The track the file [uri] names is a downloaded copy of, else [uri] itself. */
    suspend fun originOf(uri: MediaUri): MediaUri =
        if (uri.sourceType == LocalSource.FILE_TYPE) originsByFile()[uri.entityId] ?: uri else uri

    private val originsLock = Mutex()
    private var origins: Pair<TimeMark, Map<String, MediaUri>>? = null

    /** [copies] by file, one read answering the rows that ask together. */
    private suspend fun originsByFile(): Map<String, MediaUri> = originsLock.withLock {
        origins?.takeIf { it.first.elapsedNow() < ORIGINS_KEPT }?.second
            ?: copies().entries.associate { (track, file) -> file to track }.also { origins = TimeSource.Monotonic.markNow() to it }
    }

    /** The track [task] downloads: its source's, a YouTube video, else the file it became. */
    fun uriOf(task: DownloadTask): MediaUri? =
        streamedBy(task) ?: task.youtubeVideoId?.let(YouTubeSource::trackUri) ?: task.fileUri?.let(LocalSource::fileUri)

    private fun streamedBy(task: DownloadTask): MediaUri? = task.serverSongId?.let { ref -> uriOfRef(if ('/' in ref) ref else "${activeServer()}/$ref") }

    /** What the heart and stars of [entity] are kept under, as the Library keeps them; null for what has none. */
    suspend fun markUriOf(entity: CanonicalEntity): MediaUri? = when {
        entity !is CanonicalTrack -> entity.markUri()
        entity.uri.sourceType != LocalSource.SOURCE_TYPE -> originOf(entity.uri)
        else -> withContext(Dispatchers.Default) { fromLibrary(entity) }?.let { originOf(it) }
    }

    fun trackAt(address: String): MediaUri? =
        sources.activeSources.value.firstNotNullOfOrNull { it.capability<TrackAddressCapability>()?.trackAt(address) }

    /** The files downloaded from the sources, by the track each is a copy of. */
    suspend fun copies(): Map<MediaUri, String> = downloads?.snapshot().orEmpty()
        .filter { it.state == DownloadState.COMPLETED }
        .mapNotNull { task ->
            val track = streamedBy(task) ?: return@mapNotNull null
            task.fileUri?.let { track to it }
        }
        .toMap()

    /**
     * The queue for a tap on [tracks]`[index]`: each track from its downloaded copy when there is one; with its source
     * out of reach, only the downloaded ones (then the start moves to the next one there is).
     */
    suspend fun queue(tracks: List<CanonicalTrack>, index: Int = 0): Pair<List<PlayableItem>, Int> = withContext(Dispatchers.Default) {
        val items = items(tracks, copies())
        val kept = items.withIndex().filter { it.value != null }
        kept.map { it.value!! } to (kept.indexOfFirst { it.index >= index }.takeIf { it >= 0 } ?: 0)
    }

    /**
     * Each of [tracks] as the player queues it, null for one whose source is gone; the ones [copies] names play from
     * their file, and a source out of reach gives null too, unless nothing else is left to play.
     */
    suspend fun items(tracks: List<CanonicalTrack>, copies: Map<MediaUri, String> = emptyMap()): List<PlayableItem?> {
        val items = arrayOfNulls<PlayableItem>(tracks.size)
        var failure: IOException? = null
        for ((source, at) in tracks.indices.groupBy { tracks[it].uri.let { uri -> uri.sourceType to uri.instanceId } }) {
            val own = at.map(tracks::get)
            val played = if (source.first == LocalSource.SOURCE_TYPE || source.first == LocalSource.FILE_TYPE) {
                own.map { fromLibrary(it) }
            } else {
                try {
                    streamed(own)
                } catch (e: IOException) {
                    log?.log(Logger.Level.WARN, "a source gave no addresses, playing what does not need it", e)
                    failure = e
                    own.map { null }
                }
            }
            at.forEachIndexed { i, position ->
                val copy = copies[own[i].uri]
                items[position] = when {
                    copy == null -> played[i]
                    else -> (played[i] as? PlayableItem.LocalMedia)?.copy(uri = copy) ?: own[i].localMedia(copy)
                }
            }
        }
        failure?.let { if (items.all { item -> item == null }) throw it }
        return items.toList()
    }

    private suspend fun fromLibrary(track: CanonicalTrack): PlayableItem? = when (track.uri.sourceType) {
        LocalSource.FILE_TYPE -> track.localMedia(track.uri.entityId)
        else -> track.uri.entityId.toLongOrNull()?.let { store?.findItem(it) }?.toLocalMedia()
    }

    /** [tracks], all of one source, as that source streams them; none of a source that is gone. */
    private suspend fun streamed(tracks: List<CanonicalTrack>): List<PlayableItem?> {
        val source = sources.offer<StreamableCapability>(tracks.first().uri) ?: return tracks.map { null }
        return source.resolveStreams(tracks).mapIndexed { index, stream ->
            val track = tracks[index]
            when (stream) {
                is StreamSource.Remote -> track.localMedia(stream.url)
                is StreamSource.Local -> track.localMedia(fileUri(stream.path.toString()).toString())
                is StreamSource.Engine -> PlayableItem.YtMedia(
                    videoId = stream.mediaId,
                    title = track.title.ifEmpty { null },
                    artist = track.artists.firstOrNull()?.name,
                    thumbnailUrl = track.artworkUrl,
                    duration = track.durationMs?.let(::formatMillis),
                    durationMs = track.durationMs,
                    channelUrl = track.artists.firstOrNull()?.uri?.let { sources.offer<EntityLinkCapability>(it)?.linkFor(it) },
                )
            }
        }
    }

    companion object {
        /**
         * How saved queues, mixed playlists and downloads name a source's track, since its address changes:
         * `<server id>/<song id>` for a music server's, the canonical uri for any other source's. Null for what they
         * hold as it is, a file or a video.
         */
        fun refOf(uri: MediaUri): String? = when (uri.sourceType) {
            ServerSource.SOURCE_TYPE -> "${uri.instanceId}/${uri.entityId}"
            LocalSource.SOURCE_TYPE, LocalSource.FILE_TYPE, YouTubeSource.SOURCE_TYPE -> null
            else -> uri.toString()
        }

        /** The track a [refOf] names, null for anything else a download may be named by. */
        fun uriOfRef(ref: String): MediaUri? {
            if (ref.startsWith(MediaUri.SCHEME + "://")) return MediaUri.parse(ref)
            val account = ref.substringBefore('/', "")
            val id = ref.substringAfter('/')
            val named = account.isNotEmpty() && id.isNotEmpty() && !ref.startsWith(ServerOffline.STREAM_REF)
            return if (named) MediaUri(ServerSource.SOURCE_TYPE, account, MediaEntityType.Track, id) else null
        }
    }
}

private fun CanonicalTrack.localMedia(address: String) = PlayableItem.LocalMedia(
    uri = address,
    title = title,
    artist = artists.firstOrNull()?.name,
    album = album?.title,
    thumbnailUrl = artworkUrl,
    durationMs = durationMs,
    loudnessGainDb = gain?.trackDb,
    albumGainDb = gain?.albumDb,
    trackPeak = gain?.trackPeak,
    albumPeak = gain?.albumPeak,
)
