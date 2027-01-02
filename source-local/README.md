# :source-local

The device's own music library as a Sonora v3 source module. It wraps `:media-store` and `:media-scanner`, which stay where upstream keeps them.

- `LocalLibrary` holds the store plus what the shell gives it: a scanner factory (null when ffmpeg is missing) and a file deleter. It owns the scan and rescan of library folders.
- `CachedMediaStore` wraps the shell's `BetterMediaStore` before anything else gets it: `allItems()`, which most readers of the library call, returns the last list until an item changes. Every write goes through the wrapper, which reads from the store while one runs and drops the list when it ends; a write made on the store itself is noticed when its change event arrives. `leaveOut()` keeps the podcast episodes downloaded out of that list, though not out of their folder (`itemsInBucket`). It implements the interface method by method, so a method upstream adds stops the build until it is decided whether it changes items.
- `LocalMusicSourceExtension` is instance `default` of source type `local`: `sonora://local/default/track/<item id>`, `album/<album title>`, `artist/<artist name>`, `playlist/<playlist id>`.
- Capabilities (from `:core-spi`):
  - Always: `BackingStoreCapability` (the `BetterMediaStore`, for screens not yet on the canonical capabilities), `LibraryScanCapability` when the shell can scan, `FileDeletionCapability` when it can delete files, `StreamableCapability`, `LibraryTracksCapability` and `TagEditableCapability`.
  - While the user has the source switched on: `SearchableCapability`, `LibraryBrowsableCapability`, `PlaylistReadCapability`, `PlaylistWriteCapability`. No `HomeFeedCapability`: the local Home has no shelves named by the source itself.
- `installLocalSource(...)` is called by the platform shells before they build `AppGraph`. It registers the source at once, then re-registers it whenever `AppSettings.activeSources` switches `local` on or off. The store, scans and deletion stay registered either way, because downloads and the play history also live in the store.
- `:commonUi` reaches it only through `SourceRegistry`: `AppGraph.mediaStore`, `rescanLibrary` and `deleteFromDisk` resolve from these capabilities.
- Isolation: it depends only on `:core-spi`, `:media-store`, `:media-scanner` and `:settings`, never on `:commonUi`, a `:feature-*` or another `:source-*` module.
- No strings. The shells' delete error codes (E50007, E50009) keep their sites in the shells.
