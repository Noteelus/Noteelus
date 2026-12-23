package com.melanoxy.noteelus.ui.components.items.vault

// The system's print dialog with one page of these lines, the last one in a fixed-width font: the
// Mac and Windows through Java's PrinterJob, Android through its PrintManager. false when it could
// not be shown
interface RecoveryKeyPrinter {
    suspend fun print(jobName: String, lines: List<String>): Boolean
}
