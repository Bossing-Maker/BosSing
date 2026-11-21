package com.example.midikaraokeplayer.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.R

/**
 * Official Poppins Font Family
 * - Regular: 400
 * - Medium: 500
 * - SemiBold: 600
 * - Bold: 700
 */
val PoppinsFontFamily = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
    Font(R.font.poppins_bold, FontWeight.ExtraBold),
    Font(R.font.poppins_bold, FontWeight.Black)
)

/**
 * Modern Rounded Nunito Font Family for Soft High-Legibility Lyrics
 * - Bold: 700 / ExtraBold: 800
 */
val NunitoFontFamily = FontFamily(
    Font(R.font.nunito_bold, FontWeight.Normal),
    Font(R.font.nunito_bold, FontWeight.Medium),
    Font(R.font.nunito_bold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_bold, FontWeight.ExtraBold),
    Font(R.font.nunito_bold, FontWeight.Black)
)

/**
 * Classic Karaoke Comic Font Family for High-Visibility Lyrics
 * - Regular: 400
 * - Bold: 700
 */
val ComicLyricFontFamily = FontFamily(
    Font(R.font.comic_regular, FontWeight.Normal),
    Font(R.font.comic_bold, FontWeight.Bold),
    Font(R.font.comic_bold, FontWeight.SemiBold),
    Font(R.font.comic_bold, FontWeight.ExtraBold),
    Font(R.font.comic_bold, FontWeight.Black)
)

/**
 * Broadcast-Grade Radio Canada Font Family for High-Legibility Lyrics
 */
val RadioCanadaFontFamily = FontFamily(
    Font(R.font.radiocanada, FontWeight.Normal),
    Font(R.font.radiocanada, FontWeight.Medium),
    Font(R.font.radiocanada, FontWeight.SemiBold),
    Font(R.font.radiocanada, FontWeight.Bold),
    Font(R.font.radiocanada, FontWeight.ExtraBold),
    Font(R.font.radiocanada, FontWeight.Black)
)

/**
 * Device form factor classification for responsive typography
 */
enum class DeviceType {
    PHONE,
    TABLET,
    TV
}

/**
 * Centralized responsive typography configuration for BosSing / MidiKaraokePlayer
 */
data class KaraokeTypography(
    val activeLyrics: TextStyle,
    val upcomingLyrics: TextStyle,
    val selectSong: TextStyle,
    val songNumber: TextStyle,
    val songTitle: TextStyle,
    val artistName: TextStyle,
    val keypadNumber: TextStyle,
    val buttonLabel: TextStyle,
    val scoreDisplay: TextStyle
)

/**
 * Android Phone Typography:
 * - Active lyrics: 30sp Bold (700)
 * - Upcoming lyrics: 26sp SemiBold (600)
 * - Select a Song: 22sp Medium (500)
 * - Song number 000000: 36sp Bold (700)
 * - Song title: 20sp SemiBold (600)
 * - Artist name: 16sp Medium (500)
 * - Keypad numbers: 24sp Medium (500)
 * - Button labels: 13sp Medium (500)
 * - Score display: 32sp Bold (700)
 */
val PhoneKaraokeTypography = KaraokeTypography(
    activeLyrics = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        letterSpacing = 0.sp
    ),
    upcomingLyrics = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        letterSpacing = 0.sp
    ),
    selectSong = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        letterSpacing = 1.sp
    ),
    songNumber = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        letterSpacing = 4.sp
    ),
    songTitle = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 0.sp
    ),
    artistName = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        letterSpacing = 0.sp
    ),
    keypadNumber = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        letterSpacing = 0.sp
    ),
    buttonLabel = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        letterSpacing = 0.sp
    ),
    scoreDisplay = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        letterSpacing = 0.sp
    )
)

/**
 * Android Tablet Intermediate Typography
 */
val TabletKaraokeTypography = KaraokeTypography(
    activeLyrics = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        letterSpacing = 0.sp
    ),
    upcomingLyrics = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        letterSpacing = 0.sp
    ),
    selectSong = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        letterSpacing = 1.5.sp
    ),
    songNumber = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 46.sp,
        letterSpacing = 4.5.sp
    ),
    songTitle = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        letterSpacing = 0.sp
    ),
    artistName = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        letterSpacing = 0.sp
    ),
    keypadNumber = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 30.sp,
        letterSpacing = 0.sp
    ),
    buttonLabel = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        letterSpacing = 0.sp
    ),
    scoreDisplay = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        letterSpacing = 0.sp
    )
)

/**
 * Android TV Typography:
 * - Active lyrics: 48sp Bold (700)
 * - Upcoming lyrics: 40sp SemiBold (600)
 * - Select a Song: 34sp Medium (500)
 * - Song number 000000: 56sp Bold (700)
 * - Song title: 32sp SemiBold (600)
 * - Artist name: 24sp Medium (500)
 * - Keypad numbers: 36sp Medium (500)
 * - Button labels: 20sp Medium (500)
 * - Score display: 48sp Bold (700)
 */
val TvKaraokeTypography = KaraokeTypography(
    activeLyrics = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        letterSpacing = 0.sp
    ),
    upcomingLyrics = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 40.sp,
        letterSpacing = 0.sp
    ),
    selectSong = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 34.sp,
        letterSpacing = 2.sp
    ),
    songNumber = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        letterSpacing = 5.sp
    ),
    songTitle = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        letterSpacing = 0.sp
    ),
    artistName = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        letterSpacing = 0.sp
    ),
    keypadNumber = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 36.sp,
        letterSpacing = 0.sp
    ),
    buttonLabel = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        letterSpacing = 0.sp
    ),
    scoreDisplay = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        letterSpacing = 0.sp
    )
)

/**
 * Device classification helper for Android TV, Tablet, and Phone detection.
 */
object DeviceClassification {
    fun detectDeviceType(context: Context, configuration: Configuration): DeviceType {
        // 1. Android TV detection via UiModeManager and PackageManager features
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isTvMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
        val packageManager = context.packageManager
        val hasLeanback = try { packageManager?.hasSystemFeature(PackageManager.FEATURE_LEANBACK) == true } catch (_: Exception) { false }
        val hasTvHardware = try { packageManager?.hasSystemFeature("android.hardware.type.television") == true } catch (_: Exception) { false }
        val hasTouchscreen = try { packageManager?.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) != false } catch (_: Exception) { true }

        if (isTvMode || hasLeanback || hasTvHardware) {
            return DeviceType.TV
        }

        // TV Box / Stick / Projector without touchscreen in landscape
        if (!hasTouchscreen && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            return DeviceType.TV
        }

        // 2. Tablet detection via smallestScreenWidthDp >= 600
        if (configuration.smallestScreenWidthDp >= 600) {
            return DeviceType.TABLET
        }

        // 3. Default to Phone (both portrait and rotated landscape)
        return DeviceType.PHONE
    }

    fun getTypographyForDevice(deviceType: DeviceType): KaraokeTypography {
        return when (deviceType) {
            DeviceType.TV -> TvKaraokeTypography
            DeviceType.TABLET -> TabletKaraokeTypography
            DeviceType.PHONE -> PhoneKaraokeTypography
        }
    }
}

val LocalKaraokeTypography = staticCompositionLocalOf { PhoneKaraokeTypography }
val LocalDeviceType = staticCompositionLocalOf { DeviceType.PHONE }

object KaraokeTheme {
    val typography: KaraokeTypography
        @Composable
        get() = LocalKaraokeTypography.current

    val deviceType: DeviceType
        @Composable
        get() = LocalDeviceType.current
}

// Complete Material 3 typography initialized with Poppins
val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = PoppinsFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)
