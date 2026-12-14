# :feature-lyrics

Song lyrics as a Sonora v3 feature module.

- `installLyrics(...)` is called by the platform shells. It installs `LyricsFeature` (from `:core-spi`) and registers two slots:
  - Now Playing's lyrics button, a `NowPlayingActionSlot` with id `lyrics` whose panel is the lyrics view. The app shows that panel in a sheet and in the desktop side panel.
  - The sung line under the artwork, a `NowPlayingLineSlot`.
- It reads the player through `PlaybackControl` (`:core-spi`), which the app installs, and seeks with it.
- Lyrics come from these places, first match wins:
  1. Lyrics the user picked for the song.
  2. An `.lrc` file beside the song.
  3. The song file's tags, through `TagEditorFeature` where it is installed.
  4. The song's source, through `LyricsProviderCapability` in the `SourceRegistry`.
  5. LRCLIB.
- Translation uses Google Translate's keyless endpoint. The user's picks, timing offsets, karaoke and translate toggles are kept in settings (`lyrics.*`).
- Isolation: it depends only on `:core-model`, `:core-spi`, `:core-design`, `:settings` and the base libraries, never on `:commonUi` or a `:source-*` module.
- Strings live in this module's compose-resources, in every locale that had translations.
