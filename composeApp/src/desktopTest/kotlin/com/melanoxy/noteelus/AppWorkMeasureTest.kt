@file:OptIn(InternalComposeTracingApi::class)

package com.melanoxy.noteelus

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.data.drive.FakeDriveAuth
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.lock.AppLock
import com.melanoxy.noteelus.data.lock.InMemoryLockStore
import com.melanoxy.noteelus.notee.noteeParseProbe
import com.melanoxy.noteelus.ui.screens.composition.LocalPaneBlockProbe
import com.melanoxy.noteelus.ui.screens.composition.PaneBlockProbe
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.koin.core.context.loadKoinModules
import org.koin.dsl.module
import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.Toolkit
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

private const val WAIT = 15_000L

// How much work the app does for what the owner does most, on a long note that holds every kind of
// block: how many times the note is read, how many blocks of the pane are composed, measured and
// drawn again, how much runs on the main thread, and how long it takes. The frames are drawn by the
// test alone, so that the counts are the same on a busy machine. It asserts counts, never times:
// the table goes to build/app-work.md with, for each step, the app's files and functions composed
// most, who read the note, and where the main thread spent its time (its stack read every
// millisecond). The times are slower than the app's, since every composable is counted: read them
// on a quiet machine, to compare two runs
class AppWorkMeasureTest {

    private val folder = Files.createTempDirectory("measure").toFile()
    // With the vault of encrypted containers, as the app has it: what is counted is plain notes
    private val app = EditorTestApp(withVault = true).apply { fileStorageManager.folder = folder.path }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val password = "pain-et-lait"

    // ---- WHAT IS COUNTED ----

    private val compositions = ConcurrentHashMap<String, AtomicInteger>()
    // The same by the file of the app they are in, the libraries' own left out
    private val compositionsByFile = ConcurrentHashMap<String, AtomicInteger>()
    private val parses = AtomicInteger()
    private val parsesOnTheMainThread = AtomicInteger()
    // The readings of the whole note, apart from those of one of its blocks
    private val noteParses = AtomicInteger()
    private val measured = AtomicInteger()
    private val measuredKeys: MutableSet<String> = ConcurrentHashMap.newKeySet()
    // Who read the whole note, for the report: the first function of the app above the parser
    private val parseCallers = ConcurrentHashMap<String, AtomicInteger>()
    private val drawn = AtomicInteger()
    private val mainThreadNanos = AtomicLong()
    private val mainThreadEvents = AtomicInteger()
    // Every composable function that ran, whether counted by name or not
    private val composedTotal = AtomicInteger()

    // True for the run that counts by name and reads the main thread's stack. The other runs only
    // count, so that their times are not those of the counting
    @Volatile
    private var isCountingByName = true

    // Every composable function that runs, by name: one that is skipped is not told
    private val tracer = object : CompositionTracer {
        override fun isTraceInProgress() = true
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            composedTotal.incrementAndGet()
            if (!isCountingByName) return
            compositions.getOrPut(info.substringBefore(" (")) { AtomicInteger() }.incrementAndGet()
            if (info.startsWith("com.melanoxy")) {
                compositionsByFile.getOrPut(info.substringAfter(" (", "").substringBefore(":")) { AtomicInteger() }.incrementAndGet()
            }
        }
        override fun traceEventEnd() {}
    }

    private val blockProbe = object : PaneBlockProbe {
        override fun measured(key: String) { measured.incrementAndGet(); measuredKeys += key }
        override fun drawn(key: String) { drawn.incrementAndGet() }
    }

    // Times each event of the main thread: the keys, the frames and the coroutines of Dispatchers.Main
    private class TimedQueue(val nanos: AtomicLong, val events: AtomicInteger) : EventQueue() {
        override fun dispatchEvent(event: AWTEvent) {
            val start = System.nanoTime()
            try {
                super.dispatchEvent(event)
            } finally {
                nanos.addAndGet(System.nanoTime() - start)
                events.incrementAndGet()
            }
        }
        fun stop() = pop()
    }

    private val queue = TimedQueue(mainThreadNanos, mainThreadEvents)

    init {
        writePicture(File(folder, "plage.png"), 0xFF3B82F6.toInt())
        writePicture(File(folder, "phare.png"), 0xFFF59E0B.toInt())
        Composer.setTracer(tracer)
        noteeParseProbe = { length ->
            parses.incrementAndGet()
            if (length >= NOTE_LENGTH_AT_LEAST) noteParses.incrementAndGet()
            val isMain = SwingUtilities.isEventDispatchThread()
            if (isMain) parsesOnTheMainThread.incrementAndGet()
            if (isCountingByName) recordParseCaller(isMain, length)
        }
        Toolkit.getDefaultToolkit().systemEventQueue.push(queue)
    }

    private fun recordParseCaller(isMain: Boolean, length: Int) {
        val caller = Throwable().stackTrace.drop(1).firstOrNull { frame ->
            frame.className.startsWith("com.melanoxy") && !frame.className.contains("NoteeBlockParser") && !frame.className.contains("AppWorkMeasureTest")
        }?.let { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}${if (isMain) " (main, $length characters)" else ""}" } ?: "?"
        parseCallers.getOrPut(caller) { AtomicInteger() }.incrementAndGet()
    }

    @AfterTest
    fun close() {
        SwingUtilities.invokeAndWait { queue.stop() }
        noteeParseProbe = null
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = false
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {}
            override fun traceEventEnd() {}
        })
        scope.cancel()
        app.close()
        folder.deleteRecursively()
    }

    // What one step cost
    data class Work(
        val parses: Int, val noteParses: Int, val parsesOnTheMainThread: Int, val composables: Int, val blocksComposed: Int, val framesComposed: Int,
        val blocksMeasured: Int, val distinctBlocksMeasured: Int, val blocksDrawn: Int, val mainThreadMillis: Long, val mainThreadEvents: Int, val millis: Long,
    )

    private fun composedCount() = composedTotal.get()
    private fun composedCount(name: String) = compositions[name]?.get() ?: 0

    private fun reset() {
        compositions.clear()
        composedTotal.set(0)
        parses.set(0); noteParses.set(0); parsesOnTheMainThread.set(0); measured.set(0); drawn.set(0)
        measuredKeys.clear(); parseCallers.clear(); compositionsByFile.clear()
        mainThreadNanos.set(0); mainThreadEvents.set(0)
    }

    // Where the main thread spends its time: its stack read every millisecond, by kind of work
    // (composing, measuring, drawing, other) and by the first function of the app on it
    private val samples = ConcurrentHashMap<String, AtomicInteger>()

    private fun kindOf(stack: Array<StackTraceElement>): String? {
        val top = stack.firstOrNull() ?: return null
        if (top.methodName == "wait" || top.methodName == "park" || top.className.endsWith("EventQueue") && top.methodName == "getNextEvent") return null
        val names = stack.map { it.className + "." + it.methodName }
        return when {
            names.any { "Recomposer" in it || ".doCompose" in it || "composeContent" in it } -> "composing"
            names.any { "measureAndLayout" in it || "LayoutNode.remeasure" in it || "MeasurePassDelegate" in it } -> "measuring"
            names.any { ".draw" in it && "androidx.compose" in it } -> "drawing"
            else -> "other"
        }
    }

    private suspend fun measure(step: suspend () -> Unit): Work {
        reset()
        samples.clear()
        var mainThread: Thread? = null
        SwingUtilities.invokeAndWait { mainThread = Thread.currentThread() }
        val sampler = kotlin.concurrent.thread(isDaemon = true) {
            try {
                while (isCountingByName) {
                    val stack = mainThread!!.stackTrace
                    kindOf(stack)?.let { kind ->
                        samples.getOrPut(kind) { AtomicInteger() }.incrementAndGet()
                        // Each function of the app on the stack, once: the time spent in it and in
                        // what it called
                        stack.filter { it.className.startsWith("com.melanoxy") && "AppWorkMeasureTest" !in it.className && "TestScene" !in it.className }
                            .map { "  in ${it.className.substringAfterLast('.').substringBefore('$')}.${it.methodName.substringBefore('$')}" }
                            .distinct()
                            .forEach { samples.getOrPut(it) { AtomicInteger() }.incrementAndGet() }
                        // And the innermost one alone, by its full name, lambdas told apart
                        stack.firstOrNull { it.className.startsWith("com.melanoxy") && "AppWorkMeasureTest" !in it.className && "TestScene" !in it.className }
                            ?.let { samples.getOrPut("   at ${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}") { AtomicInteger() }.incrementAndGet() }
                    }
                    Thread.sleep(1)
                }
            } catch (_: InterruptedException) {
            }
        }
        val start = System.nanoTime()
        step()
        val millis = (System.nanoTime() - start) / 1_000_000
        sampler.interrupt()
        sampler.join()
        return Work(
            parses = parses.get(), noteParses = noteParses.get(), parsesOnTheMainThread = parsesOnTheMainThread.get(), composables = composedCount(),
            blocksComposed = composedCount(BLOCK), framesComposed = composedCount(FRAME), blocksMeasured = measured.get(), distinctBlocksMeasured = measuredKeys.size, blocksDrawn = drawn.get(),
            mainThreadMillis = mainThreadNanos.get() / 1_000_000, mainThreadEvents = mainThreadEvents.get(), millis = millis,
        )
    }

    // Frames until one composes nothing, as a window that has nothing more to show stops drawing:
    // two more frames after that, so that what a frame started has ended
    private suspend fun TestScene.frames(advanceMillis: Long = 16) {
        var quiet = 0
        var count = 0
        while (quiet < 2 && count < 200) {
            val before = composedCount()
            clockMillis += advanceMillis
            renderFrame()
            delay(5)
            if (composedCount() == before) quiet++ else quiet = 0
            count++
        }
    }

    // The pane shows the text the editor holds
    private suspend fun paneIsBuilt() = app.waitUntil("the pane shows the editor's text", WAIT) {
        app.compositionViewModel.compositionUiState.builtTextStateFlow.value?.text == app.editorText
    }

    private fun startsWith(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(label) } == true
    }

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    // ---- THE STEPS ----

    @Test
    fun theWorkOfEachStepOfTheOwnersDay() = runBlocking {
        val lock = AppLock(InMemoryLockStore(), FakeDriveAuth(), scope, iterations = 1_000)
        loadKoinModules(module { single { lock } })
        val note = richNote()
        val (projects, notes) = app.folder("Projets", "Semaine" to note, "Courses" to "# Courses\n\nDu lait, du pain.\n\n- [ ] Pommes\n- [ ] Riz")
        val rich = notes.first { it.content == note }
        val other = notes.first { it.content != note }
        val runs = 5
        val table = linkedMapOf<String, MutableList<Work>>()
        fun keep(name: String, work: Work) { table.getOrPut(name) { mutableListOf() } += work }
        val tops = linkedMapOf<String, List<String>>()

        TestScene {
            CompositionLocalProvider(LocalPaneBlockProbe provides blockProbe) {
                App(AppConfiguration(800.dp, 600.dp))
            }
        }.use { screen ->
            // A step measured: the frames drawn by the test alone, until nothing moves any more
            suspend fun step(name: String, block: suspend () -> Unit) {
                screen.isDrawnByTheTestOnly = true
                screen.frames(advanceMillis = 50)
                val work = measure(block)
                keep(name, work)
                tops.getOrPut(name) {
                    compositionsByFile.entries.sortedByDescending { it.value.get() }.take(12).map { "${it.value.get()} ${it.key}" } +
                        compositions.entries.filter { it.key.startsWith("com.melanoxy") }.sortedByDescending { it.value.get() }.take(15)
                            .map { "${it.value.get()} ${it.key.substringAfterLast('.')}()" } +
                        // And those of the libraries too, which the app's call
                        compositions.entries.sortedByDescending { it.value.get() }.take(15).map { "all: ${it.value.get()} ${it.key}" } +
                        parseCallers.entries.sortedByDescending { it.value.get() }.map { "parse ${it.value.get()} ${it.key}" } +
                        samples.entries.filter { !it.key.startsWith(" ") }.sortedByDescending { it.value.get() }.map { "main thread, ${it.key}: ${it.value.get()} ms" } +
                        samples.entries.filter { it.key.startsWith("  in") }.sortedByDescending { it.value.get() }.take(20).map { "main thread ${it.key}: ${it.value.get()} ms" } +
                        samples.entries.filter { it.key.startsWith("   at") }.sortedByDescending { it.value.get() }.take(10).map { "main thread ${it.key}: ${it.value.get()} ms" }
                }
                screen.isDrawnByTheTestOnly = false
            }
            // The pane back at its top, with the mouse wheel over it, as the user does it
            suspend fun paneToTheTop() {
                app.waitUntil("the pane is back at its top", WAIT) {
                    val isThere = screen.boundsOf(isText("Semaine chargée")) != null
                    // The wheel scrolls smoothly, by the frames' clock
                    repeat(30) { screen.wheelAt(PANE_X, 300f, deltaY = -5f) }
                    delay(50)
                    screen.clockMillis += 1_000
                    delay(50)
                    isThere
                }
                app.settle()
                screen.clockMillis += 5_000
                app.settle()
            }

            app.ui { app.clickNote(projects, rich) }
            app.waitForEditorText(note)
            paneIsBuilt()
            app.waitUntil("the pane shows the note", WAIT) { screen.texts.any { it.first == "Semaine chargée" } }
            app.settle()
            screen.clockMillis += 5_000
            app.settle()

            repeat(runs) { run ->
                isCountingByName = run == 0
                // 40 letters typed in the editor, the pane beside it, each letter drawn before the next
                screen.requestFocus { node -> node.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith("# Semaine") == true }
                app.settle()
                app.select(TextRange(app.editorText.indexOf("Lundi matin") + "Lundi matin".length))
                app.settle()
                step("editor: 40 keys") {
                    repeat(40) { index ->
                        val before = app.editorText.length
                        screen.typeText(if (index % 6 == 5) " " else "a")
                        app.waitUntil("the editor has the key", WAIT) { app.editorText.length == before + 1 }
                        paneIsBuilt()
                        screen.frames()
                    }
                }
                if (run == 0) File(SHOTS, "typed.png").writeBytes(screen.png())

                // 10 letters typed in a cell of a table of the pane
                paneToTheTop()
                // The table scrolls sideways, so the wheel brings it up, a turn at a time
                app.waitUntil("the table is in the middle of the pane", WAIT) {
                    val bounds = screen.fullBoundsOf(startsWith("Pâtes"))
                    val isThere = bounds != null && bounds.top > 100f && bounds.bottom < 500f
                    if (!isThere) {
                        screen.wheelAt(PANE_X, 300f, deltaY = 1f)
                        delay(100)
                    }
                    isThere
                }
                val cell = checkNotNull(screen.boundsOf(startsWith("Pâtes"))) { "no cell" }
                screen.clickAt(cell.center.x, cell.center.y)
                app.waitUntil("the cell has the focus, the focus is on ${screen.focusedFieldText?.take(20)}", WAIT) { screen.focusedFieldText?.startsWith("Pâtes") == true }
                app.settle()
                step("pane cell: 10 keys") {
                    repeat(10) {
                        val before = app.editorText.length
                        screen.typeText("e")
                        app.waitUntil("the note has the key", WAIT) { app.editorText.length == before + 1 }
                        paneIsBuilt()
                        screen.frames()
                    }
                }
                if (run == 0) File(SHOTS, "cell.png").writeBytes(screen.png())

                // The pane scrolled from its top to its bottom with the wheel, a frame each turn
                paneToTheTop()
                // Once to the end and back without counting, so that every run finds the pictures
                // already read, then the step: as many turns as it takes, each one drawn to its end
                if (run == 0) {
                    var shot = 0
                    app.waitUntil("the pane is at its end", 4 * WAIT) {
                        repeat(4) { screen.wheelAt(PANE_X, 300f, deltaY = 5f) }
                        delay(50)
                        screen.clockMillis += 1_000
                        delay(150)
                        // The way down, to look at: the pictures and the graphs drawn
                        if (shot++ % 4 == 0) File(SHOTS, "down-${shot / 4}.png").writeBytes(screen.png())
                        screen.boundsOf(isText("Le dossier est rendu, et le week-end commence.")) != null
                    }
                    app.settle()
                    paneToTheTop()
                }
                var turns = 0
                step("pane: wheel top to bottom") {
                    while (screen.boundsOf(isText("Le dossier est rendu, et le week-end commence.")) == null && turns < 400) {
                        screen.wheelAt(PANE_X, 300f, deltaY = 3f)
                        screen.frames()
                        turns++
                    }
                    repeat(5) {
                        screen.wheelAt(PANE_X, 300f, deltaY = 3f)
                        screen.frames()
                    }
                }
                assertTrue(turns < 400, "the wheel never reached the end of the pane")
                if (run == 0) File(SHOTS, "bottom.png").writeBytes(screen.png())

                // The pointer down the pane, over its blocks and their gaps, a frame each move
                paneToTheTop()
                step("pane: pointer top to bottom") {
                    for (y in 60..560 step 10) {
                        screen.hoverAt(PANE_X, y.toFloat())
                        screen.frames()
                    }
                }

                // A block's menu opened with a right click, faded in, then closed with Esc
                screen.hoverAt(PANE_X, 300f)
                val paragraph = checkNotNull(screen.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("Une semaine dense") } == true ||
                        node.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith("Une semaine dense") == true
                }) { "no paragraph" }
                step("menu: open and close") {
                    screen.rightClickAt(paragraph.left + 30, paragraph.top + 8)
                    screen.frames(advanceMillis = 50)
                    if (run == 0) File(SHOTS, "menu.png").writeBytes(screen.png())
                    screen.pressKey(Key.Escape)
                    screen.frames(advanceMillis = 50)
                }
                app.waitUntil("the menu is gone", WAIT) { screen.clockMillis += 100; screen.popupCount == 0 }

                // The explorer opened and closed, then the pane closed and opened
                // The menu button at the top of the left bar
                step("explorer: open and close") {
                    screen.clickAt(21f, 24f)
                    screen.frames(advanceMillis = 50)
                    if (run == 0) File(SHOTS, "explorer.png").writeBytes(screen.png())
                    screen.clickAt(21f, 24f)
                    screen.frames(advanceMillis = 50)
                }
                // The first light of the pane folds it, and the same again unfolds it
                step("pane: close and open") {
                    app.ui { app.noteeManager.toggleIsSecondScreenToFold() }
                    screen.frames(advanceMillis = 50)
                    if (run == 0) File(SHOTS, "no-pane.png").writeBytes(screen.png())
                    app.ui { app.noteeManager.toggleIsSecondScreenToFold() }
                    screen.frames(advanceMillis = 50)
                    paneIsBuilt()
                    screen.frames(advanceMillis = 50)
                }

                // To the other note and back
                step("notes: switch and back") {
                    app.ui { app.clickNote(projects, other) }
                    app.waitUntil("the other note is open", WAIT) { app.openNoteId == other.id }
                    paneIsBuilt()
                    screen.frames(advanceMillis = 50)
                    app.ui { app.clickNote(projects, rich) }
                    app.waitUntil("the rich note is open", WAIT) { app.openNoteId == rich.id }
                    paneIsBuilt()
                    screen.frames(advanceMillis = 50)
                }

                // The lock screen, and the note again
                if (run == 0) assertTrue(lock.setPassword(password, lockNow = false))
                step("lock: lock and open") {
                    app.ui { lock.onPadlock() }
                    app.waitUntil("locked", WAIT) { lock.state.value.isLocked }
                    screen.frames(advanceMillis = 50)
                    lock.unlock(password)
                    app.waitUntil("unlocked", WAIT) { !lock.state.value.isLocked }
                    paneIsBuilt()
                    screen.frames(advanceMillis = 50)
                }
                app.settle()
            }
        }

        // The counts of the first run, and the median times of the others
        val lines = mutableListOf(
            "| step | parses | of the note | on main | composables | blocks composed | blocks measured (distinct) | blocks drawn | main thread ms | median ms |",
            "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|",
        )
        table.forEach { (name, works) ->
            val w = works.first()
            // The times of the runs that only count
            val timed = works.drop(1).ifEmpty { works }
            val median = timed.map { it.millis }.sorted()[timed.size / 2]
            val mainMedian = timed.map { it.mainThreadMillis }.sorted()[timed.size / 2]
            lines += "| $name | ${w.parses} | ${w.noteParses} | ${w.parsesOnTheMainThread} | ${w.composables} | ${w.blocksComposed} | ${w.blocksMeasured} (${w.distinctBlocksMeasured}) | ${w.blocksDrawn} | $mainMedian | $median |"
        }
        val top = tops.entries.joinToString("\n\n") { (name, names) -> "$name:\n" + names.joinToString("\n") }
        println(lines.joinToString("\n"))
        File("build/app-work.md").writeText(lines.joinToString("\n") + "\n\nmost composed, first run:\n" + top + "\n\nall runs:\n" +
            table.entries.joinToString("\n") { (name, works) -> "$name: " + works.joinToString(" / ") { it.toString() } } + "\n")

        // What the speed work of 11 November gained, kept: the counts it left, with some room.
        // Before it, the pointer going down the pane composed 256 blocks again, and the wheel composed
        // the blocks on the screen again at each turn
        fun first(name: String) = table.getValue(name).first()
        assertTrue(first("pane: pointer top to bottom").blocksComposed <= 5, "the pointer composes blocks again: ${first("pane: pointer top to bottom")}")
        // Nor their frames: only the one the pointer leaves and the one it comes to
        assertTrue(first("pane: pointer top to bottom").framesComposed <= FRAMES_UNDER_THE_POINTER, "the pointer composes the frames again: ${first("pane: pointer top to bottom")}")
        // Each block that comes into the pane is composed once, and not again while it scrolls
        val wheel = first("pane: wheel top to bottom")
        assertTrue(wheel.blocksComposed <= wheel.distinctBlocksMeasured + 10, "the wheel composes blocks again: $wheel")
        assertTrue(first("menu: open and close").blocksComposed <= 5, "a menu composes the blocks again: ${first("menu: open and close")}")
        assertTrue(first("editor: 40 keys").parsesOnTheMainThread == 0, "the editor reads the note on the main thread: ${first("editor: 40 keys")}")
        // A key composes again the block it changed, not the blocks around it: until 12 November each
        // key composed every block on the screen again, 327 for the 40 keys in the editor
        assertTrue(first("editor: 40 keys").blocksComposed <= 2 * 40, "a key in the editor composes the blocks again: ${first("editor: 40 keys")}")
        assertTrue(first("pane cell: 10 keys").blocksComposed <= 2 * 10, "a key in a cell composes the blocks again: ${first("pane cell: 10 keys")}")
        // Nor the number of every line of the editor: 113,708 composables for the 40 keys with them,
        // 29,242 without, on 12 November
        assertTrue(first("editor: 40 keys").composables <= 50_000, "a key in the editor composes too much again: ${first("editor: 40 keys")}")
        // One reading of the note per key, which the pane and the editor's hints share: until 12
        // November each read it on its own
        assertTrue(first("editor: 40 keys").noteParses <= 40, "the note is read more than once per key: ${first("editor: 40 keys")}")
        assertTrue(first("pane cell: 10 keys").noteParses <= 10, "the note is read more than once per key: ${first("pane cell: 10 keys")}")
        // A key in a cell read its table three times on the main thread until 12 November
        assertTrue(first("pane cell: 10 keys").parsesOnTheMainThread == 0, "a cell reads its table on the main thread: ${first("pane cell: 10 keys")}")
    }

    private fun writePicture(file: File, colour: Int) {
        val image = BufferedImage(1600, 900, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until 900) for (x in 0 until 1600) image.setRGB(x, y, if ((x / 100 + y / 100) % 2 == 0) colour else 0xFFFFFF)
        ImageIO.write(image, "png", file)
        app.fileStorageManager.files["${folder.path}/${file.name}"] = file.readBytes()
    }

    companion object {
        // Where the pane is, and where the pictures of the steps go, to look at
        private const val PANE_X = 650f
        private val SHOTS = File("build/app-work").apply { mkdirs() }
        private const val BLOCK = "com.melanoxy.noteelus.ui.screens.composition.NoteeCompositionItem"
        // The frame around each block, with its handle and its +
        private const val FRAME = "com.melanoxy.noteelus.ui.screens.composition.PaneBlockFrame"
        // 24 on 12 November, where reading the pointer in every frame composed 128 of them
        private const val FRAMES_UNDER_THE_POINTER = 40
        // A reading this long is one of the whole note, of about 10,000 characters: its longest
        // block, a table, has fewer than 300
        private const val NOTE_LENGTH_AT_LEAST = 2_000

        // A week of notes, as the owner writes them: about 300 lines that hold every kind of block
        fun richNote(): String {
            val days = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
            val parts = mutableListOf(
                "# Semaine chargée",
                "",
                "Une semaine dense : **trois rendez-vous**, un marché, et :red[le dossier à rendre] avant vendredi. Les horaires sont sur [le site](https://example.com/horaires).",
                "",
                "::var[Budget (€)]{budget=80}",
                "::var[Courses faites ?]{fait=false}",
                "::var[Magasin]{magasin=marché options=marché,supérette}",
                "",
                "Table: courses",
                "| Article | Qté | Prix (€) | Total (€)   |",
                "|---------|----:|---------:|------------:|",
                "| Pâtes   | 2   | 1.20     | =qté * prix |",
                "| Café    | 1   | 6.50     | =qté * prix |",
                "| Fruits  | 3   | 2.10     | =qté * prix |",
                "| Riz     | 1   | 1.80     | =qté * prix |",
                "",
                "::var-hide{reste=\${budget - sum(courses.total)}}",
                "",
                "Sur \$budget €, il reste **\$reste €**, soit \${reste / 3} € par personne.",
                "",
            )
            days.forEachIndexed { index, day ->
                parts += listOf(
                    "## $day",
                    "",
                    "$day matin, un *café* et la revue des mails. Puis le point d'équipe, où l'on parle du planning et des congés de chacun.",
                    "",
                    "- [x] Relire le compte rendu de $day",
                    "- [ ] Appeler le garage",
                    "- [ ] Répondre à Claire",
                    "  - avec les dates",
                    "  - et le devis",
                    "",
                    "1. Préparer la salle",
                    "2. Imprimer l'ordre du jour",
                    "3. Envoyer le lien",
                    "",
                    "> Ne jamais promettre une date sans la noter.",
                    "",
                    "L'après-midi est plus calme : ~~réunion~~ annulée, du temps pour **écrire** et pour :hl[ranger le bureau].",
                    "",
                    "### Le soir",
                    "",
                    "Le soir de $day, le dîner, un peu de lecture et la liste du lendemain. Rien de pressé, mais tout est noté pour ne rien oublier.",
                    "",
                    "- Sortir les poubelles",
                    "- Arroser les plantes",
                    "- Charger le téléphone",
                    "",
                    "Une idée pour plus tard : ranger les photos de l'été par mois, et en garder une par jour.",
                    "",
                    "---",
                    "",
                )
                when (index) {
                    1 -> parts += listOf(
                        "Table: sorties",
                        "| Sortie    | Prix  |",
                        "|-----------|------:|",
                        "| Cinéma    | 9,50  |",
                        "| Musée     | 12    |",
                        "| Concert   |       |",
                        "| **Total** | =sum(sorties.prix) |",
                        "",
                        "```graph-bar Dépenses (€)",
                        "x: courses.article",
                        "y: courses.total",
                        "```",
                        "",
                    )
                    2 -> parts += listOf(
                        "![La plage](plage.png) ![Le phare](phare.png)",
                        "",
                        "> [!tip]",
                        "> Prendre les sacs : il en faut \${ceil(count(courses.article) / 2)}.",
                        "",
                    )
                    3 -> parts += listOf(
                        "```api meteo",
                        "GET https://api.open-meteo.com/v1/forecast?latitude=45.78&longitude=3.08&current=temperature_2m",
                        "```",
                        "",
                        "```graph-line Températures (°C)",
                        "x: [8, 12, 16, 20]",
                        "y: [10, 14, 12, 9]",
                        "```",
                        "",
                    )
                    4 -> parts += listOf(
                        "Table: heures",
                        "| Jour | Heures | Tarif | Montant |",
                        "|------|-------:|------:|--------:|",
                        "| Lun  | 7      | 40    | =heures * tarif |",
                        "| Mar  | 8      | 40    | =heures * tarif |",
                        "| Mer  | 6      | 40    | =heures * tarif |",
                        "",
                        "```kotlin",
                        "fun total(qte: Int, prix: Double) = qte * prix",
                        "```",
                        "",
                        ":::details[Notes de la réunion]",
                        "",
                        "Le budget est validé, la date reste à fixer.",
                        "",
                        ":::",
                        "",
                    )
                }
            }
            parts += listOf("## Fin de semaine", "", "Le dossier est rendu, et le week-end commence.")
            return parts.joinToString("\n")
        }
    }
}
