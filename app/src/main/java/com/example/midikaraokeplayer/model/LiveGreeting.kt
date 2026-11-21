package com.example.midikaraokeplayer.model

import java.util.UUID

/**
 * Phase 29: Type of Live Greeting on TV screen.
 */
enum class LiveGreetingType {
    GREETING, // Standard dedication / marquee greeting ("💌 GREETING")
    CHECK_IN  // Smartphone QR check-in arrival announcement ("👋 WELCOME")
}

/**
 * Phase 29: Live On-Screen TV Greeting / Marquee Banner sent by guests via the Smartphone Web Remote.
 *
 * @param id Unique greeting identifier
 * @param message The greeting or dedication text (e.g. "Happy Birthday Mommy! 🎉", "Shot Puno Barkada! 🍺")
 * @param senderName Optional guest name or alias (e.g. "Kuya Mark")
 * @param type Greeting category (GREETING or CHECK_IN)
 * @param timestamp Timestamp in epoch milliseconds
 */
data class LiveGreeting(
    val id: String = UUID.randomUUID().toString(),
    val message: String,
    val senderName: String? = null,
    val type: LiveGreetingType = LiveGreetingType.GREETING,
    val timestamp: Long = System.currentTimeMillis()
)
