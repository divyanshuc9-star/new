package com.soundbridge.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.soundbridge.music.importer.MusicSource

// Nothing OS OLED Monochrome Palette
val NothingBlack = Color(0xFF000000)
val NothingSurface = Color(0xFF0E0E0E)
val NothingElevated = Color(0xFF161616)
val NothingBorder = Color(0xFF262626)
val NothingWhite = Color(0xFFF4F4F2)
val NothingMuted = Color(0xFF848484)
val NothingRed = Color(0xFFD71921)

fun MusicSource.accentColor(): Color = when (this) {
    MusicSource.LOCAL -> NothingWhite
    MusicSource.AMAZON_MUSIC -> NothingRed
    MusicSource.SPOTIFY -> NothingWhite
    MusicSource.APPLE_MUSIC -> NothingRed
    MusicSource.YOUTUBE_MUSIC -> NothingRed
    MusicSource.STREAM -> NothingRed
    MusicSource.UNKNOWN -> NothingMuted
}

/**
 * Draws the subtle Nothing OS dot-matrix grid pattern across OLED black backgrounds.
 */
fun Modifier.dotGridBackground(
    dotColor: Color = Color(0x16FFFFFF),
    spacing: Dp = 14.dp,
    radius: Dp = 1.dp
): Modifier = drawBehind {
    val stepPx = spacing.toPx()
    val radiusPx = radius.toPx()
    if (stepPx <= 0f) return@drawBehind
    var y = stepPx / 2f
    while (y < size.height) {
        var x = stepPx / 2f
        while (x < size.width) {
            drawCircle(color = dotColor, radius = radiusPx, center = Offset(x, y))
            x += stepPx
        }
        y += stepPx
    }
}

private val NothingTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 1.8.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 1.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.6.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.5.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.0.sp
    )
)

private val NothingDarkColors = darkColorScheme(
    primary = NothingWhite,
    onPrimary = NothingBlack,
    primaryContainer = NothingElevated,
    onPrimaryContainer = NothingWhite,
    secondary = NothingRed,
    onSecondary = NothingWhite,
    secondaryContainer = Color(0xFF221112),
    onSecondaryContainer = NothingWhite,
    background = NothingBlack,
    onBackground = NothingWhite,
    surface = NothingSurface,
    onSurface = NothingWhite,
    surfaceVariant = NothingElevated,
    onSurfaceVariant = NothingMuted,
    outline = NothingBorder,
    error = NothingRed,
    onError = NothingWhite,
    errorContainer = Color(0xFF2A0C0E),
    onErrorContainer = Color(0xFFFFB4AB)
)

@Composable
fun SoundBridgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NothingDarkColors,
        typography = NothingTypography,
        content = content
    )
}
