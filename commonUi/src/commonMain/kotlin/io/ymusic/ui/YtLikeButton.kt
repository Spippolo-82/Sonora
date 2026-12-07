package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import io.ymusic.dynamicengine.yt.YtVideoDetails
import io.ymusic.dynamicengine.yt.extractVideoDetails
import io.ymusic.dynamicengine.yt.rateVideo
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** The heart for a YouTube video: its "like" on the signed-in account. Hidden while the account cannot rate it. */
@Composable
internal fun YtLikeButton(coordinator: PlaybackCoordinator, videoId: String, iconSize: Dp, hitSize: Dp) {
    val graph = coordinator.graph
    val scope = rememberCoroutineScope()
    val log = remember(graph, videoId) { graph.logger?.fork("like", mapOf("videoId" to videoId)) }
    var details by remember(videoId) { mutableStateOf<YtVideoDetails?>(null) }
    var status by remember(videoId) { mutableStateOf(YtVideoDetails.INDIFFERENT) }
    var errorCode by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(videoId) {
        try {
            val loaded = graph.engines.extractVideoDetails(videoId, log)
            status = loaded.likeStatus
            details = loaded
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "video details for the like heart failed", e)
            errorCode = e.errorCode() ?: "E20166"
        }
    }
    val snackbar = LocalSnackbar.current
    val error = errorCode?.let { errorMessage(it) }
    LaunchedEffect(error) {
        if (error == null) return@LaunchedEffect
        snackbar(error)
        errorCode = null
    }
    val tokens = details?.rateTokens ?: return
    val liked = status == YtVideoDetails.LIKE
    val target = if (liked) YtVideoDetails.INDIFFERENT else YtVideoDetails.LIKE
    val token = tokens[target] ?: return
    ActionIcon(
        if (liked) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
        stringResource(if (liked) Res.string.favorite_remove else Res.string.favorite_add),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = if (liked) DesignColors.Accent else DesignColors.InkMuted,
    ) {
        val previous = status
        status = target
        scope.launch {
            try {
                graph.engines.rateVideo(videoId, target, token, log)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "like from the heart failed", e)
                if (status == target) status = previous
                errorCode = e.errorCode() ?: "E20167"
            }
        }
    }
}
