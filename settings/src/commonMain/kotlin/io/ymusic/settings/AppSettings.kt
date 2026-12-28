package io.ymusic.settings

import kotlinx.coroutines.flow.StateFlow

data class StringSetting(val key: String, val default: String)

fun SettingsStore.flow(setting: StringSetting): StateFlow<String> = string(setting.key, setting.default)

suspend fun SettingsStore.put(
    setting: StringSetting,
    value: String,
) = putString(setting.key, value)

/**
 * A multi-value string setting: a set of values kept in one key, newline-joined (values themselves
 * must not contain '\n' — BCP-47 codes, uris, etc. don't). The decoded view preserves insertion
 * order and drops blanks; an empty key reads as the empty set.
 */
data class StringSetSetting(val key: String, val default: Set<String> = emptySet())

private const val SET_DELIMITER = "\n"

fun SettingsStore.flow(setting: StringSetSetting): StateFlow<Set<String>> =
    MappedStateFlow(string(setting.key, "")) { decodeStringSet(it) }

suspend fun SettingsStore.put(
    setting: StringSetSetting,
    values: Set<String>,
) = putString(setting.key, values.joinToString(SET_DELIMITER))

internal fun decodeStringSet(raw: String): Set<String> =
    raw.split(SET_DELIMITER).filter { it.isNotBlank() }.toCollection(LinkedHashSet())

data class BoolSetting(val key: String, val default: Boolean)

fun SettingsStore.flow(setting: BoolSetting): StateFlow<Boolean> = boolean(setting.key, setting.default)

suspend fun SettingsStore.put(
    setting: BoolSetting,
    value: Boolean,
) = putBoolean(setting.key, value)

data class IntSetting(val key: String, val default: Int)

fun SettingsStore.flow(setting: IntSetting): StateFlow<Int> = int(setting.key, setting.default)

suspend fun SettingsStore.put(
    setting: IntSetting,
    value: Int,
) = putInt(setting.key, value)

/** A float setting, kept as its decimal string; an unparsable value reads as [default]. */
data class FloatSetting(val key: String, val default: Float)

fun SettingsStore.flow(setting: FloatSetting): StateFlow<Float> =
    MappedStateFlow(string(setting.key, "")) { it.toFloatOrNull() ?: setting.default }

suspend fun SettingsStore.put(
    setting: FloatSetting,
    value: Float,
) = putString(setting.key, value.toString())

/**
 * The app language, seeded on first ask: a blank read resolves [default], PERSISTS it, and returns
 * it — from then on the key is never blank and is the single source of truth for every reader (the
 * UI and the engine's settings pull alike). Shells call this once before starting the engine.
 */
suspend fun SettingsStore.ensureUiLanguage(default: () -> String): String {
    val held = string(AppSettings.uiLanguage.key, "").value
    if (held.isNotBlank()) return held
    val resolved = default()
    putString(AppSettings.uiLanguage.key, resolved)
    return resolved
}

object AppSettings {
    // The CONTENT locale (YouTube hl/gl) is deliberately absent: it lives in the engine
    // (yt/locale/apply + the engine's own ladder), not in app settings.

    /** The accent color as `RRGGBB`; empty = the default orange. */
    val themeAccent = StringSetting("theme.accent", "")

    /** The accent of a named palette as `RRGGBB`; empty = the palette's first. Kept apart from [themeAccent], which a basic theme keeps. */
    val themePresetAccent = StringSetting("theme.presetAccent", "")

    /** With the Material You theme: its colors come from the cover of the song playing instead of [themeAccent]. */
    val themeFromArtwork = BoolSetting("theme.fromArtwork", true)

    /** With the Material You theme, where the system has wallpaper colors: they replace [themeAccent] as its base. */
    val themeFromWallpaper = BoolSetting("theme.fromWallpaper", true)

    /**
     * Whether the media SESSION metadata carries artwork — what the lock screen / system media
     * controls show (the app's own notification always carries the art). The v4 form of legacy's
     * albumArtOnLockScreen ALBUM_ART/ALBUM_ART2 trick.
     */

    /** The Quick download preset, JSON-encoded by the UI; empty = the UI's default preset. */
    val quickDownloadPreset = StringSetting("download.quickPreset", "")

    /** Video caption text size, a multiplier of the default caption font. */
    val captionScale = FloatSetting("captions.scale", 1f)

    /** Video caption text color as `RRGGBB`. */
    val captionTextColor = StringSetting("captions.textColor", "FFFFFF")

    /** Video caption box color as `RRGGBB`, drawn at [captionBackgroundOpacity]. */
    val captionBackgroundColor = StringSetting("captions.backgroundColor", "000000")
    val captionBackgroundOpacity = FloatSetting("captions.backgroundOpacity", 0.55f)

    /** Player cache size limit in MB; 0 = no cache. The cache also leaves the disk's last 100 MB free. */
    val playerCacheMaxMb = IntSetting("playerCache.maxMb", 2048)

    /** The same for the songs streamed from music servers. */
    val streamCacheMaxMb = IntSetting("streamCache.maxMb", 2048)

    /** What the app log records: "full", "normal" or "problems". */
    val logLevel = StringSetting("log.level", "normal")

    /** UI language override (BCP-47); empty = follow the system locale. */
    val uiLanguage = StringSetting("app.uiLanguage", "")

    /** The phone shell's source (youtube, local, server); empty = the server when signed in, else YouTube. */
    val source = StringSetting("nav.source", "")

    /** The latest searches of the unified Search, newest first, one per line. */
    val recentSearches = StringSetting("search.recent", "")

    /** The sources switched on in the menu, comma-separated (youtube, local, podcasts, server:<id>); blank = all. */
    val activeSources = StringSetting("nav.activeSources", "")

    /**
     * The merged Home's shelves in order, comma-separated: "id" shown, "-id" hidden, either optionally followed by
     * "/items/rows"; empty = the default.
     */
    val homeLayout = StringSetting("home.layout", "")
    val homeQuickMixes = StringSetting("home.quick_mixes", "")

    /** When pages fetch fresh content: open (each time one opens), interval or manual (only after a sync). */
    val syncMode = StringSetting("sync.mode", "open")

    /** How often the sources sync on their own in interval mode: 6h, 12h, 24h or 7d. */
    val syncInterval = StringSetting("sync.interval", "24h")

    /** When the sources last synced, in epoch ms; empty = never. */
    val syncLast = StringSetting("sync.last", "")

    /** The ListenBrainz artist suggestions, reused for two weeks; empty = none saved. */
    val homeLbArtists = StringSetting("home.lb_artists", "")
    val homeSize = StringSetting("home.size", "default")
    val homeSpacing = StringSetting("home.spacing", "default")

    /** What a swipe on a song row does, toward the end and toward the start; "none" leaves the row still. */
    val swipeRight = StringSetting("swipe.right", "none")
    val swipeLeft = StringSetting("swipe.left", "none")

    /** The same for a row of the play queue, which can also take the row out of the queue. */
    val queueSwipeRight = StringSetting("swipe.queue_right", "remove_from_queue")
    val queueSwipeLeft = StringSetting("swipe.queue_left", "none")

    val drawerSourcesOpen = BoolSetting("drawer.sources_open", true)

    /**
     * The song menu's and the YouTube video menu's common actions and the side menu's entries, each as keys in order, a hidden one prefixed
     * with `-`; what is not named keeps its place after them.
     */
    val songMenu = StringSetting("menu.song", "")
    val videoMenu = StringSetting("menu.video", "")
    val drawerLayout = StringSetting("menu.drawer", "")

    /** The phone bottom bar's third button: a side menu page's key; blank or unknown means Play again. */
    val bottomBarPage = StringSetting("menu.bottom_bar", "")

    /** The buttons of Now Playing's bottom row, stored as the menus are. */
    val playerActions = StringSetting("player.actions", "")

    /** The keys of Now Playing's buttons placed in its ⋯ menu instead of the bottom row, comma-separated. */
    val playerActionsInMenu = StringSetting("player.actions.menu", "")

    /** The playlists songs were last added to, newest first: `mixed:<id>` or `source:<playlist uri>`, then a tab and the name. */
    val recentPlaylists = StringSetting("playlists.recent", "")

    /** What sits behind Now Playing's controls and queue: "theme", "color" (the cover's color) or "blur" (the cover). */
    val playerBackground = StringSetting("player.background", "theme")

    /** Downloads wait for an unmetered network before they start. */
    val downloadsWifiOnly = BoolSetting("downloads.wifiOnly", false)

    /**
     * Smart downloads keep the active server's favorite songs and the chosen playlists (`<server id>/<playlist id>`,
     * comma separated) on the device, up to a limit in GB ("0" for none), on Wi-Fi only if asked.
     */
    val smartDownloads = BoolSetting("downloads.smart", false)
    val smartDownloadsFavorites = BoolSetting("downloads.smart.favorites", true)
    val smartDownloadsPlaylists = StringSetting("downloads.smart.playlists", "")
    val smartDownloadsLimitGb = StringSetting("downloads.smart.limit", "5")
    val smartDownloadsWifiOnly = BoolSetting("downloads.smart.wifiOnly", true)

    /** Grid covers mark the user's favorites with a heart, and show their star rating. */
    val coverFavoriteBadge = BoolSetting("covers.favorite_badge", true)
    val coverRatingStars = BoolSetting("covers.rating_stars", true)

    /** Share shows in the menus and Now Playing, where a share feature is installed. */
    val shareEnabled = BoolSetting("share.enabled", true)

    /** The extensions the user can turn off in Settings, Extensions; each is on by default. */
    val scrobbleEnabled = BoolSetting("scrobble.enabled", true)
    val connectEnabled = BoolSetting("connect.feature", true)
    val podcastsEnabled = BoolSetting("podcasts.enabled", true)

    /** How strongly the "blur" background blurs the cover: "light", "medium" or "strong". */
    val playerBlur = StringSetting("player.blur", "medium")

    /** Now Playing shows the synced lyric line being sung under the album. */
    val playerLyricLine = BoolSetting("player.lyricLine", false)

    /** Now Playing animates a row of bars above the seek bar while music plays. */
    val playerBars = BoolSetting("player.bars", false)

    /** Now Playing's seek bar: "wavy", "flat" or "bars". */
    val playerSeekStyle = StringSetting("player.seek_style", "wavy")

    /** The "bars" seek bar shows the song's measured levels for streamed songs too, which downloads each one once more. */
    val waveformStreamed = BoolSetting("player.waveform_streamed", false)

    /** Streamed songs are measured on unmetered networks only. */
    val waveformWifiOnly = BoolSetting("player.waveform_wifi_only", false)

    /** Android: a foreground service keeps Connect reachable in standby while Wi-Fi discovery or the internet link is on. */
    val connectStayReachable = BoolSetting("connect.stayReachable", false)

    /** The listening overview plays its top tracks on opening, unless something already plays. */
    val overviewAutoPlay = BoolSetting("overview.autoPlay", false)

    /** The rail's state as the user last toggled it, `true` = expanded; blank = never toggled, the window width decides. */
    val railExpanded = StringSetting("nav.railExpanded", "")

    /** The Discover tab the app reopens on: a DiscoverTab key, blank = none yet. */
    val lastDiscoverTab = StringSetting("discover.lastTab", "")

    /** Keys no build reads any more; the app deletes them at start. */
    val retiredKeys = listOf("nav.lastSection", "app.lastSection", "app.lastDiscoverTab", "app.lastLibraryTab", "app.lastYtMusicTab")

    /** The codes of the caption tracks last picked anywhere (Now Playing, download pickers), most recent first. */
    val recentTranslateLanguages = StringSetSetting("captions.recentTranslateLanguages")

    /** The YT Music tab the app reopens on: a YtMusicTab key, blank = none yet. */
    val lastYtMusicTab = StringSetting("ytmusic.lastTab", "")

    /** The Library tab the app reopens on: a LibraryTab key, blank = none yet. */
    val lastLibraryTab = StringSetting("library.lastTab", "")

    /** The folder the Folders tab reopens on: its bucket id in decimal, blank = the root. */
    val libraryFoldersOpen = StringSetting("library.folders.open", "")

    /** A Library list's sort choice, `"<option index>,<1 = descending>"`; blank = the list's default. */
    fun librarySort(id: String) = StringSetting("library.sort.$id", "")

    /** The merged Library's tab as it was left, a kind's name; blank = the first. */
    /** "classic", or "beta" for the Home and Library split by kind of content. */
    val uiLayout = StringSetting("ui.layout", "beta")
    val homeContentType = StringSetting("home.content_type", "")
    val libraryContentType = StringSetting("library.content_type", "")
    val libraryMergedKind = StringSetting("library.merged.kind", "")

    /** Whether the merged Library lists as a grid. */
    val libraryMergedGrid = BoolSetting("library.merged.grid", false)

    /**
     * Fetch updates in the background as soon as they are found, so the update prompt opens ready
     * to install. On by default; the install itself always waits for the user's tap. Android and
     * desktop (iOS has no updater).
     */
    val autoDownloadUpdates = BoolSetting("update.autoDownload", true)

    /** The quick tour at first launch: 0 not decided yet, 1 still to show, 2 seen or skipped. */
    val introState = IntSetting("intro.state", 0)

    /** The versionCode of the last launch (0 = none recorded), for the "updated" notice. */
    val lastRunVersionCode = IntSetting("update.lastRunVersionCode", 0)

    /**
     * The sha256 of the release whose automatic download failed. That release is never fetched
     * automatically again — the user downloads it from the update dialog — while a corrected one
     * (a new hash) is.
     */
    val updateAutoDownloadFailed = StringSetting("update.autoDownloadFailed", "")

    /** Anonymous stable device id — a random UUID minted on first launch by [anonymousDeviceId],
     *  never derived from hardware identity. Empty = unseeded. */
    val deviceId = StringSetting("telemetry.deviceId", "")

    /** The ymusic account's bearer token; empty = signed out. */
    val ymusicAccountToken = StringSetting("ymusicAccount.token", "")

    /** The account as the service last described it (JSON), shown until the next refresh answers. */
    val ymusicAccountCache = StringSetting("ymusicAccount.account", "")

    /** A random UUID per install for the account service's sign-up limits; never [deviceId], which stays account-free. */
    val ymusicAccountInstallId = StringSetting("ymusicAccount.installId", "")

    /** The ymix service's last answer to whether ymix is on; false until it first answers. */
    val ymixEnabled = BoolSetting("ymix.enabled", false)

    /** The ymix room last picked (`global` or a country code); empty = global. */
    val ymixRoom = StringSetting("ymix.room", "")

    /** The one-time "a vote uses a ticket" hint was shown on this install. */
    val ymixVoteHintShown = BoolSetting("ymix.voteHintShown", false)

    /** "Claim Premium" for this device's Support Development app: `later` = put off, `claimed` = an account has it; empty = not asked yet. */
    val ymixSupporterClaim = StringSetting("ymix.supporterClaim", "")

    /** Purchase tokens of monthly coffees a plan change replaced, kept while Google Play still lists them. */
    val ymixReplacedCoffees = StringSetSetting("ymix.replacedCoffees")

    /** Plan changes not yet handed to the service, each `<new product id> <purchase token it replaces>`. */
    val ymixCoffeeChanges = StringSetSetting("ymix.coffeeChanges")

    /** The engine.js / player.js revision last loaded on this device (0 = never): reported before the bundle boots. */
    val lastLoadedEngineJsVer = IntSetting("telemetry.lastLoadedEngineJsVer", 0)
    val lastLoadedPlayerJsVer = IntSetting("telemetry.lastLoadedPlayerJsVer", 0)

    /** The versionCode a blocked native library was last reported for: one event per version, not per launch. */
    val nativeBlockReportedVersion = IntSetting("telemetry.nativeBlockReportedVersion", 0)

    /**
     * Theme: "you" (Material You, the default) | "light" | "dark" | "amoled" (dark on pure black), a palette's key,
     * or empty to follow the system appearance.
     */
    val theme = StringSetting("app.theme", "you")

    /** Desktop title bar: the window buttons on the right instead of the left. */
    val windowButtonsRight = BoolSetting("desktop.windowButtonsRight", false)

    /** Desktop: round the window's corners while it is neither maximized nor fullscreen. */
    val windowRoundedCorners = BoolSetting("desktop.windowRoundedCorners", false)

    /** Whether anonymous usage stats (app opens and the like) may be sent to the service, when the build has one. */
    val stats = BoolSetting("telemetry.stats", true)

    /**
     * Enter picture-in-picture when the OS asks (Home / app switch) while Now Playing or
     * fullscreen video is up. Off: going to background drops to AudioOnly until the app returns.
     */
    val enablePip = BoolSetting("playback.enablePip", true)

    /**
     * Android: publish the audio session to equalizer apps (AudioEffect control-session broadcasts)
     * and bypass the in-app equalizer. Ignored on shells that don't offer it.
     */
    val systemAudioEffects = BoolSetting("playback.systemAudioEffects", true)

    /**
     * Android: when other audio pauses playback — [AUDIO_FOCUS_APPS] (default) follows audio focus
     * and pauses whenever another app plays, [AUDIO_FOCUS_CALLS] pauses only for phone calls.
     */
    val audioFocus = StringSetting("playback.audioFocus", AUDIO_FOCUS_APPS)
    const val AUDIO_FOCUS_CALLS = "calls"
    const val AUDIO_FOCUS_APPS = "apps"

    /** The sleep-timer dialog's last chosen duration, its starting value next time. */
    val sleepTimerMinutes = IntSetting("playback.sleepTimerMinutes", 30)

    /**
     * Where finished downloads are written — a media-store bucket uri (the folder is also a Library
     * bucket, since downloads land inside the local library). Empty = not chosen yet: the download
     * flow asks the user to pick a folder before the first download.
     */
    val downloadLocation = StringSetting("download.location", "")

    /**
     * Skip SponsorBlock segments on YouTube items. Default on; a per-video whitelist still
     * excludes individual videos.
     */
    val sponsorBlockEnabled = BoolSetting("playback.sponsorBlock", true)

    /**
     * YouTube's Stable volume: playback applies the loudness gain (streams, and files whose measured gain
     * was stored) and picks YouTube's dynamic-range-compressed track. Downloads and scans store the gain
     * either way. player.js reads this key over the settings protocol.
     */
    val stableVolume = BoolSetting("playback.stableVolume", true)

    /** Seconds the end of a song overlaps the next one, fading; 0 = off (gapless). Local and server songs only. */
    val crossfadeSeconds = IntSetting("playback.crossfadeSeconds", 0)

    /** Songs of one album follow each other with the crossfade too; false plays them gapless. */
    val crossfadeSameAlbum = BoolSetting("playback.crossfadeSameAlbum", true)

    /** Android's engine for device and server songs: "ymusic" (upstream's) or "sonora" (Sonora's own, beta); read at start. */
    val playbackEngine = StringSetting("playback.engine", "sonora")

    /** With the Sonora engine: a crossfade follows the songs' sound, skipping the silence at their ends. */
    val smartFades = BoolSetting("playback.smartFades", true)

    /** With the Sonora engine and no crossfade: the silence between two songs is jumped over. */
    val skipSilence = BoolSetting("playback.skipSilence", false)

    /** With the Sonora engine: the phone's audio chip decodes with the screen off; no equalizer or crossfade meanwhile. */
    val energySaver = BoolSetting("playback.energySaver", false)

    /** The equalizer profiles of the Sonora engine, as JSON: the shared one and one per output seen. */
    val eqProfiles = StringSetting("eq.profiles", "")

    /** Each output (headphones, speaker, car) keeps its own equalizer profile. */
    val eqPerOutput = BoolSetting("eq.perOutput", false)

    /** Pausing and resuming fade the sound instead of cutting it. */
    val fadeOnPause = BoolSetting("playback.fadeOnPause", true)

    /** ReplayGain levelling of local and server songs: "off", "track" or "album". */
    val normalization = StringSetting("playback.normalization", "track")

    /** dB added to every song ReplayGain levels, −12..+12. */
    val normalizationPreamp = FloatSetting("playback.normalizationPreamp", 0f)

    /** Never raise a song past its peak. */
    val preventClipping = BoolSetting("playback.preventClipping", true)

    /** A song that cannot play is skipped instead of stopping the queue. */
    val skipUnplayable = BoolSetting("playback.skipUnplayable", true)

    /** Where an imported playlist's songs are looked for, in order: `key=1` or `key=0` by line; blank = the sources that are on. */
    val importPlaces = StringSetting("playlists.importPlaces", "")

    /** Opening a playlist looks again for its songs no source had. */
    val retryMissingSongs = BoolSetting("playlists.retryMissing", true)

    /** Casting to a device stops once something else changes what it plays. */
    val castYields = BoolSetting("cast.yields", true)

    /** A Sonos room that joins the group being cast to takes the group's volume. */
    val sonosMatchVolume = BoolSetting("cast.sonosMatchVolume", false)

    /** Server streams' bitrate in kbps on Wi-Fi and on mobile data; 0 = the original file. */
    val streamKbps = IntSetting("server.streamKbps", 0)
    val streamKbpsMobile = IntSetting("server.streamKbpsMobile", 0)

    /** Auto DJ: a queue that would end gets songs like its last one. */
    val autoDj = BoolSetting("autodj.enabled", false)

    /** The session's artist line shows the synced lyric line being sung (Android Auto, notification, car displays). */
    val sessionLyricLine = BoolSetting("auto.lyricLine", false)

    /** Auto DJ adds songs when fewer than [autoDjThreshold] are left after the current one, [autoDjCount] at a time. */
    val autoDjThreshold = IntSetting("autodj.threshold", 2)
    val autoDjCount = IntSetting("autodj.count", 10)

    /** Auto DJ also picks the same artist's songs from the other source (phone library or music server). */
    val autoDjAllSources = BoolSetting("autodj.allSources", false)

    /** Report what plays from a music server back to it: now playing, and play counts. */
    val serverScrobble = BoolSetting("server.scrobble", true)

    /**
     * Overlay pictures-per-second on the Now Playing / fullscreen video hole.
     * Off by default. Sampling runs only while that hole is composed, the window is focused,
     * and playWhenReady is true.
     */
    val showFps = BoolSetting("debug.showFps", false)
}
