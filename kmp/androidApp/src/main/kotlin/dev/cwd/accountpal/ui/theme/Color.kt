package dev.cwd.accountpal.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val violet = Color(0xFF6345DC)
private val ink = Color(0xFF1D2039)
private val muted = Color(0xFF63697F)
private val nightInk = Color(0xFFF7F8FC)
private val lavender = Color(0xFFC0AFFF)

internal val lightColors = lightColorScheme(
    primary = violet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E4FF),
    onPrimaryContainer = Color(0xFF5031C1),
    secondary = Color(0xFF414760),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1EFFF),
    onSecondaryContainer = Color(0xFF5638CA),
    background = Color(0xFFF7F8FC),
    onBackground = ink,
    surface = Color.White,
    onSurface = ink,
    surfaceVariant = Color(0xFFF4F4FA),
    onSurfaceVariant = muted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9F9FC),
    surfaceContainer = Color(0xFFF4F4FA),
    surfaceContainerHigh = Color(0xFFEDF0F6),
    surfaceContainerHighest = Color(0xFFE7E8F0),
    outline = Color(0xFF85899F),
    outlineVariant = Color(0xFFE7E8F0),
    error = Color(0xFFA23344),
    errorContainer = Color(0xFFFFF0EF),
    onErrorContainer = Color(0xFFA23344),
    inverseSurface = Color(0xFF252541),
    inverseOnSurface = Color.White,
    inversePrimary = lavender,
)

internal val darkColors = darkColorScheme(
    primary = lavender,
    onPrimary = Color(0xFF251555),
    primaryContainer = Color(0xFF39267E),
    onPrimaryContainer = Color(0xFFE9E4FF),
    secondary = Color(0xFFC6CAE3),
    onSecondary = ink,
    secondaryContainer = Color(0xFF322D53),
    onSecondaryContainer = Color(0xFFDFD6FF),
    background = Color(0xFF141526),
    onBackground = nightInk,
    surface = ink,
    onSurface = nightInk,
    surfaceVariant = Color(0xFF292C48),
    onSurfaceVariant = Color(0xFFB5BAD1),
    surfaceContainerLowest = Color(0xFF101120),
    surfaceContainerLow = Color(0xFF191B30),
    surfaceContainer = ink,
    surfaceContainerHigh = Color(0xFF252842),
    surfaceContainerHighest = Color(0xFF30334F),
    outline = Color(0xFF85899F),
    outlineVariant = Color(0xFF383B58),
    error = Color(0xFFFFAEBB),
    errorContainer = Color(0xFF582431),
    onErrorContainer = Color(0xFFFFD9DE),
    inverseSurface = nightInk,
    inverseOnSurface = ink,
    inversePrimary = violet,
)
