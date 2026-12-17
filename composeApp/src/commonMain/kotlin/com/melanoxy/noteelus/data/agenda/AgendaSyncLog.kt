package com.melanoxy.noteelus.data.agenda

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Clock

enum class AgendaSyncPhase {
    COORDINATOR,
    DRIVE_PULL,
    DRIVE_PUSH,
    CALENDAR,
    TASKS,
}

enum class AgendaSyncOutcomeKind {
    OK,
    SKIP,
    CONFLICT_RETRY,
    ERROR,
}

data class AgendaSyncLogEntry(
    val timestampMs: Long,
    val phase: AgendaSyncPhase,
    val outcome: AgendaSyncOutcomeKind,
    val detail: String,
)

/**
 * Lightweight thread-safe ring buffer capturing the last [maxEntries] Agenda sync actions and errors
 * so sync diagnostics never rely on silent exception swallowing.
 */
class AgendaSyncLog(
    private val clock: Clock = Clock.System,
    private val maxEntries: Int = 200,
) {
    private val entriesFlow = MutableStateFlow<List<AgendaSyncLogEntry>>(emptyList())
    val entries: StateFlow<List<AgendaSyncLogEntry>> = entriesFlow.asStateFlow()

    fun record(
        phase: AgendaSyncPhase,
        outcome: AgendaSyncOutcomeKind,
        detail: String,
    ) {
        val entry = AgendaSyncLogEntry(
            timestampMs = clock.now().toEpochMilliseconds(),
            phase = phase,
            outcome = outcome,
            detail = detail,
        )
        entriesFlow.update { current ->
            val next = current + entry
            if (next.size > maxEntries) next.subList(next.size - maxEntries, next.size) else next
        }
    }

    fun recentEntries(): List<AgendaSyncLogEntry> = entriesFlow.value

    fun clear() {
        entriesFlow.value = emptyList()
    }
}
