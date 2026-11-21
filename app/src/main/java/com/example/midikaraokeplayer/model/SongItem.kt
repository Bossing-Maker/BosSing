package com.example.midikaraokeplayer.model

import android.net.Uri
import java.util.UUID

/**
 * Supported song media types in the karaoke library.
 */
enum class SongMediaType(val label: String) {
    MIDI("MIDI"),
    MP4("MP4 Video"),
    BOS_SING("BosSing Songbook"),
    CUSTOM_BLOB("Custom Library")
}

/**
 * Represents a persistent song in the karaoke library / songbook.
 *
 * @param songNumber Optional 1-based song number from songbook catalog (for remote control / dial pad).
 * @param isAvailable Whether this song has confirmed playable media on the device.
 * @param blobOffset Byte offset of this song in custom `songs.blob` (relative to byte 6).
 * @param blobLength Byte length of the MIDI data in `songs.blob`.
 */
data class SongItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val artist: String = "Unknown Artist",
    val uriString: String,
    val mediaType: SongMediaType = SongMediaType.MIDI,
    val fileSizeFormatted: String = "",
    val durationFormatted: String = "--:--",
    val isFavorite: Boolean = false,
    val dateAdded: Long = System.currentTimeMillis(),
    val lastPlayedTimestamp: Long = 0L,
    val songNumber: Int? = null,
    val isAvailable: Boolean = true,
    val blobOffset: Long = 0L,
    val blobLength: Int = 0,
    val reservedBy: String? = null
) {
    val uri: Uri get() = Uri.parse(uriString)
}

/**
 * Sorting options for browsing the songbook.
 */
enum class SongSortOption(val label: String) {
    TITLE_ASC("Title (A-Z)"),
    TITLE_DESC("Title (Z-A)"),
    ARTIST_ASC("Artist (A-Z)"),
    DATE_ADDED_DESC("Recently Added"),
    SONG_NUMBER_ASC("Song # (1-9)")
}

/**
 * Navigation tabs within the Song Library dialog.
 */
enum class SongLibraryTab(val label: String) {
    ALL("All Songs"),
    FAVORITES("Favorites"),
    RECENT("Recently Played"),
    QUEUE("Queue"),
    SONGBOOK("Songbook")
}
