package io.sonora.core.spi

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.Lyrics
import io.sonora.core.model.MediaUri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Song lyrics, for the parts of the app that show them outside the lyrics feature's own UI. */
interface LyricsFeature : AppFeatureComponent {
    /**
     * The synced line at the play head, paired with the [NowPlayingItem.entry] it belongs to;
     * null while there is none to show.
     */
    fun currentLine(): Flow<Pair<Any, String>?>

    /** The playing track's lyrics paired with its uri; null while there are none. */
    fun nowPlayingLyrics(): Flow<Pair<MediaUri, Lyrics>?> = flowOf(null)

    /** [track]'s lyrics, played or not; null when none are found. */
    suspend fun lyricsOf(track: CanonicalTrack): Lyrics? = null
}
