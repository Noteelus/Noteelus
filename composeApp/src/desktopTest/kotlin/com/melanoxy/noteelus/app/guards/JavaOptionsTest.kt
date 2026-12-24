package com.melanoxy.noteelus.app.guards

import com.melanoxy.noteelus.testing.fixtures.RepoPaths
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val CONCURRENT_GC = "-XX:+ExplicitGCInvokesConcurrent"

// The Java options of the app as it ships, written in three places: Gradle's jvmArgs (the Mac's
// Noteelus.cfg, and a Gradle build on Windows), and the Noteelus.cfg that tools/installer writes by
// hand for the Windows app, on the Mac (build-windows.sh) and on the PC (build-on-windows.ps1).
// Without -XX:+ExplicitGCInvokesConcurrent, Skiko's System.gc() every 30 s stops the window 50 to
// 90 ms in the middle of an animation (docs/perf)
class JavaOptionsTest {

    // The tests run in composeApp
    private val gradle = File("build.gradle.kts").readLines()
    private val onTheMac = RepoPaths.file("tools/installer/build-windows.sh").readLines()
    private val onThePc = RepoPaths.file("tools/installer/build-on-windows.ps1").readLines()

    // The java-options a script writes, in order, from the [JavaOptions] line to the cfg's writing.
    // The app's version and a doubled backslash are each script's own way to write the same text
    private fun javaOptions(script: List<String>, line: Regex, written: String): List<String> {
        val header = script.indexOfFirst { "[JavaOptions]" in it }
        val end = script.indexOfFirst { written in it }
        assertTrue(header in 0 until end, "no [JavaOptions] section before the cfg is written")
        return script.subList(header + 1, end).mapNotNull { line.find(it)?.groupValues?.get(1) }
            .map { it.replace("\\\\", "\\").replace("%s", "VERSION").replace("\$version", "VERSION") }
    }

    private val macWritten get() = javaOptions(onTheMac, Regex("""^\s*printf 'java-options=(.*)\\r\\n'"""), "> \"\$image/app/Noteelus.cfg\"")
    private val pcWritten get() = javaOptions(onThePc, Regex("""^\${'$'}cfg \+= ['"]java-options=(.*)['"]\s*$"""), "WriteAllText(")

    @Test
    fun gradleGivesTheAppTheConcurrentCollection() {
        assertTrue(gradle.any { it.trim() == "jvmArgs += \"$CONCURRENT_GC\"" }, "composeApp/build.gradle.kts has no jvmArgs += \"$CONCURRENT_GC\"")
    }

    @Test
    fun theWindowsAppBuiltOnTheMacHasIt() {
        assertTrue(CONCURRENT_GC in macWritten, "build-windows.sh writes $macWritten")
    }

    @Test
    fun theWindowsAppBuiltOnThePcHasIt() {
        assertTrue(CONCURRENT_GC in pcWritten, "build-on-windows.ps1 writes $pcWritten")
    }

    @Test
    fun bothWindowsBuildsWriteTheSameOptions() {
        assertTrue(macWritten.size >= 4, "build-windows.sh writes $macWritten")
        assertEquals(macWritten, pcWritten)
    }
}
