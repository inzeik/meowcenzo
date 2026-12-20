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