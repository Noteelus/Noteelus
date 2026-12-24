package com.melanoxy.noteelus.app.perf

import com.melanoxy.noteelus.data.notes.lock.LOCK_STORE_SWITCH
import com.melanoxy.noteelus.core.database.model.DesktopLayout
import com.melanoxy.noteelus.core.database.model.LayoutMode
import com.melanoxy.noteelus.data.notes.repository.userPreferencesRepository.UserPreferencesRepository
import com.melanoxy.noteelus.core.common.appDataDirectoryOverride
import com.melanoxy.noteelus.core.common.DRIVE_SWITCH
import com.melanoxy.noteelus.core.common.KEY_STORE_SWITCH
import com.melanoxy.noteelus.core.common.NOTIFICATIONS_SWITCH
import com.melanoxy.noteelus.core.common.UPDATE_SWITCH
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.skiko.SkiaLayer
import org.koin.core.Koin
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Container
import java.awt.Toolkit
import java.awt.Window
import java.io.File
import java.lang.management.ManagementFactory
import java.nio.file.Files
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

// Noteelus --perf-run [report-file] [--only group,group]: the real window, on the demo notes of a data folder of its own,
// played through a scripted session of about two minutes by events posted to the window's own
// queue (the owner's pointer never moves), then a report of the frames it really drew. The real
// notes are never opened, Drive is off, the keys and the lock stay in memory
const val PERF_RUN_ARGUMENT = "--perf-run"

// The temporary data folder, with the switches the self-test sets. Before anything of the app runs
fun preparePerfRunFolder(): File {
    val folder = Files.createTempDirectory("noteelus-perf-run").toFile()
    appDataDirectoryOverride = File(folder, "data")
    System.setProperty(DRIVE_SWITCH, "off")
    System.setProperty(UPDATE_SWITCH, "off")
    System.setProperty(NOTIFICATIONS_SWITCH, "off")
    System.setProperty(LOCK_STORE_SWITCH, "memory")
    System.setProperty(KEY_STORE_SWITCH, "memory")
    return folder
}

class PerfRun private constructor(val folder: File, private val report: File, val only: Set<String>?) {

    val log = PerfLog()
    // The JVM's start, for the time to the first frame
    private val jvmStartMillis = ManagementFactory.getRuntimeMXBean().startTime
    private val clockAtStartNanos = System.nanoTime()
    private val clockAtStartMillis = System.currentTimeMillis()

    @Volatile
    var layer: SkiaLayer? = null
        private set

    // Called once Koin is up, before the window: the app opens in Avancé (a new installation opens on
    // the rendered pane alone), editor and pane shown, the explorer closed for the steps that open it,
    // and the window stays above the others, since one hidden draws nothing
    fun afterKoin(koin: Koin) = runBlocking {
        val preferences = koin.get<UserPreferencesRepository>()
        preferences.setLayout(LayoutMode.Advanced, DesktopLayout())
        if (!preferences.userPreferencesFlow.first().noteeIsAlwaysOnTop) preferences.toggleAlwaysOnTop()
    }

    // The window's drawing timed from its first frame on, and its queue timed
    private fun watchTheWindow() {
        Toolkit.getDefaultToolkit().systemEventQueue.push(TimedEventQueue(log))
        Toolkit.getDefaultToolkit().addAWTEventListener({ event: AWTEvent ->
            val window = (event.source as? Component)?.let { it as? Window ?: SwingUtilities.getWindowAncestor(it) }
            if (window != null && layer == null) hook(window)
        }, AWTEvent.CONTAINER_EVENT_MASK or AWTEvent.WINDOW_EVENT_MASK or AWTEvent.HIERARCHY_EVENT_MASK)
    }

    private fun hook(window: Window) {
        // Shown without taking the keys from the app the owner is in
        if (!window.isVisible) window.isAutoRequestFocus = false
        val found = findLayer(window) ?: return
        val delegate = found.renderDelegate ?: return
        found.renderDelegate = TimedRenderDelegate(delegate, log)
        layer = found
    }

    private fun findLayer(component: Component): SkiaLayer? = when (component) {
        is SkiaLayer -> component
        is Container -> component.components.firstNotNullOfOrNull(::findLayer)
        else -> null
    }

    // Milliseconds since the JVM started, for a time of System.nanoTime()
    fun sinceJvmStart(nanos: Long): Double = (clockAtStartMillis - jvmStartMillis) + (nanos - clockAtStartNanos) / 1e6

    private fun start() {
        // No Dock icon, and no taking the keys from the app the owner is in: the window still
        // shows, above the others, and draws as the app's does
        System.setProperty("apple.awt.UIElement", "true")
        watchTheWindow()
        thread(name = "perf run", isDaemon = true) {
            val exitCode = try {
                PerfSession(this, report).run()
            } catch (failure: Throwable) {
                report.parentFile?.mkdirs()
                report.appendText("\n\nPERF RUN FAILED: ${failure.stackTraceToString()}\n")
                failure.printStackTrace()
                1
            }
            folder.deleteRecursively()
            // Nothing of the app may write after its folder is gone: the process ends at once,
            // without the save on exit, whose notes were the demo's
            Runtime.getRuntime().halt(exitCode)
        }
    }

    companion object {
        // A perf run only when the app's first argument asks for one: any other launch gets null,
        // and nothing of the run (its timed queue, its listener, its threads, its folder) exists
        fun startIfAsked(args: Array<String>): PerfRun? =
            if (args.firstOrNull() == PERF_RUN_ARGUMENT) start(args.drop(1)) else null

        // The arguments after --perf-run: the report's file, and --only with the groups of steps to
        // play (explorer, settings, menus, notes, layouts, typing, scroll, pointer, drag, resize,
        // lock, idle), so that a check of one fix takes seconds. The start is always measured
        fun start(args: List<String>): PerfRun {
            val (reportFile, only) = perfRunArguments(args)
            val report = (reportFile ?: File(System.getProperty("java.io.tmpdir"), "noteelus-perf-run.md")).absoluteFile
            return PerfRun(preparePerfRunFolder(), report, only).also { it.start() }
        }
    }
}

// The report's file and the groups asked for with --only, null for all of them
fun perfRunArguments(args: List<String>): Pair<File?, Set<String>?> {
    val onlyAt = args.indexOf("--only")
    val only = if (onlyAt < 0) null else args.getOrNull(onlyAt + 1)?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
    val report = args.filterIndexed { index, arg -> !arg.startsWith("--") && (onlyAt < 0 || index != onlyAt + 1) }.firstOrNull()?.let(::File)
    return report to only
}
