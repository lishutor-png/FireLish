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
    primary = SkyPrimary,
    onPrimary = SurfacePure,
    primaryContainer = SkyContainer,
    onPrimaryContainer = OnSkyContainer,
    secondary = SkyPrimaryLight,
    onSecondary = InkPrimary,
    secondaryContainer = SurfaceVariantLight,
    onSecondaryContainer = InkPrimary,
    background = SurfacePure,
    onBackground = InkPrimary,
    surface = SurfacePure,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceSubtle,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLow = SurfaceSubtle,
    surfaceContainer = SurfaceVariantLight,
    surfaceContainerHighest = SkyContainer,
    outline = OutlineSubtle,
    outlineVariant = OutlineHairline,
    error = BlockedInk,
    onError = SurfacePure,
    errorContainer = BlockedContainer,
    onErrorContainer = BlockedInk,
  )

private val DarkColors =
  darkColorScheme(
    primary = SkyPrimaryLight,
    onPrimary = InkPrimary,
    primaryContainer = DarkSkyContainer,
    onPrimaryContainer = DarkOnSkyContainer,
    secondary = SkyPrimary,
    onSecondary = SurfacePure,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkInkPrimary,
    background = DarkSurface,
    onBackground = DarkInkPrimary,
    surface = DarkSurface,
    onSurface = DarkInkPrimary,
    surfaceVariant = DarkSurfaceSubtle,
    onSurfaceVariant = DarkInkSecondary,
    surfaceContainerLow = DarkSurfaceSubtle,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHighest = DarkSkyContainer,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = DarkBlockedInk,
    onError = InkPrimary,
    errorContainer = DarkBlockedContainer,
    onErrorContainer = DarkBlockedInk,
  )

private val FireLishShapes =
  Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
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
