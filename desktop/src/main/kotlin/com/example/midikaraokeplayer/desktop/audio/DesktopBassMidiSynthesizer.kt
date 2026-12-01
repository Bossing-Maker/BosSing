package com.example.midikaraokeplayer.desktop.audio

import com.example.midikaraokeplayer.desktop.bridge.DesktopBassNative
import com.sun.jna.Memory
import com.sun.jna.WString
import java.io.File

/**
 * Desktop BASSMIDI Software Synthesizer Backend for BosSingKaraokePC (:desktop).
 * Uses Un4seen BASS + BASSMIDI via JNA when bass.dll and bassmidi.dll are present.
 * Supports SoundFont (.sf2/.sf3) loading, real-time transpose, speed scaling,
 * reverb ambience, polyphony limiting, and per-channel melody mute/guide control.
 */
object DesktopBassMidiSynthesizer {

    @Volatile
    var isInitialized: Boolean = false
        private set

    private val streamLock = Any()
    private val fontInitLock = Any()

    @Volatile
    private var activeStream: Int = 0

    @Volatile
    private var activeMidiMemory: Memory? = null

    @Volatile
    private var primaryFontHandle: Int = 0

    @Volatile
    var activeSoundFontPath: String = ""
        private set

    @Volatile
    private var tempSoundFontFile: File? = null

    @Volatile
    private var currentMaxPolyphony: Int = 64

    @Volatile
    private var currentReverbLevel: Float = 0.35f

    @Volatile
    private var currentMasterVolume: Float = 1.0f

    @Volatile
    private var currentSpeedMultiplier: Float = 1.0f

    @Volatile
    private var currentTransposeSemitones: Int = 0

    @Volatile
    private var currentMelodyChannel: Int = 0

    @Volatile
    private var currentMelodyMuted: Boolean = false

    @Volatile
    private var currentMelodyMixGain: Float = 1.0f

    @Volatile
    private var userStoppedOrPaused: Boolean = false

    @Volatile
    var preferredOutputDeviceName: String = ""
        private set

    @Volatile
    private var activeBassDeviceIndex: Int = -1

    @Volatile
    private var tempSoundFontBytes: ByteArray? = null

    val isAvailable: Boolean
        get() = DesktopBassNative.isAvailable

    private fun resolveBassDeviceIndex(bass: DesktopBassNative.BassLibrary, preferredName: String): Int {
        val cleanPref = preferredName.trim()
        if (cleanPref.isEmpty()) return -1
        var devIdx = 1
        var partialMatch = -1
        while (devIdx < 64) {
            val info = DesktopBassNative.BassDeviceInfo()
            if (!runCatching { bass.BASS_GetDeviceInfo(devIdx, info) }.getOrDefault(false)) break
            val isEnabled = (info.flags and DesktopBassNative.BASS_DEVICE_ENABLED) != 0
            val devName = info.name?.getString(0)?.trim().orEmpty()
            if (isEnabled && devName.isNotEmpty()) {
                if (devName.equals(cleanPref, ignoreCase = true)) {
                    return devIdx
                }
                if (partialMatch < 0 &&
                    (devName.contains(cleanPref, ignoreCase = true) || cleanPref.contains(devName, ignoreCase = true))
                ) {
                    partialMatch = devIdx
                }
            }
            devIdx++
        }
        return if (partialMatch >= 0) partialMatch else -1
    }

    @Synchronized
    fun ensureInitialized(
        sampleRate: Int = 44100,
        outputDeviceName: String = preferredOutputDeviceName
    ): Boolean {
        if (!DesktopBassNative.loadLibraries()) return false
        val bass = DesktopBassNative.bass ?: return false
        if (isInitialized) return true

        return runCatching {
            // Enable Windows default device follow mode so BASS_Init(-1) tracks Bluetooth speaker changes
            runCatching {
                bass.BASS_SetConfig(DesktopBassNative.BASS_CONFIG_DEV_DEFAULT, 1)
            }
            val targetDevice = resolveBassDeviceIndex(bass, outputDeviceName)
            var ok = bass.BASS_Init(targetDevice, sampleRate.coerceIn(22050, 96000), 0)
            if (!ok && targetDevice != -1 && bass.BASS_ErrorGetCode() != DesktopBassNative.BASS_ERROR_ALREADY) {
                ok = bass.BASS_Init(-1, sampleRate.coerceIn(22050, 96000), 0)
                activeBassDeviceIndex = -1
            } else {
                activeBassDeviceIndex = targetDevice
            }
            if (ok || bass.BASS_ErrorGetCode() == DesktopBassNative.BASS_ERROR_ALREADY) {
                isInitialized = true
                runCatching {
                    bass.BASS_SetConfig(DesktopBassNative.BASS_CONFIG_MIDI_VOICES, currentMaxPolyphony)
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    @Synchronized
    fun setOutputDevice(deviceName: String, sampleRate: Int = 44100): Boolean {
        val cleaned = deviceName.trim()
        preferredOutputDeviceName = cleaned
        if (!isInitialized) return true
        return reinitialize(sampleRate, cleaned)
    }

    @Synchronized
    fun reinitialize(
        sampleRate: Int = 44100,
        outputDeviceName: String = preferredOutputDeviceName
    ): Boolean {
        if (!DesktopBassNative.loadLibraries()) return false
        val bass = DesktopBassNative.bass ?: return false
        val bassMidi = DesktopBassNative.bassMidi

        val savedSfPath = activeSoundFontPath
        val savedTmpBytes = tempSoundFontBytes

        synchronized(fontInitLock) {
            val oldFont: Int
            synchronized(streamLock) {
                releaseStreamLocked()
                oldFont = primaryFontHandle
                primaryFontHandle = 0
                activeSoundFontPath = ""
            }
            if (oldFont != 0 && bassMidi != null) {
                runCatching { bassMidi.BASS_MIDI_FontFree(oldFont) }
            }
            cleanupTempFontFile()
        }

        if (isInitialized) {
            runCatching { bass.BASS_Free() }
            isInitialized = false
        }

        val ok = ensureInitialized(sampleRate, outputDeviceName)
        if (!ok) return false

        if (savedTmpBytes != null && savedTmpBytes.size >= 100) {
            loadSoundFontBytes(savedTmpBytes, savedSfPath.ifBlank { "memory_bank.sf2" })
        } else if (savedSfPath.isNotBlank()) {
            val sfFile = File(savedSfPath)
            if (sfFile.exists() && sfFile.isFile) {
                loadSoundFont(sfFile)
            }
        }
        return true
    }

    fun loadSoundFont(sfFile: File?): Boolean {
        if (sfFile == null || !sfFile.exists() || !sfFile.isFile || sfFile.length() < 100L) return false
        if (!ensureInitialized()) return false
        val bassMidi = DesktopBassNative.bassMidi ?: return false
        val absPath = sfFile.absolutePath

        return synchronized(fontInitLock) {
            if (absPath == activeSoundFontPath && primaryFontHandle != 0) {
                return@synchronized true
            }

            val newHandle = runCatching {
                if (DesktopBassNative.isWindowsHost) {
                    bassMidi.BASS_MIDI_FontInit(WString(absPath), DesktopBassNative.BASS_UNICODE)
                } else {
                    bassMidi.BASS_MIDI_FontInit(absPath, 0)
                }
            }.getOrDefault(0)

            if (newHandle == 0) {
                return@synchronized false
            }

            runCatching { bassMidi.BASS_MIDI_FontSetVolume(newHandle, 1.35f) }

            var oldHandleToFree = 0
            synchronized(streamLock) {
                oldHandleToFree = primaryFontHandle
                primaryFontHandle = newHandle
                activeSoundFontPath = absPath
                if (activeStream != 0) {
                    applyFontsToStreamLocked(activeStream)
                }
            }

            if (oldHandleToFree != 0) {
                runCatching { bassMidi.BASS_MIDI_FontFree(oldHandleToFree) }
            }
            cleanupTempFontFile()
            true
        }
    }

    fun loadSoundFontBytes(sf2Data: ByteArray, displayName: String = "memory_bank.sf2"): Boolean {
        if (sf2Data.size < 100 || !ensureInitialized()) return false
        return runCatching {
            val tmpFile = File.createTempFile("bossing_bass_", ".sf2").apply {
                deleteOnExit()
                writeBytes(sf2Data)
            }
            val ok = loadSoundFont(tmpFile)
            if (ok) {
                tempSoundFontFile = tmpFile
                tempSoundFontBytes = sf2Data
                activeSoundFontPath = displayName
            } else {
                runCatching { tmpFile.delete() }
            }
            ok
        }.getOrDefault(false)
    }

    fun resetSoundFont(): Boolean {
        val bassMidi = DesktopBassNative.bassMidi
        synchronized(fontInitLock) {
            val oldHandle: Int
            synchronized(streamLock) {
                oldHandle = primaryFontHandle
                primaryFontHandle = 0
                activeSoundFontPath = ""
            }
            tempSoundFontBytes = null
            if (oldHandle != 0 && bassMidi != null) {
                runCatching { bassMidi.BASS_MIDI_FontFree(oldHandle) }
            }
            cleanupTempFontFile()
        }
        return true
    }

    private fun cleanupTempFontFile() {
        val oldTmp = tempSoundFontFile
        tempSoundFontFile = null
        if (oldTmp != null) {
            runCatching { if (oldTmp.exists()) oldTmp.delete() }
        }
    }

    private fun applyFontsToStreamLocked(stream: Int) {
        if (stream == 0 || primaryFontHandle == 0) return
        val bassMidi = DesktopBassNative.bassMidi ?: return
        val fontArr = DesktopBassNative.BassMidiFont().toArray(1) as Array<DesktopBassNative.BassMidiFont>
        fontArr[0].font = primaryFontHandle
        fontArr[0].preset = -1
        fontArr[0].bank = 0
        fontArr[0].write()
        bassMidi.BASS_MIDI_StreamSetFonts(stream, fontArr[0].pointer, 1)
    }

    fun hasLoadedSoundFont(): Boolean = primaryFontHandle != 0

    fun getInstrumentCount(): Int {
        val handle = primaryFontHandle
        if (handle == 0 || !isAvailable) return 0
        val bassMidi = DesktopBassNative.bassMidi ?: return 0
        return runCatching {
            val info = DesktopBassNative.BassMidiFontInfo()
            if (bassMidi.BASS_MIDI_FontGetInfo(handle, info)) {
                info.presets.coerceAtLeast(0)
            } else {
                0
            }
        }.getOrDefault(0)
    }

    fun loadMidiBytes(midiBytes: ByteArray): Boolean {
        if (midiBytes.size < 14) return false
        if (!ensureInitialized()) return false
        val bassMidi = DesktopBassNative.bassMidi ?: return false

        return synchronized(streamLock) {
            releaseStreamLocked()
            runCatching {
                userStoppedOrPaused = false
                val mem = Memory(midiBytes.size.toLong())
                mem.write(0L, midiBytes, 0, midiBytes.size)
                val flags = DesktopBassNative.BASS_MIDI_SINCINTER or DesktopBassNative.BASS_MIDI_DECAYSEEK
                val stream = bassMidi.BASS_MIDI_StreamCreateFile(
                    true,
                    mem,
                    0L,
                    midiBytes.size.toLong(),
                    flags,
                    44100
                )
                if (stream != 0) {
                    activeStream = stream
                    activeMidiMemory = mem
                    applyFontsToStreamLocked(stream)
                    applyAllLiveParametersLocked(stream)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }
    }

    private fun applyAllLiveParametersLocked(stream: Int) {
        val bass = DesktopBassNative.bass ?: return
        val bassMidi = DesktopBassNative.bassMidi ?: return
        runCatching {
            bass.BASS_ChannelSetAttribute(
                stream,
                DesktopBassNative.BASS_ATTRIB_MIDI_VOICES,
                currentMaxPolyphony.toFloat()
            )
            bass.BASS_ChannelSetAttribute(
                stream,
                DesktopBassNative.BASS_ATTRIB_VOL,
                currentMasterVolume.coerceIn(0f, 3.0f)
            )
            bass.BASS_ChannelSetAttribute(
                stream,
                DesktopBassNative.BASS_ATTRIB_MIDI_REVERB,
                currentReverbLevel.coerceIn(0f, 1f) * 1.4f
            )
            bass.BASS_ChannelSetAttribute(
                stream,
                DesktopBassNative.BASS_ATTRIB_MIDI_SPEED,
                currentSpeedMultiplier.coerceIn(0.5f, 2.0f)
            )
            val transposeParam = (100 + currentTransposeSemitones.coerceIn(-12, 12)).coerceIn(0, 200)
            for (ch in 0 until 16) {
                bassMidi.BASS_MIDI_StreamEvent(stream, ch, DesktopBassNative.MIDI_EVENT_TRANSPOSE, transposeParam)
            }
            applyMelodyMixLocked(stream)
        }
    }

    private fun applyMelodyMixLocked(stream: Int) {
        val bassMidi = DesktopBassNative.bassMidi ?: return
        val targetChannel = currentMelodyChannel.coerceIn(0, 15)
        val mixLevel = if (currentMelodyMuted) {
            0
        } else {
            (currentMelodyMixGain.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)
        }
        runCatching {
            bassMidi.BASS_MIDI_StreamEvent(stream, targetChannel, DesktopBassNative.MIDI_EVENT_MIXLEVEL, mixLevel)
        }
    }

    @JvmOverloads
    fun play(restoreSavedVolume: Boolean = true): Boolean = synchronized(streamLock) {
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized false
        userStoppedOrPaused = false
        if (restoreSavedVolume) {
            runCatching {
                bass.BASS_ChannelSetAttribute(
                    stream,
                    DesktopBassNative.BASS_ATTRIB_VOL,
                    currentMasterVolume.coerceIn(0f, 3.0f)
                )
            }
        }
        bass.BASS_ChannelPlay(stream, false)
    }

    fun pause(): Boolean = synchronized(streamLock) {
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized false
        userStoppedOrPaused = true
        bass.BASS_ChannelPause(stream)
    }

    fun stop(): Boolean = synchronized(streamLock) {
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized false
        userStoppedOrPaused = true
        bass.BASS_ChannelStop(stream)
    }

    fun seekMs(positionMs: Long): Boolean = synchronized(streamLock) {
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized false
        val posSeconds = positionMs.coerceAtLeast(0L).toDouble() / 1000.0
        val posBytes = bass.BASS_ChannelSeconds2Bytes(stream, posSeconds)
        bass.BASS_ChannelSetPosition(stream, posBytes, DesktopBassNative.BASS_POS_BYTE)
    }

    fun getCurrentVolume(): Float = currentMasterVolume

    fun setVolume(volumeFraction: Float): Boolean = synchronized(streamLock) {
        currentMasterVolume = volumeFraction.coerceIn(0f, 3.0f)
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized true
        bass.BASS_ChannelSetAttribute(stream, DesktopBassNative.BASS_ATTRIB_VOL, currentMasterVolume)
    }

    /**
     * Adjusts live stream attenuation (e.g., for click-free fade-out) without overwriting
     * the singer's saved [currentMasterVolume] setting.
     */
    fun setTransientOutputVolume(volumeFraction: Float): Boolean = synchronized(streamLock) {
        val clamped = volumeFraction.coerceIn(0f, 3.0f)
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized true
        bass.BASS_ChannelSetAttribute(stream, DesktopBassNative.BASS_ATTRIB_VOL, clamped)
    }

    fun slideVolumeTo(volumeFraction: Float, durationMs: Int): Boolean = synchronized(streamLock) {
        val clamped = volumeFraction.coerceIn(0f, 3.0f)
        val safeMs = durationMs.coerceIn(1, 5000)
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized true
        runCatching {
            bass.BASS_ChannelSlideAttribute(stream, DesktopBassNative.BASS_ATTRIB_VOL, clamped, safeMs)
        }.getOrElse {
            bass.BASS_ChannelSetAttribute(stream, DesktopBassNative.BASS_ATTRIB_VOL, clamped)
        }
    }

    fun setReverbLevel(level: Float): Boolean = synchronized(streamLock) {
        currentReverbLevel = level.coerceIn(0f, 1f)
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized true
        bass.BASS_ChannelSetAttribute(stream, DesktopBassNative.BASS_ATTRIB_MIDI_REVERB, currentReverbLevel * 1.4f)
    }

    fun setSpeed(speedMultiplier: Float): Boolean = synchronized(streamLock) {
        currentSpeedMultiplier = speedMultiplier.coerceIn(0.5f, 2.0f)
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized true
        bass.BASS_ChannelSetAttribute(stream, DesktopBassNative.BASS_ATTRIB_MIDI_SPEED, currentSpeedMultiplier)
    }

    fun setTranspose(semitones: Int): Boolean = synchronized(streamLock) {
        currentTransposeSemitones = semitones.coerceIn(-12, 12)
        val bassMidi = DesktopBassNative.bassMidi ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized true
        val transposeParam = (100 + currentTransposeSemitones).coerceIn(0, 200)
        var ok = true
        for (ch in 0 until 16) {
            if (!bassMidi.BASS_MIDI_StreamEvent(stream, ch, DesktopBassNative.MIDI_EVENT_TRANSPOSE, transposeParam)) {
                ok = false
            }
        }
        ok
    }

    fun setMelodyControl(channel: Int, muted: Boolean, guideGain: Float): Boolean = synchronized(streamLock) {
        currentMelodyChannel = channel.coerceIn(0, 15)
        currentMelodyMuted = muted
        currentMelodyMixGain = guideGain.coerceIn(0f, 1f)
        val stream = activeStream
        if (stream == 0 || !isAvailable) return@synchronized isAvailable
        applyMelodyMixLocked(stream)
        true
    }

    fun setChannelMute(channel: Int, muted: Boolean): Boolean = synchronized(streamLock) {
        val bassMidi = DesktopBassNative.bassMidi ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized true
        val level = if (muted) 0 else 100
        bassMidi.BASS_MIDI_StreamEvent(stream, channel.coerceIn(0, 15), DesktopBassNative.MIDI_EVENT_MIXLEVEL, level)
    }

    fun setMaxPolyphony(voices: Int): Boolean {
        val clamped = voices.coerceIn(16, 512)
        currentMaxPolyphony = clamped
        val bass = DesktopBassNative.bass ?: return false
        runCatching {
            bass.BASS_SetConfig(DesktopBassNative.BASS_CONFIG_MIDI_VOICES, clamped)
        }
        synchronized(streamLock) {
            val stream = activeStream
            if (stream != 0) {
                runCatching {
                    bass.BASS_ChannelSetAttribute(stream, DesktopBassNative.BASS_ATTRIB_MIDI_VOICES, clamped.toFloat())
                }
            }
        }
        return isAvailable
    }

    fun getMaxPolyphony(): Int = currentMaxPolyphony

    fun triggerAudioPanic(): Boolean = synchronized(streamLock) {
        val bassMidi = DesktopBassNative.bassMidi ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized isInitialized
        for (ch in 0 until 16) {
            bassMidi.BASS_MIDI_StreamEvent(stream, ch, DesktopBassNative.MIDI_EVENT_SOUNDOFF, 0)
            bassMidi.BASS_MIDI_StreamEvent(stream, ch, DesktopBassNative.MIDI_EVENT_NOTESOFF, 0)
        }
        true
    }

    fun getDurationMs(): Long = synchronized(streamLock) {
        getDurationMsLocked()
    }

    private fun getDurationMsLocked(): Long {
        val bass = DesktopBassNative.bass ?: return 0L
        val stream = activeStream
        if (stream == 0) return 0L
        val lenBytes = bass.BASS_ChannelGetLength(stream, DesktopBassNative.BASS_POS_BYTE)
        if (lenBytes < 0L) return 0L
        val seconds = bass.BASS_ChannelBytes2Seconds(stream, lenBytes)
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    fun getPositionMs(): Long = synchronized(streamLock) {
        getPositionMsLocked()
    }

    private fun getPositionMsLocked(): Long {
        val bass = DesktopBassNative.bass ?: return 0L
        val stream = activeStream
        if (stream == 0) return 0L
        val posBytes = bass.BASS_ChannelGetPosition(stream, DesktopBassNative.BASS_POS_BYTE)
        if (posBytes < 0L) return 0L
        val seconds = bass.BASS_ChannelBytes2Seconds(stream, posBytes)
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    fun isPlaying(): Boolean = synchronized(streamLock) {
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized false
        bass.BASS_ChannelIsActive(stream) == DesktopBassNative.BASS_ACTIVE_PLAYING
    }

    fun isComplete(): Boolean = synchronized(streamLock) {
        if (userStoppedOrPaused) return@synchronized false
        val bass = DesktopBassNative.bass ?: return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized false
        val state = bass.BASS_ChannelIsActive(stream)
        val pos = getPositionMsLocked()
        val dur = getDurationMsLocked()
        state == DesktopBassNative.BASS_ACTIVE_STOPPED && (dur > 0L && pos >= dur - 200L)
    }

    fun releaseStream() {
        synchronized(streamLock) {
            releaseStreamLocked()
        }
    }

    private fun releaseStreamLocked() {
        val stream = activeStream
        activeStream = 0
        if (stream != 0) {
            val bass = DesktopBassNative.bass
            if (bass != null) {
                runCatching {
                    bass.BASS_ChannelStop(stream)
                    bass.BASS_StreamFree(stream)
                }
            }
        }
        activeMidiMemory = null
    }

    fun shutdown() {
        synchronized(fontInitLock) {
            val oldFont: Int
            synchronized(streamLock) {
                releaseStreamLocked()
                oldFont = primaryFontHandle
                primaryFontHandle = 0
                activeSoundFontPath = ""
            }
            tempSoundFontBytes = null
            if (oldFont != 0) {
                runCatching { DesktopBassNative.bassMidi?.BASS_MIDI_FontFree(oldFont) }
            }
            cleanupTempFontFile()
        }
        if (isInitialized) {
            runCatching { DesktopBassNative.bass?.BASS_Free() }
            isInitialized = false
        }
    }
}
