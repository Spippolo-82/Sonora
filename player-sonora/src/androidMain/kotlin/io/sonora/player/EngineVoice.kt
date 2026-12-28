@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import android.content.Context
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import io.sonora.player.media3.AudioFxProcessor
import io.sonora.player.media3.AudioFxProcessorChain
import io.sonora.player.media3.AudioFxTimingSink
import io.sonora.player.media3.FloatPcmProcessor
import io.sonora.player.media3.FloatPcmSink
import io.sonora.player.media3.ParametricEqProcessor
import io.ymusic.mse.AudioFxNative
import io.ymusic.player.PlaybackConfig
import projectcommon.net.HostCredentials

/** Music, spatialized where the device can (a multichannel track through the Spatializer); focus stays with the shell. */
internal val MusicAudioAttributes = AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA)
    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
    .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
    .build()

/**
 * One ExoPlayer with its own sound effects. The engine's main player and the one that plays a crossfade's outgoing
 * tail are both built here, so a song decodes, signs in to its host and sounds the same on either.
 */
internal class EngineVoice(
    context: Context,
    private val parametricEq: ParametricEqControl?,
    readAhead: Boolean,
    private val streams: StreamCache? = null,
    private val startLog: StartLog? = null,
    private val chip: ChipTrackSelector? = null,
) {
    val fxHandle = AudioFxNative.create()
    private val fxProcessor = AudioFxProcessor(fxHandle)
    private val floatPcm = FloatPcmProcessor()
    private var timing: AudioFxTimingSink? = null

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setLooper(Looper.getMainLooper())
        .apply { chip?.let(::setTrackSelector) }
        .setRenderersFactory(
            object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioOutputPlaybackParams: Boolean,
                ): AudioSink = AudioFxTimingSink(
                    FloatPcmSink(
                        DefaultAudioSink.Builder(context)
                            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                            .setAudioProcessorChain(AudioFxProcessorChain(floatPcm, fxProcessor, parametricEq?.let(::ParametricEqProcessor)))
                            .build(),
                        floatPcm,
                        onSong = { song, decoded -> chip?.reachedOutput(song, decoded) },
                        onRefused = { song -> chip?.refusedByChip(song) },
                        startLog?.let { it::sound },
                    ),
                ).also { timing = it }
            }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON),
        )
        .setLoadControl(if (readAhead) readAheadLoadControl() else DefaultLoadControl())
        // Follows 308 and http→https redirects itself: HttpURLConnection follows neither.
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(DefaultDataSource.Factory(context, network()))
                .setLoadErrorHandlingPolicy(PatientLoadErrorPolicy()),
        )
        .setAudioAttributes(MusicAudioAttributes, false)
        .build()
        .also { startLog?.watch(it) }

    init {
        streams?.let { cache ->
            player.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    if (error.isUnreadable()) player.currentMediaItem?.localConfiguration?.uri?.let(cache::forget)
                }
            })
        }
    }

    private fun network(): DataSource.Factory {
        val direct = signedIn(DefaultHttpDataSource.Factory())
        if (streams == null) return direct
        // A server answers 200 to a refused request too, with the reason as text: that must not be kept as a song.
        val songs = signedIn(DefaultHttpDataSource.Factory().setContentTypePredicate { !isText(it) })
        return StreamCacheSource.Factory(streams, direct, songs)
    }

    private fun signedIn(http: DefaultHttpDataSource.Factory): DataSource.Factory =
        ResolvingDataSource.Factory(http.setAllowCrossProtocolRedirects(true).setTransferListener(startLog)) { spec ->
            HostCredentials.authorizationFor(spec.uri.toString())
                ?.let { spec.withAdditionalHeaders(mapOf("Authorization" to it)) } ?: spec
        }

    /**
     * The ten bands and the bass boost give way to the parametric curve; the preamp stays, it carries the
     * normalization boost. A [plain] song goes without any of it.
     */
    fun applyColor(config: PlaybackConfig, plain: Boolean) {
        if (fxHandle == 0L) return
        val bands = !plain && parametricEq?.curve == null
        AudioFxNative.setEq(fxHandle, FloatArray(10) { i -> if (bands) config.eqBands.getOrElse(i) { 0f } else 0f })
        AudioFxNative.setBass(fxHandle, if (bands) config.bassBoostDb else 0f)
        AudioFxNative.setVirtualizer(fxHandle, if (plain) 1f else config.virtualizer)
        AudioFxNative.setPreamp(fxHandle, if (plain) 0f else config.preampDb)
    }

    fun levels(out: FloatArray): Int =
        if (fxHandle == 0L) 0 else AudioFxNative.levels(fxHandle, out, timing?.pendingFrames() ?: 0)

    /** The player goes first: its playback thread runs the effects behind [fxHandle]. */
    fun release() {
        player.release()
        AudioFxNative.destroy(fxHandle)
    }

    private fun readAheadLoadControl() = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            MIN_BUFFER_MS,
            MAX_BUFFER_MS,
            START_BUFFER_MS,
            DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
        )
        .setTargetBufferBytes(TARGET_BUFFER_BYTES)
        .build()
}
