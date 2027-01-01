# :core-spi

Sonora v3's contracts, with no UI and no implementation: what a source declares, what a feature offers, and how the app finds both. Nothing in the app asks *which* source a song is from to decide what can be done with it; it asks `SourceRegistry.offer<SomeCapability>(uri)`, and shows or does nothing where the answer is null.

## Sources

A source is a `MusicSourceExtension` registered in `SourceRegistry`: an instance id, a source type and a set of `SourceCapability`. Every entity is named by its `MediaUri` (`:core-model`).

| Capability | What the app does with it |
|---|---|
| `StreamableCapability` | playing, queues, saved queues, mixed playlists |
| `TrackAddressCapability` | telling whose song an address in the queue is; Play again and the queue after the address changes |
| `SearchableCapability` | Search, Android Auto's search and voice, playlist import |
| `EntityPagesCapability` | its album and artist pages; part of `LibraryBrowsableCapability`, offered alone where the pages open but the library is not listed; `artist` names and pictures a favorite one on the Home |
| `ArtistDetailsCapability` | the biography, picture and similar artists on the artist's page, in place of Wikipedia's and of the ones found by name |
| `LibraryBrowsableCapability` | the source's Library tabs, its album and artist pages, Android Auto's pages and voice, Auto DJ's songs by an artist |
| `PlaylistPagesCapability`, `PlaylistEditCapability` | a playlist's page, with rename and delete; parts of the two below, offered alone as above |
| `PlaylistTrackRemovalCapability` | "Remove from playlist" with Undo, on playlists that take songs |
| `PlaylistRulesCapability` | "Edit rules" on the source's smart playlists |
| `PlaylistReadCapability`, `PlaylistWriteCapability` | the source's playlists and their pages, rename and delete where the playlist allows them, "Add to playlist" |
| `HomeFeedCapability` | Home shelves |
| `LibraryTracksCapability` | smart playlists; radio and Auto DJ where the source makes no mix itself (`wholeLibrary`) |
| `SimilarTracksCapability` | radio and Auto DJ |
| `TrackMixCapability` | Quick mixes |
| `FavoriteCapability`, `RatingCapability` | sending the heart and the stars, and reading them back |
| `DownloadableCapability` | Download |
| `TrackDetailsCapability` | Now Playing's title and artist lines open the song's album and artist (with `EntityPagesCapability`) |
| `TagEditableCapability` | "Edit tags" |
| `LyricsProviderCapability`, `ShareableCapability`, `EntityLinkCapability` | lyrics, share links, opening a page |

Hearts and stars exist for every song whatever the source keeps: they are saved on the device first (`SourceMarks`, `:commonUi`), then sent to a source for the ones it declares, waiting while it can't be reached.

## Adding a source

1. A `:source-<name>` module depending on `:core-spi` (and `:core-design` for a sign-in form), never on `:commonUi`, a feature or another source.
2. Map its items to the canonical entities, implement the capabilities it can honour, and declare no other: a missing one hides the action.
3. Register it from the shells (`:androidApp`, `:desktopApp`) before they build `AppGraph`, and again when its account or address changes.
4. A new kind of music server is less work: implement `MusicServer` and `:source-server` gives it every capability above.
5. Nothing to write in the UI: once registered it stands in the source menu under its `displayName`, in the Library and in Search, and `:commonUi`'s common pages (`sonora/ui/sources/pages`) show its albums, artists and playlists. A `SourceIconSlot` (`:core-design`) gives it an icon; without one it has a cloud.

It is finished only when it works in all of: Library and Search, smart and mixed playlists, radio, Auto DJ, Quick mixes, Play again, Home, scrobbling and the listening overview, lyrics, heart and stars, download, Listen together, Android Auto, widgets.

## Features

`FeatureRegistry` holds the interfaces the optional modules install (`LyricsFeature`, `TagEditorFeature`, `PlaylistsFeature`…); `PlaybackEventStream` tells them what plays, `AppNavigator` opens pages.
