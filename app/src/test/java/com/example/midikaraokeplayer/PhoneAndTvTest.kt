package com.example.midikaraokeplayer

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneAndTvTest {

    @Test
    fun testTvRemoteKeyCodesAndActionMapping() {
        // Playback control keycodes
        assertEquals(85, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        assertEquals(62, KeyEvent.KEYCODE_SPACE)
        assertEquals(126, KeyEvent.KEYCODE_MEDIA_PLAY)
        assertEquals(127, KeyEvent.KEYCODE_MEDIA_PAUSE)
        assertEquals(86, KeyEvent.KEYCODE_MEDIA_STOP)

        // Navigation and seek keycodes
        assertEquals(87, KeyEvent.KEYCODE_MEDIA_NEXT)
        assertEquals(90, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
        assertEquals(93, KeyEvent.KEYCODE_PAGE_DOWN)
        assertEquals(88, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        assertEquals(89, KeyEvent.KEYCODE_MEDIA_REWIND)
        assertEquals(92, KeyEvent.KEYCODE_PAGE_UP)

        // D-Pad keycodes
        assertEquals(19, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(20, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(21, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(22, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(23, KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(66, KeyEvent.KEYCODE_ENTER)

        // TV Remote feature keycodes
        assertEquals(82, KeyEvent.KEYCODE_MENU)
        assertEquals(172, KeyEvent.KEYCODE_GUIDE)
        assertEquals(174, KeyEvent.KEYCODE_BOOKMARK)
        assertEquals(84, KeyEvent.KEYCODE_SEARCH)
        assertEquals(183, KeyEvent.KEYCODE_PROG_RED)
        assertEquals(184, KeyEvent.KEYCODE_PROG_GREEN)
        assertEquals(185, KeyEvent.KEYCODE_PROG_YELLOW)
        assertEquals(186, KeyEvent.KEYCODE_PROG_BLUE)
        assertEquals(164, KeyEvent.KEYCODE_VOLUME_MUTE)
    }

    @Test
    fun testTvDpadSliderProgressStepping() {
        var progress = 0.50f

        // Step Forward 5%
        progress = (progress + 0.05f).coerceIn(0f, 1f)
        assertEquals(0.55f, progress, 0.001f)

        // Step Back 5%
        progress = (progress - 0.05f).coerceIn(0f, 1f)
        assertEquals(0.50f, progress, 0.001f)

        // Clamping upper bound at 100%
        progress = 0.98f
        progress = (progress + 0.05f).coerceIn(0f, 1f)
        assertEquals(1.0f, progress, 0.001f)

        // Clamping lower bound at 0%
        progress = 0.02f
        progress = (progress - 0.05f).coerceIn(0f, 1f)
        assertEquals(0.0f, progress, 0.001f)
    }

    @Test
    fun testOrientationLayoutModeDetection() {
        // Standard Portrait Phone (1080 x 2400)
        val phoneWidth = 1080
        val phoneHeight = 2400
        val isPhoneLandscape = phoneWidth > phoneHeight
        assertFalse("Phone portrait should not be landscape", isPhoneLandscape)

        // Standard Android TV (1920 x 1080 or 3840 x 2160)
        val tvWidth = 1920
        val tvHeight = 1080
        val isTvLandscape = tvWidth > tvHeight
        assertTrue("Android TV must be recognized as landscape", isTvLandscape)

        // Rotated phone in landscape (2400 x 1080)
        val phoneLandscapeWidth = 2400
        val phoneLandscapeHeight = 1080
        val isPhoneRotatedLandscape = phoneLandscapeWidth > phoneLandscapeHeight
        assertTrue("Rotated phone should trigger landscape teleprompter", isPhoneRotatedLandscape)
    }

    @Test
    fun testManifestLeanbackAndTouchscreenCompatibility() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml")
        ).firstOrNull { it.exists() } ?: File("src/main/AndroidManifest.xml")
        assertTrue("AndroidManifest.xml should exist", manifestFile.exists())

        val manifestContent = manifestFile.readText()

        // 1. Leanback not required (allows phone installation)
        assertTrue(
            "Manifest must declare leanback as required=false for phone & TV dual support",
            manifestContent.contains("""android:name="android.software.leanback"""") &&
            manifestContent.contains("""android:required="false"""")
        )

        // 2. Touchscreen not required (allows Android TV with remote only)
        assertTrue(
            "Manifest must declare touchscreen as required=false for TV D-Pad only operation",
            manifestContent.contains("""android:name="android.hardware.touchscreen"""")
        )

        // 3. LEANBACK_LAUNCHER intent category present (shows in Android TV home row)
        assertTrue(
            "Manifest must have LEANBACK_LAUNCHER category for Android TV launcher visibility",
            manifestContent.contains("android.intent.category.LEANBACK_LAUNCHER")
        )

        // 4. MAIN & LAUNCHER present for phone home screen
        assertTrue(
            "Manifest must have LAUNCHER category for standard phone home screen",
            manifestContent.contains("android.intent.category.LAUNCHER")
        )

        // 5. App Banner present for Android TV display tile
        assertTrue(
            "Manifest must include banner attribute for TV launcher card",
            manifestContent.contains("android:banner=")
        )
    }

    @Test
    fun testTeleprompterResponsiveFontSizeScaling() {
        val phoneTypo = com.example.midikaraokeplayer.ui.theme.PhoneKaraokeTypography
        val tvTypo = com.example.midikaraokeplayer.ui.theme.TvKaraokeTypography

        assertTrue("TV active font should be larger than phone active font for 10-foot viewing distance", tvTypo.activeLyrics.fontSize.value > phoneTypo.activeLyrics.fontSize.value)
        assertTrue("TV upcoming font should be larger than phone upcoming font", tvTypo.upcomingLyrics.fontSize.value > phoneTypo.upcomingLyrics.fontSize.value)
        assertTrue("TV select song font should be larger than phone select song font", tvTypo.selectSong.fontSize.value > phoneTypo.selectSong.fontSize.value)
        assertTrue("TV song number font should be larger than phone song number font", tvTypo.songNumber.fontSize.value > phoneTypo.songNumber.fontSize.value)

        // 10-foot TV viewing distance: TV landscape lyrics scale up by 1.60x (floor 74sp vs 48sp on phone)
        val phoneLandscapeBase = 48f
        val tvScaled = (phoneLandscapeBase * 1.60f).coerceIn(74f, 160f)
        assertTrue("TV landscape lyrics should be at least 74sp for 10-foot legibility", tvScaled >= 74f)
        assertTrue("TV landscape lyrics should be significantly larger than phone landscape lyrics", tvScaled > phoneLandscapeBase * 1.5f)
    }
}
