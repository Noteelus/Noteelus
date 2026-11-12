package com.melanoxy.noteelus.perf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// The arithmetic of Noteelus --perf-run, on made-up times: what a frame waited, the statistics of a
// step, and where the watchdog says its long frames went
class PerfMeasureTest {

    private fun ms(value: Double) = (value * 1_000_000).toLong()

    @Test
    fun aFrameWaitsSinceTheFrameBeforeItOrSinceTheInputThatAskedForIt() {
        val frames = listOf(
            Frame(ms(0.0), ms(2.0)),
            // An animation's next frame, on time
            Frame(ms(8.0), ms(10.3)),
            // A frame late because the main thread was busy: all of its wait counts
            Frame(ms(30.0), ms(50.0)),
            // A key long after: the wait starts at the key, not at the frame before
            Frame(ms(1_005.0), ms(1_009.0)),
        )
        val times = frameTimes(frames, inputs = longArrayOf(ms(1_000.0)), quietSpells = emptyList())
        assertEquals(listOf(2.0, 8.3, 39.7, 9.0), times.map { Math.round(it * 10) / 10.0 })
    }

    @Test
    fun aQuietSpellOfTheMainThreadIsTakenOutOfAFrame() {
        // The caret blinks 500 ms after the last frame, with nothing to do in between
        val frames = listOf(Frame(ms(0.0), ms(3.0)), Frame(ms(503.0), ms(504.5)))
        val spells = quietSpells(longArrayOf(ms(0.0), ms(503.0)), longArrayOf(ms(3.0), ms(504.5)))
        assertEquals(listOf(ms(3.0)..ms(503.0)), spells)
        val times = frameTimes(frames, LongArray(0), spells)
        // Its own drawing only
        assertEquals(1.5, times[1], 0.01)
    }

    @Test
    fun shortGapsAreNoQuietSpell() {
        // 40 ms between two events is a busy app waiting for the screen, and stays in the frame
        assertEquals(emptyList(), quietSpells(longArrayOf(0, ms(45.0)), longArrayOf(ms(5.0), ms(50.0))))
    }

    @Test
    fun theStatisticsOfAStep() {
        val times = DoubleArray(100) { 8.0 } .also { it[97] = 13.0; it[98] = 20.0; it[99] = 40.0 }
        val stats = frameStats(times, refreshMillis = 1000.0 / 120)
        assertEquals(100, stats.frames)
        assertEquals(8.0, stats.median)
        assertEquals(8.0, stats.p90)
        assertEquals(20.0, stats.p99)
        assertEquals(40.0, stats.worst)
        // Over 12.5 ms at 120 Hz, over 16.7 ms, over 33 ms
        assertEquals(3, stats.overARefresh)
        assertEquals(2, stats.over16)
        assertEquals(1, stats.over33)
        assertEquals(FrameStats.NONE, frameStats(DoubleArray(0)))
    }

    @Test
    fun theMainThreadIsBusyOnlyInsideTheWindowAsked() {
        val starts = longArrayOf(ms(0.0), ms(10.0), ms(30.0))
        val ends = longArrayOf(ms(4.0), ms(20.0), ms(40.0))
        assertEquals(ms(5.0) + ms(5.0), busyNanos(starts, ends, 3, from = ms(15.0), to = ms(35.0)))
    }

    @Test
    fun theWatchdogsBookkeeping() {
        val names = FunctionNames()
        fun stack(vararg functions: String) = names.idsOf(functions.map { name ->
            StackTraceElement(name.substringBeforeLast('.'), name.substringAfterLast('.'), null, 0)
        }.toTypedArray())
        val samples = listOf(
            Watchdog.Sample(1, stack("org.jetbrains.skia.paragraph.Paragraph._nLayout", "androidx.compose.ui.text.ParagraphLayouter.layout", "androidx.compose.ui.node.LayoutNode.remeasure", "com.melanoxy.noteelus.ui.Pane.Pane")),
            Watchdog.Sample(2, stack("org.jetbrains.skia.paragraph.Paragraph._nLayout", "androidx.compose.ui.text.ParagraphLayouter.layout", "androidx.compose.ui.node.LayoutNode.remeasure", "com.melanoxy.noteelus.ui.Pane.Pane")),
            Watchdog.Sample(3, stack("androidx.compose.runtime.ComposerImpl.startGroup", "com.melanoxy.noteelus.ui.Explorer.Explorer\$lambda\$1", "com.melanoxy.noteelus.ui.Explorer.Explorer")),
        )
        val where = longFrameWhere(samples, names::name)
        assertEquals(3, where.samples)
        assertEquals(listOf("measuring" to 2, "composing" to 1), where.kinds)
        assertEquals("org.jetbrains.skia.paragraph.Paragraph._nLayout" to 2, where.innermost.first())
        assertEquals("androidx.compose.ui.text.ParagraphLayouter.layout" to 2, where.innermostAppOrCompose.first())
        // A function and its lambdas are one, counted once per reading
        assertEquals(listOf("com.melanoxy.noteelus.ui.Pane.Pane" to 2, "com.melanoxy.noteelus.ui.Explorer.Explorer" to 1), where.app)
        // The same function keeps its number
        assertEquals(names.idOf("com.melanoxy.noteelus.ui.Pane.Pane"), names.idOf("com.melanoxy.noteelus.ui.Pane.Pane"))
    }

    @Test
    fun aWaitingMainThreadIsIdle() {
        fun frame(owner: String, method: String) = StackTraceElement(owner, method, null, 0)
        assertTrue(Watchdog.isIdle(arrayOf(frame("java.lang.Object", "wait0"), frame("java.lang.Object", "wait"), frame("java.awt.EventQueue", "getNextEvent"))))
        assertTrue(Watchdog.isIdle(emptyArray()))
        assertEquals(false, Watchdog.isIdle(arrayOf(frame("org.jetbrains.skia.paragraph.Paragraph", "_nLayout"))))
    }

    @Test
    fun theArgumentsOfAPerfRun() {
        assertEquals(null to null, perfRunArguments(emptyList()))
        assertEquals(java.io.File("r.md") to null, perfRunArguments(listOf("r.md")))
        assertEquals(java.io.File("r.md") to setOf("explorer", "layouts"), perfRunArguments(listOf("r.md", "--only", "explorer, layouts")))
        assertEquals(java.io.File("r.md") to setOf("explorer"), perfRunArguments(listOf("--only", "explorer", "r.md")))
    }
}
