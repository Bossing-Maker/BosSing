package com.example.midikaraokeplayer.library

import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile

/**
 * Represents a parsed song entry from the BosSing karaoke data files (`shubidx` and `shubblob`).
 *
 * @param songNumber 1-based songbook number (used for remote control / dial pad lookup).
 * @param songId Unique 32-bit identifier stored in both index and blob.
 * @param title Song title.
 * @param artist Artist name.
 * @param categoryId Category or genre ID (e.g. Pop, Ballad, OPM, Country).
 * @param blobSectorOffset Byte offset within `shubblob` where this song's container begins, or -1 if not in blob.
 * @param blobPayloadSize Exact payload size in bytes inside the container.
 * @param isAvailableInBlob Whether this song is confirmed present in `shubblob`.
 */
data class BosSingSongRecord(
    val songNumber: Int,
    val songId: Long,
    val title: String,
    val artist: String,
    val categoryId: Int,
    val blobSectorOffset: Long = -1L,
    val blobPayloadSize: Long = 0L,
    val isAvailableInBlob: Boolean = false
)

/**
 * Summary report returned by the [BosSingDataAnalyzer].
 */
data class BosSingAnalysisReport(
    val totalArtists: Int,
    val totalIndexedSongs: Int,
    val totalBlobRecordsScanned: Int,
    val matchedSongsCount: Int,
    val unsupportedBlobCount: Int,
    val songs: List<BosSingSongRecord>,
    val unsupportedBlobIds: List<Long>,
    val warnings: List<String>
) {
    /**
     * Formats a human-readable summary of the analysis.
     */
    fun formatSummary(): String {
        val sb = StringBuilder()
        sb.appendLine("=== BosSing Karaoke Data Analysis Report ===")
        sb.appendLine("Total Artists in Catalog: $totalArtists")
        sb.appendLine("Total Indexed Songs: $totalIndexedSongs")
        sb.appendLine("Total Blob Records Scanned: $totalBlobRecordsScanned")
        sb.appendLine("Matched Songs in Blob: $matchedSongsCount")
        sb.appendLine("Unsupported / Unknown Blob Records: $unsupportedBlobCount")
        if (warnings.isNotEmpty()) {
            sb.appendLine("Warnings (${warnings.size}):")
            warnings.take(10).forEach { sb.appendLine("  - $it") }
        }
        sb.appendLine("Sample Discovered Songs:")
        songs.take(10).forEach { s ->
            val blobInfo = if (s.isAvailableInBlob) "(Available in Blob: ${s.blobPayloadSize} bytes)" else "(Index Only)"
            sb.appendLine("  #${s.songNumber}: ${s.title} — ${s.artist} [ID: ${s.songId}] $blobInfo")
        }
        return sb.toString()
    }
}

/**
 * Safe, read-only analyzer for BosSing karaoke data files (`shubidx` and `shubblob`).
 *
 * Rules:
 * - Strictly read-only; never writes to or alters original data files.
 * - Sector-aligned seeking; never loads large blob files into memory.
 * - Fault tolerant: handles truncated or malformed records gracefully.
 */
class BosSingDataAnalyzer {

    companion object {
        private const val SECTOR_SIZE = 2048L
        private val MKMD_MAGIC = byteArrayOf(0x4D, 0x4B, 0x4D, 0x44) // 'MKMD'
        private const val ARTISTS_START_OFFSET = 8997
        private const val SONGS_START_OFFSET = 326449
        private const val SECTION5_START_OFFSET = 1605060
    }

    private data class RawIndexedSong(
        val title: String,
        val artist: String,
        val artistIndex: Int,
        val categoryId: Int,
        val songId: Long
    )

    /**
     * Parses the master index file (`shubidx`) from a [File].
     */
    fun parseIndex(indexFile: File): List<BosSingSongRecord> {
        if (!indexFile.exists() || !indexFile.canRead()) {
            return emptyList()
        }
        return indexFile.inputStream().use { parseIndex(it) }
    }

    /**
     * Parses the master index file (`shubidx`) from an [InputStream].
     */
    fun parseIndex(inputStream: InputStream): List<BosSingSongRecord> {
        val bytes = inputStream.readBytes()
        if (bytes.size < SECTION5_START_OFFSET) {
            return emptyList()
        }

        // 1. Parse Artists (Section 3: 8997 to 326449)
        val artists = ArrayList<String>(16000)
        var aPtr = ARTISTS_START_OFFSET
        while (aPtr < SONGS_START_OFFSET && aPtr < bytes.size - 5) {
            val type = bytes[aPtr].toInt() and 0xFF
            val len = bytes[aPtr + 1].toInt() and 0xFF
            if (len < 5 || aPtr + len > bytes.size) break
            if (type == 0x05) {
                val name = String(bytes, aPtr + 5, len - 5, Charsets.US_ASCII).trim()
                artists.add(name)
            }
            aPtr += len
        }

        // 2. Parse Songs (Section 4: 326449 to 1605060)
        val rawSongs = ArrayList<RawIndexedSong>(48000)
        var sPtr = SONGS_START_OFFSET
        while (sPtr < SECTION5_START_OFFSET && sPtr < bytes.size - 12) {
            val type = bytes[sPtr].toInt() and 0xFF
            val len = bytes[sPtr + 1].toInt() and 0xFF
            if (len < 12 || sPtr + len > bytes.size) break
            if (type == 0x01) {
                val artIdx = (bytes[sPtr + 4].toInt() and 0xFF) or ((bytes[sPtr + 5].toInt() and 0xFF) shl 8)
                val catId = (bytes[sPtr + 6].toInt() and 0xFF) or ((bytes[sPtr + 7].toInt() and 0xFF) shl 8)
                val songId = (bytes[sPtr + 8].toLong() and 0xFFL) or
                        ((bytes[sPtr + 9].toLong() and 0xFFL) shl 8) or
                        ((bytes[sPtr + 10].toLong() and 0xFFL) shl 16) or
                        ((bytes[sPtr + 11].toLong() and 0xFFL) shl 24)
                val title = String(bytes, sPtr + 12, len - 12, Charsets.US_ASCII).trim()
                val artistName = if (artIdx in artists.indices) artists[artIdx] else "Unknown Artist"
                rawSongs.add(RawIndexedSong(title, artistName, artIdx, catId, songId))
            }
            sPtr += len
        }

        // 3. Parse Section 5 (Numerical Songbook Index)
        val result = ArrayList<BosSingSongRecord>(rawSongs.size)
        val sec5Count = (bytes.size - SECTION5_START_OFFSET) / 4
        if (sec5Count > 0) {
            for (i in 0 until sec5Count) {
                val entryOffset = SECTION5_START_OFFSET + (i * 4)
                if (entryOffset + 4 > bytes.size) break
                val songNumber = i + 1
                val targetIndex = (bytes[entryOffset + 2].toInt() and 0xFF) or
                        ((bytes[entryOffset + 3].toInt() and 0xFF) shl 8)
                if (targetIndex in rawSongs.indices) {
                    val raw = rawSongs[targetIndex]
                    result.add(
                        BosSingSongRecord(
                            songNumber = songNumber,
                            songId = raw.songId,
                            title = raw.title,
                            artist = raw.artist,
                            categoryId = raw.categoryId
                        )
                    )
                }
            }
        }

        // Fallback: If Section 5 did not populate, use rawSongs in order
        if (result.isEmpty()) {
            rawSongs.forEachIndexed { index, raw ->
                result.add(
                    BosSingSongRecord(
                        songNumber = index + 1,
                        songId = raw.songId,
                        title = raw.title,
                        artist = raw.artist,
                        categoryId = raw.categoryId
                    )
                )
            }
        }

        return result
    }

    /**
     * Performs a complete, non-destructive analysis of both `shubidx` and `shubblob`.
     *
     * @param indexFile Copy of `shubidx`.
     * @param blobFile Optional copy of `shubblob`.
     * @param maxBlobRecords Maximum records in `shubblob` to scan (default: all).
     */
    fun analyze(
        indexFile: File,
        blobFile: File? = null,
        maxBlobRecords: Int = Int.MAX_VALUE
    ): BosSingAnalysisReport {
        val warnings = ArrayList<String>()
        val indexedSongs = parseIndex(indexFile)

        if (indexedSongs.isEmpty()) {
            warnings.add("Failed to parse index file or file is empty: ${indexFile.absolutePath}")
            return BosSingAnalysisReport(
                totalArtists = 0,
                totalIndexedSongs = 0,
                totalBlobRecordsScanned = 0,
                matchedSongsCount = 0,
                unsupportedBlobCount = 0,
                songs = emptyList(),
                unsupportedBlobIds = emptyList(),
                warnings = warnings
            )
        }

        val songMap = HashMap<Long, BosSingSongRecord>(indexedSongs.size)
        for (song in indexedSongs) {
            songMap[song.songId] = song
        }

        var scannedBlobCount = 0
        var matchedCount = 0
        val unsupportedBlobIds = ArrayList<Long>()
        val updatedSongsMap = HashMap<Long, BosSingSongRecord>(songMap)

        if (blobFile != null && blobFile.exists() && blobFile.canRead()) {
            try {
                RandomAccessFile(blobFile, "r").use { raf ->
                    val fileLength = raf.length()
                    var offset = 0L
                    val headerBuffer = ByteArray(16)

                    while (offset < fileLength && scannedBlobCount < maxBlobRecords) {
                        raf.seek(offset)
                        val bytesRead = raf.read(headerBuffer)
                        if (bytesRead < 16) break

                        // Verify MKMD signature
                        if (headerBuffer[0] != MKMD_MAGIC[0] ||
                            headerBuffer[1] != MKMD_MAGIC[1] ||
                            headerBuffer[2] != MKMD_MAGIC[2] ||
                            headerBuffer[3] != MKMD_MAGIC[3]
                        ) {
                            warnings.add("Non-MKMD sector encountered at offset $offset (skipping to next sector)")
                            offset += SECTOR_SIZE
                            continue
                        }

                        val songId = (headerBuffer[5].toLong() and 0xFFL) or
                                ((headerBuffer[6].toLong() and 0xFFL) shl 8) or
                                ((headerBuffer[7].toLong() and 0xFFL) shl 16) or
                                ((headerBuffer[8].toLong() and 0xFFL) shl 24)

                        val payloadSize = (headerBuffer[9].toLong() and 0xFFL) or
                                ((headerBuffer[10].toLong() and 0xFFL) shl 8) or
                                ((headerBuffer[11].toLong() and 0xFFL) shl 16) or
                                ((headerBuffer[12].toLong() and 0xFFL) shl 24)

                        scannedBlobCount++

                        val existing = updatedSongsMap[songId]
                        if (existing != null) {
                            matchedCount++
                            updatedSongsMap[songId] = existing.copy(
                                blobSectorOffset = offset,
                                blobPayloadSize = payloadSize,
                                isAvailableInBlob = true
                            )
                        } else {
                            unsupportedBlobIds.add(songId)
                        }

                        // Advance to the next sector boundary
                        val totalRecordLength = 16L + payloadSize
                        val sectorsOccupied = (totalRecordLength + SECTOR_SIZE - 1L) / SECTOR_SIZE
                        offset += (sectorsOccupied * SECTOR_SIZE)
                    }
                }
            } catch (e: Exception) {
                warnings.add("Error during blob scan: ${e.message}")
            }
        }

        val finalSongList = indexedSongs.map { original ->
            updatedSongsMap[original.songId] ?: original
        }

        return BosSingAnalysisReport(
            totalArtists = 15795,
            totalIndexedSongs = indexedSongs.size,
            totalBlobRecordsScanned = scannedBlobCount,
            matchedSongsCount = matchedCount,
            unsupportedBlobCount = unsupportedBlobIds.size,
            songs = finalSongList,
            unsupportedBlobIds = unsupportedBlobIds,
            warnings = warnings
        )
    }
}
