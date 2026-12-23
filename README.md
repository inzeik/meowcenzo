<div align="center">

# Meowcenzo

**A hi-fi offline music player for Android**  
Lossless playback, gapless transitions, equaliser, and synced lyrics.  
No accounts. No ads. No internet.

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Rust](https://img.shields.io/badge/Audio_engine-Rust_%2B_Symphonia-orange?style=flat-square&logo=rust)](https://www.rust-lang.org)
[![License](https://img.shields.io/badge/License-Personal_Use_Only-red?style=flat-square)](LICENSE)

</div>

---

## Download

Get the latest APK from the [**Releases**](https://github.com/inzeik/meowcenzo/releases/latest) page.

| File | Recommended for |
| :--- | :--- |
| `meowcenzo-<version>-arm64-v8a.apk` | Most modern Android phones. **Recommended.** |
| `meowcenzo-<version>-x86_64.apk` | Emulators and some Chromebooks |
| `meowcenzo-<version>-universal.apk` | Devices where the architecture is unknown. Larger file size. |

**Requirements:** Android 8.0 (API 26) or newer.

On first install, allow **Install unknown apps** for your browser or file manager.  
Each release includes `SHA256SUMS.txt` so you can verify the downloaded APK.

---

## Features

### Audio
- Lossless formats: FLAC, ALAC, WAV, and AIFF.
- Additional formats: MP3, AAC/M4A, OGG Vorbis, and Opus.
- Reads true bit depth and sample rate from ALAC files, including 24-bit / 96 kHz.
- Gapless playback between tracks with the same sample rate.
- 10-band equaliser with presets, applied directly in the audio engine.
- Low-latency output through Android AAudio.

### Library
- Songs, albums, artists, and folders with search and sorting.
- Lossless filter view for FLAC, ALAC, WAV, and AIFF.
- Multiple named playlists, favourites, and recently played.
- Interactive queue: drag to reorder, swipe to remove, and play next.
- Restores the last song, playback position, and queue after restart.

### Lyrics
- Reads embedded lyrics from ID3, Vorbis comments, and MP4 metadata.
- Supports `.lrc` and `.txt` lyric files placed next to the song.
- Synced lyrics highlight as the song plays. Tap a line to jump to it.

### Design
- Dark theme with colours derived from the current album art.
- Mini player in three styles: Card, Bar, and Minimal.
- Optional seek slider in the mini player.
- Drag down to close the full player with smooth transitions.
- Monospace, all-caps interface style.

### System
- Media notification with seek bar and lock screen controls.
- Sleep timer, metadata editor, and support for opening audio files from any file manager.
- Fully offline: the app has **no internet permission**.

---

## Screenshots

<table align="center">
  <tr>
    <td align="center"><a href="./screenshots/Now_Playing_Screen.jpg"><img src="./screenshots/Now_Playing_Screen.jpg" width="320" alt="Now playing screen" /></a></td>
    <td align="center"><a href="./screenshots/Now_Playing_Lyrics.jpg"><img src="./screenshots/Now_Playing_Lyrics.jpg" width="320" alt="Synced lyrics screen" /></a></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Library_Screen.jpg"><img src="./screenshots/Library_Screen.jpg" width="320" alt="Library screen" /></a></td>
    <td align="center"><a href="./screenshots/Library_Playlist.jpg"><img src="./screenshots/Library_Playlist.jpg" width="320" alt="Playlists screen" /></a></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Library_Favs.jpg"><img src="./screenshots/Library_Favs.jpg" width="320" alt="Favourites screen" /></a></td>
    <td align="center"><a href="./screenshots/Settings_Playback.jpg"><img src="./screenshots/Settings_Playback.jpg" width="320" alt="Playback settings screen" /></a></td>
  </tr>
  <tr>
    <td align="center"><a href="./screenshots/Settings_Appearance.jpg"><img src="./screenshots/Settings_Appearance.jpg" width="320" alt="Appearance settings screen" /></a></td>
    <td align="center"><a href="./screenshots/Debug_Log.jpg"><img src="./screenshots/Debug_Log.jpg" width="320" alt="Debug log screen" /></a></td>
  </tr>
</table>

---

## Privacy

Meowcenzo does not collect, upload, or share any data.

The app requests:

- **Music and audio access** — to list audio files on your device.
- **Notifications** — for playback controls. This is optional.

Playlists, favourites, and settings remain on your device.

---

## License

Copyright © 2026 Inzeik. All rights reserved.

Meowcenzo is released under the [Meowcenzo Personal Use License](LICENSE).

In short: you may use Meowcenzo on your own devices for personal purposes. You may not copy, modify, redistribute, sell, or rebrand it, or use its name, logo, or icon for another product.

This is **not** open-source software. The source is available for reference only.

Third-party components retain their own licences. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

For permission requests, open an issue on this repository.
