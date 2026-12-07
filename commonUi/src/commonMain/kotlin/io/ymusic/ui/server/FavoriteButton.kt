package io.ymusic.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.YtLikeButton
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * The heart for the song playing: the music server's favorite for a song streamed from it, the account's like for a
 * YouTube video; hidden for anything else.
 */
@Composable
internal fun FavoriteButton(coordinator: PlaybackCoordinator, iconSize: Dp = 24.dp, hitSize: Dp = 40.dp) {
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    (queue.currentItem as? PlayableItem.YtMedia)?.videoId?.let { videoId ->
        YtLikeButton(coordinator, videoId, iconSize, hitSize)
        return
    }
    val songId = (queue.currentItem as? PlayableItem.LocalMedia)?.let { server?.songIdOf(it.uri) } ?: return
    val current = server ?: return
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val log = remember(coordinator) { coordinator.graph.logger?.fork("favorite") }
    var starred by remember(songId) { mutableStateOf<Boolean?>(null) }

    suspend fun failed(e: Exception, action: String) {
        log?.fork(action, mapOf("song" to songId))?.log(Logger.Level.WARN, "the music server's favorite $action failed", e)
        snackbar(getString(errorText(e)))
    }

    LaunchedEffect(current, songId) {
        starred = try {
            current.isStarred(songId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed(e, "read")
            null
        }
    }
    val on = starred ?: return
    ActionIcon(
        if (on) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
        stringResource(if (on) Res.string.favorite_remove else Res.string.favorite_add),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = if (on) DesignColors.Accent else DesignColors.InkMuted,
    ) {
        starred = !on
        scope.launch {
            try {
                current.setStarred(songId, !on)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                starred = on
                failed(e, "write")
            }
        }
    }
}
