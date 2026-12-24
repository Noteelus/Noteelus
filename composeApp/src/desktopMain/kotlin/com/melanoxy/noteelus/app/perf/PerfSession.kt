@file:OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class, ComposeToolingApi::class)

package com.melanoxy.noteelus.app.perf

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.runtime.tooling.ComposeToolingApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.notes.demo.DEMO_NOTES
import com.melanoxy.noteelus.data.notes.lock.AppLock
import com.melanoxy.noteelus.data.notes.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.core.platform.NoteeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.a11y_icon_menu
import com.melanoxy.noteelus.core.resources.a11y_icon_settings
import kotlinx.coroutines.CoroutineScope
import org.koin.mp.KoinPlatform
import java.awt.AWTEvent
import java.awt.Toolkit
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.io.File
import java.lang.management.ManagementFactory
import javax.swing.SwingUtilities

// The scripted session of a perf run, on the real window: each step is a few gestures of the owner's
// day, sent as events to the window's own queue, and ends once the window has drawn nothing for
// QUIET_MILLIS. A step's frames are the frames drawn during it
internal class PerfSession(private val run: PerfRun, private val report: File) {

    private val log = run.log
    private val layer get() = checkNotNull(run.layer) { "the window's drawing was never found" }
    private val window: ComposeWindow by lazy { SwingUtilities.getWindowAncestor(layer) as ComposeWindow }
    private val scale: Float by lazy { layer.contentScale }
    // Compose listens on the canvas Skiko draws into
    private val canvas by lazy { layer.canvas }

    private val windows = mutableListOf<StepWindow>()
    private val failures = linkedMapOf<String, String>()
    private val only = run.only ?: System.getProperty("noteelus.perf.steps")?.split(",")?.map { it.trim() }?.toSet()
    private lateinit var watchdog: Watchdog

    class StepWindow(val name: String, val start: Long, val end: Long)

    fun run(): Int {
        waitFor("the window draws its first frame", 60_000) { run.layer != null && log.frameCount() > 0 }
        val firstFrame = log.snapshot().frames.first()
        var mainThread: Thread? = null
        SwingUtilities.invokeAndWait { mainThread = Thread.currentThread() }
        watchdog = Watchdog(mainThread!!).apply { start() }

        // Usable: the open note is in the editor and the pane, which the first launch opens on Bienvenue
        waitFor("the open note shows", 60_000) { editor() != null && seen().count { it.text != null } > 20 }
        val usable = log.lastFrameEnd
        windows += StepWindow(START, firstFrame.start, usable)
        val start = StartTimes(run.sinceJvmStart(firstFrame.end), run.sinceJvmStart(usable))
        System.getProperty("noteelus.perf.dump")?.let { dump(File(it)) }

        // The window as large as the screen lets it, as the owner works in it: a larger pane has
        // more text to lay out. noteelus.perf.window=1200x800 asks for another size
        onMain {
            TimedEventQueue.markTheRunsOwn()
            val bounds = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            val asked = System.getProperty("noteelus.perf.window")?.split("x")?.mapNotNull { it.trim().toIntOrNull() }
            if (asked?.size == 2) window.setBounds(bounds.x, bounds.y, asked[0], asked[1]) else window.bounds = bounds
        }
        settle()

        val koin = KoinPlatform.getKoin()
        val notes = koin.get<NoteRepository>()
        val session = notes.noteEditorSession
        val manager = koin.get<NoteeManager>()
        // The icons are named by their strings since 14 November (the labels follow the app's language)
        val menuLabel = runBlocking { com.melanoxy.noteelus.core.common.getString(Res.string.a11y_icon_menu) }
        val settingsLabel = runBlocking { com.melanoxy.noteelus.core.common.getString(Res.string.a11y_icon_settings) }
        fun noteId(file: String): Long = runBlocking {
            notes.getNotesByUuidsFlow(listOf(DEMO_NOTES.first { it.file == file }.uuid)).first().single().id
        }
        val syntax = noteId("syntaxe.md")
        val welcome = noteId("bienvenue.md")
        val menu = noteId("menu-de-la-semaine.md")
        fun open(id: Long) = onMainAsInput { CoroutineScope(Dispatchers.Main).launch { session.openNote(id) } }
        fun isOpen(id: Long) = session.editorStateFlow.value.noteId == id

        settle()
        group("idle") { step("idle, 3 s") { sleep(3_000) } }

        // THE EXPLORER'S PANEL, by the three lines at the top of the left bar: the owner's first lag
        group("explorer") {
            val icon = centerOf("the menu icon") { it.description == menuLabel }
            moveTo(icon)
            settle()
            repeat(20) { index ->
                step(if (index == 0) "explorer: opening, 1st" else "explorer: opening") { click(icon) }
                step(if (index == 0) "explorer: closing, 1st" else "explorer: closing") { click(icon) }
            }
        }

        // RÉGLAGES, in the explorer's panel, by its gear
        group("settings") {
            val icon = centerOf("the menu icon") { it.description == menuLabel }
            click(icon)
            waitQuiet()
            val gear = centerOf("the gear") { it.description == settingsLabel }
            moveTo(gear)
            settle()
            repeat(6) { index ->
                step(if (index == 0) "Réglages: opening, 1st" else "Réglages: opening") { click(gear) }
                step(if (index == 0) "Réglages: closing, 1st" else "Réglages: closing") { click(gear) }
            }
            click(icon)
            waitQuiet()
        }

        open(syntax)
        waitFor("Syntaxe en un coup d'œil is open", 15_000) { isOpen(syntax) && paneText { it.startsWith("Chaque élément du langage") } != null }
        settle()

        // THE EXPLORER again, with a note of 236 lines open, as the owner's are: the editor and the
        // pane beside the panel have more text to wrap again at each frame of its opening
        group("explorer") {
            val icon = centerOf("the menu icon") { it.description == menuLabel }
            moveTo(icon)
            settle()
            repeat(10) {
                step("explorer, long note: opening") { click(icon) }
                step("explorer, long note: closing") { click(icon) }
            }
        }

        // A BLOCK'S MENU, by a right click on a paragraph, then a title's with its sub-menu
        group("menus") {
            repeat(6) { index ->
                val paragraph = paneText { it.startsWith("Chaque élément du langage") }!!
                moveTo(paragraph.left + 40, paragraph.top + 8)
                settle()
                step(if (index == 0) "block menu: opening, 1st" else "block menu: opening") { rightClick(paragraph.left + 40, paragraph.top + 8) }
                step(if (index == 0) "block menu: closing, 1st" else "block menu: closing") { key(KeyEvent.VK_ESCAPE) }
            }
            repeat(4) { index ->
                val title = paneText { it == "Titres" }
                if (title == null) { failures["sub-menu"] = "no title « Titres » in the pane"; return@repeat }
                moveTo(title.left + 20, title.centerY)
                settle()
                rightClick(title.left + 20, title.centerY)
                waitQuiet()
                val level = centerOrNull { it.text == "Niveau" }
                if (level == null) { failures["sub-menu"] = "no « Niveau » in the title's menu"; key(KeyEvent.VK_ESCAPE); waitQuiet(); return@repeat }
                step(if (index == 0) "sub-menu: opening, 1st" else "sub-menu: opening") { moveTo(level) }
                key(KeyEvent.VK_ESCAPE)
                waitQuiet()
                key(KeyEvent.VK_ESCAPE)
                waitQuiet()
                if (seen().any { it.text == "Niveau" }) { key(KeyEvent.VK_ESCAPE); waitQuiet() }
            }
        }

        // THE NOTES, one after the other, as a click in the explorer opens them
        group("notes") {
            var first = true
            repeat(3) {
                for (id in listOf(welcome, menu, syntax)) {
                    step(if (first) "notes: switching, 1st" else "notes: switching") {
                        open(id)
                        waitFor("note $id is open", 15_000) { isOpen(id) }
                    }
                    first = false
                }
            }
            settle()
        }

        // THE LAYOUTS: the compact one, both panes, the pane alone
        group("layouts") {
            repeat(3) { index ->
                val first = index == 0
                step(if (first) "layout: to compact, 1st" else "layout: to compact") { onMainAsInput { manager.setIsOnMinimalistVersion(true) } }
                step(if (first) "layout: compact to both, 1st" else "layout: compact to both") { onMainAsInput { manager.setIsOnMinimalistVersion(false) } }
                step(if (first) "layout: to pane alone, 1st" else "layout: to pane alone") { onMainAsInput { manager.toggleIsCompositionScreenMaximized() } }
                step(if (first) "layout: pane alone to both, 1st" else "layout: pane alone to both") { onMainAsInput { manager.toggleIsCompositionScreenMaximized() } }
            }
        }

        // TYPING: 80 keys in the raw editor, the pane beside it, then 40 in a paragraph of the pane
        // and 20 in a cell of a table
        group("typing") {
            val field = editor()!!
            // In the editor, at the start of its third line
            click(field.left + 30, field.top + 60)
            waitQuiet()
            val before = editorText().length
            step("editor: 80 keys") { typeSlowly("Une phrase tapée pour mesurer la fenêtre, lettre après lettre, comme la tape un ") }
            if (editorText().length < before + 80) failures["editor: 80 keys"] = "only ${editorText().length - before} of the 80 keys reached the note"

            val paragraph = paneText { it.startsWith("Une ligne de texte est un paragraphe") }
            if (paragraph == null) failures["pane paragraph: 40 keys"] = "no paragraph « Une ligne de texte » in the pane"
            else {
                scrollUntil { paneText { it.startsWith("Une ligne de texte est un paragraphe") }?.let { it.top > 120 && it.bottom < window.height - 120 } == true }
                val shown = paneText { it.startsWith("Une ligne de texte est un paragraphe") }!!
                click(shown.left + 60, shown.top + 6)
                waitQuiet()
                val count = editorText().length
                step("pane paragraph: 40 keys") { typeSlowly("et quarante lettres de plus dans le rendu") }
                if (editorText().length < count + 40) failures["pane paragraph: 40 keys"] = "only ${editorText().length - count} of the 40 keys reached the note"
            }
            key(KeyEvent.VK_ESCAPE)
            waitQuiet()
            scrollUntil { paneText { it == "Pommes" }?.let { it.top > 120 && it.bottom < window.height - 120 } == true }
            val cell = paneText { it == "Pommes" }
            if (cell == null) failures["table cell: 20 keys"] = "no cell « Pommes » in the pane"
            else {
                click(cell.right - 4, cell.centerY)
                waitQuiet()
                val count = editorText().length
                step("table cell: 20 keys") { typeSlowly(" et vingt de plus !!") }
                if (editorText().length < count + 20) failures["table cell: 20 keys"] = "only ${editorText().length - count} of the 20 keys reached the note"
            }
            key(KeyEvent.VK_ESCAPE)
            waitQuiet()
        }

        // THE WHEEL over the pane, top to bottom and back, a turn every 40 ms
        group("scroll") {
            val pane = paneArea()
            moveTo(pane.first, pane.second)
            scrollUntil(down = false) { paneText { it == "Syntaxe en un coup d'œil" } != null }
            settle()
            step("wheel: down to the end") {
                var turns = 0
                while (paneText { it.startsWith("La première ligne de cette note") } == null && turns < 400) {
                    wheel(pane.first, pane.second, 1)
                    sleep(40)
                    turns++
                }
                repeat(10) { wheel(pane.first, pane.second, 1); sleep(40) }
            }
            step("wheel: back to the top") {
                var turns = 0
                while (paneText { it == "Syntaxe en un coup d'œil" } == null && turns < 400) {
                    wheel(pane.first, pane.second, -1)
                    sleep(40)
                    turns++
                }
            }
        }

        // THE POINTER down the pane, over every block, 10 points every 16 ms
        group("pointer") {
            val pane = paneArea()
            settle()
            step("pointer: down the pane") {
                var y = 80f
                while (y < window.height - 60) {
                    moveTo(pane.first, y)
                    sleep(16)
                    y += 10f
                }
            }
        }

        // A LINE DRAGGED by its handle, down three lines and dropped
        group("drag") {
            val paragraph = paneText { it.startsWith("Chaque élément du langage") } ?: paneText { it.length > 60 }
            if (paragraph == null) failures["handle: drag a line"] = "no paragraph to drag"
            else {
                moveTo(paragraph.left + 40, paragraph.top + 8)
                waitQuiet()
                val handle = seen().filter { it.description != null && it.right <= paragraph.left + 4 && it.centerY in paragraph.top - 20..paragraph.bottom + 20 }
                    .minByOrNull { kotlin.math.abs(it.centerY - paragraph.top) }
                if (handle == null) failures["handle: drag a line"] = "no handle beside the paragraph"
                else step("handle: drag a line") {
                    val x = handle.centerX
                    var y = handle.centerY
                    moveTo(x, y)
                    sleep(50)
                    mouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1, 1)
                    repeat(30) {
                        y += 4f
                        sleep(16)
                        mouse(MouseEvent.MOUSE_DRAGGED, x, y, MouseEvent.BUTTON1_DOWN_MASK, MouseEvent.NOBUTTON, 0)
                    }
                    sleep(50)
                    mouse(MouseEvent.MOUSE_RELEASED, x, y, 0, MouseEvent.BUTTON1, 1)
                }
            }
        }

        // THE WINDOW resized, narrower then wider, 16 points every 30 ms
        group("resize") {
            val (width, height) = onMain { window.width to window.height }
            step("window: narrower") {
                repeat(20) { step -> onMainAsInput { window.setSize(width - 16 * (step + 1), height) }; sleep(30) }
            }
            step("window: wider") {
                repeat(20) { step -> onMainAsInput { window.setSize(width - 16 * (19 - step), height) }; sleep(30) }
            }
        }

        // THE LOCK SCREEN, with a password kept in memory
        group("lock") {
            val lock = koin.getOrNull<AppLock>()
            if (lock == null) failures["lock: lock and open"] = "no lock in the app"
            else {
                runBlocking { lock.setPassword(PASSWORD, lockNow = false) }
                settle()
                repeat(3) { index ->
                    step(if (index == 0) "lock: locking, 1st" else "lock: locking") {
                        onMainAsInput { lock.onPadlock() }
                        waitFor("locked", 10_000) { lock.state.value.isLocked }
                    }
                    step(if (index == 0) "lock: opening, 1st" else "lock: opening") {
                        onMainAsInput { CoroutineScope(Dispatchers.Main).launch { lock.unlock(PASSWORD) } }
                        waitFor("unlocked", 10_000) { !lock.state.value.isLocked }
                    }
                }
            }
        }

        watchdog.stop()
        val refresh = onMain { window.graphicsConfiguration.device.displayMode.refreshRate }.takeIf { it > 0 } ?: 60
        PerfReport(run, log.snapshot(), watchdog, windows, failures, start, environment(), 1000.0 / refresh).write(report)
        return if (failures.isEmpty()) 0 else 1
    }

    // ---- STEPS ----

    private fun group(name: String, block: () -> Unit) {
        if (only != null && name !in only) return
        try {
            block()
        } catch (failure: Exception) {
            failures[name] = "${failure::class.simpleName}: ${failure.message}"
            // What the window holds then, for whoever reads the failure
            runCatching { key(KeyEvent.VK_ESCAPE); waitQuiet() }
        }
    }

    private fun step(name: String, block: () -> Unit) {
        val start = System.nanoTime()
        block()
        waitQuiet()
        val end = maxOf(log.lastFrameEnd, start)
        windows += StepWindow(name, start, end)
    }

    // ---- WAITING ----

    @Volatile
    private var lastAction = 0L

    // Until the window has drawn nothing for QUIET_MILLIS since the last frame and the last gesture
    private fun waitQuiet(timeoutMillis: Long = 15_000) {
        val until = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < until) {
            val last = maxOf(log.lastFrameEnd, lastAction)
            if (System.nanoTime() - last > QUIET_MILLIS * 1_000_000) return
            sleep(20)
        }
    }

    // A longer pause between two steps, so that one step's tail never falls into the next
    private fun settle() {
        waitQuiet()
        sleep(300)
    }

    private fun waitFor(what: String, timeoutMillis: Long, condition: () -> Boolean) {
        val until = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            check(System.currentTimeMillis() < until) { "timed out waiting until $what" }
            sleep(20)
        }
    }

    private fun sleep(millis: Long) = Thread.sleep(millis)

    // ---- WHAT THE WINDOW SHOWS, read from Compose's semantics, in the window's points ----

    class Seen(val text: String?, val editable: String?, val description: String?, val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val centerX get() = (left + right) / 2
        val centerY get() = (top + bottom) / 2
    }

    private fun seen(): List<Seen> = onMain {
        TimedEventQueue.markTheRunsOwn()
        val nodes = mutableListOf<Seen>()
        fun collect(node: SemanticsNode) {
            val bounds = node.boundsInWindow
            val config = node.config
            nodes += Seen(
                text = config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text },
                editable = config.getOrNull(SemanticsProperties.EditableText)?.text,
                description = config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
                left = bounds.left / scale, top = bounds.top / scale, right = bounds.right / scale, bottom = bounds.bottom / scale,
            )
            node.children.forEach(::collect)
        }
        window.semanticsOwners.forEach { collect(it.unmergedRootSemanticsNode) }
        nodes
    }

    // The raw editor: the field that holds the whole note
    private fun editor(): Seen? = seen().filter { (it.editable?.length ?: 0) > 200 }.maxByOrNull { it.editable!!.length }
    private fun editorText(): String = editor()?.editable.orEmpty()

    // A text of the rendered pane, right of the editor, visible in the window
    private fun paneText(matches: (String) -> Boolean): Seen? {
        val all = seen()
        val editorRight = all.filter { (it.editable?.length ?: 0) > 200 }.maxOfOrNull { it.right } ?: 0f
        return all.firstOrNull { node ->
            val text = node.text ?: node.editable?.takeIf { it.length < 2_000 }
            text != null && matches(text) && node.left >= editorRight && node.bottom > 40 && node.top < window.height - 20
        }
    }

    // The middle of the pane, for the wheel and the pointer
    private fun paneArea(): Pair<Float, Float> {
        val editor = editor()
        val left = editor?.right ?: (window.width / 2f)
        return (left + window.width) / 2f - 20 to window.height / 2f
    }

    private fun centerOrNull(matches: (Seen) -> Boolean): Pair<Float, Float>? = seen().firstOrNull(matches)?.let { it.centerX to it.centerY }

    private fun centerOf(what: String, matches: (Seen) -> Boolean): Pair<Float, Float> = checkNotNull(centerOrNull(matches)) { "nothing on the window is $what" }

    private fun scrollUntil(down: Boolean = true, condition: () -> Boolean) {
        val pane = paneArea()
        var turns = 0
        while (!condition() && turns < 300) {
            wheel(pane.first, pane.second, if (down) 1 else -1)
            sleep(30)
            turns++
        }
        waitQuiet()
    }

    // ---- INPUT, posted to the window's queue: the owner's own pointer never moves ----

    private fun post(event: AWTEvent) {
        lastAction = System.nanoTime()
        Toolkit.getDefaultToolkit().systemEventQueue.postEvent(event)
    }

    private fun mouse(id: Int, x: Float, y: Float, modifiers: Int = 0, button: Int = MouseEvent.NOBUTTON, clicks: Int = 0, popup: Boolean = false) {
        post(MouseEvent(canvas, id, System.currentTimeMillis(), modifiers, x.toInt(), y.toInt(), clicks, popup, button))
    }

    private fun moveTo(point: Pair<Float, Float>) = moveTo(point.first, point.second)
    private fun moveTo(x: Float, y: Float) = mouse(MouseEvent.MOUSE_MOVED, x, y)

    private fun click(point: Pair<Float, Float>) = click(point.first, point.second)
    private fun click(x: Float, y: Float) {
        mouse(MouseEvent.MOUSE_MOVED, x, y)
        mouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1, 1)
        mouse(MouseEvent.MOUSE_RELEASED, x, y, 0, MouseEvent.BUTTON1, 1)
        mouse(MouseEvent.MOUSE_CLICKED, x, y, 0, MouseEvent.BUTTON1, 1)
    }

    private fun rightClick(x: Float, y: Float) {
        mouse(MouseEvent.MOUSE_MOVED, x, y)
        mouse(MouseEvent.MOUSE_PRESSED, x, y, MouseEvent.BUTTON3_DOWN_MASK, MouseEvent.BUTTON3, 1, popup = true)
        mouse(MouseEvent.MOUSE_RELEASED, x, y, 0, MouseEvent.BUTTON3, 1)
        mouse(MouseEvent.MOUSE_CLICKED, x, y, 0, MouseEvent.BUTTON3, 1)
    }

    private fun wheel(x: Float, y: Float, rotation: Int) {
        post(MouseWheelEvent(canvas, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, x.toInt(), y.toInt(), x.toInt(), y.toInt(), 0, false,
            MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, rotation, rotation.toDouble()))
    }

    // Keys go to Compose's own listeners of the window: a window the owner has not focused is
    // still typed in, and the keys never reach the app he is in
    private fun keys(vararg events: KeyEvent) {
        lastAction = System.nanoTime()
        SwingUtilities.invokeLater {
            log.input(System.nanoTime())
            val listeners = canvas.keyListeners
            events.forEach { event ->
                listeners.forEach { listener ->
                    when (event.id) {
                        KeyEvent.KEY_PRESSED -> listener.keyPressed(event)
                        KeyEvent.KEY_TYPED -> listener.keyTyped(event)
                        KeyEvent.KEY_RELEASED -> listener.keyReleased(event)
                    }
                }
            }
        }
    }

    private fun key(code: Int) {
        val now = System.currentTimeMillis()
        keys(KeyEvent(canvas, KeyEvent.KEY_PRESSED, now, 0, code, KeyEvent.CHAR_UNDEFINED), KeyEvent(canvas, KeyEvent.KEY_RELEASED, now, 0, code, KeyEvent.CHAR_UNDEFINED))
    }

    // As a quick typist types: a key every 70 ms
    private fun typeSlowly(text: String) {
        text.forEach { char ->
            val now = System.currentTimeMillis()
            val code = KeyEvent.getExtendedKeyCodeForChar(char.code)
            keys(
                KeyEvent(canvas, KeyEvent.KEY_PRESSED, now, 0, code, char),
                KeyEvent(canvas, KeyEvent.KEY_TYPED, now, 0, KeyEvent.VK_UNDEFINED, char),
                KeyEvent(canvas, KeyEvent.KEY_RELEASED, now, 0, code, char),
            )
            sleep(70)
        }
    }

    // A change of the app's state, as a click handler makes it, counted as an input
    private fun onMainAsInput(block: () -> Unit) {
        lastAction = System.nanoTime()
        SwingUtilities.invokeLater {
            log.input(System.nanoTime())
            block()
        }
    }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        SwingUtilities.invokeAndWait { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    // ---- WHAT THE REPORT SAYS OF THE MACHINE ----

    private fun environment(): List<Pair<String, String>> = onMain {
        TimedEventQueue.markTheRunsOwn()
        val device = window.graphicsConfiguration.device
        val runtime = ManagementFactory.getRuntimeMXBean()
        listOf(
            "app" to (System.getProperty("jpackage.app-version")?.let { "Noteelus $it, packaged" } ?: "Noteelus, not packaged"),
            "system" to "${System.getProperty("os.name")} ${System.getProperty("os.version")} ${System.getProperty("os.arch")}, ${Runtime.getRuntime().availableProcessors()} processors",
            "Java" to "${System.getProperty("java.runtime.version")}, ${System.getProperty("java.vm.name")} (${System.getProperty("java.vm.info")})",
            "Java options" to runtime.inputArguments.filterNot { it.startsWith("-Djava.library.path") || it.startsWith("-Djpackage") }.joinToString(" ").ifEmpty { "none" },
            "garbage collector" to ManagementFactory.getGarbageCollectorMXBeans().joinToString { it.name },
            "renderer" to "${layer.renderApi} (${layer.renderInfo.lineSequence().firstOrNull().orEmpty().trim()})",
            "vsync" to System.getProperty("skiko.vsync.enabled", "default (on)"),
            "window" to "${window.width} x ${window.height} points, ${window.isFocused.let { if (it) "focused" else "not focused" }}",
            "display" to "scale ${scale}, ${device.displayMode.refreshRate} Hz (${device.displayMode.width} x ${device.displayMode.height})",
            "heap after the session" to heap(),
        )
    }

    private fun heap(): String {
        val memory = ManagementFactory.getMemoryMXBean().heapMemoryUsage
        return "${memory.used / 1_048_576} MB used of ${memory.committed / 1_048_576} MB committed, at most ${memory.max / 1_048_576} MB"
    }

    // The semantics of the window, to write the script against
    private fun dump(file: File) {
        file.writeText(seen().joinToString("\n") { "${it.left.toInt()},${it.top.toInt()} ${it.right.toInt()},${it.bottom.toInt()} t=${it.text?.take(60)} e=${it.editable?.take(40)?.replace("\n", "|")} d=${it.description}" })
    }

    companion object {
        const val START = "start: first frames"
        const val QUIET_MILLIS = 300L
        private const val PASSWORD = "pain-et-lait"
    }
}

class StartTimes(val firstFrameMillis: Double, val usableMillis: Double)
