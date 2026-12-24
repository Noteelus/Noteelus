package com.melanoxy.noteelus.ui.screens.composition

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaneKeyBenchTest {

    @Test
    fun theHolesDoNotGrow() {
        val summary = runPaneKeyBenchSuite(
            includeRealPane = true,
            maxCaretsOnNonPriority = 0,
        )
        println(
            "PaneKeyBench pure=${summary.pure.totalPlays} plays, " +
                "holes=${summary.pure.totalHoles}, " +
                "stale=${summary.pure.staleCount}, " +
                "elapsed=${summary.elapsedMillis}ms"
        )
        assertTrue(summary.pure.totalPlays > 0, "expected pure plays")
        assertEquals(0, summary.pure.staleCount, "expected zero stale results across all demo and generated notes")
        verifyRatchetAndWriteArtifacts(summary)
    }
}
