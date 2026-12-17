# Tsumugi

Tsumugi is an Android library, manga reader and video player for movies, series, anime and manga. It runs on Android 7.0 (API 24) and newer.

[Android releases](https://github.com/sawanose275/Tsumugi/releases) · [Development](docs/DEVELOPMENT.md) · [Privacy and usage](DISCLAIMER.md) · [Licenses](NOTICE.md)

## Features

- Organize your personal library and resume reading or watching from the home screen.
- Discover titles using metadata catalogs and filter recommendations by genre.
- Read local manga and play videos with Media3. Manage downloads and progress on your device.
- Customize the interface with light and dark palettes.
- Import and export library backups. Keep a separate copy of local media.
- Add compatible extensions and Stremio manifests from sources you trust. Availability depends on the provider.

Tsumugi does not bundle playback providers. Third-party extensions may execute code on your device. Only use trusted sources and content you have permission to access.

## Installation and updates

Download **Tsumugi.apk** from a published Android release. Open the file and confirm installation in Android. The app can check GitHub at launch and offers a manual check in Settings. You can disable automatic checks there.

An upgrade requires a compatible signing certificate. Back up your library before changing devices or signing identities.

## Build

Use Android SDK 35 and JDK 21. Run `bash gradlew :app:assembleDebug` on Linux or `.\gradlew.bat :app:assembleDebug` on Windows. See the development guide for tests and signed releases.

## License

GNU GPL v3. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).
