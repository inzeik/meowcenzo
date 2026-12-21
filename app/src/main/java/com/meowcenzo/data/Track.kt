package com.meowcenzo.data

data class Track(
    val id: Long = 0L,
    val path: String,
    val fileName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val codecInfo: String = "",
    val customCoverPath: String? = null
)

fun safeDurationMs(raw: Long): Long =
    if (raw in 1L..86_400_000L) raw else 0L

fun safePositionMs(raw: Long): Long =
    if (raw in 0L..86_400_000L) raw else 0L