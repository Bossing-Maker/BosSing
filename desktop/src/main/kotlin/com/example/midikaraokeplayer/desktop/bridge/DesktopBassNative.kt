package com.example.midikaraokeplayer.desktop.bridge

import com.example.midikaraokeplayer.desktop.DesktopAppDirectoryResolver
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import java.io.File

/**
 * JNA native bindings for Un4seen BASS (bass.dll) and BASSMIDI (bassmidi.dll) on Desktop.
 * Gracefully probes common installation/build directories and leaves [isAvailable] = false
 * when the proprietary Un4seen DLLs are not present on the host system.
 */
object DesktopBassNative {

    const val BASS_OK = 0
    const val BASS_ERROR_ALREADY = 14
    const val BASS_UNICODE = 0x80000000.toInt()

    const val BASS_ACTIVE_STOPPED = 0
    const val BASS_ACTIVE_PLAYING = 1
    const val BASS_ACTIVE_PAUSED = 3

    const val BASS_POS_BYTE = 0
    const val BASS_ATTRIB_VOL = 2

    const val BASS_CONFIG_MIDI_VOICES = 0x10401
    const val BASS_CONFIG_DEV_DEFAULT = 36
    const val BASS_DEVICE_ENABLED = 1
    const val BASS_DEVICE_DEFAULT = 2
    const val BASS_MIDI_DECAYSEEK = 0x4000
    const val BASS_MIDI_SINCINTER = 0x800000

    const val BASS_ATTRIB_MIDI_VOICES = 0x12003
    const val BASS_ATTRIB_MIDI_SPEED = 0x12008
    const val BASS_ATTRIB_MIDI_REVERB = 0x12009

    const val MIDI_EVENT_SOUNDOFF = 16
    const val MIDI_EVENT_NOTESOFF = 18
    const val MIDI_EVENT_MIXLEVEL = 0x10000
    const val MIDI_EVENT_TRANSPOSE = 0x10001

    @Structure.FieldOrder("name", "driver", "flags")
    open class BassDeviceInfo : Structure() {
        @JvmField var name: Pointer? = null
        @JvmField var driver: Pointer? = null
        @JvmField var flags: Int = 0
    }

    @Structure.FieldOrder("font", "preset", "bank")
    open class BassMidiFont : Structure() {
        @JvmField var font: Int = 0
        @JvmField var preset: Int = -1
        @JvmField var bank: Int = 0
    }

    @Structure.FieldOrder("name", "copyright", "comment", "presets", "samsize", "samload", "samtype")
    open class BassMidiFontInfo : Structure() {
        @JvmField var name: Pointer? = null
        @JvmField var copyright: Pointer? = null
        @JvmField var comment: Pointer? = null
        @JvmField var presets: Int = 0
        @JvmField var samsize: Int = 0
        @JvmField var samload: Int = 0
        @JvmField var samtype: Int = 0
    }

    interface BassLibrary : Library {
        fun BASS_GetVersion(): Int
        fun BASS_ErrorGetCode(): Int
        fun BASS_SetConfig(option: Int, value: Int): Boolean
        fun BASS_GetConfig(option: Int): Int
        fun BASS_GetDeviceInfo(device: Int, info: BassDeviceInfo): Boolean
        fun BASS_Init(device: Int, freq: Int, flags: Int): Boolean
        fun BASS_Free(): Boolean
        fun BASS_ChannelPlay(handle: Int, restart: Boolean): Boolean
        fun BASS_ChannelPause(handle: Int): Boolean
        fun BASS_ChannelStop(handle: Int): Boolean
        fun BASS_ChannelIsActive(handle: Int): Int
        fun BASS_ChannelSetAttribute(handle: Int, attrib: Int, value: Float): Boolean
        fun BASS_ChannelSlideAttribute(handle: Int, attrib: Int, value: Float, time: Int): Boolean
        fun BASS_ChannelIsSliding(handle: Int, attrib: Int): Boolean
        fun BASS_ChannelGetLength(handle: Int, mode: Int): Long
        fun BASS_ChannelGetPosition(handle: Int, mode: Int): Long
        fun BASS_ChannelSetPosition(handle: Int, pos: Long, mode: Int): Boolean
        fun BASS_ChannelSeconds2Bytes(handle: Int, pos: Double): Long
        fun BASS_ChannelBytes2Seconds(handle: Int, pos: Long): Double
        fun BASS_StreamFree(handle: Int): Boolean
    }

    interface BassMidiLibrary : Library {
        fun BASS_MIDI_GetVersion(): Int
        fun BASS_MIDI_FontInit(file: WString, flags: Int): Int
        fun BASS_MIDI_FontInit(file: String, flags: Int): Int
        fun BASS_MIDI_FontFree(handle: Int): Boolean
        fun BASS_MIDI_FontSetVolume(handle: Int, volume: Float): Boolean
        fun BASS_MIDI_FontGetInfo(handle: Int, info: BassMidiFontInfo): Boolean
        fun BASS_MIDI_StreamCreateFile(mem: Boolean, file: Pointer, offset: Long, length: Long, flags: Int, freq: Int): Int
        fun BASS_MIDI_StreamCreateFile(mem: Boolean, file: WString, offset: Long, length: Long, flags: Int, freq: Int): Int
        fun BASS_MIDI_StreamCreateFile(mem: Boolean, file: String, offset: Long, length: Long, flags: Int, freq: Int): Int
        fun BASS_MIDI_StreamSetFonts(handle: Int, fonts: Pointer, count: Int): Boolean
        fun BASS_MIDI_StreamEvent(handle: Int, chan: Int, event: Int, param: Int): Boolean
    }

    @Volatile
    var bass: BassLibrary? = null
        private set

    @Volatile
    var bassMidi: BassMidiLibrary? = null
        private set

    @Volatile
    var loadedBassPath: String? = null
        private set

    @Volatile
    var loadedBassMidiPath: String? = null
        private set

    @Volatile
    var lastLoadError: String? = null
        private set

    val isAvailable: Boolean
        get() = bass != null && bassMidi != null

    val isWindowsHost: Boolean
        get() = (System.getProperty("os.name") ?: "").lowercase().contains("win")

    init {
        loadLibraries()
    }

    fun getSuggestedDllDirectory(): File {
        val workDir = File(System.getProperty("user.dir") ?: ".")
        val desktopSubdir = File(workDir, "desktop")
        if (desktopSubdir.isDirectory && File(desktopSubdir, "build.gradle.kts").isFile) {
            return File(desktopSubdir, "libs/x64")
        }
        val appRoot = DesktopAppDirectoryResolver.resolveAppRootDir()
        return File(appRoot, "libs/x64")
    }

    fun getCandidateDirectories(extraDirs: List<File> = emptyList()): List<File> {
        val workDir = File(System.getProperty("user.dir") ?: ".")
        val appRoot = DesktopAppDirectoryResolver.resolveAppRootDir()
        val localAppData = System.getenv("LOCALAPPDATA")
        val jarDir = runCatching {
            DesktopBassNative::class.java.protectionDomain?.codeSource?.location?.toURI()?.let { uri ->
                File(uri).let { if (it.isFile) it.parentFile else it }
            }
        }.getOrNull()

        val candidates = mutableListOf<File>().apply {
            addAll(extraDirs)
            add(File(appRoot, ""))
            add(File(appRoot, "bin"))
            add(File(appRoot, "libs/x64"))
            add(File(appRoot, "libs"))
            add(File(appRoot, "Assets/libs"))
            add(File(appRoot, "Assets/libs/x64"))
            add(workDir)
            add(File(workDir, "bin"))
            add(File(workDir, "libs/x64"))
            add(File(workDir, "libs"))
            add(File(workDir, "desktop"))
            add(File(workDir, "desktop/libs/x64"))
            add(File(workDir, "desktop/build/install/desktop"))
            add(File(workDir, "desktop/build/install/desktop/bin"))
            add(File(workDir, "build/install/desktop"))
            add(File(workDir, "build/install/desktop/bin"))
            if (jarDir != null) {
                add(jarDir)
                add(File(jarDir, "bin"))
                add(File(jarDir, "libs/x64"))
                jarDir.parentFile?.let { parent ->
                    add(parent)
                    add(File(parent, "bin"))
                    add(File(parent, "libs/x64"))
                    add(File(parent, "libs"))
                }
            }
            if (!localAppData.isNullOrBlank()) {
                val appDataRoot = File(localAppData, "BosSingKaraokePC")
                add(appDataRoot)
                add(File(appDataRoot, "libs/x64"))
                add(File(appDataRoot, "bin"))
            }
        }

        val seen = mutableSetOf<String>()
        return candidates.filter { dir ->
            val key = runCatching { dir.canonicalPath.lowercase() }.getOrElse { dir.absolutePath.lowercase() }
            seen.add(key)
        }
    }

    @Synchronized
    fun loadLibraries(extraDirs: List<File> = emptyList()): Boolean {
        if (isAvailable) return true

        val osName = (System.getProperty("os.name") ?: "").lowercase()
        val (bassLibFileName, bassMidiLibFileName) = when {
            osName.contains("win") -> "bass.dll" to "bassmidi.dll"
            osName.contains("mac") -> "libbass.dylib" to "libbassmidi.dylib"
            else -> "libbass.so" to "libbassmidi.so"
        }

        val dirs = getCandidateDirectories(extraDirs)
        val errors = mutableListOf<String>()

        // 1. Search candidate directories containing both libraries together first, then separately
        var foundBassFile: File? = null
        var foundMidiFile: File? = null

        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val bFile = File(dir, bassLibFileName)
            val mFile = File(dir, bassMidiLibFileName)
            if (bFile.isFile && mFile.isFile) {
                foundBassFile = bFile
                foundMidiFile = mFile
                break
            }
            if (foundBassFile == null && bFile.isFile) foundBassFile = bFile
            if (foundMidiFile == null && mFile.isFile) foundMidiFile = mFile
        }

        if (foundBassFile != null && foundMidiFile != null) {
            try {
                foundBassFile.parentFile?.absolutePath?.let { parent ->
                    NativeLibrary.addSearchPath("bass", parent)
                    NativeLibrary.addSearchPath("bassmidi", parent)
                }
                foundMidiFile.parentFile?.absolutePath?.let { parent ->
                    NativeLibrary.addSearchPath("bassmidi", parent)
                }
                val loadedBass = Native.load(foundBassFile.absolutePath, BassLibrary::class.java)
                val loadedMidi = Native.load(foundMidiFile.absolutePath, BassMidiLibrary::class.java)
                bass = loadedBass
                bassMidi = loadedMidi
                loadedBassPath = foundBassFile.absolutePath
                loadedBassMidiPath = foundMidiFile.absolutePath
                lastLoadError = null
                println("🎹 BASSMIDI native libraries loaded from: ${foundMidiFile.parentFile?.absolutePath}")
                return true
            } catch (t: Throwable) {
                errors.add("Direct path load failed (${foundMidiFile.absolutePath}): ${t.message}")
                bass = null
                bassMidi = null
            }
        }

        // 2. Fallback to system library search path (jna.library.path / PATH)
        return try {
            val loadedBass = Native.load("bass", BassLibrary::class.java)
            val loadedMidi = Native.load("bassmidi", BassMidiLibrary::class.java)
            bass = loadedBass
            bassMidi = loadedMidi
            loadedBassPath = "system:bass"
            loadedBassMidiPath = "system:bassmidi"
            lastLoadError = null
            println("🎹 BASSMIDI native libraries loaded from system library path.")
            true
        } catch (t: Throwable) {
            errors.add("System path load failed: ${t.message}")
            lastLoadError = errors.joinToString(" | ")
            bass = null
            bassMidi = null
            false
        }
    }
}
