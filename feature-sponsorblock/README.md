# :feature-sponsorblock

Sonora v3's SponsorBlock adapter: skips the sponsor segments of YouTube videos, downloads of them included.

- **Upstream-safe.** The SponsorBlock code (`SponsorBlockApi`, `SponsorBlockService`, the SQLite store and its
  drivers) stays in upstream's place, `commonUi/src/*/kotlin/io/ymusic/ui/sponsorblock`, so upstream changes
  merge in place. This module compiles those sources (its `build.gradle.kts` points its source sets there) and
  `:commonUi` excludes them. Upstream's `SponsorBlockCoordinator` reads the app graph, so it is left out.
- **Contract.** `SponsorBlockFeature` in `:core-spi`: the playing video's `SponsorSkipState` and `setSkipping`.
- **Playback.** `SkipSegmentsCoordinator` follows `PlaybackControl.nowPlaying` and arms the player's skip ranges
  (`setSkipRanges`) for the playing item, reloading when the setting or the per-video whitelist changes.
- **UI.** A `NowPlayingActionSlot` with a `toggle`: the shell draws it in the video controls and the overflow
  sheet. The on/off switch (`AppSettings.sponsorBlockEnabled`) is its `FeatureExtension` in Settings, Extensions,
  which also hides the toggle while off.
- **Install.** `installSponsorBlock(features, ui, settings, store, api, scope, log)`, from the Android and desktop
  shells, with their SQLite store.
