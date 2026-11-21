package com.example.midikaraokeplayer.player

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

/**
 * Phase 30: 🎙️ Stage Voice Announcer & Singer Intro Greeting.
 *
 * Automatically announces the upcoming singer and song with commercial videoke stage charisma.
 * Supports Filipino/Tagalog and English locales via Android native TextToSpeech engine.
 */
class StageVoiceAnnouncer(
    private val context: Context,
    private val onPlayCheer: (() -> Unit)? = null
) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "StageVoiceAnnouncer"
        private const val PREFS_NAME = "karaoke_settings"
        private const val KEY_VOICE_ANNOUNCER_ENABLED = "stage_voice_announcer_enabled"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isEnabled: Boolean
        get() = prefs.getBoolean(KEY_VOICE_ANNOUNCER_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_VOICE_ANNOUNCER_ENABLED, value).apply()
        }

    private var tts: TextToSpeech? = null
    private var isTtsReady = false

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initialize TextToSpeech: ${e.message}")
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            // Try Filipino / Tagalog locale first, fallback to English / Default
            val filLocale = Locale("fil", "PH")
            val tlLocale = Locale("tl", "PH")
            val localeResult = engine.setLanguage(filLocale)
            if (localeResult == TextToSpeech.LANG_MISSING_DATA || localeResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                val tlResult = engine.setLanguage(tlLocale)
                if (tlResult == TextToSpeech.LANG_MISSING_DATA || tlResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.language = Locale.US
                }
            }
            engine.setPitch(1.02f)
            engine.setSpeechRate(0.96f)
            isTtsReady = true
            Log.d(TAG, "TextToSpeech initialized successfully with language: ${engine.language}")
        } else {
            Log.w(TAG, "TextToSpeech init failed with status: $status")
            isTtsReady = false
        }
    }

    /**
     * Announces the singer and song on stage with audio applause.
     *
     * @param singerName Optional singer name (e.g. "Maria", "Kuya Mark")
     * @param songTitle Title of the song (e.g. "Pusong Bato")
     * @param artist Optional artist name (e.g. "Aegis")
     * @return The formatted stage intro text announced
     */
    fun announceSinger(singerName: String?, songTitle: String, artist: String? = null): String {
        val cleanSinger = singerName?.trim()
            ?.removePrefix("🎤")?.removePrefix("👑")?.removePrefix("⭐")
            ?.removePrefix("🎸")?.removePrefix("🔥")?.removePrefix("🦁")
            ?.removePrefix("😎")?.removePrefix("💎")?.removePrefix("🦄")?.removePrefix("🚀")?.trim()
        val cleanSong = songTitle.trim()

        val announcementText = if (!cleanSinger.isNullOrBlank()) {
            val phrases = listOf(
                "Bigyan ng mainit na palakpakan! Next on stage: $cleanSinger, singing $cleanSong!",
                "Heto na ang ating susunod na idol! Please welcome $cleanSinger with $cleanSong!",
                "Ready na ba ang lahat? Palakpakan para kay $cleanSinger, kakantahin ang $cleanSong!",
                "Ladies and gentlemen, please welcome on stage: $cleanSinger with $cleanSong!"
            )
            phrases.random()
        } else {
            "Next song: $cleanSong! Kantahan na mga BosSing!"
        }

        if (isEnabled && isTtsReady && tts != null) {
            try {
                // Play crowd applause / cheer under the announcement
                onPlayCheer?.invoke()
                tts?.speak(announcementText, TextToSpeech.QUEUE_FLUSH, null, "STAGE_ANNOUNCE_${System.currentTimeMillis()}")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to speak announcement: ${e.message}")
            }
        }

        return announcementText
    }

    /**
     * Stops any currently playing speech.
     */
    fun stop() {
        try {
            if (isTtsReady) {
                tts?.stop()
            }
        } catch (_: Exception) {}
    }

    /**
     * Releases TextToSpeech resources.
     */
    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
            isTtsReady = false
        } catch (_: Exception) {}
    }
}
