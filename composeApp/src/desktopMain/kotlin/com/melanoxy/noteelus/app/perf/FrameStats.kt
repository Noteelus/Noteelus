package com.melanoxy.noteelus.app.perf

// The arithmetic of the perf run, apart from any window so that a test can feed it made-up times.
// Every time is in nanoseconds of System.nanoTime(), every result in milliseconds

// A frame drawn by the window: when its drawing began and ended on the main thread
data class Frame(val start: Long, val end: Long)

// The main thread's quiet spells longer than this are taken out of a frame's time: the window was
// waiting for the user, not late
const val QUIET_SPELL_NANOS = 50_000_000L

// How long the user waited for each frame: since the frame before it ended, or since the input that
// asked for it if that came later, less the spells the main thread spent with nothing to do. A frame
// that comes after a pause (the caret's blink, an answer from another thread) so counts only its own
// work, while a frame late because the main thread was busy counts all of it
fun frameTimes(frames: List<Frame>, inputs: LongArray, quietSpells: List<LongRange>): DoubleArray {
    val times = DoubleArray(frames.size)
    frames.forEachIndexed { index, frame ->
        val previousEnd = if (index == 0) frame.start else frames[index - 1].end
        val input = latestIn(inputs, previousEnd, frame.start)
        val anchor = maxOf(previousEnd, input ?: Long.MIN_VALUE)
        val quiet = quietSpells.sumOf { spell -> overlap(spell, anchor, frame.start) }
        val waited = frame.end - anchor - quiet
        times[index] = maxOf(waited, frame.end - frame.start) / 1e6
    }
    return times
}

// The main thread's spells between two events longer than QUIET_SPELL_NANOS. The events are the
// starts and ends of what it ran, in order
fun quietSpells(eventStarts: LongArray, eventEnds: LongArray, count: Int = eventStarts.size): List<LongRange> {
    val spells = mutableListOf<LongRange>()
    for (index in 1 until count) {
        val gapStart = eventEnds[index - 1]
        val gapEnd = eventStarts[index]
        if (gapEnd - gapStart > QUIET_SPELL_NANOS) spells += gapStart..gapEnd
    }
    return spells
}

// The last input of the sorted list after `after` and at most at `atMost`
private fun latestIn(inputs: LongArray, after: Long, atMost: Long): Long? {
    var low = 0
    var high = inputs.size - 1
    var found: Long? = null
    while (low <= high) {
        val middle = (low + high) ushr 1
        if (inputs[middle] <= atMost) {
            if (inputs[middle] > after) found = inputs[middle]
            low = middle + 1
        } else {
            high = middle - 1
        }
    }
    return found
}

private fun overlap(spell: LongRange, from: Long, to: Long): Long =
    (minOf(spell.last, to) - maxOf(spell.first, from)).coerceAtLeast(0)

// What a list of frame times says: the counts the owner's eye feels. A frame over 16.7 ms is one a
// 60 Hz screen shows twice; on a faster screen, a frame over one and a half of its refreshes missed one
data class FrameStats(
    val frames: Int,
    val median: Double,
    val p90: Double,
    val p99: Double,
    val worst: Double,
    val overARefresh: Int,
    val over16: Int,
    val over33: Int,
) {
    companion object {
        val NONE = FrameStats(0, 0.0, 0.0, 0.0, 0.0, 0, 0, 0)
    }
}

fun frameStats(times: DoubleArray, refreshMillis: Double = 1000.0 / 60): FrameStats {
    if (times.isEmpty()) return FrameStats.NONE
    val sorted = times.sorted()
    return FrameStats(
        frames = sorted.size,
        median = percentile(sorted, 50.0),
        p90 = percentile(sorted, 90.0),
        p99 = percentile(sorted, 99.0),
        worst = sorted.last(),
        overARefresh = sorted.count { it > 1.5 * refreshMillis },
        over16 = sorted.count { it > 16.7 },
        over33 = sorted.count { it > 33.3 },
    )
}

// The nearest rank: the smallest value with at least this share of the values at or under it
fun percentile(sorted: List<Double>, percent: Double): Double {
    if (sorted.isEmpty()) return 0.0
    val rank = kotlin.math.ceil(percent / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
    return sorted[rank - 1]
}

// The main thread's busy time inside a window of time: each event it ran, cut to the window
fun busyNanos(eventStarts: LongArray, eventEnds: LongArray, count: Int, from: Long, to: Long): Long {
    var total = 0L
    for (index in 0 until count) {
        val start = maxOf(eventStarts[index], from)
        val end = minOf(eventEnds[index], to)
        if (end > start) total += end - start
    }
    return total
}
