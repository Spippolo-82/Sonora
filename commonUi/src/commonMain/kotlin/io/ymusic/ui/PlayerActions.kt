package io.ymusic.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.player.PlayableItem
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
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_details_comments
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_speed_pitch
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.resources.section_connect
import io.ymusic.ui.resources.sound_eq
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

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
    ;

    internal val painter: Painter
        @Composable get() = icon?.let { rememberVectorPainter(it) } ?: painterResource(Res.drawable.ic_sleep_timer)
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
        } else {
            null
        },
        download = if (downloadLauncher != null && downloadable != null) ({ downloadLauncher.launch(downloadable) }) else null,
    )
}

/**
 * The first [slots] of the user's buttons that apply to what is playing, emitted into the caller's row: one the item
 * does not offer gives its place to the next.
 */
@Composable
internal fun PlayerActionButtons(coordinator: PlaybackCoordinator, onQueue: (() -> Unit)?, slots: Int) {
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
    val current = player.queue.collectAsStateWithLifecycle().value.currentItem
    val status by player.status.collectAsStateWithLifecycle()
    val songActions = rememberPlayerSongActions(coordinator, current)
    val targets = goToTargets(coordinator, current, status)
    val video = current as? PlayableItem.YtMedia
    val quality = qualityChoices(player)
    val share = LocalShareYoutube.current
    var open by remember { mutableStateOf<PlayerAction?>(null) }
    HoldVideoOverlay(open != null)
    val shown = layout.filter { it.on }.mapNotNull { (action) ->
        val run: (() -> Unit)? = when (action) {
            PlayerAction.Devices -> if (coordinator.cast != null || graph.deviceConnect != null) ({}) else null
            PlayerAction.SleepTimer -> ({})
            PlayerAction.Share -> current?.videoId?.let { id -> share?.let { { it(YtFeedItem.KIND_VIDEO, id) } } }
            PlayerAction.Lyrics -> current?.let { { open = action } }
            PlayerAction.Queue -> onQueue
            PlayerAction.Quality -> quality?.let { { open = action } }
            PlayerAction.AddToPlaylist -> songActions.addToPlaylist
            PlayerAction.Download -> songActions.download
            PlayerAction.Radio -> songActions.radio
            PlayerAction.GoToArtist -> if (current != null && (targets.artistSubject != null || targets.channel != null)) ({ open = action }) else null
            PlayerAction.Details -> video?.let { { open = action } }
            PlayerAction.Speed, PlayerAction.Equalizer -> ({ open = action })
        }
        run?.let { action to it }
    }.take(slots)
    shown.forEach { (action, run) ->
        when (action) {
            PlayerAction.Devices -> io.ymusic.ui.connect.DevicesButton(coordinator, hitSize = PlayerActionHit)
            PlayerAction.SleepTimer -> PlayerSleepTimerButton(coordinator, hitSize = PlayerActionHit, countdown = true)
            PlayerAction.Quality -> Box {
                ActionIcon(action.painter, stringResource(action.label), hitSize = PlayerActionHit, onClick = run)
                quality?.let { choices ->
                    QualityMenu(open == action, choices.options, choices.selectedId, onSelect = {
                        player.selectVideoQuality(it)
                        open = null
                    }, onDismiss = { open = null })
                }
            }
            else -> ActionIcon(action.painter, stringResource(action.label), hitSize = PlayerActionHit, onClick = run)
        }
    }
    when (open) {
        PlayerAction.GoToArtist -> current?.let { GoToArtistSheet(coordinator, it, status, targets) { open = null } }
        PlayerAction.Details -> video?.let { VideoDetails(coordinator, it.videoId) { open = null } }
        PlayerAction.Lyrics -> io.ymusic.ui.lyrics.LyricsSheet(coordinator) { open = null }
        PlayerAction.Speed -> PlaybackFxSheet(player) { open = null }
        PlayerAction.Equalizer -> EqualizerFxSheet(graph) { open = null }
        else -> Unit
    }
}
