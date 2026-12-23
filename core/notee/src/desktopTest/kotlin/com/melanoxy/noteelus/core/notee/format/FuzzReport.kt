package com.melanoxy.noteelus.core.notee.format

import androidx.compose.ui.text.TextRange
import kotlin.random.Random
import kotlin.test.fail

internal fun show(t: TextAndSelection): String {
    val s = t.selection
    val b = StringBuilder(t.text)
    if (s.collapsed) b.insert(s.min.coerceIn(0, b.length), "‸") else { b.insert(s.max.coerceIn(0, b.length), "»"); b.insert(s.min.coerceIn(0, b.length), "«") }
    return "\"" + b.toString().replace("\r", "\\r").replace("\n", "\\n") + "\""
}

internal fun report(crashes: List<String>, notRestored: List<String>) {
    if (crashes.isEmpty() && notRestored.isEmpty()) return
    val shortest = { l: List<String> -> l.sortedBy { it.length }.take(12).joinToString("\n  ") }
    fail("crashes ${crashes.size}, not restored ${notRestored.size}\nCRASHES:\n  ${shortest(crashes)}\nNOT RESTORED:\n  ${shortest(notRestored)}")
}
