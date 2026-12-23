package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.common.appDataDirectory
import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.core.common.resolveAppDataDirectory
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppDataDirectoryTest {

    private val originalOverride = appDataDirectoryOverride
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun tearDown() {
        appDataDirectoryOverride = originalOverride
        tempDirs.forEach { it.deleteRecursively() }
    }

    private fun newTempDir(): File =
        Files.createTempDirectory("appdata-test").toFile().also { tempDirs += it }

    @Test
    fun windowsResolutionCallsHideCallbackOnceAndUsesAppData() {
        val root = newTempDir()
        var hideCount = 0
        var hiddenDir: File? = null

        val resolved = resolveAppDataDirectory(
            osName = "Windows 11",
            appDataEnv = root.absolutePath,
            userHome = root.absolutePath,
            hideOnWindows = { dir ->
                hideCount++
                hiddenDir = dir
            },
        )

        assertEquals(File(root, "Noteelus").absolutePath, resolved.absolutePath)
        assertTrue(resolved.isDirectory)
        assertEquals(1, hideCount)
        assertEquals(resolved.absolutePath, hiddenDir?.absolutePath)
    }

    @Test
    fun macAndLinuxResolutionNeverCallsWindowsHideCallback() {
        val root = newTempDir()
        var hideCount = 0

        val macResolved = resolveAppDataDirectory(
            osName = "Mac OS X",
            appDataEnv = null,
            userHome = root.absolutePath,
            hideOnWindows = { hideCount++ },
        )
        val linuxResolved = resolveAppDataDirectory(
            osName = "Linux",
            appDataEnv = null,
            userHome = root.absolutePath,
            hideOnWindows = { hideCount++ },
        )

        assertFalse(hideCount > 0)
        assertEquals(File(root, "Library/Application Support/Noteelus").absolutePath, macResolved.absolutePath)
        assertEquals(File(root, ".local/share/Noteelus").absolutePath, linuxResolved.absolutePath)
    }

    @Test
    fun appDataDirectoryRespectsOverride() {
        val overrideDir = File(newTempDir(), "custom-data")
        appDataDirectoryOverride = overrideDir

        val resolved = appDataDirectory()
        assertEquals(overrideDir.absolutePath, resolved.absolutePath)
        assertTrue(resolved.isDirectory)
    }
}
