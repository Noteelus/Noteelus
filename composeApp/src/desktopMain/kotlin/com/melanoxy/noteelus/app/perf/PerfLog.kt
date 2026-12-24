package com.melanoxy.noteelus.app.perf

import org.jetbrains.skia.Canvas
import org.jetbrains.skiko.SkikoRenderDelegate
import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.event.InputEvent

// What the window did during a perf run, written on the main thread and read by the driver: every
// frame it drew, every event its main thread ran, and every input it was given. Kept in arrays of
// numbers, so that recording makes no garbage for the collector to pause on
class PerfLog {
    private var frameStarts = LongArray(4_096)
    private var frameEnds = LongArray(4_096)
    private var frameCount = 0

    private var eventStarts = LongArray(65_536)
    private var eventEnds = LongArray(65_536)
    private var eventCount = 0

    private var inputTimes = LongArray(4_096)
    private var inputCount = 0

    @Volatile
    var lastFrameEnd = 0L
        private set

    @Synchronized
    fun frame(start: Long, end: Long) {
        if (frameCount == frameStarts.size) {
            frameStarts = frameStarts.copyOf(frameCount * 2)
            frameEnds = frameEnds.copyOf(frameCount * 2)
        }
        frameStarts[frameCount] = start
        frameEnds[frameCount] = end
        frameCount++
        lastFrameEnd = end
    }

    @Synchronized
    fun event(start: Long, end: Long) {
        if (eventCount == eventStarts.size) {
            eventStarts = eventStarts.copyOf(eventCount * 2)
            eventEnds = eventEnds.copyOf(eventCount * 2)
        }
        eventStarts[eventCount] = start
        eventEnds[eventCount] = end
        eventCount++
    }

    @Synchronized
    fun input(time: Long) {
        if (inputCount == inputTimes.size) inputTimes = inputTimes.copyOf(inputCount * 2)
        inputTimes[inputCount++] = time
    }

    @Synchronized
    fun frameCount() = frameCount

    // A copy of what was recorded, for the report
    @Synchronized
    fun snapshot(): Recorded = Recorded(
        frames = List(frameCount) { Frame(frameStarts[it], frameEnds[it]) },
        eventStarts = eventStarts.copyOf(eventCount),
        eventEnds = eventEnds.copyOf(eventCount),
        inputs = inputTimes.copyOf(inputCount).also { it.sort() },
    )

    class Recorded(val frames: List<Frame>, val eventStarts: LongArray, val eventEnds: LongArray, val inputs: LongArray) {
        val frameTimes: DoubleArray by lazy { frameTimes(frames, inputs, quietSpells(eventStarts, eventEnds)) }
    }
}

// The window's own drawing, timed: Compose composes, lays out and draws each frame inside it, then
// Skiko hands the picture to the screen. An idle window calls it never, so an idle app counts no frame
class TimedRenderDelegate(private val inner: SkikoRenderDelegate, private val log: PerfLog) : SkikoRenderDelegate {
    override fun onRender(canvas: Canvas, width: Int, height: Int, nanoTime: Long) {
        val start = System.nanoTime()
        try {
            inner.onRender(canvas, width, height, nanoTime)
        } finally {
            log.frame(start, System.nanoTime())
        }
    }
}

// The main thread's queue, timed: each event it runs, and when an input reaches the window
class TimedEventQueue(private val log: PerfLog) : EventQueue() {
    override fun dispatchEvent(event: AWTEvent) {
        val start = System.nanoTime()
        if (event is InputEvent) log.input(start)
        try {
            super.dispatchEvent(event)
        } finally {
            // The run's own look at the window is no work of the app's
            if (isTheRunsOwn.get()) isTheRunsOwn.set(false) else log.event(start, System.nanoTime())
        }
    }

    companion object {
        private val isTheRunsOwn = ThreadLocal.withInitial { false }

        // Called on the main thread by the run's own reading of the window
        fun markTheRunsOwn() = isTheRunsOwn.set(true)
    }
}
