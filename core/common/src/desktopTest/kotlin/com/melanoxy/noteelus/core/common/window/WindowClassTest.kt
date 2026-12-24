package com.melanoxy.noteelus.core.common.window

import kotlin.test.Test
import kotlin.test.assertEquals

class WindowClassTest {

    // A window of an Android or iOS app
    private fun touch(width: Float, height: Float, preference: TabletModePreference = TabletModePreference.Auto) =
        windowClassOf(width, height, followsTheWindow = true, isDesktopCategory = false, preference = preference)

    private val sizes = listOf(0f to 0f, 375f to 834f, 1194f to 834f, 3000f to 2000f)

    @Test
    fun theDesktopIsAlwaysDesktop() {
        for ((width, height) in sizes) for (preference in TabletModePreference.entries) {
            assertEquals(
                WindowClass.Desktop,
                windowClassOf(width, height, followsTheWindow = false, isDesktopCategory = true, preference = preference),
            )
        }
    }

    @Test
    fun whatDoesNotFollowTheWindowIsCompact() {
        for ((width, height) in sizes) for (preference in TabletModePreference.entries) {
            assertEquals(
                WindowClass.Compact,
                windowClassOf(width, height, followsTheWindow = false, isDesktopCategory = false, preference = preference),
            )
        }
    }

    @Test
    fun theBreakpoints() {
        assertEquals(WindowClass.Compact, touch(599.9f, 900f))
        assertEquals(WindowClass.Tablet, touch(600f, 540f))
        assertEquals(WindowClass.Compact, touch(600f, 539f))
    }

    @Test
    fun thePreferenceForcesAClassButNeverTwoPanesWhereTheyDoNotFit() {
        assertEquals(WindowClass.Tablet, touch(600f, 300f, TabletModePreference.Tablet))
        assertEquals(WindowClass.Compact, touch(599f, 900f, TabletModePreference.Tablet))
        assertEquals(WindowClass.Compact, touch(1200f, 800f, TabletModePreference.Phone))
    }

    @Test
    fun realWindows() {
        // An iPad, whole, both ways round, and the small one
        assertEquals(WindowClass.Tablet, touch(1194f, 834f))
        assertEquals(WindowClass.Tablet, touch(834f, 1194f))
        assertEquals(WindowClass.Tablet, touch(744f, 1133f))
        // A 7 inch Android tablet on its side
        assertEquals(WindowClass.Tablet, touch(960f, 600f))
        // Split View, then a phone upright and on its side
        assertEquals(WindowClass.Compact, touch(507f, 834f))
        assertEquals(WindowClass.Compact, touch(375f, 834f))
        assertEquals(WindowClass.Compact, touch(932f, 430f))
        // The same on its side at Android's smallest display size
        assertEquals(WindowClass.Compact, touch(1080f, 484f))
    }
}
