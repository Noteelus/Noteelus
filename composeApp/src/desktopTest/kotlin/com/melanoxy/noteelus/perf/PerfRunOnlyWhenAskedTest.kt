package com.melanoxy.noteelus.perf

import com.melanoxy.noteelus.data.services.appDataDirectoryOverride
import java.awt.Toolkit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

// The app the owner opens is never measured: without --perf-run as its first argument, a launch has
// no perf run, and nothing of one is installed (the timed queue of the main thread, the watchdog
// that reads its stack, the temporary data folder)
class PerfRunOnlyWhenAskedTest {

    @Test
    fun aLaunchWithoutTheArgumentInstallsNothing() {
        val folderBefore = appDataDirectoryOverride
        val elementBefore = System.getProperty("apple.awt.UIElement")
        // As the app is opened: with nothing, with a file, with the argument anywhere but first
        listOf(emptyArray(), arrayOf("note.md"), arrayOf("note.md", PERF_RUN_ARGUMENT), arrayOf("--perf"), arrayOf("")).forEach { args ->
            assertNull(PerfRun.startIfAsked(args), "a perf run started for ${args.toList()}")
        }
        assertFalse(Toolkit.getDefaultToolkit().systemEventQueue is TimedEventQueue, "the main thread's queue is timed")
        assertEquals(emptyList(), Thread.getAllStackTraces().keys.map { it.name }.filter { it.startsWith("perf ") }, "threads of a perf run")
        assertEquals(folderBefore, appDataDirectoryOverride, "the data folder was moved")
        assertEquals(elementBefore, System.getProperty("apple.awt.UIElement"))
    }
}
