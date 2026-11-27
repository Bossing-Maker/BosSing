package com.example.midikaraokeplayer.model

/**
 * Selectable MIDI Synthesizer Engine Backend.
 *
 * BASSMIDI_HD: High-Definition SoundFont (.sf2/.sf3) software synthesizer by Un4seen Developments (Default).
 *
 * RUSTYSYNTH_BETA: Native Rust SoundFont synthesizer + low-latency Android AudioTrack PCM bridge (Beta).
 *
 * SONIVOX_NATIVE: Built-in Android OS hardware-accelerated synthesizer (<1% CPU) for low-end TV boxes.
 */
enum class SynthesizerEngineType(
    val id: String,
    val displayName: String,
    val description: String
) {
    BASSMIDI_HD(
        id = "bassmidi",
        displayName = "BASSMIDI",
        description = "Default high-definition SoundFont (.sf2) engine for soundbars & stereos."
    ),
    RUSTYSYNTH_BETA(
        id = "rustysynth",
        displayName = "RustySynth (Beta)",
        description = "Rust SoundFont synthesizer with low-latency PCM AudioTrack bridge (A/B test)."
    ),
    SONIVOX_NATIVE(
        id = "sonivox",
        displayName = "Android Native (Sonivox)",
        description = "Built-in hardware synth (<1% CPU). Ultra-lightweight for Android TV & low-power boxes."
    );

    companion object {
        fun fromId(id: String?): SynthesizerEngineType =
            entries.find { it.id.equals(id, ignoreCase = true) } ?: BASSMIDI_HD
    }
}
