<div align="center">

# MEOWCENZO

### AN OFFLINE MUSIC PLAYER FOR ANDROID

Lossless audio, synced lyrics, and a clean music library. Entirely offline.

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Audio engine](https://img.shields.io/badge/Audio-Rust-orange?style=flat-square&logo=rust&logoColor=white)](https://www.rust-lang.org)
[![License](https://img.shields.io/badge/License-Personal_Use-red?style=flat-square)](LICENSE)

**NO ACCOUNTS · NO ADS · NO INTERNET ACCESS**

</div>

---

## 📥 DOWNLOAD

Get the latest APK from [GitHub Releases](https://github.com/inzeik/meowcenzo/releases/latest).

| APK | Recommended for |
| :--- | :--- |
| `meowcenzo-2.0.2-arm64-v8a.apk` | Most modern 64-bit Android phones (**Choose this**) |
| `meowcenzo-2.0.2-armeabi-v7a.apk` | Older 32-bit ARM Android devices |
| `meowcenzo-2.0.2-x86_64.apk` | Emulators and Chromebooks |
| `meowcenzo-2.0.2-universal.apk` | All-architecture fallback |

*Requires **Android 8.0 (API 26)** or newer. Verify downloads with `SHA256SUMS.txt`.*

---

## 📱 SCREENSHOTS

<table align="center">
  <tr>
    <td align="center"><a href="./screenshots/library_screen.png"><img src="./screenshots/library_screen.png" width="260" alt="Library" /></a><br /><sub>Library</sub></td>
    <td align="center"><a href="./screenshots/now_playing_screen.png"><img src="./screenshots/now_playing_screen.png" width="260" alt="Now playing" /></a><br /><sub>Now playing</sub></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/widget_screen.png"><img src="./screenshots/widget_screen.png" width="260" alt="Widget" /></a><br /><sub>Widget</sub></td>
    <td align="center"><a href="./screenshots/Setting_Playback.png"><img src="./screenshots/Setting_Playback.png" width="260" alt="Settings" /></a><br /><sub>Settings</sub></td>
  </tr>
  <tr>
    <td align="center" colspan="2"><a href="./screenshots/Setting_Appearance.png"><img src="./screenshots/Setting_Appearance.png" width="260" alt="Setting Appearance" /></a><br /><sub>Setting Appearance</sub></td>
  </tr>
</table>

---

## ✨ FEATURES

- **HI-FI AUDIO CORE:** Rust Symphonia decoding supporting FLAC, ALAC, WAV, AIFF, MP3, AAC, OGG, and Opus with gapless playback, 10-band equalizer, and ReplayGain volume levelling.
- **THEME & CUSTOMIZATION:** Switch seamlessly between **Dark**, **AMOLED**, and **Light** themes, with dynamic album art accent colors, custom mini-player styles, and instant theme persistence without screen flicker.
- **ORGANIZED LIBRARY:** Fast A–Z scroller, lossless filter, multi-select batch actions, and smart lists (`RECENTLY ADDED`, `MOST PLAYED`, `NOT PLAYED IN 30 DAYS`, `NEVER PLAYED`).
- **PLAYLISTS & M3U:** Custom playlist management with M3U/M3U8 import and export.
- **SYNCED LYRICS:** Real-time synchronized lyrics highlighting with tap-to-seek.
- **HOME SCREEN WIDGET:** Interactive widget with cover art, playback controls, and UP NEXT queue list.
- **DATA & SAFETY:** JSON backup/restore for settings and playlists, audio output info inspector, and zero internet permission.

---

## 🛠️ BUILD FROM SOURCE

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

## 🔒 PRIVACY & LICENSE

- **PRIVACY:** 100% offline. No telemetry, tracking, or network requests.
- **LICENSE:** Distributed under the [Meowcenzo Personal Use License](LICENSE). Source code is available for reference only.
