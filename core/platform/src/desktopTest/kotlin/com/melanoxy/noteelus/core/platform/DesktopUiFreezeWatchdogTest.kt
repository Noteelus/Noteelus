package com.melanoxy.noteelus.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopUiFreezeWatchdogTest {

    private fun appFrame(
        className: String = "com.melanoxy.noteelus.feature.editor.EditorScreen",
        methodName: String = "render",
        fileName: String = "EditorScreen.kt",
        lineNumber: Int = 42,
    ) = StackTraceElement(className, methodName, fileName, lineNumber)

    @Test
    fun sustainedFreezeReportsOnceWithFormattedStackAndRespectsSessionCap() {
        var now = 0L
        var active = true
        val freezes = mutableListOf<String>()
        val watchdog = DesktopUiFreezeWatchdog(
            isWindowActive = { active },
            postPing = { /* simulate stalled EDT: never executes ping */ },
            captureEdtStack = { arrayOf(appFrame()) },
            nowMillis = { now },
            onFreeze = { freezes += it },
        )

        // First step posts ping
        watchdog.step()
        assertEquals(0, freezes.size)

        // Before threshold
        now = 2_000L
        watchdog.step()
        now = 4_000L
        watchdog.step()
        assertEquals(0, freezes.size)

        // Hits 6s threshold -> reports once
        now = 6_000L
        watchdog.step()
        assertEquals(1, freezes.size)
        assertTrue(freezes[0].startsWith("NonFatal.ui.edt_freeze"))
        assertTrue(freezes[0].contains("com.melanoxy.noteelus.feature.editor.EditorScreen.render(EditorScreen.kt:42)"))

        // Within 10-min cooldown -> does not report again
        now = 8_000L
        watchdog.step()
        now = 10_000L
        watchdog.step()
        now = 16_000L
        watchdog.step()
        assertEquals(1, freezes.size)

        // After cooldown -> second report allowed (session cap = 2)
        now = 11L * 60L * 1000L
        watchdog.step() // absorbs clock jump (sleep gap)
        now += 2_000L
        watchdog.step() // posts ping
        now += 2_000L
        watchdog.step()
        now += 2_000L
        watchdog.step()
        now += 2_000L
        watchdog.step()
        assertEquals(2, freezes.size)

        // After another cooldown -> capped at 2 reports per session
        now = 30L * 60L * 1000L
        watchdog.step() // absorbs clock jump
        now += 2_000L
        watchdog.step()
        now += 2_000L
        watchdog.step()
        now += 2_000L
        watchdog.step()
        now += 2_000L
        watchdog.step()
        assertEquals(2, freezes.size)
    }

    @Test
    fun sleepGapAndUnfocusedWindowResetWithoutReporting() {
        var now = 0L
        var active = true
        val freezes = mutableListOf<String>()
        val watchdog = DesktopUiFreezeWatchdog(
            isWindowActive = { active },
            postPing = { /* never clears */ },
            captureEdtStack = { arrayOf(appFrame()) },
            nowMillis = { now },
            onFreeze = { freezes += it },
        )

        watchdog.step() // post ping at 0
        now = 20_000L // OS sleep gap > maxSleepGapMs
        watchdog.step()
        assertEquals(0, freezes.size)

        watchdog.step() // post ping at 20_000
        active = false
        now = 22_000L
        watchdog.step()
        active = true
        now = 26_000L
        watchdog.step()
        assertEquals(0, freezes.size)
    }

    @Test
    fun ignoresEmptyIdleAndNativeDialogStacks() {
        assertTrue(DesktopUiFreezeWatchdog.isIgnoredFreezeStack(emptyArray()))
        assertTrue(
            DesktopUiFreezeWatchdog.isIgnoredFreezeStack(
                arrayOf(
                    StackTraceElement("java.awt.EventQueue", "getNextEvent", "EventQueue.java", 533),
                    StackTraceElement("java.awt.EventDispatchThread", "pumpOneEventForFilters", "EDT.java", 200),
                ),
            ),
        )
        for (dialogClass in listOf(
            "sun.lwawt.macosx.CFileDialog",
            "sun.awt.windows.WFileDialogPeer",
            "org.lwjgl.util.tinyfd.TinyFileDialogs",
        )) {
            assertTrue(
                DesktopUiFreezeWatchdog.isIgnoredFreezeStack(
                    arrayOf(
                        StackTraceElement(dialogClass, "open", "Dialog.java", 10),
                        appFrame(),
                    ),
                ),
                "Expected $dialogClass to be ignored",
            )
        }
    }
}
