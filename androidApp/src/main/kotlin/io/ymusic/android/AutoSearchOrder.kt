package io.ymusic.android

import androidx.media3.common.MediaItem
import androidx.media3.session.MediaConstants
import io.sonora.core.model.MediaEntityType
import io.ymusic.android.MediaBrowseTree.Companion.LOCAL_SONG_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.MIXED_LIST_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.MIXED_SONG_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.POD_EPISODE_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.POD_FEED_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.SERVER_ALBUM_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.SERVER_ARTIST_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.SERVER_PLAYLIST_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.SERVER_SONG_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.SMART_MIX_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.YT_LIST_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.YT_LIST_SONG_PREFIX
import io.ymusic.android.MediaBrowseTree.Companion.YT_SONG_PREFIX

/**
 * Auto's search results in the app Search's order: the top result first under [topTitle], then songs, albums,
 * artists, playlists, podcasts and the rest, each source's own order kept within a kind.
 */
internal fun arrangeSearchResults(items: List<MediaItem>, query: String, topTitle: String): List<MediaItem> {
    val sorted = items.sortedBy { kindRank(it.mediaId) }
    val top = topResult(sorted, query) ?: return sorted
    return listOf(top.inGroup(topTitle)) + sorted.filter { it !== top }
}

/** An album or artist named exactly [query], else a song titled so. */
private fun topResult(items: List<MediaItem>, query: String): MediaItem? {
    val words = query.trim()
    if (words.isEmpty()) return null
    fun named(item: MediaItem) = item.mediaMetadata.title?.toString().equals(words, ignoreCase = true)
    return items.firstOrNull { kindRank(it.mediaId) in ALBUM..ARTIST && named(it) }
        ?: items.firstOrNull { kindRank(it.mediaId) == SONG && named(it) }
}

private fun kindRank(mediaId: String): Int = when {
    SONG_PREFIXES.any(mediaId::startsWith) -> SONG
    mediaId.startsWith(SERVER_ALBUM_PREFIX) || AutoSourcePages.isEntity(mediaId, MediaEntityType.Album) -> ALBUM
    mediaId.startsWith(SERVER_ARTIST_PREFIX) || AutoSourcePages.isEntity(mediaId, MediaEntityType.Artist) -> ARTIST
    LIST_PREFIXES.any(mediaId::startsWith) -> PLAYLIST
    mediaId.startsWith(POD_FEED_PREFIX) || mediaId.startsWith(POD_EPISODE_PREFIX) -> PODCAST
    else -> OTHER
}

private fun MediaItem.inGroup(title: String): MediaItem {
    val extras = android.os.Bundle(mediaMetadata.extras ?: android.os.Bundle()).apply {
        putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, title)
    }
    return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

private val SONG_PREFIXES = listOf(SERVER_SONG_PREFIX, AutoSourcePages.SONG_PREFIX, LOCAL_SONG_PREFIX, MIXED_SONG_PREFIX, YT_LIST_SONG_PREFIX, YT_SONG_PREFIX)
private val LIST_PREFIXES = listOf(SERVER_PLAYLIST_PREFIX, MIXED_LIST_PREFIX, SMART_MIX_PREFIX, YT_LIST_PREFIX)
private const val SONG = 0
private const val ALBUM = 1
private const val ARTIST = 2
private const val PLAYLIST = 3
private const val PODCAST = 4
private const val OTHER = 5
