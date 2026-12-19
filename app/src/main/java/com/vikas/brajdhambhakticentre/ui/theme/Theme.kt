package com.vikas.brajdhambhakticentre.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = SaffronLight,
    onPrimary = Color(0xFF4B1F00),
    primaryContainer = Color(0xFF6B2F00),
    onPrimaryContainer = SaffronContainer,
    secondary = PeacockLight,
    onSecondary = Color(0xFF00334E),
    secondaryContainer = Color(0xFF0D3B56),
    onSecondaryContainer = PeacockContainer,
    tertiary = TempleGold,
    onTertiary = Color(0xFF3A2800),
    tertiaryContainer = Color(0xFF533B00),
    onTertiaryContainer = TempleGoldContainer,
    background = DarkBg,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkMuted,
    outline = DarkOutline
)

private val LightColorScheme = lightColorScheme(
    primary = SaffronPrimary,
    onPrimary = Color.White,
    primaryContainer = SaffronContainer,
    onPrimaryContainer = OnSaffronContainer,
    secondary = PeacockBlue,
    onSecondary = Color.White,
    secondaryContainer = PeacockContainer,
    onSecondaryContainer = OnPeacockContainer,
    tertiary = TempleGold,
    onTertiary = Color.White,
    tertiaryContainer = TempleGoldContainer,
    onTertiaryContainer = OnTempleGoldContainer,
    background = SandalwoodBg,
    onBackground = WarmInk,
    surface = SandalwoodSurface,
    onSurface = WarmInk,
    surfaceVariant = SandalwoodSurfaceVariant,
    onSurfaceVariant = WarmInkMuted,
    outline = WarmOutline
)

@Composable
fun BrajdhamBhaktiCentreTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
