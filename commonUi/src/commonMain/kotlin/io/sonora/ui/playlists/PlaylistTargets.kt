package io.sonora.ui.playlists

import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.model.PlaylistCapabilities
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.server.ServerSource
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph

/** A playlist songs can be added to: one of the app's own (Sonora, any source) or one a source keeps. */
internal sealed class PlaylistTarget {
    abstract val name: String
    abstract val key: String

    class Sonora(val id: Long, override val name: String) : PlaylistTarget() {
        override val key get() = "mixed:$id"
    }

    class Source(val playlist: CanonicalPlaylist) : PlaylistTarget() {
        override val name get() = playlist.name
        override val key get() = "source:${playlist.uri}"
    }
}

/** The songs being added, each with the track uri its source knows it by (null where no source does). */
internal class PlaylistSongs(val items: List<PlayableItem>, val uris: List<MediaUri?>, val serverRefs: List<String?>) {
    /** The one source instance (`type/instance`) every song belongs to, if they share one. */
    val commonSource: String? = uris.map { it?.let { uri -> "${uri.sourceType}/${uri.instanceId}" } }.distinct().singleOrNull()

    fun fits(playlist: CanonicalPlaylist): Boolean =
        playlist.capabilities.canAddTracks && commonSource == "${playlist.uri.sourceType}/${playlist.uri.instanceId}"
}

internal fun playlistSongs(graph: AppGraph, items: List<PlayableItem>): PlaylistSongs {
    val refs = items.map(graph.serverRefs::refOf)
    val uris = items.mapIndexed { index, item -> trackUriOf(graph, item, refs[index]) }
    return PlaylistSongs(items, uris, refs)
}

private fun trackUriOf(graph: AppGraph, item: PlayableItem, serverRef: String?): MediaUri? {
    if (serverRef != null) {
        val server = graph.serverRefs.server(serverRef.substringBefore('/')) ?: return null
        return ServerSource.uri(server.account, MediaEntityType.Track, serverRef.substringAfter('/'))
    }
    return when (item) {
        is PlayableItem.YtMedia -> YouTubeSource.trackUri(item.videoId)
        is PlayableItem.LocalMedia -> item.mediaId?.let(LocalSource::trackUri) ?: item.videoId?.let(YouTubeSource::trackUri)
        else -> null
    }
}

/** The recently used playlists, newest first, as saved; a source one comes back able to take tracks. */
internal fun recentTargets(graph: AppGraph): List<PlaylistTarget> =
    graph.settings.flow(AppSettings.recentPlaylists).value.lineSequence().mapNotNull(::decodeTarget).toList()

internal suspend fun rememberUsed(graph: AppGraph, target: PlaylistTarget) {
    val rest = recentTargets(graph).filter { it.key != target.key }
    val lines = (listOf(target) + rest).take(RECENT_MAX).map { "${it.key}\t${it.name.replace('\n', ' ').replace('\t', ' ')}" }
    graph.settings.put(AppSettings.recentPlaylists, lines.joinToString("\n"))
}

internal suspend fun forgetTarget(graph: AppGraph, target: PlaylistTarget) {
    val lines = recentTargets(graph).filter { it.key != target.key }.map { "${it.key}\t${it.name}" }
    graph.settings.put(AppSettings.recentPlaylists, lines.joinToString("\n"))
}

private fun decodeTarget(line: String): PlaylistTarget? {
    val key = line.substringBefore('\t')
    val name = line.substringAfter('\t', "")
    return when {
        key.startsWith("mixed:") -> key.removePrefix("mixed:").toLongOrNull()?.let { PlaylistTarget.Sonora(it, name) }
        key.startsWith("source:") -> MediaUri.parse(key.removePrefix("source:"))?.let {
            PlaylistTarget.Source(CanonicalPlaylist(it, name, capabilities = PlaylistCapabilities(canAddTracks = true)))
        }
        else -> null
    }
}

private const val RECENT_MAX = 3
