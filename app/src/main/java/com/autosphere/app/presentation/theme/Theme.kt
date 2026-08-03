package com.autosphere.app.presentation.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = IndigoPrimaryLight,
    onPrimary = IndigoOnPrimaryLight,
    primaryContainer = IndigoContainerLight,
    onPrimaryContainer = IndigoOnContainerLight,
    secondary = AmberSecondaryLight,
    onSecondary = AmberOnSecondaryLight,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = AmberOnContainerLight,
    error = ErrorLight,
    errorContainer = ErrorContainerLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
)

private val DarkColors = darkColorScheme(
    primary = IndigoPrimaryDark,
    onPrimary = IndigoOnPrimaryDark,
    primaryContainer = IndigoContainerDark,
    onPrimaryContainer = IndigoOnContainerDark,
    secondary = AmberSecondaryDark,
    onSecondary = AmberOnSecondaryDark,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = AmberOnContainerDark,
    error = ErrorDark,
    errorContainer = ErrorContainerDark,
    // Aligned with `GlassTokens` so Material components that paint their own
    // surface (menus, dialogs, sheets) sit in the same tonal world as the glass
    // cards instead of appearing as lighter grey rectangles on top of them.
    background = GlassBackgroundDark,
    onBackground = GlassOnSurfaceDark,
    surface = GlassSurfaceDark,
    onSurface = GlassOnSurfaceDark,
    surfaceVariant = GlassSurfaceDark,
    onSurfaceVariant = GlassOnSurfaceVariantDark,
    outline = GlassOutlineDark,
)

/**
 * App theme.
 *
 * @param darkTheme the glass surface system is dark-only: [GlassTokens] assumes
 *        a known dark luminance behind every translucent card, and the same
 *        alphas over a light background produce grey haze with no depth. The
 *        parameter is kept so a future light glass palette can be dropped in,
 *        but the app currently pins dark rather than following the system.
 * @param dynamicColor honours the Material You wallpaper palette on Android 12+.
 *        Off by default: wallpaper-derived surfaces change the luminance the
 *        glass alphas are tuned against, which flattens the cards on some
 *        devices. Turn it on only if system integration is worth losing that.
 */
@Composable
fun AutoSphereTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AutoSphereTypography,
        content = content,
    )
}
