package com.melanoxy.noteelus.data.local.domain.model

import kotlin.math.roundToInt

// The desktop window's three layouts: the editor alone (Minimal), the explorer's bar, the editor and
// the pane side by side (Avancé), the rendered pane alone filling the window (Rendu). The window
// opens in the one it was left in. The numbers are what the preferences keep: 0 and 1 are what the
// setting « Ouverture d'une note » kept for Avancé and Minimal, so an installation keeps its choice
enum class LayoutMode(val stored: Int) {
    Advanced(0),
    Minimal(1),
    Rendered(2);

    companion object {
        // A new installation opens on the rendered pane alone (the owner, 12 November)
        val Default = Rendered

        fun ofStored(stored: Int): LayoutMode = entries.firstOrNull { it.stored == stored } ?: Default
    }
}

// Where the window was, in its own units (dp, the screen's points)
data class WindowBounds(val x: Int, val y: Int, val width: Int, val height: Int)

// The split's share of the editor when nothing was kept
const val DEFAULT_SPLIT_POSITION = 0.8f

// What the desktop window keeps of its layout besides the mode: Avancé's split and panels, and the
// window. The app has one window, whatever the layout: the size and place the user gave it are what
// the three layouts have, and what the next launch opens with (the owner, 14 November: « l'utilisateur
// règle qu'une taille d'app »). Kept as one line of text, since that needs no new column
data class DesktopLayout(
    val splitPosition: Float = DEFAULT_SPLIT_POSITION,
    val isExplorerOpen: Boolean = false,
    val isPaneFolded: Boolean = false,
    val window: WindowBounds? = null,
    val isEditorFolded: Boolean = false,
) {
    fun encode(): String = buildList {
        add("split=${(splitPosition * 1000).roundToInt()}")
        // The left explorer panel state is never persisted across launches; it always opens collapsed
        add("explorer=0")
        add("folded=${if (isPaneFolded) 1 else 0}")
        if (isEditorFolded && !isPaneFolded) add("editorFolded=1")
        window?.let { add("$WINDOW_KEY=${it.x},${it.y},${it.width},${it.height}") }
    }.joinToString(";")

    companion object {
        // The line's name for the window: Avancé's, when each layout had a window of its own
        const val WINDOW_KEY = "window0"

        // Anything missing or unreadable is left at its default: the line is never a reason not to open.
        // A line written when each layout had its window can hold up to three (window0 Avancé's, window1
        // Minimal's, window2 the pane alone's): the layout the app opens in decides which numbers are the
        // window, else the first there is (Avancé's, the pane alone's, Minimal's). The others are dropped,
        // and the next write holds the one window
        fun decode(text: String?, openingIn: LayoutMode): DesktopLayout {
            val values = text.orEmpty().split(";").mapNotNull { part ->
                part.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() }
            }.toMap()
            fun windowOf(mode: LayoutMode): WindowBounds? {
                val numbers = values["window${mode.stored}"]?.split(",")?.map { it.trim().toIntOrNull() }
                return if (numbers == null || numbers.size != 4 || numbers.any { it == null }) null
                else WindowBounds(numbers[0]!!, numbers[1]!!, numbers[2]!!, numbers[3]!!)
            }
            return DesktopLayout(
                splitPosition = values["split"]?.toIntOrNull()?.let { it / 1000f }?.takeIf { it in SPLIT_RANGE }
                    ?: DEFAULT_SPLIT_POSITION,
                isExplorerOpen = false,
                isPaneFolded = values["folded"] == "1",
                window = listOf(openingIn, LayoutMode.Advanced, LayoutMode.Rendered, LayoutMode.Minimal)
                    .firstNotNullOfOrNull(::windowOf),
                isEditorFolded = values["editorFolded"] == "1" && values["folded"] != "1",
            )
        }

        // A split at either end would leave a pane of nothing to drag back
        val SPLIT_RANGE = 0.05f..0.95f
    }
}
