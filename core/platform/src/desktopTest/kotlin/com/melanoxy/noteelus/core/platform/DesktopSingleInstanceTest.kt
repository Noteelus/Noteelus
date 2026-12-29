package com.melanoxy.noteelus.core.platform

import org.junit.rules.TemporaryFolder
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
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

    @Test
    fun acceptLoopBacksOffOnPersistentSocketFailureAndClosesQuickly() {
        val ipcFile = File(tempDir.root, "backoff.ipc")
        val acceptAttempts = AtomicInteger(0)
        val firstAttemptLatch = CountDownLatch(1)
        val stubSocket = object : ServerSocket() {
            @Volatile
            private var closed = false

            override fun getLocalPort(): Int = 45_678
            override fun isClosed(): Boolean = closed
            override fun close() {
                closed = true
            }

            override fun accept(): Socket {
                acceptAttempts.incrementAndGet()
                firstAttemptLatch.countDown()
                throw SocketException("Too many open files")
            }
        }

        val server = DesktopSingleInstanceServer(ipcFile, onIncoming = {}, serverSocket = stubSocket)
        assertTrue(firstAttemptLatch.await(1, TimeUnit.SECONDS))
        Thread.sleep(275)
        val countAfterWindow = acceptAttempts.get()
        // With 50ms, 100ms, 150ms... backoff, ~275ms yields <= 5 attempts (never thousands in a spin-loop).
        assertTrue(
            countAfterWindow in 2..6,
            "Expected bounded accept attempts during 275ms backoff, got $countAfterWindow",
        )

        val closeStartNs = System.nanoTime()
        server.close()
        val closeElapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - closeStartNs)
        assertTrue(closeElapsedMs < 500, "close() should interrupt backoff quickly, took ${closeElapsedMs}ms")
        assertTrue(stubSocket.isClosed)
        assertFalse(ipcFile.exists())
    }

    @Test
    fun acceptLoopRecoversFromTransientFailuresAndDeliversIncomingFiles() {
        val ipcFile = File(tempDir.root, "recover.ipc")
        val fileA = File(tempDir.root, "recovered.md").apply { writeText("# ok") }
        val received = AtomicReference<List<File>>(emptyList())
        val deliveredLatch = CountDownLatch(1)
        val realSocket = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
        val acceptCalls = AtomicInteger(0)
        val delegateSocket = object : ServerSocket() {
            override fun getLocalPort(): Int = realSocket.localPort
            override fun isClosed(): Boolean = realSocket.isClosed
            override fun close() = realSocket.close()
            override fun accept(): Socket {
                if (acceptCalls.incrementAndGet() <= 2) {
                    throw SocketException("Temporary accept failure")
                }
                return realSocket.accept()
            }
        }

        DesktopSingleInstanceServer(ipcFile, onIncoming = { incoming ->
            received.set(incoming)
            deliveredLatch.countDown()
        }, serverSocket = delegateSocket).use {
            // Wait long enough for the 2 transient failures (50ms + 100ms backoff) to recover into realSocket.accept().
            Thread.sleep(250)
            assertTrue(tryForwardToRunningInstance(ipcFile, listOf(fileA)))
            assertTrue(deliveredLatch.await(2, TimeUnit.SECONDS))
            assertEquals(listOf(fileA.absoluteFile), received.get())
        }
    }
}
