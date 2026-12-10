package com.mantujewellers.billing.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MantuLightColorScheme = lightColorScheme(
    primary = DarkMaroon,
    onPrimary = LightGold,
    primaryContainer = LightMaroon,
    onPrimaryContainer = IvoryCard,
    secondary = Gold,
    onSecondary = DarkMaroon,
    secondaryContainer = DarkMaroon,
    onSecondaryContainer = LightGold,
    tertiary = SuccessGreen,
    onTertiary = Color.White,
    background = CreamBackground,
    onBackground = BodyText,
    surface = IvoryCard,
    onSurface = BodyText,
    surfaceVariant = CreamBackground,
    onSurfaceVariant = MutedText,
    outline = Gold,
    outlineVariant = LightGold,
    error = ErrorRed,
    onError = Color.White
)

@Composable
fun MantuJewellersTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MantuLightColorScheme,
        typography = MantuTypography,
        content = content
    )
}
