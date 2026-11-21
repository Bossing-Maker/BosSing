package com.example.midikaraokeplayer.model

/**
 * Selectable MIDI Synthesizer Engine Backend.
 *
 * SONIVOX_NATIVE: Built-in Android OS hardware-accelerated synthesizer (<1% CPU).
 *                 Default and ideal for low-end Android TV boxes and budget devices.
 *
 * BASSMIDI_HD: High-Definition SoundFont (.sf2) software synthesizer by Un4seen Developments.
 *              Renders authentic multi-velocity acoustic instrument samples for soundbars & stereos.
 */
enum class SynthesizerEngineType(
    val id: String,
    val displayName: String,
    val description: String
) {
    SONIVOX_NATIVE(
        id = "sonivox",
        displayName = "Android Native (Sonivox)",
        description = "Built-in hardware synth (<1% CPU). Ultra-lightweight for Android TV & low-power boxes."
    ),
    BASSMIDI_HD(
        id = "bassmidi",
        displayName = "BASSMIDI High-Definition",
        description = "High-definition SoundFont (.sf2) engine. Rich acoustic instruments for soundbars & stereos."
    );

    companion object {
        fun fromId(id: String?): SynthesizerEngineType =
            entries.find { it.id.equals(id, ignoreCase = true) } ?: SONIVOX_NATIVE
    }
}
