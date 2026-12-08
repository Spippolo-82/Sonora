package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.download_quality
import io.ymusic.ui.resources.lyrics_title
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_details_comments
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_speed_pitch
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.resources.sound_eq
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The actions the row under Now Playing's seek bar can hold. */
enum class PlayerAction(val key: String, internal val label: StringResource, internal val icon: ImageVector) {
    AddToPlaylist("add_to_playlist", Res.string.menu_add_to_playlist, Symbols.AutoMirrored.Outlined.PlaylistAdd),
    Download("download", Res.string.cd_download, Symbols.Outlined.FileDownload),
    Radio("radio", Res.string.menu_start_radio, Symbols.Outlined.Radio),
    GoToArtist("go_to_artist", Res.string.menu_go_to_artist, Symbols.Outlined.Person),
    Details("details", Res.string.menu_details_comments, Symbols.Outlined.Info),
    Lyrics("lyrics", Res.string.lyrics_title, Symbols.Outlined.Lyrics),
    Speed("speed", Res.string.menu_speed_pitch, Symbols.Outlined.Speed),
    Equalizer("equalizer", Res.string.sound_eq, Symbols.Outlined.Equalizer),
    Quality("quality", Res.string.download_quality, Symbols.Outlined.HighQuality),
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

/** Now Playing's row of the user's chosen actions, those the current item offers; nothing when none is left. */
@Composable
internal fun PlayerQuickActions(coordinator: PlaybackCoordinator, modifier: Modifier = Modifier) {
    val graph = coordinator.graph
    val player = coordinator.player
    val stored by remember(graph) { graph.settings.flow(AppSettings.playerActions) }.collectAsStateWithLifecycle()
    val layout = remember(stored) { arrangeToggled(stored, PlayerAction.entries) { it.key } }
    val current = player.queue.collectAsStateWithLifecycle().value.currentItem ?: return
    val status by player.status.collectAsStateWithLifecycle()
    val songActions = rememberPlayerSongActions(coordinator, current)
    val targets = goToTargets(coordinator, current, status)
    val video = current as? PlayableItem.YtMedia
    val quality = qualityChoices(player)
    var open by remember { mutableStateOf<PlayerAction?>(null) }
    HoldVideoOverlay(open != null)
    val actions = layout.filter { it.on }.mapNotNull { (action) ->
        val run: (() -> Unit)? = when (action) {
            PlayerAction.AddToPlaylist -> songActions.addToPlaylist
            PlayerAction.Download -> songActions.download
            PlayerAction.Radio -> songActions.radio
            PlayerAction.GoToArtist -> if (targets.artistSubject != null || targets.channel != null) ({ open = action }) else null
            PlayerAction.Details -> if (video != null) ({ open = action }) else null
            PlayerAction.Quality -> if (quality != null) ({ open = action }) else null
            PlayerAction.Lyrics, PlayerAction.Speed, PlayerAction.Equalizer -> ({ open = action })
        }
        run?.let { action to it }
    }
    if (actions.isNotEmpty()) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEach { (action, run) ->
                Box {
                    PlayerQuickAction(action, run)
                    if (action == PlayerAction.Quality && quality != null) {
                        QualityMenu(open == action, quality.options, quality.selectedId, onSelect = {
                            player.selectVideoQuality(it)
                            open = null
                        }, onDismiss = { open = null })
                    }
                }
            }
        }
    }
    when (open) {
        PlayerAction.GoToArtist -> GoToArtistSheet(coordinator, current, status, targets) { open = null }
        PlayerAction.Details -> video?.let { VideoDetails(coordinator, it.videoId) { open = null } }
        PlayerAction.Lyrics -> io.ymusic.ui.lyrics.LyricsSheet(coordinator) { open = null }
        PlayerAction.Speed -> PlaybackFxSheet(player) { open = null }
        PlayerAction.Equalizer -> EqualizerFxSheet(graph) { open = null }
        else -> Unit
    }
}

@Composable
private fun PlayerQuickAction(action: PlayerAction, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = expressivePressShape(interaction, rest = 24.dp, pressed = 14.dp)
    val label = stringResource(action.label)
    Box(
        Modifier.size(PlayerActionHit).clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .a11yActionLabel(label)
            .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(action.icon, label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
