@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import android.content.Context
import android.os.Build
import androidx.annotation.WorkerThread
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.DefaultAudioOffloadSupportProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * One line for the log per output in use: which compressed formats the phone's audio chip decodes by itself there, as
 * the player itself asks. Android has no public way to ask about FLAC. [engine] learns whether there is any.
 */
fun offloadReports(context: Context, engine: SilenceEdges): Flow<String> = audioOutputs(context)
    .map { output ->
        val support = offloadSupport(context)
        if (support.values.any { it != NO_OFFLOAD }) engine.energySaverAvailable.value = true
        "output=${output.kind.name.lowercase()} ${support.entries.joinToString(" ") { "${it.key}=${it.value}" }}"
    }
    .distinctUntilChanged()
    .flowOn(Dispatchers.IO)

private const val NO_OFFLOAD = "no"

@WorkerThread
private fun offloadSupport(context: Context): Map<String, String> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyMap()
    val chip = DefaultAudioOffloadSupportProvider(context)
    return listOf(
        Triple("mp3", MimeTypes.AUDIO_MPEG, 44_100),
        Triple("aac", MimeTypes.AUDIO_AAC, 44_100),
        Triple("opus", MimeTypes.AUDIO_OPUS, 48_000),
    ).associate { (name, mimeType, rate) ->
        val song = Format.Builder().setSampleMimeType(mimeType).setCodecs(AAC_LC.takeIf { mimeType == MimeTypes.AUDIO_AAC })
            .setSampleRate(rate).setChannelCount(2).build()
        val support = chip.getAudioOffloadSupport(song, MusicAudioAttributes)
        name to when {
            support.isGaplessSupported -> "gapless"
            support.isFormatSupported -> "yes"
            else -> NO_OFFLOAD
        }
    }
}

private const val AAC_LC = "mp4a.40.2"
