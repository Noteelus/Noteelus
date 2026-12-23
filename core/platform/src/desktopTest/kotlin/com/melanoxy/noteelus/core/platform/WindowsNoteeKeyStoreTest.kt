package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.NoteeKey
import java.io.File
import kotlin.io.encoding.Base64
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WindowsNoteeKeyStoreTest {

    private val folder = createTempDirectory().toFile()

    @AfterTest
    fun deleteFolder() {
        folder.deleteRecursively()
    }

    // A protector that changes every byte, as DPAPI does, and that only reads back what it made: the
    // bytes of another user of the same system, or of another disk, are refused
    private class FakeProtector(private val user: Byte = 0x5A) : DataProtector {
        var refuses = false
        override fun protect(plain: ByteArray): ByteArray? =
            if (refuses) null else byteArrayOf(user) + plain.map { (it.toInt() xor user.toInt()).toByte() }
        override fun unprotect(data: ByteArray): ByteArray? =
            if (refuses || data.firstOrNull() != user) null
            else data.drop(1).map { (it.toInt() xor user.toInt()).toByte() }.toByteArray()
    }

    private val protector = FakeProtector()
    private fun store(service: String = NOTEE_KEYS_SERVICE, protector: DataProtector = this.protector) =
        WindowsNoteeKeyStore(service, protector) { folder }

    @Test
    fun aKeyIsReadBackAfterARestart() {
        assertTrue(store().save("GitHub", NoteeKey("api.github.com", "ghp_secret é")))
        assertTrue(store().save("weather", NoteeKey("api.weather.com", "w")))
        val again = store()
        assertEquals("api.github.com" to "ghp_secret é", again.keyOf("github")?.let { it.host to it.secret })
        assertEquals("ghp_secret é", again.keyOf("GITHUB")?.secret)
        assertEquals(listOf(NoteeKeyInfo("github", "api.github.com"), NoteeKeyInfo("weather", "api.weather.com")), again.keys())
    }

    // The Drive sign-in keeps an empty secret once Google refused its token
    @Test
    fun anEmptySecretIsKeptAsSuch() {
        assertTrue(store().save("google", NoteeKey("me@example.com", "")))
        assertEquals("me@example.com" to "", store().keyOf("google")?.let { it.host to it.secret })
    }

    @Test
    fun aSaveReplacesTheKeyOfTheNameAndTheLastDeleteRemovesTheFile() {
        val store = store()
        assertNull(store.keyOf("github"))
        assertFalse(store.file.exists())
        store.save("github", NoteeKey("api.github.com", "old"))
        store.save("GITHUB", NoteeKey("github.example.com", "new"))
        assertEquals(listOf(NoteeKeyInfo("github", "github.example.com")), store.keys())
        store.delete("nobody")
        store.delete("GitHub")
        assertNull(store.keyOf("github"))
        assertFalse(store.file.exists())
        assertEquals(emptyList(), folder.list().orEmpty().toList())
    }

    @Test
    fun theFileHoldsNothingReadable() {
        store().save("github", NoteeKey("api.github.com", "ghp_secret"))
        val bytes = store().file.readBytes()
        val text = bytes.decodeToString()
        listOf("ghp_secret", "api.github.com", "github", NOTEE_KEYS_SERVICE).forEach { readable ->
            assertFalse(readable in text, readable)
            assertFalse(Base64.encode(readable.encodeToByteArray()).trimEnd('=') in text, readable)
        }
    }

    // The api keys and the Drive sign-in are two files: neither lists the other's keys, and the file
    // of one put in the place of the other's holds no key for it
    @Test
    fun twoServicesAreKeptApart() {
        val keys = store()
        val drive = store("com.melanoxy.noteelus.drive")
        keys.save("github", NoteeKey("api.github.com", "ghp"))
        drive.save("google", NoteeKey("me@example.com", "refresh"))
        assertEquals(listOf(NoteeKeyInfo("github", "api.github.com")), keys.keys())
        assertEquals(listOf(NoteeKeyInfo("google", "me@example.com")), drive.keys())
        assertNull(keys.keyOf("google"))
        assertNull(drive.keyOf("github"))

        keys.file.copyTo(drive.file, overwrite = true)
        assertNull(store("com.melanoxy.noteelus.drive").keyOf("github"))
        assertEquals(emptyList(), store("com.melanoxy.noteelus.drive").keys())
    }

    // Another Windows user, or the disk of another machine: no key, and the file stays as it was
    @Test
    fun aFileThatCannotBeReadBackHoldsNoKeyAndIsLeftAsItIs() {
        store().save("github", NoteeKey("api.github.com", "ghp"))
        val bytes = store().file.readBytes()
        val other = store(protector = FakeProtector(user = 0x33))
        assertNull(other.keyOf("github"))
        assertEquals(emptyList(), other.keys())
        assertFalse(other.save("weather", NoteeKey("api.weather.com", "w")))
        other.delete("github")
        assertContentEquals(bytes, store().file.readBytes())
        assertEquals("api.github.com" to "ghp", store().keyOf("github")?.let { it.host to it.secret })
    }

    @Test
    fun aCorruptFileHoldsNoKeyAndIsLeftAsItIs() {
        store().save("github", NoteeKey("api.github.com", "ghp"))
        val file = store().file
        val corrupt = protector.protect("noteelus keys 1 $NOTEE_KEYS_SERVICE\nZ2l0aHVi not-a-key".encodeToByteArray())!!
        listOf(ByteArray(0), byteArrayOf(1, 2, 3), corrupt, protector.protect("something else".encodeToByteArray())!!).forEach { bytes ->
            file.writeBytes(bytes)
            assertNull(store().keyOf("github"))
            assertEquals(emptyList(), store().keys())
            assertFalse(store().save("weather", NoteeKey("api.weather.com", "w")))
            assertContentEquals(bytes, file.readBytes())
        }
    }

    // Windows refuses the call: nothing is kept and the key the name had stays
    @Test
    fun aRefusedCallKeepsNothingAndCostsNoKey() {
        val store = store()
        store.save("github", NoteeKey("api.github.com", "old"))
        val bytes = store.file.readBytes()
        protector.refuses = true
        assertFalse(store.save("github", NoteeKey("api.github.com", "new")))
        assertNull(store.keyOf("github"))
        protector.refuses = false
        assertContentEquals(bytes, store.file.readBytes())
        assertEquals("api.github.com" to "old", store.keyOf("github")?.let { it.host to it.secret })
    }

    // The bytes that held the keys readable are cleared once protected or read, so that no copy of
    // a secret waits in memory for the collector
    @Test
    fun theReadableBytesAreClearedAfterUse() {
        val given = mutableListOf<ByteArray>()
        val returned = mutableListOf<ByteArray>()
        val recording = object : DataProtector {
            override fun protect(plain: ByteArray) = protector.protect(plain).also { given += plain }
            override fun unprotect(data: ByteArray) = protector.unprotect(data)?.also { returned += it }
        }
        val store = store(protector = recording)
        assertTrue(store.save("github", NoteeKey("api.github.com", "ghp_secret")))
        assertEquals("ghp_secret", store.keyOf("github")?.secret)
        assertTrue(given.isNotEmpty() && returned.isNotEmpty())
        (given + returned).forEach { bytes -> assertTrue(bytes.all { it == 0.toByte() }) }
    }

    // The new file is written beside the old one: when that write fails, the old one is untouched
    @Test
    fun aWriteThatFailsLeavesTheOldFile() {
        val store = store()
        store.save("github", NoteeKey("api.github.com", "old"))
        val bytes = store.file.readBytes()
        File(folder, store.file.name + ".new").apply { mkdirs(); File(this, "in the way").writeText("") }
        assertFalse(store.save("github", NoteeKey("api.github.com", "new")))
        assertContentEquals(bytes, store.file.readBytes())
        assertEquals("old", store().keyOf("github")?.secret)
    }

    @Test
    fun aStoreWithNoFolderKeepsNothingAndThrowsNothing() {
        val store = WindowsNoteeKeyStore(protector = protector) { File(folder, "file").apply { writeText("") } }
        assertFalse(store.save("github", NoteeKey("api.github.com", "ghp")))
        assertNull(store.keyOf("github"))
    }

    // Off Windows the real protector cannot load crypt32: it refuses, and throws nothing
    @Test
    fun theRealProtectorRefusesOffWindows() {
        if (System.getProperty("os.name").lowercase().contains("win")) return
        assertNull(DpapiProtector.protect("ghp".encodeToByteArray()))
        assertNull(DpapiProtector.unprotect("ghp".encodeToByteArray()))
        assertFalse(WindowsNoteeKeyStore { folder }.save("github", NoteeKey("api.github.com", "ghp")))
    }
}
