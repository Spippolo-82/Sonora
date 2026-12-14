package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind
import io.ymusic.dynamicengine.yt.YtVideoDetails
import io.ymusic.dynamicengine.yt.extractVideoDetails
import io.ymusic.dynamicengine.yt.rateVideo
import io.ymusic.player.PlayableItem
import io.ymusic.ui.server.errorText
import io.ymusic.ui.server.rememberRating
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import projectcommon.error.errorCode

/** What the heart and the stars of one item show and do; a null [liked] or [rating] hides that control. */
internal class ItemMarkState(val liked: Boolean?, val rating: Int?, val toggleLike: () -> Unit, val rate: (Int) -> Unit)

/**
 * The heart and stars of [item], kept where its source keeps them: the music server's favorite and rating, the YouTube
 * account's like; whatever the source keeps none of (a phone song, a podcast episode, a video's stars, a server without
 * ratings, YouTube while signed out) is kept on this device.
 */
@Composable
internal fun rememberItemMark(coordinator: PlaybackCoordinator, item: PlayableItem?): ItemMarkState {
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val target = item?.let { markTargetOf(it, server) }
    return rememberItemMark(coordinator, target)
}

/** [item] as a [MarkTarget]: a song of [server] when its uri is one of that server's songs. */
internal fun markTargetOf(item: PlayableItem, server: MusicServer?): MarkTarget? {
    val songId = (item as? PlayableItem.LocalMedia)?.let { server?.songIdOf(it.uri) }
    val videoId = item.videoId
    return when {
        songId != null && server != null -> MarkTarget.Song(server, songId)
        videoId != null -> MarkTarget.Video(videoId)
        item is PlayableItem.LocalMedia -> MarkTarget.File(item.uri)
        else -> null
    }
}

/** The app's playback, for the heart and stars of an item's menu; null where no app is around it, as in a preview. */
internal val LocalPlayback = staticCompositionLocalOf<PlaybackCoordinator?> { null }

/** What a heart and stars belong to: a song of a music server, a YouTube video, or any other file or stream by its uri. */
internal sealed interface MarkTarget {
    data class Song(val server: MusicServer, val songId: String) : MarkTarget
    data class Video(val videoId: String) : MarkTarget
    data class File(val uri: String) : MarkTarget
}

@Composable
internal fun rememberItemMark(coordinator: PlaybackCoordinator, target: MarkTarget?): ItemMarkState {
    val graph = coordinator.graph
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val serverNow = (target as? MarkTarget.Song)?.server
    val songId = (target as? MarkTarget.Song)?.songId
    val videoId = (target as? MarkTarget.Video)?.videoId
    val key = when (target) {
        is MarkTarget.Song -> "srv:${target.server.account.id}:${target.songId}"
        is MarkTarget.Video -> "yt:${target.videoId}"
        is MarkTarget.File -> "uri:${target.uri}"
        null -> null
    }
    val local = graph.playHistory?.marks
    val stored by remember(local, key) { key?.let { local?.mark(it) } ?: flowOf(null) }.collectAsState(null)
    val log = remember(graph, key) { graph.logger?.fork("item-mark", mapOf("item" to key.orEmpty())) }

    suspend fun failed(e: Exception, action: String) {
        log?.fork(action)?.log(Logger.Level.WARN, "a heart or stars $action failed", e)
        snackbar(getString(errorText(e)))
    }

    var serverLiked by remember(serverNow, songId) { mutableStateOf<Boolean?>(null) }
    if (serverNow != null && songId != null) {
        LaunchedEffect(serverNow, songId) {
            serverLiked = try {
                serverNow.isStarred(songId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(e, "read")
                null
            }
        }
    }

    var ytDetails by remember(videoId) { mutableStateOf<YtVideoDetails?>(null) }
    var ytStatus by remember(videoId) { mutableStateOf(YtVideoDetails.INDIFFERENT) }
    if (videoId != null && songId == null) {
        LaunchedEffect(videoId) {
            try {
                val loaded = graph.engines.extractVideoDetails(videoId, log)
                ytStatus = loaded.likeStatus
                ytDetails = loaded
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "video details for the heart failed; the heart stays on this device", e)
            }
        }
    }
    val ytTokens = ytDetails?.rateTokens.takeIf { songId == null }
    var ytError by remember { mutableStateOf<String?>(null) }
    val ytErrorText = ytError?.let { errorMessage(it) }
    LaunchedEffect(ytErrorText) {
        if (ytErrorText == null) return@LaunchedEffect
        snackbar(ytErrorText)
        ytError = null
    }

    val (serverStars, rateOnServer) = if (serverNow != null && serverNow.ratesItems && songId != null) {
        rememberRating(serverNow, RatedKind.Song, songId)
    } else {
        null to { _: Int -> }
    }

    val liked: Boolean? = when {
        songId != null -> serverLiked
        ytTokens != null -> ytStatus == YtVideoDetails.LIKE
        key != null && local != null -> stored?.liked ?: false
        else -> null
    }
    val rating: Int? = when {
        serverNow != null && serverNow.ratesItems && songId != null -> serverStars
        key != null && local != null -> stored?.rating ?: 0
        else -> null
    }
    val toggleLike: () -> Unit = toggle@{
        val on = liked ?: return@toggle
        when {
            songId != null && serverNow != null -> {
                serverLiked = !on
                scope.launch {
                    try {
                        serverNow.setStarred(songId, !on)
                        target?.let { coordinator.reportLiked(it, !on) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        serverLiked = on
                        failed(e, "write")
                    }
                }
            }
            ytTokens != null && videoId != null -> {
                val target = if (on) YtVideoDetails.INDIFFERENT else YtVideoDetails.LIKE
                val token = ytTokens[target] ?: return@toggle
                val previous = ytStatus
                ytStatus = target
                scope.launch {
                    try {
                        graph.engines.rateVideo(videoId, target, token, log)
                        coordinator.reportLiked(MarkTarget.Video(videoId), target == YtVideoDetails.LIKE)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.log(Logger.Level.WARN, "like from the heart failed", e)
                        if (ytStatus == target) ytStatus = previous
                        ytError = e.errorCode() ?: "E20167"
                    }
                }
            }
            key != null && local != null -> scope.launch {
                local.setLiked(key, !on)
                target?.let { coordinator.reportLiked(it, !on) }
            }
        }
    }
    val rate: (Int) -> Unit = rate@{ stars ->
        when {
            serverNow != null && serverNow.ratesItems && songId != null -> rateOnServer(stars)
            key != null && local != null -> scope.launch { local.setRating(key, stars) }
        }
    }
    return ItemMarkState(liked, rating, toggleLike, rate)
}
