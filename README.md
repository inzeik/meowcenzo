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
    PS[PlaybackService] -->|MediaSession & Notif| MS[Android Media System]
```

---

## ✨ Core Features & Capabilities

### 1. 🎵 Lossless Hi-Fi Audio Engine
- **Formats Supported**: FLAC, ALAC, WAV, AIFF (Lossless 24-bit / 96kHz) + M4A, AAC, MP3, OGG, OPUS.
- **Decoding**: Powered by the Rust **Symphonia** audio decoding pipeline for lightning-fast scanning and zero CPU overhead.
- **Output**: Direct hardware acceleration via Android **AAudio** low-latency driver.

### 2. 📜 Real-Time Synchronized & Embedded Lyrics
- **Automatic Extraction**: Reads embedded lyrics directly from audio files (ID3v2 `USLT`/`SYLT` frames, Vorbis comment `LYRICS=`, MP4 `©lyr` atoms) and sidecar `.lrc` / `.txt` files.
- **Auto-Sync & Highlighting**: Synchronized LRC lines (`[mm:ss.xx]`) automatically highlight the active line in glowing Accent color and auto-scroll as the track progresses.
- **Interactive Seek**: Tap any lyric line to instantly jump playback to that timestamp.

### 3. 🎨 OLED Cyberpunk UI / UX Design
- **Aesthetics**: Premium OLED dark theme (`#070709` background, `#121216` card surfaces, and vibrant crimson accent `#FF2A4D`).
- **Layouts**: Seamless toggle between List and Grid views with locked **1:1 square aspect ratio** album art covers.
- **Visualizers**: Real-time reactive equalizer spectrum bars and precision seekbar with laser red dot interaction.

### 4. ⚡ Deep System Integration
- **Foreground Service**: Persistent playback control with `MediaSession` integration and rich media notifications.
- **File Manager Integration**: Open and stream audio files directly from any Android file manager via standard `ACTION_VIEW` intents.
- **Customization**: Sleep timer, metadata editor, recent execution history, and custom accent theme palette selector (Crimson, Cyan, Lime, Violet).

---

## 🎨 Color Palette & Design System

| Element | Hex Code | Usage |
| :--- | :--- | :--- |
| **Background Top** | `#0A0A0D` | Base canvas gradient start |
| **Background Bottom** | `#070709` | Deep OLED backdrop |
| **Surface Card** | `#121216` | Tech container cards |
| **Border Color** | `14FFFFFF` | Crisp futuristic borders |
| **Accent Crimson** | `#FF2A4D` | Active state, progress, & brand highlight |
| **Text Primary** | `#F5F5F7` | High-legibility headers & track titles |
| **Text Secondary** | `#9A9AA6` | Subtitles, artists, & albums |

---

## 🛡️ Security & Production Readiness

- **R8 / ProGuard Obfuscation**: Strict keep rules (`app/proguard-rules.pro`) protecting native JNI bindings (`NativePlayer`) and data models.
- **Release Signing**: Secure signing configuration supporting `keystore.properties`.

---

## 📄 License

Meowcenzo is open-source software released under the [MIT License](LICENSE).
