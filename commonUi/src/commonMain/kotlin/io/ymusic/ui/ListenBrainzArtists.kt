package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lb_artists
import io.ymusic.ui.resources.lb_artists_new
import io.ymusic.ui.resources.lb_artists_owned
import io.ymusic.ui.resources.lb_similar_to
import io.ymusic.ui.scrobble.LB_ARTISTS_REFRESH_MS
import io.ymusic.ui.scrobble.LbArtistPick
import io.ymusic.ui.scrobble.ListenBrainzApi
import io.ymusic.ui.scrobble.SavedLbArtists
import io.ymusic.ui.scrobble.ScrobbleService
import io.ymusic.ui.scrobble.decodeLbArtists
import io.ymusic.ui.scrobble.encodeLbArtists
import io.ymusic.ui.scrobble.recommendArtists
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerArtist
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** A suggested artist the user's sources already hold: on the server ([serverArtist], with its [art]) or the device ([song]). */
internal class OwnedArtist(val pick: LbArtistPick, val serverArtist: ServerArtist?, val song: MediaStoreItem?, val art: String?)

internal class ArtistSuggestions(val owned: List<OwnedArtist>, val missing: List<LbArtistPick>)

/** Where to look for a suggested artist, and what a tap on one does. */
internal class LbArtistActions(
    val server: MusicServer?,
    val local: Boolean,
    val onServerArtist: (ServerArtist) -> Unit,
    val onLocalArtist: (MediaStoreItem) -> Unit,
    /** Looks a new artist up online; null where no online source is active. */
    val onDiscover: ((String) -> Unit)?,
)

/**
 * Artists like the ones the user listens to most on ListenBrainz, split into the ones their sources already hold and
 * the ones to discover. Nothing without a ListenBrainz account.
 */
@Composable
internal fun ListenBrainzArtistsShelf(graph: AppGraph, coordinator: PlaybackCoordinator, actions: LbArtistActions) {
    val accounts by coordinator.scrobbling.accounts.collectAsState(emptyMap())
    val account = accounts[ScrobbleService.ListenBrainz] ?: return
    val log = remember { graph.logger?.fork("listenbrainz-artists") }
    var suggestions by remember(account, actions.server, actions.local) { mutableStateOf<ArtistSuggestions?>(null) }
    LaunchedEffect(account, actions.server, actions.local) {
        suggestions = try {
            val picks = savedOrFreshPicks(graph, account.secret, account.user)
            splitByOwnership(graph, actions, picks, log)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the suggested artists could not be loaded", e)
            null
        }
    }
    val shown = suggestions ?: return
    if (shown.owned.isEmpty() && shown.missing.isEmpty()) return
    ShelfTitle(stringResource(Res.string.lb_artists), null)
    if (shown.owned.isNotEmpty()) {
        SubTitle(stringResource(Res.string.lb_artists_owned))
        ShelfItems(shown.owned, key = { it.pick.artist.mbid }) { owned ->
            ArtistCard(owned.pick, owned.art) {
                owned.serverArtist?.let(actions.onServerArtist) ?: owned.song?.let(actions.onLocalArtist)
            }
        }
    }
    if (shown.missing.isNotEmpty()) {
        SubTitle(stringResource(Res.string.lb_artists_new))
        val discover = actions.onDiscover
        ShelfItems(shown.missing, key = { it.artist.mbid }) { pick ->
            ArtistCard(pick, null, discover?.let { { it(pick.artist.name) } })
        }
    }
}

private suspend fun splitByOwnership(graph: AppGraph, actions: LbArtistActions, picks: List<LbArtistPick>, log: Logger?): ArtistSuggestions = coroutineScope {
    val localSongs = if (actions.local) graph.mediaStore?.let { withContext(Dispatchers.IO) { it.allItems() } }.orEmpty() else emptyList()
    val localByArtist = localSongs.filter { !it.artist.isNullOrBlank() }.groupBy { matchKey(it.artist!!) }
    val server = actions.server
    val gate = Semaphore(4)
    val owned = picks.map { pick ->
        async {
            val key = matchKey(pick.artist.name)
            val onServer = server?.let { s ->
                gate.withPermit {
                    try {
                        s.search(pick.artist.name).artists.firstOrNull { matchKey(it.name) == key }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.fork("server-lookup")?.log(Logger.Level.INFO, "a suggested artist could not be looked up on the server", e)
                        null
                    }
                }
            }
            val song = localByArtist[key]?.firstOrNull()
            when {
                onServer != null -> OwnedArtist(pick, onServer, null, onServer.coverId?.let { id -> runCatching { server.coverUrl(id, 300) }.getOrNull() })
                song != null -> OwnedArtist(pick, null, song, localArtUrl(song))
                else -> null
            }
        }
    }.awaitAll()
    ArtistSuggestions(owned.filterNotNull(), picks.filterIndexed { index, _ -> owned[index] == null })
}

/** The saved suggestions while younger than two weeks, else fresh ones (saved unless empty, so no stats yet retries). */
private suspend fun savedOrFreshPicks(graph: AppGraph, token: String, user: String): List<LbArtistPick> {
    val now = Clock.System.now().toEpochMilliseconds()
    val saved = decodeLbArtists(graph.settings.flow(AppSettings.homeLbArtists).value)
    if (saved != null && saved.user == user && saved.picks.isNotEmpty() && now - saved.savedAtMs in 0 until LB_ARTISTS_REFRESH_MS) {
        return saved.picks
    }
    val fresh = recommendArtists(ListenBrainzApi(token), user)
    if (fresh.isNotEmpty()) graph.settings.put(AppSettings.homeLbArtists, encodeLbArtists(SavedLbArtists(now, user, fresh)))
    return fresh
}

@Composable
private fun SubTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = DesignColors.InkSecondary,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun ArtistCard(pick: LbArtistPick, art: String?, onClick: (() -> Unit)?) {
    val size = ArtistCardSize * LocalShelfLayout.current.scale
    Column(
        Modifier.width(size).clip(RoundedCornerShape(12.dp)).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(bottom = CardTextBottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size).clip(CircleShape).background(DesignColors.Placeholder), contentAlignment = Alignment.Center) {
            if (art != null) {
                ArtImage(art, CircleShape) { Initial(pick) }
            } else {
                Initial(pick)
            }
        }
        Text(
            pick.artist.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = CardTextInset, end = CardTextInset),
        )
        Text(
            stringResource(Res.string.lb_similar_to, pick.because),
            style = MaterialTheme.typography.bodySmall,
            color = DesignColors.InkSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = CardTextInset),
        )
    }
}

@Composable
private fun Initial(pick: LbArtistPick) {
    Text(
        pick.artist.name.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty(),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = DesignColors.PlaceholderIcon,
    )
}

private val ArtistCardSize = 112.dp
