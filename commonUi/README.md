# `:commonUi`

Module detail for the one-line summary in the root [`AGENTS.md`](../AGENTS.md) — read this before working inside the module.

The shared Compose Multiplatform app UI (jvm + android; iOS later).

- **Screens** — drawer navigation (Discover/YT Music/Library/Downloads/Settings); Discover feed tabs + search
  (live suggestions, paged results) over `:dynamic-engine`'s `yt` task methods; LibraryScreen over `:media-store`
  flows; the persistent mini-player + full Now Playing (transport, sleep timer, capability selectors, queue).

- **Now Playing layouts** — a tall window stacks video, controls and queue; a wide one puts the queue in a side
  pane, but only from `SideBySideMinWidth`, below which the pane would out-size the video and the layout stacks
  (video height capped so the list stays usable).

- **Now Playing code** — `io/ymusic/ui/NowPlaying.kt` is only the entry point (`NowPlayingScreen`, the public
  `MiniPlayer`, shared helpers). The screen lives in package `io.sonora.ui.nowplaying`, one concern per file:
  `NowPlayingStateHolder` (Compose-free: status and queue as an immutable `NowPlayingUiState`, the position, the
  Now Playing slots, the user's commands), the layouts (`PortraitNowPlaying`, `LandscapeNowPlaying`,
  `VideoOnlyNowPlaying`), the video overlay (`VideoOverlay`, `VideoOverlayButtons`, `VideoCaptions`,
  `PlaybackError`), the controls (`TransportControls`, `SeekBar`, `QualityControls`, `PlayerQuickActions`,
  `PlayerTopBar`, `PlayerMoreMenu`), the queue (`QueuePane`, `QueueRow`), `MiniPlayer` and `NowPlayingFocus`. The
  layouts read the holder; the leaves the desktop player bar shares (seek slider, queue pane) read the player.

- **Library code** — `io/ymusic/ui/LibraryScreen.kt` is only the entry point (`LibraryScreen` and the song-action
  composition locals the rest of the app reads). The screen lives in package `io.sonora.ui.library`:
  `LibraryStateHolder` (Compose-free: the content reloaded from the store, the open tab resumed from settings, the
  pending folder/group/playlist reveals, the download location), `LibraryPane` (tab row or selection bar, swipeable
  tabs, cross-section reveals) and `LibraryTabContent`, then one file per tab or concern: `LibraryFoldersTab` /
  `LibraryFolderRows`, `LibraryPlaylistsTab` (with `LibraryPlaylistLoads`, `LibraryPlaylistDialogs`,
  `LibraryPlaylistsBody`, `LibraryPlaylistEntries`), `LibraryGroups`, `LibrarySongs`, `LibrarySongSelection`,
  `LibraryDialogs`, `LibraryScan`, `LibraryLayout` and `LibraryWidgets`. Selections and sort controls stay in the
  composition, which owns their focus.

- **Merged Library code** — `io/ymusic/ui/MergedLibrary.kt` keeps the Library of every active source as a model
  (`LibrarySource`, `LibraryLoad`) and the screen's state and loading. Its pieces live in `io.sonora.ui.library`:
  `MergedLibraryRemoteSources` (server and YouTube, with their saved lists), `MergedLibraryLocalSources` (device and
  podcasts), `MergedLibraryControls` (kinds, filters, sort, new-playlist actions) and `MergedLibraryResults`.

- **Casting and folder tags** — the cast contracts and the tag model live in `:core-spi` (`io.sonora.core.spi.cast`,
  `io.sonora.core.spi.tags`); `io.ymusic.ui.cast` and `io.ymusic.ui.files` keep their names as typealiases.
  `JvmCastPlatform` runs DLNA and the media server and takes the shell's `ChromecastProtocol` (`:feature-connect`).
  `CastController` hands a device an address as it is only when the address carries no credentials (the offers
  are `CastStreams`'): a stream or
  cover signed by its server (a token in the query, a user part, or a host in `HostCredentials`) is published on
  `MediaServer` and fetched through this device, original first, then the server's MP3. `MediaServer` relays with
  byte ranges when the server gives a length and whole (chunked) when it does not. The shell holds the device awake
  while a session is open (`onCasting`): on Android a wake lock, a Wi-Fi lock and `CastForegroundService`, whose
  notification names the device and has "Stop casting".
  A session that can (`CastSession.preload`, DLNA's `SetNextAVTransportURI`) is given the queue's next song while
  the current one plays, and the controller follows the device when it moves on; not while shuffling. When a
  device that named our address reports another one, the session ends with `CastTakenOver` and `leave()`s the
  device playing (setting `cast.yields`).
  Sonos players are not listed as DLNA renderers: `Sonos.kt` reads the household's groups and a `SonosSession` plays
  through the coordinator, with `CastSession.rooms`/`setRoomJoined`/`setRoomVolume` behind the sheet's Rooms list
  (`CastRooms` polls them).
  `TagReader` delegates to the `FileTagReader` the shell installs (`:feature-tags`); a shell without one reads
  network-folder files as untagged.

- **Server code** — `io/ymusic/ui/server/ServerScreen.kt` is only the entry point (sign-in, then the browser, and
  `errorText`). The browser lives in package `io.sonora.ui.server`: `ServerStateHolder` (Compose-free over
  `MusicServer`: the shown error, the mix being started, the songs kept offline, the new playlist dialogs, play / queue /
  star / mix / radio / download), `ServerNavigation` with `ServerRoute` (the pages opened over a server page; an
  album, artist or playlist is a `ServerRoute.Entity`, shown by the common `SourceEntityPage`), `ServerBrowser` and
  `ServerRouteContent`, then `ServerHome`, `ServerTabs`, `ServerRows` and `ServerLoad`. `ServerErrors` names a failure as the network,
  an invalid certificate or wrong credentials (whose `PageNotice` adds Edit account, through
  `LocalServerAccountEditor`), and otherwise as its code: E90001 for an HTTP error status, E90002 for anything else
  uncoded; `errorText` is its text. The rest of `io.ymusic.ui.server` (offline,
  radio, smart playlists, Auto DJ, smart downloads) is unchanged.

- **Shell sources** — `io/ymusic/ui/App.kt` keeps upstream's shell; the sources Sonora adds to it are assembled in
  package `io.sonora.ui.shell` (`ShellSources`: the menu's `DrawerSource`s and the merged Search and Library
  sources, which land through `ShellSourceRoutes`).

- **Fan-out Search and Home** — the unified Search asks every switched-on source offering search at once through
  `SourceQueries.searchEach` (`io.sonora.ui.search.SearchFanOut`), each answer shown as it comes and a failed source
  named with its error; podcasts still search on their own. The merged Home adds, below the user's layout, the Home
  feed of every switched-on source it does not already show (`io.sonora.ui.home.SourceFeedShelves` over
  `SourceQueries.homeFeedsEach`). Both open what they found through `io.sonora.ui.sources.CanonicalOpener`, which
  maps a canonical entity to the app's own pages; `SourceKeys` maps a registered source to its menu key.

- **Navigation shell** — phones use the drawer and the bottom mini-player. Windows at least 750dp wide and 480dp tall
  use `AppRail` (`Rail.kt`) instead: a left rail carrying the same sections and the mini-player, which hosts the shared
  video surface in its art tile. The expanded rail always sits beside the content (expanding moves it over) and starts
  open on desktop windows from 1200dp; touch windows start collapsed. The user's toggle is saved
  (`AppSettings.railExpanded`) and wins over that default at every start, until the window crosses 1200dp, which
  hands it back to the width for the session; the drawer layout never touches it. A TV expands it while it holds focus. Now Playing and Search are the same screens on every size.
  Width-based layout reads `railStableWidth`, so expanding resizes cards without changing a column count.

- **Screen-owned app bar** — a section screen with a mode of its own swaps the shell's app bar through
  `ReplaceAppBar` (`AppBarSlot` in `AppBars.kt`); the shell draws the replacement in the same elevated bar and
  restores its own when the call leaves composition. First user: the Download manager's multi-select (long press
  or ⋮ → Select; X · "N selected" · Select all · Pause · Resume · Cancel · ⋮ Remove from list / Remove from disk;
  Cancel asks first and stops only the unfinished ones: queued, running or paused).

- **Multi-select** — `MultiSelection.kt` holds the shared selection state (Select all remembers what it replaced,
  Back ends it, focus returns to the item that started it once removed items have left the list, never after
  navigating away), the item gesture, the checkbox in the ⋮ slot, the bar's
  start and the batch Remove from disk dialog. The Download manager's bar replaces the app bar; the Library's Songs
  tab replaces its tab row instead (X · "N selected" · Select all · Add to playlist · Remove from disk · ⋮ Play /
  Queue next / Queue last) and holds the Library on that tab: no swipe, no tab switch until it ends. An opened user
  playlist does the same through the Library's tab-row `AppBarSlot` (X · "N selected" · Select all · Remove from
  playlist · Remove from disk · Add to playlist · ⋮ Play / Queue next / Queue last); Remove from playlist asks first ("Remove N songs from playlist?"), the rest reuse the Songs tab's dialogs.

- **SponsorBlock seam** — `ymusic.ui.sponsorblock`: `SponsorBlockApi` + `MockSponsorBlockApi` +
  SQLite cache/whitelist (`SponsorBlockStore`) + `SponsorBlockService` + `SponsorBlockCoordinator`
  (queue videoId → `Player.setSkipSegments`). The mock returns a 0–10s intro and a 60–75s mid-roll;
  swap `AppGraph`'s `sponsorBlockApi` for the real `/sponsorBlock/getSkipSegments` client when that
  lands. Enable is `AppSettings.sponsorBlockEnabled` (Settings row); per-video whitelist is the Now
  Playing toggle (hidden when there are no segments). Seek bars draw the ranges on `SlimSeekBar`.

- **AppGraph** — shells construct `AppGraph` (engines + `Player` facade + optional mediaStore/scan callback + the
  platform `playerSurface(modifier)` composable, which hosts the one shared video container the shell handed the
  engines) — nothing platform-specific in common. Desktop YouTube sign-in is a shell screen (`cookieSignIn`: QR /
  DevTools paste in `:desktopApp`). Mobile exposes Settings → Link devices (`exportSessionCookies` + `scanQrCode`
  + `confirmDeviceOwner`) so the phone can confirm a matching code, unlock, encrypt the jar, and POST it to that
  inbox. The desktop deletes the inbox as soon as it receives the payload.

- **Outside links** — shells hand every url they are opened with to `IncomingLinks.open` (Android VIEW intents for
  youtube.com / youtu.be / ymusic.io / ymusicapp.com / `ymusic://`; desktop macOS + iOS `ymusic://` only — no
  universal links, and Windows/Linux have no protocol registration or single-instance hand-off yet). `AppRoot`
  drains it and asks the engine (`resolveLink` → engine-js `yt/resolve-link`, which owns every YouTube url shape and
  the handle → channel lookup) what it opens: a video plays with its radio (or the link's playlist) in Now Playing,
  a playlist/channel/music page lands on Discover's stack, a search runs there.

- **PlaybackCoordinator** — play actions + display metadata for queue items. Play-now starts the video's
  radio and a playlist page's Play continues past the loaded page, both as a `NextQueueSource` (the engine's
  `yt/queue` = /next playlist panel; a video with no radio gets its related videos and stops).
  Watch-time ranking (Library Recent play / Top tracks, Discover Top tracks) lives in
  `PlayHistoryStore` (its own SQLite file), not `:media-store`.

- **Play again** (legacy "Rewind playlist") — every queue a `Player.setQueue` makes is a session keyed by
  `QueueState.queueId`. `PlayAgainRecorder` (one per `AppGraph`, started when `playHistory` is set)
  writes it to `PlayAgainStore` (the `play_again` table in the play-history DB, newest 50) when it starts,
  when its items or current item change, on pause, every 30s while playing, and when it is replaced.
  `PlayAgainScreen` shows each session as a card (current item, a strip of the queue around it, Resume). A tap calls `PlaybackCoordinator.playAgain`, which restores the queue
  under the same id. Like legacy, it resumes mid-item only when ≥5 min remain; otherwise the item restarts.
  A playlist queue's `QueueSource.resumeToken` (the `NextQueueSource` step: radio, playlist position or continuation) is saved with the
  session, so a resumed playlist keeps loading from where it had reached.

- **Playlist transfer** (`PlaylistTransfer.kt`) — the Playlists tab's ⋮ menu: Import from device (shell
  `DevicePlaylistSource`; Android reads MediaStore playlists and keeps only members matching a Library item, merged
  by name), Back up (`createDocument` → a `ymusic.playlists` v1 JSON of every user playlist's codes) and Restore
  (`openDocument` → Merge by name or Replace all, via `BetterMediaStore.restorePlaylists`). Smart playlists are
  never included. Each action hides when its `AppGraph` seam is null.

- **Watch history** (`WatchHistory.kt`) — a video carrying `historyRemoveToken` (the `/feed/history` page, YouTube's
  history in the Library) has ⋮ → Remove from watch history. YouTube forgets every view of that video, so
  `AppGraph.removeFromWatchHistory` drops all its history rows from every open feed and from the Library's list; a
  failure keeps them. Either way the snackbar says so.

- **Removing a feed item** (`Pager.removeItems`: from the watch history, from a playlist) — a section left empty goes
  too, and focus on the removed row moves to the next item left, else to Show more, else to the last item
  (`RemovedItemFocus.kt`).

- **Loading more** — every Show more / Load more / more replies and its Retry goes through `LoadMoreFocus`
  (`LoadMoreFocus.kt`): activating it focuses the spinner (`LoadingMoreIndicator`, read as "Loading"), and when the
  page settles focus moves to the first new item, else to the control that is back, else to the last item. A collapsed
  section's Show more (N) focuses the first revealed item; Show less keeps focus on the (keyed) toggle.

- **App log page** (`io.sonora.ui.log`) — Settings, About, "App log" and the report dialog's "Read the log" open
  `AppLogPage` over the shell (`LocalAppLogOpener`): `LogStore.page` newest first, chips for warnings, errors and
  this launch, a search, a line opening to its trail and full message, and Share for the same gzip the report
  attaches. Hidden when `AppGraph.logStore` is null.

- **Quick tour** (`io.sonora.ui.intro`) — `AppIntro` over the shell on the first launch of a new install, when the shell
  sets `AppGraph.firstRunIntro`: `AppSettings.introState` is decided once (pending when the settings started empty,
  done otherwise) and set done by Skip, back or Get started. Settings, About, "Quick tour" opens it again
  (`LocalIntroOpener`). Its pages are `IntroPager`'s.

- **Settings search** (`io.sonora.ui.settings.search`) — on Settings and Sources the app bar's search opens
  `SettingsSearchPage` over the shell: `rememberSettingsHits` gathers `SettingsCatalog` (every row of the Settings
  pages, with when it shows), the Extensions, the sources and the `SettingsSearchItem`s of `LinkedServiceSlot` and
  `ServerAccountFormSlot`; `matching` ignores case, accents and punctuation. A result is a `SettingsTarget`: `App`
  sets `LocalSettingsHighlight` and hands it to `SettingsScreen` or `SourcesScreen`, which open the page or the
  server's form. A row added to a Settings page goes in `SettingsCatalog` too.

- **Downloads on Wi-Fi only** (`io.sonora.ui.downloads.WifiOnlyDownloads`) — with `AppSettings.downloadsWifiOnly`
  on, `DownloadService.held` keeps queued tasks from starting while `NetworkMetering` says the network is metered;
  a download already running goes on. The Downloads page shows how many wait and "Download now", which lifts the
  hold until the queue is empty.

- **Downloads that come back** (`io.sonora.ui.downloads.DownloadRecovery`) — at start it resumes what the last run left
  running or queued (`DownloadService.interruptedAtStart`, which upstream only pauses) and what had failed on the
  network; later, a download a network failure ends is retried after 15 s, 1, 5, 15, 30 and 60 minutes, the count
  starting over once it gets further than before. A download the user paused, or one that failed for another
  reason, is left alone. A server song's file goes on from the bytes already there (`Range` with `If-Range`)
  when the server gave a validator for it. `retries` holds when each waiting download is tried next: its row says
  "Retrying in 5 min" (`RetryLabels`) and the page's notice offers `retryNow` for all of them.

- **Thumbnails** — render through `:image-loader` (`LocalImageLoader` provided from `AppGraph.imageLoader`; null
  keeps placeholder boxes).

- **Localization** — **localized** via compose-resources: every user-facing string lives in
  `commonMain/composeResources/values*/strings.xml` (en base + ~50 locales — add every new key to ALL `values-*` files; plurals + `%1$s` args; brand marks
  untranslated by omission — missing keys fall back to base) — never hardcode UI text.
  - The `AppSettings.uiLanguage` setting drives `applyUiLocale` (expect/actual; JVM/Android set the default locale,
    iOS = next launch).
  - `App` rebuilds under `key(tag)` with `LocalLayoutDirection` derived from the effective locale (RTL mirrors the
    whole UI).
  - `SettingsScreen` hosts the picker.
  - Visual check: `:desktopApp:jvmTest` LocaleSnapshotTest renders en/vi/ar PNGs.
