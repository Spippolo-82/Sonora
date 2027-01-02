# :feature-podcast

Podcasts as a Sonora v3 feature module.

- `installPodcasts(...)` is called by the platform shells. It installs `PodcastFeature` (from `:core-spi`) and registers three slots:
  - The podcasts page, a `LibraryTabSlot` with id `podcasts`. The shell shows its Home, Library or Search page (`LibraryPage`) under its own tabs, and its `Actions` (OPML import and export, +) beside the unified Library's sort.
  - The Home's latest-episodes shelf, a `HomeSectionSlot` with id `podcasts.latest`.
  - The menus of an episode and of a podcast, a `PodcastMenuSlot`, which every list of the shell shows.
- Subscriptions and episode progress are kept in settings (`podcast.subscriptions`, `podcast.progress`). Feeds are RSS read with the XML parser of `:projectCommon`; the directory search is Apple's.
- Episodes play through `PlaybackControl.playStreams`; their position is saved and resumed from `PlaybackControl.nowPlaying` and `head`.
- `PodcastFeature.open` asks the shell to show a podcast's page; the shell watches `opened` and brings the podcasts page up.
- Extensions: its `FeatureExtension` (`AppSettings.podcastsEnabled`, on by default) hides the Library tab and the Home shelf while off; subscriptions stay.
- Isolation: it depends only on `:core-model`, `:core-spi`, `:core-design`, `:settings` and the base libraries, never on `:commonUi` or a `:source-*` module.
- Strings live in this module's compose-resources (English and Italian). Error codes E95001–E95009 keep their sites here.
