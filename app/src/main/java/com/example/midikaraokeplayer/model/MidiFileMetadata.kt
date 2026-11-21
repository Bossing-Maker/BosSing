package com.example.midikaraokeplayer.model

import android.net.Uri

/**
 * Represents the selected MIDI file information and validation status.
 */
data class MidiFileMetadata(
    val uri: Uri,
    val fileName: String,
    val fileSizeFormatted: String,
    val format: MidiFormat,
    val trackCount: Int,
    val durationFormatted: String = "--:--",
    val title: String = com.example.midikaraokeplayer.library.SongNameParser.parse(fileName).title.ifEmpty {
        fileName.substringBeforeLast('.')
    }
)

enum class MidiFormat(val label: String) {
    FORMAT_0("Type 0 (Single Track)"),
    FORMAT_1("Type 1 (Synchronous Tracks)"),
    FORMAT_2("Type 2 (Asynchronous Tracks)"),
    UNKNOWN("Standard MIDI")
}
