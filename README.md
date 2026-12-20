# Meowcenzo // Hi-Fi Offline Audio Player

Meowcenzo is a high-performance, zero-latency offline audio player built for Android using **Jetpack Compose (Material 3)**, a high-performance **Rust Symphonia** audio decoding engine, and **Android AAudio** low-latency output.

## 📱 App Screenshots

<p align="center">
  <img src="screenshots/library_screen.png" width="200" alt="Library Screen" />
  &nbsp;&nbsp;
  <img src="screenshots/now_playing_screen.png" width="200" alt="Now Playing & Lyrics" />
  &nbsp;&nbsp;
  <img src="screenshots/playlist_screen.png" width="200" alt="Playlist Screen" />
  &nbsp;&nbsp;
  <img src="screenshots/settings_screen.png" width="200" alt="Settings & About" />
</p>

## Features

- **Hi-Fi Audio Support**: FLAC, ALAC, WAV, AIFF (Lossless 24-bit/96kHz) + M4A, AAC, MP3, OGG, OPUS.
- **Embedded & Synchronized Lyrics**: Automatic extraction of embedded ID3 USLT / Vorbis / MP4 `©lyr` lyrics and sidecar `.lrc` / `.txt` files with real-time active line highlighting and tap-to-seek.
- **Rust Audio Core**: Powered by Symphonia native audio decoding pipeline for lightning-fast playback and zero UI jank.
- **Cyberpunk / Audiophile UI**: OLED dark theme aesthetic with custom responsive grid/list library views, animated album art, equalizer visualizer, sleep timer, and custom accent themes.
- **System Integration**: Foreground media playback service with `MediaSession` and full notification media controls.

## Security & Production Readiness

- **R8 / ProGuard Code Shrinking**: Configured with strict keep rules (`app/proguard-rules.pro`) to protect native JNI bindings (`NativePlayer`) and data models.
- **Secure Signing**: Release builds are fully configured for secure signing using local keystores.

## License

MIT License - see [LICENSE](LICENSE) for details.
