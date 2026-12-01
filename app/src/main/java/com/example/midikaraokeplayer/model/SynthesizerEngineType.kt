package com.example.midikaraokeplayer.model

/**
 * Consolidated single audio engine backend powering General MIDI SoundFont (.sf2) software synthesis.
 */
enum class SynthesizerEngineType(
    val id: String,
    val displayName: String,
    val description: String
) {
    BASSMIDI_HD(
        id = "bassmidi",
        displayName = "BASSMIDI HD Engine",
        description = "High-definition SoundFont (.sf2) software synthesis powered by BASSMIDI."
    ),
    @Deprecated("Consolidated onto BASSMIDI_HD", ReplaceWith("BASSMIDI_HD"))
    RUSTYSYNTH_BETA(
        id = "rustysynth",
        displayName = "BASSMIDI HD Engine",
        description = "High-definition SoundFont (.sf2) software synthesis powered by BASSMIDI."
    ),
    @Deprecated("Consolidated onto BASSMIDI_HD", ReplaceWith("BASSMIDI_HD"))
    SONIVOX_NATIVE(
        id = "sonivox",
        displayName = "BASSMIDI HD Engine",
        description = "High-definition SoundFont (.sf2) software synthesis powered by BASSMIDI."
    );

    companion object {
        fun fromId(id: String?): SynthesizerEngineType = BASSMIDI_HD
    }
}
