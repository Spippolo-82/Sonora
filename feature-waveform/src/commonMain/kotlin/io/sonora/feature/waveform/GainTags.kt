package io.sonora.feature.waveform

import io.sonora.core.model.TrackGain
import kmpffmpeg.metadata.MediaFileMetadata

/** The ReplayGain written in the file, or null; Opus writes it as R128 gains. */
internal fun MediaFileMetadata.taggedGain(): TrackGain? {
    val tags = buildMap {
        for (bag in listOf(container.metadataMap) + streams.map { it.metadataMap }) {
            for ((key, value) in bag.all) if (value != null) getOrPut(key.uppercase()) { value }
        }
    }
    val gain = TrackGain(
        trackDb = tags["REPLAYGAIN_TRACK_GAIN"].decibels() ?: tags["R128_TRACK_GAIN"].r128(),
        albumDb = tags["REPLAYGAIN_ALBUM_GAIN"].decibels() ?: tags["R128_ALBUM_GAIN"].r128(),
        trackPeak = tags["REPLAYGAIN_TRACK_PEAK"].number(),
        albumPeak = tags["REPLAYGAIN_ALBUM_PEAK"].number(),
    )
    return gain.takeIf { it.trackDb != null || it.albumDb != null }
}

private fun String?.number(): Double? = this?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }

private fun String?.decibels(): Double? = this?.trim()?.lowercase()?.removeSuffix("db").number()?.takeIf { it in -MAX_GAIN_DB..MAX_GAIN_DB }

/** In 256ths of a dB towards -23 LUFS, 5 dB below ReplayGain's level. */
private fun String?.r128(): Double? = number()?.let { it / 256 + 5 }?.takeIf { it in -MAX_GAIN_DB..MAX_GAIN_DB }

internal const val MAX_GAIN_DB = 51.0
