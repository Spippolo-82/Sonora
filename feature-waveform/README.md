# :feature-waveform

A song's real loudness profile, measured once and kept, as a Sonora v3 feature module.

- `installWaveforms(...)` is called by a platform shell that ships ffmpeg. It installs `WaveformFeature` (from `:core-spi`); `:commonUi` reads it through `LocalWaveforms` and the Bars seek style draws its levels, falling back to its drawn heights while there are none.
- `WaveformMeter` runs `ffmpeg … -ac 1 -ar 8000 -c:a pcm_s16le -f wav pipe:1` (the packed ffmpeg has no raw PCM muxer) and reduces the stream to 256 levels plus the silence at each end, which a later feature can use for fades.
- `WaveformStore` keeps one small file per song under the shell's `waveforms` directory, named by the hash of the request's key. `:commonUi` passes the song's canonical `MediaUri` as the key, since a server's stream address changes.
- A device file (`file:`, `content:`) is always measured. A stream (`http(s):`) is measured only while `AppSettings.waveformStreamed` is on and, with `waveformWifiOnly`, the network is unmetered: `StreamCopy` downloads it to a passing file, as 64 kbit/s MP3 where the address is a Subsonic stream. YouTube items are never measured.
- One measurement runs at a time, in the collector's coroutine: leaving the song cancels it. A failure is logged and remembered until the app restarts.
- `SongGains` (`SongGainFeature`) finds the ReplayGain of songs on the device: the file's tags (Opus's R128 ones too), else its loudness measured by `Loudness.kt` (BS.1770-4) towards -18 LUFS, with its peak. The answer is kept under `gains/`, by a key that changes with the file. A file over 20 minutes is not measured. `:commonUi`'s `bindSongGains` asks for the playing song and the next few while ReplayGain is on, and hands the player the answers (`Player.setMeasuredGain`). A measured song has no album gain, so per album it is levelled on its own.
- No UI and no strings of its own: the two switches live with the seek style in `:commonUi` (`PlayerLookRows`).
