package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.NoteeKey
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
    fun macOsKeepsItsKeysInAPrivateFile() {
        assertIs<MacFileNoteeKeyStore>(desktopNoteeKeyStore("Mac OS X", hasSecretTool = false))
    }

    @Test
    fun linuxKeepsItsKeysWithSecretToolAndEncryptedFileFallback() {
        val withTool = assertIs<SecretToolNoteeKeyStore>(desktopNoteeKeyStore("Linux", hasSecretTool = true))
        assertIs<LinuxFileNoteeKeyStore>(withTool.fallback)
        assertIs<LinuxFileNoteeKeyStore>(desktopNoteeKeyStore("Linux", hasSecretTool = false))
    }

    @Test
    fun linuxFileKeyStoreRoundTripsEncryptedAndSecretToolFallsBackOnError() {
        val store = LinuxFileNoteeKeyStore(
            service = "com.melanoxy.noteelus.test",
            protector = LinuxDeviceProtector { "0123456789abcdef0123456789abcdef" },
            folder = { folder },
        )
        assertTrue(store.save("github", NoteeKey("api.github.com", "ghp_linux_secret")))
        assertEquals("ghp_linux_secret", store.keyOf("github")?.secret)
        assertFalse(store.file.readBytes().toString(Charsets.ISO_8859_1).contains("ghp_linux_secret"))

        val failingRunner = object : CommandRunner {
            override fun run(command: List<String>, input: String) = CommandResult(-1, "", "no secret service")
        }
        val wrapped = SecretToolNoteeKeyStore(
            runner = failingRunner,
            service = "com.melanoxy.noteelus.test",
            fallback = store,
        )
        assertTrue(wrapped.save("openai", NoteeKey("api.openai.com", "sk_test_123")))
        assertEquals("sk_test_123", wrapped.keyOf("openai")?.secret)
        assertEquals(listOf("github", "openai"), wrapped.keys().map { it.name })
        wrapped.delete("openai")
        assertNull(wrapped.keyOf("openai"))
    }

    // The Drive sign-in's store must reach the keychain under its own service, never the api keys'
    @Test
    fun theServiceGivenReachesTheKeychainStore() {
        assertEquals("com.melanoxy.noteelus.drive", (desktopNoteeKeyStore("Mac OS X", false, "com.melanoxy.noteelus.drive") as MacFileNoteeKeyStore).service)
        assertEquals("com.melanoxy.noteelus.drive", (desktopNoteeKeyStore("Linux", true, "com.melanoxy.noteelus.drive") as SecretToolNoteeKeyStore).service)
        assertEquals("com.melanoxy.noteelus.drive", (desktopNoteeKeyStore("Linux", false, "com.melanoxy.noteelus.drive") as LinuxFileNoteeKeyStore).service)
        assertEquals(NOTEE_KEYS_SERVICE, (desktopNoteeKeyStore("Mac OS X", hasSecretTool = false) as MacFileNoteeKeyStore).service)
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
