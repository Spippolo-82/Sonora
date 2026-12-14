# :source-server

The music servers the user signs in to, as a Sonora v3 source module: Navidrome (native API), Subsonic and OpenSubsonic servers, Jellyfin / Emby and Plex.

- Contracts live in `:core-spi` (`io.sonora.core.spi.server`): `MusicServer` (one server's library, whatever its API), its models (`ServerAccount`, `ServerSong`, `ServerAlbum`…), `MusicServers` (the added servers, the active one, sign-in) and `MusicServerCapability`. `:commonUi` and the features use only these.
- Clients: `NavidromeServer`, `SubsonicServer`, `JellyfinServer`, `PlexServer`, each split into its requests and sign-in (`*Api`, `SubsonicProtocol`) and its library calls. `ServerDirectory` makes them by `ServerKind`; a kind the app serves itself (WebDAV folders, in `:commonUi`) is added with `MusicServers.provide`.
- `ServerAccountStore` keeps the accounts in the settings (`server.accounts`, `server.active`, the older single-server keys it migrates). `ServerEndpoints` picks each server's home or main address; the shells feed it `HomeNetwork` (Wi-Fi name) and `projectcommon.net.NetworkMetering`.
- `ServerSourceExtension` is one added server, source type `server`, instance id the account id: `sonora://server/<id>/track/<song id>`, `album/…`, `artist/…`, `playlist/…`.
- Capabilities (from `:core-spi`):
  - Always: `MusicServerCapability` (the client, for screens not yet on the canonical capabilities) and `LyricsProviderCapability`.
  - While the user has `server:<id>` switched on in `AppSettings.activeSources`: `StreamableCapability`, `SearchableCapability`, `LibraryBrowsableCapability`, `HomeFeedCapability` (album shelves with ids `albums.<AlbumSort>`; the UI names them by id), `PlaylistReadCapability`, `PlaylistWriteCapability`.
- `installServerSources(...)` is called by the platform shells before they build `AppGraph`. It installs `MusicServers` in the `FeatureRegistry`, registers the sign-in form as a `ServerAccountFormSlot` (`:core-design`), and keeps one source per added server registered, following sign-ins, address changes and the switched-on sources.
- UI: only the sign-in and edit form, on `SonoraWidgets` and `SonoraPages`; its strings (English, Italian and every locale `server_login_title` had) are this module's. The server's browse and detail screens stay in `:commonUi` (`io.ymusic.ui.server`) on the contracts, since they are built on its player, downloads and artwork.
- Isolation: depends on `:core-design` (and through it `:core-spi`, `:core-model`), `:settings`, `:projectCommon`, `:kmpCommon` and `:kmpHttp`, never on `:commonUi`, a `:feature-*` or another `:source-*` module.
- No error codes of its own: the server download (E93101) and play-queue (E93002) codes keep their sites in `:commonUi`.
