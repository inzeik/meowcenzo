# Changelog

All notable changes to Meowcenzo will be documented in this file.

## [1.0.0] - 2026-12-22

### Added
- **Audio Engine:**
  - Integrated Rust Symphonia decoder core with support for FLAC, ALAC, WAV, AIFF, MP3, AAC, Vorbis, and Opus.
  - Native 10-band equalizer with custom presets applied directly in the Rust audio DSP engine.
  - Gapless playback between tracks with matching sample rates.
  - True bit-depth and sample-rate detection for ALAC and lossless files.
  - Low-latency output through Android AAudio.
- **Library & Playlists:**
  - Category views for Songs, Albums, Artists, and Folders with sorting and instant search.
  - Lossless audio quick-filter.
  - Custom playlist management (create, rename, delete, add/remove tracks).
  - Favourites and Recently Played tracks.
  - Interactive playback queue with drag-to-reorder and swipe-to-remove.
  - Automatic session state persistence and position resume.
- **Synced Lyrics:**
  - Embedded lyrics parsing (ID3, Vorbis comments, MP4) and external `.lrc` / `.txt` file support.
  - Real-time synced lyric line highlighting with tap-to-seek navigation.
- **UI & Design:**
  - Jetpack Compose Material 3 dark theme with dynamic album art color extraction.
  - Monospace typography and clean interface design system.
  - Customizable mini player (Card, Bar, and Minimal modes) with optional seek slider.
  - Swipe-down gesture to dismiss full Now Playing screen.
- **System & Legal:**
  - Android MediaSession and lock screen notification controls.
  - Sleep timer and audio metadata editor.
  - In-app Terms & Privacy screen.
