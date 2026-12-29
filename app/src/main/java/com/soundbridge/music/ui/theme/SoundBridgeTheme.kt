package com.soundbridge.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.soundbridge.music.importer.MusicSource

val ObsidianBg = Color(0xFF0B0E14)
val SurfaceDark = Color(0xFF141923)
val SurfaceElevated = Color(0xFF1D2432)
val BrandPrimary = Color(0xFF5EEAD4) // Electric Teal
val BrandSecondary = Color(0xFF818CF8) // Indigo Accent
val TextPrimary = Color(0xFFF3F4F6)
val TextMuted = Color(0xFF9CA3AF)

val SpotifyGreen = Color(0xFF1DB954)
val AmazonCyan = Color(0xFF00A8E1)
val ApplePink = Color(0xFFFA2D48)
val YouTubeRed = Color(0xFFFF0033)
val LocalAmber = Color(0xFFF59E0B)

fun MusicSource.accentColor(): Color = when (this) {
    MusicSource.SPOTIFY -> SpotifyGreen
    MusicSource.AMAZON_MUSIC -> AmazonCyan
    MusicSource.APPLE_MUSIC -> ApplePink
    MusicSource.YOUTUBE_MUSIC -> YouTubeRed
    MusicSource.LOCAL -> LocalAmber
    MusicSource.UNKNOWN -> BrandSecondary
}

private val SoundBridgeDarkColors = darkColorScheme(
    primary = BrandPrimary,
    onPrimary = Color(0xFF042F2E),
    secondary = BrandSecondary,
    onSecondary = Color.White,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextMuted,
    outline = Color(0xFF2E384D)
)

@Composable
fun SoundBridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SoundBridgeDarkColors,
        typography = Typography(),
        content = content
    )
}
