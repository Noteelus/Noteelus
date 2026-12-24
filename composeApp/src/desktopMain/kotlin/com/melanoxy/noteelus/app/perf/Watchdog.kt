package com.melanoxy.noteelus.app.perf

import java.lang.management.ManagementFactory
import java.util.concurrent.locks.LockSupport

// Reads the main thread's stack every 2 ms while it works, and the garbage collector's counts, so
// that a long frame can say where its time went and a pause can be told from slow code. A stack is
// kept as the numbers of its functions, innermost first: the run's own garbage stays small
class Watchdog(private val mainThread: Thread, private val periodNanos: Long = 2_000_000L) {

    val functions = FunctionNames()
    private val samples = ArrayList<Sample>(65_536)
    private val pauses = ArrayList<GcPause>()

    @Volatile
    private var running = true
    private val thread = Thread(::loop, "perf watchdog").apply { isDaemon = true; priority = Thread.MAX_PRIORITY }

    fun start() = thread.start()

    fun stop() {
        running = false
        thread.join(1_000)
    }

    private fun loop() {
        val collectors = ManagementFactory.getGarbageCollectorMXBeans()
        val counts = LongArray(collectors.size) { collectors[it].collectionCount }
        val totals = LongArray(collectors.size) { collectors[it].collectionTime }
        while (running) {
            // A waiting thread is idle: its stack is not read, which costs the main thread nothing
            val state = mainThread.state
            if (state == Thread.State.RUNNABLE || state == Thread.State.BLOCKED) {
                val time = System.nanoTime()
                val stack = mainThread.stackTrace
                if (!isIdle(stack)) {
                    val ids = functions.idsOf(stack)
                    synchronized(samples) { samples += Sample(time, ids) }
                }
            }
            collectors.forEachIndexed { index, collector ->
                val count = collector.collectionCount
                if (count > counts[index]) {
                    val total = collector.collectionTime
                    val each = (total - totals[index]).toDouble() / (count - counts[index])
                    synchronized(pauses) {
                        repeat((count - counts[index]).toInt()) { pauses += GcPause(System.nanoTime(), each, collector.name) }
                    }
                    counts[index] = count
                    totals[index] = total
                }
            }
            LockSupport.parkNanos(periodNanos)
        }
    }

    fun samplesBetween(from: Long, to: Long): List<Sample> = synchronized(samples) { samples.filter { it.time in from..to } }

    fun pausesBetween(from: Long, to: Long): List<GcPause> = synchronized(pauses) { pauses.filter { it.time in from..to } }

    class Sample(val time: Long, val functions: IntArray)

    // A collection the collector counted, with its time shared out when two came in one reading
    class GcPause(val time: Long, val millis: Double, val collector: String)

    companion object {
        // The top of a stack of the main thread waiting for its next event
        fun isIdle(stack: Array<StackTraceElement>): Boolean {
            val top = stack.firstOrNull() ?: return true
            return top.methodName == "wait" || top.methodName == "park" || top.methodName == "wait0" ||
                stack.take(4).any { it.className.endsWith("EventQueue") && it.methodName == "getNextEvent" }
        }
    }
}

// The names of the functions seen, each once, by number
class FunctionNames {
    private val ids = HashMap<String, Int>()
    private val names = ArrayList<String>()

    @Synchronized
    fun idsOf(stack: Array<StackTraceElement>): IntArray =
        IntArray(minOf(stack.size, MAX_DEPTH)) { index -> idOf("${stack[index].className}.${stack[index].methodName}") }

    @Synchronized
    fun idOf(name: String): Int = ids.getOrPut(name) { names += name; names.size - 1 }

    @Synchronized
    fun name(id: Int): String = names[id]

    private companion object {
        const val MAX_DEPTH = 160
    }
}

// Where the long frames of a step spent their time, from the stacks read during them: by kind of
// work, by the innermost function (the code that ran), by the innermost function of the app or of
// Compose, and by each function of the app on the stack (it and what it called). Each sample is
// one period of the watchdog
class LongFrameWhere(
    val samples: Int,
    val kinds: List<Pair<String, Int>>,
    val innermost: List<Pair<String, Int>>,
    val innermostAppOrCompose: List<Pair<String, Int>>,
    val app: List<Pair<String, Int>>,
    val caller: List<Pair<String, Int>> = emptyList(),
)

fun longFrameWhere(samples: List<Watchdog.Sample>, names: (Int) -> String, top: Int = 10): LongFrameWhere {
    val kinds = HashMap<String, Int>()
    val innermost = HashMap<String, Int>()
    val appOrCompose = HashMap<String, Int>()
    val app = HashMap<String, Int>()
    val caller = HashMap<String, Int>()
    samples.forEach { sample ->
        val stack = sample.functions.map(names)
        kinds.merge(kindOf(stack), 1, Int::plus)
        stack.firstOrNull()?.let { innermost.merge(it, 1, Int::plus) }
        stack.firstOrNull { it.startsWith("com.melanoxy") || it.startsWith("androidx.compose") }?.let { appOrCompose.merge(it, 1, Int::plus) }
        stack.firstOrNull { name -> LIBRARIES.none { name.startsWith(it) } }?.let { caller.merge(withoutLambda(it), 1, Int::plus) }
        stack.filter { it.startsWith("com.melanoxy") && ".perf." !in it }.map(::withoutLambda).distinct().forEach { app.merge(it, 1, Int::plus) }
    }
    fun ranked(counts: Map<String, Int>) = counts.entries.sortedByDescending { it.value }.take(top).map { it.key to it.value }
    return LongFrameWhere(samples.size, ranked(kinds), ranked(innermost), ranked(appOrCompose), ranked(app), ranked(caller))
}

// The text, drawing and runtime libraries a frame's work ends in: the first function outside them is
// what asked for that work, a text field's layout or a composable's drawing
private val LIBRARIES = listOf(
    "org.jetbrains.skia", "org.jetbrains.skiko", "androidx.compose.ui.text", "androidx.compose.ui.graphics", "androidx.compose.runtime",
    "androidx.collection", "java.", "jdk.", "sun.", "kotlin.", "kotlinx.",
)

// What the main thread was doing, as the off-screen measure tells it
fun kindOf(stack: List<String>): String = when {
    stack.any { "Recomposer" in it || ".doCompose" in it || "composeContent" in it || "ComposerImpl" in it } -> "composing"
    stack.any { "measureAndLayout" in it || ".remeasure" in it || "MeasurePassDelegate" in it || "LayoutNode.measure" in it } -> "measuring"
    stack.any { ("draw" in it.substringAfterLast('.').lowercase()) && ("androidx.compose" in it || "skiko" in it) } -> "drawing"
    stack.any { "processPointerInput" in it || "sendPointerEvent" in it || "onMouse" in it || "sendKeyEvent" in it } -> "input"
    else -> "other"
}

private fun withoutLambda(name: String): String {
    val method = name.substringAfterLast('.')
    val owner = name.substringBeforeLast('.').substringBefore('$')
    return "$owner.${method.substringBefore('$')}"
}
