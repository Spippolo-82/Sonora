package io.ymusic.player

import kotlin.math.log10
import kotlin.math.min

/** Which ReplayGain value levels a song: none, the song's own, or its album's (keeping the album's internal dynamics). */
enum class NormalizationMode { Off, Track, Album }

/**
 * Volume normalization of local and server songs by their ReplayGain. [preampDb] is added to every measured song;
 * [preventClipping] caps the gain where the song's peak would go past full scale (an unknown peak counts as full
 * scale, so an unmeasured peak is never raised).
 */
data class Normalization(
    val mode: NormalizationMode = NormalizationMode.Track,
    val preampDb: Float = 0f,
    val preventClipping: Boolean = true,
)

/** A file's ReplayGain found outside its queue item: gains in dB, peaks with 1.0 at full scale, null when unknown. */
data class MeasuredGain(val trackDb: Double?, val albumDb: Double?, val trackPeak: Double?, val albumPeak: Double?)

/**
 * A file on the device whose item has no gain, or a YouTube download, whose own gain levels it to YouTube's
 * loudness rather than ReplayGain's.
 */
val PlayableItem.LocalMedia.takesMeasuredGain: Boolean
    get() = !uri.startsWith("http://", ignoreCase = true) && !uri.startsWith("https://", ignoreCase = true) &&
        (videoId != null || loudnessGainDb == null && albumGainDb == null)

internal fun PlayableItem.LocalMedia.withGain(gain: MeasuredGain): PlayableItem.LocalMedia =
    copy(loudnessGainDb = gain.trackDb, albumGainDb = gain.albumDb, trackPeak = gain.trackPeak, albumPeak = gain.albumPeak)

/** The gain in dB [normalization] gives this item: 0 when it is off or the item was never measured. */
internal fun PlayableItem.normalizationGainDb(normalization: Normalization): Float {
    val local = this as? PlayableItem.LocalMedia ?: return 0f
    if (normalization.mode == NormalizationMode.Off) return 0f
    val album = normalization.mode == NormalizationMode.Album && local.albumGainDb != null
    val gain = (if (album) local.albumGainDb else local.loudnessGainDb) ?: return 0f
    val peak = if (album) local.albumPeak ?: local.trackPeak else local.trackPeak
    var db = gain + normalization.preampDb
    if (normalization.preventClipping) db = min(db, -20 * log10(min(peak ?: 1.0, 1.0).coerceAtLeast(MIN_PEAK)))
    return db.toFloat()
}

private const val MIN_PEAK = 1e-4
