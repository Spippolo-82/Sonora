package io.ymusic.ui.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_ok
import io.ymusic.ui.resources.rating_stars
import io.ymusic.ui.resources.rating_title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

internal val RatingGold = Color(0xFFFFC94D)

/** Five stars; a tap on the star already given takes the rating away. */
@Composable
internal fun RatingStars(stars: Int, onRate: (Int) -> Unit, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for (star in 1..5) {
            val label = stringResource(Res.string.rating_stars, star)
            Box(
                Modifier
                    .size(size + 12.dp)
                    .clip(CircleShape)
                    .selectable(selected = star <= stars, role = Role.RadioButton) { onRate(if (star == stars) 0 else star) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Symbols.Filled.Star, null, Modifier.size(size), tint = if (star <= stars) RatingGold else DesignColors.InkFaint.copy(alpha = 0.45f))
            }
        }
    }
}

/**
 * The user's stars for a song, album or artist on [server], read once and written as they change; null while unknown
 * or where the server keeps no ratings. [known] is the rating a list already gave, shown until the server answers.
 */
@Composable
internal fun rememberRating(server: MusicServer, kind: RatedKind, id: String?, known: Int? = null): Pair<Int?, (Int) -> Unit> {
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    var stars by remember(server, kind, id) { mutableStateOf(known.takeIf { server.ratesItems && id != null }) }
    LaunchedEffect(server, kind, id) {
        if (!server.ratesItems || id == null) return@LaunchedEffect
        stars = try {
            server.rating(kind, id) ?: 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            stars
        }
    }
    val rate: (Int) -> Unit = rate@{ next ->
        val before = stars
        if (id == null) return@rate
        stars = next
        scope.launch {
            try {
                server.setRating(kind, id, next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stars = before
                snackbar(getString(errorText(e)))
            }
        }
    }
    return stars to rate
}

/** The playing server song's stars, under its title in Now Playing. */
@Composable
internal fun NowPlayingRating(coordinator: PlaybackCoordinator, modifier: Modifier = Modifier) {
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    val current = server?.takeIf { it.ratesItems } ?: return
    val songId = (queue.currentItem as? PlayableItem.LocalMedia)?.let { current.songIdOf(it.uri) } ?: return
    val (stars, rate) = rememberRating(current, RatedKind.Song, songId)
    RatingStars(stars ?: 0, rate, modifier, size = 18.dp)
}

/** Rates one song from its menu. */
@Composable
internal fun RateSongDialog(server: MusicServer, song: ServerSong, onDismiss: () -> Unit) {
    val (stars, rate) = rememberRating(server, RatedKind.Song, song.id, song.rating)
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.rating_title)) },
        text = { RatingStars(stars ?: 0, rate, size = 30.dp) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_ok)) } },
    )
}
