package io.sonora.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import androidx.annotation.WorkerThread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * One line for the log per output in use: which compressed formats the phone's audio chip decodes by itself there.
 * Android has no public way to ask about FLAC.
 */
fun offloadReports(context: Context): Flow<String> = audioOutputs(context)
    .map { output -> "output=${output.kind.name.lowercase()} ${offloadSupport()}" }
    .distinctUntilChanged()
    .flowOn(Dispatchers.IO)

@WorkerThread
private fun offloadSupport(): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "unknown before Android 10"
    val music = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    return listOf(
        Triple("mp3", AudioFormat.ENCODING_MP3, 44_100),
        Triple("aac", AudioFormat.ENCODING_AAC_LC, 44_100),
        Triple("opus", AudioFormat.ENCODING_OPUS, 48_000),
    ).joinToString(" ") { (name, encoding, rate) ->
        val format = AudioFormat.Builder()
            .setEncoding(encoding)
            .setSampleRate(rate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        "$name=" + if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            when (AudioManager.getPlaybackOffloadSupport(format, music)) {
                AudioManager.PLAYBACK_OFFLOAD_GAPLESS_SUPPORTED -> "gapless"
                AudioManager.PLAYBACK_OFFLOAD_SUPPORTED -> "yes"
                else -> "no"
            }
        } else if (AudioManager.isOffloadedPlaybackSupported(format, music)) {
            "yes"
        } else {
            "no"
        }
    }
}
