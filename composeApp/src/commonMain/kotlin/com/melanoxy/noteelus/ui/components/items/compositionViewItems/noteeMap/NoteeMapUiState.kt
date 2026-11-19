package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.notee.MapPhotoExif
import com.melanoxy.noteelus.notee.MapPlace
import com.melanoxy.noteelus.notee.NoteeMapStats
import com.melanoxy.noteelus.notee.NoteeMapStop
import com.melanoxy.noteelus.notee.NoteeMapStyle
import com.melanoxy.noteelus.notee.NoteeMapUnit
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.noteeGraphColorOf
import com.melanoxy.noteelus.ui.theme.NoteeColors

@Immutable
data class NoteeMapPhotoUiState(
    val alt: String,
    val dest: String,
    // Resolved local or sealed path on this device, empty if missing/not downloaded yet
    val path: String,
    // Global rank inside this map item's gallery entries for LocalNoteeLargeViewer
    val viewerIndex: Int,
) {
    fun toAttachedFile(): NoteeAttachedFile = NoteeAttachedFile(
        alt = alt,
        name = dest,
        path = path,
        hasIgnoredAttributes = false,
    )
}

@Immutable
data class NoteeMapStepUiState(
    val stop: NoteeMapStop,
    val cumulativeKm: Double,
    val legKm: Double,
    val photos: List<NoteeMapPhotoUiState>,
)

@Immutable
data class NoteeMapSettingsUiState(
    val kind: String, // "3d" or "2d"
    val title: String,
    val height: Int,
    val style: NoteeMapStyle,
    val colorName: String,
    val unit: NoteeMapUnit,
    val showTimeline: Boolean,
    val showRoute: Boolean,
    val showVisited: Boolean,
    val showGraticule: Boolean,
    val onKind: (String) -> Unit,
    val onTitle: (String) -> Unit,
    val onHeight: (height: Int, burst: Any) -> Unit,
    val onStyle: (NoteeMapStyle) -> Unit,
    val onColor: (String) -> Unit,
    val onUnit: (NoteeMapUnit) -> Unit,
    val onToggleTimeline: (Boolean) -> Unit,
    val onToggleRoute: (Boolean) -> Unit,
    val onToggleVisited: (Boolean) -> Unit,
    val onToggleGraticule: (Boolean) -> Unit,
)

@Immutable
data class NoteeMapActions(
    val onAddStop: (NoteeMapStop) -> Unit,
    val onUpdateStop: (bodyLineIndex: Int, updated: NoteeMapStop) -> Unit,
    val onDeleteStop: (bodyLineIndex: Int) -> Unit,
    val onReorderStop: (fromBodyLineIndex: Int, toBodyLineIndex: Int) -> Unit,
    // Stores selected photo bytes into Noteelus's NoteFiles (plain or encrypted container) and returns storedName + EXIF
    val onStorePhoto: suspend (fileName: String, bytes: ByteArray) -> StoredMapPhoto?,
    // Optional on-demand Photon OSM geocoding fallback
    val onSearchOnline: suspend (query: String, french: Boolean) -> List<MapPlace>,
)

data class StoredMapPhoto(
    val storedName: String,
    val caption: String,
    val exif: MapPhotoExif,
)

@Immutable
data class NoteeMapUiState(
    val itemKey: String,
    val title: String,
    val kind: String, // "3d" or "2d"
    val height: Int,
    val style: NoteeMapStyle,
    val accentColor: Color,
    val unit: NoteeMapUnit,
    val showTimeline: Boolean,
    val showRoute: Boolean,
    val showVisited: Boolean,
    val showGraticule: Boolean,
    val steps: List<NoteeMapStepUiState>,
    val stats: NoteeMapStats,
    val unresolvedNames: List<String> = emptyList(),
    // Null in read-only mode (export, note of newer version)
    val settings: NoteeMapSettingsUiState? = null,
    val actions: NoteeMapActions? = null,
) {
    // All resolved photos across stops in order, exposed to LocalNoteeLargeViewer
    val allViewerFiles: List<NoteeAttachedFile>
        get() = steps.flatMap { step -> step.photos.filter { it.path.isNotEmpty() }.map { it.toAttachedFile() } }
}

// Tuned archival editorial palette derived directly from Noteelus's active theme (Light, Graphite, Ink, Moka)
@Immutable
internal data class NoteeMapPalette(
    val isDark: Boolean,
    val ocean: Color,
    val oceanDeep: Color,
    val sphereHighlight: Color,
    val landWash: Color,
    val coast: Color,
    val grid: Color,
    val gridTick: Color,
    val timelineBg: Color,
    val pillBg: Color,
    val pillActiveBg: Color,
    val cardBg: Color,
    val border: Color,
    val text: Color,
    val textMuted: Color,
    val textHint: Color,
    val spine: Color,
    val dotBase: Color,
    val accent: Color,
)

internal fun mapAccentColorOf(name: String, isDark: Boolean): Color {
    // Slightly deeper terracotta in Light mode for crisp architectural legibility on warm paper
    if (name == "orange" && !isDark) return Color(0xFFC85A44)
    if (name == "blue" && !isDark) return Color(0xFF4779B5)
    if (name == "gold" && !isDark) return Color(0xFFC48828)
    if (name == "green" && !isDark) return Color(0xFF469351)
    if (name == "violet" && !isDark) return Color(0xFF7B68CF)
    return noteeGraphColorOf(name) ?: Color(0xFFFF876F)
}

internal fun mapPaletteOf(colors: NoteeColors, accent: Color): NoteeMapPalette {
    if (!colors.isDark) {
        return NoteeMapPalette(
            isDark = false,
            ocean = Color(0xFFF7F6F2),
            oceanDeep = Color(0xFFEDEAE2),
            sphereHighlight = Color(0xFFFCFBF8),
            landWash = Color(0xFF313131).copy(alpha = 0.032f),
            coast = Color(0xFF313131).copy(alpha = 0.42f),
            grid = Color(0xFF313131).copy(alpha = 0.065f),
            gridTick = Color(0xFF313131).copy(alpha = 0.22f),
            timelineBg = Color(0xFFFAF9F6),
            pillBg = Color(0xFFFCFCFD).copy(alpha = 0.92f),
            pillActiveBg = Color(0xFFFFFFFF),
            cardBg = colors.cardBg,
            border = colors.border,
            text = colors.text,
            textMuted = colors.textMuted,
            textHint = colors.textHint,
            spine = Color(0xFF313131).copy(alpha = 0.18f),
            dotBase = Color(0xFF313131).copy(alpha = 0.28f),
            accent = accent,
        )
    }
    // Derive subtle variations automatically across Graphite, Ink, and Moka dark themes
    val isInk = colors.windowBg == Color(0xFF151A21)
    val isMoka = colors.windowBg == Color(0xFF1D1A18)
    return when {
        isInk -> NoteeMapPalette(
            isDark = true,
            ocean = Color(0xFF121822),
            oceanDeep = Color(0xFF0C1118),
            sphereHighlight = Color(0xFF1E2634),
            landWash = Color(0xFF9ABEEE).copy(alpha = 0.048f),
            coast = Color(0xFFB0CEF5).copy(alpha = 0.36f),
            grid = Color(0xFF9ABEEE).copy(alpha = 0.068f),
            gridTick = Color(0xFF9ABEEE).copy(alpha = 0.24f),
            timelineBg = Color(0xFF171D26),
            pillBg = Color(0xFF1C222B).copy(alpha = 0.90f),
            pillActiveBg = Color(0xFF2A323E),
            cardBg = colors.cardBg,
            border = colors.border,
            text = colors.text,
            textMuted = colors.textMuted,
            textHint = colors.textHint,
            spine = Color(0xFFE3E7EE).copy(alpha = 0.17f),
            dotBase = Color(0xFFE8ECF4).copy(alpha = 0.34f),
            accent = accent,
        )
        isMoka -> NoteeMapPalette(
            isDark = true,
            ocean = Color(0xFF1A1715),
            oceanDeep = Color(0xFF13110F),
            sphereHighlight = Color(0xFF27221E),
            landWash = Color(0xFFECE2D6).copy(alpha = 0.038f),
            coast = Color(0xFFECE2D6).copy(alpha = 0.33f),
            grid = Color(0xFFECE2D6).copy(alpha = 0.055f),
            gridTick = Color(0xFFECE2D6).copy(alpha = 0.20f),
            timelineBg = Color(0xFF221E1C),
            pillBg = Color(0xFF262220).copy(alpha = 0.90f),
            pillActiveBg = Color(0xFF342E2A),
            cardBg = colors.cardBg,
            border = colors.border,
            text = colors.text,
            textMuted = colors.textMuted,
            textHint = colors.textHint,
            spine = Color(0xFFECE6E1).copy(alpha = 0.17f),
            dotBase = Color(0xFFECE6E1).copy(alpha = 0.32f),
            accent = accent,
        )
        else -> NoteeMapPalette( // Graphite default dark
            isDark = true,
            ocean = Color(0xFF1C1D21),
            oceanDeep = Color(0xFF151619),
            sphereHighlight = Color(0xFF25272E),
            landWash = Color(0xFFE6E8EE).copy(alpha = 0.036f),
            coast = Color(0xFFE6E8EE).copy(alpha = 0.34f),
            grid = Color(0xFFE6E8EE).copy(alpha = 0.052f),
            gridTick = Color(0xFFE6E8EE).copy(alpha = 0.18f),
            timelineBg = Color(0xFF222327),
            pillBg = Color(0xFF26272B).copy(alpha = 0.90f),
            pillActiveBg = Color(0xFF34353A),
            cardBg = colors.cardBg,
            border = colors.border,
            text = colors.text,
            textMuted = colors.textMuted,
            textHint = colors.textHint,
            spine = Color(0xFFE6E6E8).copy(alpha = 0.17f),
            dotBase = Color(0xFFE8ECF4).copy(alpha = 0.34f),
            accent = accent,
        )
    }
}
