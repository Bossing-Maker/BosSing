package com.example.midikaraokeplayer

import com.example.midikaraokeplayer.player.KaraokeMicEngine
import com.example.midikaraokeplayer.player.KaraokePerformanceRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class KaraokePerformanceRecorderTest {

    @Test
    fun testDefaultSampleRateMatchesMicEngine16kHzWavHeader() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "recorder_test_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        try {
            val recorder = KaraokePerformanceRecorder(outputDirOverride = tempDir)
            val startedFile = recorder.startRecording("Test Song")
            assertNotNull("startRecording must create output WAV file", startedFile)

            val pcmChunk = ShortArray(160) { idx -> (idx * 100).toShort() }
            recorder.writePcmData(pcmChunk, pcmChunk.size)
            val finalized = recorder.stopRecording()

            assertNotNull("stopRecording must finalize WAV file", finalized)
            val bytes = finalized!!.readBytes()
            val expectedPayloadBytes = pcmChunk.size * 2
            assertEquals(44 + expectedPayloadBytes, bytes.size)

            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
            assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
            val channels = buf.getShort(22).toInt()
            val sampleRate = buf.getInt(24)
            val byteRate = buf.getInt(28)
            val bitsPerSample = buf.getShort(34).toInt()
            val dataSize = buf.getInt(40)

            assertEquals(1, channels)
            assertEquals(KaraokeMicEngine.SAMPLE_RATE, sampleRate)
            assertEquals(16000, sampleRate)
            assertEquals(sampleRate * 2, byteRate)
            assertEquals(16, bitsPerSample)
            assertEquals(expectedPayloadBytes, dataSize)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun testMultiChunkAsyncWriterDrainsAllAudioBeforeStopReturns() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "recorder_multi_test_${System.currentTimeMillis()}")
        tempDir.mkdirs()
        try {
            val recorder = KaraokePerformanceRecorder(outputDirOverride = tempDir)
            assertNotNull(recorder.startRecording("Multi Chunk Test"))

            val chunkCount = 40
            val chunkSize = 512
            val pcmChunk = ShortArray(chunkSize) { idx -> ((idx % 200) * 50).toShort() }
            repeat(chunkCount) {
                recorder.writePcmData(pcmChunk, pcmChunk.size)
            }

            val finalized = recorder.stopRecording()
            assertNotNull(finalized)
            val bytes = finalized!!.readBytes()
            val expectedPayloadBytes = chunkCount * chunkSize * 2
            assertEquals(44 + expectedPayloadBytes, bytes.size)

            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(expectedPayloadBytes, buf.getInt(40))
            assertEquals(expectedPayloadBytes + 36, buf.getInt(4))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
