package com.opensab.app.theme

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
    primary = SignalBlueDark,
    onPrimary = OnSignalBlueDark,
    primaryContainer = SignalBlueContainerDark,
    onPrimaryContainer = OnSignalBlueContainerDark,
    secondary = InkSecondaryDark,
    onSecondary = Graphite10,
    secondaryContainer = Graphite40,
    onSecondaryContainer = InkPrimaryDark,
    tertiary = SignalAmberDark,
    onTertiary = Graphite0,
    background = Graphite10,
    onBackground = InkPrimaryDark,
    surface = Graphite10,
    onSurface = InkPrimaryDark,
    surfaceVariant = Graphite30,
    onSurfaceVariant = InkSecondaryDark,
    surfaceContainerLowest = Graphite0,
    surfaceContainerLow = Graphite0,
    surfaceContainer = Graphite20,
    surfaceContainerHigh = Graphite30,
    surfaceContainerHighest = Graphite40,
    outline = GraphiteOutline,
    outlineVariant = GraphiteOutline,
    error = SignalRedDark,
    onError = Color.White,
    errorContainer = SignalRedContainerDark,
    onErrorContainer = OnSignalRedContainerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = SignalBlueLight,
    onPrimary = Color.White,
    primaryContainer = SignalBlueContainerLight,
    onPrimaryContainer = OnSignalBlueContainerLight,
    secondary = InkSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceContainerHigh,
    onSecondaryContainer = InkPrimaryLight,
    tertiary = SignalAmberLight,
    onTertiary = Color.White,
    background = LightSurface,
    onBackground = InkPrimaryLight,
    surface = LightSurface,
    onSurface = InkPrimaryLight,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = InkSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = LightOutline,
    outlineVariant = LightOutline,
    error = SignalRedLight,
    onError = Color.White,
    errorContainer = SignalRedContainerLight,
    onErrorContainer = OnSignalRedContainerLight,
)

@Composable
fun OpenSABTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Keep the app's own telemetry palette by default so maps, gauges and chrome agree.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> DarkColorScheme
            else -> LightColorScheme
        }

    MaterialTheme(colorScheme = colorScheme, typography = Typography, content = content)
}
