package io.sonora.core.playback

import io.sonora.core.model.AlbumRef
import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.model.TrackKind
import io.sonora.core.spi.LocalSource
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.toLocalMedia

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

/** A song of the device library, as the canonical track the features' track actions take. */
internal fun MediaStoreItem.canonicalTrack(): CanonicalTrack? =
    LocalSource.fileUri(uri.toString())?.let { toLocalMedia().canonicalTrack(it, episode = false) }
