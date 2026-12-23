package com.meowcenzo.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class TrackOverride(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null
)

class Preferences(context: Context) {
    private val prefs = context.getSharedPreferences("meowcenzo_prefs", Context.MODE_PRIVATE)

    /** Version of the terms the user accepted; 0 means none yet. */
    var acceptedTermsVersion: Int
        get() = prefs.getInt("terms_version", 0)
        set(value) = prefs.edit().putInt("terms_version", value).apply()

    var onboardingCompleted: Boolean
        get() = prefs.getBoolean("onboarding_completed", false)
        set(value) = prefs.edit().putBoolean("onboarding_completed", value).apply()

    var shuffle: Boolean
        get() = prefs.getBoolean("shuffle", false)
        set(value) = prefs.edit().putBoolean("shuffle", value).apply()

    var repeatMode: Int
        get() = prefs.getInt("repeat_mode", 0)
        set(value) = prefs.edit().putInt("repeat_mode", value).apply()

    var lastTrackPath: String?
        get() = prefs.getString("last_track_path", null)
        set(value) = prefs.edit().putString("last_track_path", value).apply()

    var lastPositionMs: Long
        get() = prefs.getLong("last_position_ms", 0L)
        set(value) = prefs.edit().putLong("last_position_ms", value).apply()

    var queuePaths: List<String>
        get() = prefs.getString("queue_paths", "").orEmpty().split("\n").filter { it.isNotBlank() }
        set(value) = prefs.edit().putString("queue_paths", value.joinToString("\n")).apply()

    fun loadPlaylists(): Map<String, List<String>> {
        val raw = prefs.getString("playlists_json", null)
            ?: return loadPlaylist().map { it.path }
                .let { if (it.isEmpty()) emptyMap() else mapOf("My Playlist" to it) }
        return try {
            val root = org.json.JSONObject(raw)
            root.keys().asSequence().associateWith { name ->
                val arr = root.getJSONArray(name)
                List(arr.length()) { arr.getString(it) }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun savePlaylists(lists: Map<String, List<String>>) {
        val root = org.json.JSONObject()
        lists.forEach { (name, paths) -> root.put(name, org.json.JSONArray(paths)) }
        prefs.edit().putString("playlists_json", root.toString()).apply()
    }

    var likedPaths: Set<String>
        get() = prefs.getStringSet("liked_paths", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("liked_paths", value).apply()

    var recentPaths: List<String>
        get() {
            val raw = prefs.getString("recent_paths", "") ?: ""
            return if (raw.isBlank()) emptyList() else raw.split("\n").filter { it.isNotBlank() }
        }
        set(value) = prefs.edit().putString("recent_paths", value.take(12).joinToString("\n")).apply()

    var playbackSpeed: Float
        get() = prefs.getFloat("playback_speed", 1.0f)
        set(value) = prefs.edit().putFloat("playback_speed", value).apply()

    var accentIndex: Int
        get() = prefs.getInt("accent_index", 0)
        set(value) = prefs.edit().putInt("accent_index", value).apply()

    var sleepTimerMinutes: Int
        get() = prefs.getInt("sleep_timer_minutes", 0)
        set(value) = prefs.edit().putInt("sleep_timer_minutes", value).apply()

    fun flag(key: String, default: Boolean) = prefs.getBoolean(key, default)
    fun text(key: String, default: String) = prefs.getString(key, default) ?: default
    fun put(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()

    var losslessOnly: Boolean
        get() = prefs.getBoolean("lossless_only", false)
        set(value) = prefs.edit().putBoolean("lossless_only", value).apply()

    var sortMode: Int
        get() = prefs.getInt("sort_mode", 0)
        set(value) = prefs.edit().putInt("sort_mode", value).apply()

    var viewMode: Int
        get() = prefs.getInt("view_mode", 0) // 0 = LIST, 1 = GRID
        set(value) = prefs.edit().putInt("view_mode", value).apply()

    /** Folders whose songs are hidden from the library. */
    var excludedFolders: Set<String>
        get() = prefs.getStringSet("excluded_folders", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("excluded_folders", value).apply()

    /** Songs shorter than this are hidden (0 = show everything). */
    var minDurationSec: Int
        get() = prefs.getInt("min_duration_sec", 0)
        set(value) = prefs.edit().putInt("min_duration_sec", value).apply()

    /** Play count and last played time for every song. */
    fun loadPlayStats(): Map<String, Pair<Int, Long>> {
        val raw = prefs.getString("play_stats_json", null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            root.keys().asSequence().associateWith { key ->
                val o = root.getJSONObject(key)
                o.getInt("c") to o.getLong("t")
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun recordPlay(path: String) {
        val stats = loadPlayStats().toMutableMap()
        stats[path] = ((stats[path]?.first ?: 0) + 1) to System.currentTimeMillis()
        val root = JSONObject()
        stats.forEach { (p, v) -> root.put(p, JSONObject().put("c", v.first).put("t", v.second)) }
        prefs.edit().putString("play_stats_json", root.toString()).apply()
    }

    fun addRecent(path: String) {
        recordPlay(path)
        val current = recentPaths.toMutableList()
        current.remove(path)
        current.add(0, path)
        recentPaths = current.take(12)
    }

    fun saveMetaOverrides(overrides: Map<String, TrackOverride>) {
        val root = JSONObject()
        for ((path, ov) in overrides) {
            val obj = JSONObject()
            if (ov.title != null) obj.put("title", ov.title)
            if (ov.artist != null) obj.put("artist", ov.artist)
            if (ov.album != null) obj.put("album", ov.album)
            root.put(path, obj)
        }
        prefs.edit().putString("meta_overrides_json", root.toString()).apply()
    }

    fun loadMetaOverrides(): Map<String, TrackOverride> {
        val raw = prefs.getString("meta_overrides_json", null) ?: return emptyMap()
        val map = mutableMapOf<String, TrackOverride>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                map[k] = TrackOverride(
                    title = obj.optString("title").takeIf { it.isNotEmpty() },
                    artist = obj.optString("artist").takeIf { it.isNotEmpty() },
                    album = obj.optString("album").takeIf { it.isNotEmpty() }
                )
            }
        } catch (_: Exception) {
        }
        return map
    }

    fun saveCoverOverrides(covers: Map<String, String>) {
        val root = JSONObject()
        for ((path, coverPath) in covers) {
            root.put(path, coverPath)
        }
        prefs.edit().putString("cover_overrides_json", root.toString()).apply()
    }

    fun loadCoverOverrides(): Map<String, String> {
        val raw = prefs.getString("cover_overrides_json", null) ?: return emptyMap()
        val map = mutableMapOf<String, String>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = root.optString(k)
                if (v.isNotBlank()) map[k] = v
            }
        } catch (_: Exception) {
        }
        return map
    }

    // ---------- Lyrics overrides per track path ----------
    fun saveLyricsOverrides(map: Map<String, String>) {
        val root = JSONObject()
        for ((path, text) in map) {
            root.put(path, text)
        }
        prefs.edit().putString("lyrics_overrides_json", root.toString()).apply()
    }

    fun loadLyricsOverrides(): Map<String, String> {
        val raw = prefs.getString("lyrics_overrides_json", null) ?: return emptyMap()
        val map = mutableMapOf<String, String>()
        try {
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = root.optString(k)
                if (v.isNotBlank()) map[k] = v
            }
        } catch (_: Exception) {
        }
        return map
    }

    fun savePlaylist(tracks: List<Track>) {
        val arr = JSONArray()
        for (t in tracks) {
            val obj = JSONObject()
            obj.put("id", t.id)
            obj.put("path", t.path)
            obj.put("fileName", t.fileName)
            obj.put("title", t.title)
            obj.put("artist", t.artist)
            obj.put("album", t.album)
            obj.put("durationMs", t.durationMs)
            obj.put("codecInfo", t.codecInfo)
            obj.put("customCoverPath", t.customCoverPath ?: "")
            arr.put(obj)
        }
        prefs.edit().putString("playlist_json", arr.toString()).apply()
    }

    fun loadPlaylist(): List<Track> {
        val raw = prefs.getString("playlist_json", null) ?: return emptyList()
        val result = mutableListOf<Track>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val path = obj.optString("path")
                if (path.isBlank()) continue
                result.add(
                    Track(
                        id = obj.optLong("id", 0L),
                        path = path,
                        fileName = obj.optString("fileName"),
                        title = obj.optString("title"),
                        artist = obj.optString("artist"),
                        album = obj.optString("album"),
                        durationMs = obj.optLong("durationMs", 0L),
                        codecInfo = obj.optString("codecInfo"),
                        customCoverPath = obj.optString("customCoverPath").takeIf { it.isNotBlank() }
                    )
                )
            }
        } catch (_: Exception) {
        }
        return result
    }
}