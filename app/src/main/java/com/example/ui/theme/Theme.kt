package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val DarkCinemaColorScheme = darkColorScheme(
    primary = CinemaCrimson,
    onPrimary = IceWhite,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = OnCrimsonContainer,
    secondary = SyncedEmerald,
    onSecondary = OledVoid,
    secondaryContainer = SyncedEmeraldContainer,
    onSecondaryContainer = IceWhite,
    tertiary = RubyPulse,
    onTertiary = IceWhite,
    background = OledVoid,
    onBackground = IceWhite,
    surface = CinemaSlate,
    onSurface = IceWhite,
    surfaceVariant = ElevatedGlass,
    onSurfaceVariant = MutedSilver,
    surfaceContainerLowest = OledVoid,
    surfaceContainerLow = CinemaSlate,
    surfaceContainer = ElevatedGlass,
    surfaceContainerHigh = ElevatedGlassHigh,
    outline = CinemaBorder,
    outlineVariant = ElevatedGlassHigh,
    error = RubyPulse,
    onError = IceWhite
)

private val WatchMateShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun WatchMateTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = DarkCinemaColorScheme,
        typography = WatchMateTypography,
        shapes = WatchMateShapes,
        content = content
    )
}
