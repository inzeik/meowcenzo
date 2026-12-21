<div align="center">

# 🎧 Meowcenzo // Hi-Fi Offline Audio Player

**A Lightning-Fast, Zero-Latency Audiophile Music Player for Android**  
*Powered by Jetpack Compose (Material 3), Rust Symphonia, and Android AAudio*

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-purple?style=flat-square&logo=kotlin)](https://kotlinlang.org)
[![Rust](https://img.shields.io/badge/Rust-Symphonia-orange?style=flat-square&logo=rust)](https://www.rust-lang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack_Compose-blue?style=flat-square&logo=jetpackcompose)](https://developer.android.com/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg?style=flat-square)](LICENSE)

</div>

## Screenshots

<div align="center">
<table>
  <tr>
    <td align="center" valign="top">
      <a href="./screenshots/Now_Playing_Screen.jpg"><img src="./screenshots/Now_Playing_Screen.jpg" width="220" /></a><br/><sub><b>Now Playing</b></sub>
    </td>
    <td align="center" valign="top">
      <a href="./screenshots/Now_Playing_Lyrics.jpg"><img src="./screenshots/Now_Playing_Lyrics.jpg" width="220" /></a><br/><sub><b>Lyrics</b></sub>
    </td>
    <td align="center" valign="top">
      <a href="./screenshots/Library_Screen.jpg"><img src="./screenshots/Library_Screen.jpg" width="220" /></a><br/><sub><b>Library</b></sub>
    </td>
    <td align="center" valign="top">
      <a href="./screenshots/Library_Playlist.jpg"><img src="./screenshots/Library_Playlist.jpg" width="220" /></a><br/><sub><b>Playlists</b></sub>
    </td>
    <td align="center" valign="top">
      <a href="./screenshots/Library_Favs.jpg"><img src="./screenshots/Library_Favs.jpg" width="220" /></a><br/><sub><b>Favorites</b></sub>
    </td>
    <td align="center" valign="top">
      <a href="./screenshots/Settings_Playback.jpg"><img src="./screenshots/Settings_Playback.jpg" width="220" /></a><br/><sub><b>Playback</b></sub>
    </td>
    <td align="center" valign="top">
      <a href="./screenshots/Settings_Appearance.jpg"><img src="./screenshots/Settings_Appearance.jpg" width="220" /></a><br/><sub><b>Appearance</b></sub>
    </td>
    <td align="center" valign="top">
      <a href="./screenshots/Debug_Log.jpg"><img src="./screenshots/Debug_Log.jpg" width="220" /></a><br/><sub><b>Debug</b></sub>
    </td>
  </tr>
</table>
</div>

---

## ✨ Core Features & Capabilities

### 1. 🎵 High-Resolution Lossless Audio Engine
- **Formats Supported**: FLAC, ALAC, WAV, AIFF (Lossless 24-bit / 96kHz) + M4A, AAC, MP3, OGG, OPUS.
- **ALAC Magic Cookie Box Inspection**: Deep inspection of ALAC magic cookies for true 24-bit bit depth and sample rate detection.
- **Decoding & Output**: Powered by the Rust **Symphonia** decoder and hardware-accelerated **Android AAudio** low-latency driver.

### 2. 🎚️ 10-Band Graphic Equalizer
- **Audio DSP**: Precision 10-band audio graphic equalizer with real-time gain manipulation.
- **Presets**: Includes Flat, Bass Boost, Treble Boost, Vocal, Rock, Pop, and custom user gain settings.

### 3. 🎨 Dynamic Album Art Accent Colors
- **Real-Time Palette Extraction**: The app dynamically extracts the dominant vibrant color from your currently playing album cover art and recolors the theme accent automatically!

### 4. 📜 Real-Time Synchronized & Embedded Lyrics
- **Automatic Extraction**: Reads embedded lyrics directly from audio files (ID3v2 USLT/SYLT, Vorbis comments, MP4 `©lyr` atoms) and sidecar `.lrc` / `.txt` files.
- **Auto-Sync & Highlighting**: Synchronized LRC lines automatically highlight the active line in glowing Accent color and auto-scroll as the track progresses.
- **Interactive Seek**: Tap any lyric line to instantly jump playback to that timestamp.

### 5. 📂 Storage Folder Browser & Playlists Management
- **Folder Browser**: Navigate your local storage directories directly from within the app to stream audio files outside standard MediaStore indexes.
- **Multiple Custom Playlists**: Create, manage, and organize custom playlists with ease.
- **Active Playback Queue**: Dedicated screen to view, inspect, and reorder upcoming songs.
- **Drag-Down Gesture**: Smooth drag-down gesture to dismiss the Now Playing screen effortlessly.

### 6. 🎨 OLED Warm Dark UI & Design System
- **Aesthetics**: Warm vintage dark theme (`#100E0E` background, `#1A1616` card surfaces, and `#D5333B` Accent Crimson).
- **Typography & Shapes**: Square Material 3 shape theme with custom Poppins typography.
- **Layouts & Visualizers**: Seamless toggle between List and Grid views with locked **1:1 square aspect ratio** album art covers, reactive equalizer spectrum bars, and precision seekbar.

---

## 🎨 Color Palette & Design System

| Element | Hex Code | Usage |
| :--- | :--- | :--- |
| **Background Top** | `#161212` | Canvas gradient top |
| **Background Bottom** | `#100E0E` | Deep warm backdrop |
| **Surface Card** | `#1A1616` | Tech container cards |
| **Surface Elevated** | `#231D1D` | Elevated chips & buttons |
| **Accent Crimson** | `#D5333B` | Active state & brand highlight |
| **Text Primary** | `#F3E9D5` | High-legibility headers & titles |
| **Text Secondary** | `#B9AC98` | Subtitles & artist names |
| **Text Muted** | `#7A6F66` | Timestamps & inactive labels |

---

## 📄 License

Meowcenzo is open-source software released under the [MIT License](LICENSE).
