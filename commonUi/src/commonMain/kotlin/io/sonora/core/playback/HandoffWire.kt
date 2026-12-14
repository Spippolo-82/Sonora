package io.sonora.core.playback

import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.player.QueueOrigin
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import projectcommon.json.boolOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/**
 * Queue items as they travel between Sonora devices (hand-off, history sync): YouTube items and streams at a web
 * address; files of the device that plays them don't.
 */
internal object HandoffWire {
    fun travels(item: PlayableItem): Boolean = when (item) {
        is PlayableItem.YtMedia -> true
        is PlayableItem.LocalMedia -> item.uri.startsWith("https://") || item.uri.startsWith("http://")
    }

    fun JsonObjectBuilder.encode(item: PlayableItem) {
        when (item) {
            is PlayableItem.YtMedia -> {
                put("kind", "yt")
                put("videoId", item.videoId)
                item.title?.let { put("title", it) }
                item.artist?.let { put("artist", it) }
                item.thumbnailUrl?.let { put("thumb", it) }
                item.duration?.let { put("durationText", it) }
                item.durationMs?.let { put("duration", it) }
                put("live", item.live)
                item.channelUrl?.let { put("channel", it) }
            }
            is PlayableItem.LocalMedia -> {
                put("kind", "stream")
                put("uri", item.uri)
                item.title?.let { put("title", it) }
                item.artist?.let { put("artist", it) }
                item.album?.let { put("album", it) }
                item.thumbnailUrl?.let { put("thumb", it) }
                item.durationMs?.let { put("duration", it) }
            }
        }
    }

    fun decode(o: JsonObject): PlayableItem? = when (o.stringOrNull("kind")) {
        "yt" -> o.stringOrNull("videoId")?.let { videoId ->
            PlayableItem.YtMedia(
                videoId = videoId,
                title = o.stringOrNull("title"),
                artist = o.stringOrNull("artist"),
                thumbnailUrl = o.stringOrNull("thumb"),
                duration = o.stringOrNull("durationText"),
                durationMs = o.longOrNull("duration"),
                live = o.boolOrNull("live") == true,
                channelUrl = o.stringOrNull("channel"),
            )
        }
        "stream" -> o.stringOrNull("uri")?.takeIf { it.startsWith("https://") || it.startsWith("http://") }?.let { uri ->
            PlayableItem.LocalMedia(
                uri = uri,
                title = o.stringOrNull("title"),
                artist = o.stringOrNull("artist"),
                album = o.stringOrNull("album"),
                thumbnailUrl = o.stringOrNull("thumb"),
                durationMs = o.longOrNull("duration"),
            )
        }
        else -> null
    }

    fun isPlaying(player: Player): Boolean {
        val prepared = player.status.value.state as? PlaybackState.Prepared ?: return false
        return prepared.playWhenReady && !prepared.ended
    }

    /** [player]'s queue from the current item on, as far as it can play elsewhere; null when the current item can't. */
    fun queue(player: Player): JsonObject? {
        val queue = player.queue.value
        val current = queue.currentItem?.takeIf(::travels) ?: return null
        val items = queue.items.filter(::travels)
        return buildJsonObject {
            putJsonArray("items") { items.forEach { item -> addJsonObject { encode(item) } } }
            put("index", items.indexOf(current))
            put("position", player.progress.value.positionMs)
            put("playing", isPlaying(player))
            put("shuffle", queue.shuffle)
            put("loop", queue.loopMode.name)
        }
    }

    /** Plays a [queue] of another device on [player]; false when none of its items plays here. */
    fun play(player: Player, queue: JsonObject): Boolean {
        val items = queue.objects("items").mapNotNull(::decode)
        if (items.isEmpty()) return false
        val index = (queue.intOrNull("index") ?: 0).coerceIn(0, items.lastIndex)
        player.setShuffle(queue.boolOrNull("shuffle") == true)
        LoopMode.entries.firstOrNull { it.name == queue.stringOrNull("loop") }?.let(player::setLoopMode)
        player.setQueue(
            items,
            playIndex = index,
            startPositionMs = queue.longOrNull("position") ?: 0L,
            playWhenReady = queue.boolOrNull("playing") != false,
            origin = QueueOrigin.Playlist,
        )
        return true
    }
}
