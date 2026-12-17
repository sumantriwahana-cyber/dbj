package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = GoldBright,
    onPrimary = MaroonDeep,
    primaryContainer = MaroonPrimary,
    onPrimaryContainer = GoldContainerLight,
    secondary = GoldAccent,
    onSecondary = MaroonDeep,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = GoldBright,
    tertiary = StatusPaidGreen,
    background = DarkBackground,
    onBackground = IvoryTextDark,
    surface = DarkSurface,
    onSurface = IvoryTextDark,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = MutedTextDark,
    outline = OutlineDark,
    error = StatusAlertRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = MaroonPrimary,
    onPrimary = Color.White,
    primaryContainer = MaroonContainerLight,
    onPrimaryContainer = OnMaroonContainerLight,
    secondary = GoldAccent,
    onSecondary = CharcoalText,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = OnGoldContainerLight,
    tertiary = StatusPaidGreen,
    background = IvoryBackground,
    onBackground = CharcoalText,
    surface = CardSurfaceLight,
    onSurface = CharcoalText,
    surfaceVariant = SoftGreySurfaceLight,
    onSurfaceVariant = MutedTextLight,
    outline = OutlineLight,
    error = StatusAlertRed,
    onError = Color.White
)

val QuantumShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun DapurBumbuJawaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = QuantumShapes,
        content = content
    )
}
