package com.example.midikaraokeplayer.desktop.audio

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.DataLine
import javax.sound.sampled.Mixer
import javax.sound.sampled.SourceDataLine

/**
 * Shared Java Sound (javax.sound.sampled) output device resolution and format fallback helper for :desktop.
 * Ensures SFX, Button Voice, Mic Monitor, and Performance Recording playback bind cleanly to newly
 * connected Bluetooth A2DP speakers (including stereo upmix when Bluetooth rejects mono SourceDataLine).
 */
object DesktopAudioDeviceHelper {

    @Volatile
    var preferredOutputDeviceName: String = ""

    fun listOutputDeviceNames(): List<String> {
        val names = linkedSetOf<String>()
        val mixers = runCatching { AudioSystem.getMixerInfo() }.getOrElse { emptyArray() }
        for (info in mixers) {
            val rawName = info.name?.trim().orEmpty()
            if (rawName.isEmpty() || rawName.startsWith("Port ", ignoreCase = true)) continue
            val supported = runCatching {
                val mixer = AudioSystem.getMixer(info)
                mixer.sourceLineInfo.any { lineInfo ->
                    lineInfo is DataLine.Info && SourceDataLine::class.java.isAssignableFrom(lineInfo.lineClass)
                }
            }.getOrDefault(false)
            if (supported) {
                names.add(rawName)
            }
        }
        return names.toList()
    }

    private fun resolveCandidateOutputMixers(preferredName: String): List<Mixer.Info> {
        val mixers = runCatching { AudioSystem.getMixerInfo() }.getOrElse { return emptyList() }
        val outputMixers = mixers.filter { info ->
            val rawName = info.name?.trim().orEmpty()
            rawName.isNotEmpty() && !rawName.startsWith("Port ", ignoreCase = true)
        }
        val cleanPref = preferredName.trim()
        if (cleanPref.isEmpty()) return outputMixers

        val exact = outputMixers.filter { it.name.equals(cleanPref, ignoreCase = true) }
        val partial = outputMixers.filter {
            !it.name.equals(cleanPref, ignoreCase = true) &&
                (it.name.contains(cleanPref, ignoreCase = true) || cleanPref.contains(it.name, ignoreCase = true))
        }
        val rest = outputMixers.filter { it !in exact && it !in partial }
        return exact + partial + rest
    }

    fun openSourceDataLine(
        preferredFormats: List<AudioFormat>,
        bufferSizeBytes: Int = 8192,
        preferredDeviceName: String = preferredOutputDeviceName
    ): Pair<SourceDataLine, AudioFormat>? {
        val cleanPref = preferredDeviceName.trim()

        // 1. If a specific output device is requested, try matching mixers first
        if (cleanPref.isNotEmpty()) {
            val mixers = resolveCandidateOutputMixers(cleanPref)
            for (info in mixers) {
                val mixer = runCatching { AudioSystem.getMixer(info) }.getOrNull() ?: continue
                if (!info.name.contains(cleanPref, ignoreCase = true) && !cleanPref.contains(info.name, ignoreCase = true)) {
                    continue
                }
                for (fmt in preferredFormats) {
                    val lineInfo = DataLine.Info(SourceDataLine::class.java, fmt)
                    if (!runCatching { mixer.isLineSupported(lineInfo) }.getOrDefault(false)) continue
                    val line = runCatching {
                        val l = mixer.getLine(lineInfo) as SourceDataLine
                        l.open(fmt, bufferSizeBytes)
                        l.start()
                        l
                    }.getOrNull()
                    if (line != null) return line to fmt
                }
            }
        }

        // 2. Try system default output device across preferred formats (stereo first if supplied)
        for (fmt in preferredFormats) {
            val lineInfo = DataLine.Info(SourceDataLine::class.java, fmt)
            val line = runCatching {
                val l = AudioSystem.getLine(lineInfo) as SourceDataLine
                l.open(fmt, bufferSizeBytes)
                l.start()
                l
            }.getOrNull()
            if (line != null) return line to fmt
        }

        // 3. Fallback across all remaining SourceDataLine mixers
        for (info in resolveCandidateOutputMixers(cleanPref)) {
            val mixer = runCatching { AudioSystem.getMixer(info) }.getOrNull() ?: continue
            for (fmt in preferredFormats) {
                val lineInfo = DataLine.Info(SourceDataLine::class.java, fmt)
                if (!runCatching { mixer.isLineSupported(lineInfo) }.getOrDefault(false)) continue
                val line = runCatching {
                    val l = mixer.getLine(lineInfo) as SourceDataLine
                    l.open(fmt, bufferSizeBytes)
                    l.start()
                    l
                }.getOrNull()
                if (line != null) return line to fmt
            }
        }

        return null
    }

    fun openClip(
        format: AudioFormat,
        preferredDeviceName: String = preferredOutputDeviceName
    ): Clip? {
        val cleanPref = preferredDeviceName.trim()
        val lineInfo = DataLine.Info(Clip::class.java, format)

        if (cleanPref.isNotEmpty()) {
            for (info in resolveCandidateOutputMixers(cleanPref)) {
                if (!info.name.contains(cleanPref, ignoreCase = true) && !cleanPref.contains(info.name, ignoreCase = true)) {
                    continue
                }
                val mixer = runCatching { AudioSystem.getMixer(info) }.getOrNull() ?: continue
                val clip = runCatching { mixer.getLine(lineInfo) as Clip }.getOrNull()
                if (clip != null) return clip
            }
        }

        val defaultClip = runCatching { AudioSystem.getClip() }.getOrNull()
        if (defaultClip != null) return defaultClip

        for (info in resolveCandidateOutputMixers(cleanPref)) {
            val mixer = runCatching { AudioSystem.getMixer(info) }.getOrNull() ?: continue
            val clip = runCatching { mixer.getLine(lineInfo) as Clip }.getOrNull()
            if (clip != null) return clip
        }
        return null
    }

    /**
     * Converts 16-bit signed little-endian mono PCM bytes into 2-channel stereo PCM bytes (L = R).
     */
    fun upmixMono16LeToStereo16Le(monoBytes: ByteArray, length: Int = monoBytes.size): ByteArray {
        val evenLen = (length.coerceIn(0, monoBytes.size)) and 0x7FFFFFFE
        val stereo = ByteArray(evenLen * 2)
        var src = 0
        var dst = 0
        while (src + 1 < evenLen) {
            val lo = monoBytes[src]
            val hi = monoBytes[src + 1]
            stereo[dst] = lo
            stereo[dst + 1] = hi
            stereo[dst + 2] = lo
            stereo[dst + 3] = hi
            src += 2
            dst += 4
        }
        return stereo
    }
}
