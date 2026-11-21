package com.example.midikaraokeplayer.util

import android.content.Context
import android.os.Environment
import android.util.Log
import java.io.File

/**
 * Master directory manager for BosSing Karaoke.
 * Ensures external storage folders under /sdcard/BosSing/ exist and contain a readme.txt
 * explaining their exact purpose and supported file types to users.
 */
object BosSingDirectoryManager {

    private const val TAG = "BosSingDirManager"

    fun ensureAllDirectoriesAndReadmesExist(context: Context) {
        val rootDirs = listOf(
            File("/storage/emulated/0/BosSing"),
            File("/sdcard/BosSing"),
            File(Environment.getExternalStorageDirectory(), "BosSing")
        )

        for (root in rootDirs) {
            try {
                if (!root.exists()) root.mkdirs()

                // 1. Root Directory Readme
                writeReadme(
                    File(root, "readme.txt"),
                    """
                    ===================================================================
                                      BOSSING KARAOKE STORAGE ROOT
                    ===================================================================

                    Welcome to BosSing Karaoke!

                    This directory stores your BosSing Karaoke system files:

                    • songs.idx & songs.blob : The thousands of Master Songbook Songs Data Pack.
                    • Songs/ / UserSongs/    : Place your custom standalone .mid / .lrc songs here.
                    • SoundFonts/            : Place custom General MIDI .sf2 / .sf3 soundbanks here.
                    • LyricFont/             : Place custom .ttf / .otf lyric fonts here.
                    • CountDown/             : Place custom 0.png to 4.png countdown graphics here.
                    • SelectASong/           : Place a custom Select A Song banner image (.png/.webp/.jpg) here.
                    • BGV/                   : Place custom MP4 background videos here.
                    • Recordings/            : Live singer performance MP3 recordings saved here.

                    Enjoy singing with BosSing Karaoke!
                    """.trimIndent()
                )

                // 2. Songs/ Directory Readme
                val songsDir = File(root, "Songs")
                writeReadme(
                    File(songsDir, "readme.txt"),
                    """
                    ===================================================================
                                 BOSSING CUSTOM USER SONG IMPORT DIRECTORY
                    ===================================================================

                    Place your custom standalone MIDI karaoke files (.mid, .midi, .kar)
                    or MP4 video karaoke files (.mp4) in this folder.

                    • Companion Lyrics: Place matching .lrc lyric files next to .mid files
                      (e.g., MySong.mid and MySong.lrc).
                    • Songbook Numbers: Imported songs are automatically assigned 6-digit
                      song numbers starting at 800001 (800001, 800002, 800003...) for 1-tap
                      dialing on TV remotes or QR phone remotes.
                    """.trimIndent()
                )

                // 3. UserSongs/ Directory Readme
                val userSongsDir = File(root, "UserSongs")
                writeReadme(
                    File(userSongsDir, "readme.txt"),
                    """
                    ===================================================================
                                 BOSSING CUSTOM USER SONG IMPORT DIRECTORY
                    ===================================================================

                    Place your custom standalone MIDI karaoke files (.mid, .midi, .kar)
                    or MP4 video karaoke files (.mp4) in this folder.

                    • Companion Lyrics: Place matching .lrc lyric files next to .mid files
                      (e.g., MySong.mid and MySong.lrc).
                    • Songbook Numbers: Imported songs are automatically assigned 6-digit
                      song numbers starting at 800001 (800001, 800002, 800003...) for 1-tap
                      dialing on TV remotes or QR phone remotes.
                    """.trimIndent()
                )

                // 4. SoundFonts/ Directory Readme
                val sfDir = File(root, "SoundFonts")
                writeReadme(
                    File(sfDir, "readme.txt"),
                    """
                    ===================================================================
                                   BOSSING CUSTOM SOUNDFONT BANK DIRECTORY
                    ===================================================================

                    Place your custom General MIDI SoundFont files (.sf2 or .sf3) here.

                    • They will appear automatically in BosSing Settings -> SoundFont Banks Manager.
                    • Select any bank as Primary GM or Secondary HD Sound Layer!
                    """.trimIndent()
                )

                // 5. LyricFont/ Directory Readme
                val fontDir = File(root, "LyricFont")
                writeReadme(
                    File(fontDir, "readme.txt"),
                    """
                    ===================================================================
                                    BOSSING CUSTOM LYRIC FONT DIRECTORY
                    ===================================================================

                    Place your custom .ttf or .otf font files here.

                    • They will appear automatically in BosSing Settings -> Customize Teleprompter Lyrics -> Choose Lyric Font.
                    """.trimIndent()
                )

                // 6. CountDown/ Directory Readme
                val countDir = File(root, "CountDown")
                writeReadme(
                    File(countDir, "readme.txt"),
                    """
                    ===================================================================
                                  BOSSING CUSTOM COUNTDOWN GRAPHICS DIRECTORY
                    ===================================================================

                    Place your custom countdown images here (4.png, 3.png, 2.png, 1.png, 0.png).

                    • They will override default countdown graphics during lead-in on stage!
                    """.trimIndent()
                )

                // 7. BGV/ Directory Readme
                val bgvDir = File(root, "BGV")
                writeReadme(
                    File(bgvDir, "readme.txt"),
                    """
                    ===================================================================
                                  BOSSING BACKGROUND VIDEO LOOP DIRECTORY
                    ===================================================================

                    Place your custom MP4 background video loops in this folder.

                    • They will appear automatically in BosSing Settings -> BGV Selection.
                    """.trimIndent()
                )

                // 8. Recordings/ Directory Readme
                val recDir = File(root, "Recordings")
                writeReadme(
                    File(recDir, "readme.txt"),
                    """
                    ===================================================================
                               BOSSING SINGER PERFORMANCE RECORDINGS DIRECTORY
                    ===================================================================

                    Live singer performances recorded during karaoke sessions are saved here as .mp3 files.
                    """.trimIndent()
                )

                // 9. ScoreSound/ Directory Readme
                val scoreSoundDir = File(root, "ScoreSound")
                writeReadme(
                    File(scoreSoundDir, "readme.txt"),
                    """
                    ===================================================================
                                 BOSSING POST-SONG SCORING AUDIO DIRECTORY
                    ===================================================================

                    This directory is 100% focused on Post-Song Scoring Announcement Audio.

                    • score_100.mp3   : Played when a singer scores 100 (Perfect Score).
                    • score_91_99.mp3 : Played when a singer scores 91 to 99 (Super Singer).
                    • score_81_90.mp3 : Played when a singer scores 81 to 90 (Good Singer).
                    • score_75_80.mp3 : Played when a singer scores 75 to 80 (Nice Try).
                    • score_00_74.mp3 : Played when a singer scores 0 to 74 (Practice Pa More).

                    If this folder is empty, BosSing plays built-in scoring sounds from APK assets.
                    """.trimIndent()
                )

                // 10. SoundFX/ Directory Readme (DJ Soundboard Deck)
                val soundFxDir = File(root, "SoundFX")
                writeReadme(
                    File(soundFxDir, "readme.txt"),
                    """
                    ===================================================================
                                   BOSSING DJ SOUNDBOARD DECK DIRECTORY
                    ===================================================================

                    This directory is 100% dedicated to the DJ Soundboard Deck on the
                    Wireless Smartphone Web Remote.

                    Place your custom sound effect audio files (.mp3) directly in this folder.
                    Each .mp3 file will automatically appear as an interactive button on the
                    smartphone DJ Soundboard deck, with the button title matching the file name!

                    • Supported Format: .mp3 files (e.g. horn.mp3, buzzer.mp3, laugh.mp3)
                    • Playback: Tapping a sound button triggers sub-20ms instant audio
                      through the TV speakers via Android SoundPool and displays a floating
                      on-screen DJ reaction badge on the TV.
                    • Subfolders: Any subfolders/directories inside SoundFX are automatically ignored.

                    Note: Live crowd reactions (Clap, Boo, Hype, Love, Star, Party, Boss) on the
                    remote are visual-only on-screen animations and do not use this folder.
                    """.trimIndent()
                )

                // 11. ButtonVoiceSound/ Directory Readme
                val voiceSoundDir = File(root, "ButtonVoiceSound")
                writeReadme(
                    File(voiceSoundDir, "readme.txt"),
                    """
                    ===================================================================
                                 BOSSING CUSTOM KEYPAD VOICE SOUNDS DIRECTORY
                    ===================================================================

                    Place your custom 0-9 keypad voice button audio files (.mp3 or .wav) here.

                    • Supported Files: n0.mp3, n1.mp3, n2.mp3, n3.mp3, n4.mp3, n5.mp3, n6.mp3, n7.mp3, n8.mp3, n9.mp3 (or 0.mp3 to 9.mp3).
                    • If this folder is empty, BosSing automatically plays built-in APK voice sounds.
                    """.trimIndent()
                )

                // 12. SelectASong/ Directory Readme
                val selectASongDir = File(root, "SelectASong")
                writeReadme(
                    File(selectASongDir, "readme.txt"),
                    """
                    ===================================================================
                                  BOSSING CUSTOM "SELECT A SONG" BANNER DIRECTORY
                    ===================================================================

                    Place your custom "Select A Song" stage banner graphic here (.gif, .png, .webp, or .jpg).

                    • Supported File Names: SelectASong.gif, SelectASong.png, select_a_song.png, or any .gif / .png / .webp / .jpg file in this folder.
                    • If this folder is empty, BosSing automatically displays the built-in bundled "Select A Song" 3D banner with live 60fps GIF-style stage animations.
                    """.trimIndent()
                )
            } catch (e: Exception) {
                Log.w(TAG, "Error generating readmes for root ${root.path}: ${e.message}")
            }
        }
    }

    private fun writeReadme(file: File, content: String) {
        try {
            val dir = file.parentFile
            if (dir != null && !dir.exists()) {
                dir.mkdirs()
            }
            if (!file.exists()) {
                file.writeText(content)
            } else {
                val existing = file.readText()
                if (existing.contains("48,000")) {
                    file.writeText(existing.replace("48,000", "thousands of"))
                } else if (existing.contains("LIVE REACTION CROWD AUDIO DIRECTORY") || existing.contains("Applause.mp3")) {
                    file.writeText(content)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing readme to ${file.path}: ${e.message}")
        }
    }
}
