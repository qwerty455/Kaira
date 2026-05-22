package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = CosmicTeal,
    secondary = DeepOcean,
    tertiary = RadiantMint,
    background = StarryDark,
    surface = NebulaSlate,
    onPrimary = StarryDark,
    onSecondary = NebulaLight,
    onTertiary = StarryDark,
    onBackground = StarryLight,
    onSurface = StarryLight,
    error = ErrorCrimson
)

private val LightColorScheme = lightColorScheme(
    primary = CosmicTealLight,
    secondary = DeepOceanLight,
    tertiary = RadiantMint,
    background = StarryLight,
    surface = NebulaLight,
    onPrimary = NebulaLight,
    onSecondary = NebulaLight,
    onTertiary = StarryDark,
    onBackground = StarryDark,
    onSurface = StarryDark,
    error = ErrorCrimson
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, // Set to false to force our gorgeous brand identity consistently
    content: @Composable () -> Unit,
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
