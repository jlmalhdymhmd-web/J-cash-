package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JCashLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = PureWhite,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = NileGold,
    onSecondary = InkBlack,
    secondaryContainer = NileGoldSoft,
    onSecondaryContainer = InkBlack,
    tertiary = EmeraldPrimaryDark,
    onTertiary = PureWhite,
    background = PureWhite,
    onBackground = InkBlack,
    surface = PureWhite,
    onSurface = InkBlack,
    surfaceVariant = SoftMintSurface,
    onSurfaceVariant = SlateSecondary,
    outline = MintBorderLight,
    error = StatusError,
    onError = PureWhite
)

private val JCashDarkColorScheme = darkColorScheme(
    primary = EmeraldBrightDark,
    onPrimary = InkBlack,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = NileGold,
    onSecondary = InkBlack,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = NileGoldSoft,
    tertiary = EmeraldPrimary,
    onTertiary = PureWhite,
    background = DarkBackground,
    onBackground = LightMintText,
    surface = DarkSurface,
    onSurface = LightMintText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = LightMintText.copy(alpha = 0.75f),
    outline = DarkBorder,
    error = StatusError,
    onError = PureWhite
)

val JCashShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JCASHTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) JCashDarkColorScheme else JCashLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = JCashTypography,
        shapes = JCashShapes,
        content = content
    )
}
