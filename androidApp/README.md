# `:androidApp`

Module detail for the one-line summary in the root [`AGENTS.md`](../AGENTS.md) — read this before working inside the module.

- **What it is** — the Android product shell: plain AGP 9 application module booting the same shared `App` over ExoPlayer + MSE YouTube. The WebView is the login browser and the cookie store (`WebViewCookieJar` wraps `CookieManager`). Settings → Link devices scans a desktop QR (Play services code scanner, no CAMERA permission), confirms a matching code, unlocks with PIN/biometric, and POSTs the encrypted jar.
  - **`com.android.application` cannot combine with the KMP plugin since AGP 9** — plain layout `src/main/`, built-in Kotlin, `org.jetbrains.compose` plugin applied for dependency substitution.

- **Version code** — the installed versionCode is `ymusic.versionCode`, also `BuildConfig.BASE_VERSION_CODE`, which is
  what everything that compares or reports a version reads (the updater, `versions.app`, Settings › Versions).
  `checkVersionCodeReads` (before every build) fails on any `BuildConfig.VERSION_CODE` in the app's sources.

- **ymix** — upstream's ymix rooms, ymusic account and store are not wired: the shell passes no `ymixClients` and no
  `storeBilling` to `AppGraph`, so `AppGraph.ymix` stays null and their entries stay hidden.

- **Home-screen widgets** — `PlayerWidgets` (Small / Compact / Large / Square, plain `RemoteViews`): live from `player.status × queue` once the graph is up; with an empty queue they show the newest "Play again" session and Play resumes it (`PlaybackService.playOrResume`); the play button sends the explicit Play/Pause its icon shows, never a toggle. Blur, palette and rounded crops are baked into bitmaps (RemoteViews can't), and the last track + its art are snapshotted to `filesDir/widget` so a refresh in a dead process still renders. Buttons are foreground-service starts of `PlaybackService` (a tap may revive the process).

- **Folder pick** — the system tree picker (SAF `content://`). Where there is none (Android TV resolves it to `frameworkpackagestubs`, which only toasts): up to Android 10, `MainActivity.pickFolderByPath` asks for READ+WRITE_EXTERNAL_STORAGE and browses volume paths in `PathFolderPickerDialog`, yielding a `file://` folder; from Android 11, the YMusic Files helper ([android-saf](https://github.com/ymusic-io/android-saf), holds All files access) picks and returns an ordinary SAF tree. YMusic never downloads or installs it: `features.safHelperPackage` / `safHelperUrl` / `safHelperMinVersion` name it (built-in defaults `io.ymusic.android.saf`, the android-saf releases page, 1; the remote config may override them, `""` switches it off), and the user installs it from that link. `StorageCompanion` only checks it is installed and signed with YMusic's key. A download-location pick asks both fallbacks for a writable folder (`io.ymusic.android.saf.extra.WRITABLE` for the helper): "Use this folder" stays off on a folder that fails `canWrite()`. Every pick logs the folder it returned under `folder-pick`.

- **Share targets** — `ShareActivity` behind the `.SharePlay` / `.ShareDownloadMp3` / `.ShareDownloadM4a` / `.ShareDownload` aliases. Play and Download (options dialog) forward the link to `MainActivity`. MP3 / M4A run commonUi's `quickDownloadLink` in the app scope and answer with a Toast, never opening the app; it falls back to `MainActivity` wherever App would show something (folder picker, re-download confirm, MP3 without ffmpeg, a link that isn't a video). Until that answer the activity stays up, invisible (window alpha 0, not touchable, so touches reach the app below): only a visible app may start the download's foreground service and the fallback activity.

- **Databases** — the shell opens the download queue, the play history, SponsorBlock and the two segment indexes itself through `walDriver` (`WalDriver.kt`): WAL with `synchronous=NORMAL`, as upstream's library driver and the log's already are. The schemas, their versions and migrations stay upstream's: Sonora adds no `.sqm` to them, since a version number taken here would collide with the next upstream migration.

- **Updates and their keys** — `:commonUi`'s `GitHubUpdateFeed` reads `update.json` from the latest GitHub release. With
  `sonora.updatePublicKey` set in `gradle.properties` (base64 X.509 SubjectPublicKeyInfo, ECDSA P-256) it offers an APK
  only when its entry carries the update key's signature over `app-android-<abi>:<versionCode>:<sha256>`
  (`verifyBundleSignature`; the desktop app checks the same key over `app-<platform>:…`); while the property is empty nothing is checked. The release workflow signs each entry with
  the `SONORA_UPDATE_KEY` secret (the private key, PEM), checks the signature against the pinned public key, and fails
  a release of an app that pins a key when the secret is missing or is another key. Android's own check of the APK's
  signing certificate stays the last barrier either way; the desktop packages have none, so there the update key is the
  only one beyond GitHub itself.
  - Making the key, once, on the owner's machine: `openssl ecparam -name prime256v1 -genkey -noout | openssl pkcs8
    -topk8 -nocrypt -out sonora-update-key.pem`, then `openssl ec -in sonora-update-key.pem -pubout -outform DER |
    base64 -w0` prints the value of `sonora.updatePublicKey`. The PEM file's text is the `SONORA_UPDATE_KEY` secret.
    Order: the secret first, then the public key in `gradle.properties`, then a release. Apps released before the
    public key was pinned accept signed and unsigned feeds alike.
  - Where the secrets live: a release run of `sonora-android.yml` uses the GitHub environment `sonora-release`
    (Settings, Environments), any other run uses none. Secrets saved in that environment, with its deployment
    branches limited to `main`, cannot be read by a push to another branch; saved as repository secrets they can.
  - A test key: with `SONORA_TEST_KEYSTORE_B64` and `SONORA_TEST_KEYSTORE_PASSWORD` as repository secrets (a keystore
    whose key alias is `sonora`), a build that is not a release is signed with it and built with
    `-Psonora.testBuild=true`: its id is `io.sonora.android.test`, its name "Sonora test", it installs beside the
    released app with data of its own and takes no updates. Without them a test build is signed as before.

- **compileSdk** — 37.1 (Compose Multiplatform 1.13 demands it; okhttp 5.5 needs 37 for app modules).

- **Not wired yet** — media store/SAF scanner.
