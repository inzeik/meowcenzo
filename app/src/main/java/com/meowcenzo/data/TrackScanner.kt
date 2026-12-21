package com.meowcenzo.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

private fun cleanValue(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim()
    if (trimmed.equals("<unknown>", ignoreCase = true)) return null
    if (trimmed.equals("unknown", ignoreCase = true)) return null
    return trimmed
}

fun scanAudioFiles(context: Context): List<Track> {
    val exts = setOf("flac", "mp3", "m4a", "alac", "wav", "ogg", "opus", "aac")
    val seen = HashSet<String>()
    val result = mutableListOf<Track>()

    fun addFile(
        file: File,
        id: Long,
        displayName: String?,
        title: String?,
        artist: String?,
        album: String?,
        duration: Long
    ) {
        val canonical = try { file.canonicalPath } catch (_: Exception) { file.absolutePath }
        if (!seen.add(canonical)) return

        val cleanTitle = cleanValue(title)
        val cleanArtist = cleanValue(artist)
        val cleanAlbum = cleanValue(album)

        val parsedDuration = if (duration > 0L) duration else parseHeaderDurationMs(file)

        val track = if (!cleanTitle.isNullOrBlank() &&
            !cleanArtist.isNullOrBlank() &&
            !cleanAlbum.isNullOrBlank() &&
            parsedDuration > 0L
        ) {
            Track(
                id = id,
                path = file.absolutePath,
                fileName = displayName ?: file.name,
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                durationMs = parsedDuration,
                codecInfo = detectCodecInfo(file)
            )
        } else {
            readTrackMetadata(file).copy(
                id = id,
                fileName = displayName ?: file.name,
                durationMs = if (parsedDuration > 0L) parsedDuration else readTrackMetadata(file).durationMs
            )
        }
        result.add(track)
    }

    // 1. MediaStore Audio table
    try {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.MIME_TYPE
        )
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

            while (cursor.moveToNext()) {
                val displayName = cursor.getString(nameCol) ?: continue
                val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                val isAudioMime = mime?.startsWith("audio/", ignoreCase = true) == true
                if (ext !in exts && !isAudioMime) continue

                val duration = cursor.getLong(durCol)
                if (duration in 1L..2000L) continue

                val id = cursor.getLong(idCol)
                val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                var file: File? = if (!rawPath.isNullOrBlank()) {
                    File(rawPath).takeIf { it.exists() && it.canRead() }
                } else null

                if (file == null) {
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id
                    )
                    val cacheDir = File(context.cacheDir, "audio_cache").apply { mkdirs() }
                    val cacheExt = if (ext.isNotBlank()) ext else "m4a"
                    val cacheFile = File(cacheDir, "track_$id.$cacheExt")
                    if (!cacheFile.exists() || cacheFile.length() == 0L) {
                        try {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                cacheFile.outputStream().use { output ->
                                    input.copyTo(output)
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }
                    if (cacheFile.exists() && cacheFile.length() > 0L) file = cacheFile
                }

                if (file != null) {
                    addFile(
                        file = file,
                        id = id,
                        displayName = displayName,
                        title = cursor.getString(titleCol),
                        artist = cursor.getString(artistCol),
                        album = cursor.getString(albumCol),
                        duration = duration
                    )
                }
            }
        }
    } catch (_: Exception) {
    }

    // 2. MediaStore Files table
    try {
        val filesUri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATA
        )
        val selection = exts.joinToString(" OR ") { "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?" }
        val args = exts.map { "%.$it" }.toTypedArray()

        context.contentResolver.query(
            filesUri,
            projection,
            selection,
            args,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)

            while (cursor.moveToNext()) {
                val displayName = cursor.getString(nameCol) ?: continue
                val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                if (ext !in exts) continue

                val id = cursor.getLong(idCol)
                val rawPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                var file: File? = if (!rawPath.isNullOrBlank()) {
                    File(rawPath).takeIf { it.exists() && it.canRead() }
                } else null

                if (file == null) {
                    val uri = ContentUris.withAppendedId(filesUri, id)
                    val cacheDir = File(context.cacheDir, "audio_cache").apply { mkdirs() }
                    val cacheFile = File(cacheDir, "file_$id.$ext")
                    if (!cacheFile.exists() || cacheFile.length() == 0L) {
                        try {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                cacheFile.outputStream().use { output ->
                                    input.copyTo(output)
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }
                    if (cacheFile.exists() && cacheFile.length() > 0L) file = cacheFile
                }

                if (file != null) {
                    addFile(
                        file = file,
                        id = id,
                        displayName = displayName,
                        title = null,
                        artist = null,
                        album = null,
                        duration = 0L
                    )
                }
            }
        }
    } catch (_: Exception) {
    }

    // 3. Direct folders
    val directDirs = listOfNotNull(
        context.getExternalFilesDir(null),
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).absolutePath),
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath),
        File("/storage/emulated/0/Music"),
        File("/storage/emulated/0/Download"),
        File("/storage/emulated/0/Audio")
    ).distinctBy { it.absolutePath }

    for (dir in directDirs) {
        if (!dir.exists()) continue
        try {
            dir.walkTopDown()
                .maxDepth(5)
                .filter { it.isFile && it.extension.lowercase(Locale.US) in exts }
                .forEach { file ->
                    if (file.exists() && file.canRead()) {
                        addFile(
                            file = file,
                            id = 0L,
                            displayName = file.name,
                            title = null,
                            artist = null,
                            album = null,
                            duration = 0L
                        )
                    }
                }
        } catch (_: Exception) {
        }
    }

    return result.sortedBy { it.title.lowercase(Locale.US) }
}

fun readTrackMetadata(file: File): Track {
    val fallbackName = file.nameWithoutExtension
    val mmr = MediaMetadataRetriever()
    return try {
        mmr.setDataSource(file.absolutePath)
        val title = cleanValue(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE))
            ?: fallbackName
        val artist = cleanValue(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST))
            ?: "Unknown Artist"
        val album = cleanValue(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM))
            ?: "Single"
        val mmrDuration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
        val duration = (if (mmrDuration > 0L) mmrDuration else parseHeaderDurationMs(file))
            .takeIf { it in 1L..86_400_000L } ?: 0L

        Track(
            id = 0L,
            path = file.absolutePath,
            fileName = file.name,
            title = title,
            artist = artist,
            album = album,
            durationMs = duration,
            codecInfo = detectCodecInfo(file)
        )
    } catch (_: Exception) {
        Track(
            id = 0L,
            path = file.absolutePath,
            fileName = file.name,
            title = fallbackName,
            artist = "Unknown Artist",
            album = "Single",
            durationMs = parseHeaderDurationMs(file),
            codecInfo = detectCodecInfo(file)
        )
    } finally {
        try { mmr.release() } catch (_: Exception) {}
    }
}

/**
 * Reads exact duration directly from FLAC STREAMINFO or MP4/M4A/ALAC mvhd atom.
 */
fun parseHeaderDurationMs(file: File): Long =
    rawHeaderDurationMs(file).takeIf { it in 1L..86_400_000L } ?: 0L

private fun rawHeaderDurationMs(file: File): Long {
    val ext = file.extension.lowercase(Locale.US)
    return when (ext) {
        "flac" -> parseFlacDurationMs(file)
        "m4a", "alac", "mp4", "aac" -> parseMp4DurationMs(file)
        else -> 0L
    }
}

private fun parseFlacDurationMs(file: File): Long {
    return try {
        RandomAccessFile(file, "r").use { raf ->
            val header = ByteArray(42)
            if (raf.read(header) < 26) return 0L
            if (header[0] != 'f'.code.toByte() ||
                header[1] != 'L'.code.toByte() ||
                header[2] != 'a'.code.toByte() ||
                header[3] != 'C'.code.toByte()
            ) return 0L

            // STREAMINFO payload bytes 18..25
            val b18 = header[18].toLong() and 0xFF
            val b19 = header[19].toLong() and 0xFF
            val b20 = header[20].toLong() and 0xFF
            val b21 = header[21].toLong() and 0xFF
            val b22 = header[22].toLong() and 0xFF
            val b23 = header[23].toLong() and 0xFF
            val b24 = header[24].toLong() and 0xFF
            val b25 = header[25].toLong() and 0xFF

            val sampleRate = (b18 shl 12) or (b19 shl 4) or ((b20 and 0xF0) ushr 4)

            // 36 bits total samples: lower 4 bits of b21 + b22..b25
            val totalSamples = ((b21 and 0x0F) shl 32) or
                    (b22 shl 24) or
                    (b23 shl 16) or
                    (b24 shl 8) or
                    b25

            if (sampleRate > 0L && totalSamples > 0L) {
                (totalSamples * 1000L) / sampleRate
            } else 0L
        }
    } catch (_: Exception) {
        0L
    }
}

private fun parseMp4DurationMs(file: File): Long {
    return try {
        RandomAccessFile(file, "r").use { raf ->
            val fileLen = raf.length()
            var pos = 0L
            var guard = 0

            while (pos + 8 <= fileLen && guard < 128) {
                guard++
                raf.seek(pos)
                var size = raf.readInt().toLong() and 0xFFFFFFFFL
                val typeBytes = ByteArray(4)
                raf.readFully(typeBytes)
                val type = String(typeBytes, Charsets.US_ASCII)
                var headerSize = 8L

                if (size == 1L) {
                    if (pos + 16 > fileLen) break
                    size = raf.readLong()
                    headerSize = 16L
                } else if (size == 0L) {
                    size = fileLen - pos
                }

                if (size < headerSize) break

                if (type == "moov") {
                    val end = (pos + size).coerceAtMost(fileLen)
                    var innerPos = pos + headerSize
                    var innerGuard = 0
                    while (innerPos + 8 <= end && innerGuard < 128) {
                        innerGuard++
                        raf.seek(innerPos)
                        var innerSize = raf.readInt().toLong() and 0xFFFFFFFFL
                        val innerTypeBytes = ByteArray(4)
                        raf.readFully(innerTypeBytes)
                        val innerType = String(innerTypeBytes, Charsets.US_ASCII)
                        var innerHeader = 8L

                        if (innerSize == 1L) {
                            if (innerPos + 16 > end) break
                            innerSize = raf.readLong()
                            innerHeader = 16L
                        } else if (innerSize == 0L) {
                            innerSize = end - innerPos
                        }

                        if (innerSize < innerHeader) break

                        if (innerType == "mvhd") {
                            val version = raf.readUnsignedByte()
                            raf.skipBytes(3) // flags
                            if (version == 1) {
                                raf.skipBytes(16) // creation + modification
                                val timescale = raf.readInt().toLong() and 0xFFFFFFFFL
                                val duration = raf.readLong()
                                if (timescale > 0L && duration > 0L) {
                                    return (duration * 1000L) / timescale
                                }
                            } else {
                                raf.skipBytes(8) // creation + modification
                                val timescale = raf.readInt().toLong() and 0xFFFFFFFFL
                                val duration = raf.readInt().toLong() and 0xFFFFFFFFL
                                if (timescale > 0L && duration > 0L) {
                                    return (duration * 1000L) / timescale
                                }
                            }
                        }
                        innerPos += innerSize
                    }
                    return 0L
                }

                pos += size
            }
            0L
        }
    } catch (_: Exception) {
        0L
    }
}

fun detectCodecInfo(file: File): String {
    val ext = file.extension.uppercase(Locale.US).ifBlank { "AUDIO" }

    var sampleRate = 0
    var bitsPerSample = 0
    var bitrateKbps = 0
    var codecTag = when (ext) {
        "M4A" -> "AAC"
        "FLAC" -> "FLAC"
        "ALAC" -> "ALAC"
        "MP3" -> "MP3"
        "WAV" -> "PCM"
        "OGG" -> "VORBIS"
        "OPUS" -> "OPUS"
        "AAC" -> "AAC"
        else -> ext
    }

    try {
        if (ext == "FLAC") {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(42)
                if (raf.read(header) >= 26) {
                    if (header[0] == 'f'.code.toByte() &&
                        header[1] == 'L'.code.toByte() &&
                        header[2] == 'a'.code.toByte() &&
                        header[3] == 'C'.code.toByte()
                    ) {
                        val b18 = header[18].toInt() and 0xFF
                        val b19 = header[19].toInt() and 0xFF
                        val b20 = header[20].toInt() and 0xFF
                        val b21 = header[21].toInt() and 0xFF

                        sampleRate = (b18 shl 12) or (b19 shl 4) or ((b20 and 0xF0) ushr 4)
                        bitsPerSample = (((b20 and 0x01) shl 4) or ((b21 ushr 4) and 0x0F)) + 1
                    }
                }
            }
        } else if (ext == "WAV") {
            RandomAccessFile(file, "r").use { raf ->
                val buf = ByteArray(4096)
                val read = raf.read(buf)
                if (read > 44) {
                    if (buf[0] == 'R'.code.toByte() && buf[1] == 'I'.code.toByte() &&
                        buf[2] == 'F'.code.toByte() && buf[3] == 'F'.code.toByte()
                    ) {
                        var pos = 12
                        while (pos + 24 < read) {
                            val id = String(buf, pos, 4, Charsets.US_ASCII)
                            val size = (buf[pos + 4].toInt() and 0xFF) or
                                    ((buf[pos + 5].toInt() and 0xFF) shl 8) or
                                    ((buf[pos + 6].toInt() and 0xFF) shl 16) or
                                    ((buf[pos + 7].toInt() and 0xFF) shl 24)
                            if (id == "fmt ") {
                                sampleRate = (buf[pos + 12].toInt() and 0xFF) or
                                        ((buf[pos + 13].toInt() and 0xFF) shl 8) or
                                        ((buf[pos + 14].toInt() and 0xFF) shl 16) or
                                        ((buf[pos + 15].toInt() and 0xFF) shl 24)
                                bitsPerSample = (buf[pos + 22].toInt() and 0xFF) or
                                        ((buf[pos + 23].toInt() and 0xFF) shl 8)
                                break
                            }
                            if (size <= 0) break
                            pos += 8 + size + (size and 1)
                        }
                    }
                }
            }
        } else if (ext == "M4A" || ext == "ALAC" || ext == "MP4") {
            // Look for "alac" AudioSampleEntry to extract sampleRate & bitsPerSample
            try {
                RandomAccessFile(file, "r").use { raf ->
                    val buf = ByteArray(16384)
                    val read = raf.read(buf)
                    if (read > 48) {
                        val content = String(buf, 0, read, Charsets.ISO_8859_1)
                        val alacIdx = content.indexOf("alac", ignoreCase = true)
                        if (alacIdx >= 0 && alacIdx + 28 < read) {
                            codecTag = "ALAC"
                            // AudioSampleEntry after "alac" box header (4 size + 4 type = 8 bytes)
                            val entryStart = alacIdx + 4
                            if (entryStart + 28 <= read) {
                                // samplesize at +18..19 from sample entry start
                                val ssHi = buf[entryStart + 18].toInt() and 0xFF
                                val ssLo = buf[entryStart + 19].toInt() and 0xFF
                                val bits = (ssHi shl 8) or ssLo
                                if (bits in 8..32) bitsPerSample = bits

                                // samplerate at +24..27 (16.16 fixed point)
                                val sr = ((buf[entryStart + 24].toInt() and 0xFF) shl 24) or
                                        ((buf[entryStart + 25].toInt() and 0xFF) shl 16) or
                                        ((buf[entryStart + 26].toInt() and 0xFF) shl 8) or
                                        (buf[entryStart + 27].toInt() and 0xFF)
                                val srInt = sr ushr 16
                                if (srInt in 8000..384000) sampleRate = srInt
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
    } catch (_: Exception) {
    }

    if (sampleRate == 0 || (bitsPerSample == 0 && ext != "MP3" && ext != "M4A")) {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(file.absolutePath)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (sampleRate == 0) {
                    sampleRate = mmr.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_SAMPLERATE
                    )?.toIntOrNull() ?: 0
                }
                if (bitsPerSample == 0) {
                    bitsPerSample = mmr.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE
                    )?.toIntOrNull() ?: 0
                }
            }
            val bitrateStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            bitrateKbps = (bitrateStr?.toIntOrNull() ?: 0) / 1000
            val mime = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: ""
            if (mime.contains("alac", true)) {
                codecTag = "ALAC"
            } else if (mime.contains("x-m4a", true) || mime.contains("mp4", true)) {
                if (codecTag != "ALAC") codecTag = "AAC"
            } else if (mime.contains("mpeg", true)) {
                codecTag = "MP3"
            } else if (mime.contains("opus", true)) {
                codecTag = "OPUS"
            } else if (mime.contains("vorbis", true)) {
                codecTag = "VORBIS"
            }
        } catch (_: Exception) {
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }
    }

    if (ext == "M4A" || ext == "ALAC" || ext == "MP4") {
        readAlacInfo(file)?.let { (bits, rate) ->
            bitsPerSample = bits
            sampleRate = rate
            codecTag = "ALAC"
        }
    }

    val parts = mutableListOf<String>()
    if (bitsPerSample > 0) parts.add("${bitsPerSample}BIT")
    if (sampleRate > 0) {
        val khz = sampleRate / 1000.0
        val rateText = if (khz % 1.0 == 0.0) {
            "${khz.toInt()}KHZ"
        } else {
            String.format(Locale.US, "%.1fKHZ", khz)
        }
        parts.add(rateText)
    }
    parts.add(codecTag)

    if (parts.size == 1 && bitrateKbps > 0) {
        parts.add("${bitrateKbps}KBPS")
    }
    return parts.joinToString(" · ")
}