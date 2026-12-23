package com.melanoxy.noteelus.ui.theme

import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

internal val LightColors = lightColorScheme(
    primary = md_theme_light_primary,
    onPrimary = md_theme_light_onPrimary,
    primaryContainer = md_theme_light_primaryContainer,
    onPrimaryContainer = md_theme_light_onPrimaryContainer,
    secondary = md_theme_light_secondary,
    onSecondary = md_theme_light_onSecondary,
    secondaryContainer = md_theme_light_secondaryContainer,
    onSecondaryContainer = md_theme_light_onSecondaryContainer,
    tertiary = md_theme_light_tertiary,
    onTertiary = md_theme_light_onTertiary,
    tertiaryContainer = md_theme_light_tertiaryContainer,
    onTertiaryContainer = md_theme_light_onTertiaryContainer,
    error = md_theme_light_error,
    errorContainer = md_theme_light_errorContainer,
    onError = md_theme_light_onError,
    onErrorContainer = md_theme_light_onErrorContainer,
    background = md_theme_light_background,
    onBackground = md_theme_light_onBackground,
    surface = md_theme_light_surface,
    onSurface = md_theme_light_onSurface,
    surfaceVariant = md_theme_light_surfaceVariant,
    onSurfaceVariant = md_theme_light_onSurfaceVariant,
    outline = md_theme_light_outline,
    inverseOnSurface = md_theme_light_inverseOnSurface,
    inverseSurface = md_theme_light_inverseSurface,
    inversePrimary = md_theme_light_inversePrimary,
    surfaceTint = md_theme_light_surfaceTint,
    outlineVariant = md_theme_light_outlineVariant,
    scrim = md_theme_light_scrim,
)

// The three settings of Réglages: light or dark (or as the system is), the dark background, and
// the accent. Their defaults are the app as it was: light, Corail
@Composable
fun NoteeTheme(
    themeMode: ThemeMode = ThemeMode.Light,
    darkBackground: DarkBackground = DarkBackground.Graphite,
    accent: AccentColor = AccentColor.Coral,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val colors = remember(isDark, darkBackground, accent) {
        if (isDark) darkNoteeColors(darkBackground, accent) else lightNoteeColors(accent)
    }
    val colorScheme = remember(colors) {
        when {
            isDark -> darkColorSchemeOf(colors, darkBackground)
            accent == AccentColor.Coral -> LightColors
            else -> LightColors.copy(primary = colors.accent, outline = colors.accent)
        }
    }
    val koinStore = remember {
        runCatching { org.koin.mp.KoinPlatform.getKoin().getOrNull<CustomColorPaletteStore>() }.getOrNull()
    }
    val paletteStore = koinStore ?: remember { CustomColorPaletteStore(InMemoryDeviceSettings()) }
    val savedCustomColors by paletteStore.colors.collectAsState()
    val paletteController = remember(savedCustomColors, paletteStore) {
        CustomColorPaletteController(
            colors = savedCustomColors,
            addColor = paletteStore::addColor,
            removeColor = paletteStore::removeColor,
        )
    }
    // Text and icons with no colour of their own inherit textDefault: black in light, as before
    CompositionLocalProvider(
        LocalNoteeColors provides colors,
        LocalCustomColorPalette provides paletteController,
        androidx.compose.material3.LocalContentColor provides colors.textDefault,
        androidx.compose.material.LocalContentColor provides colors.textDefault,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography(),
            content = content
        )
    }
}