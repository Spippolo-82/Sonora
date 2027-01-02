package io.ymusic.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.marks.favoriteItems
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.TrackMix
import io.sonora.core.spi.TrackMixCapability
import io.sonora.core.spi.capability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.shows
import io.sonora.ui.widgets.ArrangeSheet
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.auto.Toggled
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.mediaItemsByPlayHistoryCodes
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.quick_mix_device_random
import io.ymusic.ui.resources.quick_mix_device_top
import io.ymusic.ui.resources.quick_mix_edit
import io.ymusic.ui.resources.quick_mix_empty
import io.ymusic.ui.resources.quick_mix_most_played
import io.ymusic.ui.resources.quick_mix_random
import io.ymusic.ui.resources.quick_mix_rediscover
import io.ymusic.ui.resources.quick_mix_starred
import io.ymusic.ui.resources.quick_mix_year
import io.ymusic.ui.resources.quick_mixes
import io.ymusic.ui.server.playable
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode
import projectcommon.log.captureUnlessEnvironmental
import kotlin.time.Clock

private const val MIX_SIZE = 100
private const val SERVER_MIX = "server."
/** The favorites of every source; named as the server's own were, for the orders stored. */
private val FAVORITES_MIX = SERVER_MIX + TrackMix.Favorites.key
private const val SOURCE_MIX = "source:"

private val TrackMix.icon: ImageVector
    get() = when (this) {
        TrackMix.Random -> Symbols.Outlined.Shuffle
        TrackMix.Favorites -> Symbols.Filled.Favorite
        TrackMix.MostPlayed -> Symbols.Outlined.TrendingUp
    }

private val TrackMix.title: StringResource
    get() = when (this) {
        TrackMix.Random -> Res.string.quick_mix_random
        TrackMix.Favorites -> Res.string.quick_mix_starred
        TrackMix.MostPlayed -> Res.string.quick_mix_most_played
    }

/** One button of the Quick mixes row; [key] is its stable name in [AppSettings.homeQuickMixes]. */
internal class QuickMix(val key: String, val icon: ImageVector, val title: StringResource?, val name: String?, val onByDefault: Boolean)

private fun builtIn(key: String, icon: ImageVector, title: StringResource, on: Boolean = true) = QuickMix(key, icon, title, null, on)

/** The mixes the sources at hand can play: the built-in ones first, then each playlist. */
private suspend fun availableMixes(graph: AppGraph, server: MusicServer?, showServer: Boolean, showLocal: Boolean, hearts: Boolean): List<QuickMix> {
    val out = mutableListOf<QuickMix>()
    if (showServer && server != null) {
        graph.core.sources[ServerSource.SOURCE_TYPE, ServerSource.instanceId(server.account)]?.capability<TrackMixCapability>()?.mixes.orEmpty()
            .forEach { mix -> out += builtIn(SERVER_MIX + mix.key, mix.icon, mix.title) }
    }
    if (hearts && out.none { it.key == FAVORITES_MIX }) out += builtIn(FAVORITES_MIX, TrackMix.Favorites.icon, TrackMix.Favorites.title)
    val store = graph.mediaStore
    val history = graph.playHistory
    if (showLocal && store != null) {
        out += builtIn("local.shuffle", Symbols.Outlined.Shuffle, Res.string.quick_mix_device_random, on = !showServer)
        if (history != null) {
            out += builtIn("local.top", Symbols.Outlined.TrendingUp, Res.string.quick_mix_device_top, on = !showServer)
            out += builtIn("local.rediscover", Symbols.Outlined.History, Res.string.quick_mix_rediscover)
        }
    }
    if (history != null) out += builtIn("year.top", Symbols.Default.AutoAwesome, Res.string.quick_mix_year)
    if (showServer && server != null) {
        val playlists = try {
            server.playlists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("quick-mixes")?.log(Logger.Level.WARN, "the server's playlists could not be listed; the other mixes stay", e)
            emptyList()
        }
        playlists.forEach { out += QuickMix("server.playlist:${it.id}", Symbols.AutoMirrored.Outlined.QueueMusic, null, it.name, false) }
    }
    for (source in graph.core.sources.otherLibraries()) {
        source.capability<TrackMixCapability>()?.mixes.orEmpty().forEach { mix ->
            out += QuickMix("$SOURCE_MIX${source.sourceType}/${source.id}/${mix.key}", mix.icon, null, "${getString(mix.title)} · ${source.displayName}", false)
        }
    }
    if (showLocal && store != null) {
        store.playlists().forEach { out += QuickMix("playlist:${it.id}", Symbols.AutoMirrored.Outlined.QueueMusic, null, it.name, false) }
        smartPlaylistNames(graph).forEach { (id, name) -> out += QuickMix("smart:$id", Symbols.Default.AutoAwesome, null, name, false) }
    }
    return out
}

/** The stored order ("key" on, "-key" off), then the mixes it does not name, each as its default says. */
private fun arrangeMixes(stored: String, all: List<QuickMix>): List<Toggled<QuickMix>> {
    val listed = stored.split(',').filter { it.isNotBlank() }.mapNotNull { token ->
        all.firstOrNull { it.key == token.removePrefix("-") }?.let { Toggled(it, !token.startsWith('-')) }
    }.distinctBy { it.item.key }
    return listed + all.filter { mix -> listed.none { it.item.key == mix.key } }.map { Toggled(it, it.onByDefault) }
}

/** Starts [mix]; false when it has nothing to play. */
private suspend fun playMix(graph: AppGraph, coordinator: PlaybackCoordinator, server: MusicServer?, mix: QuickMix, shows: (MediaUri) -> Boolean): Boolean {
    val key = mix.key
    val from = mix.name
    suspend fun playMix(capability: TrackMixCapability?): Boolean {
        val wanted = capability?.mixes?.firstOrNull { key.endsWith(it.key) } ?: return false
        val items = graph.tracks.queue(capability.mixTracks(wanted, MIX_SIZE)).first
        coordinator.playItems(items, from = from)
        return items.isNotEmpty()
    }
    val serverMixes: () -> TrackMixCapability? = { server?.let { graph.core.sources[ServerSource.SOURCE_TYPE, ServerSource.instanceId(it.account)]?.capability() } }
    when {
        key == FAVORITES_MIX -> {
            val listed = serverMixes()?.takeIf { TrackMix.Favorites in it.mixes }
            val items = favoriteItems(graph, listed, MIX_SIZE, shows)
            if (items.isNotEmpty()) coordinator.playItems(items, from = from)
            return items.isNotEmpty()
        }
        key.startsWith(SOURCE_MIX) -> {
            val (type, id) = key.removePrefix(SOURCE_MIX).substringBeforeLast('/').let { it.substringBefore('/') to it.substringAfter('/') }
            return playMix(graph.core.sources[type, id]?.capability())
        }
        key.startsWith("server.playlist:") -> server?.let { s -> s.playable(s.playlistSongs(key.substringAfter(':'))) }.orEmpty()
            .also { if (it.isNotEmpty()) coordinator.playServer(it, 0, from = from) }
        key.startsWith(SERVER_MIX) -> return playMix(serverMixes())
        key.startsWith("smart:") -> {
            val songs = key.substringAfter(':').toLongOrNull()?.let { smartPlaylistSongs(graph, it) }?.takeIf { it.items.isNotEmpty() } ?: return false
            coordinator.playMixed(songs, 0)
            return true
        }
        key.startsWith("local.") || key.startsWith("playlist:") -> {
            val store = graph.mediaStore ?: return false
            val songs = when {
                key == "local.shuffle" -> store.allItems().shuffled().take(MIX_SIZE)
                key == "local.top" -> graph.playHistory?.localTopChart(MIX_SIZE)?.let { mediaItemsByPlayHistoryCodes(store.allItems(), it) }.orEmpty()
                key == "local.rediscover" -> graph.playHistory?.localRediscover(limit = MIX_SIZE)?.let { mediaItemsByPlayHistoryCodes(store.allItems(), it) }.orEmpty().shuffled()
                else -> key.substringAfter(':').toLongOrNull()?.let { id -> store.playlistItemDetails(id).map { it.mediaItem } }.orEmpty()
            }
            if (songs.isEmpty()) return false
            coordinator.playLocal(songs, 0, from = from)
            return true
        }
        key == "year.top" -> {
            val log = graph.playHistory?.listens ?: return false
            val zone = TimeZone.currentSystemDefault()
            val year = Clock.System.now().toLocalDateTime(zone).year
            val listens = log.between(LocalDate(year, 1, 1).atStartOfDayIn(zone).toEpochMilliseconds(), Clock.System.now().toEpochMilliseconds())
            val items = yearRecapOf(year, listens, zone).playlist.take(MIX_SIZE)
            if (items.isEmpty()) return false
            coordinator.playItems(items, from = from)
            return true
        }
        else -> return false
    }.let { return it.isNotEmpty() }
}

/** The Home's row of one-tap mixes, with a button to choose and order them. */
@Composable
internal fun QuickMixesRow(graph: AppGraph, coordinator: PlaybackCoordinator, server: MusicServer?, active: ActiveSources) {
    val showServer = server != null && active.isOn(server.account)
    val showLocal = active.local && graph.mediaStore != null
    val shows = remember(graph, active) { { uri: MediaUri -> active.shows(graph, uri) } }
    val hearts by remember(graph, shows) { graph.marks.hearts().map { all -> all.any { it.entityType == MediaEntityType.Track && shows(it) && !graph.episodes.has(it) } }.distinctUntilChanged() }.collectAsState(null)
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val log = remember { graph.logger?.fork("quick-mixes") }
    var all by remember { mutableStateOf<List<QuickMix>?>(null) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(server, showServer, showLocal, hearts, editing) {
        val kept = hearts ?: return@LaunchedEffect
        all = try {
            availableMixes(graph, server, showServer, showLocal, kept)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the quick mixes could not list the playlists", e)
            availableMixes(graph, null, false, false, kept)
        }
    }
    val stored by remember(graph) { graph.settings.flow(AppSettings.homeQuickMixes) }.collectAsStateWithLifecycle()
    val mixes = all ?: return
    val shown = remember(stored, mixes) { arrangeMixes(stored, mixes).filter { it.on }.map { it.item } }
    var playing by remember { mutableStateOf<String?>(null) }
    LazyRow(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(shown.size, key = { shown[it].key }) { index ->
            val mix = shown[index]
            val label = mix.name ?: stringResource(mix.title!!)
            val interaction = remember { MutableInteractionSource() }
            FilledTonalButton(
                onClick = {
                    if (playing != null) return@FilledTonalButton
                    playing = mix.key
                    scope.launch {
                        try {
                            if (!playMix(graph, coordinator, server.takeIf { showServer }, QuickMix(mix.key, mix.icon, mix.title, label, mix.onByDefault), shows)) {
                                snackbar(getString(Res.string.quick_mix_empty))
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            log?.captureUnlessEnvironmental(TechnicalException("E60073", "a quick mix could not start", cause = e))
                            snackbar(errorText(e.errorCode() ?: "E60073").load())
                        } finally {
                            playing = null
                        }
                    }
                },
                shape = expressivePressShape(interaction, rest = 24.dp, pressed = 12.dp),
                interactionSource = interaction,
            ) {
                Icon(mix.icon, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        item(key = "edit") {
            FilledTonalIconButton(onClick = { editing = true }) {
                Icon(Symbols.Outlined.Edit, stringResource(Res.string.quick_mix_edit), Modifier.size(20.dp))
            }
        }
    }
    if (editing) QuickMixesDialog(graph, mixes) { editing = false }
}

@Composable
private fun QuickMixesDialog(graph: AppGraph, all: List<QuickMix>, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val stored by remember(graph) { graph.settings.flow(AppSettings.homeQuickMixes) }.collectAsStateWithLifecycle()
    val list = remember(stored, all) { arrangeMixes(stored, all) }
    ArrangeSheet(
        title = stringResource(Res.string.quick_mixes),
        entries = list,
        key = { it.item.key },
        shown = { it.on },
        withShown = { entry, on -> entry.copy(on = on) },
        onChange = { next -> scope.launch { graph.settings.put(AppSettings.homeQuickMixes, next.stored { it.key }) } },
        onDismiss = onDismiss,
        onReset = { scope.launch { graph.settings.put(AppSettings.homeQuickMixes, "") } },
        icon = { rememberVectorPainter(it.item.icon) },
    ) { entry -> entry.item.name ?: stringResource(entry.item.title!!) }
}
