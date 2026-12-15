package io.sonora.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.HomeFeedCapability
import io.sonora.core.spi.HomeShelf
import io.sonora.core.spi.observeOffers
import io.sonora.core.spi.offers
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.ServerAccount
import io.sonora.ui.sources.CanonicalOpener
import io.sonora.ui.sources.menuKeyOf
import io.sonora.ui.widgets.ArtShelfCard
import io.sonora.ui.widgets.HomeShelfHeader
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalShelfRefresh
import io.ymusic.ui.MergedHomeSource
import io.ymusic.ui.ShelfItems
import io.ymusic.ui.errorMessage
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_source_failed
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.server_home_starred
import kmpcommon.log.Logger
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** What one source's Home feed answered: null shelves while it loads. */
private class FeedAnswer(val shelves: List<HomeShelf>?, val error: Throwable? = null)

/**
 * The Home shelves of every switched-on source in [sources] whose key is not in [shownElsewhere], asked together
 * through [io.sonora.core.spi.SourceQueries.homeFeedsEach]: a source switched off, not set up or offering no Home
 * feed is never asked. Each source shows under its name as soon as it answers; one that fails shows why, with a
 * retry, and leaves the others in place.
 */
@Composable
internal fun SourceFeedShelves(
    graph: AppGraph,
    sources: List<MergedHomeSource>,
    shownElsewhere: Set<String>,
    servers: List<ServerAccount>,
    opener: CanonicalOpener,
    onOpenSource: (String) -> Unit,
) {
    val queries = graph.core.queries
    val offering by remember(queries) { queries.observeOffers<HomeFeedCapability>() }
        .collectAsStateWithLifecycle(queries.offers<HomeFeedCapability>().map { it.source })
    val wanted = sources.map { it.key }.toSet() - shownElsewhere
    val asked = offering.mapNotNull { menuKeyOf(it, servers) }.filter { it in wanted }.toSet()
    if (asked.isEmpty()) return
    val refresh = LocalShelfRefresh.current
    val attempt = refresh?.attempt ?: 0
    val answers = remember { mutableStateMapOf<String, FeedAnswer>() }
    var retries by remember { mutableIntStateOf(0) }
    LaunchedEffect(asked, servers, attempt, retries) {
        answers.keys.retainAll(asked)
        asked.forEach { key -> if (answers[key]?.shelves.isNullOrEmpty()) answers[key] = FeedAnswer(null) }
        queries.homeFeedsEach { menuKeyOf(it, servers) in asked }.collect { answer ->
            val key = menuKeyOf(answer.source, servers) ?: return@collect
            val shelves = answer.value
            answers[key] = if (shelves != null) {
                FeedAnswer(shelves)
            } else {
                graph.logger?.fork("merged-home", mapOf("source" to key))?.log(Logger.Level.WARN, "a source's Home feed failed", answer.error)
                FeedAnswer(answers[key]?.shelves?.takeIf { it.isNotEmpty() } ?: emptyList(), answer.error)
            }
        }
    }
    sources.filter { it.key in asked }.forEach { source ->
        val answer = answers[source.key]
        if (answer?.shelves?.isEmpty() == true && answer.error == null) return@forEach
        SourceHeader(source) { onOpenSource(source.key) }
        when {
            answer?.shelves == null -> ShelfLoading()
            answer.error != null && answer.shelves.isEmpty() -> FeedFailedRow(source.title, answer.error) { retries++ }
            else -> answer.shelves.forEach { shelf -> FeedShelf(shelf, opener) }
        }
    }
}

@Composable
private fun FeedShelf(shelf: HomeShelf, opener: CanonicalOpener) {
    if (shelf.items.isEmpty()) return
    HomeShelfHeader(shelfTitle(shelf)?.let { stringResource(it) } ?: shelf.title, onSeeAll = null)
    val tracks = remember(shelf) { shelf.items.filterIsInstance<CanonicalTrack>() }
    ShelfItems(shelf.items, key = { it.uri.toString() }) { entity ->
        val (title, subtitle) = entity.lines()
        ArtShelfCard(entity.art(), title, subtitle, entity.placeholder(), round = entity is CanonicalArtist) {
            if (entity is CanonicalTrack) opener.play(tracks, tracks.indexOf(entity)) else opener.open(entity)
        }
    }
}

/** The app's own name for a shelf a server source names by its album order. */
private fun shelfTitle(shelf: HomeShelf): StringResource? = when (shelf.id) {
    "albums." + AlbumSort.Recent.name -> Res.string.server_home_recent
    "albums." + AlbumSort.MostPlayed.name -> Res.string.server_home_most_played
    "albums." + AlbumSort.Random.name -> Res.string.server_home_random
    "albums." + AlbumSort.Starred.name -> Res.string.server_home_starred
    else -> null
}

private fun CanonicalEntity.lines(): Pair<String, String?> = when (this) {
    is CanonicalTrack -> title to artists.joinToString(", ") { it.name }.ifEmpty { null }
    is CanonicalAlbum -> title to artists.joinToString(", ") { it.name }.ifEmpty { null }
    is CanonicalArtist -> name to null
    is CanonicalPlaylist -> name to owner
}

private fun CanonicalEntity.art(): String? = when (this) {
    is CanonicalTrack -> artworkUrl
    is CanonicalAlbum -> artworkUrl
    is CanonicalArtist -> artworkUrl
    is CanonicalPlaylist -> artworkUrl
}

private fun CanonicalEntity.placeholder() = when (this) {
    is CanonicalTrack -> Symbols.Outlined.MusicNote
    is CanonicalAlbum -> Symbols.Outlined.Album
    is CanonicalArtist -> Symbols.Outlined.Person
    is CanonicalPlaylist -> Symbols.AutoMirrored.Outlined.QueueMusic
}

/** A source whose Home feed failed with nothing to show: its name, why as a category or a code, and a retry. */
@Composable
private fun FeedFailedRow(title: String, error: Throwable, onRetry: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onRetry).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(Symbols.Outlined.ErrorOutline, null, tint = DesignColors.InkSecondary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.library_source_failed, title), style = TextStyle(fontSize = 14.sp, color = DesignColors.Ink))
            Text(errorMessage(error.errorCode() ?: "E60085"), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary))
        }
    }
}
