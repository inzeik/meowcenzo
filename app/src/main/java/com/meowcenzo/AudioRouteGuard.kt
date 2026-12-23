package com.meowcenzo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.meowcenzo.data.Preferences
import kotlin.math.abs

class AudioRouteGuard(private val context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val prefs = Preferences(context)
    private val handler = Handler(Looper.getMainLooper())

    private val enabled get() = prefs.flag("route_guard", true)

    
    private var pausedByRoute = false
    private var pausedPath: String? = null
    private var pausedPosition = 0L
    private var pausedAt = 0L

    
    private var hasFocus = false
    private var pausedByFocus = false
    private var focusRequest: AudioFocusRequest? = null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            if (intent?.action != AudioManager.ACTION_AUDIO_BECOMING_NOISY || !enabled) return
            if (NativePlayer.isPlaying()) {
                NativePlayer.pause()
                pausedByRoute = true
                pausedPath = NativePlayer.getCurrentPath()
                pausedPosition = NativePlayer.getPositionMs()
                pausedAt = SystemClock.elapsedRealtime()
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (!enabled || !pausedByRoute) return
            if (addedDevices.none { it.isSink && it.type in HEADSET_TYPES }) return
            pausedByRoute = false

            
            val recent = SystemClock.elapsedRealtime() - pausedAt < RESUME_WINDOW_MS
            val untouched = NativePlayer.getCurrentPath() == pausedPath &&
                    abs(NativePlayer.getPositionMs() - pausedPosition) < 2000L
            if (recent && untouched && !NativePlayer.isPlaying()) NativePlayer.resume()
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                
                hasFocus = false
                pausedByFocus = false
                if (NativePlayer.isPlaying()) NativePlayer.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                
                if (NativePlayer.isPlaying()) {
                    NativePlayer.pause()
                    pausedByFocus = true
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                if (pausedByFocus) {
                    pausedByFocus = false
                    NativePlayer.resume()
                }
            }
            
        }
    }

    fun start() {
        ContextCompat.registerReceiver(
            context, noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        audio.registerAudioDeviceCallback(deviceCallback, handler)
    }

    
    fun ensureFocus() {
        if (hasFocus || !NativePlayer.isPlaying()) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusListener, handler)
            .build()
        focusRequest = request
        hasFocus = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    fun stop() {
        runCatching { context.unregisterReceiver(noisyReceiver) }
        audio.unregisterAudioDeviceCallback(deviceCallback)
        focusRequest?.let { audio.abandonAudioFocusRequest(it) }
        focusRequest = null
        hasFocus = false
    }

    private companion object {
        const val RESUME_WINDOW_MS = 10 * 60 * 1000L

        
        val HEADSET_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            26 
        )
    }
}