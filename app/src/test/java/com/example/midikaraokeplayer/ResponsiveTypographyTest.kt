package com.example.midikaraokeplayer

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.ui.theme.DeviceClassification
import com.example.midikaraokeplayer.ui.theme.DeviceType
import com.example.midikaraokeplayer.ui.theme.PhoneKaraokeTypography
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.TabletKaraokeTypography
import com.example.midikaraokeplayer.ui.theme.TvKaraokeTypography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResponsiveTypographyTest {

    @Test
    fun testPhoneTypographyExactSpecifications() {
        val typo = PhoneKaraokeTypography

        // Font sizes
        assertEquals(30.sp, typo.activeLyrics.fontSize)
        assertEquals(26.sp, typo.upcomingLyrics.fontSize)
        assertEquals(22.sp, typo.selectSong.fontSize)
        assertEquals(36.sp, typo.songNumber.fontSize)
        assertEquals(20.sp, typo.songTitle.fontSize)
        assertEquals(16.sp, typo.artistName.fontSize)
        assertEquals(24.sp, typo.keypadNumber.fontSize)
        assertEquals(13.sp, typo.buttonLabel.fontSize)
        assertEquals(32.sp, typo.scoreDisplay.fontSize)

        // Font weights
        assertEquals(FontWeight.Bold, typo.activeLyrics.fontWeight)
        assertEquals(FontWeight.SemiBold, typo.upcomingLyrics.fontWeight)
        assertEquals(FontWeight.Medium, typo.selectSong.fontWeight)
        assertEquals(FontWeight.Bold, typo.songNumber.fontWeight)
        assertEquals(FontWeight.SemiBold, typo.songTitle.fontWeight)
        assertEquals(FontWeight.Medium, typo.artistName.fontWeight)
        assertEquals(FontWeight.Medium, typo.keypadNumber.fontWeight)
        assertEquals(FontWeight.Medium, typo.buttonLabel.fontWeight)
        assertEquals(FontWeight.Bold, typo.scoreDisplay.fontWeight)

        // Poppins font family
        assertEquals(PoppinsFontFamily, typo.activeLyrics.fontFamily)
        assertEquals(PoppinsFontFamily, typo.upcomingLyrics.fontFamily)
        assertEquals(PoppinsFontFamily, typo.selectSong.fontFamily)
        assertEquals(PoppinsFontFamily, typo.songNumber.fontFamily)
        assertEquals(PoppinsFontFamily, typo.songTitle.fontFamily)
        assertEquals(PoppinsFontFamily, typo.artistName.fontFamily)
        assertEquals(PoppinsFontFamily, typo.keypadNumber.fontFamily)
        assertEquals(PoppinsFontFamily, typo.buttonLabel.fontFamily)
        assertEquals(PoppinsFontFamily, typo.scoreDisplay.fontFamily)
    }

    @Test
    fun testTvTypographyExactSpecifications() {
        val typo = TvKaraokeTypography

        // Font sizes
        assertEquals(48.sp, typo.activeLyrics.fontSize)
        assertEquals(40.sp, typo.upcomingLyrics.fontSize)
        assertEquals(34.sp, typo.selectSong.fontSize)
        assertEquals(56.sp, typo.songNumber.fontSize)
        assertEquals(32.sp, typo.songTitle.fontSize)
        assertEquals(24.sp, typo.artistName.fontSize)
        assertEquals(36.sp, typo.keypadNumber.fontSize)
        assertEquals(20.sp, typo.buttonLabel.fontSize)
        assertEquals(48.sp, typo.scoreDisplay.fontSize)

        // Font weights
        assertEquals(FontWeight.Bold, typo.activeLyrics.fontWeight)
        assertEquals(FontWeight.SemiBold, typo.upcomingLyrics.fontWeight)
        assertEquals(FontWeight.Medium, typo.selectSong.fontWeight)
        assertEquals(FontWeight.Bold, typo.songNumber.fontWeight)
        assertEquals(FontWeight.SemiBold, typo.songTitle.fontWeight)
        assertEquals(FontWeight.Medium, typo.artistName.fontWeight)
        assertEquals(FontWeight.Medium, typo.keypadNumber.fontWeight)
        assertEquals(FontWeight.Medium, typo.buttonLabel.fontWeight)
        assertEquals(FontWeight.Bold, typo.scoreDisplay.fontWeight)

        // Poppins font family
        assertEquals(PoppinsFontFamily, typo.activeLyrics.fontFamily)
        assertEquals(PoppinsFontFamily, typo.upcomingLyrics.fontFamily)
        assertEquals(PoppinsFontFamily, typo.selectSong.fontFamily)
        assertEquals(PoppinsFontFamily, typo.songNumber.fontFamily)
        assertEquals(PoppinsFontFamily, typo.songTitle.fontFamily)
        assertEquals(PoppinsFontFamily, typo.artistName.fontFamily)
        assertEquals(PoppinsFontFamily, typo.keypadNumber.fontFamily)
        assertEquals(PoppinsFontFamily, typo.buttonLabel.fontFamily)
        assertEquals(PoppinsFontFamily, typo.scoreDisplay.fontFamily)
    }

    @Test
    fun testTabletIntermediateTypography() {
        val typo = TabletKaraokeTypography

        // Tablet values must sit intermediate between Phone and TV
        assertTrue(typo.activeLyrics.fontSize.value > PhoneKaraokeTypography.activeLyrics.fontSize.value)
        assertTrue(typo.activeLyrics.fontSize.value < TvKaraokeTypography.activeLyrics.fontSize.value)

        assertTrue(typo.upcomingLyrics.fontSize.value > PhoneKaraokeTypography.upcomingLyrics.fontSize.value)
        assertTrue(typo.upcomingLyrics.fontSize.value < TvKaraokeTypography.upcomingLyrics.fontSize.value)

        assertTrue(typo.selectSong.fontSize.value > PhoneKaraokeTypography.selectSong.fontSize.value)
        assertTrue(typo.selectSong.fontSize.value < TvKaraokeTypography.selectSong.fontSize.value)

        assertTrue(typo.songNumber.fontSize.value > PhoneKaraokeTypography.songNumber.fontSize.value)
        assertTrue(typo.songNumber.fontSize.value < TvKaraokeTypography.songNumber.fontSize.value)

        assertTrue(typo.songTitle.fontSize.value > PhoneKaraokeTypography.songTitle.fontSize.value)
        assertTrue(typo.songTitle.fontSize.value < TvKaraokeTypography.songTitle.fontSize.value)

        assertTrue(typo.artistName.fontSize.value > PhoneKaraokeTypography.artistName.fontSize.value)
        assertTrue(typo.artistName.fontSize.value < TvKaraokeTypography.artistName.fontSize.value)

        assertTrue(typo.keypadNumber.fontSize.value > PhoneKaraokeTypography.keypadNumber.fontSize.value)
        assertTrue(typo.keypadNumber.fontSize.value < TvKaraokeTypography.keypadNumber.fontSize.value)

        assertTrue(typo.buttonLabel.fontSize.value > PhoneKaraokeTypography.buttonLabel.fontSize.value)
        assertTrue(typo.buttonLabel.fontSize.value < TvKaraokeTypography.buttonLabel.fontSize.value)

        assertTrue(typo.scoreDisplay.fontSize.value > PhoneKaraokeTypography.scoreDisplay.fontSize.value)
        assertTrue(typo.scoreDisplay.fontSize.value < TvKaraokeTypography.scoreDisplay.fontSize.value)

        // Exact intermediate values
        assertEquals(38.sp, typo.activeLyrics.fontSize)
        assertEquals(32.sp, typo.upcomingLyrics.fontSize)
        assertEquals(28.sp, typo.selectSong.fontSize)
        assertEquals(46.sp, typo.songNumber.fontSize)
        assertEquals(26.sp, typo.songTitle.fontSize)
        assertEquals(20.sp, typo.artistName.fontSize)
        assertEquals(30.sp, typo.keypadNumber.fontSize)
        assertEquals(16.sp, typo.buttonLabel.fontSize)
        assertEquals(40.sp, typo.scoreDisplay.fontSize)
    }

    @Test
    fun testDeviceClassificationMapping() {
        assertEquals(PhoneKaraokeTypography, DeviceClassification.getTypographyForDevice(DeviceType.PHONE))
        assertEquals(TvKaraokeTypography, DeviceClassification.getTypographyForDevice(DeviceType.TV))
        assertEquals(TabletKaraokeTypography, DeviceClassification.getTypographyForDevice(DeviceType.TABLET))
    }

    @Test
    fun testPoppinsFontFamilyWeightsIntegrity() {
        assertNotNull(PoppinsFontFamily)
    }
}
