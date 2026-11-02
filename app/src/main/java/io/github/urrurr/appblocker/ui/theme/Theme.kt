package io.github.urrurr.appblocker.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.urrurr.appblocker.graph

private val LightColors = lightColorScheme(
    primary = Color(0xFF3B6939),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBCF0B4),
    onPrimaryContainer = Color(0xFF002204),
    secondary = Color(0xFF52634F),
    secondaryContainer = Color(0xFFD5E8CF),
    tertiary = Color(0xFF38656A),
    tertiaryContainer = Color(0xFFBCEBF0),
    background = Color(0xFFF7FBF1),
    surface = Color(0xFFF7FBF1),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA1D39A),
    onPrimary = Color(0xFF0A390F),
    primaryContainer = Color(0xFF235024),
    onPrimaryContainer = Color(0xFFBCF0B4),
    secondary = Color(0xFFB9CCB4),
    secondaryContainer = Color(0xFF3B4B39),
    tertiary = Color(0xFFA0CFD4),
    tertiaryContainer = Color(0xFF1F4D52),
    background = Color(0xFF10140F),
    surface = Color(0xFF10140F),
    surfaceContainerLowest = Color(0xFF0B0F0A),
    surfaceContainerLow = Color(0xFF191D17),
    surfaceContainer = Color(0xFF1D211B),
    surfaceContainerHigh = Color(0xFF272B25),
    surfaceContainerHighest = Color(0xFF323630),
)

/**
 * Pure black for OLED displays such as the Pixel 9a's: background and surfaces are #000000, so
 * those pixels stay off (saves battery, no grey haze). Every container moves one tone step
 * down, which keeps cards, bars and dialogs distinguishable from the black background while
 * keeping the wallpaper-based Material You tint.
 */
internal fun ColorScheme.amoled(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = surfaceContainerLowest,
    surfaceContainer = surfaceContainerLow,
    surfaceContainerHigh = surfaceContainer,
    surfaceContainerHighest = surfaceContainerHigh,
)

private fun systemDark(configuration: Configuration) =
    (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/** Dark (AMOLED) unless the user lets the app follow a light system design. */
fun isAppDark(context: Context): Boolean =
    context.graph.settings.value.alwaysDark || systemDark(context.resources.configuration)

/**
 * Edge-to-edge with transparent system bars whose icons match the app's design rather than the
 * system's (the app can be dark while the system is light).
 */
fun ComponentActivity.applyWindowStyle(dark: Boolean, background: Int? = null) {
    val transparent = android.graphics.Color.TRANSPARENT
    val style = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    if (background != null) window.setBackgroundDrawable(ColorDrawable(background))
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val settings by context.graph.settings.state.collectAsStateWithLifecycle()
    val dark = settings.alwaysDark || isSystemInDarkTheme()
    val colors = remember(context, dark) {
        when {
            Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context).amoled()
            Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
            dark -> DarkColors.amoled()
            else -> LightColors
        }
    }
    val activity = LocalActivity.current as? ComponentActivity
    val background = colors.background.toArgb()
    DisposableEffect(activity, dark, background) {
        activity?.applyWindowStyle(dark, background)
        onDispose { }
    }
    MaterialTheme(colorScheme = colors, content = content)
}
