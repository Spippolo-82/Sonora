# :feature-share

Sharing as a Sonora v3 feature module: songs, albums, artists and playlists, from any source.

- `installShare(...)` is called by the platform shells with a `SharePlatform`, which holds the shell's share sheets for text and pictures (null where it has none). It installs `ShareFeature` (from `:core-spi`) and registers two slots:
  - Share in the song menus that features extend, a `TrackActionSlot`.
  - The share sheet over the app, an `OverlaySlot`, open while `ShareFeature.share(entity)` has asked for it.
- The sheet has up to three tabs:
  - **Card**: a picture of the entity (cover, name, what it is), on the blurred cover, the theme's color or dark.
  - **Lyrics**: a card of up to six lines the user taps, for the song that plays, read from `LyricsFeature.nowPlayingLyrics()`.
  - **Link**: from the entity's source, through `ShareableCapability`. A server that makes public share links (Navidrome, Subsonic) offers an expiry, a description and, on Navidrome, downloads; other sources give the page that opens the entity.
- The cards need the shell's picture share sheet; without one (desktop) only the link tab shows.
- Isolation: it depends only on `:core-model`, `:core-spi`, `:core-design` and the base libraries, never on `:commonUi` or a `:source-*` module.
- Strings live in this module's compose-resources, English and Italian.
