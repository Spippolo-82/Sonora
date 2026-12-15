# :feature-share

Sharing as a Sonora v3 feature module: songs, albums, artists and playlists, from any source.

- `installShare(...)` is called by the platform shells with a `SharePlatform`, which holds the shell's share sheets for text and pictures (null where it has none). It installs `ShareFeature` (from `:core-spi`) and registers two slots:
  - Share in the song menus that features extend, a `TrackActionSlot`.
  - The share sheet over the app, an `OverlaySlot`, open while `ShareFeature.share(entity)` has asked for it.
- The sheet is a Material 3 Expressive `ModalBottomSheet` laid out as `DESIGN.sonora.md` says: a pager of previews with the next one peeking, a connected group for the tabs, a connected group for the card colors (Dynamic from the cover, Theme, Static), then one full-width share button. Up to three tabs:
  - **Card** (labelled with the entity's kind): cover, name and artist, with the app's mark in the footer.
  - **Lyrics**: a card of up to six lines the user taps, for any song: the playing one's from `LyricsFeature.nowPlayingLyrics()`, others from `LyricsFeature.lyricsOf(track)`.
  - **Link**: from the entity's source, through `ShareableCapability`. A server that makes public share links (Navidrome, Subsonic) offers an expiry, a description and, on Navidrome, downloads; other sources give the page that opens the entity.
- The cards need the shell's picture share sheet; without one (desktop) only the link tab shows.
- Isolation: it depends only on `:core-model`, `:core-spi`, `:core-design` and the base libraries, never on `:commonUi` or a `:source-*` module.
- Strings live in this module's compose-resources, English and Italian.
