package com.meowcenzo.data

import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class ParsedLyrics(
    val rawText: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean
)

object LyricsExtractor {

    private const val TAG = "LyricsExtractor"
    private const val MAX_FULL_READ = 16L * 1024 * 1024
    private const val MAX_PARTIAL_READ = 8L * 1024 * 1024

    fun extractLyrics(audioPath: String, customRaw: String? = null): ParsedLyrics? =
        loadLyrics(audioPath, customRaw)

    fun extract(audioPath: String, customRaw: String? = null): ParsedLyrics? =
        loadLyrics(audioPath, customRaw)

    fun loadLyrics(audioPath: String, customRaw: String? = null): ParsedLyrics? {
        if (!customRaw.isNullOrBlank()) return buildParsed(customRaw)

        val audioFile = File(audioPath)
        if (!audioFile.exists()) return null

        val base = audioFile.absolutePath.substringBeforeLast('.', audioFile.absolutePath)

        val lrcFile = File("$base.lrc")
        if (lrcFile.exists() && lrcFile.canRead()) {
            val text = try { lrcFile.readText(Charsets.UTF_8) } catch (_: Exception) { null }
            if (!text.isNullOrBlank()) {
                Log.d(TAG, "Loaded sidecar .lrc: ${text.length} chars")
                return buildParsed(text)
            }
        }

        val txtFile = File("$base.txt")
        if (txtFile.exists() && txtFile.canRead()) {
            val text = try { txtFile.readText(Charsets.UTF_8) } catch (_: Exception) { null }
            if (!text.isNullOrBlank()) {
                Log.d(TAG, "Loaded sidecar .txt: ${text.length} chars")
                return buildParsed(text)
            }
        }

        val embedded = extractEmbedded(audioFile)
        if (!embedded.isNullOrBlank()) {
            Log.d(TAG, "Embedded lyrics found: ${embedded.length} chars")
            return buildParsed(embedded)
        }
        Log.d(TAG, "No embedded lyrics for ${audioFile.name}")
        return null
    }

    private fun buildParsed(raw: String): ParsedLyrics {
        val lrcLines = parseLrc(raw)
        return if (lrcLines.isNotEmpty() && lrcLines.any { it.timestampMs > 0L }) {
            ParsedLyrics(rawText = raw, lines = lrcLines, isSynced = true)
        } else {
            ParsedLyrics(rawText = raw, lines = parsePlain(raw), isSynced = false)
        }
    }

    fun parseLrc(text: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        val timeRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
        val metaRegex = Regex("\\[(ar|al|ti|by|offset|re|ve|length):.*?]", RegexOption.IGNORE_CASE)
        var offsetMs = 0L

        for (rawLine in text.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val meta = metaRegex.find(trimmed)
            if (meta != null) {
                if (meta.groupValues[1].equals("offset", ignoreCase = true)) {
                    val value = trimmed.substringAfter(':').trim().substringBefore(']').trim()
                    value.toLongOrNull()?.let { offsetMs = -it }
                }
                continue
            }

            val matches = timeRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) continue

            val lyricText = timeRegex.replace(trimmed, "").trim()
            if (lyricText.isEmpty()) continue

            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val sec = m.groupValues[2].toLongOrNull() ?: continue
                val fracStr = m.groupValues[3]
                val fracMs = when (fracStr.length) {
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    3 -> fracStr.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val timeMs = (min * 60_000L + sec * 1_000L + fracMs + offsetMs).coerceAtLeast(0L)
                result.add(LyricLine(timestampMs = timeMs, text = lyricText))
            }
        }
        return result.sortedBy { it.timestampMs }
    }

    fun parsePlain(text: String): List<LyricLine> {
        return text.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { LyricLine(timestampMs = -1L, text = it) }
    }

    fun parseRawTags(raw: String): List<LyricLine> {
        val synced = parseLrc(raw)
        return if (synced.isNotEmpty() && synced.any { it.timestampMs >= 0L }) {
            synced
        } else {
            parsePlain(raw)
        }
    }

    private fun extractEmbedded(file: File): String? {
        val ext = file.extension.lowercase(Locale.US)
        return try {
            when (ext) {
                "mp3" -> extractMp3Lyrics(file)
                "m4a", "mp4", "alac", "aac" -> extractMp4Lyrics(file)
                "flac" -> extractFlacLyrics(file)
                "ogg", "opus" -> extractVorbisLyrics(file)
                else -> null
            }
        } catch (e: Throwable) {
            // Throwable also covers OutOfMemoryError: missing lyrics must not crash the app.
            Log.e(TAG, "extractEmbedded failed: ${e.message}")
            null
        }
    }

    /** Reads only the FLAC comment block, never the audio or cover art. */
    private fun extractFlacLyrics(file: File): String? {
        RandomAccessFile(file, "r").use { raf ->
            val magic = ByteArray(4)
            raf.readFully(magic)
            if (String(magic, Charsets.US_ASCII) != "fLaC") return null

            var last = false
            while (!last && raf.filePointer + 4 <= raf.length()) {
                val header = raf.readInt()
                last = header < 0
                val type = (header ushr 24) and 0x7F
                val size = header and 0xFFFFFF
                if (type != 4) {
                    raf.seek(raf.filePointer + size)
                    continue
                }
                val block = ByteArray(size)
                raf.readFully(block)
                val data = java.nio.ByteBuffer.wrap(block).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                val vendorLength = data.int
                data.position(data.position() + vendorLength)
                repeat(data.int) {
                    val entry = ByteArray(data.int)
                    data.get(entry)
                    val text = String(entry, Charsets.UTF_8)
                    val key = text.substringBefore('=').uppercase(Locale.US)
                    if (key in listOf("LYRICS", "UNSYNCEDLYRICS", "UNSYNCED LYRICS", "SYNCEDLYRICS")) {
                        return text.substringAfter('=').trim().takeIf { it.isNotEmpty() }
                    }
                }
                return null
            }
        }
        return null
    }

    private fun readFileBytes(file: File): ByteArray? {
        val size = file.length()
        if (size <= 0) return null

        if (size <= MAX_FULL_READ) {
            return try {
                val buf = ByteArray(size.toInt())
                RandomAccessFile(file, "r").use { it.readFully(buf) }
                Log.d(TAG, "readFileBytes full: ${buf.size} bytes")
                buf
            } catch (e: Exception) {
                Log.e(TAG, "readFileBytes failed: ${e.message}")
                null
            }
        }

        return try {
            val chunk = minOf(size, MAX_PARTIAL_READ).toInt()
            val buf = ByteArray(chunk * 2)
            RandomAccessFile(file, "r").use { raf ->
                raf.readFully(buf, 0, chunk)
                raf.seek(size - chunk)
                raf.readFully(buf, chunk, chunk)
            }
            Log.d(TAG, "readFileBytes partial: ${buf.size} bytes from ${file.length()}")
            buf
        } catch (e: Exception) {
            Log.e(TAG, "readFileBytes partial failed: ${e.message}")
            null
        }
    }

    private fun extractMp4Lyrics(file: File): String? {
        val buf = readFileBytes(file) ?: return null
        val header = String(buf, 0, minOf(12, buf.size), Charsets.ISO_8859_1)
        Log.d(TAG, "MP4 buffer ${buf.size} for ${file.name}, header='$header'")

        val markers = listOf("©lyr", "lyr ", "LYR ", "lyrics", "LYRICS")
        for (markerStr in markers) {
            val marker = markerStr.toByteArray(Charsets.ISO_8859_1)
            var from = 0
            var attempts = 0
            while (from < buf.size - 4 && attempts < 8) {
                attempts++
                val idx = indexOfBytes(buf, marker, from)
                if (idx < 0) break
                Log.d(TAG, "Found marker '$markerStr' at $idx")
                val result = extractMp4DataAtom(buf, idx)
                if (!result.isNullOrBlank()) {
                    Log.d(TAG, "Decoded MP4 lyrics: ${result.length} chars")
                    return result
                }
                from = idx + 1
            }
        }
        Log.d(TAG, "MP4: no lyrics found")
        return null
    }

    private fun extractMp4DataAtom(buf: ByteArray, markerIdx: Int): String? {
        val dataMarker = "data".toByteArray(Charsets.ISO_8859_1)
        val start = markerIdx + 4
        val end = minOf(buf.size - 12, markerIdx + 512)
        if (end <= start) return null

        for (i in start..end) {
            if (buf[i] == dataMarker[0] && buf[i + 1] == dataMarker[1] &&
                buf[i + 2] == dataMarker[2] && buf[i + 3] == dataMarker[3]
            ) {
                val dataIdx = i
                val typeIndicator = ((buf[dataIdx + 4].toInt() and 0xFF) shl 24) or
                        ((buf[dataIdx + 5].toInt() and 0xFF) shl 16) or
                        ((buf[dataIdx + 6].toInt() and 0xFF) shl 8) or
                        (buf[dataIdx + 7].toInt() and 0xFF)

                val payloadStart = dataIdx + 12
                if (payloadStart >= buf.size) return null

                Log.d(TAG, "data atom @ $dataIdx type=$typeIndicator payloadStart=$payloadStart")

                val payloadEnd = determinePayloadEnd(buf, payloadStart, typeIndicator)
                if (payloadEnd <= payloadStart) return null

                val payload = buf.copyOfRange(payloadStart, payloadEnd)
                val decoded = decodeMp4Text(payload, typeIndicator)
                if (!decoded.isNullOrBlank()) return decoded
            }
        }
        return null
    }

    private fun determinePayloadEnd(buf: ByteArray, start: Int, typeIndicator: Int): Int {
        val maxEnd = minOf(buf.size, start + 256 * 1024)
        if (typeIndicator == 2) {
            for (i in start until maxEnd - 1) {
                if (buf[i].toInt() == 0 && buf[i + 1].toInt() == 0) return i
            }
        } else {
            for (i in start until maxEnd) {
                if (buf[i].toInt() == 0) return i
            }
        }
        return maxEnd
    }

    private fun decodeMp4Text(bytes: ByteArray, typeIndicator: Int): String? {
        if (bytes.isEmpty()) return null

        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
                    .trim().takeIf { it.length > 2 }
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
                    .trim().takeIf { it.length > 2 }
            }
        }

        val text = when (typeIndicator) {
            1 -> String(bytes, Charsets.UTF_8)
            2 -> String(bytes, Charsets.UTF_16BE)
            else -> String(bytes, Charsets.UTF_8)
        }

        val cleaned = buildString {
            for (ch in text) if (ch != '\u0000') append(ch)
        }.trim()

        return cleaned.takeIf { it.length > 2 }
    }

    private fun extractMp3Lyrics(file: File): String? {
        val buf = readFileBytes(file) ?: return null
        val marker = "USLT".toByteArray(Charsets.ISO_8859_1)
        val idx = indexOfBytes(buf, marker, 0)
        if (idx < 0) return null

        var pos = idx + marker.size
        if (pos + 6 >= buf.size) return null

        pos += 4
        pos += 2

        val encoding = buf[pos].toInt() and 0xFF
        pos += 1
        pos += 3
        if (pos >= buf.size) return null

        if (encoding == 1 || encoding == 2) {
            while (pos + 1 < buf.size) {
                if (buf[pos].toInt() == 0 && buf[pos + 1].toInt() == 0) {
                    pos += 2
                    break
                }
                pos += 2
            }
        } else {
            while (pos < buf.size && buf[pos].toInt() != 0) pos++
            if (pos < buf.size) pos++
        }

        if (pos >= buf.size) return null
        return decodeTextByEncoding(buf.copyOfRange(pos, buf.size), encoding)
    }

    private fun decodeTextByEncoding(bytes: ByteArray, encoding: Int): String? {
        if (bytes.isEmpty()) return null

        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE).trim().takeIf { it.isNotEmpty() }
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE).trim().takeIf { it.isNotEmpty() }
            }
        }

        val text = when (encoding) {
            1, 2 -> String(bytes, Charsets.UTF_16LE)
            0 -> String(bytes, Charsets.ISO_8859_1)
            else -> String(bytes, Charsets.UTF_8)
        }
        return text.trim().takeIf { it.isNotEmpty() }
    }

    private fun extractVorbisLyrics(file: File): String? {
        val buf = readFileBytes(file) ?: return null
        val upper = String(buf, Charsets.ISO_8859_1).uppercase(Locale.US)

        val keys = listOf("LYRICS=", "UNSYNCEDLYRICS=", "UNSYNCED LYRICS=", "SYNCEDLYRICS=")
        var bestIdx = -1
        var keyLen = 0
        for (k in keys) {
            val i = upper.indexOf(k)
            if (i >= 0 && (bestIdx < 0 || i < bestIdx)) {
                bestIdx = i
                keyLen = k.length
            }
        }
        if (bestIdx < 0) return null

        val start = bestIdx + keyLen
        if (start >= buf.size) return null

        var end = start
        while (end < buf.size && buf[end].toInt() != 0) end++
        if (end <= start) return null

        return String(buf, start, end - start, Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, from: Int = 0): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        val start = from.coerceAtLeast(0)
        val end = haystack.size - needle.size
        if (start > end) return -1
        outer@ for (i in start..end) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}