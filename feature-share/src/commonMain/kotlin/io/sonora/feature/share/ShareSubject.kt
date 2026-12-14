package io.sonora.feature.share

import androidx.compose.runtime.Composable
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_kind_album
import io.sonora.feature.share.resources.share_kind_artist
import io.sonora.feature.share.resources.share_kind_playlist
import io.sonora.feature.share.resources.share_kind_song
import org.jetbrains.compose.resources.stringResource

/** What a card shows of an entity: [kind] names what it is, [round] cuts an artist's picture to a circle. */
internal class ShareSubject(
    val title: String,
    val subtitle: String?,
    val artworkUrl: String?,
    val kind: String,
    val round: Boolean,
)

@Composable
internal fun shareSubject(entity: CanonicalEntity): ShareSubject = when (entity) {
    is CanonicalTrack -> ShareSubject(
        entity.title,
        entity.artists.joinToString(", ") { it.name }.ifEmpty { null },
        entity.artworkUrl,
        stringResource(Res.string.share_kind_song),
        round = false,
    )
    is CanonicalAlbum -> ShareSubject(
        entity.title,
        listOfNotNull(entity.artists.joinToString(", ") { it.name }.ifEmpty { null }, entity.year?.toString())
            .joinToString(" · ").ifEmpty { null },
        entity.artworkUrl,
        stringResource(Res.string.share_kind_album),
        round = false,
    )
    is CanonicalArtist -> ShareSubject(entity.name, null, entity.artworkUrl, stringResource(Res.string.share_kind_artist), round = true)
    is CanonicalPlaylist -> ShareSubject(
        entity.name,
        entity.owner ?: entity.description?.takeIf { it.isNotBlank() },
        entity.artworkUrl,
        stringResource(Res.string.share_kind_playlist),
        round = false,
    )
}
