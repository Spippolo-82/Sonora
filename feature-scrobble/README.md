# :feature-scrobble

Scrobbling to Last.fm, Libre.fm and ListenBrainz as a Sonora v3 feature module.

- `installScrobbling(...)` is called by the platform shells. It installs `ScrobbleFeature` (from `:core-spi`) in the `FeatureRegistry` and registers the account rows as a `LinkedServiceSlot`, which the Sources screen renders.
- `Scrobbling` listens to `PlaybackEventStream`: `TrackStarted` sends "now playing", and `TrackProgress` adds up listened time. A track counts as a listen once it is at least 30 s long and half of it (at most 4 min) has been heard. Listens are queued in settings and retried every 15 minutes.
- It does not scrobble podcast episodes (`TrackKind.Episode`), live streams, or YouTube videos streamed while the YouTube toggle is off. Downloaded copies (`localCopy`) always use their file tags.
- Extensions: its `FeatureExtension` (`AppSettings.scrobbleEnabled`, on by default) hides the account rows and stops recording new listens while off; listens already queued are still sent.
- Isolation: it depends only on `:core-model`, `:core-spi`, `:core-design`, `:settings` and the base libraries, never on `:commonUi` or a `:source-*` module.
- Strings live in this module's compose-resources (`values`, `values-it`).
- Error code E97001 keeps its site here (`ScrobbleRows`).
