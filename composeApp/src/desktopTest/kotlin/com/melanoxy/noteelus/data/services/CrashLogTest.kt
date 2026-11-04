package com.melanoxy.noteelus.data.services

import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CrashLogTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()

    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
    }

    @AfterTest
    fun restoreHome() {
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    @Test
    fun readCrashLogAndClearCrashLogWorkWithInMemoryFileStorageManagerAfterAppendToCrashLog() = runTest {
        val manager = InMemoryFileStorageManager()
        assertNull(manager.readCrashLog())

        manager.appendToCrashLog("crash entry 1\n")
        manager.appendToCrashLog("crash entry 2\n")

        val log = manager.readCrashLog()
        assertEquals("crash entry 1\ncrash entry 2\n", log)

        manager.clearCrashLog()
        assertNull(manager.readCrashLog())
    }

    @Test
    fun readCrashLogAndClearCrashLogWorkWithFileStorageManagerImplAfterAppendToCrashLog() = runTest {
        val manager = FileStorageManagerImpl()
        assertNull(manager.readCrashLog())

        manager.appendToCrashLog("real crash 1\n")
        manager.appendToCrashLog("real crash 2\n")

        val log = manager.readCrashLog()
        assertEquals("real crash 1\nreal crash 2\n", log)

        manager.clearCrashLog()
        assertNull(manager.readCrashLog())
    }
}
