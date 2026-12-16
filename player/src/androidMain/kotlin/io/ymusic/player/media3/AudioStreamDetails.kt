package io.ymusic.player.media3

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import io.ymusic.player.AudioStreamInfo

/** [format] as the player reports it, spatialized when the system Spatializer takes it with [attributes]. */
@UnstableApi
internal fun audioStreamOf(format: Format, context: Context, attributes: AudioAttributes): AudioStreamInfo {
    val channels = format.channelCount.takeIf { it != Format.NO_VALUE && it > 0 }
    val rate = format.sampleRate.takeIf { it != Format.NO_VALUE && it > 0 }
    return AudioStreamInfo(
        codec = codecName(format.sampleMimeType ?: format.codecs),
        sampleRateHz = rate,
        bitDepth = bitDepthOf(format.pcmEncoding),
        channels = channels,
        spatialized = channels != null && spatialized(context, attributes, channels, rate),
    )
}

private fun codecName(mime: String?): String? = when (mime) {
    null -> null
    MimeTypes.AUDIO_FLAC -> "FLAC"
    MimeTypes.AUDIO_OPUS -> "Opus"
    MimeTypes.AUDIO_AAC -> "AAC"
    MimeTypes.AUDIO_MPEG, MimeTypes.AUDIO_MPEG_L2 -> "MP3"
    MimeTypes.AUDIO_VORBIS -> "Vorbis"
    MimeTypes.AUDIO_ALAC -> "ALAC"
    MimeTypes.AUDIO_AC3 -> "AC-3"
    MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "E-AC-3"
    MimeTypes.AUDIO_AC4 -> "AC-4"
    MimeTypes.AUDIO_TRUEHD -> "TrueHD"
    MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS -> "DTS"
    MimeTypes.AUDIO_RAW, MimeTypes.AUDIO_WAV -> "PCM"
    else -> mime.substringAfter('/').removePrefix("x-").uppercase().takeIf { it.isNotBlank() }
}

private fun bitDepthOf(encoding: Int): Int? = when (encoding) {
    C.ENCODING_PCM_8BIT -> 8
    C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
    C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
    C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
    else -> null
}

@UnstableApi
private fun spatialized(context: Context, attributes: AudioAttributes, channels: Int, rate: Int?): Boolean {
    if (Build.VERSION.SDK_INT < 32 || channels <= 2) return false
    val spatializer = context.getSystemService(AudioManager::class.java)?.spatializer ?: return false
    if (!spatializer.isAvailable || !spatializer.isEnabled) return false
    val format = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setChannelMask(Util.getAudioTrackChannelConfig(channels))
        .apply { if (rate != null) setSampleRate(rate) }
        .build()
    return spatializer.canBeSpatialized(attributes.platformAudioAttributes, format)
}
