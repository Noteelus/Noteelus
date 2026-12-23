package com.melanoxy.noteelus.data.local.domain.model

import com.melanoxy.noteelus.core.common.normalizeHexColor

// The settings of Réglages version 2, kept on this device. Each default is how the app looked and
// behaved before them, so nothing changes until the user picks something

enum class ThemeMode { System, Light, Dark }

// The dark theme's background, from the owner's three: a neutral grey, a blue-black, a warm brown-black
enum class DarkBackground { Graphite, Ink, Moka }

// Coral is the app's colour until now; Custom stores a canonical #RRGGBB hex string.
sealed class AccentColor(val name: String) {
    data object Coral : AccentColor("Coral")
    data object Blue : AccentColor("Blue")
    data object Green : AccentColor("Green")
    data object Violet : AccentColor("Violet")
    data object Gold : AccentColor("Gold")
    data class Custom(val hex: String) : AccentColor(normalizeHexColor(hex) ?: "#FF876F") {
        override fun equals(other: Any?): Boolean =
            other is Custom && name.equals(other.name, ignoreCase = true)

        override fun hashCode(): Int = name.uppercase().hashCode()
    }

    companion object {
        val entries: List<AccentColor> by lazy { listOf(Coral, Blue, Green, Violet, Gold) }

        fun fromWire(raw: String?): AccentColor? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            entries.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }?.let { return it }
            return normalizeHexColor(trimmed)?.let(::Custom)
        }

        fun fromWireOrDefault(raw: String?): AccentColor = fromWire(raw) ?: Coral
    }
}

// System follows the device's language
enum class AppLanguage { System, French, English, Spanish, Portuguese, Russian, Turkish, Chinese }

// Three distinct, readable monospace fonts for the raw editor
enum class EditorFont(val wireValue: String, val displayName: String, val shortLabel: String) {
    Mono("Mono", "JetBrains Mono", "JetBrains"),
    SpaceMono("SpaceMono", "Space Mono", "Space Mono"),
    CascadiaCode("CascadiaCode", "Cascadia Code", "Cascadia");

    companion object {
        fun fromWire(raw: String?): EditorFont = when (raw) {
            "SpaceMono" -> SpaceMono
            "CascadiaCode" -> CascadiaCode
            else -> Mono // "Mono", legacy "Inter" / "IbmPlexMono" / "PtMono", null, or unknown safely fall back to JetBrains Mono
        }
    }
}

// Three distinct, readable fonts for the rendered note view
enum class PaneFont(val wireValue: String, val displayName: String, val shortLabel: String) {
    Inter("Inter", "Inter", "Inter"),
    Literata("Literata", "Literata", "Literata"),
    Nunito("Nunito", "Nunito", "Nunito");

    companion object {
        fun fromWire(raw: String?): PaneFont = when (raw) {
            "Literata" -> Literata
            "Nunito" -> Nunito
            else -> Inter
        }
    }
}

// The editor's line spacing, as a factor of the spacing it has today
const val EDITOR_LINE_SPACING_DEFAULT = 1.0f
val EDITOR_LINE_SPACING_RANGE = 1.0f..2.0f

// With the switch on, a note left in the trash this long is deleted for good
const val TRASH_AUTO_EMPTY_DAYS = 30

// The auto backup keeps this many zips in its folder, the newest
const val AUTO_BACKUP_KEPT = 7
