package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver
import javazoom.jl.decoder.Bitstream
import javazoom.jl.decoder.Decoder
import javazoom.jl.decoder.SampleBuffer
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * Low-latency keypad digit voice SFX & cue manager for :desktop.
 * Mirrors :app's ButtonVoiceSoundManager:
 * - Plays spoken number cues (n0.mp3..n9.mp3 or .wav) asynchronously on a daemon worker thread
 * - Supports instant voice-interrupt when dialing fast (1-2-3-4-5-6) without stalling UI or MIDI
 * - Honors [isEnabled] toggle persisted in DesktopStageSettings
 */
class DesktopButtonVoiceManager(
    private val customRootDirProvider: (() -> File)? = null
) {
    private data class DecodedPcm(
        val format: AudioFormat,
        val pcmBytes: ByteArray
    )

    @Volatile
    var isEnabled: Boolean = true

    private val isClosed = AtomicBoolean(false)
    private val playGeneration = AtomicLong(0L)
    private val pcmCache = ConcurrentHashMap<String, DecodedPcm>()
    private val lineLock = Any()

    @Volatile
    private var activeLine: SourceDataLine? = null

    private val voiceExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "BosSing-ButtonVoice").apply { isDaemon = true }
    }

    companion object {
        fun getDigitFileNames(digit: Char): List<String> = listOf("n$digit.wav", "n$digit.mp3")
    }

    /**
     * Plays the spoken voice cue for a dialed keypad digit ('0'..'9').
     * Returns true if enabled and queued for playback (or false if disabled / invalid digit).
     */
    fun playDigit(digit: Char): Boolean {
        if (!isEnabled || isClosed.get()) return false
        if (digit !in '0'..'9') return false
        return playCueInternal("n$digit")
    }

    /**
     * Plays a named voice cue (e.g., "n0", "n5", or custom clip basename) if enabled.
     */
    fun playCue(name: String): Boolean {
        if (!isEnabled || isClosed.get()) return false
        val clean = name.trim().removeSuffix(".mp3").removeSuffix(".wav")
        if (clean.isEmpty()) return false
        return playCueInternal(clean)
    }

    private fun playCueInternal(baseName: String): Boolean {
        val gen = playGeneration.incrementAndGet()
        interruptCurrentLine()
        return try {
            voiceExecutor.execute {
                if (isClosed.get() || !isEnabled || playGeneration.get() != gen) return@execute
                val decoded = getOrLoadDecodedPcm(baseName) ?: return@execute
                if (isClosed.get() || !isEnabled || playGeneration.get() != gen) return@execute
                playDecodedPcm(decoded, gen)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resolveCandidateFiles(baseName: String): List<File> {
        val appDir = DesktopAppDirectoryResolver.resolveAppRootDir()
        val customRoot = customRootDirProvider?.invoke()
        val dirs = buildList {
            if (customRoot != null) {
                add(File(customRoot, "ButtonVoiceSounds"))
                add(File(customRoot, "ButtonVoiceSound"))
                add(File(customRoot, "Button Voice Sounds"))
                add(File(customRoot, "Button Voice Sound"))
                add(File(customRoot, "Assets/ButtonVoiceSounds"))
                add(File(customRoot, "Assets/ButtonVoiceSound"))
            }
            add(File(appDir, "Assets/ButtonVoiceSounds"))
            add(File(appDir, "Assets/ButtonVoiceSound"))
            add(File(appDir, "ButtonVoiceSounds"))
            add(File(appDir, "ButtonVoiceSound"))
            add(File("Assets/ButtonVoiceSounds"))
            add(File("Assets/ButtonVoiceSound"))
            add(File("app/src/main/assets/ButtonVoiceSounds"))
            add(File("E:/BosSingKaraokePC/Assets/ButtonVoiceSounds"))
            add(File("E:/BosSingKaraokePC/Assets/ButtonVoiceSound"))
            add(File("E:/BosSingKaraokePC/ButtonVoiceSound"))
        }.distinctBy { it.absolutePath }

        val files = mutableListOf<File>()
        val names = listOf("$baseName.wav", "$baseName.mp3")
        for (dir in dirs) {
            for (name in names) {
                files.add(File(dir, name))
            }
        }
        return files
    }

    private fun getOrLoadDecodedPcm(baseName: String): DecodedPcm? {
        pcmCache[baseName]?.let { return it }

        for (candidate in resolveCandidateFiles(baseName)) {
            if (candidate.exists() && candidate.isFile && candidate.length() > 0L) {
                val decoded = try {
                    if (candidate.extension.equals("wav", ignoreCase = true)) {
                        decodeWav(FileInputStream(candidate))
                    } else {
                        decodeMp3(FileInputStream(candidate))
                    }
                } catch (_: Exception) {
                    null
                }
                if (decoded != null) {
                    pcmCache[baseName] = decoded
                    return decoded
                }
            }
        }

        // Check bundled classpath resources (/ButtonVoiceSounds/nX.mp3 or .wav)
        val resourcePaths = listOf(
            "/ButtonVoiceSounds/$baseName.wav",
            "/ButtonVoiceSounds/$baseName.mp3",
            "/ButtonVoiceSound/$baseName.wav",
            "/ButtonVoiceSound/$baseName.mp3"
        )
        for (resPath in resourcePaths) {
            val stream = DesktopButtonVoiceManager::class.java.getResourceAsStream(resPath) ?: continue
            val decoded = try {
                if (resPath.endsWith(".wav", ignoreCase = true)) {
                    decodeWav(stream)
                } else {
                    decodeMp3(stream)
                }
            } catch (_: Exception) {
                null
            }
            if (decoded != null) {
                pcmCache[baseName] = decoded
                return decoded
            }
        }

        return null
    }

    private fun decodeWav(rawStream: InputStream): DecodedPcm? {
        return BufferedInputStream(rawStream).use { bis ->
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
                val converted = if (baseFmt.encoding == AudioFormat.Encoding.PCM_SIGNED &&
                    baseFmt.sampleSizeInBits == 16 &&
                    !baseFmt.isBigEndian
                ) {
                    baseAis
                } else {
                    AudioSystem.getAudioInputStream(targetFormat, baseAis)
                }
                converted.use { ais ->
                    val bytes = ais.readBytes()
                    if (bytes.isEmpty()) null else DecodedPcm(ais.format, bytes)
                }
            }
        }
    }

    private fun decodeMp3(rawStream: InputStream): DecodedPcm? {
        return BufferedInputStream(rawStream).use { bis ->
            val bitstream = Bitstream(bis)
            val decoder = Decoder()
            val out = ByteArrayOutputStream(32 * 1024)
            var sampleRate = 44100f
            var channels = 1

            try {
                while (true) {
                    val header = bitstream.readFrame() ?: break
                    val output = decoder.decodeFrame(header, bitstream) as SampleBuffer
                    sampleRate = decoder.outputFrequency.toFloat().takeIf { it > 0f } ?: header.frequency().toFloat()
                    channels = decoder.outputChannels.coerceIn(1, 2)
                    val buffer = output.buffer
                    val len = output.bufferLength
                    for (i in 0 until len) {
                        val s = buffer[i].toInt()
                        out.write(s and 0xFF)
                        out.write((s ushr 8) and 0xFF)
                    }
                    bitstream.closeFrame()
                }
            } finally {
                try { bitstream.close() } catch (_: Exception) {}
            }

            val pcm = out.toByteArray()
            if (pcm.isEmpty()) null else DecodedPcm(AudioFormat(sampleRate, 16, channels, true, false), pcm)
        }
    }

    private fun playDecodedPcm(decoded: DecodedPcm, gen: Long) {
        var line: SourceDataLine? = null
        try {
            val baseFmt = decoded.format
            val stereoFmt = AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                baseFmt.sampleRate,
                16,
                2,
                4,
                baseFmt.sampleRate,
                false
            )
            val preferredFormats = if (baseFmt.channels == 1) {
                listOf(stereoFmt, baseFmt)
            } else {
                listOf(baseFmt)
            }
            val opened = DesktopAudioDeviceHelper.openSourceDataLine(
                preferredFormats = preferredFormats,
                bufferSizeBytes = 8192
            ) ?: return
            line = opened.first
            val openedFmt = opened.second
            val needMonoToStereoUpmix = (baseFmt.channels == 1 && openedFmt.channels == 2)
            synchronized(lineLock) {
                if (isClosed.get() || playGeneration.get() != gen) {
                    line.close()
                    return
                }
                activeLine = line
            }

            val bytes = if (needMonoToStereoUpmix) {
                DesktopAudioDeviceHelper.upmixMono16LeToStereo16Le(decoded.pcmBytes)
            } else {
                decoded.pcmBytes
            }
            var offset = 0
            val chunkSize = 4096
            while (offset < bytes.size && !isClosed.get() && isEnabled && playGeneration.get() == gen) {
                val len = minOf(chunkSize, bytes.size - offset)
                line.write(bytes, offset, len)
                offset += len
            }

            if (!isClosed.get() && playGeneration.get() == gen) {
                line.drain()
            }
        } catch (e: Exception) {
            System.err.println("⚠️ Button Voice playback warning: ${e.message}")
        } finally {
            synchronized(lineLock) {
                if (activeLine === line) {
                    activeLine = null
                }
            }
            try { line?.stop() } catch (_: Exception) {}
            try { line?.close() } catch (_: Exception) {}
        }
    }

    private fun interruptCurrentLine() {
        synchronized(lineLock) {
            val line = activeLine
            activeLine = null
            try { line?.stop() } catch (_: Exception) {}
            try { line?.flush() } catch (_: Exception) {}
            try { line?.close() } catch (_: Exception) {}
        }
    }

    fun close() {
        isClosed.set(true)
        playGeneration.incrementAndGet()
        interruptCurrentLine()
        voiceExecutor.shutdownNow()
    }
}
