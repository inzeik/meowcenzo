<div align="center">

# 🎧 Meowcenzo // Hi-Fi Offline Audio Player

**A Lightning-Fast, Zero-Latency Audiophile Music Player for Android**  
*Powered by Jetpack Compose (Material 3), Rust Symphonia, and Android AAudio*

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-purple?style=flat-square&logo=kotlin)](https://kotlinlang.org)
[![Rust](https://img.shields.io/badge/Rust-Symphonia-orange?style=flat-square&logo=rust)](https://www.rust-lang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack_Compose-blue?style=flat-square&logo=jetpackcompose)](https://developer.android.com/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg?style=flat-square)](LICENSE)

</div>

---

## 🏛️ System Architecture

Meowcenzo bridges high-level reactive Android UI with high-performance native systems programming:

```mermaid
graph TD
    UI[Jetpack Compose M3 UI] -->|User Actions & State| VM[PlayerViewModel]
    VM -->|JNI Calls| NP[NativePlayer Object]
    NP -->|FFI / C ABI| RC[Rust Core: Symphonia Decoder]
    RC -->|Low-Latency PCM| AO[Android AAudio Driver]
    
    LE[LyricsExtractor] -->|ID3 USLT / MP4 ©lyr / LRC| VM
    AI[AlacInfo] -->|ALAC Magic Cookie Box Inspection| VM
    PS[PlaybackService] -->|MediaSession & Notif| MS[Android Media System]
```

---

## ✨ Core Features & Capabilities

### 1. 🎵 Lossless Hi-Fi Audio & Deep ALAC Inspection
- **Formats Supported**: FLAC, ALAC, WAV, AIFF (Lossless 24-bit / 96kHz) + M4A, AAC, MP3, OGG, OPUS.
- **ALAC Magic Cookie Box Inspector**: Reads the 36/60-byte ALAC magic cookie box inside MP4 containers to extract true bit depth (e.g. 24-bit) and sample rate (e.g. 96kHz).
- **Decoding & Output**: Powered by the Rust **Symphonia** decoder and hardware-accelerated **Android AAudio** driver for zero CPU overhead and low-latency playback.

### 2. 📜 Real-Time Synchronized & Embedded Lyrics
- **Automatic Extraction**: Reads embedded lyrics directly from audio files (ID3v2 `USLT`/`SYLT` frames, Vorbis comment `LYRICS=`, MP4 `©lyr` atoms) and sidecar `.lrc` / `.txt` files.
- **Auto-Sync & Highlighting**: Synchronized LRC lines (`[mm:ss.xx]`) automatically highlight the active line in glowing Accent color and auto-scroll as the track progresses.
- **Interactive Seek**: Tap any lyric line to instantly jump playback to that timestamp.

### 3. 📂 Storage Folder Browser & Playlists Management
- **Folder Browser (`BrowseScreen`)**: Navigate your device folders and local storage directories directly from within the app.
- **Multiple Playlists (`PlaylistsPane`)**: Create, manage, and organize custom playlists with ease.
- **Drag-Down Gesture (`DragDownToClose`)**: Smooth drag-down gesture to dismiss the Now Playing screen effortlessly.

### 4. 🎨 Warm Dark UI / Custom Design System
- **Aesthetics**: Warm vintage dark theme (`#100E0E` background, `#1A1616` card surfaces, and `#D5333B` Accent Crimson).
- **Typography & Shapes**: Square Material 3 shape theme with custom Poppins typography.
- **Layouts & Visualizers**: Seamless toggle between List and Grid views with locked **1:1 square aspect ratio** album art covers, reactive equalizer spectrum bars, and precision seekbar.

### 5. ⚡ Deep System Integration
- **Foreground Service**: Persistent playback control with `MediaSession` integration and rich media notifications.
- **File Manager Integration**: Open and stream audio files directly from any Android file manager via standard `ACTION_VIEW` intents.
- **Customization**: Sleep timer, metadata editor, recent execution history, and custom accent theme palette selector.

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

## 🛡️ Security & Production Readiness

- **R8 / ProGuard Obfuscation**: Strict keep rules (`app/proguard-rules.pro`) protecting native JNI bindings (`NativePlayer`) and data models.
- **Release Signing**: Secure signing configuration supporting `keystore.properties`.

---

## 📄 License

Meowcenzo is open-source software released under the [MIT License](LICENSE).
