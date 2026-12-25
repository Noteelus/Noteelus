package com.melanoxy.noteelus.feature.pane

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AndroidCopySnapshotTest {

    @Test
    fun staysValidWhileSelectedAndExpiresAfterCollapseWindow() {
        val snapshot = AndroidCopySnapshot()
        assertFalse(snapshot.isValidForClipboardChange(nowMillis = 1_000L))

        snapshot.recordSelection(plain = "Billet retour", raw = "# Billet retour", html = "<h1>Billet retour</h1>")
        // Held open for >5 seconds before user taps Copy/Cut
        assertTrue(snapshot.isValidForClipboardChange(nowMillis = 10_000L))

        // Selection collapses right as Copy/Cut runs
        snapshot.markCollapsed(nowMillis = 10_000L)
        assertTrue(snapshot.isValidForClipboardChange(nowMillis = 10_500L))
        assertTrue(snapshot.isValidForClipboardChange(nowMillis = 12_000L))

        // Expired after the 2s post-collapse window
        assertFalse(snapshot.isValidForClipboardChange(nowMillis = 12_001L))

        // A second markCollapsed call does not push out the original collapse timestamp
        snapshot.markCollapsed(nowMillis = 15_000L)
        assertFalse(snapshot.isValidForClipboardChange(nowMillis = 15_100L))

        // Starting a new selection re-arms the snapshot immediately
        snapshot.recordSelection(plain = "Autre", raw = "## Autre", html = "<h2>Autre</h2>")
        assertTrue(snapshot.isValidForClipboardChange(nowMillis = 20_000L))
    }
}
