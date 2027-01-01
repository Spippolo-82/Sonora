# Sonora UI guidelines

Sonora's screens use **Material 3 Expressive** as it is. Before drawing a control, find the one Material 3 Expressive already has for the job and use it with its defaults; a custom control needs a reason the stock one cannot meet.

## Which component for which job

| Job | Component |
|---|---|
| Panel of actions or options over a screen (share, add to playlist, details) | `SonoraSheet` (`io.sonora.ui.widgets`): `ModalBottomSheet` with its drag handle, `skipPartiallyExpanded = true`, the `SheetHeader` and `SheetActions` |
| A question that needs an answer (delete, discard) | `AppAlertDialog` (`widgets.AlertDialog`): a `SonoraSheet` on touch screens, a dialog with a pointer; its buttons are `DialogSecondaryButton` and `DialogPrimaryButton` (`widgets.SecondaryButton`, `widgets.PrimaryButton`) |
| One choice among 2–4 modes (tabs of a sheet, card colors, month/year) | Connected button group: `ToggleButton` + `ButtonGroupDefaults.connectedLeading/Middle/TrailingButtonShapes()`, `ButtonGroupDefaults.ConnectedSpaceBetween` |
| Filters, several on at once, or many options that wrap | Chips (`AppChip`, `widgets.Chip`) |
| The one main action of a sheet or page | Filled `Button`, full width, at least 56 dp tall, leading icon, at the bottom |
| Secondary actions | `FilledTonalButton`, `OutlinedButton`, `TextButton` in that order of weight |
| Waiting | `LoadingIndicator` / `PageLoadingIndicator` / `widgets.LoadingIndicator`, never `CircularProgressIndicator` |
| Settings rows | `SettingsSection`, `SegmentedList`, `ToggleRow`, `ChoiceRow` |
| Pages of the same kind side by side (cards to pick from) | `HorizontalPager` with the next page peeking |
| Text input | `widgets.TextField` |
| Entries of a menu or a sheet of actions (an item's ⋮, its long press) | `MenuEntry(label, icon, onClick)` in `ItemActions` (`SonoraPages.MoreMenu` in a feature), drawn by `ActionSheet`: every command has its icon, taken from `MenuIcons` so one command looks the same in every menu. Every ⋮ sheet (Now Playing's too) opens with `ActionSheetHeader` (cover, title, `subtitle`, stars left and heart right), then the first four entries as `ActionTiles` when there are more, the rest as `ListTile`s in a `SegmentedList` |

## Shared pieces: one component per kind of content

Sonora is being unified: every screen is built from the same pieces, so a new kind of content (audiobooks, say) reuses them and looks like the rest of the app without new UI. Before writing a screen, reuse or extend one of these; never add a one-off variant of something that exists. A piece a `:feature-*` module needs goes through `:core-design` (`SonoraPages`, `LocalSonoraWidgets`).

| Job | Piece |
|---|---|
| Home and Library one kind of content at a time (music, video, podcasts; audiobooks next), behind Settings › Appearance › Layout «New (beta)» | `ContentTypePages` + `ContentTypeBar` (`io.sonora.ui.content`): a connected button group over the page of the picked `ContentType`; a new kind is an enum entry, its sources in `LibrarySource.forType` and its Home |
| The top of a home (one item at a time, swiped) | `Showcase` / `ShowcaseSlide` (`SonoraPages.Showcase` + `ShowcasePage` in a feature): cover, title, subtitle, a pill of `ShowcaseFact`s, Play, one round secondary action, the heart where the item has one; tinted by the cover's colors (`art`) |
| The head of an album, artist or playlist page, any source | `DetailHero`: drawn like the showcase (cover's colors from `art`, `facts` pill, Play, Shuffle, heart, stars); page-wide actions such as Download go in `chips`, as round buttons at the end of the row; the heart is Sonora's favorite only, while saving to a service's library is a chip with the bookmark; a feature draws it with `SonoraPages.DetailHero` (`DetailHeroPage`) |
| The album, artist or playlist page of a music server or of any source with no pages of its own | `SourceEntityPage` (`sonora/ui/sources/pages`): reads the source through its capabilities; `SourcePageFrame`, `sourceSongs` and `rememberSourceSongMenu` are its parts, for any canonical entity |
| A song, video, episode, album or artist in a list, any source or feature | `MediaRow` (`:core-design`): `MediaRowLead.Art` (52 dp, corner 12; `wide` 16:9, `round` for artists) or `MediaRowLead.Number` for a tracklist; the heart and stars of what the user can mark go over the cover through `Art`'s `marks`, as `RowBadgeMarks` (★ and a number; `CoverBadgeMarks`' five stars on a tile), from `rememberCoverMark` or the Library's `rememberLibraryMarks`, so they follow the user's cover switches; every list, shelf and search draws them (`rememberMarkUri` finds the uri of an entity, a playable item or a search hit, `VideoBadgeMarks` marks a YouTube card), never only some; source icon (`sourceIconTint` when it carries a state, as a download waiting for its next try) and `MediaRowBadge` around the subtitle, `duration`, `progress`, `playing`, `dimmed`; `columns` under a `MediaRowHeader` for a list in a wide window (the Library's); the caller's modifier carries the gestures and `trailing` the menu |
| An item's details in a line (year, tracks, duration, date) | `ShowcaseFact` with its `ShowcaseFactKind`, shown in `ShowcaseFactsPill` |
| An album's details | `albumFacts(year, songCount, durationMs)` |
| A row of cards under a title | `ShelfHeader` + `ShelfItems` (`SonoraPages.ShelfItems`); in `:commonUi` the Home's `HomeShelfHeader` (round "See all"), `ArtShelfCard` (a `MediaCard` over one cover url, at the Home's card size), `NewShelfCard` (dashed tile that makes something new) and `CoverLabel` (a count on a cover) |
| A shelf with nothing to show (failed, refused, nothing yet) | `ShelfNotice` under the shelf's title: an icon, what happened, a category or `E` code or why, and an optional action button (Retry, Reconnect), or two under the lines (Use current subnet, Grant permission); the row stays in the shelf's place instead of the shelf vanishing |
| A short presentation (the quick tour, a new kind of content's first use) | `IntroPager` (`io.sonora.ui.widgets`): `IntroPage`s swiped one at a time, each an icon on a `MaterialShapes` shape in `primaryContainer` with `IntroPill`s around it (an icon and a word, or an icon alone), the title and two lines; Skip as a text button at the top, the page dots, then the full-width 56 dp main `Button` (Next, the finish label on the last page) |
| A page with nothing to show (failed, empty) | `PageNotice` (`io.sonora.ui.widgets`): an icon in a tonal circle, what happened, the category or `E` code, a tonal button (Retry, Reload) and, when there is one, the main action filled beside it (sign in, Edit account, Add a server), then a way elsewhere as a text button under them (All sources); `ErrorState` and `EmptyState` draw it; a feature reaches it through `SonoraPages.PageNotice`, whose two-action overload also opens a feature's first use (Connect's "Link your devices": the main way filled, the other as a text button) |
| A slider | `SonoraSlider` (`io.sonora.ui.widgets`), the stock M3 slider over a value its caller owns |
| Filters over a feed or results | `AppChip`: a source's filter leads with its icon; outlined, tonal with a check when picked, a small spinner while its content loads |
| Sorting a list | `SortBar` / `SortControl`: an `AppChip` naming the order (▾ opens the others), a round tonal `SortRoundButton` for the direction; grid or list is another `SortRoundButton` at the row's end; a kind's list offers only the sorts it can keep (`offered`), a long name gets a shorter one on the chip (`chipLabels`). In a narrow window the merged Library has one row, `LibraryCompactToolbar`: the source and the order as `AppChip`s with ▾ opening their sheets (the order's also holds the filters, favorites and stars, and grid or list), a tonal lens opening the filter field under it, and a filled round + where the list can be added to |
| A library's lists or genres as tiles | `GradientTile` (`io.sonora.ui.widgets`): a gradient from the accent to a hue of `hueTints`, an optional icon, the bold title and a detail line |
| Play or shuffle a list of songs | `PlayShuffleButtons`: filled Play and tonal Shuffle sharing the row |
| Search, any source | One screen, `io.sonora.ui.search`: `SearchState` (held by the shell), `RecentSearches` and `SuggestionPills` above the results, source chips and kind `TabPill`s, `SearchResultList` (a `TopResultCard`, then each kind under a `ShelfHeader` with its count) and, for a source with its own full search, its results and filter sheet in the same screen (`YouTubeSearchResults`, `YouTubeFilterSheet`); a new kind of content adds a `SearchKind` and a `SearchSource`, not a screen |
| Now Playing, any source | `NowPlayingPage` (`io.sonora.ui.nowplaying`): the cover (a video in its place), the title with its heart, the `ShowcaseFactsPill`, the seek bar, the transport with shuffle and repeat, then the device pill and a connected group of the user's buttons from `PlayerActionModel` (a video's quality always among them), the last opening the queue in a sheet of `MediaRow`s; the rest of the buttons go in ⋮ |
| Now Playing in a desktop window | `WideNowPlayingPage`: `NowPlayingPage`'s own pieces, the cover beside the title and controls or a video above them, `SidePanelTabs` with the queue or the lyrics at the side, then the named `DeviceButton`, `VolumeControl` and the button group |
| Anything that wears the playing cover's colors (the wide page, the desktop bar, the tray card) | `CoverTheme` around it and `coverBrush()` as its ground; a video inside goes in `Modifier.videoWindow`, which on desktop clears what was painted over the picture behind the window |
| Arranging what a screen shows | A bottom sheet (`HomeLayoutSheet`): section labels, `ConnectedChoice`s at full width, then a `ReorderableChecklist` in `ChecklistStyle.Switch` (drag handle, source icon, title, source and the row's own options behind a ▾ line), a filled Done button |
| A sheet or a dialog with a title and buttons, any screen | `SonoraSheet`, or `ElevatedBarDialog` where the desktop keeps a centered dialog: `SheetHeader` (an icon in a tonal circle, the title, a subtitle, one action at its end), the body, then `SheetActions` sharing the width, `DialogSecondaryButton` outlined and `DialogPrimaryButton` filled last |
| One choice among many in a sheet (a language, a region) | `SheetChoiceRow`: tiles of a grouped list with a radio |
| Naming or renaming something (a playlist, a file, a device) | `NameSheet`: the current name selected, `NameCheck` from the caller (empty, taken, forbidden characters), `clean` for what the name cannot hold, a suffix for an extension; a feature reaches it through `widgets.NameDialog` |
| Switching and ordering a list (Auto's tabs, the menus, quick mixes) | `ArrangeSheet`: the `ReorderableChecklist` in `ChecklistStyle.Switch`, an icon in a tonal circle, a row's own options behind an `ArrangeOptionLine` opening `ArrangeDetails`, Reset at the head, Done at the foot |
| A song of a playlist that no source has | `MissingSongRow`: a `MediaRow` with `dimmed`, in its place; a tap opens `MissingSongSheet` (find by hand, retry, remove). The user picks a song by hand in `FindByHandSheet`, over every source |
| The title over a shelf | `ShelfHeader` (`:core-design`): title, subtitle, a leading source icon, one round `ShelfAction` (open the whole section, play it) |
| An album, playlist, video or artist on a shelf | `MediaCard` (`:core-design`): `MediaCardSquare` 140 dp, `MediaCardWide` 220 dp at 16:9, `MediaCardRound` 96 dp for artists; corner 16; overlay for a duration or a count; width left unspecified and `trailing` for its ⋮ when it is as wide as the page (`FeedItemCard`) |
| Rows that open pages or hold settings (an account's pages, Settings, Sources) | `SegmentedList` of `ListTile`s (`io.sonora.ui.widgets`): each row its own tile, rounded at the group's ends; the lead is an icon in a tonal circle (`ListTileIcon`) or a picture, the trailing a `ListTileChevron`, a switch (`CompactSwitch`) or a menu. A row that lays itself out (a slider, chips under the text) takes `ListTileTitleStyle` and `ListTileSupportingStyle`, never a hand-sized text. In a sheet, a group's heading is `SheetSectionLabel`; a feature or source module reaches the same pieces through `LocalSonoraWidgets` (`ListTile`, `ListTileChevron`, `SegmentedList`, `SectionLabel`) |
| Finding a setting | The settings search (`io.sonora.ui.settings.search`): the rows of the Settings pages (`SettingsCatalog`, where a new row is added too), the Extensions, the sources and what a source or feature names through `SettingsSearchItem` (`LinkedServiceSlot.searchItems`, `ServerAccountFormSlot.searchItems`); each result a `ListTile` with its path as `overline`; the row a result opens answers to `Modifier.settingsHighlight(title)` (`:core-design`), which `ListTile`, section headings, choice rows and text fields already apply |
| A setting that is on or off, in a feature or source module | `widgets.ToggleTile`: a `ListTile` with its icon, a supporting line and a `CompactSwitch`; disabled it stays readable |
| Ticking which of several things to take, in a feature or source module | `widgets.CheckTile`: a `ListTile` led by a `Checkbox`, ticked by the whole row, with an overline naming what the title is |
| A code or fingerprint to read and compare (a certificate's SHA-256, a pairing key) | `widgets.CodeTile`: a `ListTile` with the code in monospace on its own lines and, when `copyable`, a copy button |
| A question the user has to answer before something goes on (trust a certificate, send over http) | `widgets.Sheet`: `SonoraSheet` with its `SheetHeader`, the body, then the actions as `DialogSecondaryButton`s and one `DialogPrimaryButton` last; the safe choice is the filled one |
| A page's tabs (a source home's For you, Music, Charts…) | `TabPill` (`:core-design`): filled pills, the picked one in the accent |
| A source's home feed | as the YouTube one (`ExploreFeed`): showcase, tabs, then each section as a shelf: songs four to a `MediaRow` column, `MediaCard`s, round channels, mood tiles; a section without a title as `MediaRow`s |
| YouTube and YouTube Music | Two sources over one account (`AppSource.YouTube`, `AppSource.YouTubeMusic`): videos, their Library lists and the full video search belong to the first, every music feed, the saved music and the music search to the second. `DiscoverTab.music` says whose page a tab is on |
| The Home of the Video type | `VideoHome` (`io.sonora.ui.youtube`): `ExploreFeed` with `largeCards` (one column of 16:9 cards on a phone, more in a wide window), the followed channels and their latest videos in `beforeFeed`, YouTube's own order; what the showcase shows is left out of the cards |

Actions in a showcase: albums get Play, Shuffle and the heart; items that are not albums (videos, episodes) get Play and Share instead of Shuffle, and the heart only where the source keeps one.

## Layout

- Spacing is on the 4 dp grid: 24 dp from a sheet's sides, 16 dp between groups, 8 dp inside a group.
- A sheet reads top to bottom: what is shared or edited, then the mode choice, then its options, then the main action.
- A mode group that switches the whole sheet spans the width; a group of options under it hugs its content and is centered.
- Shapes come from the theme (`ExpressiveShapes`, `expressivePressShape`, the component's own shapes); no ad-hoc corner radii on standard controls.
- Colors come from `MaterialTheme.colorScheme`; a hard-coded color is only for content that must look the same in every theme (a picture to share).

## Modules

- `:commonUi` uses its own Expressive pieces (`AppChip`, `SegmentedList`, `ExpressiveShapes`, `PageLoadingIndicator`, `ShelfTitleStyle`).
- `:feature-*` and `:source-*` cannot import `:commonUi`: they use the Material 3 Expressive components directly, which are a library and not the app's, and `LocalSonoraWidgets` for what the app styles itself (text fields, chips, artwork, its logo).
- UI strings go in `values` (English) and `values-it`.
- A feature's on/off switch and its own options live in Settings, Extensions (`ExtensionSlot`), never in another settings page.

## Share sheet (`:feature-share`), the reference layout

Pager of previews with the next peeking (contentPadding 48 dp, pageSpacing 16 dp) → full-width connected group of tabs (Song/Lyrics/Link, the first labelled with the entity's kind) → centered connected group of card colors (Dynamic/Theme/Static) → the tab's options → one full-width 56 dp main `Button`. New sheets follow the same order. Every sheet of the app does: quick controls, devices, equalizer, album/artist, download and Go to open with the `ActionSheetHeader`, list their rows as `ListTile`s and end with the filled main button where they have one.
