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

    private var activeStream: Int = 0
    private var primaryFontHandle: Int = 0
    private var loadedPrimaryPath: String? = null

    private var secondaryFontHandle: Int = 0
    private var loadedSecondaryPath: String? = null

    private var reverbLevel: Float = 0.35f

    /**
     * Initializes BASS and mounts the Primary GM SoundFont (.sf2) and optional Secondary HD Layer SoundFont (.sf2).
     */
    fun loadSoundFonts(primaryFile: File?, secondaryFile: File? = null): Boolean {
        if (!ensureInitialized()) return false
        if (primaryFile == null || !primaryFile.exists() || primaryFile.length() < 100) {
            Log.w(TAG, "Invalid Primary SoundFont file: ${primaryFile?.absolutePath}")
            return false
        }

        val primaryOk = runCatching {
            val path = primaryFile.absolutePath
            if (path != loadedPrimaryPath || primaryFontHandle == 0) {
                if (primaryFontHandle != 0) {
                    BASSMIDI.BASS_MIDI_FontFree(primaryFontHandle)
                    primaryFontHandle = 0
                }
                val font = BASSMIDI.BASS_MIDI_FontInit(path, 0)
                if (font != 0) {
                    primaryFontHandle = font
                    loadedPrimaryPath = path
                    // Presence boost on SoundFont samples so BASSMIDI HD matches Sonivox loudness
                    BASSMIDI.BASS_MIDI_FontSetVolume(font, 1.45f)
                    Log.i(TAG, "Mounted Primary SoundFont successfully: $path (Handle: $font)")
                    true
                } else {
                    Log.w(TAG, "BASS_MIDI_FontInit failed for $path with error: ${BASS.BASS_ErrorGetCode()}")
                    false
                }
            } else {
                true
            }
        }.getOrElse { false }

        // Optional Secondary HD Layer SoundFont
        runCatching {
            if (secondaryFile == null || !secondaryFile.exists() || secondaryFile.length() < 100 ||
                secondaryFile.absolutePath == primaryFile.absolutePath
            ) {
                if (secondaryFontHandle != 0) {
                    BASSMIDI.BASS_MIDI_FontFree(secondaryFontHandle)
                    secondaryFontHandle = 0
                    loadedSecondaryPath = null
                }
            } else {
                val secPath = secondaryFile.absolutePath
                if (secPath != loadedSecondaryPath || secondaryFontHandle == 0) {
                    if (secondaryFontHandle != 0) {
                        BASSMIDI.BASS_MIDI_FontFree(secondaryFontHandle)
                        secondaryFontHandle = 0
                    }
                    val secFont = BASSMIDI.BASS_MIDI_FontInit(secPath, 0)
                    if (secFont != 0) {
                        secondaryFontHandle = secFont
                        loadedSecondaryPath = secPath
                        BASSMIDI.BASS_MIDI_FontSetVolume(secFont, 1.45f)
                        Log.i(TAG, "Mounted Secondary HD SoundFont successfully: $secPath (Handle: $secFont)")
                    }
                }
            }
        }

        if (activeStream != 0 && primaryFontHandle != 0) {
            applyFontsToStream(activeStream)
        }

        return primaryOk
    }

    /**
     * Backwards-compatible single SoundFont loader.
     */
    fun loadSoundFont(soundFontFile: File?): Boolean {
        return loadSoundFonts(soundFontFile, null)
    }

    private fun applyFontsToStream(stream: Int) {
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

        releaseStream()

        return runCatching {
            // Enable Sinc sample interpolation (BASS_MIDI_SINCINTER) and natural decay on seek (BASS_MIDI_DECAYSEEK)
            val flags = BASSMIDI.BASS_MIDI_SINCINTER or BASSMIDI.BASS_MIDI_DECAYSEEK
            val stream = BASSMIDI.BASS_MIDI_StreamCreateFile(file.absolutePath, 0L, 0L, flags, 44100)
            if (stream != 0) {
                activeStream = stream
                applyFontsToStream(stream)
                setReverbLevel(reverbLevel)
                Log.i(TAG, "Loaded BASSMIDI HD stream handle: $stream (Duration: ${getDurationMs()}ms)")
                true
            } else {
                Log.w(TAG, "BASS_MIDI_StreamCreateFile failed with code: ${BASS.BASS_ErrorGetCode()}")
                false
            }
        }.getOrElse { false }
    }

    fun setReverbLevel(level: Float) {
        reverbLevel = level.coerceIn(0f, 1f)
        val stream = activeStream
        if (stream == 0) return
        runCatching {
            // Scale reverb attribute (0.0 .. 1.0 -> 0.0 .. 1.5 for lush karaoke hall ambience)
            BASS.BASS_ChannelSetAttribute(stream, BASSMIDI.BASS_ATTRIB_MIDI_REVERB, reverbLevel * 1.4f)
        }
    }

    fun play(): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        return BASS.BASS_ChannelPlay(stream, false)
    }

    fun pause(): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        return BASS.BASS_ChannelPause(stream)
    }

    fun stop(): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        return BASS.BASS_ChannelStop(stream)
    }

    fun seekTo(positionMs: Long): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        val posSeconds = (positionMs.coerceAtLeast(0L)).toDouble() / 1000.0
        val posBytes = BASS.BASS_ChannelSeconds2Bytes(stream, posSeconds)
        return BASS.BASS_ChannelSetPosition(stream, posBytes, BASS.BASS_POS_BYTE)
    }

    fun setVolume(volumeFraction: Float): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        // Allow up to 3.0f (Overdrive / High Gain boost) for maximum punch on stereo/TV amplifiers
        return BASS.BASS_ChannelSetAttribute(stream, BASS.BASS_ATTRIB_VOL, volumeFraction.coerceIn(0f, 3f))
    }

    fun setSpeed(speedMultiplier: Float): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        return BASS.BASS_ChannelSetAttribute(stream, BASSMIDI.BASS_ATTRIB_MIDI_SPEED, speedMultiplier.coerceIn(0.5f, 2.0f))
    }

    fun getDurationMs(): Long {
        val stream = activeStream
        if (stream == 0) return 0L
        val lenBytes = BASS.BASS_ChannelGetLength(stream, BASS.BASS_POS_BYTE)
        if (lenBytes < 0) return 0L
        val seconds = BASS.BASS_ChannelBytes2Seconds(stream, lenBytes)
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    fun getCurrentPositionMs(): Long {
        val stream = activeStream
        if (stream == 0) return 0L
        val posBytes = BASS.BASS_ChannelGetPosition(stream, BASS.BASS_POS_BYTE)
        if (posBytes < 0) return 0L
        val seconds = BASS.BASS_ChannelBytes2Seconds(stream, posBytes)
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    fun isPlaying(): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        return BASS.BASS_ChannelIsActive(stream) == BASS.BASS_ACTIVE_PLAYING
    }

    fun isComplete(): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        val state = BASS.BASS_ChannelIsActive(stream)
        val pos = getCurrentPositionMs()
        val dur = getDurationMs()
        return state == BASS.BASS_ACTIVE_STOPPED && (dur > 0 && pos >= dur - 200L)
    }

    fun releaseStream() {
        if (activeStream != 0) {
            runCatching {
                BASS.BASS_ChannelStop(activeStream)
                BASS.BASS_StreamFree(activeStream)
            }
            activeStream = 0
        }
    }

    fun release() {
        releaseStream()
        if (primaryFontHandle != 0) {
            runCatching { BASSMIDI.BASS_MIDI_FontFree(primaryFontHandle) }
            primaryFontHandle = 0
            loadedPrimaryPath = null
        }
        if (secondaryFontHandle != 0) {
            runCatching { BASSMIDI.BASS_MIDI_FontFree(secondaryFontHandle) }
            secondaryFontHandle = 0
            loadedSecondaryPath = null
        }
    }
}
