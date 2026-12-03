package com.grabox.downloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class GrabOxColors(
    val background: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentPrimary: Color,
    val onAccent: Color,
    val accentTint: Color,
    val onAccentTint: Color,
    val divider: Color,
    val errorContainer: Color,
    val onError: Color,
    val successContainer: Color,
    val onSuccess: Color
)

val LightGrabOxColors = GrabOxColors(
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFE5E5EA),
    textPrimary = Color(0xFF1C1C1E),
    textSecondary = Color(0xFF55555C),
    accentPrimary = Color(0xFF005BD3),
    onAccent = Color(0xFFFFFFFF),
    accentTint = Color(0xFFE8F1FF),
    onAccentTint = Color(0xFF0052BF),
    divider = Color(0xFFD1D1D6),
    errorContainer = Color(0xFFFEECEE),
    onError = Color(0xFFB42318),
    successContainer = Color(0xFFE9FBF0),
    onSuccess = Color(0xFF136532)
)

val DarkGrabOxColors = GrabOxColors(
    background = Color(0xFF0B0B0F),
    surface = Color(0xFF1C1C1E),
    surfaceMuted = Color(0xFF2C2C2E),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFFA1A1A8),
    accentPrimary = Color(0xFF4DA3FF),
    onAccent = Color(0xFF081221),
    accentTint = Color(0xFF152842),
    onAccentTint = Color(0xFF7AB8FF),
    divider = Color(0xFF38383A),
    errorContainer = Color(0xFF2C1518),
    onError = Color(0xFFFCA5A5),
    successContainer = Color(0xFF11291D),
    onSuccess = Color(0xFF86EFAC)
)

val LocalGrabOxColors = staticCompositionLocalOf { LightGrabOxColors }

private val GrabOxTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
)

@Composable
fun GrabOxTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkGrabOxColors else LightGrabOxColors
    val m3Scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accentPrimary,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
            error = palette.onError,
            errorContainer = palette.errorContainer,
            onErrorContainer = palette.onError
        )
    } else {
        lightColorScheme(
            primary = palette.accentPrimary,
            onPrimary = palette.onAccent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceMuted,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
            error = palette.onError,
            errorContainer = palette.errorContainer,
            onErrorContainer = palette.onError
        )
    }

    CompositionLocalProvider(LocalGrabOxColors provides palette) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = GrabOxTypography,
            content = content
        )
    }
}
