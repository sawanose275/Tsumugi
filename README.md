<div align="center">

<img src="docs/tsumugi.svg" width="92" height="92" alt="Tsumugi" />

# Tsumugi

**A personal media library for Android**

Read manga, watch anime, movies and TV shows, and pick up where you left off.

<p>
  <a href="https://github.com/sawanose275/Tsumugi/releases/latest/download/Tsumugi.apk"><img src="https://img.shields.io/badge/Download_APK-91D4A6?style=for-the-badge&amp;logo=android&amp;logoColor=152119" alt="Download the latest Android APK" /></a>
  <a href="https://github.com/sawanose275/Tsumugi/releases"><img src="https://img.shields.io/github/v/release/sawanose275/Tsumugi?style=for-the-badge&amp;label=Release&amp;display_name=release&amp;labelColor=1E2320&amp;color=344A3C" alt="Latest release" /></a>
</p>

Android 7.0+ &nbsp; · &nbsp; No account required &nbsp; · &nbsp; [GPLv3](LICENSE)

[Features](#features) &nbsp; · &nbsp; [Getting started](#getting-started) &nbsp; · &nbsp; [Extensions](#extensions) &nbsp; · &nbsp; [Development](#development)

</div>

## Features

Tsumugi remembers the page you were reading and the moment you paused a video. Open **Home** to continue, or browse **Explore** to find something new.

| | What you can do |
| :--- | :--- |
| **Library** | Group titles into custom categories, move several at once and sort them by hand. |
| **Explore** | Browse anime and manga on AniList, discover movies and series through Cinemeta, or search your enabled sources. |
| **Reader** | Open local CBZ files, switch between right-to-left and left-to-right reading, or scroll through a webtoon. Zoom in or spread two pages across a tablet. |
| **Player** | Choose audio tracks, load external subtitles, adjust playback speed and keep watching in picture-in-picture. |
| **Downloads** | Save chapters and videos for offline use. Resume interrupted transfers when the source supports it. |
| **Appearance** | Choose a light or dark palette and customize the reader background separately. |

## Getting started

1. [Download **Tsumugi.apk**](https://github.com/sawanose275/Tsumugi/releases/latest/download/Tsumugi.apk) on your Android device and open it to install.
2. Import a local manga, browse **Explore** or add a source you trust under **Extensions**.
3. Save a title to your library. Its reading or playback progress will appear on **Home**.

**Updates** · In **Settings → About**, check GitHub manually, enable checks on startup or opt into background notifications. Background checks run roughly every six hours when Android allows. You can review release notes, postpone an update or skip just that version. Downloads and installation require your confirmation.

<details>
<summary><strong>Moving from an early development build?</strong></summary>

The official APK uses a different signing key from early debug builds. If Android reports a signature conflict, export a JSON backup and copy it outside the app before uninstalling. Save downloaded media separately. Install the official APK, then restore your backup.

</details>

## Extensions

Tsumugi starts with an empty extension list. Built-in catalogs provide title information and artwork. To read or watch a title, open your own files or connect a compatible source.

| Media | Supported formats |
| :--- | :--- |
| Manga | Kotatsu parser packs and compatible Tachiyomi, Mihon and Komikku repositories |
| Video | Stremio manifests, Nuvio JavaScript providers and compatible Aniyomi extensions |

Compatibility varies by provider. Third-party extensions can run code on your device. Add only sources you trust and use content you have permission to access.

**Your data** · Your library, history and progress stay on your device. Catalogs and extensions contact external services. Keep exported backups private, as they can include source URLs and credentials. [Privacy and usage](DISCLAIMER.md)

## Development

| Directory | Contents |
| --- | --- |
| [app](app/src/main) | Android entry point, update checks, manifest and resources |
| [shared](shared/src) | Compose screens, data models, storage, integrations and unit tests |
| [benchmark](benchmark/src/main) | Startup and scrolling benchmarks and baseline profile generation |
| [docs](docs/DEVELOPMENT.md) | Build instructions, module layout and release signing |
| [GitHub Actions](.github/workflows/android.yml) | Android tests, packaging and releases |

[![Android build](https://github.com/sawanose275/Tsumugi/actions/workflows/android.yml/badge.svg)](https://github.com/sawanose275/Tsumugi/actions/workflows/android.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack_Compose-1E2320?style=flat-square&logo=jetpackcompose&logoColor=91D4A6)

With **JDK 21** and **Android SDK 35** installed, run the unit tests and build a debug APK from the repository root.

```sh
# Linux / macOS
bash gradlew :shared:testDebugUnitTest :app:assembleDebug
```

```powershell
# Windows
.\gradlew.bat :shared:testDebugUnitTest :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. See the [development guide](docs/DEVELOPMENT.md) for project structure, benchmarks and release signing.

---

<div align="center">

[GNU GPL v3](LICENSE) &nbsp; · &nbsp; [Third-party notices](NOTICE.md) &nbsp; · &nbsp; [Release history](https://github.com/sawanose275/Tsumugi/releases) &nbsp; · &nbsp; [Back to top](#tsumugi)

</div>
