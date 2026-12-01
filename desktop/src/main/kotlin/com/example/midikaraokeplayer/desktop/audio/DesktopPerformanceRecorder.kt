package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver
import java.awt.Desktop
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * Vocal Performance Recorder & Playback Engine for :desktop.
 * Mirrors :app's KaraokePerformanceRecorder:
 * - Saves timestamped 44.1 kHz 16-bit mono PCM `.wav` files into Recordings/
 * - Tracks live recording state & finalized RIFF/WAVE headers
 * - Provides non-blocking playback, listing, deletion, and folder opening
 */
class DesktopPerformanceRecorder(
    private val recordingsDirProvider: () -> File = { defaultRecordingsDirectory() }
) {
    data class RecordingEntry(
        val file: File,
        val name: String,
        val sizeBytes: Long,
        val durationSeconds: Double,
        val lastModifiedMs: Long
    )

    companion object {
        const val SAMPLE_RATE = 44100
        const val CHANNELS = 1
        const val BITS_PER_SAMPLE = 16
        const val BYTE_RATE = SAMPLE_RATE * CHANNELS * (BITS_PER_SAMPLE / 8)
        const val WAV_HEADER_SIZE = 44

        fun defaultRecordingsDirectory(): File {
            val userHome = System.getProperty("user.home") ?: ""
            if (userHome.isNotBlank()) {
                val docsDir = File(userHome, "Documents/BosSing/Recordings")
                if (docsDir.exists() || docsDir.mkdirs()) return docsDir
            }
            val appDir = DesktopAppDirectoryResolver.resolveAppRootDir()
            val appRec = File(appDir, "Recordings")
            if (appRec.exists() || appRec.mkdirs()) return appRec

            val localAppData = System.getenv("LOCALAPPDATA")
            val fallback = if (!localAppData.isNullOrBlank()) {
                File(localAppData, "BosSingKaraokePC/Recordings")
            } else {
                File("Recordings")
            }
            fallback.mkdirs()
            return fallback
        }

        fun createWavHeader(
            totalAudioLen: Long,
            sampleRate: Int = SAMPLE_RATE,
            channels: Int = CHANNELS,
            bitsPerSample: Int = BITS_PER_SAMPLE
        ): ByteArray {
            val safeAudioLen = totalAudioLen.coerceAtLeast(0L)
            val totalDataLen = safeAudioLen + 36L
            val blockAlign = channels * (bitsPerSample / 8)
            val byteRate = sampleRate.toLong() * blockAlign.toLong()

            val header = ByteArray(WAV_HEADER_SIZE)
            header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
            header[4] = (totalDataLen and 0xff).toByte()
            header[5] = ((totalDataLen shr 8) and 0xff).toByte()
            header[6] = ((totalDataLen shr 16) and 0xff).toByte()
            header[7] = ((totalDataLen shr 24) and 0xff).toByte()
            header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
            header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
            header[20] = 1; header[21] = 0
            header[22] = channels.toByte(); header[23] = 0
            header[24] = (sampleRate.toLong() and 0xff).toByte()
            header[25] = ((sampleRate.toLong() shr 8) and 0xff).toByte()
            header[26] = ((sampleRate.toLong() shr 16) and 0xff).toByte()
            header[27] = ((sampleRate.toLong() shr 24) and 0xff).toByte()
            header[28] = (byteRate and 0xff).toByte()
            header[29] = ((byteRate shr 8) and 0xff).toByte()
            header[30] = ((byteRate shr 16) and 0xff).toByte()
            header[31] = ((byteRate shr 24) and 0xff).toByte()
            header[32] = blockAlign.toByte(); header[33] = 0
            header[34] = bitsPerSample.toByte(); header[35] = 0
            header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
            header[40] = (safeAudioLen and 0xff).toByte()
            header[41] = ((safeAudioLen shr 8) and 0xff).toByte()
            header[42] = ((safeAudioLen shr 16) and 0xff).toByte()
            header[43] = ((safeAudioLen shr 24) and 0xff).toByte()
            return header
        }
    }

    private val recordLock = Any()
    private val playbackLock = Any()

    val isRecording = AtomicBoolean(false)
    val isPlayingBack = AtomicBoolean(false)
    private val playbackGeneration = AtomicLong(0L)

    @Volatile
    var currentRecordingFile: File? = null
        private set

    @Volatile
    var playingFilePath: String? = null
        private set

    @Volatile
    var recordingStartMs: Long = 0L
        private set

    var onStateChanged: (() -> Unit)? = null

    private var outputStream: BufferedOutputStream? = null
    private var totalAudioLen: Long = 0L
    private var byteScratch = ByteArray(4096)
    private var playbackLine: SourceDataLine? = null
    private var playbackThread: Thread? = null

    fun getRecordingsDir(): File {
        val dir = recordingsDirProvider()
        if (!dir.exists()) {
            try { dir.mkdirs() } catch (_: Exception) {}
        }
        return dir
    }

    fun startRecording(songTitle: String? = null): File? {
        val started = synchronized(recordLock) {
            if (isRecording.get()) return currentRecordingFile
            try {
                val dir = getRecordingsDir()
                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val cleanTitle = songTitle
                    ?.trim()
                    ?.replace(Regex("[^a-zA-Z0-9_-]+"), "_")
                    ?.trim('_')
                    ?.take(30)
                val baseName = if (!cleanTitle.isNullOrBlank()) {
                    "REC_${timeStamp}_$cleanTitle"
                } else {
                    "REC_$timeStamp"
                }
                var candidate = File(dir, "$baseName.wav")
                var suffix = 1
                while (candidate.exists()) {
                    candidate = File(dir, "${baseName}_$suffix.wav")
                    suffix++
                }
                val fos = BufferedOutputStream(FileOutputStream(candidate), 16384)
                fos.write(ByteArray(WAV_HEADER_SIZE))
                outputStream = fos
                currentRecordingFile = candidate
                totalAudioLen = 0L
                recordingStartMs = System.currentTimeMillis()
                isRecording.set(true)
                candidate
            } catch (_: Exception) {
                try { outputStream?.close() } catch (_: Exception) {}
                outputStream = null
                currentRecordingFile = null
                isRecording.set(false)
                null
            }
        }
        if (started != null) {
            onStateChanged?.invoke()
        }
        return started
    }

    fun writePcmData(data: ShortArray, length: Int = data.size) {
        if (!isRecording.get()) return
        val safeLen = length.coerceIn(0, data.size)
        if (safeLen <= 0) return

        synchronized(recordLock) {
            val stream = outputStream ?: return
            if (!isRecording.get()) return
            val byteCount = safeLen * 2
            if (byteScratch.size < byteCount) {
                byteScratch = ByteArray(byteCount)
            }
            for (i in 0 until safeLen) {
                val v = data[i].toInt()
                byteScratch[i * 2] = (v and 0xFF).toByte()
                byteScratch[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
            }
            try {
                stream.write(byteScratch, 0, byteCount)
                totalAudioLen += byteCount.toLong()
            } catch (_: Exception) {
                // Keep capture resilient if storage write fails
            }
        }
    }

    fun stopRecording(): File? {
        val finalized = synchronized(recordLock) {
            if (!isRecording.getAndSet(false)) return null
            val file = currentRecordingFile
            try {
                outputStream?.flush()
                outputStream?.close()
            } catch (_: Exception) {}
            outputStream = null

            if (file != null && file.exists()) {
                try {
                    val header = createWavHeader(
                        totalAudioLen = totalAudioLen,
                        sampleRate = SAMPLE_RATE,
                        channels = CHANNELS,
                        bitsPerSample = BITS_PER_SAMPLE
                    )
                    RandomAccessFile(file, "rw").use { raf ->
                        raf.seek(0L)
                        raf.write(header)
                    }
                } catch (_: Exception) {}
            }
            file
        }
        onStateChanged?.invoke()
        return finalized
    }

    fun listRecordings(): List<RecordingEntry> {
        val dir = getRecordingsDir()
        val files = dir.listFiles { f ->
            f.isFile && f.extension.equals("wav", ignoreCase = true) && f.length() >= WAV_HEADER_SIZE
        } ?: return emptyList()

        val activeRecPath = if (isRecording.get()) currentRecordingFile?.absolutePath else null
        return files
            .filter { it.absolutePath != activeRecPath }
            .sortedByDescending { it.lastModified() }
            .map { f ->
                val audioBytes = (f.length() - WAV_HEADER_SIZE).coerceAtLeast(0L)
                val durationSec = audioBytes.toDouble() / BYTE_RATE.toDouble()
                RecordingEntry(
                    file = f,
                    name = f.name,
                    sizeBytes = f.length(),
                    durationSeconds = durationSec,
                    lastModifiedMs = f.lastModified()
                )
            }
    }

    fun playRecording(file: File, onComplete: (() -> Unit)? = null): Boolean {
        if (!file.exists() || !file.isFile || file.length() <= WAV_HEADER_SIZE) return false
        stopPlayback()

        val gen = playbackGeneration.incrementAndGet()
        synchronized(playbackLock) {
            isPlayingBack.set(true)
            playingFilePath = file.absolutePath
            playbackThread = Thread({
                var line: SourceDataLine? = null
                try {
                    BufferedInputStream(FileInputStream(file)).use { bis ->
                        AudioSystem.getAudioInputStream(bis).use { baseAis ->
                            val baseFmt = baseAis.format
                            val targetFormat = AudioFormat(
                                AudioFormat.Encoding.PCM_SIGNED,
                                baseFmt.sampleRate,
                                16,
                                baseFmt.channels.coerceIn(1, 2),
                                baseFmt.channels.coerceIn(1, 2) * 2,
                                baseFmt.sampleRate,
                                false
                            )
                            val ais = if (baseFmt.encoding == AudioFormat.Encoding.PCM_SIGNED &&
                                baseFmt.sampleSizeInBits == 16 &&
                                !baseFmt.isBigEndian
                            ) {
                                baseAis
                            } else {
                                AudioSystem.getAudioInputStream(targetFormat, baseAis)
                            }
                            ais.use { pcmStream ->
                                val srcFmt = pcmStream.format
                                val stereoFmt = AudioFormat(
                                    AudioFormat.Encoding.PCM_SIGNED,
                                    srcFmt.sampleRate,
                                    16,
                                    2,
                                    4,
                                    srcFmt.sampleRate,
                                    false
                                )
                                val preferredFormats = if (srcFmt.channels == 1) {
                                    listOf(stereoFmt, srcFmt)
                                } else {
                                    listOf(srcFmt)
                                }
                                val opened = DesktopAudioDeviceHelper.openSourceDataLine(
                                    preferredFormats = preferredFormats,
                                    bufferSizeBytes = 8192
                                ) ?: throw IllegalStateException("No audio output device available")
                                line = opened.first
                                val needMonoToStereoUpmix = (srcFmt.channels == 1 && opened.second.channels == 2)
                                synchronized(playbackLock) {
                                    if (playbackGeneration.get() != gen) {
                                        line!!.close()
                                        return@use
                                    }
                                    playbackLine = line
                                }
                                val buf = ByteArray(4096)
                                while (playbackGeneration.get() == gen && !Thread.currentThread().isInterrupted) {
                                    val read = pcmStream.read(buf, 0, buf.size)
                                    if (read <= 0) break
                                    if (needMonoToStereoUpmix) {
                                        val stereo = DesktopAudioDeviceHelper.upmixMono16LeToStereo16Le(buf, read)
                                        line!!.write(stereo, 0, stereo.size)
                                    } else {
                                        line!!.write(buf, 0, read)
                                    }
                                }
                                if (playbackGeneration.get() == gen) {
                                    line!!.drain()
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    System.err.println("⚠️ Recording playback warning: ${e.message}")
                } finally {
                    try { line?.stop() } catch (_: Exception) {}
                    try { line?.close() } catch (_: Exception) {}
                    var changed = false
                    synchronized(playbackLock) {
                        if (playbackLine === line) playbackLine = null
                        if (playbackGeneration.get() == gen) {
                            isPlayingBack.set(false)
                            playingFilePath = null
                            changed = true
                        }
                    }
                    if (changed) {
                        onComplete?.invoke()
                        onStateChanged?.invoke()
                    }
                }
            }, "BosSingRecorderPlayback").apply {
                isDaemon = true
                start()
            }
        }
        onStateChanged?.invoke()
        return true
    }

    fun stopPlayback() {
        val wasPlaying = isPlayingBack.get() || playingFilePath != null
        playbackGeneration.incrementAndGet()
        synchronized(playbackLock) {
            isPlayingBack.set(false)
            playingFilePath = null
            try {
                playbackLine?.stop()
                playbackLine?.flush()
                playbackLine?.close()
            } catch (_: Exception) {}
            playbackLine = null
            playbackThread?.interrupt()
            playbackThread = null
        }
        if (wasPlaying) {
            onStateChanged?.invoke()
        }
    }

    fun deleteRecording(file: File): Boolean {
        if (isRecording.get() && currentRecordingFile?.absolutePath == file.absolutePath) {
            return false
        }
        if (playingFilePath == file.absolutePath) {
            stopPlayback()
        }
        val deleted = try {
            file.exists() && file.delete()
        } catch (_: Exception) {
            false
        }
        if (deleted) {
            onStateChanged?.invoke()
        }
        return deleted
    }

    fun openRecordingsFolder(): Boolean {
        val dir = getRecordingsDir()
        return try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(dir)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun close() {
        stopRecording()
        stopPlayback()
    }
}
