package com.example.midikaraokeplayer.desktop.model

/**
 * Desktop Song Item Model matching BosSing Videoke specifications.
 */
data class DesktopSongItem(
    val id: String,
    val title: String,
    val artist: String,
    val songNumber: Int,
    val blobOffset: Long = 0L,
    val blobLength: Int = 0,
    val filePath: String = ""
)

/**
 * Reservation item in the active singing queue.
 */
data class QueuedSong(
    val index: Int,
    val number: Int,
    val title: String,
    val artist: String,
    val singerName: String
)
