package com.example.midikaraokeplayer.model

import android.net.Uri

/**
 * Type and source of the sound bank used by the synthesizer.
 */
enum class SoundFontSource {
    SYSTEM_DEFAULT,    // Built-in Android Sonivox / EAS General MIDI synth
    BUNDLED_ASSET,     // App-bundled compact General MIDI SoundFont (.sf2)
    CUSTOM_EXTERNAL    // User-selected external SoundFont (.sf2 / .sf3)
}

/**
 * Metadata descriptor for an active or selectable SoundFont bank.
 */
data class SoundFontInfo(
    val id: String,
    val name: String,
    val source: SoundFontSource,
    val description: String,
    val uri: Uri? = null,
    val sizeFormatted: String = "Built-in",
    val isAvailable: Boolean = true,
    val isGmCompliant: Boolean = true,
    val isHdOverlay: Boolean = false
)
