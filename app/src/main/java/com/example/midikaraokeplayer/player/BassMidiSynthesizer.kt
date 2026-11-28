package com.example.midikaraokeplayer.player

import android.content.Context
import android.util.Log
import com.un4seen.bass.BASS
import com.un4seen.bass.BASSMIDI
import java.io.File

/**
 * High-performance BASSMIDI Native Synthesizer Backend.
 *
 * Provides audiophile-grade SoundFont (.sf2 / .sf3) software synthesis
 * powered by Un4seen Developments BASS and BASSMIDI native libraries.
 */
class BassMidiSynthesizer(private val context: Context) {

    companion object {
        private const val TAG = "BassMidiSynthesizer"
        @Volatile
        private var isBassInitialized = false

        @Synchronized
        fun ensureInitialized(): Boolean {
            if (isBassInitialized) return true
            return runCatching {
                // Device -1 = default audio output, 44100 Hz, flags 0
                val ok = BASS.BASS_Init(-1, 44100, 0)
                if (ok || BASS.BASS_ErrorGetCode() == BASS.BASS_ERROR_ALREADY) {
                    isBassInitialized = true
                    // Configure high polyphony (128 voices) for rich 16-channel MIDI arrangements
                    runCatching {
                        BASS.BASS_SetConfig(BASSMIDI.BASS_CONFIG_MIDI_VOICES, 128)
                    }
                    Log.i(TAG, "BASS audio engine initialized successfully (Version: ${Integer.toHexString(BASS.BASS_GetVersion())})")
                    true
                } else {
                    Log.w(TAG, "BASS_Init returned false with error code: ${BASS.BASS_ErrorGetCode()}")
                    false
                }
            }.getOrElse { e ->
                Log.e(TAG, "Exception initializing BASS: ${e.message}")
                false
            }
        }
    }

    private val streamLock = Any()
    private val fontInitLock = Any()

    @Volatile
    private var activeStream: Int = 0
    @Volatile
    private var primaryFontHandle: Int = 0
    @Volatile
    private var loadedPrimaryPath: String? = null

    @Volatile
    private var secondaryFontHandle: Int = 0
    @Volatile
    private var loadedSecondaryPath: String? = null

    @Volatile
    private var reverbLevel: Float = 0.35f

    /**
     * Initializes BASS and mounts the Primary GM SoundFont (.sf2) and optional Secondary HD Layer SoundFont (.sf2).
     * Performs heavy `BASS_MIDI_FontInit` I/O outside `streamLock` so playback tracking never stalls.
     */
    fun loadSoundFonts(primaryFile: File?, secondaryFile: File? = null): Boolean {
        if (!ensureInitialized()) return false
        if (primaryFile == null || !primaryFile.exists() || primaryFile.length() < 100) {
            Log.w(TAG, "Invalid Primary SoundFont file: ${primaryFile?.absolutePath}")
            return false
        }

        return synchronized(fontInitLock) {
            val primaryPath = primaryFile.absolutePath
            var newPrimaryHandle = 0
            var primaryChanged = false
            val currentPrimaryPath = loadedPrimaryPath
            val currentPrimaryHandle = primaryFontHandle

            val primaryOk = if (primaryPath != currentPrimaryPath || currentPrimaryHandle == 0) {
                runCatching {
                    val font = BASSMIDI.BASS_MIDI_FontInit(primaryPath, 0)
                    if (font != 0) {
                        BASSMIDI.BASS_MIDI_FontSetVolume(font, 1.45f)
                        newPrimaryHandle = font
                        primaryChanged = true
                        Log.i(TAG, "Mounted Primary SoundFont successfully: $primaryPath (Handle: $font)")
                        true
                    } else {
                        Log.w(TAG, "BASS_MIDI_FontInit failed for $primaryPath with error: ${BASS.BASS_ErrorGetCode()}")
                        false
                    }
                }.getOrElse { false }
            } else {
                true
            }

            val validSecondaryFile = secondaryFile?.takeIf {
                it.exists() && it.length() >= 100 && it.absolutePath != primaryPath
            }
            var newSecondaryHandle = 0
            var secondaryChanged = false
            var clearSecondary = false
            val currentSecPath = loadedSecondaryPath
            val currentSecHandle = secondaryFontHandle

            if (validSecondaryFile == null) {
                if (currentSecHandle != 0 || currentSecPath != null) {
                    clearSecondary = true
                }
            } else {
                val secPath = validSecondaryFile.absolutePath
                if (secPath != currentSecPath || currentSecHandle == 0) {
                    runCatching {
                        val secFont = BASSMIDI.BASS_MIDI_FontInit(secPath, 0)
                        if (secFont != 0) {
                            BASSMIDI.BASS_MIDI_FontSetVolume(secFont, 1.45f)
                            newSecondaryHandle = secFont
                            secondaryChanged = true
                            Log.i(TAG, "Mounted Secondary HD SoundFont successfully: $secPath (Handle: $secFont)")
                        }
                    }
                }
            }

            var oldPrimaryToFree = 0
            var oldSecondaryToFree = 0

            synchronized(streamLock) {
                if (primaryChanged && newPrimaryHandle != 0) {
                    oldPrimaryToFree = primaryFontHandle
                    primaryFontHandle = newPrimaryHandle
                    loadedPrimaryPath = primaryPath
                }
                if (clearSecondary) {
                    oldSecondaryToFree = secondaryFontHandle
                    secondaryFontHandle = 0
                    loadedSecondaryPath = null
                } else if (secondaryChanged && newSecondaryHandle != 0) {
                    oldSecondaryToFree = secondaryFontHandle
                    secondaryFontHandle = newSecondaryHandle
                    loadedSecondaryPath = validSecondaryFile!!.absolutePath
                }

                if (activeStream != 0 && primaryFontHandle != 0 && (primaryChanged || secondaryChanged || clearSecondary)) {
                    applyFontsToStreamLocked(activeStream)
                }
            }

            if (oldPrimaryToFree != 0) {
                runCatching { BASSMIDI.BASS_MIDI_FontFree(oldPrimaryToFree) }
            }
            if (oldSecondaryToFree != 0) {
                runCatching { BASSMIDI.BASS_MIDI_FontFree(oldSecondaryToFree) }
            }

            primaryOk
        }
    }

    /**
     * Backwards-compatible single SoundFont loader.
     */
    fun loadSoundFont(soundFontFile: File?): Boolean {
        return loadSoundFonts(soundFontFile, null)
    }

    private fun applyFontsToStreamLocked(stream: Int) {
        if (stream == 0 || primaryFontHandle == 0) return
        val fontConfigs = mutableListOf<BASSMIDI.BASS_MIDI_FONT>()

        // In BASSMIDI, the first matching preset in the array wins:
        // Put Secondary HD Layer first so its high-definition instruments override,
        // and Primary GM Bank second as the complete General MIDI fallback!
        if (secondaryFontHandle != 0) {
            fontConfigs.add(
                BASSMIDI.BASS_MIDI_FONT().apply {
                    font = secondaryFontHandle
                    preset = -1
                    bank = 0
                }
            )
        }

        fontConfigs.add(
            BASSMIDI.BASS_MIDI_FONT().apply {
                font = primaryFontHandle
                preset = -1 // All GM presets
                bank = 0
            }
        )

        val arr = fontConfigs.toTypedArray()
        BASSMIDI.BASS_MIDI_StreamSetFonts(stream, arr, arr.size)
    }

    /**
     * Returns true if SoundFonts are already loaded and mounted in the BASSMIDI synthesizer.
     */
    fun hasLoadedSoundFonts(): Boolean = primaryFontHandle != 0

    /**
     * Creates a high-definition BASSMIDI stream from a raw MIDI file with Sinc interpolation and reverb.
     */
    fun loadMidi(file: File): Boolean {
        if (!ensureInitialized()) return false
        if (!file.exists() || file.length() < 14) return false

        return synchronized(streamLock) {
            releaseStreamLocked()

            runCatching {
                // Enable Sinc sample interpolation (BASS_MIDI_SINCINTER) and natural decay on seek (BASS_MIDI_DECAYSEEK)
                val flags = BASSMIDI.BASS_MIDI_SINCINTER or BASSMIDI.BASS_MIDI_DECAYSEEK
                val stream = BASSMIDI.BASS_MIDI_StreamCreateFile(file.absolutePath, 0L, 0L, flags, 44100)
                if (stream != 0) {
                    activeStream = stream
                    applyFontsToStreamLocked(stream)
                    setReverbLevelLocked(reverbLevel)
                    Log.i(TAG, "Loaded BASSMIDI HD stream handle: $stream (Duration: ${getDurationMsLocked()}ms)")
                    true
                } else {
                    Log.w(TAG, "BASS_MIDI_StreamCreateFile failed with code: ${BASS.BASS_ErrorGetCode()}")
                    false
                }
            }.getOrElse { false }
        }
    }

    fun setReverbLevel(level: Float) {
        synchronized(streamLock) {
            setReverbLevelLocked(level)
        }
    }

    private fun setReverbLevelLocked(level: Float) {
        reverbLevel = level.coerceIn(0f, 1f)
        val stream = activeStream
        if (stream == 0) return
        runCatching {
            // Scale reverb attribute (0.0 .. 1.0 -> 0.0 .. 1.5 for lush karaoke hall ambience)
            BASS.BASS_ChannelSetAttribute(stream, BASSMIDI.BASS_ATTRIB_MIDI_REVERB, reverbLevel * 1.4f)
        }
    }

    fun play(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        BASS.BASS_ChannelPlay(stream, false)
    }

    fun pause(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        BASS.BASS_ChannelPause(stream)
    }

    fun stop(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        BASS.BASS_ChannelStop(stream)
    }

    fun seekTo(positionMs: Long): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        val posSeconds = (positionMs.coerceAtLeast(0L)).toDouble() / 1000.0
        val posBytes = BASS.BASS_ChannelSeconds2Bytes(stream, posSeconds)
        BASS.BASS_ChannelSetPosition(stream, posBytes, BASS.BASS_POS_BYTE)
    }

    fun setVolume(volumeFraction: Float): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        // Allow up to 3.0f (Overdrive / High Gain boost) for maximum punch on stereo/TV amplifiers
        BASS.BASS_ChannelSetAttribute(stream, BASS.BASS_ATTRIB_VOL, volumeFraction.coerceIn(0f, 3f))
    }

    fun setSpeed(speedMultiplier: Float): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        BASS.BASS_ChannelSetAttribute(stream, BASSMIDI.BASS_ATTRIB_MIDI_SPEED, speedMultiplier.coerceIn(0.5f, 2.0f))
    }

    fun getDurationMs(): Long = synchronized(streamLock) {
        getDurationMsLocked()
    }

    private fun getDurationMsLocked(): Long {
        val stream = activeStream
        if (stream == 0) return 0L
        val lenBytes = BASS.BASS_ChannelGetLength(stream, BASS.BASS_POS_BYTE)
        if (lenBytes < 0) return 0L
        val seconds = BASS.BASS_ChannelBytes2Seconds(stream, lenBytes)
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    fun getCurrentPositionMs(): Long = synchronized(streamLock) {
        getCurrentPositionMsLocked()
    }

    private fun getCurrentPositionMsLocked(): Long {
        val stream = activeStream
        if (stream == 0) return 0L
        val posBytes = BASS.BASS_ChannelGetPosition(stream, BASS.BASS_POS_BYTE)
        if (posBytes < 0) return 0L
        val seconds = BASS.BASS_ChannelBytes2Seconds(stream, posBytes)
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    fun isPlaying(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        BASS.BASS_ChannelIsActive(stream) == BASS.BASS_ACTIVE_PLAYING
    }

    fun isComplete(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        val state = BASS.BASS_ChannelIsActive(stream)
        val pos = getCurrentPositionMsLocked()
        val dur = getDurationMsLocked()
        state == BASS.BASS_ACTIVE_STOPPED && (dur > 0 && pos >= dur - 200L)
    }

    fun releaseStream() {
        synchronized(streamLock) {
            releaseStreamLocked()
        }
    }

    private fun releaseStreamLocked() {
        if (activeStream != 0) {
            runCatching {
                BASS.BASS_ChannelStop(activeStream)
                BASS.BASS_StreamFree(activeStream)
            }
            activeStream = 0
        }
    }

    fun release() {
        synchronized(fontInitLock) {
            var oldPrimary = 0
            var oldSecondary = 0
            synchronized(streamLock) {
                releaseStreamLocked()
                oldPrimary = primaryFontHandle
                primaryFontHandle = 0
                loadedPrimaryPath = null
                oldSecondary = secondaryFontHandle
                secondaryFontHandle = 0
                loadedSecondaryPath = null
            }
            if (oldPrimary != 0) {
                runCatching { BASSMIDI.BASS_MIDI_FontFree(oldPrimary) }
            }
            if (oldSecondary != 0) {
                runCatching { BASSMIDI.BASS_MIDI_FontFree(oldSecondary) }
            }
        }
    }
}
