package com.example.midikaraokeplayer.ui.theme

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle

private val KaraokeColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = Color.Black,
    secondary = NeonPink,
    onSecondary = Color.White,
    tertiary = NeonPurple,
    onTertiary = Color.Black,
    background = KaraokeDarkBackground,
    onBackground = TextWhite,
    surface = KaraokeSurfaceDark,
    onSurface = TextWhite,
    surfaceVariant = KaraokeSurfaceVariant,
    onSurfaceVariant = TextMuted
)

@Composable
fun MidiKaraokePlayerTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val deviceType = remember(context, configuration) {
        DeviceClassification.detectDeviceType(context, configuration)
    }
    val karaokeTypography = remember(deviceType) {
        DeviceClassification.getTypographyForDevice(deviceType)
    }

    MaterialTheme(
        colorScheme = KaraokeColorScheme,
        typography = Typography
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontFamily = PoppinsFontFamily),
            LocalDeviceType provides deviceType,
            LocalKaraokeTypography provides karaokeTypography
        ) {
            content()
        }
    }
}
