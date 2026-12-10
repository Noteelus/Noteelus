package com.melanoxy.noteelus.data.services

import org.junit.rules.TemporaryFolder
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSingleInstanceTest {

    private val tempDir = TemporaryFolder().apply { create() }

    @AfterTest
    fun tearDown() {
        tempDir.delete()
    }

    @Test
    fun extractFileArgumentsFiltersFlagsMissingFilesAndDuplicates() {
        val fileA = File(tempDir.root, "note.md").apply { writeText("# hi") }
        val fileB = File(tempDir.root, "data.json").apply { writeText("{}") }
        val missing = File(tempDir.root, "missing.txt")

        val extracted = extractFileArguments(
            arrayOf(
                "--some-flag",
                fileA.absolutePath,
                missing.absolutePath,
                tempDir.root.absolutePath,
                fileB.absolutePath,
                fileA.absolutePath,
            )
        )

        assertEquals(listOf(fileA.absoluteFile, fileB.absoluteFile), extracted)
    }

    @Test
    fun forwardsFilesAndFocusAcrossLoopbackServerAndRejectsInvalidTokens() {
        val ipcFile = File(tempDir.root, "noteelus.ipc")
        val fileA = File(tempDir.root, "doc.docx").apply { writeText("stub") }
        val received = AtomicReference<List<File>>(emptyList())
        val latch = CountDownLatch(1)

        DesktopSingleInstanceServer(ipcFile) { incoming ->
            received.set(incoming)
            latch.countDown()
        }.use { server ->
            assertTrue(ipcFile.isFile)

            // Wrong token must be ignored without triggering callback.
            Socket(InetAddress.getLoopbackAddress(), server.port).use { socket ->
                val writer = OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8)
                writer.write("wrong-token\nOPEN ${fileA.absolutePath}\nEND\n")
                writer.flush()
                val reply = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)).readLine()
                assertEquals(null, reply)
            }
            assertFalse(latch.await(150, TimeUnit.MILLISECONDS))

            // Valid forward succeeds and delivers the file.
            assertTrue(tryForwardToRunningInstance(ipcFile, listOf(fileA)))
            assertTrue(latch.await(2, TimeUnit.SECONDS))
            assertEquals(listOf(fileA.absoluteFile), received.get())

            // Empty file list sends FOCUS cleanly.
            val focusLatch = CountDownLatch(1)
            DesktopSingleInstanceServer(File(tempDir.root, "focus.ipc")) { incoming ->
                if (incoming.isEmpty()) focusLatch.countDown()
            }.use {
                assertTrue(tryForwardToRunningInstance(File(tempDir.root, "focus.ipc"), emptyList()))
                assertTrue(focusLatch.await(2, TimeUnit.SECONDS))
            }
        }

        assertFalse(ipcFile.exists())
        assertFalse(tryForwardToRunningInstance(ipcFile, listOf(fileA)))
    }
}
