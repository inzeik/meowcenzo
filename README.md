<div align="center">

# Meowcenzo

### An offline music player for Android

Lossless audio, synced lyrics, and a thoughtfully organized music library — all on your device.

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Audio engine](https://img.shields.io/badge/Audio-Rust-orange?style=flat-square&logo=rust&logoColor=white)](https://www.rust-lang.org)
[![License](https://img.shields.io/badge/License-Personal_Use-red?style=flat-square)](LICENSE)

**No accounts · No ads · No internet access**

</div>

---

Meowcenzo plays music stored on your Android device. Browse your library, create playlists, tune playback, and enjoy lossless audio without sending your listening data anywhere.

## Contents

- [Features](#features)
- [Screenshots](#screenshots)
- [Download](#download)
- [Project structure](#project-structure)
- [Build from source](#build-from-source)
- [Privacy](#privacy)
- [License](#license)

## Features

### Audio & Engine
- Plays FLAC, ALAC, WAV, AIFF, MP3, AAC/M4A, OGG Vorbis, and Opus.
- Rust Symphonia decoding core with gapless playback and low-latency AAudio output.
- 10-band native equalizer with custom presets.
- **Volume Levelling:** Automatic ReplayGain track & album gain normalisation.
- **Audio Output Info:** Inspect file format, Android mixer sample rate, resampling behavior, and connected output devices.

### Music Library & Navigation
- Browse songs, albums, artists, and folders with instant search and sorting.
- **A–Z Fast Scroller:** Drag along the letter strip to jump through song lists instantly.
- **Multi-Select & Batch Actions:** Select multiple tracks to add to queue, play next, or manage in playlists.
- Custom playlists with **M3U / M3U8 import & export**.
- Favourites, recently played, and smart lists (`RECENTLY ADDED`, `MOST PLAYED`, `NOT PLAYED IN 30 DAYS`, `NEVER PLAYED`).

### Listening Experience & Extras
- Embedded lyrics (`.lrc` / `.txt`) with real-time sync and tap-to-seek.
- **Home Screen Player Widget:** Interactive widget with cover art, track info, playback controls, and an "UP NEXT" queue list.
- **Undo Bar:** 5-second undo support for item removals and playlist deletions.
- **Backup & Restore:** Securely back up playlists, likes, play counts, and settings to a JSON file.
- **Debug Log Viewer:** In-app diagnostic logging and crash reporting screen.

## Screenshots

<table align="center">
  <tr>
    <td align="center"><a href="./screenshots/Now_Playing_Screen.jpg"><img src="./screenshots/Now_Playing_Screen.jpg" width="300" alt="Now playing screen" /></a></td>
    <td align="center"><a href="./screenshots/Now_Playing_Lyrics.jpg"><img src="./screenshots/Now_Playing_Lyrics.jpg" width="300" alt="Synced lyrics screen" /></a></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Library_Screen.jpg"><img src="./screenshots/Library_Screen.jpg" width="300" alt="Music library" /></a></td>
    <td align="center"><a href="./screenshots/Library_Playlist.jpg"><img src="./screenshots/Library_Playlist.jpg" width="300" alt="Playlist view" /></a></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Library_Favs.jpg"><img src="./screenshots/Library_Favs.jpg" width="300" alt="Favourites" /></a></td>
    <td align="center"><a href="./screenshots/Settings_Playback.jpg"><img src="./screenshots/Settings_Playback.jpg" width="300" alt="Playback settings" /></a></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Settings_Appearance.jpg"><img src="./screenshots/Settings_Appearance.jpg" width="300" alt="Appearance settings" /></a></td>
    <td align="center"><a href="./screenshots/Debug_Log.jpg"><img src="./screenshots/Debug_Log.jpg" width="300" alt="Debug log" /></a></td>
  </tr>
</table>

## Download

Get the latest release from [GitHub Releases](https://github.com/inzeik/meowcenzo/releases/latest).

| APK | Recommended for |
| --- | --- |
| `meowcenzo-2.0.1-arm64-v8a.apk` | Most modern Android phones |
| `meowcenzo-2.0.1-x86_64.apk` | Android emulators and some Chromebooks |
| `meowcenzo-2.0.1-universal.apk` | Devices with an unknown architecture; larger download |

**Requirement:** Android 8.0 (API 26) or later. When installing an APK, allow your browser or file manager to install unknown apps. Releases include `SHA256SUMS.txt` for checksum verification.

## Project structure

Meowcenzo is a native Android app built with Kotlin and Jetpack Compose, connected via JNI to a high-performance Rust audio engine.

| Path | Purpose |
| --- | --- |
| `app/src/main/java/com/meowcenzo/` | Android app entry point, `PlaybackService`, `PlayerWidgetProvider`, and JNI bridge (`NativePlayer`) |
| `app/src/main/java/com/meowcenzo/data/` | Track scanning, ALAC parser, lyrics extractor, preferences, and app logging |
| `app/src/main/java/com/meowcenzo/ui/components/` | Reusable Compose components, AlphaScroller, SelectionBar, UndoBar, and M3U/Backup data tools |
| `app/src/main/java/com/meowcenzo/ui/screens/` | Compose screens (Library, Now Playing, Browse, Equalizer, OutputInfo, DebugLog, Settings, etc.) |
| `app/src/main/java/com/meowcenzo/viewmodel/` | `PlayerViewModel` state management and business logic |
| `app/src/main/jniLibs/` | Compiled native Rust audio libraries (`libmusic_core.so` for arm64-v8a, x86_64) |
| `rust-core/` | Rust audio core, Symphonia decoders, equalizer DSP, and ReplayGain leveller (`levelling.rs`) |
| `screenshots/` | App screenshots used in this README |
| `.github/workflows/android.yml` | CI build workflow |

## Build from source

### Requirements

- JDK 17
- Android SDK and NDK `30.0.16248370`
- Rust stable, Android Rust targets, and [`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk)

### Build the app

Set `ANDROID_SDK_ROOT` to your Android SDK location, then run:

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk

export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/30.0.16248370"

cd rust-core
cargo ndk --platform 26 \
  -t arm64-v8a -t x86_64 \
  -o ../app/src/main/jniLibs build --release
cd ..

./gradlew assembleDebug
```

The debug APK is created at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

For release builds, configure your signing values using [`keystore.properties.example`](keystore.properties.example).

## Privacy

Meowcenzo works with audio stored on your device. It does not request internet access or collect, upload, or share personal data. Music access is used to find and play audio; notification permission is used for playback controls and is optional.

Playlists, favourites, and settings remain on your device.

## License

Copyright © 2026 Inzeik. All rights reserved.

Meowcenzo is distributed under the [Meowcenzo Personal Use License](LICENSE). You may use it on your own devices for personal purposes. You may not copy, modify, redistribute, sell, or rebrand it, or use its name, logo, or icon for another product.

This is **not open-source software**; the source is available for reference only. Third-party components retain their own licenses; see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

For permission requests, open an issue in this repository.
