package com.melanoxy.noteelus.data.local.domain.model

// The settings of Réglages version 2, kept on this device. Each default is how the app looked and
// behaved before them, so nothing changes until the user picks something

enum class ThemeMode { System, Light, Dark }

// The dark theme's background, from the owner's three: a neutral grey, a blue-black, a warm brown-black
enum class DarkBackground { Graphite, Ink, Moka }

// Coral is the app's colour until now
enum class AccentColor { Coral, Blue, Green, Violet, Gold }

// System follows the device's language
enum class AppLanguage { System, French, English, Spanish, Portuguese, Russian, Turkish, Chinese }

// Three distinct, readable monospace fonts for the raw editor
enum class EditorFont(val wireValue: String, val displayName: String, val shortLabel: String) {
    Mono("Mono", "JetBrains Mono", "JetBrains"),
    IbmPlexMono("IbmPlexMono", "IBM Plex Mono", "IBM Plex"),
    PtMono("PtMono", "PT Mono", "PT Mono");

    companion object {
        fun fromWire(raw: String?): EditorFont = when (raw) {
            "IbmPlexMono" -> IbmPlexMono
            "PtMono" -> PtMono
            else -> Mono // "Mono", legacy "Inter", null, or unknown safely fall back to JetBrains Mono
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
