package com.example.midikaraokeplayer.model

/**
 * AudioTrack buffer profile for the Android Rust (`rustysynth`) MIDI synthesizer engine.
 * Controls AudioTrack buffer size multiplier relative to `AudioTrack.getMinBufferSize(...)`
 * and render chunk sizing for low-end TV boxes vs modern phones.
 */
enum class RustAudioBufferProfile(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val multiplier: Float,
    val chunkFrames: Int
) {
    LOW_LATENCY(
        id = "low_latency",
        displayName = "Low Latency (1.5x)",
        shortLabel = "LOW 1.5x",
        multiplier = 1.5f,
        chunkFrames = 512
    ),
    BALANCED(
        id = "balanced",
        displayName = "Balanced (2.5x)",
        shortLabel = "BALANCED 2.5x",
        multiplier = 2.5f,
        chunkFrames = 512
    ),
    TV_BOX_SAFE(
        id = "tv_box_safe",
        displayName = "TV Box Safe (4.0x)",
        shortLabel = "TV SAFE 4.0x",
        multiplier = 4.0f,
        chunkFrames = 1024
    );

    fun next(): RustAudioBufferProfile {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    fun previous(): RustAudioBufferProfile {
        val all = entries
        return all[(ordinal - 1 + all.size) % all.size]
    }

    companion object {
        val SUPPORTED_POLYPHONY_OPTIONS = listOf(32, 64, 128, 256)
        val SUPPORTED_SAMPLE_RATES = listOf(44100, 48000)

        fun fromId(id: String?): RustAudioBufferProfile =
            entries.find { it.id.equals(id, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * Live telemetry snapshot for the Android Rust (`rustysynth`) audio engine.
 */
data class RustAudioTelemetry(
    val activeSoundFontName: String = "Default",
    val activeSoundFontPath: String = "",
    val sampleRateHz: Int = 44100,
    val maxPolyphony: Int = 64,
    val bufferProfile: RustAudioBufferProfile = RustAudioBufferProfile.BALANCED,
    val isSoundFontLoading: Boolean = false,
    val loadingSoundFontName: String? = null
)
