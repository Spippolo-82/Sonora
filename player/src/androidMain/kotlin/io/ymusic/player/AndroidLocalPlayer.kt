@file:androidx.annotation.OptIn(UnstableApi::class)

package io.ymusic.player

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.ui.SubtitleView
import io.ymusic.mse.AudioFxNative
import io.ymusic.player.media3.AudioFxProcessor
import io.ymusic.player.media3.AudioFxProcessorChain
import io.ymusic.player.media3.AudioFxTimingSink
import io.ymusic.player.media3.audioStreamOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import projectcommon.net.HostCredentials
import java.io.FileNotFoundException

/** Music, spatialized where the device can (a multichannel track through the Spatializer); focus stays with the shell. */
private val MusicAudioAttributes = AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA)
    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
    .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
    .build()

/**
 * Media3 ExoPlayer backend. ExoPlayer has strict single-thread affinity — it is bound to the main
 * looper here, so the caller must drive this player from the **main thread** (ExoPlayer throws
 * otherwise; this is the strictest backend and the reason the whole `LocalPlayer` contract is
 * main-thread). No calls are marshaled. State is driven by a [Player.Listener], not written
 * speculatively; the position ticker runs on the main dispatcher (the same thread the player is used on).
 */
internal class AndroidLocalPlayer(
    context: Context,
    private val videoContainer: ViewGroup? = null,
) : LocalPlayer,
    AudioSessionSource,
    AudioStreamSource {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _status = MutableStateFlow(PlaybackStatus(state = PlaybackState.Idle))
    override val status: StateFlow<PlaybackStatus> = _status.asStateFlow()

    private val _progress = MutableStateFlow(Progress())
    override val progress: StateFlow<Progress> = _progress.asStateFlow()

    private val _videoQuality = MutableStateFlow(VideoQualityState.DEFAULT)
    override val videoQuality: StateFlow<VideoQualityState> = _videoQuality.asStateFlow()

    private val _captions = MutableStateFlow(CaptionState.DEFAULT)
    override val captions: StateFlow<CaptionState> = _captions.asStateFlow()

    private val _audioTracks = MutableStateFlow(AudioTrackState.DEFAULT)
    override val audioTracks: StateFlow<AudioTrackState> = _audioTracks.asStateFlow()

    private val _audioStream = MutableStateFlow<AudioStreamInfo?>(null)
    override val audioStream: StateFlow<AudioStreamInfo?> = _audioStream.asStateFlow()

    private val fxHandle = AudioFxNative.create()
    private val fxProcessor = AudioFxProcessor(fxHandle)
    private var fxTiming: AudioFxTimingSink? = null

    private val _audioSessionId = MutableStateFlow(0)
    override val audioSessionId: StateFlow<Int> = _audioSessionId.asStateFlow()

    private val appContext = context.applicationContext

    private val player = ExoPlayer.Builder(appContext)
        .setLooper(Looper.getMainLooper())
        .setRenderersFactory(
            object : DefaultRenderersFactory(context.applicationContext) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioOutputPlaybackParams: Boolean,
                ): AudioSink = AudioFxTimingSink(
                    DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                        .setAudioProcessorChain(AudioFxProcessorChain(fxProcessor))
                        .build(),
                ).also { fxTiming = it }
            }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON),
        )
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    MIN_BUFFER_MS,
                    MAX_BUFFER_MS,
                    START_BUFFER_MS,
                    DefaultLoadControl.DEFAULT_BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
                )
                .setTargetBufferBytes(TARGET_BUFFER_BYTES)
                .build(),
        )
        // Follows 308 and http→https redirects itself: HttpURLConnection follows neither.
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(
                    appContext,
                    ResolvingDataSource.Factory(DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)) { spec ->
                        HostCredentials.authorizationFor(spec.uri.toString())
                            ?.let { spec.withAdditionalHeaders(mapOf("Authorization" to it)) } ?: spec
                    },
                ),
            )
                .setLoadErrorHandlingPolicy(PatientLoadErrorPolicy()),
        )
        .setAudioAttributes(MusicAudioAttributes, false)
        .build()

    private var released = false
    private var audioOnly = false
    private var videoHidden = false
    private var preferVideoQuality = VideoQualityState.AUTO

    /** The last-applied config; [setConfig] diffs against it so only changed fields re-touch ExoPlayer. */
    private var appliedConfig = PlaybackConfig()

    /** Legacy LocalPlayerView shape: one root owns the surface and caption overlay visibility. */
    private val rootView: FrameLayout? = videoContainer?.let { FrameLayout(it.context) }
    private val surfaceView: SurfaceView? = rootView?.let { SurfaceView(it.context) }
    private val subtitleView: SubtitleView? = rootView?.let { SubtitleView(it.context) }

    /** Plays the outgoing item's tail, fading out, while the next one fades in; built on the first crossfade. */
    private var fader: ExoPlayer? = null
    private var fadeJob: Job? = null

    /** True once a crossfade has moved the main player onto the next item, until that item's fade-in ends. */
    private var fadeSwitched = false

    /** The main player's share of the volume while the next item fades in. */
    private var fadeIn = 1f

    /** The next item that failed, and its error, published when that item is loaded. */
    private var preloadError: Pair<MediaItem, PlayerError>? = null

    // Audio-track id → its (group, index) for TrackSelectionOverride, refreshed on onTracksChanged.
    private val audioGroups = mutableMapOf<String, Pair<Tracks.Group, Int>>()

    init {
        _audioSessionId.value = player.audioSessionId
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_PLAYBACK_STATE_CHANGED,
                        Player.EVENT_PLAY_WHEN_READY_CHANGED,
                        Player.EVENT_PLAYER_ERROR,
                        Player.EVENT_POSITION_DISCONTINUITY,
                        Player.EVENT_TIMELINE_CHANGED,
                    )
                ) {
                    syncFromPlayer()
                }
                if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)) snapshotProgress()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && player.currentMediaItemIndex == 1) reportEnded()
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                _audioSessionId.value = audioSessionId
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                val size = if (audioOnly || videoSize.width == 0 || videoSize.height == 0) {
                    null
                } else {
                    VideoSize(videoSize.width, videoSize.height)
                }
                _status.update { it.copy(videoSize = size) }
            }

            override fun onTracksChanged(tracks: Tracks) = updateTrackStates(tracks)

            override fun onCues(cueGroup: CueGroup) {
                subtitleView?.setCues(cueGroup.cues)
            }
        })
        rootView?.let { root ->
            root.visibility = View.GONE
            root.setBackgroundColor(android.graphics.Color.BLACK)
            surfaceView?.let { sv ->
                root.addView(
                    sv,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
            subtitleView?.let { captions ->
                captions.visibility = View.GONE
                root.addView(
                    captions,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
            videoContainer?.addView(
                root,
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
        surfaceView?.let { sv ->
            sv.holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) {
                    if (!released) player.setVideoSurface(holder.surface)
                }

                override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                override fun surfaceDestroyed(holder: SurfaceHolder) {
                    if (!released) player.setVideoSurface(null)
                }
            })
        }
        scope.launch { tick() }
    }

    /** Show/hide this engine's `SurfaceView` in the shared container (a no-op without one). When
     *  shown, raise it to the front so this (active) engine's picture covers a co-hosted surface. */
    private fun showSurface(visible: Boolean) {
        rootView?.let { root ->
            root.visibility = if (visible) View.VISIBLE else View.GONE
            if (visible) root.bringToFront()
        }
    }

    override fun init() {}

    override fun reset() {
        if (released) return
        stop()
    }

    override fun load(source: PlayableItem.LocalMedia, startPositionMs: Long, playWhenReady: Boolean, config: PlaybackConfig) {
        if (released) return
        val uri = source.uri.toPlayableUri()
        val failedPreload = preloadError
        preloadError = null
        if (failedPreload != null && failedPreload.first.localConfiguration?.uri == uri) {
            failLoad(failedPreload.second)
            return
        }
        // Apply config before prepare so the first frame is already at the right settings.
        appliedConfig = config
        audioOnly = config.audioOnly
        videoHidden = config.videoHidden
        preferVideoQuality = config.preferVideoQuality.first
        applyVolume()
        player.playbackParameters = PlaybackParameters(
            config.speed.coerceAtLeast(0.01f),
            config.pitchFactor.coerceIn(0.5f, 2f),
        )
        applyColor(config)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, config.audioOnly || config.videoHidden)
            .build()
        applyCaptions(config)
        _status.update {
            it.copy(state = PlaybackState.Prepared(playWhenReady, buffering = true, ended = false))
        }
        _progress.value = Progress(positionMs = startPositionMs)
        val mediaItem = MediaItem.fromUri(uri)
        var preloaded = false
        val count = player.mediaItemCount
        if (player.playbackState != Player.STATE_IDLE && count > 0) {
            for (i in 0 until count) {
                if (sameUri(player.getMediaItemAt(i), mediaItem)) {
                    preloaded = true
                    if (!(fadeSwitched && i == PRELOAD_INDEX)) cancelFade()
                    if (player.currentMediaItemIndex != i) {
                        player.seekTo(i, startPositionMs)
                    } else if (startPositionMs > 0L) {
                        player.seekTo(startPositionMs)
                    }
                    if (i == 1) player.removeMediaItem(0)
                    break
                }
            }
        }
        if (!preloaded) {
            cancelFade()
            try {
                player.setMediaItem(mediaItem, startPositionMs)
            } catch (refused: Exception) {
                failLoad(refusedItemError(refused))
                return
            }
        }
        player.repeatMode = if (config.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.playWhenReady = playWhenReady
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        showSurface(true)
    }

    private fun refusedItemError(refused: Exception) =
        PlayerError("E60015", refused.message, canRetry = false, cause = refused)

    /** The item never loaded, so the player may still hold the previous one, possibly playing. */
    private fun failLoad(error: PlayerError) {
        _status.update { it.copy(state = PlaybackState.Error(error)) }
        player.stop()
        player.clearMediaItems()
        _progress.value = Progress()
        showSurface(false)
    }

    override fun preload(source: PlayableItem.LocalMedia?) {
        if (released) return
        val mediaItem = source?.let { MediaItem.fromUri(it.uri.toPlayableUri()) }
        val count = player.mediaItemCount
        check(count <= 2) { "unexpected media item count $count" }
        try {
            when (count) {
                0 -> {
                    mediaItem ?: return
                    player.playWhenReady = false
                    player.addMediaItem(mediaItem)
                    player.prepare()
                }
                1 -> {
                    mediaItem ?: return
                    player.addMediaItem(mediaItem)
                }
                else -> {
                    if (mediaItem == null) {
                        player.removeMediaItem(1)
                        return
                    }
                    if (!sameUri(player.getMediaItemAt(1), mediaItem)) {
                        player.replaceMediaItem(1, mediaItem)
                    }
                }
            }
        } catch (refused: Exception) {
            if (count == 2) player.removeMediaItem(1)
            if (mediaItem != null) preloadError = mediaItem to refusedItemError(refused)
        }
    }

    override fun play() {
        if (!released) player.play()
    }

    override fun pause() {
        if (released) return
        cancelFade()
        player.pause()
    }

    override fun seekTo(positionMs: Long) {
        if (released) return
        cancelFade()
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _progress.update { it.copy(positionMs = clamped) }
    }

    override fun stop() {
        if (released) return
        cancelFade()
        preloadError = null
        player.stop()
        player.clearMediaItems()
        _progress.value = Progress()
        _status.update { it.copy(state = PlaybackState.Idle) }
        showSurface(false)
    }

    override fun setConfig(config: PlaybackConfig) {
        if (released) return
        val prev = appliedConfig
        appliedConfig = config

        if (config.volume != prev.volume) applyVolume()
        if (config.speed != prev.speed || config.pitchFactor != prev.pitchFactor) {
            player.playbackParameters = PlaybackParameters(
                config.speed.coerceAtLeast(0.01f),
                config.pitchFactor.coerceIn(0.5f, 2f),
            )
        }
        if (config.eqBands != prev.eqBands || config.bassBoostDb != prev.bassBoostDb ||
            config.virtualizer != prev.virtualizer || config.preampDb != prev.preampDb
        ) {
            applyColor(config)
        }
        if (config.preferVideoQuality.first != prev.preferVideoQuality.first || config.audioOnly != prev.audioOnly) {
            applyVideoQuality(config.preferVideoQuality.first)
        } else if (config.videoHidden != prev.videoHidden) {
            videoHidden = config.videoHidden
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly || videoHidden)
                .build()
        }
        if (config.preferCaptionLanguage.first != prev.preferCaptionLanguage.first ||
            config.captionVisible != prev.captionVisible
        ) {
            applyCaptions(config)
        }
        if (config.loop != prev.loop) {
            player.repeatMode = if (config.loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        }
    }

    private fun applyVideoQuality(quality: String) {
        preferVideoQuality = quality
        val ao = appliedConfig.audioOnly || quality == VideoQualityState.AUDIO_ONLY
        audioOnly = ao
        videoHidden = appliedConfig.videoHidden
        val height = VideoQualityState.heightForQuality(quality)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, ao || videoHidden)
            .apply { if (height != null) setMaxVideoSize(Int.MAX_VALUE, height) else clearVideoSizeConstraints() }
            .build()
        _status.update { it.copy(videoSize = if (ao) null else it.videoSize) }
        _videoQuality.update { it.copy(preferredQuality = quality) }
        if (_status.value.state is PlaybackState.Prepared) showSurface(true)
    }

    private fun applyCaptions(config: PlaybackConfig) {
        val lang = config.preferCaptionLanguage.first
        val undetermined = lang == PlaybackConfig.UNDETERMINED_LANGUAGE
        val off = !config.captionVisible || undetermined
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, off)
            .apply { if (!undetermined) setPreferredTextLanguage(lang) }
            .build()
        _captions.update { it.copy(selectedLanguage = if (off) null else lang) }
        subtitleView?.visibility = if (config.captionVisible) View.VISIBLE else View.GONE
    }

    override fun selectAudioTrack(id: String) {
        if (released) return
        val (group, index) = audioGroups[id] ?: return
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index))
            .build()
        _audioTracks.update { it.copy(selectedId = id) }
    }

    /** Rebuild the three capability states from the player's current [Tracks] (on onTracksChanged). */
    private fun updateTrackStates(tracks: Tracks) {
        val sizes = mutableListOf<Int>()
        var selectedSize = 0
        tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO && it.isSupported }.forEach { g ->
            for (i in 0 until g.length) {
                val h = minOf(g.getTrackFormat(i).width, g.getTrackFormat(i).height)
                if (h > 0) {
                    if (h !in sizes) sizes.add(h)
                    if (g.isTrackSelected(i)) selectedSize = h
                }
            }
        }
        _videoQuality.value = if (tracks.isEmpty) {
            VideoQualityState.DEFAULT.copy(preferredQuality = preferVideoQuality)
        } else if (sizes.isEmpty()) {
            VideoQualityState(emptyList(), VideoQualityState.AUDIO_ONLY, preferVideoQuality)
        } else {
            sizes.sortDescending()
            val options = sizes.map { VideoQualityState.optionForHeight(it) } + VideoQualityState.LOCAL_BASE_OPTIONS
            val actual = if (selectedSize > 0) {
                VideoQualityState.optionForHeight(selectedSize).quality
            } else {
                VideoQualityState.AUDIO_ONLY
            }
            VideoQualityState(options, actual, preferVideoQuality)
        }

        val captionTracks = mutableListOf<CaptionTrack>()
        var selectedCaption: String? = null
        tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }.forEach { g ->
            for (i in 0 until g.length) {
                val fmt = g.getTrackFormat(i)
                val lang = fmt.language ?: "und"
                captionTracks.add(CaptionTrack(lang, fmt.label ?: lang))
                if (g.isTrackSelected(i)) selectedCaption = lang
            }
        }
        _captions.value =
            if (captionTracks.isEmpty()) CaptionState.DEFAULT else CaptionState(captionTracks, selectedCaption)

        audioGroups.clear()
        val audio = mutableListOf<AudioTrack>()
        var selectedAudio: String? = null
        var selectedFormat: Format? = null
        tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }.forEach { g ->
            for (i in 0 until g.length) {
                val fmt = g.getTrackFormat(i)
                val id = fmt.id ?: "${fmt.language ?: "und"}#$i"
                audioGroups[id] = g to i
                audio.add(AudioTrack(id, fmt.label ?: fmt.language ?: id))
                if (g.isTrackSelected(i)) {
                    selectedAudio = id
                    selectedFormat = fmt
                }
            }
        }
        _audioTracks.value = if (audio.isEmpty()) AudioTrackState.DEFAULT else AudioTrackState(audio, selectedAudio)
        _audioStream.value = selectedFormat?.let { audioStreamOf(it, appContext, MusicAudioAttributes) }
    }

    override fun pcmLevels(out: FloatArray): Int {
        if (released || fxHandle == 0L || out.isEmpty()) return 0
        return AudioFxNative.levels(fxHandle, out, fxTiming?.pendingFrames() ?: 0)
    }

    override fun release() {
        if (released) return
        released = true
        scope.cancel()
        rootView?.let { root -> videoContainer?.removeView(root) }
        player.release()
        fader?.release()
        fader = null
        AudioFxNative.destroy(fxHandle)
        _audioSessionId.value = 0
        _status.update { it.copy(state = PlaybackState.Uninitialized(isInitializing = false)) }
    }

    private fun syncFromPlayer() {
        // playerError outlives stop() and clearMediaItems(): only prepare() clears it.
        val failure = player.playerError.takeIf { player.mediaItemCount > 0 }?.toPlayerError()
        if (player.currentMediaItemIndex == PRELOAD_INDEX) {
            // Not loaded yet: the current item has ended, and a failure here waits for this item's load.
            if (failure != null) preloadError = player.getMediaItemAt(PRELOAD_INDEX) to failure
            return
        }
        val mapped = when {
            failure != null -> PlaybackState.Error(failure)
            player.playbackState == Player.STATE_BUFFERING ->
                PlaybackState.Prepared(player.playWhenReady, buffering = true, ended = false)
            player.playbackState == Player.STATE_READY ->
                PlaybackState.Prepared(player.playWhenReady, buffering = false, ended = false)
            player.playbackState == Player.STATE_ENDED ->
                PlaybackState.Prepared(playWhenReady = false, buffering = false, ended = true)
            else -> PlaybackState.Idle
        }
        _status.update { it.copy(state = if (it.state is PlaybackState.Error) it.state else mapped) }
        _progress.update { it.copy(durationMs = durationOrUnknown()) }
    }

    private fun snapshotProgress() {
        if (released || player.currentMediaItemIndex != 0) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val buf = player.bufferedPosition.coerceAtLeast(0L)
        _progress.update {
            it.copy(positionMs = pos, bufferedPositionMs = buf, durationMs = durationOrUnknown())
        }
    }

    private fun ticking(): Boolean {
        if (released) return false
        val st = _status.value.state as? PlaybackState.Prepared ?: return false
        return st.playWhenReady && !st.ended
    }

    private suspend fun tick() {
        while (scope.isActive) {
            if (ticking()) {
                snapshotProgress()
                maybeCrossfade()
                delay(TICK_MS)
            } else {
                snapshotProgress()
                _status.first {
                    val st = it.state as? PlaybackState.Prepared
                    st != null && st.playWhenReady && !st.ended
                }
            }
        }
    }

    private fun applyVolume() {
        player.volume = appliedConfig.volume.coerceIn(0f, 1f) * fadeIn
    }

    /**
     * Near the end of an item whose next one is preloaded, a second player takes over the outgoing tail and fades
     * it out, while the main player moves on and reports the item ended, so the facade loads the next one as after
     * a gapless transition; that one fades in.
     */
    private fun maybeCrossfade() {
        val fadeMs = appliedConfig.crossfadeMs
        if (fadeMs <= 0L || fadeJob != null || appliedConfig.loop || _status.value.videoSize != null) return
        if (player.mediaItemCount != 2 || player.currentMediaItemIndex != 0 || !player.isPlaying) return
        val duration = player.duration
        if (duration == C.TIME_UNSET || duration < fadeMs * 3) return
        val position = player.currentPosition
        if (duration - position > fadeMs + FADE_LEAD_MS) return
        // The tail starts ahead of the main player and waits there, so the hand-over has no decoder start-up gap.
        val handOver = position + FADE_LEAD_MS
        val outgoing = player.getMediaItemAt(0)
        val tail = fader ?: ExoPlayer.Builder(appContext)
            .setLooper(Looper.getMainLooper())
            .setAudioAttributes(MusicAudioAttributes, false)
            .build()
            .also { fader = it }
        tail.setMediaItem(outgoing, handOver)
        tail.playbackParameters = player.playbackParameters
        tail.volume = appliedConfig.volume.coerceIn(0f, 1f)
        tail.playWhenReady = false
        tail.prepare()
        fadeJob = scope.launch {
            while (tail.playbackState != Player.STATE_READY) {
                if (tail.playbackState == Player.STATE_IDLE || tail.playbackState == Player.STATE_ENDED) {
                    endFade()
                    return@launch
                }
                delay(FADE_POLL_MS)
            }
            while (player.currentMediaItemIndex == 0 && player.isPlaying && player.currentPosition < handOver) {
                delay(FADE_POLL_MS)
            }
            if (player.currentMediaItemIndex != 0 || !player.isPlaying) {
                endFade()
                return@launch
            }
            tail.play()
            fadeIn = 0f
            applyVolume()
            fadeSwitched = true
            player.seekTo(PRELOAD_INDEX, 0L)
            reportEnded()
            val span = ((duration - handOver) / player.playbackParameters.speed).toLong().coerceIn(1L, fadeMs)
            val start = SystemClock.elapsedRealtime()
            while (true) {
                val t = ((SystemClock.elapsedRealtime() - start).toFloat() / span).coerceIn(0f, 1f)
                val angle = t * (Math.PI.toFloat() / 2f)
                fadeIn = kotlin.math.sin(angle)
                applyVolume()
                tail.volume = appliedConfig.volume.coerceIn(0f, 1f) * kotlin.math.cos(angle)
                if (t >= 1f) break
                delay(FADE_STEP_MS)
            }
            endFade()
        }
    }

    /** What an automatic move to the preloaded item reports: the current item ended, the facade loads the next. */
    private fun reportEnded() {
        player.playWhenReady = false
        _status.update {
            it.copy(state = PlaybackState.Prepared(playWhenReady = false, buffering = false, ended = true))
        }
    }

    private fun cancelFade() {
        fadeJob?.cancel()
        endFade()
    }

    private fun endFade() {
        fadeJob = null
        fadeSwitched = false
        fader?.let {
            it.stop()
            it.clearMediaItems()
        }
        if (fadeIn != 1f) {
            fadeIn = 1f
            applyVolume()
        }
    }

    private fun applyColor(config: PlaybackConfig) {
        if (fxHandle == 0L) return
        AudioFxNative.setEq(fxHandle, FloatArray(10) { i -> config.eqBands.getOrElse(i) { 0f } })
        AudioFxNative.setBass(fxHandle, config.bassBoostDb)
        AudioFxNative.setVirtualizer(fxHandle, config.virtualizer)
        AudioFxNative.setPreamp(fxHandle, config.preampDb)
    }

    private fun durationOrUnknown(): Long =
        player.duration.let { if (it == C.TIME_UNSET) Progress.DURATION_UNKNOWN else it }

    private companion object {
        const val TICK_MS = 200L
        const val FADE_LEAD_MS = 400L
        const val FADE_POLL_MS = 10L
        const val FADE_STEP_MS = 50L
    }
}

/** ExoPlayer needs a scheme; a bare path becomes `file://…`. */
private fun String.toPlayableUri(): Uri =
    if (contains("://")) Uri.parse(this) else Uri.fromFile(java.io.File(this))

/** A stream reads this far ahead, so the car keeps playing through a stretch without signal. */
private const val MIN_BUFFER_MS = 3 * 60_000
private const val MAX_BUFFER_MS = 10 * 60_000

/** Caps the read-ahead in memory: ten minutes of 320 kbps audio fit, a lossless or video stream stops earlier. */
private const val TARGET_BUFFER_BYTES = 48 * 1024 * 1024

/**
 * A lost connection is retried every few seconds for about ten minutes while the buffer plays on, so a stretch
 * without signal ends in a resume rather than an error; other failures keep the default handling.
 */
private class PatientLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getMinimumLoadableRetryCount(dataType: Int): Int = Int.MAX_VALUE

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val count = loadErrorInfo.errorCount
        if (loadErrorInfo.exception.isNetworkLoss()) return if (count <= NETWORK_RETRIES) NETWORK_RETRY_MS else C.TIME_UNSET
        return if (count <= DEFAULT_RETRIES) super.getRetryDelayMsFor(loadErrorInfo) else C.TIME_UNSET
    }

    private fun Throwable.isNetworkLoss(): Boolean = generateSequence(this) { it.cause }.any {
        it is java.net.SocketException || it is java.net.SocketTimeoutException || it is java.net.UnknownHostException
    }

    private companion object {
        const val NETWORK_RETRY_MS = 3_000L
        const val NETWORK_RETRIES = 200
        const val DEFAULT_RETRIES = 3
    }
}

/** Audio buffered before a start begins; ExoPlayer waits for 1 s by default, which a network stream feels on every tap. */
private const val START_BUFFER_MS = 500

/** The playlist slot [AndroidLocalPlayer.preload] fills with the next item. */
private const val PRELOAD_INDEX = 1

private fun sameUri(a: MediaItem, b: MediaItem): Boolean =
    a.localConfiguration?.uri == b.localConfiguration?.uri

private fun PlaybackException.toPlayerError(): PlayerError {
    val detail = "$errorCodeName: $message"
    return when {
        isFileMissing() -> PlayerError(PlayerError.FILE_MISSING, detail, canRetry = false, cause = this)
        isAccessDenied() -> PlayerError(PlayerError.FOLDER_ACCESS_LOST, detail, canRetry = false, cause = this)
        isConnectionLost() -> PlayerError(PlayerError.CONNECTION_LOST, detail, cause = this)
        else -> PlayerError(localErrorCode(), detail, cause = this)
    }
}

private fun PlaybackException.isAccessDenied(): Boolean =
    generateSequence<Throwable>(this) { it.cause }.any { it is SecurityException }

private fun PlaybackException.isConnectionLost(): Boolean =
    errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
        errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
        errorCode in 2000..2999 &&
        generateSequence<Throwable>(this) { it.cause }.any {
            it is java.net.SocketException || it is java.net.SocketTimeoutException || it is java.net.UnknownHostException
        }

private fun PlaybackException.isFileMissing(): Boolean =
    errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
        generateSequence<Throwable>(this) { it.cause }.any { it is FileNotFoundException || it.isProviderFileNotFound() }

/** A provider's not-found failure as it crosses the binder: the cause is lost, only the exception type and message
 *  survive. Matches only the provider texts seen in reports, so an unrelated runtime failure keeps its code. */
private fun Throwable.isProviderFileNotFound(): Boolean {
    val text = message ?: return false
    return when (this) {
        is IllegalArgumentException -> "FileNotFoundException" in text
        is IllegalStateException -> "File has no filepath" in text || "FileNotFoundException: No item at" in text
        else -> false
    }
}

/** ExoPlayer's error code ranges: 3xxx parsing, 4xxx decoding, 5xxx audio output. */
private fun PlaybackException.localErrorCode(): String = when (errorCode) {
    in 4000..4999 -> "E60011"
    in 3000..3999 -> "E60012"
    in 5000..5999 -> "E60013"
    PlaybackException.ERROR_CODE_TIMEOUT -> "E60014"
    else -> "E60010"
}
