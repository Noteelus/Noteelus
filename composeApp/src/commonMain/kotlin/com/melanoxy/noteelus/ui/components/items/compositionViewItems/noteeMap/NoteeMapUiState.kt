package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeMap

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.melanoxy.noteelus.core.filekit.exif.MapPhotoExif
import com.melanoxy.noteelus.core.notee.MapPlace
import com.melanoxy.noteelus.core.notee.NoteeMapStats
import com.melanoxy.noteelus.core.notee.NoteeMapStop
import com.melanoxy.noteelus.core.notee.NoteeMapStyle
import com.melanoxy.noteelus.core.notee.NoteeMapTimelineMode
import com.melanoxy.noteelus.core.notee.NoteeMapUnit
import com.melanoxy.noteelus.core.notee.NoteeMapView
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeAttachment.NoteeAttachedFile
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.noteeGraphColorOf
import com.melanoxy.noteelus.core.designsystem.theme.NoteeColors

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
    val timelineMode: NoteeMapTimelineMode = if (showTimeline) NoteeMapTimelineMode.Full else NoteeMapTimelineMode.Off,
    val showRoute: Boolean,
    val showVisited: Boolean,
    val showGraticule: Boolean,
    val showShadow: Boolean = true,
    val onKind: (String) -> Unit,
    val onTitle: (String) -> Unit,
    val onHeight: (height: Int, burst: Any) -> Unit,
    val onStyle: (NoteeMapStyle) -> Unit,
    val onColor: (String) -> Unit,
    val onUnit: (NoteeMapUnit) -> Unit,
    val onToggleTimeline: (Boolean) -> Unit,
    val onTimelineMode: (NoteeMapTimelineMode) -> Unit = { mode -> onToggleTimeline(mode.isVisible) },
    val onToggleRoute: (Boolean) -> Unit,
    val onToggleVisited: (Boolean) -> Unit,
    val onToggleGraticule: (Boolean) -> Unit,
    val onToggleShadow: (Boolean) -> Unit = {},
    val onView: (view: NoteeMapView?, burst: Any?) -> Unit = { _, _ -> },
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
    val showTimeline: Boolean = true,
    // Null means auto: Minimal for bare <= 4-stop lists without notes/photos, Full otherwise
    val timelineMode: NoteeMapTimelineMode? = if (showTimeline) null else NoteeMapTimelineMode.Off,
    val showRoute: Boolean,
    val showVisited: Boolean,
    val showGraticule: Boolean,
    val showShadow: Boolean = true,
    val savedView: NoteeMapView? = null,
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

internal fun effectiveMapTimelineMode(
    explicit: NoteeMapTimelineMode?,
    steps: List<NoteeMapStepUiState>,
): NoteeMapTimelineMode = explicit ?: if (
    steps.size > 4 || steps.any { it.photos.isNotEmpty() || it.stop.note.isNotBlank() }
) {
    NoteeMapTimelineMode.Full
} else {
    NoteeMapTimelineMode.Minimal
}

// Tuned archival editorial palette derived directly from Noteelus's active theme (Light, Graphite, Ink, Moka)
@Immutable
internal data class NoteeMapPalette(
    val isDark: Boolean,
    val pageBg: Color,
    val ocean: Color,
    val oceanDeep: Color,
    val sphereHighlight: Color,
    val landWash: Color,
    val landFill: Color,
    val paperShadow: Color,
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
    val timelineCardBg: Color,
    val timelineCardHoverBg: Color,
    val timelineCardBorder: Color,
    val timelineCardBorderActive: Color,
    val timelineCardTopSheen: Color,
    val photoRing: Color,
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
            pageBg = colors.cardBg,
            ocean = Color(0xFFF6F4EF),
            oceanDeep = Color(0xFFECE9E0),
            sphereHighlight = Color(0xFFFCFCFD),
            landWash = Color(0xFF313131).copy(alpha = 0.038f),
            landFill = Color(0xFFF3F2ED),
            paperShadow = Color(0xFF28241E).copy(alpha = 0.14f),
            coast = Color(0xFF313131).copy(alpha = 0.42f),
            grid = Color(0xFF313131).copy(alpha = 0.065f),
            gridTick = Color(0xFF313131).copy(alpha = 0.22f),
            timelineBg = Color.Transparent,
            pillBg = Color(0xFFFCFCFD).copy(alpha = 0.93f),
            pillActiveBg = Color(0xFFFFFFFF),
            cardBg = colors.cardBg,
            border = colors.border,
            text = colors.text,
            textMuted = colors.textMuted,
            textHint = colors.textHint,
            spine = Color(0xFF18181B).copy(alpha = 0.13f),
            dotBase = Color(0xFF313131).copy(alpha = 0.30f),
            accent = accent,
            timelineCardBg = Color(0xFFFFFFFF),
            timelineCardHoverBg = Color(0xFFFAFAFB),
            timelineCardBorder = Color(0xFF18181B).copy(alpha = 0.09f),
            timelineCardBorderActive = Color(0xFF18181B).copy(alpha = 0.16f),
            timelineCardTopSheen = Color.Transparent,
            photoRing = Color(0xFF101216).copy(alpha = 0.085f),
        )
    }
    // Derive subtle variations automatically across Graphite, Ink, and Moka dark themes
    val isInk = colors.windowBg == Color(0xFF151A21)
    val isMoka = colors.windowBg == Color(0xFF1D1A18)
    return when {
        isInk -> NoteeMapPalette(
            isDark = true,
            pageBg = colors.cardBg,
            ocean = Color(0xFF141B25),
            oceanDeep = Color(0xFF0E141D),
            sphereHighlight = Color(0xFF212A39),
            landWash = Color(0xFF9ABEEE).copy(alpha = 0.052f),
            landFill = Color(0xFF232C3C),
            paperShadow = Color.Black.copy(alpha = 0.48f),
            coast = Color(0xFFB0CEF5).copy(alpha = 0.38f),
            grid = Color(0xFF9ABEEE).copy(alpha = 0.068f),
            gridTick = Color(0xFF9ABEEE).copy(alpha = 0.24f),
            timelineBg = Color.Transparent,
            pillBg = Color(0xFF1C222B).copy(alpha = 0.92f),
            pillActiveBg = Color(0xFF2A323E),
            cardBg = colors.cardBg,
            border = colors.border,
            text = colors.text,
            textMuted = colors.textMuted,
            textHint = colors.textHint,
            spine = Color.White.copy(alpha = 0.13f),
            dotBase = Color(0xFFE8ECF4).copy(alpha = 0.34f),
            accent = accent,
            timelineCardBg = Color(0xFF222935),
            timelineCardHoverBg = Color(0xFF262E3C),
            timelineCardBorder = Color.White.copy(alpha = 0.08f),
            timelineCardBorderActive = Color.White.copy(alpha = 0.14f),
            timelineCardTopSheen = Color.White.copy(alpha = 0.045f),
            photoRing = Color.White.copy(alpha = 0.09f),
        )
        isMoka -> NoteeMapPalette(
            isDark = true,
            pageBg = colors.cardBg,
            ocean = Color(0xFF1E1A18),
            oceanDeep = Color(0xFF161311),
            sphereHighlight = Color(0xFF2B2521),
            landWash = Color(0xFFECE2D6).copy(alpha = 0.044f),
            landFill = Color(0xFF332D29),
            paperShadow = Color.Black.copy(alpha = 0.46f),
            coast = Color(0xFFECE2D6).copy(alpha = 0.35f),
            grid = Color(0xFFECE2D6).copy(alpha = 0.055f),
            gridTick = Color(0xFFECE2D6).copy(alpha = 0.20f),
            timelineBg = Color.Transparent,
            pillBg = Color(0xFF262220).copy(alpha = 0.92f),
            pillActiveBg = Color(0xFF342E2A),
            cardBg = colors.cardBg,
            border = colors.border,
            text = colors.text,
            textMuted = colors.textMuted,
            textHint = colors.textHint,
            spine = Color(0xFFECE6E1).copy(alpha = 0.13f),
            dotBase = Color(0xFFECE6E1).copy(alpha = 0.32f),
            accent = accent,
            timelineCardBg = Color(0xFF2D2825),
            timelineCardHoverBg = Color(0xFF332D29),
            timelineCardBorder = Color(0xFFECE6E1).copy(alpha = 0.085f),
            timelineCardBorderActive = Color(0xFFECE6E1).copy(alpha = 0.15f),
            timelineCardTopSheen = Color(0xFFFFF8F2).copy(alpha = 0.045f),
            photoRing = Color(0xFFECE6E1).copy(alpha = 0.09f),
        )
        else -> NoteeMapPalette( // Graphite default dark
            isDark = true,
            pageBg = colors.cardBg,
            ocean = Color(0xFF1F2024),
            oceanDeep = Color(0xFF17181C),
            sphereHighlight = Color(0xFF2A2B31),
            landWash = Color(0xFFE6E8EE).copy(alpha = 0.045f),
            landFill = Color(0xFF32343B),
            paperShadow = Color.Black.copy(alpha = 0.48f),
            coast = Color(0xFFE6E8EE).copy(alpha = 0.36f),
            grid = Color(0xFFE6E8EE).copy(alpha = 0.055f),
            gridTick = Color(0xFFE6E8EE).copy(alpha = 0.18f),
            timelineBg = Color.Transparent,
            pillBg = Color(0xFF26272B).copy(alpha = 0.92f),
            pillActiveBg = Color(0xFF34353A),
            cardBg = colors.cardBg,
            border = colors.border,
            text = colors.text,
            textMuted = colors.textMuted,
            textHint = colors.textHint,
            spine = Color.White.copy(alpha = 0.13f),
            dotBase = Color(0xFFE8ECF4).copy(alpha = 0.34f),
            accent = accent,
            timelineCardBg = Color(0xFF2D2E34),
            timelineCardHoverBg = Color(0xFF33353C),
            timelineCardBorder = Color.White.copy(alpha = 0.08f),
            timelineCardBorderActive = Color.White.copy(alpha = 0.14f),
            timelineCardTopSheen = Color.White.copy(alpha = 0.045f),
            photoRing = Color.White.copy(alpha = 0.09f),
        )
    }
}
