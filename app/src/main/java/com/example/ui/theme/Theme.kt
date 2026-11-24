package com.example.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * Persists user preference between Jarvis Dark Mode (default) and High-Contrast Light Mode.
 */
object ThemePreferencesManager {
    private const val PREFS_NAME = "aria_prefs"
    const val KEY_IS_DARK_THEME = "arc_is_dark_theme"

    fun getIsDarkTheme(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_IS_DARK_THEME, true)
    }

    fun setIsDarkTheme(context: Context, isDark: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_IS_DARK_THEME, isDark)
            .apply()
    }
}

private val DarkColorScheme = darkColorScheme(
    primary = DarkArcColors.electricCyan,
    onPrimary = DarkArcColors.onAccent,
    primaryContainer = DarkArcColors.cobaltTech,
    onPrimaryContainer = Color.White,
    secondary = DarkArcColors.hologramBlue,
    onSecondary = DarkArcColors.onAccent,
    secondaryContainer = DarkArcColors.surfaceVariantDark,
    onSecondaryContainer = DarkArcColors.textPrimary,
    tertiary = DarkArcColors.reactorGold,
    onTertiary = DarkArcColors.onAccent,
    background = DarkArcColors.deepSpace,
    onBackground = DarkArcColors.textPrimary,
    surface = DarkArcColors.surfaceDark,
    onSurface = DarkArcColors.textPrimary,
    surfaceVariant = DarkArcColors.surfaceVariantDark,
    onSurfaceVariant = DarkArcColors.textSecondary,
    outline = DarkArcColors.glassBorderCyan
)

private val LightColorScheme = lightColorScheme(
    primary = LightArcColors.electricCyan,
    onPrimary = LightArcColors.onAccent,
    primaryContainer = LightArcColors.surfaceVariantDark,
    onPrimaryContainer = LightArcColors.cobaltTech,
    secondary = LightArcColors.hologramBlue,
    onSecondary = LightArcColors.onAccent,
    secondaryContainer = LightArcColors.surfaceVariantDark,
    onSecondaryContainer = LightArcColors.textPrimary,
    tertiary = LightArcColors.reactorGold,
    onTertiary = LightArcColors.onAccent,
    background = LightArcColors.deepSpace,
    onBackground = LightArcColors.textPrimary,
    surface = LightArcColors.surfaceDark,
    onSurface = LightArcColors.textPrimary,
    surfaceVariant = LightArcColors.surfaceVariantDark,
    onSurfaceVariant = LightArcColors.textSecondary,
    outline = LightArcColors.glassBorderCyan
)

@Composable
fun AriaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkArcColors else LightArcColors
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalArcColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
