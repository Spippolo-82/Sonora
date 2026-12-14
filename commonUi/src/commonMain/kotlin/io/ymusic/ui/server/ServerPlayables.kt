package io.ymusic.ui.server

import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.ymusic.player.PlayableItem

/** The queue items for [songs]: http streams the local engine plays like files. */
suspend fun MusicServer.playable(songs: List<ServerSong>): List<PlayableItem.LocalMedia> = streams(songs).map { stream ->
    val song = stream.song
    PlayableItem.LocalMedia(
        uri = stream.uri,
        title = song.title,
        artist = song.artist,
        album = song.album,
        thumbnailUrl = stream.thumbnailUrl,
        durationMs = song.durationMs,
        loudnessGainDb = song.gainDb,
        albumGainDb = song.albumGainDb,
        trackPeak = song.trackPeak,
        albumPeak = song.albumPeak,
    )
}
