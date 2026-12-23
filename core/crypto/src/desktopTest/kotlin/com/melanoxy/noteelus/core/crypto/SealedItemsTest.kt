package com.melanoxy.noteelus.core.crypto

import com.melanoxy.noteelus.core.crypto.sealedFolderFile
import com.melanoxy.noteelus.core.crypto.sealedFolderOf
import com.melanoxy.noteelus.core.crypto.sealedNoteFile
import com.melanoxy.noteelus.core.crypto.sealedNoteOf
import com.melanoxy.noteelus.core.crypto.sha256
import com.melanoxy.noteelus.core.crypto.sha256Hex
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

// The files of an encrypted container on Drive and the SHA-256 their sync rows remember (lot K5)
class SealedItemsTest {

    @Test
    fun theCommonSha256GivesJavasBytesAndThePublishedVectors() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha256Hex(""))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc"))
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            sha256Hex("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq"),
        )
        val random = Random(5)
        // Every length around the 55, 56 and 64 bytes where the padding takes one more block
        for (length in (0..200) + listOf(1000, 65_537)) {
            val bytes = random.nextBytes(length)
            assertContentEquals(MessageDigest.getInstance("SHA-256").digest(bytes), sha256(bytes), "length $length")
        }
    }

    @Test
    fun aSealedFileIsTheSameTextForTheSameBytesAndAnotherFormatIsNotRead() {
        val head = Random(1).nextBytes(60)
        val body = Random(2).nextBytes(300)
        val text = sealedNoteFile(head, body)
        assertEquals(text, sealedNoteFile(head.copyOf(), body.copyOf()))
        val read = checkNotNull(sealedNoteOf(text))
        assertContentEquals(head, read.head)
        assertContentEquals(body, read.body)
        assertContentEquals(head, sealedFolderOf(sealedFolderFile(head)))
        assertNull(sealedNoteOf(text.replace("\"v\":1", "\"v\":2")))
        assertNull(sealedNoteOf("not json"))
        assertNull(sealedFolderOf("{\"v\":1}"))
    }
}
