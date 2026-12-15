package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AuraDarkColorScheme = darkColorScheme(
    primary = AuraViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2D1B4E),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = AuraCyan,
    onSecondary = ObsidianBase,
    secondaryContainer = Color(0xFF103442),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = AuraRose,
    onTertiary = Color.White,
    background = ObsidianBase,
    onBackground = InkPrimary,
    surface = ObsidianElevated,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurface,
    onSurfaceVariant = InkSecondary,
    outline = GlassBorderSubtle,
    outlineVariant = Color(0x14FFFFFF),
    error = AuraRose,
    onError = Color.White
)

private val AuraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun AuraMusicTheme(
    accentColor: Color = AuraViolet,
    content: @Composable () -> Unit
) {
    val scheme = AuraDarkColorScheme.copy(
        primary = accentColor
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = AuraTypography,
        shapes = AuraShapes,
        content = content
    )
}
