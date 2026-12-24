package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.core.database.model.AccentColor
import com.melanoxy.noteelus.core.database.model.ContainerColor
import com.melanoxy.noteelus.core.database.model.DarkBackground

// The app's colours by what they colour, so one place gives the light theme and the three dark
// backgrounds. The light values are the constants the screens used until now: with Corail, the
// light theme looks exactly as before. See design/theme-v2.md for the roles
@Immutable
data class NoteeColors(
    val isDark: Boolean,
    val windowBg: Color, // root, tab strip, search field, the Mac's title band
    val cardBg: Color, // rendered pane, explorer panel, drawer, editor, menus, tooltip, dialogs
    val headerBg: Color, // the rendered pane's header strip
    val screenBg: Color, // Réglages
    val insetBg: Color, // a panel set into a card: code, callout, table header
    val controlRestBg: Color, // a selector side or toolbar box at rest
    val selectedBg: Color, // a selector side or toolbar box lit
    val text: Color,
    val textMuted: Color,
    val textHint: Color, // line numbers, footer, hints
    val icon: Color,
    val divider: Color, // the owner's line style
    val border: Color,
    val inverseBar: Color, // the editor's bottom toolbar and the phone's bottom bar
    val inverseBarContent: Color,
    // The long part of the phone's bottom bar and the menu sign drawn on it: light on the dark bar
    // in the light theme; in a dark theme a grey that still stands out of the bar, with a light sign
    val inverseBarGrip: Color,
    val inverseBarGripContent: Color,
    val accent: Color,
    val onAccent: Color,
    val selectionRowBg: Color, // the explorer's selected row
    val link: Color,
    val error: Color,
    val onError: Color,
    // Each colour below keeps a light value the screens used, alpha included, so light stays as it was
    val textFaded: Color, // the rendered pane's muted text (RavenBlack at 0.6)
    val textSecondary: Color, // the phone drawer's labels (DustyGray)
    val textDefault: Color, // the black that text with no colour of its own inherits
    val favourite: Color, // the favourite ribbon lit (SteelBlue)
    val dialogBg: Color, // the app's dialog box (white)
    val drawerBg: Color, // the phone's drawer (white, Material 2's default)
    val insetBgSoft: Color, // SteamyGray at 0.2
    val borderSoft: Color, // table, frame and divider lines (SteamyGray)
    val dividerSoft: Color, // SteamyGray at 0.5
    val focus: Color, // a focused field's border (SteelBlue at 0.8)
    val scrollThumb: Color, // the explorer's scrollbar (RavenBlack)
    val chartGrid: Color, // a graph's grid (LightGray)
    val chartLabel: Color, // a graph's axis labels (black)
    // A menu floats over the cards: raised in the dark theme, where the card's colour would hide
    // it, and edged with a hairline in both (docs/design/menus.md)
    val menuBg: Color,
    val menuBorder: Color,
    val menuLit: Color, // the entry under the pointer or the keys, laid over menuBg
    val cardBorder: Color, // ultra-soft hairline border around floating cards & pills
)

fun accentColorOf(accent: AccentColor): Color = when (accent) {
    AccentColor.Coral -> CoralOrangeColor
    AccentColor.Blue -> SteelBlueColor
    AccentColor.Green -> ForestGreenColor
    AccentColor.Violet -> Color(0xFFa594f0)
    AccentColor.Gold -> AmberGoldColor
    is AccentColor.Custom -> parseHexColor(accent.hex) ?: CoralOrangeColor
}

// A container's colour, the same in both themes: the accent of that name, or a grey that reads on
// white and on the dark backgrounds alike
fun containerSwatchOf(color: ContainerColor): Color = when (color) {
    ContainerColor.Coral -> accentColorOf(AccentColor.Coral)
    ContainerColor.Blue -> accentColorOf(AccentColor.Blue)
    ContainerColor.Green -> accentColorOf(AccentColor.Green)
    ContainerColor.Violet -> accentColorOf(AccentColor.Violet)
    ContainerColor.Gold -> accentColorOf(AccentColor.Gold)
    ContainerColor.Grey -> CloudyGrayColor
    is ContainerColor.Custom -> parseHexColor(color.hex) ?: CloudyGrayColor
}

fun lightNoteeColors(accent: AccentColor = AccentColor.Coral) = NoteeColors(
    isDark = false,
    windowBg = IslandWhiteColor,
    cardBg = SnowWhiteColor,
    headerBg = SteelGrayColor,
    screenBg = SteamyGrayColor,
    insetBg = SteamyGrayColor.copy(alpha = 0.3f),
    controlRestBg = SnowWhiteColor.copy(alpha = 0.4f),
    selectedBg = SnowWhiteColor,
    text = RavenBlackColor,
    textMuted = AshGrayColor,
    textHint = TitaniumGrayColor,
    icon = StormGrayColor,
    divider = TitaniumGrayColor.copy(alpha = 0.2f),
    border = StormGrayColor.copy(alpha = 0.2f),
    inverseBar = RavenBlackColor,
    inverseBarContent = SteelGrayColor,
    inverseBarGrip = SteelGrayColor,
    inverseBarGripContent = RavenBlackColor,
    accent = accentColorOf(accent),
    onAccent = PureWhiteColor,
    selectionRowBg = SteelBlueColor.copy(alpha = 0.8f),
    link = SteelBlueColor,
    error = md_theme_light_error,
    onError = md_theme_light_onError,
    textFaded = RavenBlackColor.copy(alpha = 0.6f),
    textSecondary = DustyGrayColor,
    textDefault = Color.Black,
    favourite = SteelBlueColor,
    dialogBg = Color.White,
    drawerBg = Color.White,
    insetBgSoft = SteamyGrayColor.copy(alpha = 0.2f),
    borderSoft = SteamyGrayColor,
    dividerSoft = SteamyGrayColor.copy(alpha = 0.5f),
    focus = SteelBlueColor.copy(alpha = 0.8f),
    scrollThumb = RavenBlackColor,
    chartGrid = Color.LightGray,
    chartLabel = Color.Black,
    menuBg = PureWhiteColor,
    menuBorder = RavenBlackColor.copy(alpha = 0.12f),
    menuLit = RavenBlackColor.copy(alpha = 0.06f),
    cardBorder = Color(0xFFE2E5EC),
)

// The owner's three dark backgrounds, from the mockup he approved (2026-11-05)
private class DarkPalette(
    val window: Long, val card: Long, val header: Long, val raised: Long, val raisedMore: Long,
    val line: Long, val cardBorder: Long, val text: Long, val muted: Long, val hint: Long, val icon: Long,
    val bar: Long, val barContent: Long,
)

private fun paletteOf(background: DarkBackground) = when (background) {
    DarkBackground.Graphite -> DarkPalette(
        window = 0xFF1e1f22, card = 0xFF26272b, header = 0xFF2a2b2f, raised = 0xFF2e2f34, raisedMore = 0xFF34353a,
        line = 0xFF3a3b40, cardBorder = 0xFF30333a, text = 0xFFe6e6e8, muted = 0xFF8b8d93, hint = 0xFF5c5e64, icon = 0xFFd0d1d4,
        bar = 0xFF18191b, barContent = 0xFFd6d7da,
    )
    DarkBackground.Ink -> DarkPalette(
        window = 0xFF151a21, card = 0xFF1c222b, header = 0xFF202733, raised = 0xFF242b36, raisedMore = 0xFF2a323e,
        line = 0xFF2e3644, cardBorder = 0xFF28303d, text = 0xFFe3e7ee, muted = 0xFF8792a2, hint = 0xFF566070, icon = 0xFFccd3dd,
        bar = 0xFF10141a, barContent = 0xFFd3d9e2,
    )
    DarkBackground.Moka -> DarkPalette(
        window = 0xFF1d1a18, card = 0xFF262220, header = 0xFF2a2522, raised = 0xFF2e2925, raisedMore = 0xFF342e2a,
        line = 0xFF3a332e, cardBorder = 0xFF332d28, text = 0xFFece6e1, muted = 0xFF9a8f86, hint = 0xFF6a615a, icon = 0xFFd9d0c8,
        bar = 0xFF151311, barContent = 0xFFe0d9d3,
    )
}

fun darkNoteeColors(background: DarkBackground, accent: AccentColor = AccentColor.Coral): NoteeColors {
    val p = paletteOf(background)
    return NoteeColors(
        isDark = true,
        windowBg = Color(p.window),
        cardBg = Color(p.card),
        headerBg = Color(p.header),
        screenBg = Color(p.window),
        insetBg = Color.White.copy(alpha = 0.05f),
        controlRestBg = Color.White.copy(alpha = 0.06f),
        selectedBg = Color(p.line),
        text = Color(p.text),
        textMuted = Color(p.muted),
        textHint = Color(p.hint),
        icon = Color(p.icon),
        divider = Color(p.line),
        border = Color(p.line),
        inverseBar = Color(p.bar),
        inverseBarContent = Color(p.barContent),
        inverseBarGrip = Color(p.hint),
        inverseBarGripContent = Color(p.barContent),
        accent = accentColorOf(accent),
        onAccent = PureWhiteColor,
        selectionRowBg = SteelBlueColor.copy(alpha = 0.8f),
        link = Color(0xFF7aa8dc),
        error = Color(0xFFd9534f),
        onError = PureWhiteColor,
        textFaded = Color(p.text).copy(alpha = 0.6f),
        textSecondary = Color(p.muted),
        textDefault = Color(p.text),
        favourite = SteelBlueColor,
        dialogBg = Color(p.card),
        drawerBg = Color(p.card),
        insetBgSoft = Color.White.copy(alpha = 0.04f),
        borderSoft = Color(p.line),
        dividerSoft = Color(p.line),
        focus = SteelBlueColor.copy(alpha = 0.8f),
        scrollThumb = Color(p.hint),
        chartGrid = Color(p.line),
        chartLabel = Color(p.text),
        menuBg = Color(p.raised),
        menuBorder = Color(p.line),
        menuLit = Color.White.copy(alpha = 0.07f),
        cardBorder = Color(p.cardBorder),
    )
}

// Every slot set, since Material's own components read the ones the screens never name
internal fun darkColorSchemeOf(colors: NoteeColors, background: DarkBackground): ColorScheme {
    val p = paletteOf(background)
    return darkColorScheme(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        primaryContainer = colors.cardBg,
        onPrimaryContainer = colors.text,
        secondary = Color(0xFF4d9cf8),
        onSecondary = PureWhiteColor,
        secondaryContainer = Color(p.line),
        onSecondaryContainer = colors.textMuted,
        tertiary = AmberGoldColor,
        onTertiary = Color(p.line),
        tertiaryContainer = colors.headerBg,
        onTertiaryContainer = colors.icon,
        error = colors.error,
        onError = colors.onError,
        errorContainer = Color(0xFF5c1f1d),
        onErrorContainer = Color(0xFFffdad6),
        background = colors.inverseBar,
        onBackground = colors.inverseBarContent,
        surface = colors.screenBg,
        onSurface = colors.text,
        surfaceVariant = colors.windowBg,
        onSurfaceVariant = colors.textMuted,
        outline = colors.accent,
        outlineVariant = colors.border,
        inverseSurface = colors.text,
        inverseOnSurface = colors.windowBg,
        inversePrimary = colors.icon,
        surfaceTint = colors.textHint,
        scrim = Color.Black,
        surfaceBright = Color(p.raisedMore),
        surfaceDim = colors.windowBg,
        surfaceContainerLowest = colors.cardBg,
        surfaceContainerLow = colors.cardBg,
        surfaceContainer = colors.headerBg,
        surfaceContainerHigh = Color(p.raised),
        surfaceContainerHighest = Color(p.raisedMore),
    )
}

val LocalNoteeColors = staticCompositionLocalOf { lightNoteeColors() }

// The colours of the theme in use: Notee.colors.text, Notee.colors.cardBg…
object Notee {
    val colors: NoteeColors
        @Composable @ReadOnlyComposable get() = LocalNoteeColors.current
}

// The band at the top of a pane: the header's colour in the dark, a pale grey in the light
val NoteeColors.paneBand: Color
    get() = if (isDark) headerBg else Color(0xFFF4F5F8)
