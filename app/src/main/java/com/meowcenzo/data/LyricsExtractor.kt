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

        val ext = file.extension.lowercase()

        // 1. Try sidecar .lrc or .txt file next to audio file with auto charset detection
        val parent = file.parentFile
        if (parent != null) {
            val baseName = file.nameWithoutExtension
            val lrcFile = File(parent, "$baseName.lrc")
            if (lrcFile.exists() && lrcFile.canRead()) {
                val text = readTextAutoCharset(lrcFile)
                val parsed = parseLyrics(text)
                if (parsed != null) return parsed
            }
            val txtFile = File(parent, "$baseName.txt")
            if (txtFile.exists() && txtFile.canRead()) {
                val text = readTextAutoCharset(txtFile)
                val parsed = parseLyrics(text)
                if (parsed != null) return parsed
            }
        }

        // 2. Format-specific direct tag parsers (M4A/ALAC/AAC, MP3, FLAC/OGG/OPUS, WAV)
        if (ext == "m4a" || ext == "alac" || ext == "aac" || ext == "mp4") {
            val mp4Lyrics = parseMp4Lyrics(file)
            val parsed = parseLyrics(mp4Lyrics)
            if (parsed != null) return parsed
        }

        if (ext == "mp3" || ext == "wav" || ext == "aiff") {
            val id3Lyrics = parseId3Lyrics(file)
            val parsed = parseLyrics(id3Lyrics)
            if (parsed != null) return parsed
        }

        if (ext == "flac" || ext == "ogg" || ext == "opus") {
            val vorbisLyrics = parseVorbisLyrics(file)
            val parsed = parseLyrics(vorbisLyrics)
            if (parsed != null) return parsed
        }

        // 3. Fallback: MediaMetadataRetriever (METADATA_KEY_LYRICS = 1000)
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

        // 4. Final raw tag scanning fallback across whole file
        val rawTagLyrics = parseRawTagsFallback(file)
        return parseLyrics(rawTagLyrics)
    }

    private fun readTextAutoCharset(file: File): String? {
        val bytes = try { file.readBytes() } catch (_: Exception) { return null }
        return decodeBytesAutoCharset(bytes)
    }

    fun decodeBytesAutoCharset(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""

        // 1. UTF-16 LE BOM (0xFF 0xFE)
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return try { String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE) } catch (_: Exception) { String(bytes, Charsets.UTF_16LE) }
        }
        // 2. UTF-16 BE BOM (0xFE 0xFF)
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return try { String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE) } catch (_: Exception) { String(bytes, Charsets.UTF_16BE) }
        }
        // 3. UTF-8 BOM (0xEF 0xBB 0xBF)
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return try { String(bytes, 3, bytes.size - 3, Charsets.UTF_8) } catch (_: Exception) { String(bytes, Charsets.UTF_8) }
        }

        // 4. Try UTF-8 decoding
        val utf8Str = try {
            val str = String(bytes, Charsets.UTF_8)
            if (!str.contains('\uFFFD')) str else null
        } catch (_: Exception) {
            null
        }

        if (utf8Str != null) return utf8Str

        // 5. Fallback to ISO-8859-1
        return String(bytes, Charsets.ISO_8859_1)
    }

    fun cleanRawLyrics(raw: String?): String? {
        if (raw.isNullOrBlank()) return null

        var text = raw.replace("\uFEFF", "")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\\n", "\n")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace('\u0000', '\n')
            .trim()

        if (text.length >= 3) {
            val firstWord = text.take(3).lowercase()
            if (firstWord in setOf("eng", "xxx", "hin", "fra", "spa", "deu", "zho", "jpn", "rus", "ita", "kor", "por")) {
                val rest = text.substring(3).trimStart()
                if (rest.isNotBlank() && (text.length == 3 || text[3] == '\n' || text[3] == ' ')) {
                    text = rest
                }
            }
        }
        return text.ifBlank { null }
    }

    fun parseLyrics(rawText: String?): ParsedLyrics? {
        val cleaned = cleanRawLyrics(rawText) ?: return null
        val rawLines = cleaned.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (rawLines.isEmpty()) return null

        val timeRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{2,3}))?]")
        val parsedLines = mutableListOf<LyricLine>()
        var hasAnyTimestamp = false
        var lastKnownTimestamp = -1L

        rawLines.forEach { line ->
            val matches = timeRegex.findAll(line).toList()
            if (matches.isNotEmpty()) {
                hasAnyTimestamp = true
                val lyricsText = timeRegex.replace(line, "").trim()
                var lineFirstMs = -1L

                matches.forEachIndexed { idx, match ->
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
                    if (idx == 0) lineFirstMs = totalMs

                    if (lyricsText.isNotBlank()) {
                        parsedLines.add(LyricLine(timestampMs = totalMs, text = lyricsText))
                    }
                }
                if (lineFirstMs >= 0L) {
                    lastKnownTimestamp = lineFirstMs
                }
            } else {
                parsedLines.add(LyricLine(timestampMs = lastKnownTimestamp, text = line))
            }
        }

        if (parsedLines.isEmpty()) return null

        return ParsedLyrics(
            rawText = cleaned,
            lines = parsedLines,
            isSynced = hasAnyTimestamp
        )
    }

    /**
     * MP4 Atom Parser for M4A / ALAC / AAC / MP4 files.
     * Scans top-level atoms and locates moov -> udta -> meta -> ilst -> ©lyr -> data.
     */
    private fun parseMp4Lyrics(file: File): String? {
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
                    var headerSize = 8L

                    if (size == 1L) {
                        if (pos + 16 > fileLen) break
                        size = raf.readLong()
                        headerSize = 16L
                    } else if (size == 0L) {
                        size = fileLen - pos
                    }

                    if (size < headerSize) break

                    val typeStr = String(typeBytes, Charsets.ISO_8859_1)
                    if (typeStr == "moov") {
                        val lyrics = scanMp4Container(raf, pos + headerSize, (pos + size).coerceAtMost(fileLen))
                        if (!lyrics.isNullOrBlank()) return lyrics
                    }

                    pos += size
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun scanMp4Container(raf: RandomAccessFile, startPos: Long, endPos: Long): String? {
        var pos = startPos
        var guard = 0
        while (pos + 8 <= endPos && guard < 256) {
            guard++
            raf.seek(pos)
            var size = raf.readInt().toLong() and 0xFFFFFFFFL
            val typeBytes = ByteArray(4)
            raf.readFully(typeBytes)
            var headerSize = 8L

            if (size == 1L) {
                if (pos + 16 > endPos) break
                size = raf.readLong()
                headerSize = 16L
            } else if (size == 0L) {
                size = endPos - pos
            }

            if (size < headerSize) break

            val boxEnd = (pos + size).coerceAtMost(endPos)
            val isLyrAtom = (typeBytes[0] == 0xA9.toByte() || typeBytes[0] == '©'.code.toByte()) &&
                    typeBytes[1] == 'l'.code.toByte() &&
                    typeBytes[2] == 'y'.code.toByte() &&
                    typeBytes[3] == 'r'.code.toByte()

            if (isLyrAtom) {
                val lyricsStr = extractMp4DataBoxText(raf, pos + headerSize, boxEnd)
                if (!lyricsStr.isNullOrBlank()) return lyricsStr
            } else {
                val typeStr = String(typeBytes, Charsets.ISO_8859_1)
                if (typeStr == "udta" || typeStr == "ilst") {
                    val res = scanMp4Container(raf, pos + headerSize, boxEnd)
                    if (!res.isNullOrBlank()) return res
                } else if (typeStr == "meta") {
                    val res = scanMp4Container(raf, (pos + headerSize + 4).coerceAtMost(boxEnd), boxEnd)
                    if (!res.isNullOrBlank()) return res
                }
            }

            pos += size
        }
        return null
    }

    private fun extractMp4DataBoxText(raf: RandomAccessFile, startPos: Long, endPos: Long): String? {
        var pos = startPos
        var guard = 0
        while (pos + 8 <= endPos && guard < 16) {
            guard++
            raf.seek(pos)
            var size = raf.readInt().toLong() and 0xFFFFFFFFL
            val typeBytes = ByteArray(4)
            raf.readFully(typeBytes)
            val typeStr = String(typeBytes, Charsets.ISO_8859_1)
            var headerSize = 8L

            if (size == 1L) {
                if (pos + 16 > endPos) break
                size = raf.readLong()
                headerSize = 16L
            } else if (size == 0L) {
                size = endPos - pos
            }

            if (size < headerSize) break

            if (typeStr == "data") {
                val payloadStart = pos + 16
                val payloadLen = ((pos + size) - payloadStart).toInt().coerceIn(0, 128 * 1024)
                if (payloadLen > 0 && payloadStart + payloadLen <= endPos) {
                    val payloadBytes = ByteArray(payloadLen)
                    raf.seek(payloadStart)
                    raf.readFully(payloadBytes)
                    val text = decodeBytesAutoCharset(payloadBytes)
                    if (text.isNotBlank()) return text
                }
            }
            pos += size
        }

        val rawLen = (endPos - startPos).toInt().coerceIn(0, 128 * 1024)
        if (rawLen > 0) {
            val payloadBytes = ByteArray(rawLen)
            raf.seek(startPos)
            raf.readFully(payloadBytes)
            val text = decodeBytesAutoCharset(payloadBytes)
            if (text.isNotBlank()) return text
        }
        return null
    }

    /**
     * ID3v2 Tag Parser for MP3, WAV, AIFF files.
     * Parses USLT and SYLT frames directly.
     */
    private fun parseId3Lyrics(file: File): String? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(10)
                if (raf.read(header) < 10) return null
                if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                    return null
                }

                val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
                        ((header[7].toInt() and 0x7F) shl 14) or
                        ((header[8].toInt() and 0x7F) shl 7) or
                        (header[9].toInt() and 0x7F)

                if (tagSize <= 0) return null

                val tagBytes = ByteArray(tagSize.coerceAtMost(2 * 1024 * 1024))
                raf.readFully(tagBytes)

                val contentStr = String(tagBytes, Charsets.ISO_8859_1)
                val usltIdx = contentStr.indexOf("USLT")
                if (usltIdx >= 0 && usltIdx + 10 < tagBytes.size) {
                    val frameSize = (tagBytes[usltIdx + 4].toInt() and 0xFF shl 24) or
                            (tagBytes[usltIdx + 5].toInt() and 0xFF shl 16) or
                            (tagBytes[usltIdx + 6].toInt() and 0xFF shl 8) or
                            (tagBytes[usltIdx + 7].toInt() and 0xFF)
                    if (frameSize in 4..524288 && usltIdx + 10 + frameSize <= tagBytes.size) {
                        val frameData = tagBytes.copyOfRange(usltIdx + 10, usltIdx + 10 + frameSize)
                        val text = parseUsltFrame(frameData)
                        if (!text.isNullOrBlank()) return text
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Vorbis Comment Parser for FLAC, OGG, OPUS files.
     */
    private fun parseVorbisLyrics(file: File): String? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length().coerceAtMost(2 * 1024 * 1024L)
                val buf = ByteArray(len.toInt())
                raf.readFully(buf)

                val content = String(buf, Charsets.ISO_8859_1)
                val tagKeys = listOf("LYRICS=", "UNSYNCEDLYRICS=", "SYNCEDLYRICS=", "LYRICS_SYNC=")

                for (key in tagKeys) {
                    val idx = content.indexOf(key, ignoreCase = true)
                    if (idx >= 0 && idx + key.length < buf.size) {
                        val valStart = idx + key.length
                        var valEnd = valStart
                        while (valEnd < buf.size && buf[valEnd] != 0.toByte() && buf[valEnd] != '\n'.code.toByte()) {
                            valEnd++
                        }
                        val valBytes = buf.copyOfRange(valStart, valEnd)
                        val text = decodeBytesAutoCharset(valBytes)
                        if (text.isNotBlank()) return text
                    }
                }
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseRawTagsFallback(file: File): String? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length().coerceAtMost(1024 * 1024L)
                val buf = ByteArray(len.toInt())
                raf.readFully(buf)

                val content = String(buf, Charsets.ISO_8859_1)

                val usltIdx = content.indexOf("USLT")
                if (usltIdx >= 0 && (usltIdx + 10) < buf.size) {
                    val frameSize = (buf[usltIdx + 4].toInt() and 0xFF shl 24) or
                            (buf[usltIdx + 5].toInt() and 0xFF shl 16) or
                            (buf[usltIdx + 6].toInt() and 0xFF shl 8) or
                            (buf[usltIdx + 7].toInt() and 0xFF)
                    if (frameSize in 4..262144 && (usltIdx + 10 + frameSize) <= buf.size) {
                        val frameData = buf.copyOfRange(usltIdx + 10, usltIdx + 10 + frameSize)
                        val text = parseUsltFrame(frameData)
                        if (!text.isNullOrBlank()) return text
                    }
                }

                val lyricsTagIdx = content.indexOf("LYRICS=", ignoreCase = true)
                if (lyricsTagIdx >= 0 && (lyricsTagIdx + 7) < buf.size) {
                    val endIdx = content.indexOf('\u0000', lyricsTagIdx)
                    val rawBytes = if (endIdx > lyricsTagIdx) {
                        buf.copyOfRange(lyricsTagIdx + 7, endIdx)
                    } else {
                        buf.copyOfRange(lyricsTagIdx + 7, (lyricsTagIdx + 1000).coerceAtMost(buf.size))
                    }
                    val rawStr = decodeBytesAutoCharset(rawBytes)
                    if (rawStr.isNotBlank()) return rawStr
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
            if (encoding == 3 || encoding == 0) {
                // Check if payload is actually UTF-8 encoded text (e.g. Hindi Devanagari)
                val payloadBytes = data.copyOfRange(pos, data.size)
                decodeBytesAutoCharset(payloadBytes)
            } else {
                String(data, pos, data.size - pos, charset)
            }
        } catch (_: Exception) {
            null
        }
        return cleanRawLyrics(str)
    }
}