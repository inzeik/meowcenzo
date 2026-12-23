<div align="center">

# Meowcenzo

### A private, offline music player for Android

Lossless playback, a native audio engine, synced lyrics, and a thoughtfully organized music library.

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Audio engine](https://img.shields.io/badge/Audio-Rust-orange?style=flat-square&logo=rust&logoColor=white)](https://www.rust-lang.org)
[![License](https://img.shields.io/badge/License-Personal_Use-red?style=flat-square)](LICENSE)

**No accounts · No ads · No network access**

</div>

---

Meowcenzo is an Android music player for people who want to listen to the music already on their device. Browse a local library, build playlists, tune playback, and enjoy lossless audio without sending listening data anywhere.

## Contents

- [Highlights](#highlights)
- [Screenshots](#screenshots)
- [Download](#download)
- [Project structure](#project-structure)
- [Build from source](#build-from-source)
- [Privacy](#privacy)
- [License](#license)

## Highlights

| Audio | Library | Listening experience |
| --- | --- | --- |
| FLAC, ALAC, WAV, AIFF, MP3, AAC/M4A, OGG Vorbis, and Opus | Browse songs, albums, artists, and folders; search and sort your collection | Synced embedded or `.lrc` lyrics, with tap-to-seek |
| Gapless playback for tracks with matching sample rates | Favourites, recently played, named playlists, and a reorderable queue | Album-art-aware dark theme and three mini-player styles |
| 10-band equalizer, presets, and low-latency Android audio output | Resume the last track, position, and queue after reopening | Lock-screen and notification controls, sleep timer, and metadata editor |
| ALAC bit-depth and sample-rate information | Open audio files from other file managers | Drag down to dismiss the full player |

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

Download the latest version from [**GitHub Releases**](https://github.com/inzeik/meowcenzo/releases/latest).

| APK | For |
| --- | --- |
| `meowcenzo-<version>-arm64-v8a.apk` | Most modern Android phones (recommended) |
| `meowcenzo-<version>-x86_64.apk` | Android emulators and some Chromebooks |
| `meowcenzo-<version>-universal.apk` | Devices with an unknown architecture; larger download |

**Requirements:** Android 8.0 (API 26) or later. To install an APK downloaded from GitHub, allow your browser or file manager to install unknown apps. Releases include `SHA256SUMS.txt` for checksum verification.

## Project structure

Meowcenzo is a native Android application. Kotlin and Jetpack Compose implement the app and interface; a Rust library provides the audio decoding and playback engine through JNI.

| Path | Responsibility |
| --- | --- |
| `app/src/main/java/com/meowcenzo/` | Android entry point, native-player bridge, and playback service |
| `app/src/main/java/com/meowcenzo/data/` | Track models, library scanning, preferences, lyrics, and logging |
| `app/src/main/java/com/meowcenzo/ui/` | Compose screens, reusable components, and theme |
| `app/src/main/java/com/meowcenzo/viewmodel/` | Player state and UI coordination |
| `app/src/main/jniLibs/<abi>/` | Android native audio-engine libraries for each supported ABI |
| `rust-core/` | Rust audio core, Symphonia decoders, and Android audio integration |
| `screenshots/` | App screenshots used in this README |
| `.github/workflows/android.yml` | Android and Rust build workflow |

## Build from source

### Requirements

- JDK 17
- Android SDK and NDK `30.0.16248370`
- Rust stable, the Android Rust targets, and [`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk)

### Build

Set `ANDROID_SDK_ROOT` to your Android SDK location, then build the Rust library and Android app:

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk

export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/30.0.16248370"

cd rust-core
cargo ndk --platform 26 \
  -t arm64-v8a -t armeabi-v7a -t x86_64 \
  -o ../app/src/main/jniLibs build --release
cd ..

./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The Android project also defines ABI-specific and universal APK splits. For release builds, configure signing values using [`keystore.properties.example`](keystore.properties.example).

## Privacy

Meowcenzo works with local audio files and does not request internet access. It does not collect, upload, or share personal data. Music access is needed to scan and play audio on the device; notification permission is used for playback controls and is optional.

Playlists, favourites, and settings stay on the device.

## License

Copyright © 2026 Inzeik. All rights reserved.

Meowcenzo is distributed under the [Meowcenzo Personal Use License](LICENSE). Personal use on your own devices is permitted; copying, modifying, redistributing, selling, or rebranding the app is not. This is **not open-source software**; the source is available for reference only.

Third-party components retain their own licenses. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). For permission requests, open an issue in this repository.
