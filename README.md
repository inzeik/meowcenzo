<div align="center">

# Meowcenzo

### An offline music player for Android

Lossless audio, synced lyrics, and a clean music library — entirely offline.

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Audio engine](https://img.shields.io/badge/Audio-Rust-orange?style=flat-square&logo=rust&logoColor=white)](https://www.rust-lang.org)
[![License](https://img.shields.io/badge/License-Personal_Use-red?style=flat-square)](LICENSE)

**No accounts · No ads · No internet access**

</div>

---

## 📥 Download

Get the latest APK from [GitHub Releases](https://github.com/inzeik/meowcenzo/releases/latest).

| APK | Recommended for |
| :--- | :--- |
| `meowcenzo-2.0.1-arm64-v8a.apk` | Most modern Android phones (**Choose this**) |
| `meowcenzo-2.0.1-x86_64.apk` | Emulators and Chromebooks |
| `meowcenzo-2.0.1-universal.apk` | All-architecture fallback |

*Requires **Android 8.0 (API 26)** or newer. Verify downloads with `SHA256SUMS.txt`.*

---

## 📱 Screenshots

<table align="center">
  <tr>
    <td align="center"><a href="./screenshots/Now_Playing_Screen.jpg"><img src="./screenshots/Now_Playing_Screen.jpg" width="260" alt="Now playing" /></a><br /><sub>Now playing</sub></td>
    <td align="center"><a href="./screenshots/Now_Playing_Lyrics.jpg"><img src="./screenshots/Now_Playing_Lyrics.jpg" width="260" alt="Synced lyrics" /></a><br /><sub>Synced lyrics</sub></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Library_Screen.jpg"><img src="./screenshots/Library_Screen.jpg" width="260" alt="Library" /></a><br /><sub>Library</sub></td>
    <td align="center"><a href="./screenshots/Library_Playlist.jpg"><img src="./screenshots/Library_Playlist.jpg" width="260" alt="Playlists" /></a><br /><sub>Playlists</sub></td>
  </tr>
</table>

---

## ✨ Features

- **Hi-Fi Audio Core:** Rust Symphonia decoding supporting FLAC, ALAC, WAV, AIFF, MP3, AAC, OGG, and Opus with gapless playback, 10-band equalizer, and ReplayGain volume levelling.
- **Organized Library:** Fast A–Z scroller, lossless filter, multi-select batch actions, and smart lists (`RECENTLY ADDED`, `MOST PLAYED`, `NOT PLAYED IN 30 DAYS`, `NEVER PLAYED`).
- **Playlists & M3U:** Custom playlist management with M3U/M3U8 import and export.
- **Synced Lyrics:** Real-time synchronized lyrics highlighting with tap-to-seek.
- **Home Screen Widget:** Interactive widget with cover art, playback controls, and UP NEXT queue list.
- **Data & Safety:** JSON backup/restore for settings and playlists, audio output info inspector, and zero internet permission.

---

## 🛠️ Build from Source

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk
export ANDROID_NDK_HOME="$ANDROID_SDK_ROOT/ndk/30.0.16248370"

cd rust-core
cargo ndk --platform 26 -t arm64-v8a -t x86_64 -o ../app/src/main/jniLibs build --release
cd ..
./gradlew assembleDebug
```

---

## 🔒 Privacy & License

- **Privacy:** 100% offline. No telemetry, tracking, or network requests.
- **License:** Distributed under the [Meowcenzo Personal Use License](LICENSE). Source code is available for reference only.
