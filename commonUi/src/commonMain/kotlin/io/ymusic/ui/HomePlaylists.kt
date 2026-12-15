package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.widgets.ArtShelfCard
import io.sonora.ui.widgets.HomeShelfHeader
import io.sonora.ui.widgets.NewShelfCard
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_playlists
import io.ymusic.ui.resources.mixed_new_title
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

/** Names a new, empty mixed playlist and hands its id to [onCreated]; songs join it from any song's menu. */
@Composable
internal fun NewMixedPlaylistDialog(graph: AppGraph, onDismiss: () -> Unit, onCreated: (Long) -> Unit) {
    val store = graph.mixedPlaylists ?: return
    PlaylistNameDialog(
        title = stringResource(Res.string.mixed_new_title),
        confirmLabel = stringResource(Res.string.playlist_create_confirm),
        initial = "",
        existingNames = emptyList(),
        onDismiss = onDismiss,
        onConfirm = { name -> onCreated(store.create(name, emptyList(), emptyList())) },
    )
}

private class HomePlaylistCard(val key: String, val title: String, val subtitle: String?, val art: String?, val icon: ImageVector, val open: () -> Unit) {
    val new get() = key.startsWith("new")
}

/**
 * The Home's own playlists, as a server's Home shows its: cards to make a playlist on this device or a smart playlist
 * over any sources, then the smart, mixed and device playlists.
 */
@Composable
internal fun HomePlaylistsShelf(
    graph: AppGraph,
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
    var creatingMixed by remember { mutableStateOf(false) }
    var created by remember { mutableStateOf(0) }
    var device by remember { mutableStateOf(emptyList<HomePlaylistCard>()) }
    var mixed by remember { mutableStateOf(emptyList<HomePlaylistCard>()) }
    val mixedLabel = stringResource(Res.string.mixed_playlist_label)
    LaunchedEffect(store, created) {
        device = try {
            store?.playlists().orEmpty().map { p -> HomePlaylistCard("d:${p.id}", p.name, null, null, Symbols.AutoMirrored.Outlined.QueueMusic) { onDevice(p.id, p.name) } }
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
                    HomePlaylistCard("m:${p.id}", p.name, mixedLabel, p.thumbnailUrl, Symbols.AutoMirrored.Outlined.QueueMusic) { onMixed(p.id) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "the mixed playlists could not be read", e)
                emptyList()
            }
        }
    }
    if (creatingPlain && store != null) {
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
    if (creatingMixed) NewMixedPlaylistDialog(graph, onDismiss = { creatingMixed = false }, onCreated = onMixed)

    val smartLabel = stringResource(Res.string.smart_desc)
    val cards = buildList {
        if (store != null) add(HomePlaylistCard("new", stringResource(Res.string.playlist_create_title), null, null, Symbols.Default.Add) { creatingPlain = true })
        if (mixedStore != null) {
            add(HomePlaylistCard("new-mixed", stringResource(Res.string.mixed_new_title), null, null, Symbols.Default.Add) { creatingMixed = true })
        }
        add(HomePlaylistCard("new-smart", stringResource(Res.string.smart_server_new), null, null, Symbols.Default.AutoAwesome) { creatingSmart = true })
        smart.forEach { p -> add(HomePlaylistCard("s:${p.id}", p.name, smartLabel, null, Symbols.Default.AutoAwesome) { onSmart(p.id) }) }
        addAll(mixed)
        addAll(device)
    }
    HomeShelfHeader(stringResource(Res.string.home_playlists), onSeeAll)
    ShelfItems(cards, key = { it.key }) { card ->
        if (card.new) NewShelfCard(card.icon, card.title, card.open) else ArtShelfCard(card.art, card.title, card.subtitle, card.icon, onClick = card.open)
    }
}
