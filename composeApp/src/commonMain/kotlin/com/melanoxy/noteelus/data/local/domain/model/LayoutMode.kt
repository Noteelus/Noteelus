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

// The window a mode is shown in, named by the mode that holds it. Avancé and the pane alone are one
// window: the pane alone is Avancé with its editor hidden, and the window stays as the user has it
// when one becomes the other (the owner, 14 November: « ça ne respecte pas la size de l'app avant
// l'appui »). It is kept under Avancé. Minimal, the compact layout, keeps a window of its own
val LayoutMode.windowKey: LayoutMode get() = if (this == LayoutMode.Rendered) LayoutMode.Advanced else this

// Where the window was, in its own units (dp, the screen's points)
data class WindowBounds(val x: Int, val y: Int, val width: Int, val height: Int)

// The split's share of the editor when nothing was kept
const val DEFAULT_SPLIT_POSITION = 0.8f

// What the desktop window keeps of its layout besides the mode: Avancé's split and panels, and the
// windows: one for Avancé and the pane alone, kept under Avancé, and Minimal's. Kept as one line of
// text, since that needs no new column
data class DesktopLayout(
    val splitPosition: Float = DEFAULT_SPLIT_POSITION,
    val isExplorerOpen: Boolean = false,
    val isPaneFolded: Boolean = false,
    val windows: Map<LayoutMode, WindowBounds> = emptyMap(),
) {
    fun encode(): String = buildList {
        add("split=${(splitPosition * 1000).roundToInt()}")
        add("explorer=${if (isExplorerOpen) 1 else 0}")
        add("folded=${if (isPaneFolded) 1 else 0}")
        windows.entries.sortedBy { it.key.stored }.forEach { (mode, bounds) ->
            add("window${mode.stored}=${bounds.x},${bounds.y},${bounds.width},${bounds.height}")
        }
    }.joinToString(";")

    // The windows as the app holds them: one for Avancé and the pane alone, under Avancé, and Minimal's.
    // A line written when each mode had its window can hold two for those two: the mode the app opens
    // in decides which is the one (the pane alone's if it opens there, else Avancé's), and the other's
    // numbers are dropped. Opening in Minimal, Avancé's is the one, since Minimal goes back to Avancé
    fun withOneWindowForAvanceAndThePane(openingIn: LayoutMode): DesktopLayout {
        val shared = if (openingIn == LayoutMode.Rendered) windows[LayoutMode.Rendered] ?: windows[LayoutMode.Advanced]
        else windows[LayoutMode.Advanced] ?: windows[LayoutMode.Rendered]
        val one = windows.filterKeys { it == LayoutMode.Minimal } +
            listOfNotNull(shared?.let { LayoutMode.Advanced to it })
        return if (one == windows) this else copy(windows = one)
    }

    companion object {
        // Anything missing or unreadable is left at its default: the line is never a reason not to open
        fun decode(text: String?): DesktopLayout {
            val values = text.orEmpty().split(";").mapNotNull { part ->
                part.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() }
            }.toMap()
            val windows = LayoutMode.entries.mapNotNull { mode ->
                val numbers = values["window${mode.stored}"]?.split(",")?.map { it.trim().toIntOrNull() }
                if (numbers == null || numbers.size != 4 || numbers.any { it == null }) null
                else mode to WindowBounds(numbers[0]!!, numbers[1]!!, numbers[2]!!, numbers[3]!!)
            }.toMap()
            return DesktopLayout(
                splitPosition = values["split"]?.toIntOrNull()?.let { it / 1000f }?.takeIf { it in SPLIT_RANGE }
                    ?: DEFAULT_SPLIT_POSITION,
                isExplorerOpen = values["explorer"] == "1",
                isPaneFolded = values["folded"] == "1",
                windows = windows,
            )
        }

        // A split at either end would leave a pane of nothing to drag back
        val SPLIT_RANGE = 0.05f..0.95f
    }
}
