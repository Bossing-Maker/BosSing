package com.example.midikaraokeplayer.model

import java.util.UUID

/**
 * Phase 24: Real-time Live Crowd Reaction sent by guests via the Smartphone Web Remote.
 *
 * @param id Unique reaction event identifier
 * @param emoji Visual emoji icon (e.g. 👏, 🔥, ❤️, 🎺, 🌟, 🎉)
 * @param label Descriptive reaction name (e.g. Clap, Hype, Love, AirHorn, Star, Party)
 * @param senderName Optional registered singer or guest name
 * @param timestamp Timestamp in epoch milliseconds
 * @param startXFraction Horizontal placement on the TV screen (0.55f to 0.92f)
 */
data class LiveReaction(
    val id: String = UUID.randomUUID().toString(),
    val emoji: String,
    val label: String,
    val senderName: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val startXFraction: Float = (55 + kotlin.random.Random.nextInt(37)) / 100f
)
