package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColors =
  lightColorScheme(
    primary = BrandPrimary,
    onPrimary = BgPrimary,
    primaryContainer = BrandSoftBlue,
    onPrimaryContainer = BrandPrimaryDark,
    secondary = BrandPrimaryDark,
    onSecondary = BgPrimary,
    secondaryContainer = BgSecondary,
    onSecondaryContainer = TextPrimary,
    background = BgSecondary,
    onBackground = TextPrimary,
    surface = BgPrimary,
    onSurface = TextPrimary,
    surfaceVariant = BgSecondary,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = BgSecondary,
    surfaceContainer = BrandSoftBlue,
    surfaceContainerHighest = BrandSoftBlueStrong,
    outline = BorderSubtle,
    outlineVariant = BorderHairline,
    error = StatusDanger,
    onError = BgPrimary,
    errorContainer = StatusDangerContainer,
    onErrorContainer = StatusDanger,
  )

private val DarkColors =
  darkColorScheme(
    primary = BrandPrimary,
    onPrimary = BgPrimary,
    primaryContainer = DarkBrandContainer,
    onPrimaryContainer = DarkBrandOnContainer,
    secondary = DarkBrandOnContainer,
    onSecondary = DarkBgPrimary,
    secondaryContainer = DarkCardElevated,
    onSecondaryContainer = DarkTextPrimary,
    background = DarkBgPrimary,
    onBackground = DarkTextPrimary,
    surface = DarkBgSecondary,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkCardElevated,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLow = DarkBgSecondary,
    surfaceContainer = DarkCardElevated,
    surfaceContainerHighest = DarkBrandContainer,
    outline = DarkBorder,
    outlineVariant = DarkBorder,
    error = DarkDangerInk,
    onError = DarkBgPrimary,
    errorContainer = DarkDangerContainer,
    onErrorContainer = DarkDangerInk,
  )

private val FireLishShapes =
  Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun FireLishTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = if (darkTheme) DarkColors else LightColors,
    typography = FireLishTypography,
    shapes = FireLishShapes,
    content = content,
  )
}
