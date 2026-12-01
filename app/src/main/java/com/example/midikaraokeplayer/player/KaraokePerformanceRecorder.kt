package com.example.midikaraokeplayer.player

import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Phase 27: Performance Vocal & Karaoke Audio Recorder.
 * Records live singing performance into `/sdcard/BosSing/Recordings/` using a lock-free
 * background writer queue so real-time audio DSP never stalls on flash I/O.
 */
class KaraokePerformanceRecorder(
    private val context: Context? = null,
    private val sampleRate: Int = KaraokeMicEngine.SAMPLE_RATE,
    private val outputDirOverride: File? = null
) {

    companion object {
        private const val TAG = "KaraokeRecorder"
        private const val WRITE_QUEUE_CAPACITY = 256
        private val STOP_SENTINEL = ByteArray(0)
    }

    private val recordLock = Any()
    val isRecording = AtomicBoolean(false)
    private var currentFile: File? = null
    private var outputStream: FileOutputStream? = null
    private val totalAudioLen = AtomicLong(0L)
    private var writeQueue: ArrayBlockingQueue<ByteArray>? = null
    private var writerThread: Thread? = null
    private val channels = 1
    private val byteRate = sampleRate * channels * 2

    fun getRecordingsDir(): File {
        if (outputDirOverride != null) {
            if (!outputDirOverride.exists()) outputDirOverride.mkdirs()
            return outputDirOverride
        }
        val publicDir = File(Environment.getExternalStorageDirectory(), "BosSing/Recordings")
        if (!publicDir.exists()) publicDir.mkdirs()
        if (publicDir.exists() && publicDir.canWrite()) return publicDir
        val fallback = File(context?.getExternalFilesDir(null) ?: File("."), "Recordings")
        if (!fallback.exists()) fallback.mkdirs()
        return fallback
    }

    fun startRecording(songTitle: String? = null): File? = synchronized(recordLock) {
        if (isRecording.get()) return@synchronized currentFile
        var fos: FileOutputStream? = null
        try {
            val dir = getRecordingsDir()
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val cleanTitle = songTitle?.replace(Regex("[^a-zA-Z0-9_-]"), "_")?.take(30)
            val fileName = if (!cleanTitle.isNullOrBlank()) "REC_${timeStamp}_${cleanTitle}.wav" else "REC_${timeStamp}.wav"
            val file = File(dir, fileName)
            fos = FileOutputStream(file)
            // Write placeholder 44-byte WAV header
            fos.write(ByteArray(44))
            totalAudioLen.set(0L)
            outputStream = fos
            currentFile = file

            val queue = ArrayBlockingQueue<ByteArray>(WRITE_QUEUE_CAPACITY)
            writeQueue = queue
            isRecording.set(true)

            writerThread = Thread {
                try {
                    while (true) {
                        val chunk = queue.take()
                        if (chunk.isEmpty()) break
                        fos.write(chunk)
                        totalAudioLen.addAndGet(chunk.size.toLong())
                    }
                } catch (_: InterruptedException) {
                } catch (e: Exception) {
                    Log.w(TAG, "Error in recorder writer thread: ${e.message}")
                }
            }.apply {
                name = "KaraokeRecorderWriter"
                priority = Thread.NORM_PRIORITY - 1
                isDaemon = true
                start()
            }

            Log.i(TAG, "Recording started (${sampleRate}Hz): ${file.absolutePath}")
            return@synchronized file
        } catch (e: Exception) {
            runCatching { fos?.close() }
            outputStream = null
            writeQueue = null
            writerThread = null
            currentFile = null
            isRecording.set(false)
            Log.e(TAG, "Failed to start recording: ${e.message}", e)
            return@synchronized null
        }
    }

    fun writePcmData(data: ShortArray, length: Int) {
        if (!isRecording.get() || length <= 0) return
        val queue = writeQueue ?: return
        val safeLen = length.coerceAtMost(data.size)
        val bytes = ByteArray(safeLen * 2)
        for (i in 0 until safeLen) {
            val v = data[i].toInt()
            bytes[i * 2] = (v and 0xFF).toByte()
            bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        // Non-blocking enqueue so the real-time audio DSP thread never stalls
        if (!queue.offer(bytes)) {
            Log.w(TAG, "Recorder write queue full, dropping ${bytes.size} bytes")
        }
    }

    fun stopRecording(): File? = synchronized(recordLock) {
        if (!isRecording.get()) return@synchronized null
        isRecording.set(false)
        val queue = writeQueue
        val worker = writerThread
        writeQueue = null
        writerThread = null

        if (queue != null && worker != null) {
            if (!queue.offer(STOP_SENTINEL)) {
                worker.interrupt()
            }
            try {
                worker.join(3000)
            } catch (_: InterruptedException) {}
        }

        val file = currentFile
        currentFile = null
        try {
            outputStream?.flush()
        } catch (e: Exception) {
            Log.w(TAG, "Error flushing recording stream: ${e.message}")
        } finally {
            runCatching { outputStream?.close() }
            outputStream = null
        }

        if (file == null) return@synchronized null

        val recordedAudioBytes = totalAudioLen.get()
        return@synchronized try {
            // Update WAV header with final lengths
            val totalDataLen = recordedAudioBytes + 36
            RandomAccessFile(file, "rw").use { raf ->
                val header = createWavHeader(recordedAudioBytes, totalDataLen, sampleRate.toLong(), channels, byteRate.toLong())
                raf.seek(0)
                raf.write(header)
            }
            Log.i(TAG, "Recording finalized: ${file.absolutePath} (${file.length()} bytes)")
            file
        } catch (e: Exception) {
            Log.e(TAG, "Error finalizing recording: ${e.message}", e)
            file
        }
    }

    private fun createWavHeader(totalAudioLen: Long, totalDataLen: Long, longSampleRate: Long, channels: Int, byteRate: Long): ByteArray {
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0 // 16 for PCM
        header[20] = 1; header[21] = 0 // PCM = 1
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (longSampleRate and 0xff).toByte()
        header[25] = ((longSampleRate shr 8) and 0xff).toByte()
        header[26] = ((longSampleRate shr 16) and 0xff).toByte()
        header[27] = ((longSampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * 2).toByte(); header[33] = 0 // block align
        header[34] = 16; header[35] = 0 // bits per sample
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (totalAudioLen and 0xff).toByte()
        header[41] = ((totalAudioLen shr 8) and 0xff).toByte()
        header[42] = ((totalAudioLen shr 16) and 0xff).toByte()
        header[43] = ((totalAudioLen shr 24) and 0xff).toByte()
        return header
    }
}
