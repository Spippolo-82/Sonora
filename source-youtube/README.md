# :source-youtube

YouTube and YouTube Music as a Sonora v3 source module. It is a thin adapter over `:dynamic-engine`'s `DynamicEngineManager`; the engine, `engine-js`, `:yt-media`, `:mse` and `:quickjs` stay as upstream keeps them, untouched.

- `YouTubeMusicSourceExtension` is instance `default` of source type `youtube` (`YouTubeSource` in `:core-spi`): `sonora://youtube/default/track/<videoId>`, `album/<browseId>`, `artist/<channel or browseId>`, `playlist/<playlistId>`.
- `YouTubeMappers` turns the engine's `YtFeedItem`s into canonical entities: videos are tracks, album playlists albums, channels artists, other playlists playlists; mood and genre pills map to nothing.
- `YouTubeLinks` opens detail pages: it replays the engine's own link for an entity the source has listed and composes one in the engine's app-link scheme (`/ytmusic/browse?id=`, `/playlist?list=`) otherwise.
- Capabilities (from `:core-spi`). Always, even with both switches off: `StreamableCapability`, `DownloadableCapability` (`picksFormat`: the engine downloads, after asking for the format), `LibraryTracksCapability` (the account's liked songs, not a whole library), `FavoriteCapability` (the heart is YouTube's like; it keeps no stars) and `ShareableCapability`. The rest while the user has YouTube Music on (`youtube_music`); with only the videos on (`youtube`) it links and keeps playlists. The two switches are read by `YouTubeSource.activeKeys`, where a list saved before the split, `youtube` alone, means both:
  - `StreamableCapability`: `StreamSource.Engine("youtube", videoId)`, which the MSE player plays.
  - `SearchableCapability`: the music search's first page.
  - `HomeFeedCapability`: the Music Home shelves, titled by YouTube.
  - `LibraryBrowsableCapability`: the signed-in library: Liked music as tracks, the landing's albums and artists, album and artist pages. Empty while signed out.
  - `PlaylistReadCapability` and `PlaylistWriteCapability`: YouTube lets the app create a private playlist and add videos, never rename or delete one.
- `installYouTubeSource(...)` is called by the platform shells before they build `AppGraph`. It registers the source at once, then again whenever `AppSettings.activeSources` switches `youtube` or `youtube_music` on or off.
- `:commonUi` does not import this module. Its YouTube screens still render the engine's feeds through `AppGraph.engines`, with no visible change; the canonical capabilities are for the screens that move onto `SourceRegistry`.
- Isolation: it depends only on `:core-spi`, `:dynamic-engine`, `:settings`, `:projectCommon` and `:kmpCommon`, never on `:commonUi`, a `:feature-*` or another `:source-*` module. No strings, one error code of its own, E20167 (a like YouTube refused with no code); engine failures keep their `EngineError` codes.
