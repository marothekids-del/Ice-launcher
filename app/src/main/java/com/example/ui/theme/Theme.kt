package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val IceDarkColorScheme = darkColorScheme(
    primary = IceCyan,
    onPrimary = IceTextPrimary,
    primaryContainer = IceDeepBlue,
    onPrimaryContainer = IceCyanBright,
    secondary = IceMint,
    onSecondary = IceVoid,
    secondaryContainer = IceSurfaceElevated,
    onSecondaryContainer = IceTextPrimary,
    tertiary = IceAmber,
    onTertiary = IceVoid,
    tertiaryContainer = IceAmberContainer,
    onTertiaryContainer = IceAmber,
    error = IceCrimson,
    onError = IceVoid,
    errorContainer = IceCrimsonContainer,
    onErrorContainer = IceCrimson,
    background = IceVoid,
    onBackground = IceTextPrimary,
    surface = IceSurface,
    onSurface = IceTextPrimary,
    surfaceVariant = IceSurfaceElevated,
    onSurfaceVariant = IceTextSecondary,
    surfaceContainerLowest = IceVoid,
    surfaceContainerLow = IceBackground,
    surfaceContainer = IceSurface,
    surfaceContainerHigh = IceSurfaceElevated,
    surfaceContainerHighest = IceSurfaceHighest,
    outline = IceOutline,
    outlineVariant = IceOutlineSubtle
)

val IceShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun IceLauncherTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = IceDarkColorScheme,
        typography = IceTypography,
        shapes = IceShapes,
        content = content
    )
}
