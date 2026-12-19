package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AuraDarkColorScheme = darkColorScheme(
    primary = AuraChampagne,
    onPrimary = ObsidianBase,
    primaryContainer = Color(0xFF332615),
    onPrimaryContainer = Color(0xFFFFEFC9),
    secondary = AuraGlacier,
    onSecondary = ObsidianBase,
    secondaryContainer = Color(0xFF102E31),
    onSecondaryContainer = Color(0xFFD6FAF7),
    tertiary = AuraCoral,
    onTertiary = Color.White,
    background = ObsidianBase,
    onBackground = InkPrimary,
    surface = ObsidianElevated,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurface,
    onSurfaceVariant = InkSecondary,
    outline = GlassBorderSubtle,
    outlineVariant = Color(0x18F5D08A),
    error = AuraCoral,
    onError = Color.White
)

private val AuraShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun AuraMusicTheme(
    accentColor: Color = AuraChampagne,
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
