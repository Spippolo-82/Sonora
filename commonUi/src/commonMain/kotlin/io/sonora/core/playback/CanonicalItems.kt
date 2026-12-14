package io.sonora.core.playback

import io.sonora.core.model.AlbumRef
import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.model.TrackKind
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.MarkTarget
import io.ymusic.ui.markTargetOf
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerAccount
import io.ymusic.ui.toLocalMedia

/** The source types of the music the app plays before the sources are modules of their own. */
internal object LegacySourceTypes {
    const val YOUTUBE = "youtube"
    const val DEVICE = "device"
}

private const val SINGLE_INSTANCE = "default"

/** Null for a target with an empty id, which no [MediaUri] can carry. */
internal fun MarkTarget.mediaUri(): MediaUri? = when (this) {
    is MarkTarget.Song -> trackUri(server.account.kind.key, server.account.instanceId(), songId)
    is MarkTarget.Video -> trackUri(LegacySourceTypes.YOUTUBE, SINGLE_INSTANCE, videoId)
    is MarkTarget.File -> trackUri(LegacySourceTypes.DEVICE, SINGLE_INSTANCE, uri)
}

/** [server] is the active music server, whose songs are told apart from other streams by their uri. */
internal fun PlayableItem.mediaUri(server: MusicServer?): MediaUri? = markTargetOf(this, server)?.mediaUri()

/** [episode]: the item is a podcast episode. The title is "" when the item has none of its own. */
internal fun PlayableItem.canonicalTrack(uri: MediaUri, episode: Boolean): CanonicalTrack = when (this) {
    is PlayableItem.LocalMedia -> CanonicalTrack(
        uri = uri,
        title = title.orEmpty(),
        artists = listOfNotNull(artist?.takeIf { it.isNotBlank() }?.let { ArtistRef(it) }),
        album = album?.takeIf { it.isNotBlank() }?.let { AlbumRef(it) },
        durationMs = durationMs,
        artworkUrl = displayThumbnailUrl,
        kind = if (episode) TrackKind.Episode else TrackKind.Music,
        localCopy = true,
    )
    is PlayableItem.YtMedia -> CanonicalTrack(
        uri = uri,
        title = title.orEmpty(),
        artists = listOfNotNull(artist?.takeIf { it.isNotBlank() }?.let { ArtistRef(it) }),
        durationMs = durationMs,
        artworkUrl = displayThumbnailUrl,
        kind = if (live) TrackKind.Live else TrackKind.Music,
    )
}

/** The instance id of the server's [MediaUri]s and of its [io.sonora.core.spi.MusicSourceExtension]. */
internal fun ServerAccount.instanceId(): String = id.ifEmpty { baseUrl }.ifEmpty { SINGLE_INSTANCE }

/** A song of the device library, as the canonical track the features' track actions take. */
internal fun MediaStoreItem.canonicalTrack(): CanonicalTrack? =
    trackUri(LegacySourceTypes.DEVICE, SINGLE_INSTANCE, uri.toString())?.let { toLocalMedia().canonicalTrack(it, episode = false) }

private fun trackUri(sourceType: String, instance: String, id: String): MediaUri? =
    if (id.isEmpty()) null else MediaUri(sourceType, instance, MediaEntityType.Track, id)
