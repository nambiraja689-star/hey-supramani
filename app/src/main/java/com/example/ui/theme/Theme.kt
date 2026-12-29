package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorTokenSurfaceHighest = androidx.compose.ui.graphics.Color(0xFF162748)
private val ColorTokenOutlineVariant = androidx.compose.ui.graphics.Color(0xFF14243E)

private val SupramaniDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VoidObsidian,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanGlow,
    secondary = RoyalBlue,
    onSecondary = IceWhite,
    secondaryContainer = BlueContainer,
    onSecondaryContainer = IceWhite,
    tertiary = PulseMint,
    onTertiary = VoidObsidian,
    tertiaryContainer = MintContainer,
    onTertiaryContainer = PulseMint,
    background = VoidObsidian,
    onBackground = IceWhite,
    surface = ConsoleSurface,
    onSurface = IceWhite,
    surfaceVariant = ConsoleSurfaceHigh,
    onSurfaceVariant = MistBlue,
    surfaceContainerLowest = VoidObsidian,
    surfaceContainerLow = DeepNavy,
    surfaceContainer = ConsoleSurface,
    surfaceContainerHigh = ConsoleSurfaceHigh,
    surfaceContainerHighest = ColorTokenSurfaceHighest,
    outline = HairlineBlue,
    outlineVariant = ColorTokenOutlineVariant,
    error = AlertCoral,
    onError = VoidObsidian,
    errorContainer = CoralContainer,
    onErrorContainer = AlertCoral,
)

private val SupramaniShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HeySupramaniTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SupramaniDarkColorScheme,
        typography = SupramaniTypography,
        shapes = SupramaniShapes,
        content = content,
    )
}
