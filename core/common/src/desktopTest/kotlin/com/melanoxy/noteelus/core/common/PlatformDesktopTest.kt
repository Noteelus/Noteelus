package com.melanoxy.noteelus.core.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class PlatformDesktopTest {

    @Test
    fun getPlatformReturnsCachedInstance() {
        val first = getPlatform()
        val second = getPlatform()
        assertSame(first, second)
    }

    @Test
    fun macPlatformSetsAppleBrandWithoutCallingWindowsProvider() {
        var providerCalled = false
        val platform = buildDesktopPlatform(
            javaVersion = "21.0.2",
            osName = "Mac OS X",
            osVersion = "15.1",
            osArch = "aarch64",
            windowsManufacturerProvider = {
                providerCalled = true
                "ShouldNotBeUsed"
            },
        )

        assertFalse(providerCalled)
        assertEquals("Java 21.0.2", platform.name)
        assertEquals(PlatformCategory.DESKTOP, platform.platformCategory)
        assertEquals(PlatformOs.MAC, platform.platformOs)
        assertEquals("15.1", platform.osVersion)
        assertEquals("aarch64", platform.model)
        assertEquals("Apple", platform.brand)
    }

    @Test
    fun windowsPlatformReadsAndTrimsManufacturer() {
        val platform = buildDesktopPlatform(
            javaVersion = "21.0.2",
            osName = "Windows 11",
            osVersion = "10.0",
            osArch = "amd64",
            windowsManufacturerProvider = { "  Apple Inc.  " },
        )

        assertEquals("Java 21.0.2", platform.name)
        assertEquals(PlatformCategory.DESKTOP, platform.platformCategory)
        assertEquals(PlatformOs.WINDOWS, platform.platformOs)
        assertEquals("10.0", platform.osVersion)
        assertEquals("amd64", platform.model)
        assertEquals("Apple Inc.", platform.brand)
    }

    @Test
    fun windowsPlatformFallsBackToUnknownOnMissingOrFailingRegistry() {
        val providers: List<() -> String?> = listOf(
            { null },
            { "   " },
            { throw RuntimeException("Registry read failed") },
            { throw UnsatisfiedLinkError("advapi32 unavailable") },
        )

        for (provider in providers) {
            val platform = buildDesktopPlatform(
                osName = "Windows 11",
                windowsManufacturerProvider = provider,
            )
            assertEquals(PlatformOs.WINDOWS, platform.platformOs)
            assertEquals("Unknown", platform.brand)
        }
    }

    @Test
    fun otherOsFallsBackToUnknownWithoutCallingWindowsProvider() {
        var providerCalled = false
        val platform = buildDesktopPlatform(
            osName = "Linux",
            windowsManufacturerProvider = {
                providerCalled = true
                "ShouldNotBeUsed"
            },
        )

        assertFalse(providerCalled)
        assertEquals("Unknown", platform.brand)
    }
}
