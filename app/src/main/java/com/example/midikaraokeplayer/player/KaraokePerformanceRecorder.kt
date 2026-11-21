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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Phase 27: Performance Vocal & Karaoke Audio Recorder.
 * Records live singing performance into `/sdcard/BosSing/Recordings/`.
 */
class KaraokePerformanceRecorder(private val context: Context) {

    companion object {
        private const val TAG = "KaraokeRecorder"
    }

    val isRecording = AtomicBoolean(false)
    private var currentFile: File? = null
    private var outputStream: FileOutputStream? = null
    private var totalAudioLen: Long = 0L
    private val sampleRate = 44100
    private val channels = 1
    private val byteRate = sampleRate * channels * 2

    fun getRecordingsDir(): File {
        val publicDir = File(Environment.getExternalStorageDirectory(), "BosSing/Recordings")
        if (!publicDir.exists()) publicDir.mkdirs()
        if (publicDir.exists() && publicDir.canWrite()) return publicDir
        val fallback = File(context.getExternalFilesDir(null), "Recordings")
        if (!fallback.exists()) fallback.mkdirs()
        return fallback
    }

    fun startRecording(songTitle: String? = null): File? {
        if (isRecording.get()) return currentFile
        try {
            val dir = getRecordingsDir()
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val cleanTitle = songTitle?.replace(Regex("[^a-zA-Z0-9_-]"), "_")?.take(30)
            val fileName = if (!cleanTitle.isNullOrBlank()) "REC_${timeStamp}_${cleanTitle}.wav" else "REC_${timeStamp}.wav"
            val file = File(dir, fileName)
            val fos = FileOutputStream(file)
            // Write placeholder 44-byte WAV header
            fos.write(ByteArray(44))
            totalAudioLen = 0L
            outputStream = fos
            currentFile = file
            isRecording.set(true)
            Log.i(TAG, "Recording started: ${file.absolutePath}")
            return file
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording: ${e.message}", e)
            return null
        }
    }

    fun writePcmData(data: ShortArray, length: Int) {
        if (!isRecording.get() || outputStream == null) return
        try {
            val bytes = ByteArray(length * 2)
            for (i in 0 until length) {
                val v = data[i].toInt()
                bytes[i * 2] = (v and 0xFF).toByte()
                bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
            }
            outputStream?.write(bytes)
            totalAudioLen += bytes.size
        } catch (e: Exception) {
            Log.w(TAG, "Error writing PCM audio: ${e.message}")
        }
    }

    fun stopRecording(): File? {
        if (!isRecording.get()) return null
        isRecording.set(false)
        val file = currentFile ?: return null
        try {
            outputStream?.flush()
            outputStream?.close()
            outputStream = null

            // Update WAV header with final lengths
            val totalDataLen = totalAudioLen + 36
            RandomAccessFile(file, "rw").use { raf ->
                val header = createWavHeader(totalAudioLen, totalDataLen, sampleRate.toLong(), channels, byteRate.toLong())
                raf.seek(0)
                raf.write(header)
            }
            Log.i(TAG, "Recording finalized: ${file.absolutePath} (${file.length()} bytes)")
            return file
        } catch (e: Exception) {
            Log.e(TAG, "Error finalizing recording: ${e.message}", e)
            return file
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
