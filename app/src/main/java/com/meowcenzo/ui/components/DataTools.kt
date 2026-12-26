package com.meowcenzo.ui.components

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.meowcenzo.data.Track
import com.meowcenzo.viewmodel.PlayerViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object M3u {
    fun write(context: Context, uri: Uri, tracks: List<Track>) {
        val text = buildString {
            append("#EXTM3U\n")
            tracks.forEach { t ->
                append("#EXTINF:${t.durationMs / 1000},${t.artist} - ${t.title}\n")
                append(t.path).append('\n')
            }
        }
        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    
    fun read(context: Context, uri: Uri): List<String> =
        context.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readLines() }
            .orEmpty()
            .map { it.trim().trimStart('\uFEFF') }
            .filter { it.isNotEmpty() && !it.startsWith("#") }

    
    fun match(entries: List<String>, library: List<Track>): List<Track> {
        val byPath = library.associateBy { it.path }
        val byName = library.groupBy { it.fileName.lowercase() }
        return entries.mapNotNull { entry ->
            val clean = entry.removePrefix("file://").replace('\\', '/')
            byPath[clean] ?: byName[clean.substringAfterLast('/').lowercase()]?.singleOrNull()
        }.distinctBy { it.path }
    }

    fun displayName(context: Context, uri: Uri): String {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return (name ?: "Imported playlist").substringBeforeLast('.').ifBlank { "Imported playlist" }
    }
}

class M3uActions(val importPlaylist: () -> Unit, val exportPlaylist: (String) -> Unit)

@Composable
fun rememberM3uActions(viewModel: PlayerViewModel): M3uActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportName by remember { mutableStateOf("") }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val (name, entries) = withContext(Dispatchers.IO) {
                runCatching { M3u.displayName(context, uri) to M3u.read(context, uri) }
                    .getOrDefault("Imported playlist" to emptyList())
            }
            val tracks = M3u.match(entries, viewModel.allTracks)
            if (tracks.isEmpty()) {
                viewModel.showToast("NO MATCHING SONGS FOUND")
            } else {
                var target = name
                var n = 2
                while (target in viewModel.playlists) { target = "$name ($n)"; n++ }
                viewModel.createPlaylist(target)
                viewModel.addManyTo(target, tracks.map { it.path })
                viewModel.showToast("IMPORTED ${tracks.size} OF ${entries.size} SONGS")
            }
        }
    }

    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val byPath = viewModel.allTracks.associateBy { it.path }
            val tracks = viewModel.playlists[exportName].orEmpty().mapNotNull { byPath[it] }
            val ok = withContext(Dispatchers.IO) { runCatching { M3u.write(context, uri, tracks) }.isSuccess }
            viewModel.showToast(if (ok) "EXPORTED ${tracks.size} SONGS" else "EXPORT FAILED")
        }
    }

    return remember {
        M3uActions(
            importPlaylist = { importer.launch(arrayOf("*/*")) },
            exportPlaylist = { name ->
                exportName = name
                exporter.launch(name.replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".m3u8")
            }
        )
    }
}

object Backup {
    private const val FILE = "meowcenzo_prefs"

    
    private val SKIP = setOf("terms_version", "onboarding_completed")

    fun write(context: Context, uri: Uri) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val data = JSONObject()
        for ((key, value) in prefs.all) {
            if (key in SKIP) continue
            val entry = JSONObject()
            when (value) {
                is Boolean -> entry.put("t", "b").put("v", value)
                is Int -> entry.put("t", "i").put("v", value)
                is Long -> entry.put("t", "l").put("v", value)
                is Float -> entry.put("t", "f").put("v", value.toDouble())
                is String -> entry.put("t", "s").put("v", value)
                is Set<*> -> entry.put("t", "set").put("v", JSONArray(value.filterIsInstance<String>()))
                else -> continue
            }
            data.put(key, entry)
        }
        val root = JSONObject().put("app", "meowcenzo").put("version", 1).put("prefs", data)
        context.contentResolver.openOutputStream(uri)?.use { it.write(root.toString(2).toByteArray(Charsets.UTF_8)) }
    }

    
    fun restore(context: Context, uri: Uri): Boolean {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: return false
        val root = JSONObject(text)
        if (root.optString("app") != "meowcenzo") return false
        val data = root.getJSONObject("prefs")

        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        prefs.all.keys.filter { it !in SKIP }.forEach { editor.remove(it) }
        data.keys().forEach { key ->
            if (key in SKIP) return@forEach
            val entry = data.getJSONObject(key)
            when (entry.getString("t")) {
                "b" -> editor.putBoolean(key, entry.getBoolean("v"))
                "i" -> editor.putInt(key, entry.getInt("v"))
                "l" -> editor.putLong(key, entry.getLong("v"))
                "f" -> editor.putFloat(key, entry.getDouble("v").toFloat())
                "s" -> editor.putString(key, entry.getString("v"))
                "set" -> {
                    val array = entry.getJSONArray("v")
                    editor.putStringSet(key, (0 until array.length()).map { array.getString(it) }.toSet())
                }
            }
        }
        return editor.commit()
    }
}

class BackupActions(val backup: () -> Unit, val restore: () -> Unit)

@Composable
fun rememberBackupActions(viewModel: PlayerViewModel): BackupActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val saver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { Backup.write(context, uri) }.isSuccess }
            viewModel.showToast(if (ok) "BACKUP SAVED" else "BACKUP FAILED")
        }
    }

    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { Backup.restore(context, uri) }.getOrDefault(false) }
            if (ok) {
                viewModel.showToast("RESTORED. CLOSING, THEN REOPEN THE APP")
                
                Handler(Looper.getMainLooper()).postDelayed(
                    { android.os.Process.killProcess(android.os.Process.myPid()) }, 1800
                )
            } else {
                viewModel.showToast("NOT A MEOWCENZO BACKUP")
            }
        }
    }

    return remember {
        BackupActions(
            backup = { saver.launch("meowcenzo-backup.json") },
            restore = { opener.launch(arrayOf("application/json", "*/*")) }
        )
    }
}