package com.example.midikaraokeplayer.player

import android.content.Context
import android.media.AudioManager
import android.os.ParcelFileDescriptor
import android.util.Log
import com.un4seen.bass.BASS
import com.un4seen.bass.BASSMIDI
import java.io.File

/**
 * High-performance BASSMIDI Native Synthesizer Backend.
 *
 * Provides audiophile-grade General MIDI SoundFont (.sf2 / .sf3) software synthesis
 * powered by Un4seen Developments BASS and BASSMIDI native libraries.
 */
class BassMidiSynthesizer(private val context: Context) {

    init {
        runCatching {
            System.loadLibrary("bass")
            System.loadLibrary("bassmidi")
        }.onFailure { e ->
            Log.e("BassMidiSynthesizer", "Native library load failed: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "BassMidiSynthesizer"
        @Volatile
        private var isBassInitialized = false
        @Volatile
        private var activeSampleRateHz = 44100

        @Synchronized
        fun ensureInitialized(sampleRateHz: Int = activeSampleRateHz): Boolean {
            val validRate = if (sampleRateHz == 48000) 48000 else 44100
            if (isBassInitialized && activeSampleRateHz == validRate) return true
            if (isBassInitialized && activeSampleRateHz != validRate) {
                runCatching { BASS.BASS_Free() }
                isBassInitialized = false
            }
            return runCatching {
                runCatching {
                    // Enable 32-bit float mixing headroom to prevent hard clipping on multi-voice chords + reverb
                    BASS.BASS_SetConfig(BASS.BASS_CONFIG_FLOAT, 1)
                }
                val ok = BASS.BASS_Init(-1, validRate, BASS.BASS_DEVICE_FREQ)
                if (ok || BASS.BASS_ErrorGetCode() == BASS.BASS_ERROR_ALREADY) {
                    isBassInitialized = true
                    activeSampleRateHz = validRate
                    // Configure high polyphony (128 voices) for rich 16-channel MIDI arrangements
                    runCatching {
                        BASS.BASS_SetConfig(BASSMIDI.BASS_CONFIG_MIDI_VOICES, 128)
                    }
                    Log.i(TAG, "BASS audio engine initialized at ${validRate}Hz (Version: ${Integer.toHexString(BASS.BASS_GetVersion())})")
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

        @Synchronized
        fun reinitializeBassDevice(sampleRateHz: Int): Boolean {
            val validRate = if (sampleRateHz == 48000) 48000 else 44100
            runCatching { BASS.BASS_Free() }
            isBassInitialized = false
            return ensureInitialized(validRate)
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
    private var lastLoadedMidiFile: File? = null

    @Volatile
    private var lastVolumeFraction: Float = 1.0f

    @Volatile
    private var lastSpeedMultiplier: Float = 1.0f

    @Volatile
    private var baseDurationMs: Long = 0L

    @Volatile
    private var reverbLevel: Float = 0.35f

    @Volatile
    private var userStoppedOrPaused: Boolean = false

    private fun resolvePreferredSampleRate(): Int {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val nativeRate = am?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 44100
            if (nativeRate == 48000) 48000 else 44100
        }.getOrDefault(44100)
    }

    /**
     * Initializes BASS and mounts the General MIDI SoundFont bank (.sf2).
     * Uses ParcelFileDescriptor for /sdcard/ custom SoundFont files to bypass Scoped Storage limits.
     */
    fun loadSoundFonts(soundFontFile: File?, secondaryFile: File? = null): Boolean {
        if (!ensureInitialized(resolvePreferredSampleRate())) return false
        if (soundFontFile == null || !soundFontFile.exists() || !soundFontFile.isFile || soundFontFile.length() < 100) return false

        return synchronized(fontInitLock) {
            val path = soundFontFile.absolutePath
            var newFontHandle = 0
            var fontChanged = false
            val currentPath = loadedPrimaryPath
            val currentHandle = primaryFontHandle

            if (path == currentPath && currentHandle != 0) {
                return@synchronized true
            }

            // 1. Primary Attempt: Open via ParcelFileDescriptor to bypass Android 11+ Scoped Storage POSIX fopen() limits
            var font = runCatching {
                ParcelFileDescriptor.open(soundFontFile, ParcelFileDescriptor.MODE_READ_ONLY)?.use { pfd ->
                    BASSMIDI.BASS_MIDI_FontInit(pfd, 0)
                } ?: 0
            }.getOrDefault(0)

            // 2. Secondary Attempt: Direct file path String
            if (font == 0) {
                font = runCatching {
                    BASSMIDI.BASS_MIDI_FontInit(path, 0)
                }.getOrDefault(0)
            }

            // 3. Fallback Attempt: Bundled Asset (if default asset)
            if (font == 0 && soundFontFile.name.contains("Default", ignoreCase = true)) {
                font = runCatching {
                    val asset = BASS.Asset(context.assets, "defaultsounfont/Default.sf2")
                    BASSMIDI.BASS_MIDI_FontInit(asset, 0)
                }.getOrDefault(0)
            }

            if (font != 0) {
                BASSMIDI.BASS_MIDI_FontSetVolume(font, 1.35f)
                newFontHandle = font
                fontChanged = true
                Log.i(TAG, "Mounted General MIDI SoundFont handle $font for: $path")
            } else {
                val errCode = BASS.BASS_ErrorGetCode()
                Log.e(TAG, "BASS_MIDI_FontInit failed for $path with code: $errCode")
                return@synchronized false
            }

            var oldFontToFree = 0

            synchronized(streamLock) {
                oldFontToFree = primaryFontHandle
                primaryFontHandle = newFontHandle
                loadedPrimaryPath = path

                if (activeStream != 0 && primaryFontHandle != 0) {
                    applyFontsToStreamLocked(activeStream)
                }
            }

            if (oldFontToFree != 0) {
                runCatching { BASSMIDI.BASS_MIDI_FontFree(oldFontToFree) }
            }

            true
        }
    }

    /**
     * Re-initializes the BASS audio output device when a Bluetooth speaker / USB DAC / wired headset
     * connects or disconnects so BASS binds to the new Android default audio route cleanly.
     */
    fun handleAudioRouteChanged(route: AudioRouteInfo): Boolean {
        val targetRate = route.recommendedSampleRateHz
        return synchronized(fontInitLock) {
            val currentFile = loadedPrimaryPath?.let { File(it) }?.takeIf { it.exists() }

            var hadActiveStream = false
            var wasPlaying = false
            var positionMs = 0L
            val savedSpeed = lastSpeedMultiplier
            var fontToFree = 0
            val midiFile = synchronized(streamLock) {
                val stream = activeStream
                val fileSnapshot = if (stream != 0) {
                    hadActiveStream = true
                    wasPlaying = BASS.BASS_ChannelIsActive(stream) == BASS.BASS_ACTIVE_PLAYING
                    positionMs = getCurrentPositionMsLocked()
                    lastLoadedMidiFile
                } else {
                    null
                }
                releaseStreamLocked()
                fontToFree = primaryFontHandle
                primaryFontHandle = 0
                loadedPrimaryPath = null
                fileSnapshot
            }

            if (fontToFree != 0) {
                runCatching { BASSMIDI.BASS_MIDI_FontFree(fontToFree) }
            }

            val reinitOk = reinitializeBassDevice(targetRate)
            if (!reinitOk) return@synchronized false

            if (currentFile != null) {
                loadSoundFonts(currentFile)
            }

            if (hadActiveStream && midiFile != null && midiFile.exists() && midiFile.length() >= 14L) {
                if (loadMidi(midiFile)) {
                    synchronized(streamLock) {
                        if (savedSpeed != 1.0f) {
                            lastSpeedMultiplier = savedSpeed
                            BASS.BASS_ChannelSetAttribute(activeStream, BASSMIDI.BASS_ATTRIB_MIDI_SPEED, savedSpeed.coerceIn(0.5f, 2.0f))
                        }
                        if (positionMs > 0L) {
                            seekToLocked(positionMs)
                        }
                        BASS.BASS_ChannelSetAttribute(activeStream, BASS.BASS_ATTRIB_VOL, lastVolumeFraction.coerceIn(0f, 3f))
                        if (wasPlaying) {
                            userStoppedOrPaused = false
                            BASS.BASS_ChannelPlay(activeStream, false)
                        } else {
                            userStoppedOrPaused = true
                        }
                    }
                }
            }
            Log.i(TAG, "Re-routed BASSMIDI for device='${route.deviceName ?: "default"}' bt=${route.isBluetoothOutput} rate=${targetRate}Hz")
            true
        }
    }

    private fun applyFontsToStreamLocked(stream: Int) {
        if (stream == 0 || primaryFontHandle == 0) return

        val fontConfig = arrayOf(
            BASSMIDI.BASS_MIDI_FONT().apply {
                font = primaryFontHandle
                preset = -1 // All GM presets (Pianos, Guitars, Basses, Strings, Brass, Flute, Synth)
                bank = 0    // GM Melodic Bank 0
            },
            BASSMIDI.BASS_MIDI_FONT().apply {
                font = primaryFontHandle
                preset = -1 // All GM presets
                bank = 128  // GM Drum Kits & Percussion Bank 128
            }
        )

        BASSMIDI.BASS_MIDI_StreamSetFonts(stream, fontConfig, fontConfig.size)
    }

    /**
     * Returns true if SoundFonts are already loaded and mounted in the BASSMIDI synthesizer.
     */
    fun hasLoadedSoundFonts(): Boolean = primaryFontHandle != 0

    /**
     * Creates a high-definition BASSMIDI stream from a raw MIDI file with Sinc interpolation and reverb.
     */
    fun loadMidi(file: File): Boolean {
        val targetRate = activeSampleRateHz
        if (!ensureInitialized(targetRate)) return false
        if (!file.exists() || file.length() < 14) return false

        return synchronized(streamLock) {
            if (primaryFontHandle == 0) {
                runCatching {
                    val sfMgr = SoundFontManager(context)
                    val primarySf = sfMgr.getSoundFontFile(sfMgr.getActiveSoundFont())
                    if (primarySf != null && primarySf.exists()) {
                        loadSoundFonts(primarySf)
                    } else {
                        val defaultAsset = BASS.Asset(context.assets, "defaultsounfont/Default.sf2")
                        val handle = BASSMIDI.BASS_MIDI_FontInit(defaultAsset, 0)
                        if (handle != 0) {
                            BASSMIDI.BASS_MIDI_FontSetVolume(handle, 1.35f)
                            primaryFontHandle = handle
                            loadedPrimaryPath = "defaultsounfont/Default.sf2"
                        }
                    }
                }
            }
            if (primaryFontHandle == 0) {
                Log.w(TAG, "Cannot load MIDI into BASSMIDI: no SoundFont mounted (primaryFontHandle == 0)")
                return@synchronized false
            }
            releaseStreamLocked()

            runCatching {
                userStoppedOrPaused = false
                lastSpeedMultiplier = 1.0f
                val flags = BASSMIDI.BASS_MIDI_SINCINTER or BASSMIDI.BASS_MIDI_DECAYSEEK

                // 1. Primary Attempt: Open via ParcelFileDescriptor for Android 11+ Scoped Storage native access
                var stream = runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)?.use { pfd ->
                        BASSMIDI.BASS_MIDI_StreamCreateFile(pfd, 0L, 0L, flags, targetRate)
                    } ?: 0
                }.getOrDefault(0)

                // 2. Secondary Attempt: Direct file path String
                if (stream == 0) {
                    stream = BASSMIDI.BASS_MIDI_StreamCreateFile(file.absolutePath, 0L, 0L, flags, targetRate)
                }

                if (stream != 0) {
                    activeStream = stream
                    lastLoadedMidiFile = file
                    applyFontsToStreamLocked(stream)
                    setReverbLevelLocked(reverbLevel)
                    BASS.BASS_ChannelSetAttribute(stream, BASS.BASS_ATTRIB_VOL, lastVolumeFraction.coerceIn(0f, 3f))
                    baseDurationMs = getRawDurationMsLocked()
                    Log.i(TAG, "Loaded BASSMIDI stream handle: $stream @ ${targetRate}Hz (Duration: ${baseDurationMs}ms, Vol: $lastVolumeFraction)")
                    true
                } else {
                    Log.e(TAG, "BASS_MIDI_StreamCreateFile failed with code: ${BASS.BASS_ErrorGetCode()} for ${file.absolutePath}")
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
            // Scale reverb attribute (0.0 .. 1.0 -> 0.0 .. 1.4 for lush karaoke hall ambience)
            BASS.BASS_ChannelSetAttribute(stream, BASSMIDI.BASS_ATTRIB_MIDI_REVERB, reverbLevel * 1.4f)
        }
    }

    fun play(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        userStoppedOrPaused = false
        val ok = BASS.BASS_ChannelPlay(stream, false)
        if (!ok) {
            val err = BASS.BASS_ErrorGetCode()
            Log.e(TAG, "BASS_ChannelPlay failed with error code: $err (stream: $stream)")
        }
        ok
    }

    fun pause(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        userStoppedOrPaused = true
        BASS.BASS_ChannelPause(stream)
    }

    fun stop(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        userStoppedOrPaused = true
        BASS.BASS_ChannelStop(stream)
    }

    fun seekTo(positionMs: Long): Boolean = synchronized(streamLock) {
        seekToLocked(positionMs)
    }

    private fun seekToLocked(positionMs: Long): Boolean {
        val stream = activeStream
        if (stream == 0) return false
        val clampedPos = positionMs.coerceAtLeast(0L)
        val rawDur = getRawDurationMsLocked()
        val baseDur = baseDurationMs
        val targetRawMs = if (baseDur > 0L && rawDur > 0L && rawDur != baseDur) {
            val calc = (clampedPos.toDouble() * rawDur.toDouble()) / baseDur.toDouble()
            if (calc.isFinite()) calc.toLong().coerceIn(0L, rawDur) else clampedPos
        } else {
            clampedPos
        }
        val posSeconds = targetRawMs.toDouble() / 1000.0
        val posBytes = BASS.BASS_ChannelSeconds2Bytes(stream, posSeconds)
        return BASS.BASS_ChannelSetPosition(stream, posBytes, BASS.BASS_POS_BYTE)
    }

    fun setVolume(volumeFraction: Float): Boolean = synchronized(streamLock) {
        val clamped = volumeFraction.coerceIn(0f, 3f)
        lastVolumeFraction = clamped
        val stream = activeStream
        if (stream == 0) return@synchronized false
        BASS.BASS_ChannelSetAttribute(stream, BASS.BASS_ATTRIB_VOL, clamped)
    }

    fun setSpeed(speedMultiplier: Float): Boolean = synchronized(streamLock) {
        val clamped = speedMultiplier.coerceIn(0.5f, 2.0f)
        lastSpeedMultiplier = clamped
        val stream = activeStream
        if (stream == 0) return@synchronized false
        BASS.BASS_ChannelSetAttribute(stream, BASSMIDI.BASS_ATTRIB_MIDI_SPEED, clamped)
    }

    fun getDurationMs(): Long = synchronized(streamLock) {
        getDurationMsLocked()
    }

    private fun getRawDurationMsLocked(): Long {
        val stream = activeStream
        if (stream == 0) return 0L
        val lenBytes = BASS.BASS_ChannelGetLength(stream, BASS.BASS_POS_BYTE)
        if (lenBytes < 0) return 0L
        val seconds = BASS.BASS_ChannelBytes2Seconds(stream, lenBytes)
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    private fun getDurationMsLocked(): Long {
        val raw = getRawDurationMsLocked()
        return if (baseDurationMs > 0L) baseDurationMs else raw
    }

    fun getCurrentPositionMs(): Long = synchronized(streamLock) {
        getCurrentPositionMsLocked()
    }

    private fun getRawCurrentPositionMsLocked(): Long {
        val stream = activeStream
        if (stream == 0) return 0L
        val posBytes = BASS.BASS_ChannelGetPosition(stream, BASS.BASS_POS_BYTE)
        if (posBytes < 0) return 0L
        val seconds = BASS.BASS_ChannelBytes2Seconds(stream, posBytes)
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    private fun getCurrentPositionMsLocked(): Long {
        val rawPos = getRawCurrentPositionMsLocked()
        val rawDur = getRawDurationMsLocked()
        val baseDur = baseDurationMs
        return if (baseDur > 0L && rawDur > 0L && rawDur != baseDur) {
            val calc = (rawPos.toDouble() * baseDur.toDouble()) / rawDur.toDouble()
            if (calc.isFinite()) calc.toLong().coerceIn(0L, baseDur) else rawPos
        } else {
            rawPos
        }
    }

    fun isPlaying(): Boolean = synchronized(streamLock) {
        val stream = activeStream
        if (stream == 0) return@synchronized false
        BASS.BASS_ChannelIsActive(stream) == BASS.BASS_ACTIVE_PLAYING
    }

    fun isComplete(): Boolean = synchronized(streamLock) {
        if (userStoppedOrPaused) return@synchronized false
        val stream = activeStream
        if (stream == 0) return@synchronized false
        val state = BASS.BASS_ChannelIsActive(stream)
        val pos = getRawCurrentPositionMsLocked()
        val dur = getRawDurationMsLocked()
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
        lastLoadedMidiFile = null
        baseDurationMs = 0L
    }

    fun release() {
        synchronized(fontInitLock) {
            var oldPrimary = 0
            synchronized(streamLock) {
                releaseStreamLocked()
                lastLoadedMidiFile = null
                oldPrimary = primaryFontHandle
                primaryFontHandle = 0
                loadedPrimaryPath = null
            }
            if (oldPrimary != 0) {
                runCatching { BASSMIDI.BASS_MIDI_FontFree(oldPrimary) }
            }
        }
    }
}
