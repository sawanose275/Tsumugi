<div align="center">

# Tsumugi

A cross-platform personal media library and reader for movies, series, anime, and manga — built with Kotlin & Compose Multiplatform.

<p>
  <a href="#features">Features</a> ·
  <a href="#platforms">Platforms</a> ·
  <a href="#extensions">Extensions</a> ·
  <a href="#running-locally">Running Locally</a> ·
  <a href="#packaging">Packaging</a> ·
  <a href="#project-structure">Structure</a> ·
  <a href="#license">License</a>
</p>

</div>

---

Tsumugi brings your movies, TV shows, anime, and manga together in a single, private, offline-first library. It ships with **no built-in scrapers or pre-installed repositories** — you connect only the catalog and extension sources you choose.

All data (library, progress, history, categories, settings, and offline downloads) stays locally on your device, with portable JSON backup and restore across Android and PC.

---

## Web & personal server

The [standalone web app](web/README.md) can also connect to the [optional Tsumugi Server](server/README.md) for catalog search and shared library progress. Run it independently or enable it from desktop settings. Access is local by default.

## Features

### Library & Organization

| Feature | Description |
| :--- | :--- |
| **Unified Library** | Track movies, series, anime, manga, manhwa, and manhua in one archive |
| **Custom Categories** | Organize titles into custom collections with multi-select and manual ordering |
| **Progress & Resume** | Per-chapter and per-episode tracking, watch/read history, and smart next-unit resume |
| **Offline Downloads** | Resumable HTTP video (Range), segmented HLS (`.m3u8`), sidecar subtitles, and manga chapters (folder or `.cbz`) |
| **Discovery & Search** | Browse and search via AniList, Cinemeta, Letterboxd lists, and enabled extensions |
| **Themes & Languages** | 14 curated themes (dark & light) and 7 languages (`PT-BR`, `EN`, `ES`, `FR`, `DE`, `JA`, `ZH`) |

### Reader & Player

- **Manga Reader**: RTL, LTR, Vertical, and Webtoon modes, double-page spreads, zoom, custom background/filters, local `.cbz` import, and full keyboard navigation on desktop (`←`/`→`/`↑`/`↓`, `Space`, `Esc`).
- **Video Player**:
  - **Android**: Native Media3 ExoPlayer with HLS, external subtitles, audio/subtitle track selection, speed controls, gestures, and Picture-in-Picture.
  - **PC (Desktop)**: Integrated VLCJ direct-rendered player over Skia with Compose controls overlay, keyboard shortcuts, and one-click external player handoff (`mpv`, `VLC`, or system default).
- **Backup & Tools**: Scheduled local snapshots (last 7 kept), portable JSON export/import, selective cache cleanup, reading/watching stats, and source diagnostics.

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Platforms

| Platform | Module | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Android** (API 24+) | `:app` | Ready | Media3 ExoPlayer, WorkManager, Foreground Download Service, native `PathClassLoader` |
| **PC (Windows / Linux / macOS)** | `:desktop` | Ready | Compose Multiplatform Desktop, adaptive sidebar, keyboard shortcuts, VLCJ, QuickJS, `dex2jar` APK loader |

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Extensions

Tsumugi supports user-supplied external sources in five formats:

| Format | Android | PC (Desktop) | How it runs |
| :--- | :---: | :---: | :--- |
| **Stremio Addons** (`manifest.json` / `stremio://`) | Yes | Yes | Pure HTTP/JSON (`StremioService`) |
| **Nuvio JS Providers** | Yes | Yes | Headless WebView (Android) · Embedded QuickJS + Jsoup Cheerio shim (PC) |
| **Kotatsu Parser Packs** (`.jar`) | Yes | Yes | `PathClassLoader` (Android) · `URLClassLoader` + automatic `dex2jar` cache (PC) |
| **Mihon / Komikku Repositories** (APK) | Yes | Yes* | `PathClassLoader` (Android) · `apk-parser` + `dex2jar` + JVM Android shims (PC) |
| **Aniyomi / Anikku Repositories** (APK) | Yes | Yes* | `PathClassLoader` (Android) · `apk-parser` + `dex2jar` + JVM Android shims (PC) |

*\*On PC, pure Kotlin/Java Mihon & Aniyomi APKs run via cached `DEX -> JVM` translation (`:desktop-android-compat`). Extensions that depend on Android-only native `.so` libraries are not supported on desktop.*

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Running Locally

### Prerequisites

- **JDK 17+**
- **Android SDK 35** *(only required when building `:app` for Android)*
- **VLC 64-bit** *(optional on PC for integrated playback; without it, videos can still open in `mpv`, `VLC`, or the default player)*

### Desktop (PC)

```powershell
# Run Tsumugi Desktop directly
.\gradlew.bat :desktop:run

# Run all shared, desktop compat, and UI boot tests
.\gradlew.bat :desktop-android-compat:test :shared:desktopTest :desktop:test
```

### Android

```powershell
# Build debug APK and run lint
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. For macrobenchmarks, baseline profiles, and the full regression checklist, see [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Packaging

### Portable PC App (`.exe` folder — no WiX required)

```powershell
.\gradlew.bat :desktop:createDistributable
```

Output: `desktop/build/compose/binaries/main/app/Tsumugi/Tsumugi.exe` (with bundled JRE).

### Native Installers (`.msi` / `.exe` / `.deb` / `.dmg`)

On Windows, install [WiX Toolset](https://wixtoolset.org/), then execute:

```powershell
.\gradlew.bat :desktop:packageDistributionForCurrentOS
```

### GPLv3 Source Archive

```powershell
.\gradlew.bat sourceBundle
```

Generates `build/distributions/Tsumugi-source.zip` without keys, credentials, or local data.

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Project Structure

```text
Tsumugi/
├── shared/                     # KMP shared module (Android + Desktop JVM)
│   ├── schemas/                # Room 2.7 SQLite schema migrations (v1..v6)
│   └── src/
│       ├── commonMain/         # Room KMP entities/DAOs & database models
│       ├── jvmSharedMain/      # Core repos, download queue, extension engines, i18n, themes & 24 Compose screens
│       ├── androidMain/        # Media3 ExoPlayer, WorkManager, ForegroundService, PathClassLoader
│       ├── desktopMain/        # VLCJ Skia player, QuickJS bridge, BundledSQLiteDriver, DesktopApkLoader glue
│       └── desktopTest/        # Shared unit & desktop runtime integration tests
├── desktop-android-compat/     # JVM shims (android.*, androidx.preference.*) + apk-parser + dex2jar
├── desktop/                    # Compose Multiplatform Desktop entrypoint, packaging & headless UI boot tests
├── app/                        # Android application entrypoint, manifest, resources & legal asset generator
├── benchmark/                  # Optional Android Macrobenchmark & Baseline Profile module
├── docs/
│   └── DEVELOPMENT.md          # Benchmarking, regression checklist & legal build notes
├── DISCLAIMER.md
├── NOTICE.md
├── LICENSE
└── README.md
```

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## License

Released under the [GNU General Public License v3.0](LICENSE). See [NOTICE.md](NOTICE.md) and [DISCLAIMER.md](DISCLAIMER.md) for third-party credits, compatibility attributions, and distribution notes.
