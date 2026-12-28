# :player-sonora

Sonora's own playback engine for device and server songs on Android, beside upstream's.

- `SonoraLocalPlayer` started as a copy of `:player`'s `AndroidLocalPlayer` (Media3 ExoPlayer) as upstream had it on 2026-12-13. Sonora's playback fixes and features go here; upstream's engine is left as upstream ships it.
- The user picks the engine in Settings, Playback (`AppSettings.playbackEngine`: `sonora`, the default, or `ymusic`). `:androidApp` reads it once, when it builds the player: `createSonoraLocalPlayer` or upstream's `createLocalPlayer`. YouTube keeps upstream's MSE engine either way. Desktop has no second engine.
- Everything above the engine is shared with upstream's: the `Player` facade (queue, volume, normalization, `PlaybackConfig`) stays in `:player`.
- `SilenceEdges` is the module's `SonoraEngineFeature` (from `:core-spi`). The engine publishes the uri it preloaded (`upcoming`), so `:commonUi`'s `bindSmartFades` measures the playing song and the real next one, shuffled or not, through `:feature-waveform`, and hands back their end silences. With `smartFades`, `maybeCrossfade` ends the fade where the outgoing song's sound ends and starts the next song at its first sound. With `skipSilence` and no crossfade, `maybeSkipTail` moves on at the end of the sound and a song starts at its first sound. A silence over 20 s is left alone.
- `EngineVoice` is one ExoPlayer with its own effects chain, sources and decoders. The main player and the one that plays a crossfade's outgoing tail are both voices, so the tail keeps the equalizer, the normalization of its own song and the host's credentials. A tail that cannot be played ends without a crossfade.
- The sound stays in 32-bit float from the decoder to the output (`media3/FloatPcm.kt`), so a 24-bit song keeps its bits through the effects, the equalizer and the speed. Media3 drops its audio processors when it outputs float: `FloatPcmSink` therefore declares the songs to it as 16-bit PCM of the same frame size, and `FloatPcmProcessor` reads them back. A phone that refuses a float output gets 16-bit PCM again; more than two channels always do. What the decoder gave and what the output was opened with are in the log (`engine-start`). The sample rate is the song's own; Android may still resample it for the output.
- Songs follow each other without a gap: on the automatic move to the preloaded item `reportEnded` tells the facade and lets the sound go on, and stops it only if the facade does not load that item. "Stop after this song" therefore preloads nothing (`PlayerImpl`). `SongJoin` keeps the effects' memory across the join. Songs with another sample rate or channel count still reopen the output.
- `StreamCache` keeps the server songs on disk as they play (`cache/stream-cache`, Media3's `SimpleCache`), behind `:core-spi`'s `StreamCacheFeature`. `:commonUi`'s `bindStreamCache` gives it the user's limit and names each song by its `MediaUri` plus the quality asked for, so the token in the address never reaches the disk; an address that is no server song (podcasts, radio) is not kept. `StreamCacheSource` sits between the player and the network: it refuses a text answer as a song, hides redirects from the cache, and drops a kept song whose file changed size on the server or that fails to decode. `StreamCacheEvictor` drops what was played longest ago and leaves the disk's last 100 MB free. A stream of unknown length (a server transcoding without announcing it) is not kept.
- `applyWakeMode` keeps the processor awake while playing, and the Wi-Fi too while a stream is in the player.
- `StartLog` writes to the log (`engine-start`) how long a stream took to start, the server's first answer, the requests and failures, when a stream ran dry, and how one song followed another: without stopping, with a crossfade, or after a pause. It never names the address, which carries the token.
- `OffloadSupport` writes to the log (`audio-offload`), per output, which formats the phone could decode on its audio chip. The engine does not use offload: it would leave out the effects and the crossfades.
- `media3/` holds copies of upstream's `AudioFxProcessor` and `AudioStreamDetails`, which are internal to `:player`. `PlaybackErrors.kt` holds the engine's top-level helpers.
- `ParametricEqControl` holds the curve `:feature-eq` sends; `media3/ParametricEqProcessor` plays float (or 16-bit) PCM through it (a biquad cascade per channel, after upstream's effects) and passes the sound through while there is none. With a curve the ten bands and the bass boost are flattened; the preamp stays, since it carries the normalization boost. It also holds the crossfeed level: on stereo the processor adds to each channel the other one, low-passed and quieter, and trims the sum so a centred bass keeps its level. Last comes a peak limiter with the levels of upstream's. `audioOutputs` names the output in use for the profiles per output.
- Error codes E61010–E61015 are this engine's twins of upstream's E60010–E60015, so a report tells which engine failed.

## Keeping up with upstream

After an upstream merge, look at what changed in upstream's engine and carry over what applies:

```
git diff <previous merge>..upstream/master -- player/src/androidMain/kotlin/io/ymusic/player/AndroidLocalPlayer.kt player/src/androidMain/kotlin/io/ymusic/player/media3/AudioFxProcessor.kt player/src/androidMain/kotlin/io/ymusic/player/media3/AudioStreamDetails.kt
```

`SonoraLocalPlayer.kt` is kept as one file, over the usual size limit, so this diff stays easy to apply.
