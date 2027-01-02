package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.ui.library.HitMenu
import io.sonora.ui.library.MenuSubject
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.library.collectionActions
import io.sonora.ui.widgets.ArtShelfCard
import io.sonora.ui.widgets.HomeShelfHeader
import io.sonora.ui.widgets.NewShelfCard
import io.ymusic.player.PlayableItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_playlists
import io.ymusic.ui.resources.mixed_playlist_label
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.smart_desc
import io.ymusic.ui.resources.smart_server_new
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.onStart
import org.jetbrains.compose.resources.stringResource

private class HomePlaylistCard(val key: String, val title: String, val subtitle: String?, val art: String?, val icon: ImageVector, val items: (suspend () -> List<PlayableItem>)? = null, val open: () -> Unit) {
    val new get() = key.startsWith("new")
}

/**
 * The Home's own playlists, as a server's Home shows its: cards to make a playlist (kept wherever the user picks) or a
 * smart playlist over any sources, then the smart and mixed playlists and, with [showDevice], the device's.
 */
@Composable
internal fun HomePlaylistsShelf(
    graph: AppGraph,
    showDevice: Boolean,
    onSmart: (Long) -> Unit,
    onMixed: (Long) -> Unit,
    onDevice: (Long, String) -> Unit,
    onSeeAll: () -> Unit,
) {
    val log = remember(graph) { graph.logger?.fork("home-playlists") }
    val store = graph.mediaStore
    val mixedStore = graph.mixedPlaylists
    val smart by remember(graph) { graph.smartPlaylists.playlists }.collectAsState(graph.smartPlaylists.all())
    var creatingPlain by remember { mutableStateOf(false) }
    var creatingSmart by remember { mutableStateOf(false) }
    var created by remember { mutableStateOf(0) }
    var device by remember { mutableStateOf(emptyList<HomePlaylistCard>()) }
    var mixed by remember { mutableStateOf(emptyList<HomePlaylistCard>()) }
    val mixedLabel = stringResource(Res.string.mixed_playlist_label)
    LaunchedEffect(store, created) {
        device = try {
            store?.playlists().orEmpty().map { p -> HomePlaylistCard("d:${p.id}", p.name, null, null, Symbols.AutoMirrored.Outlined.QueueMusic, { store?.playlistItemDetails(p.id).orEmpty().map { it.mediaItem.toLocalMedia() } }) { onDevice(p.id, p.name) } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the device playlists could not be read", e)
            emptyList()
        }
    }
    LaunchedEffect(mixedStore) {
        (mixedStore?.changes ?: emptyFlow()).onStart { emit(Unit) }.collect {
            mixed = try {
                mixedStore?.playlists().orEmpty().map { p ->
                    HomePlaylistCard("m:${p.id}", p.name, mixedLabel, p.thumbnailUrl, Symbols.AutoMirrored.Outlined.QueueMusic, { mixedStore?.load(p.id)?.let { graph.serverRefs.refreshed(it.items, it.serverRefs) }.orEmpty() }) { onMixed(p.id) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "the mixed playlists could not be read", e)
                emptyList()
            }
        }
    }
    val adder = io.sonora.ui.playlists.LocalPlaylistAdder.current
    if (creatingPlain && adder != null) {
        io.sonora.ui.playlists.NewPlaylistSheet(adder, songs = null, onDismiss = { creatingPlain = false }) { target ->
            if (target is io.sonora.ui.playlists.PlaylistTarget.Sonora) onMixed(target.id) else created++
        }
    } else if (creatingPlain && store != null) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = device.map { it.title },
            onDismiss = { creatingPlain = false },
            onConfirm = { name ->
                store.createPlaylist(name)
                created++
            },
        )
    }
    if (creatingSmart) SmartPlaylistSheet(graph, initial = null, onDismiss = { creatingSmart = false })

    val smartLabel = stringResource(Res.string.smart_desc)
    val cards = buildList {
        if (adder != null || store != null) add(HomePlaylistCard("new", stringResource(Res.string.playlist_create_title), null, null, Symbols.Default.Add) { creatingPlain = true })
        add(HomePlaylistCard("new-smart", stringResource(Res.string.smart_server_new), null, null, Symbols.Default.AutoAwesome) { creatingSmart = true })
        smart.forEach { p -> add(HomePlaylistCard("s:${p.id}", p.name, smartLabel, null, Symbols.Default.AutoAwesome, { smartPlaylistSongs(graph, p.id)?.items.orEmpty() }) { onSmart(p.id) }) }
        addAll(mixed)
        if (showDevice) addAll(device)
    }
    HomeShelfHeader(stringResource(Res.string.home_playlists), onSeeAll)
    ShelfItems(cards, key = { it.key }) { card ->
        if (card.new) NewShelfCard(card.icon, card.title, card.open) else ArtShelfCard(card.art, card.title, card.subtitle, card.icon, menu = card.items?.let { playlistMenu(card.title, card.subtitle, card.art, it) }, onClick = card.open)
    }
}

@Composable
private fun playlistMenu(title: String, subtitle: String?, art: String?, items: suspend () -> List<PlayableItem>): ItemActions? =
    LocalPlayback.current?.let { collectionActions(it.graph, it, MenuSubject(title, subtitle, art = art), HitMenu(items)) }
