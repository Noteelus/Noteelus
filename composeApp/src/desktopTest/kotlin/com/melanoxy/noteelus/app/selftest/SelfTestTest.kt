package com.melanoxy.noteelus.app.selftest

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Noteelus --self-test, run here on the whole classes and the whole JDK: every check must pass, so
// that a check that fails on a shrunk build is the build's fault, never the self-test's. It runs
// with a home of its own, where the app's real data folder would be made if the self-test ever
// reached it
class SelfTestTest {

    private val realHome = System.getProperty("user.home")
    private val home = createTempDirectory().toFile()
    private val tempFolders get() = File(System.getProperty("java.io.tmpdir")).list().orEmpty().filter { it.startsWith("noteelus-self-test") && !it.endsWith(".txt") }.toSet()

    @BeforeTest
    fun redirectHome() {
        System.setProperty("user.home", home.path)
    }

    @AfterTest
    fun restore() {
        System.setProperty("user.home", realHome)
        home.deleteRecursively()
    }

    @Test
    fun everyCheckPassesAwayFromTheRealDataFolder() {
        val report = File(home, "report/self-test.txt")
        val foldersBefore = tempFolders

        val exitCode = runSelfTest(report)

        val lines = report.readLines()
        val checks = lines.filter { it.startsWith("OK   ") || it.startsWith("FAIL ") }
        assertTrue(checks.size >= 20, "only ${checks.size} checks ran:\n${report.readText()}")
        assertEquals(emptyList(), checks.filter { it.startsWith("FAIL") }, report.readText())
        assertEquals("SELF-TEST PASSED", lines.last())
        assertEquals(0, exitCode)

        // Where appDataDirectory() would put the notes of this home on the Mac and on Linux
        listOf("Library/Application Support/Noteelus", ".local/share/Noteelus").forEach { realFolder ->
            assertFalse(File(home, realFolder).exists(), "the self-test made the real data folder ~/$realFolder")
        }
        assertEquals(foldersBefore, tempFolders, "the self-test left its temporary folder")
    }
}
