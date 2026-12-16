package io.sonora.core.spi

/**
 * What the app does with streams a feature lists, such as podcast episodes, installed by the app. A null action is one
 * this app cannot take (no playlists, no downloads, sharing turned off).
 */
interface StreamActions : AppFeatureComponent {
    /** Adds [items] after the playing entry when [next], else at the end of the queue. */
    fun queue(items: List<StreamItem>, next: Boolean)

    /** Opens the playlist picker for [items]. */
    val addToPlaylist: ((List<StreamItem>) -> Unit)?

    /** Downloads [items] as they are, and tells the user how many went. */
    val download: ((List<StreamItem>) -> Unit)?

    /** Opens the share sheet for one stream. */
    val share: ((StreamItem) -> Unit)?
}
