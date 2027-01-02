package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import io.sonora.core.marks.markUri
import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.canStartRadio
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.PlaylistPagesCapability
import io.sonora.core.spi.YouTubeSource
import io.sonora.ui.sources.CanonicalOpener
import io.sonora.ui.sources.pages.artistNames
import io.sonora.ui.sources.pages.keepsFiles
import io.sonora.ui.sources.pages.rememberSourceActions
import io.sonora.ui.sources.pages.rememberSourceSongMenu
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalPlayback
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.toLocalMedia

/** Opens the page a menu goes to, on the shell's own screens; null where there is none. */
internal val LocalCanonicalOpener = compositionLocalOf<CanonicalOpener?> { null }

/**
 * The menu of an album, artist, playlist or song of any source, the same wherever it is listed: the ⋮ of a row, the long
 * press of a cover. Null where nothing can be done with it. [onPage] is for the ⋮ of its own page, which has Play and Shuffle as buttons.
 */
@Composable
internal fun entityMenu(entity: CanonicalEntity?, onPage: Boolean = false): ItemActions? {
    val coordinator = LocalPlayback.current ?: return null
    val opener = LocalCanonicalOpener.current
    val graph = coordinator.graph
    if (entity == null) return null
    val actions = rememberSourceActions(graph, coordinator)
    if (entity is CanonicalTrack) return deviceSongMenu(coordinator, entity) ?: rememberSourceSongMenu(actions, { opener?.open(it) })(entity)
    val subject = MenuSubject(entity.name(), entity.artistLine(), entity.markUri(), entity.art())
    if (entity.uri.sourceType == YouTubeSource.SOURCE_TYPE) {
        val item = opener?.youTubeItem(entity) ?: return null
        return collectionActions(graph, coordinator, subject, youtubeMenu(graph, item, opener.playlistDownload), onPage)
    }
    val share = actions.share(entity)
    val menu = HitMenu(
        items = itemsOf(graph, entity),
        download = if (graph.core.sources.keepsFiles(entity.uri)) ({ ServerOffline.downloadTracks(it, tracksOf(graph, entity)) }) else null,
        entries = listOfNotNull(
            artistEntry(entity, opener),
            radioEntry(graph, coordinator, entity),
            share?.let { HitMenuEntry(Res.string.cd_share, MenuIcons.Share) { done(it) } },
        ),
    )
    return collectionActions(graph, coordinator, subject, menu, onPage)
}

/** Every song of [entity], an artist's album by album; none where its source has no pages. */
internal suspend fun tracksOf(graph: AppGraph, entity: CanonicalEntity, albums: Int = Int.MAX_VALUE): List<CanonicalTrack> {
    val sources = graph.core.sources
    val pages = sources.offer<EntityPagesCapability>(entity.uri)
    return when (entity) {
        is CanonicalTrack -> listOf(entity)
        is CanonicalAlbum -> pages?.albumTracks(entity.uri)
        is CanonicalArtist -> pages?.run { artistAlbums(entity.uri).take(albums).flatMap { albumTracks(it.uri) } }
        is CanonicalPlaylist -> sources.offer<PlaylistPagesCapability>(entity.uri)?.playlistTracks(entity.uri)
    }.orEmpty()
}

private fun itemsOf(graph: AppGraph, entity: CanonicalEntity): (suspend () -> List<PlayableItem>)? = when {
    // The device groups its songs by name, whatever the case, and an artist's own are fewer than its albums' songs.
    entity.uri.sourceType == LocalSource.SOURCE_TYPE && entity is CanonicalAlbum -> {
        { deviceSongs(graph) { it.album.equals(entity.title, ignoreCase = true) }.sortedBy { it.trackNumber ?: Int.MAX_VALUE }.map { it.toLocalMedia() } }
    }
    entity.uri.sourceType == LocalSource.SOURCE_TYPE && entity is CanonicalArtist -> {
        { deviceSongs(graph) { it.artist.equals(entity.name, ignoreCase = true) }.map { it.toLocalMedia() } }
    }
    entity is CanonicalPlaylist && graph.core.sources.offer<PlaylistPagesCapability>(entity.uri) == null -> null
    entity !is CanonicalPlaylist && graph.core.sources.offer<EntityPagesCapability>(entity.uri) == null -> null
    else -> {
        { graph.tracks.queue(tracksOf(graph, entity)).first }
    }
}

private suspend fun deviceSongs(graph: AppGraph, wanted: (MediaStoreItem) -> Boolean) = graph.mediaStore?.allItems().orEmpty().filter(wanted)

private fun artistEntry(entity: CanonicalEntity, opener: CanonicalOpener?): HitMenuEntry? {
    val artist = (entity as? CanonicalAlbum)?.artists?.firstOrNull() ?: return null
    val uri = artist.uri ?: return null
    return opener?.let { HitMenuEntry(Res.string.menu_go_to_artist, MenuIcons.GoToArtist) { done { it.open(CanonicalArtist(uri, artist.name)) } } }
}

private fun radioEntry(graph: AppGraph, coordinator: PlaybackCoordinator, entity: CanonicalEntity): HitMenuEntry? {
    if (entity !is CanonicalArtist || !graph.core.sources.canStartRadio(entity.uri)) return null
    return HitMenuEntry(Res.string.menu_start_radio, MenuIcons.Radio) {
        val seed = tracksOf(graph, entity, albums = 1).firstOrNull()
        if (seed != null && coordinator.startRadio(seed.uri)) null else Res.string.mix_empty
    }
}

private fun done(block: () -> Unit): Nothing? {
    block()
    return null
}

private fun CanonicalEntity.name(): String = when (this) {
    is CanonicalTrack -> title
    is CanonicalAlbum -> title
    is CanonicalArtist -> name
    is CanonicalPlaylist -> name
}

private fun CanonicalEntity.art(): String? = when (this) {
    is CanonicalTrack -> artworkUrl
    is CanonicalAlbum -> artworkUrl
    is CanonicalArtist -> artworkUrl
    is CanonicalPlaylist -> artworkUrl
}

private fun CanonicalEntity.artistLine(): String? = when (this) {
    is CanonicalTrack -> artistNames()
    is CanonicalAlbum -> artists.joinToString(", ") { it.name }.ifEmpty { null }
    is CanonicalArtist -> null
    is CanonicalPlaylist -> owner
}

/** The device's album called [title], as its groups by name are told to the shared menu and pages. */
internal fun deviceAlbum(title: String, artist: String?, art: String?) = CanonicalAlbum(
    MediaUri(LocalSource.SOURCE_TYPE, LocalSource.INSTANCE_ID, MediaEntityType.Album, title),
    title,
    artists = listOfNotNull(artist?.takeIf { it.isNotBlank() }?.let { ArtistRef(it, deviceArtist(it, null).uri) }),
    artworkUrl = art,
)

internal fun deviceArtist(name: String, art: String?) =
    CanonicalArtist(MediaUri(LocalSource.SOURCE_TYPE, LocalSource.INSTANCE_ID, MediaEntityType.Artist, name), name, artworkUrl = art)
