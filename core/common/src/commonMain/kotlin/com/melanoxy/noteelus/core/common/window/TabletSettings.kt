package com.melanoxy.noteelus.core.common.window

import com.melanoxy.noteelus.core.common.DeviceSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// What this device remembers of Tablet mode, kept in DeviceSettings and never in the database:
// the mode asked for in Réglages, for each orientation the view the owner left and where the
// handle between the two panes was, and whether the drawer's panel stands beside the panes
class TabletSettings(private val settings: DeviceSettings) {
    private val modeFlow = MutableStateFlow(TabletModePreference.ofId(settings.int(KEY_MODE)))
    val mode: StateFlow<TabletModePreference> = modeFlow.asStateFlow()

    fun setMode(mode: TabletModePreference) {
        settings.setInt(KEY_MODE, mode.id)
        modeFlow.value = mode
    }

    // A wide window opens on both panes, a tall one on the rendered note: the look the owner chose
    fun view(isLandscape: Boolean): TabletView =
        TabletView.ofId(settings.int(viewKey(isLandscape)))
            ?: if (isLandscape) TabletView.Both else TabletView.Rendered

    fun setView(isLandscape: Boolean, view: TabletView) {
        settings.setInt(viewKey(isLandscape), view.id)
    }

    // The share of the width the rendered note takes when both panes show
    fun split(isLandscape: Boolean): Float =
        ((settings.int(splitKey(isLandscape)) ?: DEFAULT_SPLIT_PER_MILLE) / 1000f).coerceIn(MIN_SPLIT, MAX_SPLIT)

    fun setSplit(isLandscape: Boolean, fraction: Float) {
        settings.setInt(splitKey(isLandscape), (fraction.coerceIn(MIN_SPLIT, MAX_SPLIT) * 1000f).roundToInt())
    }

    // In a window wide enough for the three, the drawer's panel stands beside the two panes:
    // closed until the owner opens it, then as he left it
    fun isPanelDocked(): Boolean = settings.boolean(KEY_PANEL_DOCKED) == true

    fun setPanelDocked(docked: Boolean) {
        settings.setBoolean(KEY_PANEL_DOCKED, docked)
    }

    private fun viewKey(isLandscape: Boolean) = if (isLandscape) KEY_VIEW_LANDSCAPE else KEY_VIEW_PORTRAIT
    private fun splitKey(isLandscape: Boolean) = if (isLandscape) KEY_SPLIT_LANDSCAPE else KEY_SPLIT_PORTRAIT

    companion object {
        const val KEY_MODE = "tablet_mode"
        const val KEY_VIEW_LANDSCAPE = "tablet_view_landscape"
        const val KEY_VIEW_PORTRAIT = "tablet_view_portrait"
        const val KEY_SPLIT_LANDSCAPE = "tablet_split_landscape"
        const val KEY_SPLIT_PORTRAIT = "tablet_split_portrait"
        const val KEY_PANEL_DOCKED = "tablet_panel_docked"
        const val MIN_SPLIT = 0.2f
        const val MAX_SPLIT = 0.8f
        private const val DEFAULT_SPLIT_PER_MILLE = 500
    }
}
