package com.example.midikaraokeplayer.model

/**
 * Multi-Level Vocal Melody Guide Modes (Phase 21 - Option A).
 *
 * Upgrades the traditional binary ON/OFF switch into a multi-level studio guide:
 * - OFF: Guide melody track silenced (0% volume). Pure solo singing with instrumental backing.
 * - SOFT: Subtle pitch guide (~35% velocity). Singer hears the pitch cue clearly without overpowering their voice.
 * - FULL: 100% velocity. Original full-volume lead guide track.
 * - AUTO: Smart Mic Sense. Guide melody is muted while active singing is detected in the mic.
 *         When the singer pauses or hesitates, the guide softly fades back in (~35%)
 *         to cue the next notes and lyrics.
 */
enum class MelodyGuideMode(
    val shortLabel: String,
    val displayTitle: String,
    val defaultVolumeMultiplier: Float,
    val description: String
) {
    OFF(
        shortLabel = "MEL: OFF",
        displayTitle = "Off (Muted)",
        defaultVolumeMultiplier = 0.0f,
        description = "Melody track muted. Pure solo performance."
    ),
    SOFT(
        shortLabel = "MEL: SOFT",
        displayTitle = "Soft Guide (~35%)",
        defaultVolumeMultiplier = 0.35f,
        description = "Subtle background pitch cue that won't drown out your voice."
    ),
    FULL(
        shortLabel = "MEL: FULL",
        displayTitle = "Full Guide (100%)",
        defaultVolumeMultiplier = 1.0f,
        description = "Original lead instrument volume for learning new songs."
    ),
    AUTO(
        shortLabel = "MEL: AUTO",
        displayTitle = "Smart Mic Sense (Auto)",
        defaultVolumeMultiplier = 0.35f,
        description = "Auto-mutes when you sing into the mic; softly guides you when you pause."
    );

    fun next(): MelodyGuideMode = when (this) {
        OFF -> SOFT
        SOFT -> FULL
        FULL -> AUTO
        AUTO -> OFF
    }
}
