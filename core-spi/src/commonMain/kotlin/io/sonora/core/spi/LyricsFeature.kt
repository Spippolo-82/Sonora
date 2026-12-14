package io.sonora.core.spi

import kotlinx.coroutines.flow.Flow

/** Song lyrics, for the parts of the app that show them outside the lyrics feature's own UI. */
interface LyricsFeature : AppFeatureComponent {
    /**
     * The synced line at the play head, paired with the [NowPlayingItem.entry] it belongs to;
     * null while there is none to show.
     */
    fun currentLine(): Flow<Pair<Any, String>?>
}
