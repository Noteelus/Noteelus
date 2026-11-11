package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.notee.NoteeKey
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class DesktopNoteeKeyStoreTest {

    private val folder = createTempDirectory().toFile()

    @AfterTest
    fun deleteFolder() {
        folder.deleteRecursively()
    }

    @Test
    fun macOsKeepsItsKeysInTheLoginKeychain() {
        assertIs<MacKeychainNoteeKeyStore>(desktopNoteeKeyStore("Mac OS X", hasSecretTool = false))
    }

    @Test
    fun linuxKeepsItsKeysWithSecretToolWhenItIsThere() {
        assertIs<SecretToolNoteeKeyStore>(desktopNoteeKeyStore("Linux", hasSecretTool = true))
        assertSame(NoNoteeKeyStore, desktopNoteeKeyStore("Linux", hasSecretTool = false))
    }

    // The Drive sign-in's store must reach the keychain under its own service, never the api keys'
    @Test
    fun theServiceGivenReachesTheKeychainStore() {
        assertEquals("com.melanoxy.noteelus.drive", (desktopNoteeKeyStore("Mac OS X", false, "com.melanoxy.noteelus.drive") as MacKeychainNoteeKeyStore).service)
        assertEquals("com.melanoxy.noteelus.drive", (desktopNoteeKeyStore("Linux", true, "com.melanoxy.noteelus.drive") as SecretToolNoteeKeyStore).service)
        assertEquals(NOTEE_KEYS_SERVICE, (desktopNoteeKeyStore("Mac OS X", hasSecretTool = false) as MacKeychainNoteeKeyStore).service)
        assertEquals("com.melanoxy.noteelus.drive", (desktopNoteeKeyStore("Windows 11", false, "com.melanoxy.noteelus.drive") as WindowsNoteeKeyStore).service)
        assertEquals(NOTEE_KEYS_SERVICE, (desktopNoteeKeyStore("Windows 11", hasSecretTool = false) as WindowsNoteeKeyStore).service)
    }

    @Test
    fun windowsKeepsItsKeysWithItsDataProtection() {
        assertIs<WindowsNoteeKeyStore>(desktopNoteeKeyStore("Windows 11", hasSecretTool = false))
    }

    @Test
    fun theOthersKeepNoKey() {
        assertSame(NoNoteeKeyStore, desktopNoteeKeyStore("FreeBSD", hasSecretTool = true))
    }

    // Off a Mac the frameworks cannot be loaded: the store of a Mac still throws nothing
    @Test
    fun theKeychainStoreThrowsNothingWhenTheFrameworksCannotBeLoaded() {
        if (System.getProperty("os.name").lowercase().contains("mac")) return
        val store = MacKeychainNoteeKeyStore("com.melanoxy.noteelus.test") // never the app's service
        repeat(2) { // the second time, the Keychain object has failed to start
            assertNull(store.keyOf("github"))
            assertEquals(emptyList(), store.keys())
            assertFalse(store.save("github", NoteeKey("api.github.com", "ghp_secret")))
            store.delete("github")
        }
    }

    @Test
    fun noKeyStoreKeepsNoKey() {
        assertFalse(NoNoteeKeyStore.save("github", NoteeKey("api.github.com", "s")))
        assertNull(NoNoteeKeyStore.keyOf("github"))
    }

    @Test
    fun aCommandIsOnThePathWhenOneOfItsFoldersHoldsItAsAProgram() {
        val program = File(folder, "secret-tool").apply { writeText("#!/bin/sh\n") }
        val path = listOf("/no/such/folder", folder.path).joinToString(File.pathSeparator)
        program.setExecutable(false)
        assertFalse(isOnThePath("secret-tool", path))
        program.setExecutable(true)
        assertTrue(isOnThePath("secret-tool", path))
        assertFalse(isOnThePath("secret-tool", "/no/such/folder"))
        assertFalse(isOnThePath("secret-tool", null))
    }

    // The real runner, on the commands every Linux has: what it is given goes to standard input
    @Test
    fun theInputOfACommandGoesToItsStandardInput() {
        val result = ProcessCommandRunner().run(listOf("cat"), "ghp_secret\nwith a line break é")
        assertEquals(0, result.exitCode)
        assertEquals("ghp_secret\nwith a line break é", result.output)
    }

    @Test
    fun aCommandGivesItsExitCodeAndItsTwoOutputsApart() {
        val result = ProcessCommandRunner().run(listOf("sh", "-c", "echo out; echo err >&2; exit 3"), "")
        assertEquals(3, result.exitCode)
        assertEquals("out\n", result.output)
        assertEquals("err\n", result.errors)
    }

    @Test
    fun aCommandThatCannotRunFails() {
        assertEquals(-1, ProcessCommandRunner().run(listOf(File(folder, "no-such-command").path), "").exitCode)
    }

    // A keyring that waits to be unlocked cannot hold the app
    @Test
    fun aCommandThatTakesTooLongIsStopped() {
        val time = measureTime {
            assertEquals(-1, ProcessCommandRunner(timeout = 1.seconds).run(listOf("sleep", "20"), "").exitCode)
        }
        assertTrue(time < 10.seconds, "$time")
    }
}
