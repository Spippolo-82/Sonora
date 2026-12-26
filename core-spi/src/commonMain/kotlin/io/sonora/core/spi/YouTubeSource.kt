package io.sonora.core.spi

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri

/**
 * YouTube's one instance: its [MediaUri]s are `sonora://youtube/default/<entityType>/<entityId>`, the
 * entity id being the YouTube id (a videoId, an album or artist browseId, a playlistId).
 */
object YouTubeSource {
    const val SOURCE_TYPE = "youtube"
    const val INSTANCE_ID = "default"

    /** The menu keys of the user's two switches over this one source: its videos, and YouTube Music. */
    const val VIDEO_KEY = SOURCE_TYPE
    const val MUSIC_KEY = "youtube_music"

    /** Stored beside [VIDEO_KEY] once the user switched [MUSIC_KEY] off alone. */
    const val MUSIC_OFF = "-$MUSIC_KEY"

    /**
     * The keys switched on in a stored list of active sources, empty meaning every one. [VIDEO_KEY] stood for YouTube
     * Music too in lists saved before it had a key of its own, so alone and without [MUSIC_OFF] it brings it along.
     */
    fun activeKeys(stored: String): Set<String> {
        val keys = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val on = keys - MUSIC_OFF
        return if (VIDEO_KEY in on && MUSIC_OFF !in keys) on + MUSIC_KEY else on
    }

    fun uri(type: MediaEntityType, id: String): MediaUri = MediaUri(SOURCE_TYPE, INSTANCE_ID, type, id)

    fun trackUri(videoId: String): MediaUri = uri(MediaEntityType.Track, videoId)

    fun isYouTube(uri: MediaUri): Boolean = uri.sourceType == SOURCE_TYPE && uri.instanceId == INSTANCE_ID
}
