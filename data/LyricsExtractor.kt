package com.meowcenzo.data

import android.media.MediaMetadataRetriever
import java.io.File
import java.io.RandomAccessFile

data class LyricLine(
    val timestampMs: Long = -1L,
    val text: String
)

data class ParsedLyrics(
    val rawText: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean
)

object LyricsExtractor {

    fun extractLyrics(file: File): ParsedLyrics? {
        if (!file.exists() || !file.canRead()) return null

        // 1. Try sidecar .lrc or .txt file next to audio file
        val parent = file.parentFile
        if (parent != null) {
            val baseName = file.nameWithoutExtension
            val lrcFile = File(parent, "$baseName.lrc")
            if (lrcFile.exists() && lrcFile.canRead()) {
                val text = try { lrcFile.readText() } catch (_: Exception) { null }
                val parsed = parseLyrics(text)
                if (parsed != null) return parsed
            }
            val txtFile = File(parent, "$baseName.txt")
            if (txtFile.exists() && txtFile.canRead()) {
                val text = try { txtFile.readText() } catch (_: Exception) { null }
                val parsed = parseLyrics(text)
                if (parsed != null) return parsed
            }
        }

        // 2. Try MediaMetadataRetriever (METADATA_KEY_LYRICS = 1000)
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(file.absolutePath)
            val lyrics = mmr.extractMetadata(1000)
            val parsed = parseLyrics(lyrics)
            if (parsed != null) return parsed
        } catch (_: Exception) {
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }

        // 3. Low-level ID3v2 (USLT / SYLT) or Vorbis / MP4 tag scanning fallback
        val rawTagLyrics = parseRawTags(file)
        return parseLyrics(rawTagLyrics)
    }

    fun cleanRawLyrics(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var cleaned = raw.replace("\uFEFF", "").replace("\u0000", "").trim()

        if (cleaned.length >= 3) {
            val firstWord = cleaned.take(3).lowercase()
            if (firstWord in setOf("eng", "xxx", "fra", "spa", "deu", "zho", "jpn", "rus", "ita", "kor", "por")) {
                if (cleaned.length == 3) return null
                val rest = cleaned.substring(3).trimStart()
                if (rest.isNotBlank()) cleaned = rest
            }
        }
        return cleaned.ifBlank { null }
    }

    fun parseLyrics(rawText: String?): ParsedLyrics? {
        val cleaned = cleanRawLyrics(rawText) ?: return null
        val lines = mutableListOf<LyricLine>()
        val timeRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{2,3}))?]")

        var hasTimestamps = false

        cleaned.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotBlank()) {
                val matches = timeRegex.findAll(trimmed).toList()
                if (matches.isNotEmpty()) {
                    hasTimestamps = true
                    val lyricsText = timeRegex.replace(trimmed, "").trim()
                    matches.forEach { match ->
                        val min = match.groupValues[1].toLongOrNull() ?: 0L
                        val sec = match.groupValues[2].toLongOrNull() ?: 0L
                        val msRaw = match.groupValues.getOrNull(3) ?: "0"
                        val ms = when (msRaw.length) {
                            1 -> msRaw.toLong() * 100
                            2 -> msRaw.toLong() * 10
                            3 -> msRaw.toLong()
                            else -> 0L
                        }
                        val totalMs = (min * 60 * 1000L) + (sec * 1000L) + ms
                        if (lyricsText.isNotBlank()) {
                            lines.add(LyricLine(timestampMs = totalMs, text = lyricsText))
                        }
                    }
                } else {
                    lines.add(LyricLine(timestampMs = -1L, text = trimmed))
                }
            }
        }

        if (lines.isEmpty()) return null

        val sortedLines = if (hasTimestamps) {
            lines.filter { it.timestampMs >= 0L }.sortedBy { it.timestampMs }
        } else {
            lines
        }

        return ParsedLyrics(
            rawText = cleaned,
            lines = sortedLines,
            isSynced = hasTimestamps && sortedLines.isNotEmpty()
        )
    }

    private fun parseRawTags(file: File): String? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length().coerceAtMost(512 * 1024L) // Read up to first 512KB for tags
                val buf = ByteArray(len.toInt())
                raf.readFully(buf)

                val content = String(buf, Charsets.ISO_8859_1)

                // Search ID3v2 USLT (Unsynchronised lyrics)
                val usltIdx = content.indexOf("USLT")
                if (usltIdx >= 0 && (usltIdx + 10) < buf.size) {
                    val frameSize = (buf[usltIdx + 4].toInt() and 0xFF shl 24) or
                            (buf[usltIdx + 5].toInt() and 0xFF shl 16) or
                            (buf[usltIdx + 6].toInt() and 0xFF shl 8) or
                            (buf[usltIdx + 7].toInt() and 0xFF)
                    if (frameSize in 4..65536 && (usltIdx + 10 + frameSize) <= buf.size) {
                        val frameData = buf.copyOfRange(usltIdx + 10, usltIdx + 10 + frameSize)
                        val text = parseUsltFrame(frameData)
                        if (!text.isNullOrBlank()) return text
                    }
                }

                // Search Vorbis comment LYRICS= or UNSYNCEDLYRICS=
                val lyricsTagIdx = content.indexOf("LYRICS=", ignoreCase = true)
                if (lyricsTagIdx >= 0 && (lyricsTagIdx + 7) < buf.size) {
                    val endIdx = content.indexOf('\u0000', lyricsTagIdx)
                    val rawStr = if (endIdx > lyricsTagIdx) {
                        content.substring(lyricsTagIdx + 7, endIdx)
                    } else {
                        content.substring(lyricsTagIdx + 7, (lyricsTagIdx + 1000).coerceAtMost(content.length))
                    }
                    if (rawStr.isNotBlank()) return rawStr
                }

                // Search MP4 ©lyr atom
                val lyrIdx = content.indexOf("©lyr")
                if (lyrIdx >= 0 && (lyrIdx + 16) < buf.size) {
                    val textStart = lyrIdx + 16
                    val textEnd = (textStart + 2000).coerceAtMost(buf.size)
                    val rawText = String(buf.copyOfRange(textStart, textEnd), Charsets.UTF_8)
                    val cleaned = rawText.takeWhile { it != '\u0000' && (it.code in 9..126 || it.code > 127) }
                    if (cleaned.isNotBlank()) return cleaned
                }

                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseUsltFrame(data: ByteArray): String? {
        if (data.size < 5) return null
        val encoding = data[0].toInt() and 0xFF
        val charset = when (encoding) {
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> Charsets.ISO_8859_1
        }

        var pos = 4
        val isUtf16 = (encoding == 1 || encoding == 2)

        if (isUtf16) {
            while (pos + 1 < data.size && !(data[pos] == 0.toByte() && data[pos + 1] == 0.toByte())) {
                pos += 2
            }
            pos += 2
        } else {
            while (pos < data.size && data[pos] != 0.toByte()) {
                pos++
            }
            pos++
        }

        if (pos >= data.size) return null
        val str = try {
            String(data, pos, data.size - pos, charset)
        } catch (_: Exception) {
            null
        }
        return cleanRawLyrics(str)
    }
}