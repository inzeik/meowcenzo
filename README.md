<div align="center">

# Meowcenzo

**A hi-fi offline music player for Android**
Lossless playback, gapless, equaliser, synced lyrics. No accounts, no ads, no internet.

![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Rust](https://img.shields.io/badge/Audio_engine-Rust_%2B_Symphonia-orange?style=flat-square&logo=rust)
![License](https://img.shields.io/badge/License-Personal_Use_Only-red?style=flat-square)

</div>

---

## Download

Get the latest APK from the [**Releases**](https://github.com/inzeik/meowcenzo/releases/latest) page.

| File | For |
| :--- | :--- |
| `meowcenzo-<version>-arm64-v8a.apk` | Almost every modern phone. **Choose this one.** |
| `meowcenzo-<version>-x86_64.apk` | Emulators and some Chromebooks |
| `meowcenzo-<version>-universal.apk` | Not sure? Works on all of the above, but is larger |

Requires **Android 8.0 (API 26) or newer**. The first time, allow "Install unknown apps" for your browser or file manager.
Each release includes `SHA256SUMS.txt` so you can check the download.

---

## Features

**Audio**
- Lossless formats: FLAC, ALAC, WAV, AIFF. Also MP3, AAC/M4A, OGG Vorbis and Opus.
- Reads the true bit depth and sample rate of ALAC files (for example 24-bit / 96 kHz) from the file itself.
- Gapless playback between tracks with the same sample rate.
- 10-band equaliser with presets, applied in the audio engine.
- Low-latency output through Android AAudio.

**Library**
- Songs, albums, artists and folders, with search and sorting.
- Lossless filter: FLAC, ALAC, WAV and AIFF in one view.
- Multiple named playlists, favourites and recently played.
- Interactive queue: drag to reorder, swipe to remove, play next.
- Resumes your last song, position and queue after a restart.

**Lyrics**
- Reads embedded lyrics (ID3, Vorbis comments, MP4) and `.lrc` / `.txt` files next to the song.
- Synced lines highlight as the song plays. Tap a line to jump to it.

**Design**
- Dark theme with colours taken from the current album art.
- Mini player in three styles (Card, Bar, Minimal) with an optional seek slider.
- Drag down to close the full player. Smooth transitions throughout.
- Monospace, all-caps interface style.

**System**
- Media notification with seek bar and lock screen controls.
- Sleep timer, metadata editor, and opening audio files from any file manager.
- Fully offline: the app has **no internet permission**.

---

## Screenshots

<table align="center">
  <tr>
    <td align="center"><a href="./screenshots/Now_Playing_Screen.jpg"><img src="./screenshots/Now_Playing_Screen.jpg" width="100%" alt="Now playing" /></a><br /><sub>Now playing</sub></td>
    <td align="center"><a href="./screenshots/Now_Playing_Lyrics.jpg"><img src="./screenshots/Now_Playing_Lyrics.jpg" width="100%" alt="Synced lyrics" /></a><br /><sub>Synced lyrics</sub></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Library_Screen.jpg"><img src="./screenshots/Library_Screen.jpg" width="100%" alt="Library" /></a><br /><sub>Library</sub></td>
    <td align="center"><a href="./screenshots/Library_Playlist.jpg"><img src="./screenshots/Library_Playlist.jpg" width="100%" alt="Playlists" /></a><br /><sub>Playlists</sub></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Library_Favs.jpg"><img src="./screenshots/Library_Favs.jpg" width="100%" alt="Favourites" /></a><br /><sub>Favourites</sub></td>
    <td align="center"><a href="./screenshots/Settings_Playback.jpg"><img src="./screenshots/Settings_Playback.jpg" width="100%" alt="Settings: playback" /></a><br /><sub>Settings: playback</sub></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Settings_Appearance.jpg"><img src="./screenshots/Settings_Appearance.jpg" width="100%" alt="Settings: appearance" /></a><br /><sub>Settings: appearance</sub></td>
    <td align="center"><a href="./screenshots/Debug_Log.jpg"><img src="./screenshots/Debug_Log.jpg" width="100%" alt="Debug log" /></a><br /><sub>Debug log</sub></td>
  </tr>
</table>

---

## Architecture

```mermaid
graph TD
    UI[Jetpack Compose UI] --> VM[PlayerViewModel]
    VM -->|JNI| NP[NativePlayer]
    NP --> RC[Rust core: Symphonia decoder, equaliser, gapless]
    RC -->|PCM| AO[Android AAudio]
    PS[PlaybackService] --> MS[MediaSession and notification]
    VM --> PS
```

| Part | Location |
| :--- | :--- |
| App and UI (Kotlin, Compose) | `app/` |
| Audio engine (Rust) | `rust-core/` |
| Native libraries | `app/src/main/jniLibs/` (arm64-v8a, x86_64) |

---

## Privacy

Meowcenzo does not collect, upload or share any data. It asks for:

- **Music and audio access**, to list the songs on your device.
- **Notifications**, for playback controls (optional).

Playlists, likes and settings stay on your device.

---

## License

Copyright © 2026 Inzeik. All rights reserved.

Meowcenzo is released under the [Meowcenzo Personal Use License](LICENSE). In short: use it on your own devices for personal purposes. You may not copy, modify, redistribute, sell or rebrand it, or use its name, logo or icon for another product.

This is **not** open-source software. The source is available to read for reference only.

Third-party components keep their own licences. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

For permission requests, open an issue on this repository.
