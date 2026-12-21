package com.meowcenzo.data

import java.io.File
import java.io.RandomAccessFile

/** Real bit depth and sample rate of an ALAC file, or null if it is not ALAC. */
fun readAlacInfo(file: File): Pair<Int, Int>? = try {
    RandomAccessFile(file, "r").use { raf ->
        var pos = 0L
        var result: Pair<Int, Int>? = null
        while (pos + 8 <= raf.length()) {
            raf.seek(pos)
            var size = raf.readInt().toLong() and 0xFFFFFFFFL
            val type = ByteArray(4).also { raf.readFully(it) }.toString(Charsets.ISO_8859_1)
            var header = 8L
            if (size == 1L) { size = raf.readLong(); header = 16L }
            if (size == 0L) size = raf.length() - pos
            if (size < header) break
            if (type == "moov") {
                if (size < 64_000_000L) {
                    val moov = ByteArray((size - header).toInt()).also { raf.readFully(it) }
                    result = findCookie(moov)
                }
                break
            }
            pos += size
        }
        result
    }
} catch (_: Exception) {
    null
}

// The container's own sample size field is often 16 even for 24-bit audio,
// so read the 36 or 60 byte ALAC "magic cookie" box instead.
private fun findCookie(b: ByteArray): Pair<Int, Int>? {
    fun u(i: Int) = b[i].toInt() and 0xFF
    fun int(i: Int) = (u(i) shl 24) or (u(i + 1) shl 16) or (u(i + 2) shl 8) or u(i + 3)
    for (i in 4..b.size - 32) {
        if (b[i] == 'a'.code.toByte() && b[i + 1] == 'l'.code.toByte() &&
            b[i + 2] == 'a'.code.toByte() && b[i + 3] == 'c'.code.toByte() &&
            int(i - 4) in intArrayOf(36, 60)
        ) {
            val bits = u(i + 13)
            val rate = int(i + 28)
            if (bits in 16..32 && rate in 8000..768000) return bits to rate
        }
    }
    return null
}