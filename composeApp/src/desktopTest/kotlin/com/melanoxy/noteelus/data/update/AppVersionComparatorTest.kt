package com.melanoxy.noteelus.data.update

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppVersionComparatorTest {

    @Test
    fun parsesStandardAndPrefixedVersions() {
        assertEquals(SemVer(1, 0, 70), parseSemVer("1.0.70"))
        assertEquals(SemVer(1, 0, 71), parseSemVer(" v1.0.71 "))
        assertEquals(SemVer(2, 1, 0), parseSemVer("V2.1"))
        assertEquals(SemVer(1, 2, 3, "beta.1"), parseSemVer("1.2.3-beta.1+42"))
    }

    @Test
    fun rejectsMalformedVersions() {
        assertNull(parseSemVer(""))
        assertNull(parseSemVer("1"))
        assertNull(parseSemVer("1.2.3.4"))
        assertNull(parseSemVer("1.a.3"))
        assertNull(parseSemVer("-1.0.0"))
        assertNull(parseSemVer("1.0.0-"))
    }

    @Test
    fun comparesNumericSegmentsNotStrings() {
        assertTrue(isNewerVersion("1.0.71", "1.0.70"))
        assertTrue(isNewerVersion("1.0.10", "1.0.9"))
        assertTrue(isNewerVersion("v1.1.0", "1.0.99"))
        assertTrue(isNewerVersion("2.0.0", "1.9.99"))
        assertFalse(isNewerVersion("1.0.70", "1.0.70"))
        assertFalse(isNewerVersion("1.0.69", "1.0.70"))
        assertFalse(isNewerVersion("bad", "1.0.70"))
    }

    @Test
    fun comparesPreReleaseBelowRelease() {
        assertTrue(isNewerVersion("1.0.71", "1.0.71-beta.1"))
        assertFalse(isNewerVersion("1.0.71-beta.1", "1.0.71"))
        assertTrue(isNewerVersion("1.0.71-beta.2", "1.0.71-beta.1"))
        assertTrue(isNewerVersion("1.0.71-rc.1", "1.0.71-beta.9"))
    }
}
