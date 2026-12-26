package com.meowcenzo

object NativePlayer {
    init {
        System.loadLibrary("music_core")
    }

    external fun init()
    external fun setEqualizer(enabled: Boolean, gains: String)
    external fun setFadeMs(ms: Int)
    external fun setGainMode(mode: Int)

    @Volatile
    private var initialized = false

    @Synchronized
    fun ensureInit() {
        if (!initialized) {
            this.init()
            initialized = true
        }
    }
    external fun setPlaylist(playlist: String): Boolean
    external fun playIndex(index: Int, offsetMs: Long): Boolean
    external fun playFile(path: String): Boolean
    external fun pause()
    external fun resume()
    external fun stop()
    external fun seekTo(positionMs: Long)
    external fun next()
    external fun previous()
    external fun setShuffle(enabled: Boolean)
    external fun setRepeatMode(mode: Int)
    external fun getPositionMs(): Long
    external fun getDurationMs(): Long
    external fun isPlaying(): Boolean
    external fun isActive(): Boolean
    external fun getCurrentIndex(): Int
    external fun getCurrentPath(): String?
    external fun getLastError(): String?
    external fun getNativeLog(): String
    external fun clearNativeLog()
}