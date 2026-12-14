package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.nowplaying.PlayerActionHit
import io.sonora.ui.nowplaying.QualityMenu
import io.sonora.ui.nowplaying.VideoDetails
import io.sonora.ui.nowplaying.applySleepChoice
import io.sonora.ui.nowplaying.qualityChoices
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.player.PlayableItem
import io.ymusic.player.QueueState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.cd_show_queue
import io.ymusic.ui.resources.cd_sleep_timer
import io.ymusic.ui.resources.download_quality
import io.ymusic.ui.resources.ic_sleep_timer
import io.ymusic.ui.resources.lyrics_title
import io.ymusic.ui.resources.menu_add_to_mixed
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_details_comments
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_reload_player
import io.ymusic.ui.resources.menu_speed_pitch
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.resources.mixed_playlist_saved
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.queue_save_as_playlist
import io.ymusic.ui.resources.queue_save_as_yt_playlist
import io.ymusic.ui.resources.section_connect
import io.ymusic.ui.resources.sound_eq
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException

/** The buttons Now Playing's bottom row can hold, in the order the row takes them by default. */
enum class PlayerAction(val key: String, internal val label: StringResource, private val icon: ImageVector?) {
    Devices("devices", Res.string.section_connect, Symbols.Outlined.Devices),
    SleepTimer("sleep_timer", Res.string.cd_sleep_timer, null),
    Share("share", Res.string.cd_share, Symbols.Outlined.Share),
    Lyrics("lyrics", Res.string.lyrics_title, Symbols.Outlined.Lyrics),
    Queue("queue", Res.string.cd_show_queue, Symbols.AutoMirrored.Outlined.QueueMusic),
    Quality("quality", Res.string.download_quality, Symbols.Outlined.HighQuality),
    AddToPlaylist("add_to_playlist", Res.string.menu_add_to_playlist, Symbols.AutoMirrored.Outlined.PlaylistAdd),
    Download("download", Res.string.cd_download, Symbols.Outlined.FileDownload),
    Radio("radio", Res.string.menu_start_radio, Symbols.Outlined.Radio),
    GoToArtist("go_to_artist", Res.string.menu_go_to_artist, Symbols.Outlined.Person),
    Details("details", Res.string.menu_details_comments, Symbols.Outlined.Info),
    Speed("speed", Res.string.menu_speed_pitch, Symbols.Outlined.Speed),
    Equalizer("equalizer", Res.string.sound_eq, Symbols.Outlined.Equalizer),
    AddToMixed("add_to_mixed", Res.string.menu_add_to_mixed, Symbols.AutoMirrored.Outlined.PlaylistAdd),
    SaveQueue("save_queue", Res.string.queue_save_as_playlist, Symbols.AutoMirrored.Outlined.PlaylistAdd),
    SaveQueueToYoutube("save_queue_yt", Res.string.queue_save_as_yt_playlist, Symbols.AutoMirrored.Outlined.QueueMusic),
    Reload("reload", Res.string.menu_reload_player, Symbols.Outlined.Refresh),
    ;

    internal val painter: Painter
        @Composable get() = painter(casting = false)

    @Composable
    internal fun painter(casting: Boolean): Painter = when {
        this == Devices && casting -> rememberVectorPainter(Symbols.Default.CastConnected)
        icon != null -> rememberVectorPainter(icon)
        else -> painterResource(Res.drawable.ic_sleep_timer)
    }
}

/** The current item's song actions; null where the item or the sources do not offer one. */
internal class PlayerSongActions(
    val addToPlaylist: (() -> Unit)?,
    val radio: (() -> Unit)?,
    val download: (() -> Unit)?,
)

@Composable
internal fun rememberPlayerSongActions(coordinator: PlaybackCoordinator, current: PlayableItem?): PlayerSongActions {
    val player = coordinator.player
    val video = current as? PlayableItem.YtMedia
    val ytPlaylists = LocalYtPlaylistActions.current
    val serverPlaylists = io.ymusic.ui.server.LocalServerPlaylists.current
    val downloadLauncher = LocalDownloadLauncher.current
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val songId by io.ymusic.ui.server.rememberServerSongId(server, current, coordinator.graph.downloads)
    val snackbar = LocalSnackbar.current
    val radioEmpty = stringResource(Res.string.mix_empty)
    val scope = rememberCoroutineScope()
    val onServer = server
    val serverSong = songId
    val downloadable = coordinator.downloadable(current)
    val localRadio = rememberLocalRadio(coordinator)
    val librarySong = (current as? PlayableItem.LocalMedia)?.mediaId?.takeIf { coordinator.graph.mediaStore != null }
    return PlayerSongActions(
        addToPlaylist = when {
            video != null && ytPlaylists != null -> ({ ytPlaylists.addToPlaylist(video.videoId) })
            serverPlaylists != null && onServer != null && serverSong != null -> ({ serverPlaylists.open(onServer, listOf(serverSong)) })
            else -> null
        },
        radio = if (onServer != null && serverSong != null) {
            {
                scope.launch {
                    try {
                        if (!io.ymusic.ui.server.startServerRadio(player, onServer, serverSong, coordinator.graph.downloads)) snackbar(radioEmpty)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        snackbar(getString(io.ymusic.ui.server.errorText(e)))
                    }
                }
            }
        } else if (librarySong != null) {
            {
                scope.launch {
                    val seed = coordinator.graph.mediaStore?.findItem(librarySong)
                    if (seed == null) snackbar(radioEmpty) else localRadio(seed, true)
                }
            }
        } else {
            null
        },
        download = if (downloadLauncher != null && downloadable != null) ({ downloadLauncher.launch(downloadable) }) else null,
    )
}

/** One of the user's buttons that did not fit the row, as a tile of the ⋮ sheet. */
internal class PlayerOverflow(val painter: Painter, val label: String, val onClick: () -> Unit)

/** How many of the user's buttons the row shows before ⋮. */
internal const val PlayerActionSlots = 5

/** Shown in the ⋮ sheet as its own rows, never as tiles. */
private val InSheetRows = setOf(PlayerAction.Speed, PlayerAction.Equalizer, PlayerAction.Quality)

/**
 * The first [slots] of the user's buttons that apply to what is playing, as tonal buttons emitted into the caller's
 * row: one the item does not offer gives its place to the next. [more] is handed the rest, for ⋮.
 */
@Composable
internal fun PlayerActionButtons(
    coordinator: PlaybackCoordinator,
    onQueue: (() -> Unit)?,
    slots: Int,
    more: @Composable (List<PlayerOverflow>) -> Unit,
) {
    val graph = coordinator.graph
    val player = coordinator.player
    val stored by remember(graph) { graph.settings.flow(AppSettings.playerActions) }.collectAsStateWithLifecycle()
    val layout = remember(stored) { arrangeToggled(stored, PlayerAction.entries) { it.key } }
    LaunchedEffect(stored) {
        // A list saved without Devices gets it first.
        if (stored.isNotEmpty() && stored.split(',').none { it.removePrefix("-") == PlayerAction.Devices.key }) {
            graph.settings.put(AppSettings.playerActions, PlayerAction.Devices.key + "," + stored)
        }
    }
    val queue by player.queue.collectAsStateWithLifecycle()
    val current = queue.currentItem
    val status by player.status.collectAsStateWithLifecycle()
    val ytPlaylists = LocalYtPlaylistActions.current
    val addToMixed = LocalAddToMixedPlaylist.current
    val queueVideoIds = remember(queue.items) { queue.items.mapNotNull { it.videoId }.distinct() }
    val songActions = rememberPlayerSongActions(coordinator, current)
    val targets = goToTargets(coordinator, current, status)
    val video = current as? PlayableItem.YtMedia
    val quality = qualityChoices(player)
    val share = LocalShareYoutube.current
    val shareTrack = io.sonora.ui.nowplaying.rememberNowPlayingShare(graph)
    val casting = coordinator.cast?.session?.collectAsStateWithLifecycle()?.value != null
    val hasDevices = coordinator.cast != null || devicesSlots(graph).isNotEmpty()
    val sleepMs by player.sleepTimerMs.collectAsStateWithLifecycle()
    val sleepAfterCurrent by player.sleepAfterCurrent.collectAsStateWithLifecycle()
    val lastSleepMinutes by remember(graph) { graph.settings.flow(AppSettings.sleepTimerMinutes) }.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<PlayerAction?>(null) }
    val lyricsPanel = rememberNowPlayingPanel(graph, LYRICS_PANEL)
    HoldVideoOverlay(open != null)
    val available = layout.filter { it.on }.mapNotNull { (action) ->
        val run: (() -> Unit)? = when (action) {
            PlayerAction.Devices -> if (hasDevices) ({ open = action }) else null
            PlayerAction.SleepTimer -> ({ open = action })
            PlayerAction.Share -> shareTrack ?: current?.videoId?.let { id -> share?.let { { it(YtFeedItem.KIND_VIDEO, id) } } }
            PlayerAction.Lyrics -> lyricsPanel?.let { current?.let { { open = action } } }
            PlayerAction.Queue -> onQueue
            PlayerAction.Quality -> quality?.let { { open = action } }
            PlayerAction.AddToPlaylist -> songActions.addToPlaylist
            PlayerAction.Download -> songActions.download
            PlayerAction.Radio -> songActions.radio
            PlayerAction.GoToArtist -> if (current != null && (targets.artistSubject != null || targets.channel != null)) ({ open = action }) else null
            PlayerAction.Details -> video?.let { { open = action } }
            PlayerAction.Speed, PlayerAction.Equalizer -> ({ open = action })
            PlayerAction.AddToMixed -> addToMixed?.let { add -> current?.let { item -> { add { listOf(item) } } } }
            PlayerAction.SaveQueue -> if (graph.playHistory != null && queue.items.isNotEmpty()) ({ open = action }) else null
            PlayerAction.SaveQueueToYoutube -> ytPlaylists?.takeIf { queueVideoIds.isNotEmpty() }?.let { yt ->
                { scope.launch { yt.saveAsPlaylist(queueVideoIds) } }
            }
            PlayerAction.Reload -> if (current is PlayableItem.YtMedia || status.error != null) ({ player.reload() }) else null
        }
        run?.let { action to it }
    }
    val shown = available.take(slots)
    shown.forEach { (action, run) ->
        val armed = action == PlayerAction.SleepTimer && (sleepMs != null || sleepAfterCurrent)
        val active = armed || (action == PlayerAction.Devices && casting)
        Box {
            TonalAction(action.painter(casting), stringResource(action.label), active, run) {
                val left = sleepMs
                if (action == PlayerAction.SleepTimer && left != null) {
                    val seconds = (left + 999) / 1000
                    Text(
                        "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                        color = LocalContentColor.current,
                    )
                }
            }
            if (action == PlayerAction.Quality) {
                quality?.let { choices ->
                    QualityMenu(open == action, choices.options, choices.selectedId, onSelect = {
                        player.selectVideoQuality(it)
                        open = null
                    }, onDismiss = { open = null })
                }
            }
        }
    }
    val rest = available.drop(shown.size).filter { it.first !in InSheetRows }
        .map { (action, run) -> PlayerOverflow(action.painter(casting), stringResource(action.label), run) }
    more(rest)
    when (open) {
        PlayerAction.Devices -> DevicesSheet(coordinator, casting) { open = null }
        PlayerAction.SleepTimer -> SleepTimerDialog(
            sleepMs = sleepMs,
            afterCurrent = sleepAfterCurrent,
            lastMinutes = lastSleepMinutes,
            onDismiss = { open = null },
            onChoose = { choice ->
                open = null
                applySleepChoice(coordinator, scope, choice)
            },
        )
        PlayerAction.GoToArtist -> current?.let { GoToArtistSheet(coordinator, it, status, targets) { open = null } }
        PlayerAction.Details -> video?.let { VideoDetails(coordinator, it.videoId) { open = null } }
        PlayerAction.Lyrics -> lyricsPanel?.let { NowPlayingPanelSheet(it) { open = null } }
        PlayerAction.Speed -> PlaybackFxSheet(player) { open = null }
        PlayerAction.Equalizer -> EqualizerFxSheet(graph) { open = null }
        PlayerAction.SaveQueue -> SaveQueueDialog(coordinator, queue) { open = null }
        else -> Unit
    }
}

/** A row button on a tonal container that tightens while pressed; [active] (a cast, an armed timer) takes the accent. */
@Composable
private fun TonalAction(painter: Painter, label: String, active: Boolean, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = expressivePressShape(interaction, rest = PlayerActionHit / 2, pressed = 14.dp)
    val container = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Row(
        Modifier.height(PlayerActionHit).widthIn(min = PlayerActionHit).clip(shape).background(container)
            .a11yActionLabel(label)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painter, null, Modifier.size(22.dp), tint = content)
        CompositionLocalProvider(LocalContentColor provides content) { trailing() }
    }
}

/** Names and saves [queue] as a mixed playlist, its server songs by their server reference. */
@Composable
private fun SaveQueueDialog(coordinator: PlaybackCoordinator, queue: QueueState, onDismiss: () -> Unit) {
    val graph = coordinator.graph
    val store = graph.mixedPlaylists ?: return
    val snackbar = LocalSnackbar.current
    val labels by coordinator.queueLabels.collectAsStateWithLifecycle()
    var names by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(store) {
        names = try {
            store.playlists().map { it.name }
        } catch (c: CancellationException) {
            throw c
        } catch (e: Exception) {
            graph.logger?.fork("mixed-playlist")?.log(Logger.Level.WARN, "listing mixed playlists to check the new name failed", e)
            emptyList()
        }
    }
    PlaylistNameDialog(
        title = stringResource(Res.string.queue_save_as_playlist),
        confirmLabel = stringResource(Res.string.playlist_create_confirm),
        initial = queue.queueId?.let { labels[it] }.orEmpty(),
        existingNames = names,
        onDismiss = onDismiss,
        onConfirm = { name ->
            try {
                store.create(name, queue.items, queue.items.map(graph.serverRefs::refOf))
                snackbar(getString(Res.string.mixed_playlist_saved, name))
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                graph.logger?.fork("mixed-playlist")?.captureError(TechnicalException("E60077", "queue failed to save as a mixed playlist", cause = e))
                snackbar(errorText("E60077").load())
            }
        },
    )
}
