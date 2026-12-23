package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.notee.NoteeKey
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The Mac's keys in a private file. Every test keeps its file in a temporary folder under a
// made-up hardware id: never the app's data folder
class MacFileNoteeKeyStoreTest {

    private val folder = Files.createTempDirectory("noteelus-mac-keys").toFile()
    private val service = "com.melanoxy.noteelus.test"

    @AfterTest
    fun deleteFolder() {
        folder.deleteRecursively()
    }

    private fun store(deviceId: String? = "DEVICE-1") = MacFileNoteeKeyStore(service, MacDeviceProtector { deviceId }) { folder }

    @Test
    fun aKeyKeptIsReadBackListedAndDeleted() {
        val store = store()
        assertNull(store.keyOf("github"))
        assertTrue(store.save("GitHub", NoteeKey("api.github.com", "ghp_secret")))
        // Another store on the same file, as the app's next launch
        val next = store()
        assertEquals("ghp_secret", next.keyOf("github")?.secret)
        assertEquals(listOf(NoteeKeyInfo("github", "api.github.com")), next.keys())
        next.delete("github")
        assertNull(store().keyOf("github"))
        assertFalse(store.file.exists(), "the last key gone, the file goes too")
    }

    @Test
    fun theFileHoldsNeitherTheSecretNorTheHost() {
        val store = store()
        assertTrue(store.save("drive", NoteeKey("someone@example.org", "1//refresh-token-value")))
        val text = store.file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("refresh-token-value" in text)
        assertFalse("someone@example.org" in text)
        assertFalse(service in text)
    }

    @Test
    fun theFileIsItsOwnersAlone() {
        val store = store()
        assertTrue(store.save("drive", NoteeKey("someone@example.org", "secret")))
        assertTrue(store.save("other", NoteeKey("example.org", "secret 2"))) // written a second time over the first
        val permissions = runCatching { Files.getPosixFilePermissions(store.file.toPath()) }.getOrNull() ?: return // not a POSIX disk
        assertEquals(setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE), permissions)
        assertFalse(java.io.File(folder, store.file.name + ".new").exists())
    }

    @Test
    fun anotherMacReadsNoKeyAndWritesNothingOverThem() {
        assertTrue(store().save("drive", NoteeKey("someone@example.org", "secret")))
        val before = store().file.readBytes()
        val elsewhere = store("DEVICE-2")
        assertNull(elsewhere.keyOf("drive"))
        assertEquals(emptyList(), elsewhere.keys())
        assertFalse(elsewhere.save("drive", NoteeKey("other@example.org", "other")), "a file that cannot be read back is never written over")
        elsewhere.delete("drive")
        assertContentEquals(before, store().file.readBytes())
        assertEquals("secret", store().keyOf("drive")?.secret)
    }

    @Test
    fun withoutAHardwareIdNothingIsKept() {
        val store = store(deviceId = null)
        assertFalse(store.save("drive", NoteeKey("someone@example.org", "secret")))
        assertNull(store.keyOf("drive"))
        assertFalse(store.file.exists())
        assertFalse(store(deviceId = " ").save("drive", NoteeKey("someone@example.org", "secret")))
    }

    @Test
    fun aChangedByteHoldsNoKey() {
        val store = store()
        assertTrue(store.save("drive", NoteeKey("someone@example.org", "secret")))
        val bytes = store.file.readBytes()
        for (index in listOf(0, 5, bytes.size / 2, bytes.size - 1)) {
            store.file.writeBytes(bytes.copyOf().also { it[index] = (it[index] + 1).toByte() })
            assertNull(store().keyOf("drive"), "byte $index changed")
        }
        store.file.writeBytes(bytes.copyOf(8))
        assertNull(store().keyOf("drive"))
    }

    @Test
    fun theSameKeysAreNeverWrittenAsTheSameBytes() {
        val protector = MacDeviceProtector { "DEVICE-1" }
        val plain = "the same text".encodeToByteArray()
        val first = protector.protect(plain)!!
        val second = protector.protect(plain)!!
        assertFalse(first.contentEquals(second), "a fresh nonce each time")
        assertContentEquals(plain, protector.unprotect(first))
        assertContentEquals(plain, protector.unprotect(second))
        // Another user's name on the same Mac makes another key
        assertNull(MacDeviceProtector { "DEVICE-2" }.unprotect(first))
    }

    @Test
    fun theHardwareIdIsReadFromWhatIoregPrints() {
        val printed = """
            +-o J493AP  <class IOPlatformExpertDevice, id 0x100000116, registered, matched, active, busy 0 (9 ms), retain 40>
                {
                  "IOPlatformSerialNumber" = "XXXXXXXXXX"
                  "IOPlatformUUID" = "1A2B3C4D-0000-1111-2222-333344445555"
                  "manufacturer" = <"Apple Inc.">
                }
        """.trimIndent()
        assertEquals("1A2B3C4D-0000-1111-2222-333344445555", macDeviceIdOf(printed))
        assertNull(macDeviceIdOf("nothing of the kind"))
        assertEquals("1A2B3C4D-0000-1111-2222-333344445555", macDeviceId { _, _ -> CommandResult(0, printed, "") })
        assertNull(macDeviceId { _, _ -> CommandResult(1, printed, "") }, "a program that failed gives no id")
        assertNull(macDeviceId { _, _ -> CommandResult(-1, "", "") })
    }
}
