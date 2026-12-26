package com.meowcenzo.viewmodel

import android.app.Application
import kotlinx.coroutines.Job
import android.provider.MediaStore
import android.os.Looper
import android.os.Handler
import android.database.ContentObserver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.meowcenzo.NativePlayer
import com.meowcenzo.PlaybackService
import com.meowcenzo.data.LyricsExtractor
import com.meowcenzo.data.ParsedLyrics
import com.meowcenzo.data.Preferences
import com.meowcenzo.data.Track
import com.meowcenzo.data.TrackOverride
import com.meowcenzo.data.readTrackMetadata
import com.meowcenzo.data.scanAudioFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = Preferences(application)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var metaOverrides: MutableMap<String, TrackOverride> =
        prefs.loadMetaOverrides().toMutableMap()
    private var coverOverrides: MutableMap<String, String> =
        prefs.loadCoverOverrides().toMutableMap()
    private var lyricsOverrides: MutableMap<String, String> =
        prefs.loadLyricsOverrides().toMutableMap()

    var allTracks by mutableStateOf<List<Track>>(emptyList())
    var playlistTracks by mutableStateOf<List<Track>>(prefs.loadPlaylist())
    var recentTracks by mutableStateOf<List<Track>>(emptyList())
    var activeQueue by mutableStateOf<List<Track>>(emptyList())

    var searchQuery by mutableStateOf("")
    var showSearch by mutableStateOf(false)
    var showSettings by mutableStateOf(false)
    var showBrowse by mutableStateOf(false)

    // Fades and volume levelling
    var fadeSec by mutableIntStateOf(prefs.text("fade_sec", "0").toIntOrNull() ?: 0)
        private set
    var gainMode by mutableIntStateOf(prefs.text("gain_mode", "0").toIntOrNull() ?: 0)
        private set

    fun cycleFade() {
        fadeSec = when (fadeSec) { 0 -> 2; 2 -> 4; 4 -> 6; 6 -> 10; else -> 0 }
        prefs.put("fade_sec", fadeSec.toString())
        applyLevelling()
    }

    fun cycleGainMode() {
        gainMode = (gainMode + 1) % 3
        prefs.put("gain_mode", gainMode.toString())
        applyLevelling()
    }

    private fun applyLevelling() {
        runCatching {
            NativePlayer.setFadeMs(fadeSec * 1000)
            NativePlayer.setGainMode(gainMode)
        }
    }

    // Multi-select
    val selectedPaths = mutableStateListOf<String>()
    val selecting: Boolean get() = selectedPaths.isNotEmpty()

    fun toggleSelected(path: String) {
        if (path in selectedPaths) selectedPaths.remove(path) else selectedPaths.add(path)
    }

    fun clearSelection() = selectedPaths.clear()

    fun selectAllVisible() {
        selectedPaths.clear()
        selectedPaths.addAll(filteredTracks.map { it.path })
    }

    fun selectedTracks(): List<Track> = allTracks.filter { it.path in selectedPaths }

    // "Go to album / artist" opens Browse already inside that group.
    var browseTab by mutableIntStateOf(0)
    var browseKey by mutableStateOf<String?>(null)

    fun openBrowse(tab: Int, key: String) {
        browseTab = tab
        browseKey = key
        showBrowse = true
    }

    // Queue and playlist helpers for several songs at once
    fun addToQueue(tracks: List<Track>) {
        if (currentTrack == null || activeQueue.isEmpty()) {
            playTrackAt(0, tracks)
            return
        }
        val current = currentTrack?.path
        val extra = tracks.filter { it.path != current }
        updateQueue(activeQueue.filter { q -> extra.none { it.path == q.path } } + extra)
        showToast("ADDED TO QUEUE")
    }

    fun playNextMany(tracks: List<Track>) {
        if (currentTrack == null || activeQueue.isEmpty()) {
            playTrackAt(0, tracks)
            return
        }
        val current = currentTrack?.path
        val extra = tracks.filter { it.path != current }
        val rest = activeQueue.filter { q -> extra.none { it.path == q.path } }.toMutableList()
        rest.addAll(rest.indexOfFirst { it.path == current } + 1, extra)
        updateQueue(rest)
        showToast("PLAYS NEXT")
    }

    fun addManyTo(name: String, paths: List<String>) {
        val current = playlists[name] ?: return
        updatePlaylists(playlists + (name to (current + paths.filter { it !in current })))
        showToast("ADDED ${paths.size} TO ${name.uppercase()}")
    }

    // Undo messages
    var undoMessage by mutableStateOf<String?>(null)
        private set
    private var undoAction: (() -> Unit)? = null
    private var undoJob: Job? = null

    fun showUndo(message: String, action: () -> Unit) {
        undoAction = action
        undoMessage = message
        undoJob?.cancel()
        undoJob = scope.launch {
            delay(5000)
            undoMessage = null
            undoAction = null
        }
    }

    fun performUndo() {
        undoJob?.cancel()
        undoAction?.invoke()
        undoAction = null
        undoMessage = null
    }
    var showDebugLog by mutableStateOf(false)
    var routeGuard by mutableStateOf(prefs.flag("route_guard", true))
        private set

    fun toggleRouteGuard() {
        routeGuard = !routeGuard
        prefs.put("route_guard", routeGuard)
    }

    
    var excludedFolders by mutableStateOf(prefs.excludedFolders)
        private set
    var minDurationSec by mutableStateOf(prefs.minDurationSec)
        private set
    private var scannedTracks: List<Track> = emptyList()

    
    var libraryFolders by mutableStateOf<List<Pair<String, Int>>>(emptyList())
        private set

    private fun applyFilters() {
        libraryFolders = scannedTracks.groupBy { File(it.path).parent.orEmpty() }
            .map { it.key to it.value.size }
            .sortedBy { it.first.lowercase() }
        allTracks = scannedTracks.filter { t ->
            (minDurationSec == 0 || t.durationMs <= 0L || t.durationMs >= minDurationSec * 1000L) &&
                    excludedFolders.none { t.path.startsWith("$it/") }
        }
        rebuildRecent()
    }

    fun toggleFolder(folder: String) {
        excludedFolders = if (folder in excludedFolders) excludedFolders - folder else excludedFolders + folder
        prefs.excludedFolders = excludedFolders
        applyFilters()
    }

    fun cycleMinDuration() {
        minDurationSec = when (minDurationSec) { 0 -> 30; 30 -> 60; else -> 0 }
        prefs.minDurationSec = minDurationSec
        applyFilters()
    }

    
    private var rescanJob: Job? = null
    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            rescanJob?.cancel()
            rescanJob = scope.launch {
                delay(3000)
                while (isScanning) delay(1000)
                scanLibrary()
            }
        }
    }

    init {
        getApplication<Application>().contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, mediaObserver
        )
    }

    
    val smartListNames = listOf("RECENTLY ADDED", "MOST PLAYED", "NOT PLAYED IN 30 DAYS", "NEVER PLAYED")

    fun smartTracks(name: String): List<Track> {
        val stats = prefs.loadPlayStats()
        val monthAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        fun plays(t: Track) = stats[t.path]?.first ?: 0
        fun last(t: Track) = stats[t.path]?.second ?: 0L
        return when (name.uppercase()) {
            "RECENTLY ADDED" -> allTracks.sortedByDescending { File(it.path).lastModified() }.take(50)
            "MOST PLAYED" -> allTracks.filter { plays(it) > 0 }.sortedByDescending { plays(it) }.take(50)
            "NOT PLAYED IN 30 DAYS" -> allTracks.filter { last(it) in 1 until monthAgo }.sortedBy { last(it) }
            else -> allTracks.filter { plays(it) == 0 }
        }
    }
    var showQueue by mutableStateOf(false)
    var showEqualizer by mutableStateOf(false)

    
    var dynamicColor by mutableStateOf(prefs.flag("dynamic_color", true))
        private set
    var miniStyle by mutableStateOf(prefs.text("mini_style", "CARD"))
        private set
    var miniArtwork by mutableStateOf(prefs.flag("mini_art", true))
        private set
    var miniBar by mutableStateOf(prefs.text("mini_bar", "SLIDER"))
        private set
    var miniPrevious by mutableStateOf(prefs.flag("mini_previous", false))
        private set

    fun toggleDynamicColor() { dynamicColor = !dynamicColor; prefs.put("dynamic_color", dynamicColor) }
    fun cycleMiniStyle() {
        miniStyle = when (miniStyle) { "CARD" -> "BAR"; "BAR" -> "MINIMAL"; else -> "CARD" }
        prefs.put("mini_style", miniStyle)
    }
    fun toggleMiniArtwork() { miniArtwork = !miniArtwork; prefs.put("mini_art", miniArtwork) }
    fun cycleMiniBar() {
        miniBar = when (miniBar) { "SLIDER" -> "LINE"; "LINE" -> "OFF"; else -> "SLIDER" }
        prefs.put("mini_bar", miniBar)
    }
    fun toggleMiniPrevious() { miniPrevious = !miniPrevious; prefs.put("mini_previous", miniPrevious) }

    
    var eqEnabled by mutableStateOf(prefs.flag("eq_on", false))
        private set
    var eqGains by mutableStateOf(
        prefs.text("eq_gains", "").split(",").mapNotNull { it.toFloatOrNull() }
            .takeIf { it.size == 10 } ?: List(10) { 0f }
    )
        private set

    fun setEqualizer(enabled: Boolean = eqEnabled, gains: List<Float> = eqGains) {
        eqEnabled = enabled
        eqGains = gains
        prefs.put("eq_on", enabled)
        prefs.put("eq_gains", gains.joinToString(","))
        applyEqualizer()
    }

    private fun applyEqualizer() {
        
        runCatching { NativePlayer.setEqualizer(eqEnabled, eqGains.joinToString(",")) }
            .onFailure { showToast("REBUILD THE AUDIO ENGINE") }
    }

    
    private fun updateQueue(queue: List<Track>) {
        com.meowcenzo.PlayerWidget.setQueue(getApplication(), queue)
        activeQueue = queue
        NativePlayer.setPlaylist(queue.joinToString("\n") { it.path })
        currentIndex = queue.indexOfFirst { it.path == currentTrack?.path }
        prefs.queuePaths = queue.map { it.path }
    }

    fun moveInQueue(from: Int, to: Int) {
        if (from !in activeQueue.indices || to !in activeQueue.indices) return
        updateQueue(activeQueue.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun removeFromQueue(track: Track) {
        if (track.path == currentTrack?.path) return
        val before = activeQueue
        updateQueue(activeQueue.filter { it.path != track.path })
        showUndo("REMOVED FROM QUEUE") { updateQueue(before) }
    }

    fun playNext(track: Track) {
        if (track.path == currentTrack?.path) return
        val rest = activeQueue.filter { it.path != track.path }.toMutableList()
        rest.add(rest.indexOfFirst { it.path == currentTrack?.path } + 1, track)
        updateQueue(rest)
        showToast("PLAYS NEXT")
    }
    var playlists by mutableStateOf(prefs.loadPlaylists())
        private set

    private fun updatePlaylists(lists: Map<String, List<String>>) {
        playlists = lists
        prefs.savePlaylists(lists)
    }

    fun createPlaylist(name: String) {
        val n = name.trim()
        if (n.isNotEmpty() && n !in playlists) updatePlaylists(playlists + (n to emptyList()))
    }

    fun renamePlaylist(old: String, new: String): Boolean {
        val n = new.trim()
        if (n.isEmpty() || n in playlists) return false
        updatePlaylists(playlists.entries.associate { (if (it.key == old) n else it.key) to it.value })
        return true
    }

    fun deletePlaylist(name: String) {
        val old = playlists[name] ?: return
        updatePlaylists(playlists - name)
        showUndo("PLAYLIST DELETED") { updatePlaylists(playlists + (name to old)) }
    }

    fun addTo(name: String, path: String) {
        val current = playlists[name] ?: return
        if (path !in current) updatePlaylists(playlists + (name to current + path))
        showToast("ADDED TO ${name.uppercase()}")
    }

    fun removeFrom(name: String, path: String) {
        val current = playlists[name] ?: return
        updatePlaylists(playlists + (name to current - path))
        showUndo("REMOVED FROM ${name.uppercase()}") { updatePlaylists(playlists + (name to current)) }
    }
    var isScanning by mutableStateOf(false)

    var currentIndex by mutableIntStateOf(-1)
    var currentTrack by mutableStateOf<Track?>(null)
    var isPlaying by mutableStateOf(false)
    var isActive by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var seekDragMs by mutableStateOf<Float?>(null)

    var shuffle by mutableStateOf(prefs.shuffle)
    var repeatMode by mutableIntStateOf(prefs.repeatMode)
    var nowPlayingExpanded by mutableStateOf(false)
    var selectedTab by mutableIntStateOf(0)

    var likedPaths by mutableStateOf(prefs.likedPaths)
    var losslessOnly by mutableStateOf(prefs.losslessOnly)
    var playbackSpeed by mutableStateOf(prefs.playbackSpeed)
    var accentIndex by mutableIntStateOf(prefs.accentIndex)

    var sortMode by mutableIntStateOf(prefs.sortMode)
    var viewMode by mutableIntStateOf(prefs.viewMode)

    var sleepTimerMinutes by mutableIntStateOf(prefs.sleepTimerMinutes)
    var sleepRemainingSec by mutableIntStateOf(0)
    var sleepEndTimeMs by mutableLongStateOf(0L)
    var isSleepTimerActive by mutableStateOf(false)

    var toastMessage by mutableStateOf<String?>(null)

    var parsedLyrics by mutableStateOf<ParsedLyrics?>(null)
    var showLyrics by mutableStateOf(false)

    val playlistCount: Int
        get() = playlistTracks.size

    val favoriteTracks: List<Track>
        get() = allTracks.filter { likedPaths.contains(it.path) }

    val totalDurationMs: Long
        get() = allTracks.sumOf { it.durationMs }

    val sortLabel: String
        get() = when (sortMode) {
            0 -> "TITLE A-Z"
            1 -> "TITLE Z-A"
            2 -> "ARTIST A-Z"
            3 -> "DURATION"
            4 -> "FORMAT"
            else -> "DEFAULT"
        }

    val viewLabel: String
        get() = if (viewMode == 1) "GRID" else "LIST"

    val filteredTracks: List<Track>
        get() {
            var list = allTracks
            if (losslessOnly) {
                list = list.filter { isLossless(it) }
            }
            if (searchQuery.isNotBlank()) {
                val q = searchQuery.trim().lowercase()
                list = list.filter {
                    it.title.lowercase().contains(q) ||
                            it.artist.lowercase().contains(q) ||
                            it.album.lowercase().contains(q) ||
                            it.fileName.lowercase().contains(q)
                }
            }
            return when (sortMode) {
                0 -> list.sortedBy { it.title.lowercase() }
                1 -> list.sortedByDescending { it.title.lowercase() }
                2 -> list.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
                3 -> list.sortedBy { it.durationMs }
                4 -> list.sortedBy { it.codecInfo.lowercase() }
                else -> list
            }
        }

    
    private fun isLossless(track: Track): Boolean =
        track.fileName.substringAfterLast('.', "").lowercase() in
                setOf("flac", "wav", "aiff", "aif", "alac") ||
                track.codecInfo.contains("ALAC", ignoreCase = true)

    init {
        NativePlayer.setShuffle(shuffle)
        NativePlayer.setRepeatMode(repeatMode)
        applyEqualizer()
        applyLevelling()
        rebuildRecent()
        scanLibrary()
        startPolling()
    }

    private fun applyOverrides(track: Track): Track {
        val ov = metaOverrides[track.path]
        val cover = coverOverrides[track.path]
        return track.copy(
            title = ov?.title ?: track.title,
            artist = ov?.artist ?: track.artist,
            album = ov?.album ?: track.album,
            customCoverPath = cover ?: track.customCoverPath
        )
    }

    private fun refreshListsWithOverrides() {
        val updatedAll = allTracks.map { applyOverrides(it) }
        allTracks = updatedAll

        val updatedPlaylist = playlistTracks.map { applyOverrides(it) }
        playlistTracks = updatedPlaylist
        prefs.savePlaylist(updatedPlaylist)

        val updatedQueue = activeQueue.map { applyOverrides(it) }
        activeQueue = updatedQueue

        currentTrack?.let { ct ->
            currentTrack = applyOverrides(ct)
        }
        rebuildRecent()
    }

    fun scanLibrary() {
        if (isScanning) return
        isScanning = true
        scope.launch {
            val tracks = withContext(Dispatchers.IO) {
                scanAudioFiles(getApplication())
            }.map { applyOverrides(it) }
            scannedTracks = tracks
            applyFilters()
            restoreSession()
            isScanning = false
        }
    }

    
    private fun restoreSession() {
        if (currentTrack != null || NativePlayer.isActive()) return
        val path = prefs.lastTrackPath ?: return
        val byPath = allTracks.associateBy { it.path }
        val track = byPath[path] ?: return
        val queue = prefs.queuePaths.mapNotNull { byPath[it] }
            .takeIf { q -> q.any { it.path == path } } ?: allTracks

        activeQueue = queue
        NativePlayer.setPlaylist(queue.joinToString("\n") { it.path })
        currentIndex = queue.indexOfFirst { it.path == path }
        currentTrack = track
        durationMs = track.durationMs
        positionMs = prefs.lastPositionMs.coerceIn(0L, track.durationMs.coerceAtLeast(0L))
        loadLyricsFor(path)
    }

    private fun rebuildRecent() {
        val byPath = allTracks.associateBy { it.path }
        val fallback = playlistTracks.associateBy { it.path }
        recentTracks = prefs.recentPaths.mapNotNull { path ->
            byPath[path] ?: fallback[path]
        }.map { applyOverrides(it) }
    }

    
    private fun parseLyricsText(raw: String): ParsedLyrics {
        val lrcLines = LyricsExtractor.parseLrc(raw)
        return if (lrcLines.isNotEmpty() && lrcLines.any { it.timestampMs > 0L }) {
            ParsedLyrics(rawText = raw, lines = lrcLines, isSynced = true)
        } else {
            ParsedLyrics(rawText = raw, lines = LyricsExtractor.parsePlain(raw), isSynced = false)
        }
    }

    fun loadLyricsFor(path: String) {
        scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                val custom = lyricsOverrides[path]
                if (!custom.isNullOrBlank()) {
                    parseLyricsText(custom)
                } else {
                    LyricsExtractor.loadLyrics(path)
                }
            }
            if (currentTrack?.path == path) {
                parsedLyrics = parsed
            }
        }
    }

    fun setCustomLyrics(track: Track?, rawText: String) {
        val path = track?.path ?: return
        if (rawText.isBlank()) {
            lyricsOverrides.remove(path)
            prefs.saveLyricsOverrides(lyricsOverrides)
            if (currentTrack?.path == path) parsedLyrics = null
            showToast("LYRICS REMOVED")
            return
        }
        lyricsOverrides[path] = rawText
        prefs.saveLyricsOverrides(lyricsOverrides)
        if (currentTrack?.path == path) {
            parsedLyrics = parseLyricsText(rawText)
        }
        showToast("LYRICS LOADED")
    }

    fun importLyricsFromUri(track: Track?, uri: Uri) {
        val path = track?.path ?: return
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver
                        .openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                } catch (_: Exception) {
                    null
                }
            }
            if (text.isNullOrBlank()) {
                showToast("CANNOT READ LYRICS FILE")
            } else {
                lyricsOverrides[path] = text
                prefs.saveLyricsOverrides(lyricsOverrides)
                if (currentTrack?.path == path) {
                    parsedLyrics = parseLyricsText(text)
                }
                showToast("LYRICS LOADED")
            }
        }
    }

    
    private fun syncTrackDuration(path: String, realDurationMs: Long) {
        if (realDurationMs <= 0L) return

        var changed = false
        val newAll = allTracks.map { t ->
            if (t.path == path && t.durationMs != realDurationMs) {
                changed = true
                t.copy(durationMs = realDurationMs)
            } else t
        }
        if (changed) allTracks = newAll

        val newQueue = activeQueue.map { t ->
            if (t.path == path && t.durationMs != realDurationMs) {
                t.copy(durationMs = realDurationMs)
            } else t
        }
        if (newQueue != activeQueue) activeQueue = newQueue

        val newRecent = recentTracks.map { t ->
            if (t.path == path && t.durationMs != realDurationMs) {
                t.copy(durationMs = realDurationMs)
            } else t
        }
        if (newRecent != recentTracks) recentTracks = newRecent

        val newPlaylist = playlistTracks.map { t ->
            if (t.path == path && t.durationMs != realDurationMs) {
                t.copy(durationMs = realDurationMs)
            } else t
        }
        if (newPlaylist != playlistTracks) {
            playlistTracks = newPlaylist
            prefs.savePlaylist(newPlaylist)
        }

        currentTrack?.let { ct ->
            if (ct.path == path && ct.durationMs != realDurationMs) {
                currentTrack = ct.copy(durationMs = realDurationMs)
            }
        }
    }

    fun playExternalUri(uri: Uri, mimeType: String? = null) {
        scope.launch {
            val app = getApplication<Application>()
            val resolver = app.contentResolver

            var displayName: String? = null
            try {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) displayName = c.getString(0)
                }
            } catch (_: Exception) {
            }

            val extFromName = displayName?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.isNotBlank() }
            val ext = extFromName ?: when {
                mimeType?.contains("alac", true) == true -> "alac"
                mimeType?.contains("m4a", true) == true -> "m4a"
                mimeType?.contains("mp4", true) == true -> "m4a"
                mimeType?.contains("flac", true) == true -> "flac"
                mimeType?.contains("mpeg", true) == true -> "mp3"
                mimeType?.contains("wav", true) == true -> "wav"
                mimeType?.contains("ogg", true) == true -> "ogg"
                mimeType?.contains("opus", true) == true -> "opus"
                else -> "audio"
            }

            val cacheDir = File(app.cacheDir, "external_audio").apply { mkdirs() }
            val outFile = File(cacheDir, "ext_${System.currentTimeMillis()}.$ext")

            val copied = try {
                resolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                outFile.exists() && outFile.length() > 0L
            } catch (_: Exception) {
                false
            }

            if (!copied) {
                showToast("CANNOT READ EXTERNAL FILE")
                return@launch
            }

            val track = withContext(Dispatchers.IO) {
                readTrackMetadata(outFile)
            }.copy(fileName = displayName ?: outFile.name)

            val existing = allTracks.indexOfFirst { it.path == track.path }
            val updatedAll = if (existing >= 0) {
                allTracks.toMutableList().also { it[existing] = track }
            } else {
                allTracks + track
            }
            allTracks = updatedAll
            rebuildRecent()

            val idx = updatedAll.indexOfFirst { it.path == track.path }
            if (idx >= 0) {
                playTrackAt(idx, updatedAll)
                openNowPlaying()
                showToast("EXTERNAL FILE LOADED")
            }
        }
    }

    fun playTrackAt(index: Int, queue: List<Track>, startMs: Long = 0L) {
        if (queue.isEmpty() || index !in queue.indices) return
        val track = queue[index]
        activeQueue = queue
        
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                NativePlayer.setPlaylist(queue.joinToString("\n") { it.path })
                NativePlayer.playIndex(index, startMs)
            }
            if (ok) {
                currentIndex = index
                currentTrack = track
                isPlaying = true
                isActive = true
                positionMs = startMs
                durationMs = track.durationMs.takeIf { it in 1L..86_400_000L } ?: 0L
                prefs.lastTrackPath = track.path
                prefs.lastPositionMs = startMs
                prefs.queuePaths = queue.map { it.path }
                com.meowcenzo.PlayerWidget.setQueue(getApplication(), queue)
                prefs.addRecent(track.path)
                rebuildRecent()
                loadLyricsFor(track.path)
                startPlaybackService(track)
            } else {
                val reason = withContext(Dispatchers.IO) { NativePlayer.getLastError() }
                showToast("CANNOT PLAY: ${reason?.takeIf { it.isNotBlank() } ?: track.fileName}".uppercase())
            }
        }
    }

    fun togglePlayPause() {
        if (isPlaying) {
            NativePlayer.pause()
            isPlaying = false
            prefs.lastPositionMs = positionMs
        } else if (isActive) {
            NativePlayer.resume()
            isPlaying = true
        } else if (activeQueue.isNotEmpty()) {
            val idx = if (currentIndex in activeQueue.indices) currentIndex else 0
            playTrackAt(idx, activeQueue, positionMs)
        } else if (filteredTracks.isNotEmpty()) {
            playTrackAt(0, filteredTracks)
        } else if (allTracks.isNotEmpty()) {
            playTrackAt(0, allTracks)
        }
    }

    fun next() {
        if (activeQueue.isEmpty() && allTracks.isNotEmpty()) {
            activeQueue = allTracks
            NativePlayer.setPlaylist(allTracks.joinToString("\n") { it.path })
        }
        NativePlayer.next()
    }

    fun previous() {
        if (activeQueue.isEmpty() && allTracks.isNotEmpty()) {
            activeQueue = allTracks
            NativePlayer.setPlaylist(allTracks.joinToString("\n") { it.path })
        }
        NativePlayer.previous()
    }

    fun seekTo(ms: Long) {
        val target = ms.coerceAtLeast(0L)
        positionMs = target
        NativePlayer.seekTo(target)
    }

    fun stop() {
        NativePlayer.stop()
        isPlaying = false
        isActive = false
        positionMs = 0L
        prefs.lastPositionMs = 0L
    }

    fun toggleShuffle() {
        shuffle = !shuffle
        NativePlayer.setShuffle(shuffle)
        prefs.shuffle = shuffle
        showToast("SHUFFLE: ${if (shuffle) "ON" else "OFF"}")
    }

    fun cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3
        NativePlayer.setRepeatMode(repeatMode)
        prefs.repeatMode = repeatMode
        showToast("REPEAT: ${repeatLabel(repeatMode)}")
    }

    private fun repeatLabel(mode: Int): String = when (mode) {
        1 -> "ALL"
        2 -> "ONE"
        else -> "OFF"
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val current = playbackSpeed
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - current) < 0.01f }
        val next = speeds[(idx + 1) % speeds.size]
        playbackSpeed = next
        prefs.playbackSpeed = next
        showToast("SPEED: ${next}X")
    }

    fun selectAccentIndex(index: Int) {
        accentIndex = index
        prefs.accentIndex = index
        showToast("THEME UPDATED")
    }

    fun toggleLosslessOnly() {
        losslessOnly = !losslessOnly
        prefs.losslessOnly = losslessOnly
        showToast(if (losslessOnly) "LOSSLESS FILTER ON" else "ALL FORMATS")
    }

    fun cycleSortMode() {
        sortMode = (sortMode + 1) % 6
        prefs.sortMode = sortMode
        showToast("SORT: $sortLabel")
    }

    fun cycleViewMode() {
        viewMode = (viewMode + 1) % 2
        prefs.viewMode = viewMode
        showToast("VIEW: $viewLabel")
    }

    fun toggleLyrics() {
        showLyrics = !showLyrics
    }

    fun saveTrackMetadata(
        track: Track,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newCoverPath: String?
    ) {
        metaOverrides[track.path] = TrackOverride(
            title = newTitle.ifBlank { track.title },
            artist = newArtist.ifBlank { track.artist },
            album = newAlbum.ifBlank { track.album }
        )
        if (newCoverPath != null) {
            coverOverrides[track.path] = newCoverPath
        } else {
            coverOverrides.remove(track.path)
        }
        prefs.saveMetaOverrides(metaOverrides)
        prefs.saveCoverOverrides(coverOverrides)
        refreshListsWithOverrides()
        showToast("METADATA SAVED")
    }

    fun resetTrackMetadata(track: Track) {
        metaOverrides.remove(track.path)
        coverOverrides.remove(track.path)
        prefs.saveMetaOverrides(metaOverrides)
        prefs.saveCoverOverrides(coverOverrides)

        scope.launch {
            val original = withContext(Dispatchers.IO) {
                val f = File(track.path)
                if (f.exists()) readTrackMetadata(f) else track
            }
            allTracks = allTracks.map { if (it.path == track.path) original else it }
            playlistTracks = playlistTracks.map { if (it.path == track.path) original else it }
            prefs.savePlaylist(playlistTracks)
            if (currentTrack?.path == track.path) currentTrack = original
            rebuildRecent()
            showToast("METADATA RESET")
        }
    }

    fun startSleepTimer(minutes: Int) {
        if (minutes <= 0) {
            cancelSleepTimer()
            return
        }
        sleepTimerMinutes = minutes
        prefs.sleepTimerMinutes = minutes
        sleepEndTimeMs = System.currentTimeMillis() + minutes * 60_000L
        sleepRemainingSec = minutes * 60
        isSleepTimerActive = true
        showToast("SLEEP TIMER: ${minutes}M")
    }

    fun cancelSleepTimer() {
        sleepTimerMinutes = 0
        prefs.sleepTimerMinutes = 0
        sleepEndTimeMs = 0L
        sleepRemainingSec = 0
        isSleepTimerActive = false
        showToast("SLEEP TIMER OFF")
    }

    fun openNowPlaying() {
        nowPlayingExpanded = true
    }

    fun closeNowPlaying() {
        nowPlayingExpanded = false
    }

    fun toggleLike(track: Track?) {
        val path = track?.path ?: return
        likedPaths = if (likedPaths.contains(path)) {
            val updated = likedPaths - path
            prefs.likedPaths = updated
            showToast("REMOVED FROM FAVS")
            updated
        } else {
            val updated = likedPaths + path
            prefs.likedPaths = updated
            showToast("ADDED TO FAVS")
            updated
        }
    }

    fun addToPlaylist(track: Track?) {
        val t = track ?: return
        if (playlistTracks.any { it.path == t.path }) {
            showToast("ALREADY IN PLAYLIST")
            return
        }
        val updated = playlistTracks + t
        playlistTracks = updated
        prefs.savePlaylist(updated)
        showToast("ADDED TO PLAYLIST (${updated.size})")
    }

    fun removeFromPlaylist(track: Track?) {
        val t = track ?: return
        val updated = playlistTracks.filterNot { it.path == t.path }
        playlistTracks = updated
        prefs.savePlaylist(updated)
        showToast("REMOVED FROM PLAYLIST")
    }

    fun clearPlaylist() {
        playlistTracks = emptyList()
        prefs.savePlaylist(emptyList())
        showToast("PLAYLIST CLEARED")
    }

    fun clearRecent() {
        prefs.recentPaths = emptyList()
        recentTracks = emptyList()
        showToast("RECENT LOG CLEARED")
    }

    fun dislikeTrack(track: Track?) {
        val path = track?.path ?: return
        likedPaths = likedPaths - path
        prefs.likedPaths = likedPaths
        removeFromPlaylist(track)
    }

    fun shareTrack(track: Track?) {
        val t = track ?: return
        val app = getApplication<Application>()
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, t.title.uppercase())
            putExtra(
                Intent.EXTRA_TEXT,
                "PLAYING \"${t.title.uppercase()}\" // ${t.artist.uppercase()} ON MEOWCENZO"
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(Intent.createChooser(share, "SHARE TRACK").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun showToast(msg: String) {
        toastMessage = msg
        scope.launch {
            delay(2200)
            if (toastMessage == msg) toastMessage = null
        }
    }

    private fun startPolling() {
        scope.launch {
            var lastPositionSavedAt = 0L
            while (true) {
                try {
                    val playing = NativePlayer.isPlaying()
                    val active = NativePlayer.isActive()
                    val idx = NativePlayer.getCurrentIndex()
                    val pos = NativePlayer.getPositionMs()
                    val dur = NativePlayer.getDurationMs()

                    isPlaying = playing
                    isActive = active

                    if (active && idx != currentIndex) {
                        currentIndex = idx
                        val track = activeQueue.getOrNull(idx)
                            ?: NativePlayer.getCurrentPath()?.let { path ->
                                activeQueue.find { it.path == path } ?: allTracks.find { it.path == path }
                            }
                        if (track != null) {
                            currentTrack = applyOverrides(track)
                            prefs.lastTrackPath = track.path
                            prefs.addRecent(track.path)
                            rebuildRecent()
                            loadLyricsFor(track.path)
                            updatePlaybackService(track)
                        }
                    }

                    if (active && seekDragMs == null) {
                        positionMs = pos
                    }

                    val resolvedDuration = when {
                        dur > 0L -> dur
                        (currentTrack?.durationMs ?: 0L) > 0L -> currentTrack!!.durationMs
                        else -> 0L
                    }
                    durationMs = resolvedDuration

                    if (dur > 0L && currentTrack != null && currentTrack!!.durationMs != dur) {
                        syncTrackDuration(currentTrack!!.path, dur)
                    }

                    if (isSleepTimerActive) {
                        val remaining = ((sleepEndTimeMs - System.currentTimeMillis()) / 1000L).toInt()
                        if (remaining <= 0) {
                            stop()
                            cancelSleepTimer()
                            showToast("SLEEP TIMER ENDED")
                        } else {
                            sleepRemainingSec = remaining
                        }
                    }

                    if (playing) {
                        val now = System.currentTimeMillis()
                        if (now - lastPositionSavedAt >= 5000L) {
                            lastPositionSavedAt = now
                            prefs.lastPositionMs = pos
                        }
                    }

                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    
                    android.util.Log.e("PlayerViewModel", "poll iteration failed", e)
                }
                delay(250)
            }
        }
    }

    private fun startPlaybackService(track: Track) {
        val app = getApplication<Application>()
        val intent = Intent(app, PlaybackService::class.java).apply {
            action = PlaybackService.ACTION_START
            putExtra(PlaybackService.EXTRA_TITLE, track.title.uppercase())
            putExtra(PlaybackService.EXTRA_ARTIST, track.artist.uppercase())
            putExtra(PlaybackService.EXTRA_DURATION, track.durationMs)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                app.startForegroundService(intent)
            } else {
                app.startService(intent)
            }
        } catch (e: Exception) {
            android.util.Log.e("PlayerViewModel", "could not start playback service", e)
        }
    }

    private fun updatePlaybackService(track: Track) {
        val app = getApplication<Application>()
        val intent = Intent(app, PlaybackService::class.java).apply {
            action = PlaybackService.ACTION_UPDATE
            putExtra(PlaybackService.EXTRA_TITLE, track.title.uppercase())
            putExtra(PlaybackService.EXTRA_ARTIST, track.artist.uppercase())
            putExtra(PlaybackService.EXTRA_DURATION, track.durationMs)
        }
        
        
        
        try {
            app.startService(intent)
        } catch (e: Exception) {
            android.util.Log.w("PlayerViewModel", "service update skipped", e)
        }
    }

    override fun onCleared() {
        getApplication<Application>().contentResolver.unregisterContentObserver(mediaObserver)
        scope.cancel()
        super.onCleared()
    }
}