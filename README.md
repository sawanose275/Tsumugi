<div align="center">

<img src="web/icon.svg" alt="Tsumugi logo" width="84" />

# Tsumugi

A private, offline-first personal media library, reader, and player for movies, series, anime, and manga — across Android, PC, and Web.

<p>
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.2" />
  <img src="https://img.shields.io/badge/Compose-Multiplatform-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform" />
  <img src="https://img.shields.io/badge/Platforms-Android%20%7C%20PC%20%7C%20Web-91d4a6?style=flat-square&labelColor=181c1a" alt="Android, PC, Web" />
  <img src="https://img.shields.io/badge/License-GPLv3-blue?style=flat-square" alt="GPLv3 License" />
</p>

<p>
  <a href="https://sawanose275.github.io/Tsumugi/">Live Web</a> ·
  <a href="#platforms">Platforms</a> ·
  <a href="#features">Features</a> ·
  <a href="#extensions">Extensions</a> ·
  <a href="#running-locally">Running Locally</a> ·
  <a href="#packaging">Packaging</a> ·
  <a href="#project-structure">Structure</a> ·
  <a href="#license">License</a>
</p>

</div>

---

Tsumugi brings your movies, TV shows, anime, and manga together in a single, private archive. It ships with **no built-in scrapers or pre-installed repositories** — you connect only the catalog and extension sources you choose.

All data (library, progress, history, categories, settings, and offline downloads) stays on your own devices, with portable JSON backups across Android, PC, and Web, plus an optional personal server when you want shared progress from any browser.

---

## Platforms

| Platform | Module | Stack | Highlights |
| :--- | :--- | :--- | :--- |
| **Android** (API 24+) | `:app` | Jetpack Compose · Media3 · Room | Native ExoPlayer + HLS, PiP, WorkManager, Foreground Download Service, `PathClassLoader` |
| **PC** (Win / Linux / macOS) | `:desktop` | Compose Desktop · VLCJ · QuickJS | Adaptive sidebar, keyboard shortcuts, direct Skia VLCJ player, `dex2jar` APK loader, built-in server toggle |
| **Web App** (Zero-build PWA) | [`web/`](web/README.md) | Vanilla HTML · CSS · JS · IndexedDB | Runs without a build step, portable JSON import, `.tsumugi.json` rules, Stremio CORS manifests, optional relay |
| **Personal Server** | [`server/`](server/README.md) | Kotlin · Netty · Room SQLite | Local HTTP/WebSocket API + web UI, Docker support, standalone or integrated into Desktop settings |

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Features

### Library & Organization

| Feature | Description |
| :--- | :--- |
| **Unified Archive** | Track movies, series, anime, manga, manhwa, and manhua side by side |
| **Custom Categories** | Organize titles into custom collections with multi-select, filters, and manual ordering |
| **Progress & Smart Resume** | Per-chapter and per-episode tracking, watch/read history, and automatic next-unit continuation |
| **Offline Downloads** | Resumable HTTP video (`Range`), segmented HLS (`.m3u8`), sidecar subtitles, and manga chapters (folder or `.cbz`) |
| **Discovery & Search** | Browse and search across AniList, Cinemeta, Letterboxd lists, and your enabled extensions |
| **Themes & Languages** | 14 curated themes (dark & light) and 7 languages (`PT-BR`, `EN`, `ES`, `FR`, `DE`, `JA`, `ZH`) |

### Reader, Player & Tools

- **Manga Reader**: RTL, LTR, Vertical, and Webtoon modes, double-page spreads, zoom, custom canvas backgrounds/filters, local `.cbz` import, and desktop keyboard navigation (`←` `→` `↑` `↓`, `Space`, `Esc`).
- **Video Player**:
  - **Android**: Media3 ExoPlayer with HLS, external subtitles, audio/subtitle track picker, speed controls, gestures, and Picture-in-Picture.
  - **PC**: Integrated VLCJ direct-rendered Skia player with Compose controls, keyboard shortcuts (`Space`, `←`/`→`, `↑`/`↓`, `M`, `F11`), and one-click external player handoff (`mpv`, `VLC`, or system default).
- **Backup & Diagnostics**: Scheduled local snapshots (last 7 kept), portable JSON export/import (`schemaVersion 4`), selective cache cleanup, reading/watching statistics, and source diagnostics.

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Extensions

Tsumugi starts clean and lets you connect external sources in multiple formats:

| Format | Android | PC | Web / Server | How it runs |
| :--- | :---: | :---: | :---: | :--- |
| **Stremio Addons** (`manifest.json` / `stremio://`) | Yes | Yes | Yes | HTTP/JSON (`StremioService` · CORS direct in browser or via Server) |
| **Nuvio JS Providers** | Yes | Yes | Server* | Headless WebView (Android) · Embedded QuickJS + Jsoup shim (PC / integrated Server) |
| **Kotatsu Parser Packs** (`.jar`) | Yes | Yes | Server* | `PathClassLoader` (Android) · `URLClassLoader` + cached `dex2jar` (PC / integrated Server) |
| **Mihon / Komikku Repositories** (APK) | Yes | Yes† | Server* | `PathClassLoader` (Android) · `apk-parser` + `dex2jar` + JVM Android shims (PC) |
| **Aniyomi / Anikku Repositories** (APK) | Yes | Yes† | Server* | `PathClassLoader` (Android) · `apk-parser` + `dex2jar` + JVM Android shims (PC) |
| **Web Rules** (`.tsumugi.json`) | — | — | Yes | Declarative CSS/JSON rules in `web/` + optional [`worker/relay.mjs`](worker/README.md) CORS relay |

*\*Available in the web UI when connected to the integrated Desktop Server with trusted extensions enabled (`server/README.md`).*  
*†On PC, pure Kotlin/Java Mihon & Aniyomi APKs run via cached `DEX -> JVM` translation (`:desktop-android-compat`). Extensions requiring Android-only native `.so` libraries are not supported on desktop.*

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Running Locally

### Prerequisites

- **JDK 17+** (required for Android, PC Desktop, and Server)
- **Android SDK 35** *(only needed when building `:app`)*
- **VLC 64-bit** *(optional on PC for integrated video playback; external players like `mpv`/`VLC` also work)*
- **Node.js 22+** *(optional, only for `tools/extensions` CLI auditing/conversion)*

### Desktop (PC)

```powershell
# Launch Tsumugi Desktop
.\gradlew.bat :desktop:run

# Run desktop compatibility, shared, server, and headless UI tests
.\gradlew.bat :desktop-android-compat:test :shared:desktopTest :desktop:test :server:test
```

### Android

```powershell
# Build debug APK and run lint
.\gradlew.bat :app:assembleDebug :app:lintDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`. For macrobenchmarks, baseline profiles, and the regression checklist, see [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

### Personal Server & Web UI

```powershell
# Run the personal server locally (serves web UI + API at http://127.0.0.1:8080)
.\gradlew.bat :server:run
```

Or open `web/index.html` directly (or via any static HTTP server) to use the standalone web app. See [web/README.md](web/README.md), [server/README.md](server/README.md), and [worker/README.md](worker/README.md) for deployment, Docker, token auth, and CORS relay details.

### Extension Audit & Draft Tools

```powershell
# Audit sources from a Tsumugi JSON backup
node tools/extensions/audit.cjs path/to/backup.json report-folder

# Generate .tsumugi.json web rule drafts from a .jar or .apk
node tools/extensions/convert.cjs path/to/package.jar
```

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Packaging

### Portable PC App (Windows `.exe` — no WiX required)

```powershell
.\gradlew.bat :desktop:createDistributable
```

Output: `desktop/build/compose/binaries/main/app/Tsumugi/Tsumugi.exe` (with bundled JRE).

### Native Installers (`.msi` / `.exe` / `.deb` / `.dmg`)

On Windows, install [WiX Toolset](https://wixtoolset.org/) and run:

```powershell
.\gradlew.bat :desktop:packageDistributionForCurrentOS
```

### Portable Windows Server / Docker

```powershell
# Windows portable ZIP (Tsumugi.exe + TsumugiServer.exe)
./server/package-windows.ps1
```

```bash
# Linux Docker image
./gradlew :server:installDist
docker build -f server/Dockerfile -t tsumugi-server .
```

### GPLv3 Source Archive

```powershell
.\gradlew.bat sourceBundle
```

Generates `build/distributions/Tsumugi-source.zip` without keys, credentials, or local user data.

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## Project Structure

```text
Tsumugi/
├── shared/                     # KMP shared module (Android + Desktop JVM)
│   ├── schemas/                # Room 2.7 SQLite schema migrations (v1..v6)
│   └── src/
│       ├── commonMain/         # Room KMP entities, DAOs & database models
│       ├── jvmSharedMain/      # Repositories, download queue, extension engines, i18n, themes & 24 Compose screens
│       ├── androidMain/        # Media3 ExoPlayer, WorkManager, ForegroundService, PathClassLoader
│       ├── desktopMain/        # VLCJ Skia player, QuickJS bridge, BundledSQLiteDriver, DesktopApkLoader glue
│       └── desktopTest/        # Shared unit & desktop runtime integration tests
├── desktop-android-compat/     # JVM shims (android.*, androidx.preference.*) + apk-parser + dex2jar
├── desktop/                    # Compose Multiplatform Desktop entrypoint, packaging & headless UI boot tests
├── app/                        # Android application entrypoint, manifest, resources & legal asset generator
├── server/                     # Optional Kotlin + Netty personal server, API/WebSocket & Dockerfile
├── web/                        # Standalone zero-build Web PWA (IndexedDB, JSON backup, .tsumugi.json rules)
├── worker/                     # Optional Cloudflare Worker CORS relay (relay.mjs) for web extensions
├── tools/extensions/           # Node.js CLI tools for backup source auditing & APK/JAR rule draft conversion
├── benchmark/                  # Optional Android Macrobenchmark & Baseline Profile module
├── docs/
│   └── DEVELOPMENT.md          # Benchmarking, regression checklist & GPLv3 build notes
├── DISCLAIMER.md
├── NOTICE.md
├── LICENSE
└── README.md
```

<div align="right"><a href="#tsumugi">[Top]</a></div>

---

## License

Released under the [GNU General Public License v3.0](LICENSE). See [NOTICE.md](NOTICE.md) and [DISCLAIMER.md](DISCLAIMER.md) for third-party credits, compatibility attributions, and distribution guidelines.
