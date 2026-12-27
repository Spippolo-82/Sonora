# :feature-playlists

Mixed and smart playlists as a Sonora v3 feature module.

- `installPlaylists(...)` is called by the platform shells before they build `AppGraph`. It installs `PlaylistsFeature` (from `:core-spi`, package `io.sonora.core.spi.playlists`).
- Mixed playlists (`MixedPlaylists`) stay in the `mixed_playlist` table of the play-history database, which the shell hands over as a `PlaylistDatabase` (its `SqlDriver` and its one thread). The table, its schema version and its migration stay with `:commonUi`'s `PlayHistorySchema`. Each song is the JSON object the app's queue codec writes, kept as is.
- Smart playlists (`SmartPlaylists`) stay in the settings under `smart_playlists`, in the same JSON. The rule model (`SmartField`, `SmartOp`, `SmartSort`, `SmartRule`, `SmartPlaylist`, `SmartSong`) is in `:core-spi`; the evaluator (`pick`) is here. The app gathers the candidate songs and their listening stats (`SmartSongStats`).
- `SourcePlaylists` lists, reads and changes the sources' own playlists over `PlaylistReadCapability` and `PlaylistWriteCapability`, routed by the playlist's `MediaUri`.
- The playlist pages, the smart playlist editor, the song rows and the one "Add to playlist" picker (`io.sonora.ui.playlists`: Sonora's playlists and the songs' own source's, recent ones first) stay in `:commonUi`, which reads everything through `AppGraph.playlists` (`NoPlaylists` where no shell installed the feature).
- Isolation: it depends only on `:core-model`, `:core-spi`, `:settings`, `:kmpCommon` and the base libraries, never on `:commonUi` or a `:source-*` module.

## Playlist files

`PlaylistsFeature.files` reads what other services export (`files/`): Spotify's data download (the ZIP, `Playlist*.json`,
`YourLibrary.json`), Apple Music's XML and tab-separated text, the CSV of the export tools and M3U. The picker gives no
file name, so `PlaylistFileReader` tells the format by the content. A song comes out as a `WantedSong`; looking for it in
the user's sources, and the screens, are `:commonUi`'s `io.sonora.ui.playlists.imports`. A song no source has is kept in the
mixed playlist as an entry of type `missing`, which `MixedSongPlaylists` leaves out of what plays.
