@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.ymusic.ui.server

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.LocalShelfLayout
import io.ymusic.ui.LocalShelfRefresh
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PageSlide
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ServerAlbumsCodec
import io.ymusic.ui.ServerPage
import io.ymusic.ui.ServerReveal
import io.ymusic.ui.ShelfItems
import io.ymusic.ui.ShelfRefresh
import io.ymusic.ui.ShelfTitleStyle
import io.ymusic.ui.StaleShelvesNotice
import io.ymusic.ui.SwipeAction
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.hasUsableDownloadLocation
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.pickDownloadFolder
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.artist_about
import io.ymusic.ui.resources.artist_less
import io.ymusic.ui.resources.artist_more
import io.ymusic.ui.resources.artist_similar
import io.ymusic.ui.resources.artist_wikipedia
import io.ymusic.ui.resources.detail_minutes
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import io.ymusic.ui.resources.home_playlists
import io.ymusic.ui.resources.lib_album_artists
import io.ymusic.ui.resources.lib_genres
import io.ymusic.ui.resources.lib_recently_played
import io.ymusic.ui.resources.menu_add_to_mixed
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.menu_remove_from_playlist
import io.ymusic.ui.resources.menu_rename
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.resources.nd_album_count
import io.ymusic.ui.resources.nd_back
import io.ymusic.ui.resources.nd_bad_credentials
import io.ymusic.ui.resources.nd_connection_error
import io.ymusic.ui.resources.nd_download
import io.ymusic.ui.resources.nd_download_none
import io.ymusic.ui.resources.nd_download_queued
import io.ymusic.ui.resources.nd_downloaded
import io.ymusic.ui.resources.nd_empty
import io.ymusic.ui.resources.nd_load_more
import io.ymusic.ui.resources.nd_password
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.nd_search_hint
import io.ymusic.ui.resources.nd_server_url
import io.ymusic.ui.resources.nd_server_url_hint
import io.ymusic.ui.resources.nd_shuffle
import io.ymusic.ui.resources.nd_sign_in
import io.ymusic.ui.resources.nd_song_count
import io.ymusic.ui.resources.nd_songs
import io.ymusic.ui.resources.nd_sort_artist
import io.ymusic.ui.resources.nd_sort_most_played
import io.ymusic.ui.resources.nd_sort_name
import io.ymusic.ui.resources.nd_sort_random
import io.ymusic.ui.resources.nd_sort_recent
import io.ymusic.ui.resources.nd_sort_starred
import io.ymusic.ui.resources.nd_sort_year
import io.ymusic.ui.resources.nd_tab_albums
import io.ymusic.ui.resources.nd_tab_artists
import io.ymusic.ui.resources.nd_tab_playlists
import io.ymusic.ui.resources.nd_username
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.rating_menu
import io.ymusic.ui.resources.server_add_cancel
import io.ymusic.ui.resources.server_edit_save
import io.ymusic.ui.resources.server_edit_title
import io.ymusic.ui.resources.server_home_auto
import io.ymusic.ui.resources.server_home_auto_hint
import io.ymusic.ui.resources.server_home_most_played
import io.ymusic.ui.resources.server_home_probe_hint
import io.ymusic.ui.resources.server_home_random
import io.ymusic.ui.resources.server_home_recent
import io.ymusic.ui.resources.server_home_starred
import io.ymusic.ui.resources.server_home_title
import io.ymusic.ui.resources.server_home_url
import io.ymusic.ui.resources.server_home_url_hint
import io.ymusic.ui.resources.server_home_wifi
import io.ymusic.ui.resources.server_home_wifi_current
import io.ymusic.ui.resources.server_home_wifi_hint
import io.ymusic.ui.resources.server_home_wifi_unreadable
import io.ymusic.ui.resources.server_kind
import io.ymusic.ui.resources.server_login_title
import io.ymusic.ui.resources.server_name_optional
import io.ymusic.ui.resources.server_plex_hint
import io.ymusic.ui.resources.server_see_all
import io.ymusic.ui.resources.smart_edit
import io.ymusic.ui.resources.smart_server_foreign
import io.ymusic.ui.resources.smart_server_new
import io.ymusic.ui.resources.tag_album
import io.ymusic.ui.resources.tag_artist
import io.ymusic.ui.resources.tag_title
import kmpcommon.log.Logger
import kmpcommon.log.info
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private sealed interface ServerRoute {
    /** Every album, in [sort] (the server's first order when null). */
    data class Albums(val sort: AlbumSort?) : ServerRoute
    data object Artists : ServerRoute
    data object AlbumArtists : ServerRoute
    data object Genres : ServerRoute

    /** A filtered list: Songs, Favorites, a genre, Recently played; [title] heads it. */
    data class Browse(
        val title: String,
        val kind: BrowseKind,
        val songSort: SongSort? = null,
        val albumSort: AlbumSort? = null,
        val filter: LibraryFilter = LibraryFilter(),
    ) : ServerRoute
    data object Playlists : ServerRoute
    data class Album(val album: ServerAlbum) : ServerRoute
    data class Artist(val artist: ServerArtist) : ServerRoute
    data class Playlist(val playlist: ServerPlaylist) : ServerRoute
}

private val sortLabels = mapOf(
    AlbumSort.Recent to Res.string.nd_sort_recent,
    AlbumSort.Name to Res.string.nd_sort_name,
    AlbumSort.Artist to Res.string.nd_sort_artist,
    AlbumSort.Year to Res.string.nd_sort_year,
    AlbumSort.Random to Res.string.nd_sort_random,
    AlbumSort.MostPlayed to Res.string.nd_sort_most_played,
    AlbumSort.Starred to Res.string.nd_sort_starred,
)

/** What went wrong, in the words the screen shows. */
internal fun errorText(error: Throwable): StringResource =
    if (error is ServerAuthException) Res.string.nd_bad_credentials else Res.string.nd_connection_error

@Composable
fun ServerScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    page: ServerPage = ServerPage.Home,
) {
    val settings = graph.settings
    LaunchedEffect(settings) { ServerSettings.migrate(settings) }
    val flow = remember(settings) { ServerSettings.accountFlow(settings) }
    val account by flow.collectAsState(ServerSettings.account(settings))
    val scope = rememberCoroutineScope()

    val signedIn = account
    if (signedIn == null) {
        ServerAccountForm(settings, editing = null, onCancel = null) { ServerSettings.save(settings, it) }
        return
    }
    val server = remember(signedIn) { MusicServer.create(signedIn, settings) }
    ServerBrowser(
        graph = graph,
        server = server,
        coordinator = coordinator,
        page = page,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerAccountForm(
    settings: SettingsStore,
    editing: ServerAccount?,
    onCancel: (() -> Unit)?,
    onSignedIn: suspend (ServerAccount) -> Unit,
) {
    val last = remember(settings) { ServerSettings.lastServer(settings) }
    var kind by remember { mutableStateOf(editing?.kind ?: last.first) }
    var url by remember { mutableStateOf(editing?.baseUrl ?: last.second) }
    var user by remember { mutableStateOf(editing?.username ?: last.third) }
    var password by remember { mutableStateOf(editing?.password.orEmpty()) }
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var autoLocal by remember { mutableStateOf(editing?.autoLocal == true) }
    var localUrl by remember { mutableStateOf(editing?.localUrl.orEmpty()) }
    var homeWifi by remember { mutableStateOf(editing?.homeWifi.orEmpty().joinToString(", ")) }
    var wifiUnreadable by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<StringResource?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(if (editing == null) Res.string.server_login_title else Res.string.server_edit_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        var picking by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded = picking, onExpandedChange = { picking = it }) {
            OutlinedTextField(
                value = kind.label,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(Res.string.server_kind)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = picking) },
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = picking, onDismissRequest = { picking = false }) {
                ServerKind.entries.forEach { k ->
                    DropdownMenuItem(
                        text = { Text(k.label) },
                        onClick = {
                            kind = k
                            picking = false
                        },
                    )
                }
            }
        }
        if (kind == ServerKind.Plex) {
            Text(stringResource(Res.string.server_plex_hint), style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(
            value = url,
            onValueChange = { url = it.trim() },
            label = { Text(stringResource(Res.string.nd_server_url)) },
            placeholder = { Text(stringResource(Res.string.nd_server_url_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = user,
            onValueChange = { user = it.trim() },
            label = { Text(stringResource(Res.string.nd_username)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(Res.string.nd_password)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(Res.string.server_name_optional)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(Res.string.server_home_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        Row(
            Modifier.fillMaxWidth().toggleable(value = autoLocal, role = Role.Switch) { autoLocal = it },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.server_home_auto), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(Res.string.server_home_auto_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            CompactSwitch(autoLocal)
        }
        if (autoLocal) {
            OutlinedTextField(
                value = localUrl,
                onValueChange = { localUrl = it.trim() },
                label = { Text(stringResource(Res.string.server_home_url)) },
                placeholder = { Text(stringResource(Res.string.server_home_url_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            if (HomeNetwork.namesWifi) {
                OutlinedTextField(
                    value = homeWifi,
                    onValueChange = { homeWifi = it },
                    label = { Text(stringResource(Res.string.server_home_wifi)) },
                    supportingText = { Text(stringResource(Res.string.server_home_wifi_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = {
                    scope.launch {
                        val current = if (HomeNetwork.requestAccess()) HomeNetwork.wifiName() else null
                        wifiUnreadable = current == null
                        if (current != null && current !in homeWifiNames(homeWifi)) {
                            homeWifi = (homeWifiNames(homeWifi) + current).joinToString(", ")
                        }
                    }
                }) {
                    Icon(Symbols.Outlined.Home, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.server_home_wifi_current))
                }
                if (wifiUnreadable) {
                    Text(stringResource(Res.string.server_home_wifi_unreadable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
            Text(stringResource(Res.string.server_home_probe_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        Button(
            enabled = !busy && url.isNotEmpty() && user.isNotEmpty() && password.isNotEmpty(),
            onClick = {
                busy = true
                error = null
                val account = ServerAccount(
                    kind, normalizeBaseUrl(url), user, password,
                    id = editing?.id.orEmpty(),
                    name = name.trim(),
                    localUrl = localUrl.takeIf { it.isNotBlank() }?.let(::normalizeBaseUrl).orEmpty(),
                    homeWifi = homeWifiNames(homeWifi),
                    autoLocal = autoLocal && localUrl.isNotBlank(),
                )
                scope.launch {
                    try {
                        signInAnywhere(account, settings)
                        onSignedIn(account)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = errorText(e)
                    } finally {
                        busy = false
                    }
                }
            },
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Text(stringResource(if (editing == null) Res.string.nd_sign_in else Res.string.server_edit_save))
            }
        }
        if (onCancel != null) {
            TextButton(onClick = onCancel) { Text(stringResource(Res.string.server_add_cancel)) }
        }
    }
}

private fun homeWifiNames(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/** Signs in at the main address, or, from inside a home network that can't reach it, at the home one. */
private suspend fun signInAnywhere(account: ServerAccount, settings: SettingsStore) {
    try {
        MusicServer.create(account, settings).signIn()
    } catch (e: CancellationException) {
        throw e
    } catch (e: ServerAuthException) {
        throw e
    } catch (e: Exception) {
        if (!account.autoLocal || account.localUrl.isBlank()) throw e
        MusicServer.create(account.copy(baseUrl = account.localUrl, mainUrl = account.baseUrl), settings).signIn()
    }
}

@Composable
private fun ServerBrowser(
    graph: AppGraph,
    server: MusicServer,
    coordinator: PlaybackCoordinator,
    page: ServerPage,
) {
    val stack = remember(server, page) { mutableStateListOf<ServerRoute>() }
    NestedBackHandler(enabled = stack.isNotEmpty()) { stack.removeAt(stack.lastIndex) }
    val playlistEdits = LocalServerPlaylists.current
    val addToPlaylistLabel = stringResource(Res.string.menu_add_to_playlist)
    val removeFromPlaylistLabel = stringResource(Res.string.menu_remove_from_playlist)
    val renameLabel = stringResource(Res.string.menu_rename)
    val deleteLabel = stringResource(Res.string.menu_delete_playlist)
    val editRulesLabel = stringResource(Res.string.smart_edit)
    val favoritesLabel = stringResource(Res.string.nd_sort_starred)
    val albumsLabel = stringResource(Res.string.nd_tab_albums)
    val songsLabel = stringResource(Res.string.nd_songs)
    val recentLabel = stringResource(Res.string.lib_recently_played)
    var renamingPlaylist by remember(server) { mutableStateOf<ServerPlaylist?>(null) }
    var deletingPlaylist by remember(server) { mutableStateOf<ServerPlaylist?>(null) }
    var creatingPlaylist by remember(server) { mutableStateOf(false) }
    renamingPlaylist?.let { playlist ->
        ServerRenamePlaylistDialog(server, playlist, onDismiss = { renamingPlaylist = null }) { name ->
            val at = stack.indexOfLast { it is ServerRoute.Playlist && it.playlist.id == playlist.id }
            if (at >= 0) stack[at] = ServerRoute.Playlist(playlist.copy(name = name))
        }
    }
    deletingPlaylist?.let { playlist ->
        ServerDeletePlaylistSheet(server, playlist, onDismiss = { deletingPlaylist = null }) {
            stack.removeAll { it is ServerRoute.Playlist && it.playlist.id == playlist.id }
        }
    }
    if (creatingPlaylist) {
        ServerNewPlaylistDialog(server, emptyList(), onDismiss = { creatingPlaylist = false }) { stack.add(ServerRoute.Playlist(it)) }
    }
    val reveal by coordinator.serverReveal.collectAsState()
    LaunchedEffect(reveal, stack) {
        val route = when (val target = reveal ?: return@LaunchedEffect) {
            is ServerReveal.Album -> ServerRoute.Album(target.album)
            is ServerReveal.Artist -> ServerRoute.Artist(target.artist)
            is ServerReveal.Playlist -> ServerRoute.Playlist(target.playlist)
            ServerReveal.Root -> null
        }
        coordinator.serverReveal.value = null
        stack.clear()
        route?.let(stack::add)
    }

    val scope = rememberCoroutineScope()
    var playError by remember(server) { mutableStateOf<StringResource?>(null) }
    val queueSong: (ServerSong, Boolean) -> Unit = { song, next ->
        scope.launch {
            playError = null
            try {
                val (items, _) = ServerOffline.queue(server, listOf(song), 0, graph.downloads)
                if (next) coordinator.player.addToPlayNext(items) else coordinator.player.add(items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playError = errorText(e)
            }
        }
    }
    val starSong: (ServerSong) -> Unit = { song ->
        scope.launch {
            playError = null
            try {
                server.setStarred(song.id, true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playError = errorText(e)
            }
        }
    }
    val smartPlaylists = server.smartPlaylists.takeIf { playlistEdits != null }
    // The smart playlist being edited (null: a new one) with its rules.
    var editingSmart by remember(server) { mutableStateOf<Pair<ServerPlaylist?, SmartRules>?>(null) }
    val editSmart: (ServerPlaylist) -> Unit = { playlist ->
        scope.launch {
            playError = null
            try {
                val rules = smartPlaylists?.rules(playlist.id)?.let(SmartRules::parse)
                if (rules == null) playError = Res.string.smart_server_foreign else editingSmart = playlist to rules
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playError = errorText(e)
            }
        }
    }
    editingSmart?.let { (playlist, rules) ->
        ServerSmartPlaylistEditor(
            initialName = playlist?.name,
            initial = rules,
            values = { key ->
                try {
                    smartPlaylists?.values(key).orEmpty()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Only suggestions: the value can still be typed.
                    graph.logger?.fork("smart-values", mapOf("field" to key))?.log(Logger.Level.WARN, "smart playlist values failed to load", e)
                    emptyList()
                }
            },
            onDismiss = { editingSmart = null },
        ) { name, edited ->
            editingSmart = null
            val smart = smartPlaylists ?: return@ServerSmartPlaylistEditor
            scope.launch {
                var saved: ServerPlaylist? = null
                playlistEdits?.run("smart", { e -> playError = errorText(e) }) { saved = smart.save(playlist?.id, name, edited.toJson()) }
                val result = saved ?: return@launch
                val at = stack.indexOfLast { it is ServerRoute.Playlist && it.playlist.id == result.id }
                if (at >= 0) stack[at] = ServerRoute.Playlist(result) else stack.add(ServerRoute.Playlist(result))
            }
        }
    }
    val play: (List<ServerSong>, Int, Boolean?) -> Unit = { songs, index, shuffle ->
        val from = when (val route = stack.lastOrNull()) {
            is ServerRoute.Album -> route.album.name
            is ServerRoute.Artist -> route.artist.name
            is ServerRoute.Playlist -> route.playlist.name
            is ServerRoute.Browse -> route.title
            else -> null
        }
        scope.launch {
            playError = null
            try {
                val tapped = kotlin.time.TimeSource.Monotonic.markNow()
                val (items, start) = ServerOffline.queue(server, songs, index.coerceIn(0, songs.lastIndex), graph.downloads)
                graph.logger?.fork("server-play")?.info("queue ready in ${tapped.elapsedNow().inWholeMilliseconds} ms")
                coordinator.playServer(items, start, shuffle, from)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playError = errorText(e)
            }
        }
    }

    val currentItem by remember(coordinator) {
        coordinator.player.queue.map { it.currentItem as? PlayableItem.LocalMedia }.distinctUntilChanged()
    }.collectAsState(null)
    val radioSeed by rememberServerSongId(server, currentItem, graph.downloads)
    var mixing by remember(server) { mutableStateOf<SmartMix?>(null) }
    val playMix: (SmartMix) -> Unit = { mix ->
        scope.launch {
            mixing = mix
            playError = null
            try {
                val seed = radioSeed
                if (mix == SmartMix.Radio && seed != null) {
                    if (!startServerRadio(coordinator.player, server, seed, graph.downloads)) playError = Res.string.mix_empty
                } else {
                    val songs = server.mixSongs(mix, seed)
                    if (songs.isEmpty()) playError = Res.string.mix_empty else play(songs, 0, false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                playError = errorText(e)
            } finally {
                mixing = null
            }
        }
    }

    val downloads = graph.downloads
    var offline by remember(server) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(downloads) {
        if (downloads == null) return@LaunchedEffect
        offline = ServerOffline.downloaded(downloads).keys
        downloads.changes.collect { offline = ServerOffline.downloaded(downloads).keys }
    }
    val snackbar = LocalSnackbar.current
    val scans = LocalScanController.current
    val download: ((List<ServerSong>) -> Unit)? = downloads?.let { service ->
        { songs ->
            scope.launch {
                val gated = graph.mediaStore != null && graph.libraryFolderPicker != null
                if (gated && !hasUsableDownloadLocation(graph) && !pickDownloadFolder(graph, snackbar, scans)) return@launch
                val queued = try {
                    ServerOffline.download(service, server, songs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    playError = errorText(e)
                    return@launch
                }
                snackbar(
                    if (queued > 0) getString(Res.string.nd_download_queued, queued) else getString(Res.string.nd_download_none),
                )
            }
        }
    }

    val addToMixed = io.ymusic.ui.LocalAddToMixedPlaylist.current
    val addToMixedLabel = stringResource(Res.string.menu_add_to_mixed)
    val rateLabel = stringResource(Res.string.rating_menu)
    var ratingSong by remember(server) { mutableStateOf<ServerSong?>(null) }
    ratingSong?.let { RateSongDialog(server, it) { ratingSong = null } }
    val songMenu: (ServerSong) -> ItemActions = { song ->
        val addToPlaylist = playlistEdits?.let { edits -> { edits.open(server, listOf(song.id)) } }
        ItemActions(
            listOfNotNull(
                addToPlaylist?.let { addToPlaylistLabel to it },
                (rateLabel to { ratingSong = song }).takeIf { server.ratesItems },
                addToMixed?.let { add -> addToMixedLabel to { add { server.playable(listOf(song)) } } },
            ),
            title = song.title,
            swipe = buildMap {
                put(SwipeAction.PlayNext) { queueSong(song, true) }
                put(SwipeAction.AddToQueue) { queueSong(song, false) }
                put(SwipeAction.Favorite) { starSong(song) }
                addToPlaylist?.let { put(SwipeAction.AddToPlaylist, it) }
                download?.let { put(SwipeAction.Download) { it(listOf(song)) } }
            },
            kinds = mapOf(addToPlaylistLabel to SwipeAction.AddToPlaylist),
        )
    }

    CompositionLocalProvider(LocalServerSongMenu provides songMenu) {
        Column(Modifier.fillMaxSize()) {
            playError?.let {
                Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            val search: @Composable () -> Unit = {
                SearchTab(
                    server,
                    onAlbum = { stack.add(ServerRoute.Album(it)) },
                    onArtist = { stack.add(ServerRoute.Artist(it)) },
                    onPlay = play,
                )
            }
            val route = stack.lastOrNull()
            PageSlide(route, stack.size, Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize()) {
                    when (route) {
                        null -> when (page) {
                            ServerPage.Home -> ServerHome(
                                server,
                                showcase = {
                                    ServerShowcase(server, graph.logger?.fork("server-home"), onAlbum = { stack.add(ServerRoute.Album(it)) }, onPlay = play)
                                },
                                mixes = { MixShelf(server, radioSeed != null, mixing, playMix) },
                                playlists = {
                                    PlaylistShelf(
                                        server,
                                        graph.logger?.fork("server-home"),
                                        version = playlistEdits?.version ?: 0,
                                        onNew = if (playlistEdits != null) ({ creatingPlaylist = true }) else null,
                                        onNewSmart = if (playlistEdits != null && smartPlaylists != null) ({ editingSmart = null to SmartRules.NEW }) else null,
                                        onSeeAll = { stack.add(ServerRoute.Playlists) },
                                    ) {
                                        stack.add(ServerRoute.Playlist(it))
                                    }
                                },
                                onAlbum = { stack.add(ServerRoute.Album(it)) },
                                onSeeAll = { stack.add(ServerRoute.Albums(it)) },
                            )
                            ServerPage.Library -> ServerLibraryTiles(
                                libraryEntries(
                                    server,
                                    onFavorites = { stack.add(ServerRoute.Browse(favoritesLabel, BrowseKind.Songs, filter = LibraryFilter(starred = true))) },
                                    onAlbums = { stack.add(ServerRoute.Browse(albumsLabel, BrowseKind.Albums)) },
                                    onSongs = { stack.add(ServerRoute.Browse(songsLabel, BrowseKind.Songs)) },
                                    onArtists = { stack.add(ServerRoute.Artists) },
                                    onAlbumArtists = { stack.add(ServerRoute.AlbumArtists) },
                                    onGenres = { stack.add(ServerRoute.Genres) },
                                    onRecentlyPlayed = { stack.add(ServerRoute.Browse(recentLabel, BrowseKind.Songs, songSort = SongSort.RecentlyPlayed)) },
                                    onPlaylists = { stack.add(ServerRoute.Playlists) },
                                ),
                            ) {
                                PlaylistShelf(
                                    server,
                                    graph.logger?.fork("server-library"),
                                    version = playlistEdits?.version ?: 0,
                                    onNew = if (playlistEdits != null) ({ creatingPlaylist = true }) else null,
                                    onNewSmart = if (playlistEdits != null && smartPlaylists != null) ({ editingSmart = null to SmartRules.NEW }) else null,
                                    onSeeAll = { stack.add(ServerRoute.Playlists) },
                                ) {
                                    stack.add(ServerRoute.Playlist(it))
                                }
                            }
                            ServerPage.Search -> search()
                        }
                        is ServerRoute.Albums -> {
                            DetailHeader(stringResource(route.sort?.let(sortLabels::getValue) ?: Res.string.nd_tab_albums), null) { stack.removeAt(stack.lastIndex) }
                            AlbumsTab(server, initialSort = route.sort) { stack.add(ServerRoute.Album(it)) }
                        }
                        ServerRoute.Artists -> {
                            DetailHeader(stringResource(Res.string.nd_tab_artists), null) { stack.removeAt(stack.lastIndex) }
                            ArtistsTab(server) { stack.add(ServerRoute.Artist(it)) }
                        }
                        ServerRoute.AlbumArtists -> {
                            DetailHeader(stringResource(Res.string.lib_album_artists), null) { stack.removeAt(stack.lastIndex) }
                            ArtistsTab(server, albumArtists = true) { stack.add(ServerRoute.Artist(it)) }
                        }
                        ServerRoute.Genres -> {
                            DetailHeader(stringResource(Res.string.lib_genres), null) { stack.removeAt(stack.lastIndex) }
                            ServerGenresPage(server) { genre ->
                                stack.add(ServerRoute.Browse(genre.name, BrowseKind.Albums, filter = LibraryFilter(genre = genre)))
                            }
                        }
                        is ServerRoute.Browse -> {
                            DetailHeader(route.title, null) { stack.removeAt(stack.lastIndex) }
                            ServerBrowsePage(
                                server,
                                initialKind = route.kind,
                                initialSongSort = route.songSort,
                                initialAlbumSort = route.albumSort,
                                lockedFilter = route.filter,
                                onAlbum = { stack.add(ServerRoute.Album(it)) },
                                onArtist = { stack.add(ServerRoute.Artist(it)) },
                                onPlay = play,
                                onDownload = download,
                                offline = offline,
                            )
                        }
                        ServerRoute.Playlists -> {
                            DetailHeader(stringResource(Res.string.nd_tab_playlists), null) { stack.removeAt(stack.lastIndex) }
                            PlaylistsTab(
                                server,
                                version = playlistEdits?.version ?: 0,
                                onNew = if (playlistEdits != null) ({ creatingPlaylist = true }) else null,
                                onNewSmart = if (smartPlaylists != null) ({ editingSmart = null to SmartRules.NEW }) else null,
                            ) { stack.add(ServerRoute.Playlist(it)) }
                        }
                        is ServerRoute.Album -> SongsDetail(
                            server,
                            key = route.album.id,
                            load = { server.albumSongs(route.album.id) },
                            title = route.album.name,
                            subtitle = route.album.artist,
                            onSubtitle = route.album.artistId?.let { id ->
                                { stack.add(ServerRoute.Artist(ServerArtist(id, route.album.artist.orEmpty(), null))) }
                            },
                            year = route.album.year,
                            coverId = route.album.coverId,
                            placeholder = Symbols.Outlined.Album,
                            showArtists = false,
                            onPlay = play,
                            offline = offline,
                            onDownload = download,
                            onBack = { stack.removeAt(stack.lastIndex) },
                            songMenu = { _, song -> songMenu(song) },
                            starAlbumId = route.album.id.takeIf { server.starsAlbums },
                            rateAlbum = route.album,
                            onError = { playError = errorText(it) },
                        )
                        is ServerRoute.Playlist -> SongsDetail(
                            server,
                            key = route.playlist.id to (playlistEdits?.version ?: 0),
                            load = { server.playlistSongs(route.playlist.id) },
                            title = route.playlist.name,
                            subtitle = null,
                            onSubtitle = null,
                            year = null,
                            coverId = null,
                            placeholder = Symbols.AutoMirrored.Outlined.QueueMusic,
                            showArtists = true,
                            onPlay = play,
                            offline = offline,
                            onDownload = download,
                            onBack = { stack.removeAt(stack.lastIndex) },
                            menu = playlistEdits?.let {
                                ItemActions(
                                    listOfNotNull(
                                        (editRulesLabel to { editSmart(route.playlist) }).takeIf { route.playlist.smart && smartPlaylists != null },
                                        renameLabel to { renamingPlaylist = route.playlist },
                                        deleteLabel to { deletingPlaylist = route.playlist },
                                    ),
                                    title = route.playlist.name,
                                )
                            },
                            songMenu = { index, song ->
                                if (route.playlist.smart) {
                                    songMenu(song)
                                } else {
                                    playlistEdits?.let { edits ->
                                        ItemActions(
                                            listOf(
                                                addToPlaylistLabel to { edits.open(server, listOf(song.id)) },
                                                removeFromPlaylistLabel to {
                                                    scope.launch {
                                                        edits.run("remove", { e -> playError = errorText(e) }) { server.removeFromPlaylist(route.playlist.id, listOf(index)) }
                                                    }
                                                },
                                            ),
                                            title = song.title,
                                            swipe = songMenu(song).swipe,
                                        )
                                    } ?: songMenu(song)
                                }
                            },
                        )
                        is ServerRoute.Artist -> ArtistDetail(
                            server,
                            route.artist,
                            onAlbum = { stack.add(ServerRoute.Album(it)) },
                            onArtist = { stack.add(ServerRoute.Artist(it)) },
                            onPlay = play,
                            onBack = { stack.removeAt(stack.lastIndex) },
                        )
                    }
                }
            }
        }
    }
}

/** A load per [key]: null while it runs, then its result; [retry] runs it again. */
private class LoadState<T>(val result: Result<T>?, val retry: () -> Unit)

@Composable
private fun <T> rememberLoad(key: Any, load: suspend () -> T): LoadState<T> {
    var attempt by remember(key) { mutableStateOf(0) }
    var result by remember(key) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(key, attempt) {
        result = null
        result = try {
            Result.success(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    return LoadState(result) { attempt++ }
}

@Composable
private fun BackBar(onBack: () -> Unit) {
    IconButton(onClick = onBack, modifier = Modifier.padding(4.dp)) {
        Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nd_back))
    }
}

/** Play, Shuffle and Download under a page's header. */
@Composable
internal fun PlayActions(
    songs: () -> List<ServerSong>?,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    onDownload: ((List<ServerSong>) -> Unit)?,
    /** Buttons at their own width from the start, as in a page's wide header. */
    inline: Boolean = false,
    starred: Boolean? = null,
    onStar: () -> Unit = {},
    /** The favorite and download buttons; a narrow page shows them under its header with [DetailExtras]. */
    withExtras: Boolean = true,
) {
    Row(
        if (inline) Modifier.padding(top = 20.dp) else Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, if (inline) Alignment.Start else Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val grow = if (inline) Modifier else Modifier.weight(1f)
        Button(onClick = { songs()?.takeIf { it.isNotEmpty() }?.let { onPlay(it, 0, false) } }, modifier = grow) {
            Icon(Symbols.Default.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(onClick = { songs()?.takeIf { it.isNotEmpty() }?.let { onPlay(it, it.indices.random(), true) } }, modifier = grow) {
            Icon(Symbols.Default.Shuffle, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (withExtras) DetailExtrasButtons(starred, onStar, onDownload?.let { download -> { songs()?.takeIf { it.isNotEmpty() }?.let(download) } })
    }
}

/** A narrow page's favorite and download buttons, centered under its title. */
@Composable
private fun DetailExtras(starred: Boolean?, onStar: () -> Unit, onDownload: (() -> Unit)?) {
    if (starred == null && onDownload == null) return
    Row(
        Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { DetailExtrasButtons(starred, onStar, onDownload) }
}

@Composable
private fun DetailExtrasButtons(starred: Boolean?, onStar: () -> Unit, onDownload: (() -> Unit)?) {
    starred?.let { on ->
        FilledTonalIconToggleButton(checked = on, onCheckedChange = { onStar() }) {
            Icon(
                if (on) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
                stringResource(if (on) Res.string.favorite_remove else Res.string.favorite_add),
            )
        }
    }
    if (onDownload != null) {
        IconButton(onClick = onDownload) {
            Icon(Symbols.Outlined.Download, stringResource(Res.string.nd_download))
        }
    }
}

/** An album's or a playlist's page: the cover large, title and artist, the actions, then the songs. */
@Composable
private fun SongsDetail(
    server: MusicServer,
    key: Any,
    load: suspend () -> List<ServerSong>,
    title: String,
    subtitle: String?,
    onSubtitle: (() -> Unit)?,
    year: Int?,
    coverId: String?,
    placeholder: androidx.compose.ui.graphics.vector.ImageVector,
    showArtists: Boolean,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    offline: Set<String>,
    onDownload: ((List<ServerSong>) -> Unit)?,
    onBack: () -> Unit,
    menu: ItemActions? = null,
    songMenu: (index: Int, ServerSong) -> ItemActions? = { _, _ -> null },
    /** The album whose favorite toggle shows, on a server that keeps favorite albums. */
    starAlbumId: String? = null,
    /** The album whose stars show, on a server that keeps ratings. */
    rateAlbum: ServerAlbum? = null,
    onError: (Throwable) -> Unit = {},
) {
    val state = rememberLoad(key, load)
    val (albumStars, rateAlbumStars) = rememberRating(server, RatedKind.Album, rateAlbum?.id, rateAlbum?.rating)
    val scope = rememberCoroutineScope()
    val storedStar = starAlbumId?.let { id -> rememberLoad("album-star-$id") { server.isAlbumStarred(id) }.result?.getOrNull() }
    var starred by remember(starAlbumId, storedStar) { mutableStateOf(storedStar) }
    val toggleStar: () -> Unit = {
        val now = starred
        if (now != null && starAlbumId != null) {
            starred = !now
            scope.launch {
                try {
                    server.setAlbumStarred(starAlbumId, !now)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    starred = now
                    onError(e)
                }
            }
        }
    }
    val songs = state.result?.getOrNull()
    val cover = rememberCover(server, coverId ?: songs?.firstOrNull()?.coverId)
    val meta = songs?.let {
        val minutes = (it.sumOf { song -> song.durationMs ?: 0L } / 60_000L).toInt()
        listOfNotNull(
            year?.toString(),
            stringResource(Res.string.nd_song_count, it.size),
            stringResource(Res.string.detail_minutes, minutes).takeIf { minutes > 0 },
        ).joinToString(" · ")
    }
    val subtitleModifier = Modifier.clip(RoundedCornerShape(10.dp))
        .then(if (onSubtitle != null) Modifier.clickable(onClick = onSubtitle) else Modifier)
        .padding(horizontal = 6.dp, vertical = 2.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_DETAIL
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BackBar(onBack)
                    Spacer(Modifier.weight(1f))
                    if (menu != null) MoreMenu(menu, Modifier.padding(end = 8.dp), inFocusableItem = false)
                }
            }
            if (wide) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Box(Modifier.size(DETAIL_COVER).clip(RoundedCornerShape(20.dp))) {
                            ArtImage(cover, RoundedCornerShape(20.dp)) { ThumbPlaceholder(placeholder, 64.dp) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (subtitle != null) {
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 8.dp).offset(x = (-6).dp).then(subtitleModifier),
                                )
                            }
                            if (meta != null) {
                                Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                            }
                            albumStars?.let { RatingStars(it, rateAlbumStars, Modifier.padding(top = 8.dp).offset(x = (-6).dp), size = 20.dp) }
                            PlayActions({ songs }, onPlay, onDownload, inline = true, starred = starred, onStar = toggleStar)
                        }
                    }
                }
                item { TrackTableHeader(showArtists) }
            } else {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(DETAIL_COVER).clip(RoundedCornerShape(20.dp))) {
                            ArtImage(cover, RoundedCornerShape(20.dp)) { ThumbPlaceholder(placeholder, 64.dp) }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (subtitle != null) {
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp).then(subtitleModifier),
                            )
                        }
                        if (meta != null) {
                            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        }
                        albumStars?.let { RatingStars(it, rateAlbumStars, Modifier.padding(top = 6.dp), size = 20.dp) }
                        DetailExtras(starred, toggleStar, onDownload?.let { download -> { songs?.takeIf { it.isNotEmpty() }?.let(download) } })
                    }
                }
                item { PlayActions({ songs }, onPlay, onDownload, withExtras = false) }
            }
            when {
                state.result == null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
                songs == null -> item { ErrorBox(errorText(state.result.exceptionOrNull()!!), state.retry) }
                songs.isEmpty() -> item { Empty() }
                else -> itemsIndexed(songs, key = { i, s -> "$i-${s.id}" }) { index, song ->
                    val number = if (showArtists) index + 1 else song.track ?: (index + 1)
                    if (wide) {
                        TableTrackRow(song, number, showArtists, downloaded = song.id in offline, menu = songMenu(index, song)) { onPlay(songs, index, null) }
                    } else {
                        TrackRow(song, number = number, showArtist = showArtists, downloaded = song.id in offline, menu = songMenu(index, song)) { onPlay(songs, index, null) }
                    }
                }
            }
        }
    }
}

private val WIDE_DETAIL = 720.dp
private val WIDE_ALBUM_TILE = 190.dp

/** The columns over a wide page's songs: number, title, then artist and album for a playlist, and the length. */
@Composable
private fun TrackTableHeader(showArtists: Boolean) {
    val style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("#", style = style, textAlign = TextAlign.Center, modifier = Modifier.width(32.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.tag_title), style = style, modifier = Modifier.weight(2f))
            if (showArtists) {
                Text(stringResource(Res.string.tag_artist), style = style, modifier = Modifier.weight(1.2f).padding(start = 12.dp))
                Text(stringResource(Res.string.tag_album), style = style, modifier = Modifier.weight(1.2f).padding(start = 12.dp))
            }
            Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                Icon(Symbols.Outlined.Schedule, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun TableTrackRow(song: ServerSong, number: Int, showArtists: Boolean, downloaded: Boolean, menu: ItemActions?, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(number.toString(), style = MaterialTheme.typography.bodyMedium, color = muted, textAlign = TextAlign.Center, modifier = Modifier.width(32.dp))
        Spacer(Modifier.width(8.dp))
        Row(Modifier.weight(2f), verticalAlignment = Alignment.CenterVertically) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (downloaded) {
                Icon(Symbols.Outlined.DownloadDone, stringResource(Res.string.nd_downloaded), Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (showArtists) {
            Text(song.artist.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.2f).padding(start = 12.dp))
            Text(song.album.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.2f).padding(start = 12.dp))
        }
        Text(
            song.durationMs?.let(::formatDuration).orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(56.dp),
        )
        if (menu != null && menu.entries.isNotEmpty()) MoreMenu(menu, inFocusableItem = false)
    }
}

@Composable
private fun TrackRow(song: ServerSong, number: Int, showArtist: Boolean, downloaded: Boolean, menu: ItemActions?, onClick: () -> Unit) =
    SwipeActionsRow(menu?.swipe.orEmpty()) { TrackRowContent(song, number, showArtist, downloaded, menu, onClick) }

@Composable
private fun TrackRowContent(song: ServerSong, number: Int, showArtist: Boolean, downloaded: Boolean, menu: ItemActions?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            number.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(32.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showArtist && song.artist != null) {
                Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (downloaded) {
            Icon(Symbols.Outlined.DownloadDone, stringResource(Res.string.nd_downloaded), Modifier.padding(horizontal = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        song.durationMs?.let {
            Text(formatDuration(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
        }
        if (menu != null && menu.entries.isNotEmpty()) MoreMenu(menu, inFocusableItem = false)
    }
}

/** An artist's page: picture and name, Play and Shuffle over every album, the biography, albums, similar artists. */
@Composable
private fun ArtistDetail(
    server: MusicServer,
    artist: ServerArtist,
    onAlbum: (ServerAlbum) -> Unit,
    onArtist: (ServerArtist) -> Unit,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
    onBack: () -> Unit,
) {
    val albumsState = rememberLoad(artist.id) { server.artistAlbums(artist.id) }
    val albums = albumsState.result?.getOrNull()
    val language = androidx.compose.ui.text.intl.Locale.current.language
    // Neither is needed for the page to work: a failure just leaves its part out.
    val info = rememberLoad("info-${artist.id}") { server.artistInfo(artist.id) }.result?.getOrNull()
    val wiki = if (info != null && info.biography == null) {
        rememberLoad("wiki-${artist.name}-$language") { ArtistWiki.summary(artist.name, language) }.result?.getOrNull()
    } else {
        null
    }
    val cover = rememberCover(server, artist.coverId)
    val picture = info?.imageUrl ?: cover ?: wiki?.imageUrl
    val scope = rememberCoroutineScope()
    var playing by remember(artist.id) { mutableStateOf(false) }
    var playFailed by remember(artist.id) { mutableStateOf<StringResource?>(null) }
    val playAll: (Boolean) -> Unit = { shuffle ->
        val list = albums
        if (list != null && !playing) {
            playing = true
            playFailed = null
            scope.launch {
                try {
                    val songs = list.flatMap { server.albumSongs(it.id) }
                    if (songs.isNotEmpty()) onPlay(songs, if (shuffle) songs.indices.random() else 0, shuffle)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    playFailed = errorText(e)
                } finally {
                    playing = false
                }
            }
        }
    }
    val albumCount = albums?.let { stringResource(Res.string.nd_album_count, it.size) }
    val (artistStars, rateArtist) = rememberRating(server, RatedKind.Artist, artist.id)
    val storedStar = if (server.starsArtists) rememberLoad("star-${artist.id}") { server.isArtistStarred(artist.id) }.result?.getOrNull() else null
    var starred by remember(artist.id, storedStar) { mutableStateOf(storedStar) }
    val toggleStar: () -> Unit = {
        val now = starred
        if (now != null) {
            starred = !now
            playFailed = null
            scope.launch {
                try {
                    server.setArtistStarred(artist.id, !now)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    starred = now
                    playFailed = errorText(e)
                }
            }
        }
    }

    @Composable
    fun PlayButtons(inline: Boolean) {
        Row(
            if (inline) Modifier.padding(top = 20.dp) else Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val grow = if (inline) Modifier else Modifier.weight(1f)
            Button(onClick = { playAll(false) }, enabled = albums != null && !playing, modifier = grow) {
                Icon(Symbols.Default.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.nd_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(onClick = { playAll(true) }, enabled = albums != null && !playing, modifier = grow) {
                Icon(Symbols.Default.Shuffle, null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.nd_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (inline) DetailExtrasButtons(starred, toggleStar, null)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_DETAIL
        val columns = if (wide) ((maxWidth - 32.dp) / WIDE_ALBUM_TILE).toInt().coerceAtLeast(3) else 2
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            item { BackBar(onBack) }
            if (wide) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(ARTIST_PICTURE).clip(androidx.compose.foundation.shape.CircleShape)) {
                            ArtImage(picture, androidx.compose.foundation.shape.CircleShape) { ThumbPlaceholder(Symbols.Outlined.Person, 64.dp) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(artist.name, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            albumCount?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                            }
                            artistStars?.let { RatingStars(it, rateArtist, Modifier.padding(top = 8.dp).offset(x = (-6).dp), size = 20.dp) }
                            PlayButtons(inline = true)
                        }
                    }
                }
            } else {
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(ARTIST_PICTURE).clip(androidx.compose.foundation.shape.CircleShape)) {
                            ArtImage(picture, androidx.compose.foundation.shape.CircleShape) { ThumbPlaceholder(Symbols.Outlined.Person, 64.dp) }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(artist.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        albumCount?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        }
                        artistStars?.let { RatingStars(it, rateArtist, Modifier.padding(top = 6.dp), size = 20.dp) }
                        DetailExtras(starred, toggleStar, null)
                    }
                }
                item { PlayButtons(inline = false) }
            }
            playFailed?.let { item { Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) } }
            val biography = info?.biography ?: wiki?.extract
            if (biography != null) {
                item { Biography(biography, fromWikipedia = info?.biography == null, pageUrl = wiki?.pageUrl) }
            }
            item { SectionHeading(Res.string.nd_tab_albums) }
            when {
                albumsState.result == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
                albums == null -> item { ErrorBox(errorText(albumsState.result.exceptionOrNull()!!), albumsState.retry) }
                albums.isEmpty() -> item { Empty() }
                else -> items(albums.chunked(columns)) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { album -> Box(Modifier.weight(1f)) { GridAlbum(server, album) { onAlbum(album) } } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            val similar = info?.similar.orEmpty()
            if (similar.isNotEmpty()) {
                item { SectionHeading(Res.string.artist_similar) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(similar, key = { it.id.ifEmpty { it.name } }) { other ->
                            Column(
                                Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = other.id.isNotEmpty()) { onArtist(other) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                val otherCover = rememberCover(server, other.coverId)
                                Box(Modifier.size(84.dp).clip(androidx.compose.foundation.shape.CircleShape)) {
                                    ArtImage(otherCover, androidx.compose.foundation.shape.CircleShape) { ThumbPlaceholder(Symbols.Outlined.Person, 32.dp) }
                                }
                                Text(other.name, style = MaterialTheme.typography.bodySmall, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(label: StringResource) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** The biography, a few lines until tapped when it has more; Wikipedia's says so and links its page. */
@Composable
private fun Biography(text: String, fromWikipedia: Boolean, pageUrl: String?) {
    var expanded by remember(text) { mutableStateOf(false) }
    var cut by remember(text) { mutableStateOf(false) }
    val canExpand = cut || expanded
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(enabled = canExpand) { expanded = !expanded }
            .padding(16.dp),
    ) {
        Text(stringResource(Res.string.artist_about), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) cut = it.hasVisualOverflow },
            modifier = Modifier.padding(top = 6.dp),
        )
        val wikipedia = pageUrl?.takeIf { fromWikipedia }
        if (canExpand || wikipedia != null) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (canExpand) {
                        Text(
                            stringResource(if (expanded) Res.string.artist_less else Res.string.artist_more),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (wikipedia != null) TextButton(onClick = { uriHandler.openUri(wikipedia) }) { Text(stringResource(Res.string.artist_wikipedia)) }
            }
        }
    }
}

@Composable
internal fun GridAlbum(server: MusicServer, album: ServerAlbum, showArtist: Boolean = false, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))) {
            ArtImage(cover, RoundedCornerShape(12.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 40.dp) }
            CoverBadgeMarks(album.starred, album.rating)
        }
        Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        val line = if (showArtist) listOfNotNull(album.artist, album.year?.toString()).joinToString(" · ") else album.year?.toString()
        line?.takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val DETAIL_COVER = 220.dp
private val ARTIST_PICTURE = 180.dp

/** A server's Home: shelves of its albums, newest, most played, random and favorites, as far as it can sort. */
@Composable
private fun ServerHome(
    server: MusicServer,
    showcase: @Composable () -> Unit,
    mixes: @Composable () -> Unit,
    playlists: @Composable () -> Unit,
    onAlbum: (ServerAlbum) -> Unit,
    onSeeAll: (AlbumSort) -> Unit,
) {
    val shelves = listOf(
        AlbumSort.Recent to Res.string.server_home_recent,
        AlbumSort.MostPlayed to Res.string.server_home_most_played,
        AlbumSort.Random to Res.string.server_home_random,
        AlbumSort.Starred to Res.string.server_home_starred,
    ).filter { it.first in server.albumSorts }
    val refresh = remember(server) { ShelfRefresh() }
    CompositionLocalProvider(LocalShelfRefresh provides refresh) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
            StaleShelvesNotice(refresh)
            showcase()
            mixes()
            playlists()
            shelves.forEach { (sort, title) -> AlbumShelf(server, sort, title, onAlbum) { onSeeAll(sort) } }
        }
    }
}

@Composable
internal fun AlbumShelf(
    server: MusicServer,
    sort: AlbumSort,
    title: StringResource,
    onAlbum: (ServerAlbum) -> Unit,
    count: Int = SHELF_SIZE,
    onSeeAll: () -> Unit,
) = AlbumShelf(server, sort to count, title, { server.albums(sort, start = 0, count = count) }, onAlbum, onSeeAll)

/** The albums of the songs played last, newest first; empty where the server keeps no play dates. */
internal suspend fun recentlyPlayedAlbums(server: MusicServer, count: Int = SHELF_SIZE): List<ServerAlbum> {
    if (SongSort.RecentlyPlayed !in server.songSorts) return emptyList()
    return server.songs(SongSort.RecentlyPlayed, LibraryFilter(), start = 0, count = count * 5)
        .filter { it.albumId != null }
        .distinctBy { it.albumId }
        .take(count)
        .map { ServerAlbum(it.albumId!!, it.album ?: it.title, it.artist, it.artistId, year = null, songCount = 0, coverId = it.coverId) }
}

/** A row of albums under [title]; [key] tells shelves apart, [load] lists them. */
@Composable
internal fun AlbumShelf(
    server: MusicServer,
    key: Any,
    title: StringResource,
    load: suspend () -> List<ServerAlbum>,
    onAlbum: (ServerAlbum) -> Unit,
    onSeeAll: () -> Unit,
) {
    var attempt by remember(server, key) { mutableStateOf(0) }
    val loaded = rememberCachedLoad("albums:${server.account.id}:$key", ServerAlbumsCodec, attempt, load = load)
    val albums = loaded.value
    if (albums != null && albums.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = ShelfTitleStyle, modifier = Modifier.weight(1f))
        TextButton(onClick = onSeeAll) { Text(stringResource(Res.string.server_see_all)) }
    }
    when {
        albums != null -> ShelfItems(albums, key = { it.id }) { album -> AlbumCard(server, album) { onAlbum(album) } }
        loaded.error != null -> Box(Modifier.fillMaxWidth().padding(16.dp)) {
            TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
        }
        else -> Box(Modifier.fillMaxWidth().height(SHELF_HEIGHT), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
    }
}

/** The server's playlists; hidden when it has none. */
@Composable
private fun PlaylistShelf(
    server: MusicServer,
    log: Logger?,
    version: Int,
    onNew: (() -> Unit)?,
    onNewSmart: (() -> Unit)?,
    onSeeAll: () -> Unit,
    onOpen: (ServerPlaylist) -> Unit,
) {
    var attempt by remember(server) { mutableStateOf(0) }
    var result by remember(server) { mutableStateOf<Result<List<ServerPlaylist>>?>(null) }
    LaunchedEffect(server, attempt, version) {
        result = try {
            Result.success(server.playlists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "server playlists shelf failed to load", e)
            Result.failure(e)
        }
    }
    val playlists = result?.getOrNull()
    if (playlists != null && playlists.isEmpty() && onNew == null) return
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(Res.string.home_playlists), style = ShelfTitleStyle, modifier = Modifier.weight(1f))
        TextButton(onClick = onSeeAll) { Text(stringResource(Res.string.server_see_all)) }
    }
    when {
        result == null -> Box(Modifier.fillMaxWidth().height(SHELF_HEIGHT), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
        playlists == null -> Box(Modifier.fillMaxWidth().padding(16.dp)) {
            TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
        }
        else -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onNew != null) {
                item(key = "new") { NewPlaylistCard(Symbols.Default.Add, stringResource(Res.string.playlist_create_title), onNew) }
            }
            if (onNewSmart != null) {
                item(key = "new-smart") { NewPlaylistCard(Symbols.Default.AutoAwesome, stringResource(Res.string.smart_server_new), onNewSmart) }
            }
            items(playlists, key = { it.id }) { playlist ->
                Column(Modifier.width(CARD_SIZE).clip(RoundedCornerShape(12.dp)).clickable { onOpen(playlist) }) {
                    Box(Modifier.size(CARD_SIZE).clip(RoundedCornerShape(12.dp))) {
                        ArtImage(null, RoundedCornerShape(12.dp)) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 40.dp) }
                    }
                    Text(playlist.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    Text(stringResource(Res.string.nd_song_count, playlist.songCount), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun NewPlaylistCard(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.width(CARD_SIZE).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.size(CARD_SIZE).clip(RoundedCornerShape(12.dp))) {
            ArtImage(null, RoundedCornerShape(12.dp)) { ThumbPlaceholder(icon, 40.dp) }
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun AlbumCard(server: MusicServer, album: ServerAlbum, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    val size = CARD_SIZE * LocalShelfLayout.current.scale
    Column(Modifier.width(size).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.size(size).clip(RoundedCornerShape(12.dp))) {
            ArtImage(cover, RoundedCornerShape(12.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 40.dp) }
            CoverBadgeMarks(album.starred, album.rating)
        }
        Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        album.artist?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A server's Library: one entry per way into the collection, as Rufin lists its routes. */
private const val SHELF_SIZE = 12
private val CARD_SIZE = 140.dp
private val SHELF_HEIGHT = 190.dp

@Composable
private fun DetailHeader(title: String, subtitle: String?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nd_back)) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Runs [load] once per [key] and shows a spinner, the error with Retry, or [content]. */
@Composable
private fun <T> Loaded(key: Any, load: suspend () -> T, content: @Composable (T) -> Unit) {
    var attempt by remember(key) { mutableStateOf(0) }
    var result by remember(key) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(key, attempt) {
        result = null
        result = try {
            Result.success(load())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    val current = result
    when {
        current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
        current.isFailure -> ErrorBox(errorText(current.exceptionOrNull()!!)) { attempt++ }
        else -> content(current.getOrThrow())
    }
}

@Composable
internal fun ErrorBox(message: StringResource, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(stringResource(message))
        Spacer(Modifier.size(8.dp))
        OutlinedButton(onClick = onRetry) { Text(stringResource(Res.string.nd_retry)) }
    }
}

@Composable
internal fun Empty() {
    io.ymusic.ui.EmptyState(message = stringResource(Res.string.nd_empty), onReload = null)
}

@Composable
private fun AlbumsTab(server: MusicServer, initialSort: AlbumSort? = null, onOpen: (ServerAlbum) -> Unit) {
    var sort by remember(server) { mutableStateOf(initialSort ?: server.albumSorts.first()) }
    val albums = remember(server, sort) { mutableStateListOf<ServerAlbum>() }
    var end by remember(server, sort) { mutableStateOf(false) }
    var loading by remember(server, sort) { mutableStateOf(false) }
    var error by remember(server, sort) { mutableStateOf<Throwable?>(null) }
    var page by remember(server, sort) { mutableStateOf(0) }

    LaunchedEffect(server, sort, page) {
        loading = true
        error = null
        try {
            val next = server.albums(sort, start = albums.size, count = MusicServer.PAGE)
            albums.addAll(next)
            end = next.size < MusicServer.PAGE
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(server.albumSorts) { s ->
                FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(stringResource(sortLabels.getValue(s))) })
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(albums, key = { it.id }) { album -> AlbumRow(server, album) { onOpen(album) } }
            item {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    when {
                        loading -> PageLoadingIndicator()
                        error != null -> TextButton(onClick = { page++ }) { Text(stringResource(Res.string.nd_retry)) }
                        albums.isEmpty() -> Text(stringResource(Res.string.nd_empty))
                        !end -> TextButton(onClick = { page++ }) { Text(stringResource(Res.string.nd_load_more)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ArtistsTab(server: MusicServer, albumArtists: Boolean = false, starred: Boolean = false, onOpen: (ServerArtist) -> Unit) {
    val load: suspend () -> List<ServerArtist> = when {
        starred -> server::starredArtists
        albumArtists -> server::albumArtists
        else -> server::artists
    }
    Loaded(key = Triple(server, albumArtists, starred), load = load) { artists ->
        if (artists.isEmpty()) {
            Empty()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(artists, key = { it.id }) { artist -> ArtistRow(artist) { onOpen(artist) } }
            }
        }
    }
}

@Composable
private fun PlaylistsTab(
    server: MusicServer,
    version: Int,
    onNew: (() -> Unit)?,
    onNewSmart: (() -> Unit)?,
    onOpen: (ServerPlaylist) -> Unit,
) {
    Loaded(key = server to version, load = { server.playlists() }) { playlists ->
        if (playlists.isEmpty() && onNew == null) {
            Empty()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                if (onNew != null) {
                    item {
                        ListRow(
                            title = stringResource(Res.string.playlist_create_title),
                            subtitle = "",
                            art = { ThumbPlaceholder(Symbols.Default.Add, 24.dp) },
                            onClick = onNew,
                        )
                    }
                }
                if (onNewSmart != null) {
                    item {
                        ListRow(
                            title = stringResource(Res.string.smart_server_new),
                            subtitle = "",
                            art = { ThumbPlaceholder(Symbols.Default.AutoAwesome, 24.dp) },
                            onClick = onNewSmart,
                        )
                    }
                }
                items(playlists, key = { it.id }) { playlist ->
                    ListRow(
                        title = playlist.name,
                        subtitle = stringResource(Res.string.nd_song_count, playlist.songCount),
                        art = { ThumbPlaceholder(if (playlist.smart) Symbols.Default.AutoAwesome else Symbols.AutoMirrored.Outlined.QueueMusic, 24.dp) },
                        onClick = { onOpen(playlist) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchTab(
    server: MusicServer,
    onAlbum: (ServerAlbum) -> Unit,
    onArtist: (ServerArtist) -> Unit,
    onPlay: (List<ServerSong>, Int, Boolean?) -> Unit,
) {
    var query by remember(server) { mutableStateOf("") }
    var submitted by remember(server) { mutableStateOf("") }
    LaunchedEffect(query) {
        kotlinx.coroutines.delay(400)
        submitted = query.trim()
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(Res.string.nd_search_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
        if (submitted.length < 2) return@Column
        Loaded(key = server to submitted, load = { server.search(submitted) }) { results ->
            if (results.songs.isEmpty() && results.albums.isEmpty() && results.artists.isEmpty()) {
                Empty()
                return@Loaded
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (results.artists.isNotEmpty()) {
                    item { SectionTitle(Res.string.nd_tab_artists) }
                    items(results.artists, key = { "ar-" + it.id }) { artist -> ArtistRow(artist) { onArtist(artist) } }
                }
                if (results.albums.isNotEmpty()) {
                    item { SectionTitle(Res.string.nd_tab_albums) }
                    items(results.albums, key = { "al-" + it.id }) { album -> AlbumRow(server, album) { onAlbum(album) } }
                }
                if (results.songs.isNotEmpty()) {
                    item { SectionTitle(Res.string.nd_songs) }
                    itemsIndexed(results.songs, key = { _, s -> "so-" + s.id }) { index, song ->
                        SongRow(server, song, showArt = true) { onPlay(results.songs, index, null) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(label: StringResource) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
internal fun AlbumRow(server: MusicServer, album: ServerAlbum, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    ListRow(
        title = album.name,
        subtitle = listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "),
        art = { ArtImage(cover, RoundedCornerShape(10.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 24.dp) } },
        onClick = onClick,
    )
}

@Composable
internal fun ArtistRow(artist: ServerArtist, onClick: () -> Unit) {
    ListRow(
        title = artist.name,
        subtitle = artist.albumCount?.let { stringResource(Res.string.nd_album_count, it) }.orEmpty(),
        art = { ThumbPlaceholder(Symbols.Outlined.Person, 24.dp) },
        onClick = onClick,
    )
}

/** The swipe actions of a server song where the page offers them. */
internal val LocalServerSongMenu = compositionLocalOf<((ServerSong) -> ItemActions)?> { null }

@Composable
internal fun SongRow(server: MusicServer, song: ServerSong, showArt: Boolean, downloaded: Boolean = false, onClick: () -> Unit) =
    SwipeActionsRow(LocalServerSongMenu.current?.invoke(song)?.swipe.orEmpty()) { SongRowContent(server, song, showArt, downloaded, onClick) }

@Composable
private fun SongRowContent(server: MusicServer, song: ServerSong, showArt: Boolean, downloaded: Boolean, onClick: () -> Unit) {
    val cover = if (showArt) rememberCover(server, song.coverId) else null
    ListRow(
        title = song.title,
        subtitle = listOfNotNull(song.artist, song.durationMs?.let(::formatDuration)).joinToString(" · "),
        art = if (showArt) {
            { ArtImage(cover, RoundedCornerShape(10.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 24.dp) } }
        } else {
            null
        },
        leading = if (showArt) null else song.track?.toString(),
        downloaded = downloaded,
        onClick = onClick,
    )
}

@Composable
internal fun rememberCover(server: MusicServer, id: String?): String? {
    var url by remember(server, id) { mutableStateOf<String?>(null) }
    LaunchedEffect(server, id) {
        if (id == null) return@LaunchedEffect
        url = try {
            server.coverUrl(id, size = 300)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    return url
}

@Composable
private fun ListRow(
    title: String,
    subtitle: String,
    art: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)?,
    onClick: () -> Unit,
    leading: String? = null,
    downloaded: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            art != null -> Box(Modifier.size(48.dp), content = art)
            leading != null -> Text(leading, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(32.dp))
        }
        if (art != null) Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (downloaded) {
            Icon(
                Symbols.Outlined.DownloadDone,
                stringResource(Res.string.nd_downloaded),
                Modifier.padding(start = 8.dp).size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val s = (total % 60).toString().padStart(2, '0')
    return "${total / 60}:$s"
}
