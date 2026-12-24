package com.melanoxy.noteelus.core.common.window

import com.melanoxy.noteelus.core.common.InMemoryDeviceSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class TabletSettingsTest {

    private val store = InMemoryDeviceSettings()
    private val settings = TabletSettings(store)

    @Test
    fun theDefaults() {
        assertEquals(TabletModePreference.Auto, settings.mode.value)
        assertEquals(TabletView.Both, settings.view(isLandscape = true))
        assertEquals(TabletView.Rendered, settings.view(isLandscape = false))
        assertEquals(0.5f, settings.split(isLandscape = true))
        assertEquals(0.5f, settings.split(isLandscape = false))
    }

    @Test
    fun eachOrientationKeepsItsOwnViewAndSplit() {
        settings.setView(isLandscape = true, view = TabletView.Editor)
        settings.setView(isLandscape = false, view = TabletView.Both)
        settings.setSplit(isLandscape = true, fraction = 0.3f)
        settings.setSplit(isLandscape = false, fraction = 0.7f)

        assertEquals(TabletView.Editor, settings.view(isLandscape = true))
        assertEquals(TabletView.Both, settings.view(isLandscape = false))
        assertEquals(0.3f, settings.split(isLandscape = true))
        assertEquals(0.7f, settings.split(isLandscape = false))
    }

    @Test
    fun theSplitStaysWithinItsBounds() {
        settings.setSplit(isLandscape = true, fraction = 0f)
        settings.setSplit(isLandscape = false, fraction = 1f)
        assertEquals(0.2f, settings.split(isLandscape = true))
        assertEquals(0.8f, settings.split(isLandscape = false))
    }

    @Test
    fun anUnknownStoredIdFallsBack() {
        store.setInt(TabletSettings.KEY_MODE, 42)
        store.setInt(TabletSettings.KEY_VIEW_LANDSCAPE, 42)
        store.setInt(TabletSettings.KEY_VIEW_PORTRAIT, -1)

        val read = TabletSettings(store)
        assertEquals(TabletModePreference.Auto, read.mode.value)
        assertEquals(TabletView.Both, read.view(isLandscape = true))
        assertEquals(TabletView.Rendered, read.view(isLandscape = false))
    }

    @Test
    fun theModeIsEmittedAndReadBack() {
        val mode = settings.mode
        settings.setMode(TabletModePreference.Phone)
        settings.setView(isLandscape = false, view = TabletView.Editor)
        settings.setSplit(isLandscape = false, fraction = 0.6f)
        assertEquals(TabletModePreference.Phone, mode.value)

        val read = TabletSettings(store)
        assertEquals(TabletModePreference.Phone, read.mode.value)
        assertEquals(TabletView.Editor, read.view(isLandscape = false))
        assertEquals(0.6f, read.split(isLandscape = false))
    }
}
