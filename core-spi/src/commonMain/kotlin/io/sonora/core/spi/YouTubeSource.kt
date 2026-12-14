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

    fun uri(type: MediaEntityType, id: String): MediaUri = MediaUri(SOURCE_TYPE, INSTANCE_ID, type, id)

    fun trackUri(videoId: String): MediaUri = uri(MediaEntityType.Track, videoId)

    fun isYouTube(uri: MediaUri): Boolean = uri.sourceType == SOURCE_TYPE && uri.instanceId == INSTANCE_ID
}
