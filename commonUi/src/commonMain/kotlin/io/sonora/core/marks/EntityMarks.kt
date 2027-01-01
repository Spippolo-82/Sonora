package io.sonora.core.marks

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.LocalSource

/** What the heart and stars of an album or artist are kept under: a device one goes by its name. A playlist has none. */
internal fun CanonicalEntity.markUri(): MediaUri? = when {
    this is CanonicalPlaylist -> null
    uri.sourceType != LocalSource.SOURCE_TYPE -> uri
    this is CanonicalAlbum -> LocalSource.markUri(MediaEntityType.Album, title)
    this is CanonicalArtist -> LocalSource.markUri(MediaEntityType.Artist, name)
    else -> uri
}
