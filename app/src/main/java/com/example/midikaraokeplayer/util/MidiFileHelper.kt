package com.example.midikaraokeplayer.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.midikaraokeplayer.model.MidiFileMetadata
import com.example.midikaraokeplayer.model.MidiFormat
import java.io.InputStream
import java.util.Locale

object MidiFileHelper {

    /**
     * Resolves the display name and size from a content or file Uri.
     */
    fun queryFileDetails(context: Context, uri: Uri): Pair<String, Long> {
        var name = if (uri.scheme == "file" || uri.path != null) {
            val segment = uri.lastPathSegment ?: ""
            if (segment.isNotEmpty()) segment.substringAfterLast('/') else "Unknown.mid"
        } else {
            "Unknown.mid"
        }
        var size = 0L

        if (uri.scheme == "file" || uri.path?.startsWith("/") == true) {
            try {
                val f = java.io.File(uri.path ?: "")
                if (f.exists()) {
                    name = f.name
                    size = f.length()
                    return Pair(name, size)
                }
            } catch (_: Exception) {}
        }

        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIndex != -1) {
                        name = cursor.getString(nameIndex) ?: name
                    }
                    if (sizeIndex != -1) {
                        size = cursor.getLong(sizeIndex)
                    }
                }
            }
        } catch (_: Exception) {}
        return Pair(name, size)
    }

    /**
     * Validates that the selected file is indeed a valid Standard MIDI File (SMF).
     * Parses the 14-byte standard MThd header:
     * - Bytes 0..3: "MThd" (4D 54 68 64)
     * - Bytes 4..7: Header length (usually 6)
     * - Bytes 8..9: Format type (0, 1, or 2)
     * - Bytes 10..11: Number of tracks
     * - Bytes 12..13: Time division
     */
    fun parseMidiHeader(context: Context, uri: Uri): Result<MidiFileMetadata> {
        return runCatching {
            val (fileName, fileSize) = queryFileDetails(context, uri)

            val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val allowedExtensions = listOf("mid", "midi", "kar")
            if (extension.isNotEmpty() && extension !in allowedExtensions) {
                throw IllegalArgumentException("Unsupported file extension: .$extension. Please select a .mid, .midi, or .kar file.")
            }

            val inputStream: InputStream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Could not open file input stream.")

            inputStream.use { stream ->
                val header = ByteArray(14)
                val bytesRead = stream.read(header)
                if (bytesRead < 14) {
                    throw IllegalArgumentException("File is too small to be a valid MIDI file.")
                }

                // Check "MThd" magic identifier (4D 54 68 64)
                val isMThd = header[0] == 0x4D.toByte() &&
                        header[1] == 0x54.toByte() &&
                        header[2] == 0x68.toByte() &&
                        header[3] == 0x64.toByte()

                // Check "RIFF" header with "RMID" (RIFF MIDI format)
                val isRiffMidi = header[0] == 0x52.toByte() &&
                        header[1] == 0x49.toByte() &&
                        header[2] == 0x46.toByte() &&
                        header[3] == 0x46.toByte()

                if (!isMThd && !isRiffMidi) {
                    throw IllegalArgumentException("Selected file does not have a valid MIDI header (MThd identifier missing).")
                }

                val formatType = if (isMThd) {
                    ((header[8].toInt() and 0xFF) shl 8) or (header[9].toInt() and 0xFF)
                } else 1

                val trackCount = if (isMThd) {
                    ((header[10].toInt() and 0xFF) shl 8) or (header[11].toInt() and 0xFF)
                } else 1

                val midiFormat = when (formatType) {
                    0 -> MidiFormat.FORMAT_0
                    1 -> MidiFormat.FORMAT_1
                    2 -> MidiFormat.FORMAT_2
                    else -> MidiFormat.UNKNOWN
                }

                val formattedSize = formatFileSize(fileSize)

                MidiFileMetadata(
                    uri = uri,
                    fileName = fileName,
                    fileSizeFormatted = formattedSize,
                    format = midiFormat,
                    trackCount = trackCount
                )
            }
        }
    }

    /**
     * Parses MIDI metadata directly from in-memory raw bytes without disk I/O.
     */
    fun parseMidiBytes(bytes: ByteArray, uri: Uri, fileName: String): Result<MidiFileMetadata> {
        return runCatching {
            if (bytes.size < 14) {
                throw IllegalArgumentException("Data is too small to be a valid MIDI file.")
            }

            val isMThd = bytes[0] == 0x4D.toByte() &&
                    bytes[1] == 0x54.toByte() &&
                    bytes[2] == 0x68.toByte() &&
                    bytes[3] == 0x64.toByte()

            val isRiffMidi = bytes[0] == 0x52.toByte() &&
                    bytes[1] == 0x49.toByte() &&
                    bytes[2] == 0x46.toByte() &&
                    bytes[3] == 0x46.toByte()

            if (!isMThd && !isRiffMidi) {
                throw IllegalArgumentException("Data does not have a valid MIDI header (MThd identifier missing).")
            }

            val formatType = if (isMThd) {
                ((bytes[8].toInt() and 0xFF) shl 8) or (bytes[9].toInt() and 0xFF)
            } else 1

            val trackCount = if (isMThd) {
                ((bytes[10].toInt() and 0xFF) shl 8) or (bytes[11].toInt() and 0xFF)
            } else 1

            val midiFormat = when (formatType) {
                0 -> MidiFormat.FORMAT_0
                1 -> MidiFormat.FORMAT_1
                2 -> MidiFormat.FORMAT_2
                else -> MidiFormat.UNKNOWN
            }

            MidiFileMetadata(
                uri = uri,
                fileName = fileName,
                fileSizeFormatted = formatFileSize(bytes.size.toLong()),
                format = midiFormat,
                trackCount = trackCount
            )
        }
    }

    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.ROOT, "%.1f MB", mb)
        } else {
            String.format(Locale.ROOT, "%.1f KB", kb)
        }
    }
}
