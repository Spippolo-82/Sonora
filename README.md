<p align="center">
  <img src=".github/sonora-icon.png" alt="Sonora logo" width="128" height="128">
</p>

<h1 align="center">Sonora</h1>

<p align="center">
  Un unico player per la tua musica: il tuo server personale, i file sul telefono, i podcast e YouTube Music,
  su Android, Android Auto, auto con Android integrato e desktop.
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-2c7a2c"></a>
  <img alt="Platform: Android, Android Auto, Android Automotive, Linux, Windows" src="https://img.shields.io/badge/platform-Android%20%C2%B7%20Auto%20%C2%B7%20Automotive%20%C2%B7%20Linux%20%C2%B7%20Windows-3fc37c">
  <img alt="Built with Kotlin Multiplatform" src="https://img.shields.io/badge/built%20with-Kotlin%20Multiplatform-b35900">
</p>

> [!NOTE]
> Sonora è un progetto personale, in pieno sviluppo: cambia spesso e non è ancora pensato per essere usato da altri.

## Cosa fa oggi

Sonora mette insieme in una sola app le sorgenti da cui ascolti musica, con un'interfaccia Material 3 Expressive
uguale su telefono, auto e computer.

- **Sorgenti**: server musicali personali (Navidrome, Subsonic/OpenSubsonic, Jellyfin/Emby, Plex, anche più
  account insieme), la musica sul dispositivo, i podcast e YouTube / YouTube Music. Dal menu le accendi e le spegni;
  la Home e la Libreria le mostrano tutte insieme, oppure una alla volta.
- **Home**: una vetrina che pesca da tutte le sorgenti, i mix rapidi in un tocco e i ripiani di ogni sorgente, che
  scegli, ordini e dimensioni tu. All'apertura mostra subito quello che avevi visto l'ultima volta e poi lo aggiorna;
  se non riesce, te lo dice e tiene i contenuti salvati.
- **Libreria e ricerca**: una Libreria unica con playlist, album, artisti, brani e podcast di tutte le sorgenti, con
  filtri e ordinamento; una ricerca unica su tutte le sorgenti; playlist del server e locali, playlist intelligenti a
  regole (anche quelle di Navidrome) e mix automatici.
- **Riproduzione**: gapless, crossfade, ReplayGain, equalizzatore, velocità, timer di spegnimento, Auto DJ che
  continua la coda con brani simili, coda unica tra le sorgenti con annulla, qualità di streaming separata per Wi-Fi e
  rete mobile. In fondo alla pagina di riproduzione una fila di pulsanti che scegli e ordini tu: se uno non vale per
  quello che suona (la qualità video con la musica), lascia il posto al successivo.
- **Download**: per l'ascolto offline, anche in automatico: preferiti e playlist scelte vanno offline da sole, entro
  un limite di spazio e, se vuoi, solo in Wi-Fi. Un download fermato dalla rete riprova da solo e dice quando; uno
  interrotto riparte alla riapertura dell'app, dai byte che aveva già.
- **Testi**: sincronizzati dal server, da LRCLIB o dal file sul telefono (anche un `.lrc` accanto al brano), parola
  per parola, in modalità karaoke e con traduzione; la riga corrente può comparire anche sotto il titolo.
- **Dispositivi**: Connect tra i tuoi dispositivi Sonora sulla stessa rete o tramite internet (cifrato end-to-end,
  con un codice di collegamento), per passare l'ascolto o fare da telecomando; "Ascolta insieme" sincronizzato tra più
  stanze; Chromecast e DLNA/UPnP, con i brani del server che passano dal telefono e la trasmissione che continua a
  schermo spento. Riascolta e la panoramica d'ascolto sono condivisi tra i dispositivi collegati.
- **Auto, tablet e widget**: Android Auto con schede a scelta, Home personalizzabile, podcast, mix del server e ricerca
  vocale su tutte le sorgenti; Android Automotive per le auto con Android integrato; su tablet e pieghevoli il pannello
  laterale resta accanto ai contenuti; un widget grande con la coda, l'avanzamento e il cuore.
- **Sicurezza**: password e chiavi cifrate sul telefono con una chiave che non lo lascia; certificati dei server
  autofirmati accettati solo dopo aver confrontato l'impronta, e un avviso se cambiano; nessuna password su http
  fuori casa; collegamento tra dispositivi a prova di intrusi e annunci firmati sulla rete.
- **Personalizzazione**: in una sola pagina Home, pagina di riproduzione (sfondo, barra di avanzamento, pulsanti),
  menu del brano e del video, menu laterale, swipe sui brani e Android Auto.
- **Il resto**: panoramica d'ascolto per mese e anno e "Il tuo anno in musica", scrobbling su Last.fm, Libre.fm e
  ListenBrainz, editor dei tag con MusicBrainz, temi con colori dalla copertina o dallo sfondo, aggiornamenti dall'app
  su Android, le funzioni aggiuntive da spegnere in Estensioni, il log dell'app consultabile nell'app e "Segnala un
  problema" che apre una segnalazione su GitHub e, se vuoi, allega il log.

Come si usa è nella [guida](guida/README.md); cosa viene dopo è nella [roadmap](ROADMAP.md); le novità di ogni
versione sono nel [changelog](CHANGELOG.sonora.md).

## Grazie a

Sonora non nasce da zero: deve molto a due progetti open source.

<table>
  <tr>
    <td width="50%" valign="top">
      <h3><a href="https://ymusic.io">YMusic</a></h3>
      <p>Il codice di partenza. Sonora è un fork di <a href="https://github.com/ymusic-io/YMusicV4">YMusic V4</a>
      (GPL-3.0) di <a href="https://github.com/Khang-NT">Khang NT</a> e ne tiene il motore: Kotlin Multiplatform, il
      player, YouTube e YouTube Music, i download, la libreria locale. Il remote <code>upstream</code> tiene il fork
      allineato con le correzioni di YMusic. Grazie anche a <a href="https://github.com/Oleghishak">Oleghishak</a> per la
      traduzione ucraina di YMusic, che Sonora eredita.</p>
    </td>
    <td width="50%" valign="top">
      <h3><a href="https://rufin.app">Rufin</a></h3>
      <p>L'ispirazione per le funzioni e l'esperienza d'uso. Il player per i server musicali personali ha guidato le
      sorgenti multiple, Connect, Android Auto, i testi, la libreria del server, il player e la panoramica d'ascolto.
      Le funzioni sono riscritte in Kotlin sull'architettura di YMusic; dove un pezzo di codice di Rufin (GPL-3.0)
      viene riusato, lo dice il commit che lo porta.</p>
    </td>
  </tr>
</table>

## Download

Le versioni sono nella pagina [Releases](https://github.com/Spippolo-82/Sonora/releases/latest); su Android,
dopo la prima installazione, gli aggiornamenti arrivano dall'app. Ogni push su `main` o su un branch `feature/**`
esegue il workflow [`sonora-android`](.github/workflows/sonora-android.yml), con gli APK di prova nell'artifact
`sonora-apks` del run.

- **Android**: l'APK `arm64-v8a` va bene per quasi tutti i telefoni. Serve Android 7.0 o successivo.
- **Linux** (x86_64): l'AppImage, da rendere eseguibile (`chmod +x`) e avviare, oppure il pacchetto `.deb`.
- **Windows** (x64): l'installer `Sonora-…-windows-x64.exe`, oppure lo zip portabile.

Su desktop gira l'app desktop JVM (`:desktopApp`), con la stessa interfaccia e le stesse funzioni di Android.

## Building

Every platform needs **JDK 17+** (CI uses 21), **Node.js** (CI uses 22) and **CMake 3.20+**, plus FFmpeg from
[ffmpeg-build](https://github.com/ymusic-io/ffmpeg-build) checked out next to this repository. The desktop app
also needs **Rust** and a few system libraries: [`desktopRust/README.md`](desktopRust/README.md).

```sh
./gradlew :androidApp:installDebug   # Android, on a connected device

# Desktop: build the engine bundles once, then run the Rust app
./gradlew :engine-js:closureJs :engine-js:closurePlayerJs
cd desktopRust && cargo run -p ymusic
```

`./gradlew :desktopApp:run` starts the JVM desktop app. Sonora ships it for Linux and Windows (upstream ships the
Rust app instead): `./gradlew :desktopApp:releaseInstaller` packages the `.deb` or the Windows installer, and
`desktopApp/installer/linux/build-appimage.sh` wraps the Linux app image in an AppImage.

<details>
<summary><b>FFmpeg</b></summary>

FFmpeg comes from [ffmpeg-build](https://github.com/ymusic-io/ffmpeg-build), checked out next to this
repository (`../ffmpeg-build`) and built locally — nothing is downloaded. Check out the commit CI builds
against (`FFMPEG_BUILD_REF` in [`release.yml`](.github/workflows/release.yml)), then build the targets
you need (its README has the details). A missing build fails with the command that produces it.

```sh
# Windows: first `git config --global core.autocrlf false`, or the build scripts break on CRLF
git clone --recursive --shallow-submodules https://github.com/ymusic-io/ffmpeg-build ../ffmpeg-build
git -C ../ffmpeg-build checkout "$(sed -n 's/^ *FFMPEG_BUILD_REF: //p' .github/workflows/release.yml)"

cd ../ffmpeg-build
scripts/build-desktop.sh            # desktop: macOS, Linux, or Windows from an MSYS2 shell
scripts/build-android.sh arm64-v8a  # Android, once per ABI: armeabi-v7a, arm64-v8a, x86, x86_64
scripts/build-ios.sh                # iOS
```

</details>

<details>
<summary><b>macOS, Linux, Windows and Android prerequisites</b></summary>

The desktop app is built on, and for, the machine's own OS and CPU. Packaging it (`.dmg`, `.deb` and
`.AppImage`, Windows installer) uses the scripts in `desktopRust/tools/` — see
[`desktopRust/README.md`](desktopRust/README.md).

- **macOS** — Xcode with its Metal toolchain (the desktop app, its natives and the iOS app). ffmpeg-build:
  `brew install nasm automake autoconf libtool pkg-config meson ninja`.
- **Linux** (Debian/Ubuntu) — the app: `sudo apt install build-essential cmake libpulse-dev`, plus the desktop
  app's libraries in [`desktopRust/README.md`](desktopRust/README.md). ffmpeg-build:
  `sudo apt install nasm automake autoconf libtool pkg-config meson ninja-build patchelf`.
- **Windows** — [MSYS2](https://www.msys2.org). The app's native libraries are GCC/Clang-only C, so they
  build with MinGW-w64, not MSVC. The Gradle build finds it in `C:/msys64/mingw64` (`C:/msys64/clangarm64`
  on ARM), or wherever `mingw.dir` in `local.properties` or `MINGW_HOME` points; the desktop app's Rust
  toolchain is in [`desktopRust/README.md`](desktopRust/README.md).
  - x64, in the MSYS2 MINGW64 shell: `pacman -S git make diffutils autoconf automake libtool patch mingw-w64-x86_64-toolchain mingw-w64-x86_64-make mingw-w64-x86_64-nasm mingw-w64-x86_64-pkgconf mingw-w64-x86_64-meson mingw-w64-x86_64-ninja mingw-w64-x86_64-zlib`
  - ARM64, in the CLANGARM64 shell: the same with `mingw-w64-clang-aarch64-` packages (no nasm), and
    `HOST_CC=clang` when running `scripts/build-desktop.sh`.
- **Android** — the Android SDK with NDK r28 (`28.2.13676358`). ffmpeg-build needs `ANDROID_NDK_ROOT`
  pointing at it, `nasm`, the autotools and `patchelf`.

</details>

<details>
<summary><b>iOS</b></summary>

The iOS app builds from `iosApp/iosApp.xcodeproj` in Xcode; its Kotlin framework comes from
`:iosAppKotlin` automatically.

</details>

## License

Sonora, like the YMusic code it starts from, is open source under the [GNU General Public License v3.0](LICENSE), except the
foundation libraries below, which are Apache-2.0 so any project can reuse them:

| Directory | License |
|---|---|
| `kmpCommon/` | [Apache-2.0](kmpCommon/LICENSE) |
| `kmpHttp/` | [Apache-2.0](kmpHttp/LICENSE) |
| everything else | [GPL-3.0](LICENSE) |

Nothing under `kmpCommon/` or `kmpHttp/` may depend on a GPL module.

By contributing, you agree that your contribution is licensed under the same license as the
directory it modifies.
