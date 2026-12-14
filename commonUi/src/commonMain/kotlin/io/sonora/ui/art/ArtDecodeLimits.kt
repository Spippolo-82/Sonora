package io.sonora.ui.art

/**
 * Upper bounds on a cover's decoded longer side, per surface. Lossless and server covers are often
 * 3000px or more; decoding them at a large box's full pixel size costs RAM a phone cannot spare.
 */
object ArtDecodeLimits {
    /** Rows, grid tiles, shelf cards, headers and the mini-player: one bitmap of at most ~4 MB. */
    const val COVER_PX = 1024

    /** Now Playing's full-screen art and its blurred backdrop, which share one decode. */
    const val NOW_PLAYING_PX = 1600
}
